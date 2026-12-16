package dev.jarvis.assistant.chat.drafts

import dev.jarvis.assistant.ai.CallOptions
import dev.jarvis.assistant.ai.ChatRequest
import dev.jarvis.assistant.ai.ChatRole
import dev.jarvis.assistant.ai.LlmProvider
import dev.jarvis.assistant.chat.ChatEngine
import dev.jarvis.assistant.chat.ChatRunner
import dev.jarvis.assistant.chat.ChatStorage
import dev.jarvis.assistant.chat.ChatUiState
import dev.jarvis.assistant.chat.Conversation
import dev.jarvis.assistant.chat.FileChatStorage
import dev.jarvis.assistant.chat.FakeSource
import dev.jarvis.assistant.chat.SendResult
import dev.jarvis.assistant.chat.StartupMode
import dev.jarvis.assistant.chat.StoredMessage
import dev.jarvis.assistant.chat.newLedger
import dev.jarvis.assistant.settings.AiProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Layer: the real [ChatRunner], [ChatEngine], [FileChatStorage], [DraftManager], [DraftCoordinator] and [FileDraftStore]
 * together (fake cipher, fake provider). Proves the lifecycle, ownership and send rules end to end in the JVM. It does not
 * prove anything about Android, Compose, the Keystore, or what a person sees on a device.
 */
class DraftRunnerIntegrationTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val chatDir: File = Files.createTempDirectory("chats").toFile()
    private val draftDir: File = Files.createTempDirectory("drafts").toFile()
    private val chats = FlakyChatStorage(FileChatStorage(chatDir))
    private val crypto = FakeCrypto()
    private val inner = FileDraftStore(draftDir, crypto)
    private val draftStore = ControlledStore(inner)
    private val ids = AtomicInteger(0)

    @After fun tearDown() = scope.cancel()

    /** Records every request, so a test can prove what reached the provider. */
    private val requests = CopyOnWriteArrayList<ChatRequest>()
    private val hold = AtomicBoolean(false)
    private val release = CompletableDeferred<Unit>()
    private val provider = object : LlmProvider {
        override fun stream(request: ChatRequest, options: CallOptions): Flow<String> = flow {
            requests += request
            if (hold.get()) release.await()
            emit("answer")
        }
    }

    private class FlakyChatStorage(private val inner: ChatStorage) : ChatStorage by inner {
        @Volatile var failSave = false
        override fun save(conversation: Conversation) {
            if (failSave) throw IOException("injected")
            inner.save(conversation)
        }
    }

    private class Rig(val runner: ChatRunner, val manager: DraftManager, val coordinator: DraftCoordinator)

    private fun rig(startup: StartupMode = StartupMode.ColdLaunch, prefix: String = "d"): Rig {
        val runner = ChatRunner(
            chats, ChatEngine(chats), scope, Dispatchers.IO,
            FakeSource(mapOf(AiProvider.GROQ to provider)), newLedger(),
            tickMs = 5, newId = { "new-${ids.incrementAndGet()}" }, clock = { 4242L }, startup = startup,
        )
        val manager = DraftManager(
            draftStore, scope, Dispatchers.IO, ConversationLookup { chats.load(it) },
            newId = { "$prefix-${ids.incrementAndGet()}" },
            pauseMs = 20, maxUnsavedMs = 100, retryDelaysMs = listOf(5, 5, 5), noticeMs = 60,
        )
        val coordinator = DraftCoordinator(runner, manager, scope)
        coordinator.start()
        return Rig(runner, manager, coordinator)
    }

    private suspend fun Rig.ready(): String {
        withTimeout(5000) { runner.state.first { it.loaded } }
        val id = runner.state.value.conversation.id
        await("composer follows the conversation") { manager.state.value.composer.conversationId == id && manager.state.value.loaded }
        return id
    }

    private suspend fun Rig.until(cond: (ChatUiState) -> Boolean) = withTimeout(5000) { runner.state.first(cond) }

    private fun Rig.type(conv: String, text: String): String {
        coordinator.onInput(conv, text)
        val id = manager.state.value.composer.draftId!!
        manager.flush()
        await("draft '$text' on disk") { (inner.read(id) as? StoredDraft.Readable)?.record?.text == text }
        return id
    }

    private suspend fun Rig.openAndWait(id: String) {
        runner.open(id)
        until { it.conversation.id == id }
        await("composer follows") { manager.state.value.composer.conversationId == id }
    }

    private fun seedChat(id: String, userText: String = "hello $id") {
        chats.save(
            Conversation(id, "t-$id", 1_000, 1_000, listOf(StoredMessage("m-$id", ChatRole.USER, userText, timeMillis = 1_000))),
        )
    }

    private fun chatBytes(): Map<String, String> = chatDir.listFiles()!!.associate { it.name to it.readText() }

    // ------------------------------------------------------------------ send identity and idempotency

    @Test fun engineAddsAMessageWithACallerSuppliedIdAtMostOnce() {
        val engine = ChatEngine(chats)
        val empty = Conversation.empty("c1", 1)
        val once = engine.addUserMessage(empty, "hello", "M1")
        val twice = engine.addUserMessage(once, "hello", "M1")
        assertEquals(1, once.messages.size)
        assertEquals("M1", once.messages.single().id)
        assertEquals("a second add with the same id changes nothing", once, twice)
        assertEquals(1, chats.load("c1")!!.messages.size)
    }

    @Test fun theSameIdWithDifferentTextStillAddsNothingAndTheSameTextWithAnotherIdAddsAMessage() {
        val engine = ChatEngine(chats)
        val one = engine.addUserMessage(Conversation.empty("c1", 1), "first", "M1")
        assertEquals(one, engine.addUserMessage(one, "other text", "M1"))
        val two = engine.addUserMessage(one, "first", "M2")
        assertEquals(listOf("M1", "M2"), two.messages.map { it.id })
    }

    @Test fun withoutACallerIdTheEngineStillGeneratesItsOwnIdsAsBefore() {
        val engine = ChatEngine(chats)
        val a = engine.addUserMessage(Conversation.empty("c1", 1), "x")
        val b = engine.addUserMessage(a, "x")
        assertEquals(2, b.messages.size)
        assertNotEquals(b.messages[0].id, b.messages[1].id)
    }

    @Test fun sendingFromTheBoxSavesTheMessageUnderTheIntentIdAndRemovesTheDraft() = runBlocking {
        val r = rig()
        val c = r.ready()
        val id = r.type(c, "hello there")
        assertEquals(SendResult.ACCEPTED, r.coordinator.send())
        r.until { s -> s.conversation.messages.any { it.role == ChatRole.ASSISTANT } }
        val saved = chats.load(c)!!.messages.single { it.role == ChatRole.USER }
        assertEquals("hello there", saved.text)
        // A writer loop that was already running may rewrite the same record once more; every such write must carry the
        // same intent and the same text.
        val intents = draftStore.written.filter { it.sendIntent != null }
        assertTrue(intents.isNotEmpty())
        assertEquals(1, intents.map { it.sendIntent!!.messageId }.distinct().size)
        assertEquals(listOf("hello there"), intents.map { it.text }.distinct())
        val intent = intents.first().sendIntent!!
        assertEquals("the saved message carries the id the intent named", intent.messageId, saved.id)
        assertEquals(c, intent.conversationId)
        await("record removed after the message was saved") { inner.read(id) == null }
        assertEquals(ComposerView(c, "", null), r.manager.state.value.composer)
        assertEquals(listOf("hello there"), requests.flatMap { it.messages }.filter { it.role == ChatRole.USER }.map { it.text })
    }

    @Test fun aRefusedSendPutsTheTextBackAndNeverWritesAnIntent() = runBlocking {
        hold.set(true)
        val r = rig()
        val c = r.ready()
        r.type(c, "one")
        assertEquals(SendResult.ACCEPTED, r.coordinator.send())
        r.until { it.generating }
        val second = r.type(c, "two")
        assertEquals(SendResult.BUSY, r.coordinator.send())
        assertEquals(ComposerView(c, "two", second), r.manager.state.value.composer)
        assertTrue("no intent was written for the refused text", draftStore.written.none { it.text == "two" && it.sendIntent != null })
        release.complete(Unit)
        Unit
    }

    @Test fun anEmptySendDoesNothing() = runBlocking {
        val r = rig()
        r.ready()
        assertEquals(SendResult.EMPTY, r.coordinator.send())
        assertEquals(0, draftStore.writeAttempts.get())
    }

    @Test fun aMessageThatCannotBeSavedReturnsTheDraftAndResendingAddsExactlyOneMessage() = runBlocking {
        val r = rig()
        val c = r.ready()
        val id = r.type(c, "keep me")
        chats.failSave = true
        assertEquals(SendResult.ACCEPTED, r.coordinator.send())
        await("draft returned to the list") { r.manager.state.value.items.any { it.id == id } }
        assertEquals(SendNoticeProbe.NOT_SENT_KEPT, SendNoticeProbe.of(r.manager))
        assertTrue(chats.load(c) == null || chats.load(c)!!.messages.isEmpty())
        assertEquals("keep me", (inner.read(id) as StoredDraft.Readable).record.text.also { await("saved without intent") { (inner.read(id) as StoredDraft.Readable).record.sendIntent == null } })
        chats.failSave = false
        r.until { !it.generating }
        // Resend: bind the same draft into this conversation and send again.
        assertEquals(TransferResult.Done, r.coordinator.restoreIntoOriginal(id))
        assertEquals(SendResult.ACCEPTED, r.coordinator.send())
        r.until { s -> s.conversation.messages.any { it.role == ChatRole.USER } }
        assertEquals(1, chats.load(c)!!.messages.count { it.role == ChatRole.USER })
    }

    private object SendNoticeProbe {
        val NOT_SENT_KEPT = SendNotice.NOT_SENT_KEPT
        fun of(m: DraftManager) = m.state.value.sendNotice
    }

    // ------------------------------------------------------------------ switching

    @Test fun newChatParksTheBoxAndTheNewChatStartsEmpty() = runBlocking {
        val r = rig()
        val c = r.ready()
        val id = r.type(c, "unsent thought")
        r.runner.newChat()
        val next = r.until { it.conversation.id != c }.conversation.id
        await("composer follows") { r.manager.state.value.composer.conversationId == next }
        assertEquals(ComposerView(next, "", null), r.manager.state.value.composer)
        val item = r.manager.state.value.items.single()
        assertEquals(id, item.id)
        assertEquals(c, item.originalConversationId)
        assertTrue("the placeholder-id chat was never saved as a conversation", chatDir.listFiles()!!.isEmpty())
    }

    @Test fun openingAChatFromHistoryParksTheBoxAndNeverCarriesTheTextOver() = runBlocking {
        seedChat("old")
        val r = rig()
        val c = r.ready()
        val id = r.type(c, "typed in the fresh chat")
        r.openAndWait("old")
        assertEquals(ComposerView("old", "", null), r.manager.state.value.composer)
        assertEquals(listOf(id), r.manager.state.value.items.map { it.id })
        assertEquals("hello old", r.runner.state.value.conversation.messages.single().text)
    }

    @Test fun deletingTheActiveConversationKeepsItsDraftAndDeletesNothingElse() = runBlocking {
        seedChat("old")
        seedChat("other")
        val r = rig()
        r.ready()
        r.openAndWait("old")
        val id = r.type("old", "draft in old")
        r.runner.delete("old")
        r.until { it.conversation.id != "old" }
        await("composer follows") { r.manager.state.value.composer.conversationId == r.runner.state.value.conversation.id }
        assertNull(chats.load("old"))
        assertTrue(chats.load("other") != null)
        assertEquals(listOf(id), r.manager.state.value.items.map { it.id })
        assertEquals("draft in old", (inner.read(id) as StoredDraft.Readable).record.text)
        assertEquals("an unsent draft does not keep a deleted chat alive", null, chats.load("old"))
    }

    // ------------------------------------------------------------------ paste (W2) and restore (W3)

    @Test fun pasteIntoANewChatBindsTheSameRecordAndLeavesEveryConversationUntouched() = runBlocking {
        seedChat("old")
        val r = rig()
        val c = r.ready()
        val id = r.type(c, "draft text")
        r.openAndWait("old")
        val before = chatBytes()
        val files = draftDir.draftFiles().map { it.name }
        assertEquals(TransferResult.Done, r.coordinator.pasteIntoNewChat(id))
        val s = r.runner.state.value
        assertTrue("a new, empty chat", s.conversation.isEmpty)
        assertNotEquals("old", s.conversation.id)
        assertEquals(ComposerView(s.conversation.id, "draft text", id), r.manager.state.value.composer)
        assertEquals("no copy was made", files, draftDir.draftFiles().map { it.name })
        assertEquals("no conversation changed and the new empty chat was not saved", before, chatBytes())
        assertTrue("pasting sends nothing", requests.isEmpty())
    }

    @Test fun pasteReusesTheCurrentChatWhenItIsAlreadyFreshAndEmpty() = runBlocking {
        seedChat("old")
        val r = rig()
        val c = r.ready()
        val id = r.type(c, "to paste")
        r.openAndWait("old")
        r.runner.newChat()
        val fresh = r.until { it.conversation.id != "old" }.conversation.id
        await("composer follows") { r.manager.state.value.composer.conversationId == fresh }
        val created = ids.get()
        assertEquals(TransferResult.Done, r.coordinator.pasteIntoNewChat(id))
        assertEquals("no extra chat was created", fresh, r.runner.state.value.conversation.id)
        assertEquals("to paste", r.manager.state.value.composer.text)
        assertEquals(created, ids.get())
    }

    @Test fun pasteParksWhateverIsAlreadyInTheBoxFirst() = runBlocking {
        seedChat("old")
        val r = rig()
        val c = r.ready()
        val d1 = r.type(c, "draft one")
        r.openAndWait("old")
        val d2 = r.type("old", "typing in old")
        assertEquals(TransferResult.Done, r.coordinator.pasteIntoNewChat(d1))
        assertEquals("draft one", r.manager.state.value.composer.text)
        val parked = r.manager.state.value.items.single()
        assertEquals(d2, parked.id)
        assertEquals("typing in old", parked.preview)
    }

    @Test fun restoreOpensTheOriginalConversationAndBindsTheSameRecordWithoutSending() = runBlocking {
        seedChat("old")
        seedChat("other")
        val r = rig()
        r.ready()
        r.openAndWait("old")
        val id = r.type("old", "unfinished reply")
        r.openAndWait("other")
        val before = chatBytes()
        assertEquals(TransferResult.Done, r.coordinator.restoreIntoOriginal(id))
        assertEquals("old", r.runner.state.value.conversation.id)
        assertEquals(ComposerView("old", "unfinished reply", id), r.manager.state.value.composer)
        assertEquals(before, chatBytes())
        assertTrue("restore sends nothing", requests.isEmpty())
        assertEquals(1, draftDir.draftFiles().size)
    }

    @Test fun restoreWhileAlreadyInTheOriginalConversationJustBinds() = runBlocking {
        seedChat("old")
        val r = rig()
        r.ready()
        r.openAndWait("old")
        val id = r.type("old", "same chat")
        r.runner.newChat()
        r.until { it.conversation.id != "old" }
        // The collector sees state changes asynchronously; wait until the draft is really parked before going back.
        await("draft parked") { r.manager.state.value.items.any { it.id == id } }
        r.openAndWait("old")
        assertEquals(TransferResult.Done, r.coordinator.restoreIntoOriginal(id))
        assertEquals("same chat", r.manager.state.value.composer.text)
    }

    @Test fun restoreIsRefusedAndNothingChangesWhenTheOriginalConversationCannotBeOpened() = runBlocking {
        val r = rig()
        val c = r.ready() // a fresh chat that was never saved: it has an id but no file
        val id = r.type(c, "draft of an unsaved chat")
        r.runner.newChat()
        val next = r.until { it.conversation.id != c }.conversation.id
        await("composer follows") { r.manager.state.value.composer.conversationId == next }
        val result = r.coordinator.restoreIntoOriginal(id)
        assertEquals(TransferResult.Refused(DraftMessages.RESTORE_FAILED), result)
        assertEquals(next, r.runner.state.value.conversation.id)
        assertEquals(listOf(id), r.manager.state.value.items.map { it.id })
        // Paste still works for such a draft.
        assertEquals(TransferResult.Done, r.coordinator.pasteIntoNewChat(id))
        assertEquals("draft of an unsaved chat", r.manager.state.value.composer.text)
    }

    @Test fun pasteAndRestoreAreRefusedWhileAReplyIsBeingGenerated() = runBlocking {
        hold.set(true)
        seedChat("old")
        val r = rig()
        val c = r.ready()
        val id = r.type(c, "waiting")
        r.openAndWait("old")
        r.type("old", "go")
        assertEquals(SendResult.ACCEPTED, r.coordinator.send())
        r.until { it.generating }
        assertEquals(TransferResult.Refused(DraftMessages.BUSY), r.coordinator.pasteIntoNewChat(id))
        assertEquals(TransferResult.Refused(DraftMessages.BUSY), r.coordinator.restoreIntoOriginal(id))
        assertEquals(listOf(id), r.manager.state.value.items.map { it.id })
        release.complete(Unit)
        Unit
    }

    @Test fun anUnreadableDraftCanOnlyBeDiscardedNeverPastedOrRestored() = runBlocking {
        File(draftDir, "broken.draft").writeBytes(byteArrayOf(5, 5))
        val r = rig()
        r.ready()
        val item = r.manager.state.value.items.single()
        assertFalse(item.canBind)
        assertEquals(TransferResult.Refused(DraftMessages.UNREADABLE), r.coordinator.pasteIntoNewChat("broken"))
        assertEquals(DiscardResult.DISCARDED, r.coordinator.discard("broken"))
        assertTrue(draftDir.draftFiles().isEmpty())
    }

    // ------------------------------------------------------------------ privacy and no automatic send

    @Test fun noDraftTextReachesTheProviderUnlessItIsSent() = runBlocking {
        val r = rig()
        val c = r.ready()
        r.type(c, "secret one")
        r.runner.newChat()
        val c2 = r.until { it.conversation.id != c }.conversation.id
        await("composer follows") { r.manager.state.value.composer.conversationId == c2 }
        r.type(c2, "secret two")
        r.runner.newChat()
        val c3 = r.until { it.conversation.id != c2 }.conversation.id
        await("composer follows") { r.manager.state.value.composer.conversationId == c3 }
        r.type(c3, "visible message")
        assertEquals(SendResult.ACCEPTED, r.coordinator.send())
        r.until { s -> s.conversation.messages.any { it.role == ChatRole.ASSISTANT } }
        val everythingSent = requests.flatMap { it.messages }.joinToString(" ") { it.text }
        assertTrue(everythingSent.contains("visible message"))
        assertFalse(everythingSent.contains("secret"))
        assertEquals(2, r.manager.state.value.items.size)
    }

    @Test fun aRecoveredDraftIsListedAfterRelaunchAndNeverSentOnItsOwn() = runBlocking {
        val first = rig(prefix = "a")
        val c = first.ready()
        first.type(c, "recovered after the process died")
        // The process dies. A new runner, manager and coordinator start from what is on disk.
        val second = rig(prefix = "b")
        second.ready()
        await("recovered draft listed") { second.manager.state.value.items.isNotEmpty() }
        assertEquals("recovered after the process died", second.manager.state.value.items.single().preview)
        assertEquals(ComposerView(second.runner.state.value.conversation.id, "", null), second.manager.state.value.composer)
        second.manager.flush()
        second.manager.awaitWrites()
        assertTrue("nothing was sent", requests.isEmpty())
        assertTrue("no conversation was created or changed", chatDir.listFiles()!!.isEmpty())
    }

    @Test fun restoreStartupStillBindsTheComposerToTheRestoredConversation() = runBlocking {
        seedChat("old")
        val r = rig(StartupMode.Restore("old"))
        assertEquals("old", r.ready())
        assertEquals("old", r.manager.state.value.composer.conversationId)
    }

    @Test fun aSeriesOfDraftOperationsNeverChangesAnyConversationFile() = runBlocking {
        seedChat("old")
        seedChat("other")
        val before = chatBytes()
        val r = rig()
        val c = r.ready()
        val a = r.type(c, "one")
        r.openAndWait("old")
        val b = r.type("old", "two")
        r.runner.newChat()
        val n = r.until { it.conversation.id != "old" }.conversation.id
        await("composer follows") { r.manager.state.value.composer.conversationId == n }
        r.coordinator.pasteIntoNewChat(a)
        r.coordinator.restoreIntoOriginal(b)
        r.coordinator.discard(a.takeIf { r.manager.state.value.items.any { it.id == a } } ?: "none")
        r.manager.flush()
        r.manager.awaitWrites()
        assertEquals(before, chatBytes())
    }

    // ------------------------------------------------------------------ DM-01 S1 correction: uncertain send intent

    private fun seedUncertain(id: String, conv: String, messageId: String, text: String = "maybe already sent") {
        inner.write(DraftRecord(id, conv, conv, 1, 2, 4, text, SendIntent(messageId, conv, 3)))
    }

    @Test fun anUncertainDraftIsRefusedByPasteAndRestoreAndNothingReachesTheProviderOrTheChat() = runBlocking {
        seedUncertain("u1", "ghost", "M-x")
        val r = rig()
        val c = r.ready()
        await("listed as uncertain") { r.manager.state.value.items.singleOrNull()?.status == DraftStatus.CANNOT_VERIFY }
        val chatsBefore = chatBytes()
        assertEquals(TransferResult.Refused(DraftMessages.SEND_UNCERTAIN), r.coordinator.pasteIntoNewChat("u1"))
        assertEquals(TransferResult.Refused(DraftMessages.SEND_UNCERTAIN), r.coordinator.restoreIntoOriginal("u1"))
        assertEquals(c, r.runner.state.value.conversation.id)
        assertEquals(ComposerView(c, "", null), r.manager.state.value.composer)
        assertTrue(requests.isEmpty())
        assertEquals(chatsBefore, chatBytes())
        assertEquals("the draft is still recoverable", "maybe already sent", (inner.read("u1") as StoredDraft.Readable).record.text)
        // Send with an empty box does nothing either.
        assertEquals(SendResult.EMPTY, r.coordinator.send())
        assertTrue(requests.isEmpty())
    }

    @Test fun anExplicitPasteAnywayOnlyFillsTheBoxAndNothingIsSentOrSaved() = runBlocking {
        seedUncertain("u1", "ghost", "M-x")
        val r = rig()
        val c = r.ready()
        await("listed as uncertain") { r.manager.state.value.items.singleOrNull()?.status == DraftStatus.CANNOT_VERIFY }
        val chatsBefore = chatBytes()
        assertEquals(TransferResult.Done, r.coordinator.pasteIntoNewChat("u1", acknowledgeUnverified = true))
        assertEquals(ComposerView(c, "maybe already sent", "u1"), r.manager.state.value.composer)
        assertTrue(requests.isEmpty())
        assertEquals(chatsBefore, chatBytes())
    }

    @Test fun retryingFromTheCoordinatorClearsAnUncertainDraftOnceTheConversationLoadsWithTheMessage() = runBlocking {
        seedUncertain("u1", "ghost", "m-ghost")
        val r = rig()
        r.ready()
        await("listed as uncertain") { r.manager.state.value.items.singleOrNull()?.status == DraftStatus.CANNOT_VERIFY }
        seedChat("ghost") // the conversation is readable now and holds message m-ghost
        r.coordinator.retry()
        await("sent draft cleared") { r.manager.state.value.items.isEmpty() && inner.read("u1") == null }
        assertEquals(InfoNotice.SENT_DRAFT_CLEARED, r.manager.state.value.infoNotice)
        assertTrue(requests.isEmpty())
    }

    @Test fun retryingFromTheCoordinatorReleasesAnUncertainDraftWhoseMessageIsAbsent() = runBlocking {
        seedUncertain("u1", "ghost", "M-never-saved")
        val r = rig()
        r.ready()
        await("listed as uncertain") { r.manager.state.value.items.singleOrNull()?.status == DraftStatus.CANNOT_VERIFY }
        seedChat("ghost")
        r.coordinator.retry()
        await("ready") { r.manager.state.value.items.singleOrNull()?.status == DraftStatus.READY }
        assertEquals(TransferResult.Done, r.coordinator.pasteIntoNewChat("u1"))
        assertTrue(requests.isEmpty())
    }

    @Test fun aFailedLoadOfTheStoreIsRetriedByTheCoordinatorAndTheDraftsReturn() = runBlocking {
        inner.write(DraftRecord("k1", "c1", "c1", 1, 2, 1, "kept text", null))
        draftStore.failList = IOException("injected")
        val r = rig()
        withTimeout(5000) { r.runner.state.first { it.loaded } }
        await("failure published") { r.manager.state.value.loadFailed }
        assertTrue(r.manager.state.value.items.isEmpty())
        draftStore.failList = null
        r.coordinator.retry()
        await("recovered") { r.manager.state.value.items.map { it.preview } == listOf("kept text") }
        assertFalse(r.manager.state.value.loadFailed)
    }
}
