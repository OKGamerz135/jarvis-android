package dev.jarvis.assistant.chat.drafts

import dev.jarvis.assistant.ai.ChatRole
import dev.jarvis.assistant.chat.Conversation
import dev.jarvis.assistant.chat.StoredMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * DM-01 S1 correction pass: store-load failure (P1), uncertain send intent (P1), failed automatic removal (P2).
 * Real [DraftManager] and real [FileDraftStore] with a fake cipher, on real threads. Nothing here touches Android.
 */
class DraftCorrectionTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val dir: File = Files.createTempDirectory("dc").toFile()
    private val crypto = FakeCrypto()
    private val inner = FileDraftStore(dir, crypto)
    private val store = ControlledStore(inner)
    private val ids = AtomicInteger(0)
    private val convs = ConcurrentHashMap<String, Conversation>()

    @After fun tearDown() = scope.cancel()

    private fun manager(
        s: DraftStore = store,
        prefix: String = "d",
        retries: List<Long> = listOf(5, 5, 5),
        lookup: ConversationLookup = ConversationLookup { convs[it] },
    ) = DraftManager(
        s, scope, Dispatchers.IO, lookup,
        newId = { "$prefix-${ids.incrementAndGet()}" },
        pauseMs = 20, maxUnsavedMs = 100, retryDelaysMs = retries, noticeMs = 60,
    )

    private fun DraftManager.items() = state.value.items
    private fun record(id: String) = (inner.read(id) as? StoredDraft.Readable)?.record
    private fun seed(id: String, text: String, conv: String = "c1", intent: SendIntent? = null) {
        inner.write(DraftRecord(id, conv, conv, 1, 2, 4, text, intent))
    }
    private fun conversationWith(id: String, vararg messageIds: String) {
        convs[id] = Conversation(id, "t", 1, 2, messageIds.map { StoredMessage(it, ChatRole.USER, "m", timeMillis = 1) })
    }
    private fun file(id: String) = File(dir, "$id.draft")
    private fun marker(id: String) = File(dir, "$id.draft.gone")
    private fun snapshot(): Map<String, String> = dir.listFiles()!!.associate { it.name to it.readBytes().joinToString(",") }

    /** Makes every delete of a `.draft` file for the given ids fail, like a disk that refuses the delete. */
    private fun failDeletesFor(vararg ids: String) {
        val bad = ids.map { "$it.draft" }.toSet()
        inner.deleteFile = { p -> if (p.fileName.toString() in bad) throw IOException("injected delete failure") else Files.deleteIfExists(p) }
    }

    private fun typeAndSave(m: DraftManager, conv: String, text: String): String {
        m.edit(conv, text)
        val id = m.state.value.composer.draftId!!
        m.flush()
        await("write of '$text'") { record(id)?.text == text }
        return id
    }

    // ================================================================== P1: a failed load is not an empty list

    @Test fun aMissingFolderIsAGenuinelyEmptyStore() {
        assertTrue(File(dir, "never-created").let { FileDraftStore(it, crypto).list() }.isEmpty())
        assertTrue(FileDraftStore(File(dir, "never-created"), crypto).pendingRemovals().isEmpty())
    }

    @Test fun anExistingEmptyFolderIsAGenuinelyEmptyStore() {
        assertTrue(inner.list().isEmpty())
    }

    @Test fun aFolderThatCannotBeListedIsAFailureNotAnEmptyList() {
        val notAFolder = File(dir, "blocked").also { it.writeText("this is a file, not a folder") }
        val s = FileDraftStore(notAFolder, crypto)
        try { s.list(); throw AssertionError("must throw") } catch (e: IOException) { /* expected */ }
        try { s.pendingRemovals(); throw AssertionError("must throw") } catch (e: IOException) { /* expected */ }
        assertEquals("nothing was changed", "this is a file, not a folder", notAFolder.readText())
    }

    @Test fun aGenuinelyEmptyStoreIsPublishedAsLoadedWithNoError() {
        val m = manager()
        m.start()
        await("loaded") { m.state.value.loaded }
        assertFalse(m.state.value.loadFailed)
        assertTrue(m.items().isEmpty())
    }

    @Test fun aListFailureIsNeverPublishedAsAnEmptyDraftList() {
        seed("d9", "kept on disk")
        val before = snapshot()
        store.failList = IOException("injected")
        val m = manager()
        m.start()
        await("failure published") { m.state.value.loadFailed }
        assertFalse("not published as loaded", m.state.value.loaded)
        assertTrue(m.items().isEmpty())
        assertEquals("no file was deleted, replaced or rewritten", before, snapshot())
    }

    @Test fun retryingAfterATemporaryFailureRecoversTheExistingDraftsOnceAndChangesNothingOnDisk() {
        seed("d9", "first")
        seed("d8", "second")
        val before = snapshot()
        store.failList = IOException("injected")
        val m = manager()
        m.start()
        await("failure published") { m.state.value.loadFailed }
        store.failList = null
        m.retryLoad()
        await("recovered") { m.state.value.loaded && m.items().size == 2 }
        assertFalse(m.state.value.loadFailed)
        assertEquals(setOf("first", "second"), m.items().map { it.preview }.toSet())
        assertEquals("nothing on disk changed", before, snapshot())
        m.retryLoad() // a second retry after success does nothing and duplicates nothing
        Thread.sleep(40)
        assertEquals(2, m.items().size)
    }

    @Test fun textTypedWhileTheStoreCouldNotBeReadIsNotDuplicatedOrOverwrittenByTheRetry() {
        seed("old", "old text")
        store.failList = IOException("injected")
        val m = manager()
        m.start()
        await("failure published") { m.state.value.loadFailed }
        val typed = typeAndSave(m, "c5", "typed meanwhile")
        m.onConversationChanged("c6") // parks it
        store.failList = null
        m.retryLoad()
        await("recovered") { m.state.value.loaded && m.items().size == 2 }
        assertEquals(setOf("old text", "typed meanwhile"), m.items().map { it.preview }.toSet())
        assertEquals("typed meanwhile", record(typed)!!.text)
        assertEquals("old text", record("old")!!.text)
    }

    @Test fun aListFailureThatPersistsStaysAnErrorAndRetryDoesNotLoseAnything() {
        seed("d9", "kept")
        store.failList = IOException("injected")
        val m = manager()
        m.start()
        await("failure published") { m.state.value.loadFailed }
        m.retryLoad()
        Thread.sleep(50)
        assertTrue(m.state.value.loadFailed)
        assertFalse(m.state.value.loaded)
        assertEquals("kept", record("d9")!!.text)
    }

    @Test fun aKeystoreThatIsTemporarilyUnavailableIsNotALoadFailureAndTheDraftsAreRecoveredByRetry() {
        seed("d9", "secret")
        crypto.decryptFails = DraftKeyUnavailableException("locked")
        val m = manager()
        m.start()
        await("loaded") { m.state.value.loaded }
        assertFalse(m.state.value.loadFailed)
        assertEquals(DraftStatus.UNREADABLE_LATER, m.items().single().status)
        crypto.decryptFails = null
        m.retryUnreadable()
        await("readable again") { m.items().singleOrNull()?.status == DraftStatus.READY }
        assertEquals("secret", m.items().single().preview)
    }

    @Test fun aDraftRemovedInThisSessionIsNotBroughtBackByAListingThatWasReadBeforeTheRemoval() {
        store.failList = IOException("injected")
        val m = manager()
        m.start()
        await("failure published") { m.state.value.loadFailed }
        val id = typeAndSave(m, "c1", "typed and then cleared")
        val staleListing = inner.list() // read while the draft still existed
        m.edit("c1", "")
        await("removed") { !file(id).exists() && m.state.value.composer.draftId == null }
        store.failList = null
        store.listOverride = staleListing
        m.retryLoad()
        await("loaded") { m.state.value.loaded }
        assertTrue("the removed draft did not return", m.items().isEmpty())
    }

    // ================================================================== P1: an uncertain send intent

    private fun uncertain(id: String = "d9", text: String = "maybe sent"): DraftManager {
        seed(id, text, intent = SendIntent("M1", "gone", 3))
        val m = manager()
        m.start()
        await("listed as uncertain") { m.items().singleOrNull()?.status == DraftStatus.CANNOT_VERIFY }
        return m
    }

    @Test fun anUncertainDraftKeepsItsTextIsLabeledAndOffersNoNormalPasteOrRestore() {
        val m = uncertain()
        val item = m.items().single()
        assertEquals("maybe sent", item.preview)
        assertFalse(item.canBind)
        assertTrue(item.canPasteAnyway)
        assertEquals("maybe sent", record("d9")!!.text)
        assertNotNull("the intent is kept as evidence", record("d9")!!.sendIntent)
    }

    @Test fun anUncertainDraftCannotBeBoundByTheNormalPaths() = runBlocking {
        val m = uncertain()
        assertEquals(BindCheck.Refused(Refusal.SEND_UNCERTAIN), m.verifyBindable("d9"))
        assertEquals(BindCheck.Refused(Refusal.SEND_UNCERTAIN), m.bind("d9", "c2"))
        assertEquals(ComposerView(null, "", null), m.state.value.composer)
        assertEquals("still there", 1, m.items().size)
        assertNotNull(record("d9")!!.sendIntent)
    }

    @Test fun aBoundDraftIsNeverSentByTheManagerAndAnUncertainOneHasNothingToSend() {
        val m = uncertain()
        assertNull("no box text, so nothing to send", m.beginSend("c2"))
        assertNull(m.beginSend("gone"))
    }

    @Test fun anExplicitPasteAnywayBindsTheSameRecordDropsTheOldIntentAndSendsNothing() = runBlocking {
        val m = uncertain()
        val convBefore = convs.toMap()
        assertEquals(BindCheck.Ok, m.verifyBindable("d9", acknowledgeUnverified = true))
        assertEquals(BindCheck.Ok, m.bind("d9", "c2", acknowledgeUnverified = true))
        assertEquals(ComposerView("c2", "maybe sent", "d9"), m.state.value.composer)
        await("intent cleared on disk") { record("d9")?.sendIntent == null }
        assertEquals("maybe sent", record("d9")!!.text)
        assertEquals("no conversation or message was created", convBefore, convs.toMap())
        assertEquals(1, dir.draftFiles().size)
    }

    @Test fun aLaterSendUsesANewMessageIdNotTheUncertainOne() = runBlocking {
        val m = uncertain()
        m.bind("d9", "c2", acknowledgeUnverified = true)
        val handle = m.beginSend("c2")!!
        assertNotNull(handle.messageId)
        assertTrue("a new id, never the earlier intent's", handle.messageId != "M1")
    }

    @Test fun retryingVerificationClearsADraftWhoseMessageIsNowFound() {
        val m = uncertain()
        conversationWith("gone", "other", "M1")
        m.retryVerification()
        await("removed") { record("d9") == null && m.items().isEmpty() }
        assertEquals(InfoNotice.SENT_DRAFT_CLEARED, m.state.value.infoNotice)
        assertTrue(convs["gone"]!!.messages.size == 2)
    }

    @Test fun retryingVerificationReleasesADraftWhoseConversationLoadsWithoutTheMessage() = runBlocking {
        val m = uncertain()
        conversationWith("gone", "other")
        m.retryVerification()
        await("ready") { m.items().singleOrNull()?.status == DraftStatus.READY }
        assertEquals("maybe sent", record("d9")!!.text)
        assertEquals(BindCheck.Ok, m.bind("d9", "c2"))
    }

    @Test fun retryingVerificationStaysUncertainWhileTheConversationStillCannotBeLoaded() {
        val m = uncertain()
        m.retryVerification()
        Thread.sleep(50)
        assertEquals(DraftStatus.CANNOT_VERIFY, m.items().single().status)
        assertEquals("maybe sent", record("d9")!!.text)
    }

    @Test fun aLookupThatThrowsIsTreatedAsCannotVerifyNeverAsNotSent() {
        seed("d9", "text", intent = SendIntent("M1", "c1", 3))
        val m = manager(lookup = ConversationLookup { throw IOException("boom") })
        m.start()
        await("uncertain") { m.items().singleOrNull()?.status == DraftStatus.CANNOT_VERIFY }
        assertFalse(m.items().single().canBind)
    }

    @Test fun aDraftTheUserAlreadyChoseToContinueIsNotRemovedByALaterVerification() = runBlocking {
        val m = uncertain()
        m.bind("d9", "c2", acknowledgeUnverified = true)
        conversationWith("gone", "M1") // the message turns out to exist after all
        m.retryVerification()
        Thread.sleep(60)
        assertEquals("the text the user is editing is not removed behind their back", "maybe sent", m.state.value.composer.text)
        assertNotNull(record("d9"))
    }

    @Test fun aVerificationThatIsStillRunningWhenTheUserChoosesToContinueDoesNotRemoveTheirDraft() = runBlocking {
        seed("d9", "maybe sent", intent = SendIntent("M1", "gone", 3))
        val entered = java.util.concurrent.CountDownLatch(2)
        val release = java.util.concurrent.CountDownLatch(1)
        var calls = 0
        val m = manager(lookup = ConversationLookup { id ->
            val first = synchronized(this) { ++calls == 1 }
            if (first) null else { entered.countDown(); release.await(10, java.util.concurrent.TimeUnit.SECONDS); convs[id] }
        })
        m.start()
        await("uncertain") { m.items().singleOrNull()?.status == DraftStatus.CANNOT_VERIFY }
        m.retryVerification() // second lookup blocks inside the check
        await("check running") { calls >= 2 }
        assertEquals(BindCheck.Ok, m.bind("d9", "c2", acknowledgeUnverified = true))
        conversationWith("gone", "M1") // the late answer says the message exists
        release.countDown()
        Thread.sleep(80)
        assertEquals(ComposerView("c2", "maybe sent", "d9"), m.state.value.composer)
        assertNotNull("not removed behind the user's back", record("d9"))
        assertNull("no 'sent draft cleared' notice", m.state.value.infoNotice)
    }

    // ================================================================== P2: a failed automatic removal is recoverable

    private fun clearByHand(m: DraftManager, conv: String, text: String): String {
        val id = typeAndSave(m, conv, text)
        m.edit(conv, "")
        return id
    }

    @Test fun aFirstFailedRemovalIsRetriedAndSucceeds() {
        val m = manager()
        val id = typeAndSave(m, "c1", "to clear")
        store.failRemoveForGood = 1
        m.edit("c1", "")
        await("gone from the list at once") { m.items().isEmpty() && m.state.value.composer.draftId == null }
        await("file removed by the retry") { !file(id).exists() }
        assertTrue(store.removeForGoodAttempts.get() >= 2)
        assertFalse(marker(id).exists())
    }

    @Test fun whenEveryImmediateRetryFailsTheRecordStaysPendingAndIsRemovedByARetryLater() {
        val m = manager(retries = listOf(1, 1))
        val id = typeAndSave(m, "c1", "stubborn")
        store.failRemoves = true
        m.edit("c1", "")
        await("bounded attempts used") { store.removeForGoodAttempts.get() >= 3 }
        Thread.sleep(50)
        assertEquals("bounded: no endless loop", 3, store.removeForGoodAttempts.get())
        assertTrue("the file is still there", file(id).exists())
        assertTrue("but it is not offered as a draft", m.items().isEmpty())
        store.failRemoves = false
        m.retryNow() // Retry / flush / app becoming active
        await("removed later") { !file(id).exists() }
    }

    @Test fun afterARestartAFailedDeletionNeverComesBackAsAnOrdinaryDraft() {
        failDeletesFor("d-1")
        val m1 = manager(s = inner, retries = listOf(1, 1))
        val id = typeAndSave(m1, "c1", "cleared by the user")
        assertEquals("d-1", id)
        m1.edit("c1", "")
        await("marker written after the failed delete") { marker(id).exists() }
        assertTrue(file(id).exists())
        scope.cancel() // the process dies

        val restarted = FileDraftStore(dir, crypto) // a new process: nothing remembered in memory
        assertTrue("not listed", restarted.list().none { it.id == id })
        assertEquals(listOf(id), restarted.pendingRemovals())
        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val m2 = DraftManager(restarted, scope2, Dispatchers.IO, ConversationLookup { null }, newId = { "n-${ids.incrementAndGet()}" })
            m2.start()
            await("loaded") { m2.state.value.loaded }
            assertTrue("never offered", m2.state.value.items.isEmpty())
            await("file and marker removed at the next launch") { !file(id).exists() && !marker(id).exists() }
        } finally { scope2.cancel() }
    }

    @Test fun aVerifiedSendWhoseDeletionFailedIsNotOfferedAgainAfterARestart() {
        conversationWith("c1", "M1")
        seed("d9", "already sent", intent = SendIntent("M1", "c1", 3))
        failDeletesFor("d9")
        val m1 = manager(s = inner, retries = listOf(1))
        m1.start()
        await("marker written") { marker("d9").exists() }
        assertTrue(file("d9").exists())
        scope.cancel()
        val restarted = FileDraftStore(dir, crypto)
        assertTrue(restarted.list().isEmpty())
        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val m2 = DraftManager(restarted, scope2, Dispatchers.IO, ConversationLookup { convs[it] })
            m2.start()
            await("loaded") { m2.state.value.loaded }
            assertTrue(m2.state.value.items.isEmpty())
            await("finally removed") { !file("d9").exists() }
        } finally { scope2.cancel() }
        assertEquals("the conversation was only read", 1, convs["c1"]!!.messages.size)
    }

    @Test fun repeatedCleanupOfOneDraftNeverTouchesAnother() {
        val m = manager(s = inner, retries = listOf(1))
        val a = typeAndSave(m, "c1", "A")
        m.onConversationChanged("c2")
        val b = typeAndSave(m, "c2", "B")
        m.onConversationChanged("c3")
        failDeletesFor(a)
        runBlocking { m.bind(a, "c3") }
        m.edit("c3", "")
        await("A marked after failed delete") { marker(a).exists() }
        val bBefore = file(b).readBytes().toList()
        repeat(3) { m.retryNow(); Thread.sleep(10) }
        runBlocking { m.awaitWrites() }
        assertEquals("B is byte-for-byte unchanged", bBefore, file(b).readBytes().toList())
        assertEquals("B", record(b)!!.text)
        assertEquals(listOf("B"), m.items().map { it.preview })
        assertTrue(file(a).exists())
        inner.deleteFile = { Files.deleteIfExists(it) }
        m.retryNow()
        await("A finally removed") { !file(a).exists() && !marker(a).exists() }
        assertEquals("B", record(b)!!.text)
    }

    @Test fun aLateWriteCannotRecreateOrOverwriteADraftWhoseDeletionFailed() {
        seed("d9", "old text")
        failDeletesFor("d9")
        try { inner.removeForGood("d9"); throw AssertionError("must fail") } catch (e: IOException) { /* expected */ }
        val result = inner.write(DraftRecord("d9", "c1", "c1", 1, 9, 99, "late text", null))
        assertEquals(WriteResult.Dropped(DropReason.REMOVED), result)
        assertEquals("the stale file was not overwritten either", "old text", record("d9")!!.text)
    }

    @Test fun anInFlightWriteThatLandsAfterAFailedRemovalDoesNotRevertTheClear() {
        val m = manager(s = inner, retries = listOf(1))
        val id = typeAndSave(m, "c1", "v1")
        failDeletesFor(id)
        m.edit("c1", "v2 typed just before clearing")
        m.edit("c1", "")
        await("marker") { marker(id).exists() }
        runBlocking { m.awaitWrites() }
        assertTrue(FileDraftStore(dir, crypto).list().none { it.id == id })
        assertTrue(m.items().isEmpty())
    }

    @Test fun removalNeverTouchesConversationFiles() {
        val chats = Files.createTempDirectory("chats").toFile()
        File(chats, "c1.json").writeText("conversation c1")
        val m = manager(retries = listOf(1))
        val id = clearByHand(m, "c1", "x")
        store.failRemoveForGood = 1
        await("removed") { !file(id).exists() }
        assertEquals("conversation c1", File(chats, "c1.json").readText())
    }

    @Test fun discardStillRollsBackWhenItsDeleteFailsAndAMarkerIsNotUsedThere() = runBlocking {
        val m = manager()
        val id = typeAndSave(m, "c1", "stay")
        m.onConversationChanged("c2")
        store.failRemoves = true
        assertEquals(DiscardResult.FAILED, m.discard(id))
        assertFalse(marker(id).exists())
        assertEquals("stay", record(id)!!.text)
    }
}
