package dev.jarvis.assistant.chat

import dev.jarvis.assistant.ai.ChatRole
import dev.jarvis.assistant.settings.AiProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.file.Files

class ActiveIdSnapshotTest {
    private fun state(loaded: Boolean, id: String) =
        ChatUiState(loaded = loaded, conversation = Conversation.empty(id, 0))

    // ---- (a) nothing derived from the runner is saved before it has loaded
    @Test
    fun beforeLoadedTheRestoredIdIsReturnedNotThePlaceholder() {
        assertEquals("restored-1", ActiveIdSnapshot.idToSave(ChatUiState(), "restored-1"))
    }

    @Test
    fun beforeLoadedOnAColdLaunchNothingIsSaved() {
        assertNull(ActiveIdSnapshot.idToSave(ChatUiState(), null))
    }

    @Test
    fun beforeLoadedAnIdThatLooksRealButIsNotLoadedIsStillNotSaved() {
        assertNull(ActiveIdSnapshot.idToSave(state(loaded = false, id = "real-looking"), null))
        assertEquals("restored-1", ActiveIdSnapshot.idToSave(state(loaded = false, id = "real-looking"), "restored-1"))
    }

    // ---- (b) blank and placeholder ids are rejected, including in the restored value
    @Test
    fun aBlankOrPlaceholderRestoredIdIsRejected() {
        for (bad in listOf("", "  ", PENDING_ID)) {
            assertNull("not loaded, restored <$bad>", ActiveIdSnapshot.idToSave(ChatUiState(), bad))
        }
    }

    @Test
    fun aLoadedStateWithABlankOrPlaceholderIdFallsBackToTheValidRestoredIdOrNull() {
        for (bad in listOf("", "  ", PENDING_ID)) {
            assertEquals("restored-1", ActiveIdSnapshot.idToSave(state(loaded = true, id = bad), "restored-1"))
            assertNull(ActiveIdSnapshot.idToSave(state(loaded = true, id = bad), null))
            assertNull(ActiveIdSnapshot.idToSave(state(loaded = true, id = bad), PENDING_ID))
        }
    }

    // ---- (c) after loaded, the current valid id
    @Test
    fun afterLoadedTheDisplayedConversationIdIsReturned() {
        assertEquals("current", ActiveIdSnapshot.idToSave(state(loaded = true, id = "current"), "restored-1"))
        assertEquals("current", ActiveIdSnapshot.idToSave(state(loaded = true, id = "current"), null))
    }

    // ---- (e) evaluated at call time: nothing is cached, so an earlier value cannot reappear
    @Test
    fun theResultFollowsTheStateItIsGivenAndKeepsNoMemory() {
        val a = state(loaded = true, id = "A")
        val b = state(loaded = true, id = "B")
        assertEquals("A", ActiveIdSnapshot.idToSave(a, null))
        assertEquals("B", ActiveIdSnapshot.idToSave(b, null))
        assertEquals("A", ActiveIdSnapshot.idToSave(a, null))
        assertEquals("B", ActiveIdSnapshot.idToSave(b, null))
    }

    // ---- (d) against the real runner: the result always equals the displayed id after newChat, open and delete
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val storage = FileChatStorage(Files.createTempDirectory("snapshot").toFile())

    @After
    fun tearDown() = scope.cancel()

    private fun runner() = ChatRunner(
        storage, ChatEngine(storage), scope, Dispatchers.IO,
        FakeSource(mapOf(AiProvider.GROQ to object : dev.jarvis.assistant.ai.LlmProvider {
            override fun stream(request: dev.jarvis.assistant.ai.ChatRequest, options: dev.jarvis.assistant.ai.CallOptions) =
                kotlinx.coroutines.flow.flow<String> { }
        })),
        newLedger(), tickMs = 5,
    )

    private fun seed(id: String, at: Long) {
        val m = StoredMessage("m-$id", ChatRole.USER, "hello $id", timeMillis = at)
        storage.save(Conversation(id, "t-$id", at, at, listOf(m)))
    }

    private suspend fun ChatRunner.loadedState() = withTimeout(5000) { state.first { it.loaded } }
    private suspend fun ChatRunner.until(cond: (ChatUiState) -> Boolean) = withTimeout(5000) { state.first(cond) }

    @Test
    fun theSavedIdAlwaysEqualsTheDisplayedIdAfterNewChatOpenAndDelete() = runBlocking {
        seed("old", 1_000)
        seed("newer", 2_000)
        val r = runner()
        val loaded = r.loadedState()
        assertEquals(loaded.conversation.id, ActiveIdSnapshot.idToSave(loaded, null))

        // newChat: synchronous, new id.
        r.newChat()
        val fresh = r.state.value
        assertNotEquals(PENDING_ID, fresh.conversation.id)
        assertEquals(fresh.conversation.id, ActiveIdSnapshot.idToSave(fresh, null))

        // open: the displayed id changes only when the load completes, and the snapshot follows the display.
        r.open("old")
        val opened = r.until { it.conversation.id == "old" }
        assertEquals("old", ActiveIdSnapshot.idToSave(opened, null))

        // delete of the active chat: replaced by a new empty one; the snapshot follows the display.
        r.delete("old")
        val afterDelete = r.until { it.conversation.id != "old" && it.history.none { h -> h.id == "old" } }
        assertEquals(afterDelete.conversation.id, ActiveIdSnapshot.idToSave(afterDelete, null))
        assertNotEquals("old", ActiveIdSnapshot.idToSave(afterDelete, null))
    }
}
