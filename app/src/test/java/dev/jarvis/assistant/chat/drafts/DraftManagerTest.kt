package dev.jarvis.assistant.chat.drafts

import dev.jarvis.assistant.ai.ChatRole
import dev.jarvis.assistant.chat.Conversation
import dev.jarvis.assistant.chat.PENDING_ID
import dev.jarvis.assistant.chat.StoredMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Layer: the real [DraftManager] on the real [FileDraftStore] with a fake cipher, on real threads. Waits poll for a
 * state; none relies on a fixed sleep to make a positive assertion. Nothing here touches Android.
 */
class DraftManagerTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val dir: File = Files.createTempDirectory("dm").toFile()
    private val crypto = FakeCrypto()
    private val inner = FileDraftStore(dir, crypto)
    private val store = ControlledStore(inner)
    private val ids = AtomicInteger(0)
    private val convs = ConcurrentHashMap<String, Conversation>()

    @After fun tearDown() = scope.cancel()

    private fun manager(
        pause: Long = 20,
        maxUnsaved: Long = 100,
        retries: List<Long> = listOf(5, 5, 5),
        notice: Long = 60,
        s: DraftStore = store,
        prefix: String = "d",
        lookup: ConversationLookup = ConversationLookup { convs[it] },
    ) = DraftManager(
        s, scope, Dispatchers.IO, lookup,
        newId = { "$prefix-${ids.incrementAndGet()}" },
        pauseMs = pause, maxUnsavedMs = maxUnsaved, retryDelaysMs = retries, noticeMs = notice,
    )

    private fun DraftManager.items() = state.value.items
    private fun diskText(id: String) = (inner.read(id) as? StoredDraft.Readable)?.record?.text
    private fun diskRecord(id: String) = (inner.read(id) as? StoredDraft.Readable)?.record
    private fun started(m: DraftManager): DraftManager { m.start(); await("store loaded") { m.state.value.loaded }; return m }

    /** Types [text] and waits until a completed write has covered it. */
    private fun typeAndSave(m: DraftManager, conv: String, text: String): String {
        m.edit(conv, text)
        val id = m.state.value.composer.draftId!!
        m.flush()
        await("write of '$text'") { diskText(id) == text }
        return id
    }

    private fun conversationWith(id: String, vararg messageIds: String) {
        convs[id] = Conversation(id, "t", 1, 2, messageIds.map { StoredMessage(it, ChatRole.USER, "m", timeMillis = 1) })
    }

    // ------------------------------------------------------------------ creating and autosaving

    @Test fun theFirstNonBlankTextCreatesOneBoundDraftThatIsWrittenAfterThePause() {
        val m = manager()
        m.edit("c1", "hello")
        val c = m.state.value.composer
        assertEquals("hello", c.text)
        assertEquals("d-1", c.draftId)
        assertTrue("a draft bound to the box is not listed", m.items().isEmpty())
        await("autosave") { diskText("d-1") == "hello" }
        assertEquals("c1", diskRecord("d-1")!!.originalConversationId)
        assertEquals("c1", diskRecord("d-1")!!.lastConversationId)
    }

    @Test fun blankTextCreatesNoDraftAndWritesNothing() = runBlocking {
        val m = manager()
        m.edit("c1", "   \n ")
        assertNull(m.state.value.composer.draftId)
        m.flush()
        m.awaitWrites()
        assertEquals(0, store.writeAttempts.get())
        assertTrue(dir.draftFiles().isEmpty())
    }

    @Test fun aDraftIsNeverLongerThanTheComposerLimit() {
        val m = manager()
        m.edit("c1", "x".repeat(MAX_DRAFT_CHARS + 500))
        assertEquals(MAX_DRAFT_CHARS, m.state.value.composer.text.length)
    }

    @Test fun editsBeforeARealConversationIsShownAreIgnored() = runBlocking {
        val m = manager()
        m.edit(PENDING_ID, "typed too early")
        assertEquals("", m.state.value.composer.text)
        assertNull(m.state.value.composer.draftId)
        m.flush()
        m.awaitWrites()
        assertEquals(0, store.writeAttempts.get())
    }

    @Test fun continuousTypingStillWritesWithinTheMaximumWindow() {
        // The pause (400 ms) never elapses because an edit arrives every 10 ms; only the 100 ms maximum can cause a write.
        val m = manager(pause = 400, maxUnsaved = 100)
        var i = 0
        await("a write while typing continues") { m.edit("c1", "t${i++}"); Thread.sleep(10); store.written.isNotEmpty() }
        assertTrue(store.written.first().text.startsWith("t"))
    }

    // ------------------------------------------------------------------ switching (I2, I3, I4)

    @Test fun switchingParksTheDraftAtOnceWithoutWaitingForTheWriteAndTheBoxIsEmptyForTheNewChat() {
        val gate = ControlledStore.Gate()
        store.gate = gate
        val m = manager()
        m.edit("c1", "parked text")
        m.onConversationChanged("c2") // returns while the write is still held back
        val s = m.state.value
        assertEquals(ComposerView("c2", "", null), s.composer)
        val item = s.items.single()
        assertEquals("parked text", item.preview)
        assertEquals("c1", item.originalConversationId)
        assertEquals(DraftStatus.UNSAVED, item.status)
        assertTrue("the write is really in flight", gate.entered.await(5, TimeUnit.SECONDS))
        assertTrue(dir.draftFiles().isEmpty())
        gate.release.countDown()
        await("completed write") { m.items().single().status == DraftStatus.READY }
        assertEquals("parked text", diskText("d-1"))
    }

    @Test fun anEditForAnotherConversationParksTheOldBoxFirstSoTextNeverFollowsASwitch() {
        val m = manager()
        m.edit("c1", "one")
        m.edit("c2", "two")
        val s = m.state.value
        assertEquals("two", s.composer.text)
        assertNotEquals("d-1", s.composer.draftId)
        assertEquals(listOf("one"), s.items.map { it.preview })
        assertEquals("c1", s.items.single().originalConversationId)
        assertEquals("c2", diskRecordLater(s.composer.draftId!!).originalConversationId)
    }

    private fun diskRecordLater(id: String): DraftRecord {
        await("record $id on disk") { diskRecord(id) != null }
        return diskRecord(id)!!
    }

    @Test fun multipleDraftsStayIndependentEvenInTheSameConversation() {
        val m = manager()
        m.edit("c1", "a")
        m.onConversationChanged("c2")
        m.edit("c2", "b")
        m.onConversationChanged("c1")
        m.edit("c1", "c") // back in c1 the box was empty: a NEW draft, not a revival of the first one
        m.onConversationChanged("c3")
        val items = m.items()
        assertEquals(3, items.size)
        assertEquals(setOf("a", "b", "c"), items.map { it.preview }.toSet())
        assertEquals(3, items.map { it.id }.toSet().size)
        assertEquals(listOf("c1", "c1", "c2"), items.map { it.originalConversationId!! }.sorted())
        m.flush()
        await("three files") { dir.draftFiles().size == 3 && items.all { diskText(it.id) == it.preview } }
    }

    @Test fun conversationChangesBeforeALoadedConversationDoNotParkAnything() {
        val m = manager()
        m.onConversationChanged(PENDING_ID)
        m.onConversationChanged("c1")
        assertEquals("c1", m.state.value.composer.conversationId)
        assertTrue(m.items().isEmpty())
    }

    // ------------------------------------------------------------------ failed writes (A12, 4B-3)

    @Test fun aFailedWriteKeepsTheTextRetriesInABoundedRoundAndThenSaysSoWithoutWritingPlainText() = runBlocking {
        store.failWrites = true
        val m = manager(retries = listOf(5, 5, 5))
        m.edit("c1", "do not lose me")
        await("failure notice") { m.state.value.saveNotice == SaveNotice.FAILED }
        m.awaitWrites()
        assertEquals("one attempt plus three retries", 4, store.writeAttempts.get())
        assertEquals("the text is still in the box", "do not lose me", m.state.value.composer.text)
        assertTrue("nothing at all on disk, in plain text or otherwise", dir.walkTopDown().none { it.isFile })
        // The round is over: nothing is retried until asked.
        m.awaitWrites()
        assertEquals(4, store.writeAttempts.get())
    }

    @Test fun retryStartsANewRoundAndASuccessClearsTheNoticeAfterABriefSavedMessage() = runBlocking {
        store.failWrites = true
        val m = manager()
        val id = run { m.edit("c1", "keep"); m.state.value.composer.draftId!! }
        await("failure notice") { m.state.value.saveNotice == SaveNotice.FAILED }
        store.failWrites = false
        m.retryNow()
        await("saved") { diskText(id) == "keep" }
        await("brief saved message") { m.state.value.saveNotice == SaveNotice.SAVED }
        await("message gone") { m.state.value.saveNotice == null }
    }

    @Test fun aSwitchWhileTheSaveIsFailingKeepsTheUnsavedTextListedAndPasteUsesTheMemoryCopy() = runBlocking {
        store.failWrites = true
        val m = manager()
        m.edit("c1", "unsaved but kept")
        m.onConversationChanged("c2")
        await("failure notice") { m.state.value.saveNotice == SaveNotice.FAILED }
        val item = m.items().single()
        assertEquals(DraftStatus.SAVE_FAILED, item.status)
        assertEquals("unsaved but kept", item.preview)
        // I5: bound from the in-memory copy because no completed write covers it.
        assertEquals(BindCheck.Ok, m.verifyBindable(item.id))
        assertEquals(BindCheck.Ok, m.bind(item.id, "c2"))
        assertEquals("unsaved but kept", m.state.value.composer.text)
    }

    @Test fun everyRetryWritesTheNewestTextNeverTheSnapshotThatFailed() = runBlocking {
        store.failWrites = true
        val m = manager(retries = listOf(1))
        m.edit("c1", "v1")
        await("first failure round") { m.state.value.saveNotice == SaveNotice.FAILED }
        m.edit("c1", "v2")
        m.edit("c1", "v3")
        store.failWrites = false
        m.retryNow()
        val id = m.state.value.composer.draftId!!
        await("newest text on disk") { diskText(id) == "v3" }
        m.awaitWrites()
        await("write recorded by the test store") { store.written.isNotEmpty() }
        assertEquals("only the newest text was ever written", listOf("v3"), store.written.map { it.text })
    }

    // ------------------------------------------------------------------ stale writes and removal races (I7)

    @Test fun anOlderWriteNeverOverwritesANewerRevision() = runBlocking {
        val gate = ControlledStore.Gate()
        store.gate = gate
        val m = manager()
        m.edit("c1", "v1")
        m.flush()
        assertTrue(gate.entered.await(5, TimeUnit.SECONDS)) // the rev-1 write is held
        m.edit("c1", "v2")
        m.edit("c1", "v3")
        gate.release.countDown()
        val id = m.state.value.composer.draftId!!
        await("newest text on disk") { diskText(id) == "v3" }
        m.awaitWrites()
        val revisions = store.written.map { it.revision }
        assertEquals("revisions only ever go up", revisions.sorted(), revisions)
        assertEquals("v3", diskText(id))
        assertEquals(3L, diskRecord(id)!!.revision)
    }

    @Test fun aLateWriteCannotRecreateADiscardedDraft() = runBlocking {
        val gate = ControlledStore.Gate()
        store.gate = gate
        val m = manager()
        m.edit("c1", "to be discarded")
        m.onConversationChanged("c2") // parks it and starts a write that is held at the gate
        assertTrue(gate.entered.await(5, TimeUnit.SECONDS))
        assertEquals(DiscardResult.DISCARDED, m.discard("d-1"))
        assertTrue(m.items().isEmpty())
        gate.release.countDown() // the late write now reaches the store
        m.awaitWrites()
        assertTrue("the late write was dropped", store.results.any { it == WriteResult.Dropped(DropReason.REMOVED) })
        assertTrue(dir.draftFiles().isEmpty())
        assertNull(inner.read("d-1"))
    }

    @Test fun aFailedDiscardKeepsTheDraftListedAndItsTextSafe() = runBlocking {
        val m = manager()
        val id = typeAndSave(m, "c1", "stay")
        m.onConversationChanged("c2")
        store.failRemoves = true
        assertEquals(DiscardResult.FAILED, m.discard(id))
        assertEquals("stay", m.items().single().preview)
        assertEquals("stay", diskText(id))
    }

    @Test fun discardTouchesOnlyThatRecordAndNeverAConversation() = runBlocking {
        val chats = Files.createTempDirectory("chats").toFile()
        File(chats, "c1.json").writeText("conversation c1")
        val m = manager()
        val a = typeAndSave(m, "c1", "A")
        m.onConversationChanged("c2")
        val b = typeAndSave(m, "c2", "B")
        m.onConversationChanged("c3")
        assertEquals(DiscardResult.DISCARDED, m.discard(a))
        assertNull(inner.read(a))
        assertEquals("B", diskText(b))
        assertEquals(listOf("B"), m.items().map { it.preview })
        assertEquals("conversation c1", File(chats, "c1.json").readText())
    }

    @Test fun aBoundDraftCannotBeDiscardedFromTheList() = runBlocking {
        val m = manager()
        val id = typeAndSave(m, "c1", "in the box")
        assertEquals(DiscardResult.REFUSED, m.discard(id))
        assertEquals("in the box", diskText(id))
    }

    // ------------------------------------------------------------------ clearing by hand (I8)

    @Test fun clearingTheBoxByHandRemovesItsRecordAfterThePauseAndTheNextTextGetsANewId() {
        val m = manager()
        val id = typeAndSave(m, "c1", "gone soon")
        m.edit("c1", "")
        await("record removed") { inner.read(id) == null }
        assertNull(m.state.value.composer.draftId)
        m.edit("c1", "fresh")
        assertNotEquals("a draft id is never reused", id, m.state.value.composer.draftId)
    }

    @Test fun typingAgainBeforeThePauseRemovesNothing() = runBlocking {
        val m = manager(pause = 600)
        val id = typeAndSave(m, "c1", "first")
        m.edit("c1", "")
        m.edit("c1", "second") // before the 600 ms pause: the removal is cancelled
        assertEquals(id, m.state.value.composer.draftId)
        m.flush()
        await("second text saved over the same record") { diskText(id) == "second" }
        assertEquals(1, dir.draftFiles().size)
    }

    @Test fun clearingAndThenSwitchingRemovesTheRecordAtOnce() {
        val m = manager(pause = 5_000)
        val id = typeAndSave(m, "c1", "x")
        m.edit("c1", "")
        m.onConversationChanged("c2")
        await("record removed without waiting for the pause") { inner.read(id) == null }
        assertTrue(m.items().isEmpty())
    }

    // ------------------------------------------------------------------ recovery after process death

    @Test fun afterProcessDeathEveryDraftIsParkedAndListedAndNothingIsBound() {
        val first = manager(prefix = "a")
        val a = typeAndSave(first, "c1", "first draft")
        first.onConversationChanged("c2")
        val b = typeAndSave(first, "c2", "second draft")
        // The process dies here: only what is on disk remains.
        val second = started(manager(prefix = "b"))
        val s = second.state.value
        assertEquals(setOf(a, b), s.items.map { it.id }.toSet())
        assertTrue(s.items.all { it.status == DraftStatus.READY })
        assertEquals(ComposerView(null, "", null), s.composer)
        assertEquals(setOf("first draft", "second draft"), s.items.map { it.preview }.toSet())
    }

    @Test fun aFreshLaunchNeverSendsAnythingBecauseTheManagerHasNoSendOfItsOwn() {
        val m = started(manager())
        assertTrue(m.items().isEmpty())
        // The only send hooks are the Handle callbacks, which exist only after beginSend on a bound, non-blank box.
        assertNull(m.beginSend("c1"))
    }

    // ------------------------------------------------------------------ unreadable drafts (A4, O14)

    @Test fun anUnreadableDraftIsKeptListedAndOffersOnlyDiscard() = runBlocking {
        File(dir, "broken.draft").writeBytes(byteArrayOf(1, 2, 3))
        val m = started(manager())
        val item = m.items().single()
        assertEquals("broken", item.id)
        assertEquals(DraftStatus.UNREADABLE, item.status)
        assertFalse(item.canBind)
        assertEquals(BindCheck.Refused(Refusal.UNREADABLE), m.verifyBindable("broken"))
        assertEquals(BindCheck.Refused(Refusal.UNREADABLE), m.bind("broken", "c1"))
        assertTrue("starting never deletes it", File(dir, "broken.draft").exists())
        assertEquals(DiscardResult.DISCARDED, m.discard("broken"))
        assertFalse(File(dir, "broken.draft").exists())
    }

    @Test fun aKeyThatIsOnlyUnavailableForNowIsRetriedLaterAndTheDraftBecomesReadable() {
        val first = manager()
        val id = typeAndSave(first, "c1", "later")
        crypto.decryptFails = DraftKeyUnavailableException("keystore busy")
        val m = started(manager(prefix = "b"))
        assertEquals(DraftStatus.UNREADABLE_LATER, m.items().single().status)
        crypto.decryptFails = null
        m.retryUnreadable()
        await("readable again") { m.items().singleOrNull()?.status == DraftStatus.READY }
        assertEquals("later", m.items().single().preview)
        assertEquals(id, m.items().single().id)
    }

    @Test fun aRecordThatBecomesUnreadableIsCaughtWhenPasteReadsItAgain() = runBlocking {
        val m = manager()
        val id = typeAndSave(m, "c1", "was fine")
        m.onConversationChanged("c2")
        File(dir, "$id.draft").writeBytes(byteArrayOf(7, 7, 7)) // damaged after it was last read
        assertEquals(BindCheck.Refused(Refusal.UNREADABLE), m.verifyBindable(id))
        assertEquals(DraftStatus.UNREADABLE, m.items().single().status)
        assertEquals("", m.state.value.composer.text)
    }

    // ------------------------------------------------------------------ binding (paste and restore)

    @Test fun pasteBindsTheSameRecordInsteadOfCopyingAndLaterEditsContinueTheRevisionCounter() = runBlocking {
        val m = manager()
        val id = typeAndSave(m, "c1", "original text")
        m.onConversationChanged("c2")
        val revisionBefore = diskRecord(id)!!.revision
        val attemptsBefore = store.writeAttempts.get()
        assertEquals(BindCheck.Ok, m.verifyBindable(id))
        assertEquals(BindCheck.Ok, m.bind(id, "c2"))
        assertEquals(ComposerView("c2", "original text", id), m.state.value.composer)
        assertTrue("bound, so no longer listed", m.items().isEmpty())
        assertEquals("no new record was created", listOf("$id.draft"), dir.draftFiles().map { it.name })
        assertEquals("binding writes nothing", attemptsBefore, store.writeAttempts.get())
        m.edit("c2", "original text, edited")
        m.flush()
        await("same record, higher revision") { diskText(id) == "original text, edited" }
        assertTrue(diskRecord(id)!!.revision > revisionBefore)
        assertEquals("c1", diskRecord(id)!!.originalConversationId) // never changed
        assertEquals("c2", diskRecord(id)!!.lastConversationId)
    }

    @Test fun pasteParksTextAlreadyInTheBoxFirstSoNothingIsOverwrittenOrMerged() = runBlocking {
        val m = manager()
        val d1 = typeAndSave(m, "c1", "draft one")
        m.onConversationChanged("c2")
        m.edit("c2", "typing now")
        val d2 = m.state.value.composer.draftId!!
        assertEquals(BindCheck.Ok, m.bind(d1, "c2"))
        assertEquals("exactly the draft's text, not merged", "draft one", m.state.value.composer.text)
        assertEquals(d1, m.state.value.composer.draftId)
        val parked = m.items().single()
        assertEquals(d2, parked.id)
        assertEquals("typing now", parked.preview)
    }

    @Test fun aDraftIsRefusedWhenItIsAlreadyBoundOrBeingSent() = runBlocking {
        val m = manager()
        val id = typeAndSave(m, "c1", "mine")
        assertEquals(BindCheck.Refused(Refusal.NOT_PARKED), m.bind(id, "c1"))
        val handle = m.beginSend("c1")!!
        assertEquals(BindCheck.Refused(Refusal.SENDING), m.bind(id, "c1"))
        assertEquals(BindCheck.Refused(Refusal.SENDING), m.verifyBindable(id))
        handle.abort()
        assertEquals("the draft is back in the box", "mine", m.state.value.composer.text)
    }

    @Test fun bindingToThePlaceholderConversationIsRefused() {
        val m = manager()
        val id = typeAndSave(m, "c1", "x")
        m.onConversationChanged("c2")
        assertEquals(BindCheck.Refused(Refusal.NO_CONVERSATION), m.bind(id, PENDING_ID))
    }

    // ------------------------------------------------------------------ sending (A6, A11, A13, I9)

    @Test fun beginSendEmptiesTheBoxHidesTheDraftWritesTheIntentFirstAndRemovesTheRecordOnlyAfterTheMessageIsSaved() = runBlocking {
        val m = manager()
        val id = typeAndSave(m, "c1", "hello world")
        val h = m.beginSend("c1")!!
        assertEquals(ComposerView("c1", "", null), m.state.value.composer)
        assertTrue("an open send is not listed", m.items().isEmpty())
        h.beforeSave()
        val intent = diskRecord(id)!!.sendIntent!!
        assertEquals(h.messageId, intent.messageId)
        assertEquals("c1", intent.conversationId)
        assertEquals("the record still holds the text until the message is saved", "hello world", diskText(id))
        h.saved()
        await("record removed") { inner.read(id) == null }
        assertEquals(SendNotice.SENT, m.state.value.sendNotice)
        await("brief Sent. clears") { m.state.value.sendNotice == null }
    }

    @Test fun twoSendsOfTheSameTextGetDifferentMessageIds() {
        val m = manager()
        typeAndSave(m, "c1", "same")
        val first = m.beginSend("c1")!!
        typeAndSave(m, "c1", "same")
        val second = m.beginSend("c1")!!
        assertNotEquals(first.messageId, second.messageId)
    }

    @Test fun ifTheIntentCannotBeWrittenTheSendGoesOnAndTheRecordIsStillRemovedOnceSaved() = runBlocking {
        val m = manager()
        val id = typeAndSave(m, "c1", "text")
        val h = m.beginSend("c1")!!
        store.failWrites = true
        h.beforeSave() // does not throw
        assertEquals(SendNotice.COULDNT_RECORD, m.state.value.sendNotice)
        h.saved()
        await("record removed without needing the intent") { inner.read(id) == null }
        assertEquals(SendNotice.SENT, m.state.value.sendNotice)
    }

    @Test fun aMessageThatCannotBeSavedReturnsTheDraftToTheListWithItsTextAndNoIntent() = runBlocking {
        val m = manager()
        val id = typeAndSave(m, "c1", "not sent")
        val h = m.beginSend("c1")!!
        h.beforeSave()
        assertNotNull(diskRecord(id)!!.sendIntent)
        h.notSaved()
        assertEquals(SendNotice.NOT_SENT_KEPT, m.state.value.sendNotice)
        assertEquals("not sent", m.items().single().preview)
        await("intent dropped on disk") { diskRecord(id)!!.sendIntent == null }
        assertEquals("not sent", diskText(id))
    }

    private fun assertNotNull(x: Any?) = assertTrue(x != null)

    @Test fun anAbortedSendPutsTheTextBackAndWritesNoIntent() = runBlocking {
        val m = manager()
        val id = typeAndSave(m, "c1", "busy")
        val h = m.beginSend("c1")!!
        h.abort()
        assertEquals(ComposerView("c1", "busy", id), m.state.value.composer)
        m.flush()
        m.awaitWrites()
        assertNull(diskRecord(id)!!.sendIntent)
    }

    @Test fun typingAfterASendStartsANewDraftAndLeavesTheSendingOneAlone() = runBlocking {
        val m = manager()
        val sent = typeAndSave(m, "c1", "being sent")
        val h = m.beginSend("c1")!!
        m.edit("c1", "next message")
        val next = m.state.value.composer.draftId!!
        assertNotEquals(sent, next)
        h.beforeSave()
        h.saved()
        await("sent draft removed") { inner.read(sent) == null }
        m.flush()
        await("next draft kept") { diskText(next) == "next message" }
    }

    @Test fun nothingIsSentForABlankBoxOrAnotherConversationsBox() {
        val m = manager()
        m.edit("c1", "text for c1")
        assertNull(m.beginSend("c2"))
        m.edit("c1", "")
        assertNull(m.beginSend("c1"))
    }

    // ------------------------------------------------------------------ launch verification (A13, I9)

    private fun seedWithIntent(id: String, conv: String, messageId: String, text: String = "recovered text") {
        inner.write(DraftRecord(id, conv, conv, 1, 2, 4, text, SendIntent(messageId, conv, 3)))
    }

    @Test fun aRecordWhoseMessageWasSavedIsMarkedSentRemovedAutomaticallyAndNeverListed() {
        conversationWith("c1", "other", "M1")
        seedWithIntent("d9", "c1", "M1")
        val m = started(manager())
        await("record removed") { inner.read("d9") == null }
        assertTrue(m.items().isEmpty())
        assertEquals(InfoNotice.SENT_DRAFT_CLEARED, m.state.value.infoNotice)
    }

    @Test fun aRecordWhoseMessageIsNotInTheConversationIsKeptAsNotSentAndStaysUsable() = runBlocking {
        conversationWith("c1", "other")
        seedWithIntent("d9", "c1", "M1")
        val m = started(manager())
        await("listed") { m.items().isNotEmpty() }
        assertEquals(DraftStatus.READY, m.items().single().status)
        assertEquals("recovered text", m.items().single().preview)
        assertNotNull(diskRecord("d9")!!.sendIntent)
        assertEquals(BindCheck.Ok, m.bind("d9", "c1"))
        m.edit("c1", "recovered text, edited")
        m.flush()
        await("intent dropped by the edit") { diskRecord("d9")!!.sendIntent == null && diskText("d9") == "recovered text, edited" }
    }

    @Test fun aRecordWhoseConversationIsMissingIsKeptLabeledAndNeverRemoved() {
        seedWithIntent("d9", "gone", "M1")
        val m = started(manager())
        await("listed") { m.items().isNotEmpty() }
        assertEquals(DraftStatus.CANNOT_VERIFY, m.items().single().status)
        assertEquals("recovered text", diskText("d9"))
    }

    @Test fun aDraftWithAnUnresolvedIntentCannotBeBoundUntilTheCheckHasFinished() = runBlocking {
        conversationWith("c1", "other")
        seedWithIntent("d9", "c1", "M1")
        val enter = CountDownLatch(1)
        val release = CountDownLatch(1)
        val m = manager(lookup = ConversationLookup { id ->
            enter.countDown()
            check(release.await(10, TimeUnit.SECONDS))
            convs[id]
        })
        m.start()
        assertTrue(enter.await(5, TimeUnit.SECONDS))
        assertTrue("not offered while unresolved", m.items().isEmpty())
        assertEquals(BindCheck.Refused(Refusal.NOT_VERIFIED), m.bind("d9", "c1"))
        release.countDown()
        await("verified") { m.items().isNotEmpty() }
        assertEquals(BindCheck.Ok, m.bind("d9", "c1"))
    }

    @Test fun aVerifiedSendWhoseRemovalFailsIsRemovedAtTheNextLaunch() {
        conversationWith("c1", "M1")
        seedWithIntent("d9", "c1", "M1")
        store.failRemoves = true
        started(manager(retries = listOf(1, 1)))
        await("the failing removals ran their course") { store.failRemoves }
        Thread.sleep(50) // negative check only: the file must still be there after the bounded retries
        assertTrue(File(dir, "d9.draft").exists())
        store.failRemoves = false
        started(manager(prefix = "b"))
        await("removed by the next launch") { inner.read("d9") == null }
    }

    @Test fun launchVerificationReadsButNeverChangesTheConversation() {
        conversationWith("c1", "M1")
        val before = convs["c1"]
        seedWithIntent("d9", "c1", "M1")
        started(manager())
        await("removed") { inner.read("d9") == null }
        assertEquals(before, convs["c1"])
    }
}
