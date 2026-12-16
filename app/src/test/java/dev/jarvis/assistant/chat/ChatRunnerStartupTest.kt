package dev.jarvis.assistant.chat

import dev.jarvis.assistant.ai.CallOptions
import dev.jarvis.assistant.ai.ChatRequest
import dev.jarvis.assistant.ai.ChatRole
import dev.jarvis.assistant.ai.LlmProvider
import dev.jarvis.assistant.settings.AiProvider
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
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** T-01 Step 2: how the runner starts (cold launch or exact restore) and that loading never overwrites a user action. */
class ChatRunnerStartupTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val dir: File = Files.createTempDirectory("startup").toFile()
    private val storage = FileChatStorage(dir)
    private val ids = AtomicInteger(0)

    @After
    fun tearDown() = scope.cancel()

    private val answering = object : LlmProvider {
        override fun stream(request: ChatRequest, options: CallOptions): Flow<String> = flow { emit("answer") }
    }

    private fun runner(
        startup: StartupMode,
        store: ChatStorage = storage,
    ) = ChatRunner(
        store, ChatEngine(store), scope, Dispatchers.IO,
        FakeSource(mapOf(AiProvider.GROQ to answering)), newLedger(),
        tickMs = 5,
        newId = { "new-${ids.incrementAndGet()}" },
        clock = { 4242L },
        startup = startup,
    )

    private fun seed(id: String, at: Long) {
        val m = StoredMessage("m-$id", ChatRole.USER, "hello $id", timeMillis = at)
        storage.save(Conversation(id, "t-$id", at, at, listOf(m)))
    }

    private fun seedThree() {
        seed("a", 1_000)
        seed("b", 2_000)
        seed("c", 3_000) // the newest
    }

    private fun conversationFiles() = dir.listFiles { f -> f.name.endsWith(".json") }!!.map { it.name }.sorted()

    private suspend fun ChatRunner.loadedState() = withTimeout(5000) { state.first { it.loaded } }
    private suspend fun ChatRunner.until(cond: (ChatUiState) -> Boolean) = withTimeout(5000) { state.first(cond) }

    // ------------------------------------------------------------------ cold launch

    @Test
    fun coldLaunchIgnoresTheNewestSavedChatAndKeepsHistory() = runBlocking {
        seedThree()
        val s = runner(StartupMode.ColdLaunch).loadedState()
        assertTrue(s.conversation.isEmpty)
        assertEquals("new-1", s.conversation.id)
        assertNotEquals("c", s.conversation.id)
        assertEquals(setOf("a", "b", "c"), s.history.map { it.id }.toSet())
        assertFalse(s.history.any { it.id == s.conversation.id })
    }

    @Test
    fun theDefaultStartupIsAColdLaunch() = runBlocking {
        seedThree()
        val r = ChatRunner(
            storage, ChatEngine(storage), scope, Dispatchers.IO,
            FakeSource(mapOf(AiProvider.GROQ to answering)), newLedger(), tickMs = 5,
        )
        val s = r.loadedState()
        assertTrue(s.conversation.isEmpty)
        assertEquals(setOf("a", "b", "c"), s.history.map { it.id }.toSet())
    }

    @Test
    fun repeatedColdLaunchesWriteNoFiles() = runBlocking {
        seedThree()
        val before = conversationFiles()
        runner(StartupMode.ColdLaunch).loadedState()
        runner(StartupMode.ColdLaunch).loadedState()
        assertEquals(before, conversationFiles())
        assertEquals(3, before.size)
    }

    // ------------------------------------------------------------------ restore

    @Test
    fun restoreLoadsExactlyTheRequestedConversationNotTheNewest() = runBlocking {
        seedThree()
        val s = runner(StartupMode.Restore("b")).loadedState()
        assertEquals("b", s.conversation.id)
        assertEquals(listOf("hello b"), s.conversation.messages.map { it.text })
        assertEquals(setOf("a", "b", "c"), s.history.map { it.id }.toSet())
    }

    @Test
    fun restoreOfAnIdWithNoFileKeepsThatIdEmptyAndWritesNothing() = runBlocking {
        seedThree()
        val before = conversationFiles()
        val s = runner(StartupMode.Restore("ghost")).loadedState()
        assertEquals("ghost", s.conversation.id)
        assertTrue(s.conversation.isEmpty)
        assertEquals(4242L, s.conversation.createdAt)
        assertNull(storage.load("ghost"))
        assertEquals(before, conversationFiles())
        assertEquals(setOf("a", "b", "c"), s.history.map { it.id }.toSet())
    }

    @Test
    fun aRestoredEmptyConversationIsSavedOnlyAfterSendingAndKeepsItsId() = runBlocking {
        val r = runner(StartupMode.Restore("ghost"))
        r.loadedState()
        assertEquals(emptyList<String>(), conversationFiles())

        assertEquals(SendResult.ACCEPTED, r.send("hi there"))
        val done = r.until { it.conversation.messages.size >= 2 && !it.generating }

        assertEquals("ghost", done.conversation.id)
        assertEquals(1, conversationFiles().size)
        val saved = storage.load("ghost")!!
        assertEquals("ghost", saved.id)
        assertEquals("hi there", saved.messages.first().text)
    }

    // ------------------------------------------------------------------ existing operations after startup

    @Test
    fun newChatOpenAndDeleteStillWorkAfterAColdLaunch() = runBlocking {
        seedThree()
        val r = runner(StartupMode.ColdLaunch)
        val start = r.loadedState()

        r.newChat()
        val fresh = r.state.value
        assertNotEquals(start.conversation.id, fresh.conversation.id)
        assertTrue(fresh.conversation.isEmpty)

        r.open("a")
        val opened = r.until { it.conversation.id == "a" }
        assertEquals(listOf("hello a"), opened.conversation.messages.map { it.text })

        r.delete("a")
        val afterDelete = r.until { s -> s.conversation.id != "a" && s.history.none { it.id == "a" } }
        assertTrue(afterDelete.conversation.isEmpty)
        assertNull(storage.load("a"))
        assertEquals(setOf("b", "c"), afterDelete.history.map { it.id }.toSet())
    }

    @Test
    fun deletingTheRestoredConversationReplacesItWithAnEmptyOne() = runBlocking {
        seedThree()
        val r = runner(StartupMode.Restore("b"))
        r.loadedState()
        r.delete("b")
        val s = r.until { st -> st.conversation.id != "b" && st.history.none { it.id == "b" } }
        assertTrue(s.conversation.isEmpty)
        assertEquals(setOf("a", "c"), s.history.map { it.id }.toSet())
    }

    // ------------------------------------------------------------------ initialisation versus a user action

    /** A storage whose list() waits for the test, so "before loading completes" is controlled, not timed. */
    private class GatedStorage(private val inner: ChatStorage) : ChatStorage by inner {
        val release = CountDownLatch(1)

        /** Counted down once a delete has actually reached the underlying storage. */
        val deleted = CountDownLatch(1)

        override fun list(): List<ConversationSummary> {
            check(release.await(10, TimeUnit.SECONDS)) { "test never released the gate" }
            return inner.list()
        }

        override fun delete(id: String) {
            inner.delete(id)
            deleted.countDown()
        }
    }

    @Test
    fun initialisationDoesNotOverwriteAChatStartedBeforeLoadingCompletes() = runBlocking {
        seedThree()
        for (mode in listOf(StartupMode.ColdLaunch, StartupMode.Restore("b"))) {
            val gated = GatedStorage(storage)
            val r = runner(mode, gated)

            // Loading is blocked inside list(), so this is certainly "before load".
            assertFalse(r.state.value.loaded)
            assertEquals(PENDING_ID, r.state.value.conversation.id)
            r.newChat()
            val userChat = r.state.value.conversation
            assertNotEquals(PENDING_ID, userChat.id)
            assertFalse(r.state.value.loaded)

            gated.release.countDown()
            val s = r.loadedState()

            assertTrue(s.loaded)
            assertEquals("mode $mode", userChat.id, s.conversation.id)
            assertTrue(s.conversation.isEmpty)
            assertNotEquals("b", s.conversation.id)
            assertEquals(setOf("a", "b", "c"), s.history.map { it.id }.toSet())
        }
    }

    @Test
    fun openingAChatBeforeLoadingCompletesIsNotOverwrittenByInitialisation() = runBlocking {
        for (mode in listOf(StartupMode.ColdLaunch, StartupMode.Restore("b"))) {
            seedThree()
            val gated = GatedStorage(storage)
            val r = runner(mode, gated)

            // list() is blocked, so loading cannot have finished; open() reads through load(), which is not gated.
            r.open("a")
            val opened = r.until { it.conversation.id == "a" }
            assertFalse("mode $mode", opened.loaded)
            assertEquals(listOf("hello a"), opened.conversation.messages.map { it.text })

            gated.release.countDown()
            val s = r.loadedState()

            assertTrue(s.loaded)
            assertEquals("mode $mode", "a", s.conversation.id)
            assertEquals(listOf("hello a"), s.conversation.messages.map { it.text })
            assertEquals(setOf("a", "b", "c"), s.history.map { it.id }.toSet())
        }
    }

    /**
     * Covers one ordering only: the delete reaches storage before the initial listing is taken. The opposite
     * ordering (the initial listing taken first, the delete finishing before initialisation applies it) is NOT
     * covered here; see the review report.
     */
    @Test
    fun deletingAnotherChatBeforeLoadingCompletesKeepsTheStartConversationAndDropsItFromHistory() = runBlocking {
        for (mode in listOf(StartupMode.ColdLaunch, StartupMode.Restore("b"))) {
            seedThree()
            val gated = GatedStorage(storage)
            val r = runner(mode, gated)

            r.delete("a")
            assertTrue("the delete never reached storage", gated.deleted.await(10, TimeUnit.SECONDS))
            assertFalse(r.state.value.loaded)

            gated.release.countDown()
            val s = r.loadedState()

            assertTrue(s.loaded)
            assertNull(storage.load("a"))
            assertEquals("mode $mode", setOf("b", "c"), s.history.map { it.id }.toSet())
            if (mode is StartupMode.Restore) {
                assertEquals("b", s.conversation.id)
            } else {
                assertTrue(s.conversation.isEmpty)
                assertNotEquals("a", s.conversation.id)
            }
        }
    }

    /**
     * list() always completes (and records that it did); load(blockedId) parks until the test releases it.
     * This pins the interleaving "initial listing already captured, conversation load still pending".
     */
    private class ListThenBlockLoadStorage(private val inner: ChatStorage, private val blockedId: String) : ChatStorage by inner {
        val firstListCaptured = CountDownLatch(1)
        val loadEntered = CountDownLatch(1)
        val releaseLoad = CountDownLatch(1)
        private val listCalls = AtomicInteger(0)

        override fun list(): List<ConversationSummary> {
            val result = inner.list()
            if (listCalls.incrementAndGet() == 1) firstListCaptured.countDown() // the initialisation listing
            return result
        }

        override fun load(id: String): Conversation? {
            if (id == blockedId) {
                loadEntered.countDown()
                check(releaseLoad.await(10, TimeUnit.SECONDS)) { "test never released the load" }
            }
            return inner.load(id)
        }
    }

    /**
     * Regression for the suspected stale-History overwrite: initialisation takes its listing (with "a"), a delete of "a"
     * then completes and refreshHistory() publishes a listing without "a", and only afterwards initialisation applies its
     * older listing. "a" must stay absent from History.
     */
    @Test
    fun aChatDeletedWhileInitialisationIsStillLoadingDoesNotReappearInHistory() = runBlocking {
        seedThree()
        val gated = ListThenBlockLoadStorage(storage, blockedId = "b")
        val r = runner(StartupMode.Restore("b"), gated)

        assertTrue("initial listing never captured", gated.firstListCaptured.await(10, TimeUnit.SECONDS))
        assertTrue("restore load never started", gated.loadEntered.await(10, TimeUnit.SECONDS))
        assertFalse(r.state.value.loaded)

        r.delete("a")
        // Deterministic: History starts empty, so wait for the exact post-delete listing published by refreshHistory().
        val refreshed = r.until { it.history.map { h -> h.id }.toSet() == setOf("b", "c") }
        assertFalse("initialisation must still be pending", refreshed.loaded)
        assertNull(storage.load("a"))

        gated.releaseLoad.countDown()
        val s = r.loadedState()

        assertTrue(s.loaded)
        assertEquals("b", s.conversation.id)
        assertEquals("a deleted chat reappeared in History", setOf("b", "c"), s.history.map { it.id }.toSet())
    }
}
