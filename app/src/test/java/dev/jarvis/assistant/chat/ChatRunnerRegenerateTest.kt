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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/** Retry on the newest assistant reply replaces it; older replies stay; nothing else can be regenerated. */
class ChatRunnerRegenerateTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val storage = FileChatStorage(Files.createTempDirectory("regen").toFile())
    private val calls = AtomicInteger(0)
    private val requests = CopyOnWriteArrayList<ChatRequest>()

    @After
    fun tearDown() = scope.cancel()

    private val llm = object : LlmProvider {
        override fun stream(request: ChatRequest, options: CallOptions): Flow<String> {
            requests += request
            val n = calls.incrementAndGet()
            return flow { emit("answer $n") }
        }
    }

    private val runner = ChatRunner(
        storage, ChatEngine(storage), scope, Dispatchers.IO,
        FakeSource(mapOf(AiProvider.GROQ to llm)), newLedger(), tickMs = 5,
    )

    private suspend fun idleWith(messages: Int) =
        withTimeout(5000) { runner.state.first { it.loaded && !it.generating && it.conversation.messages.size == messages } }

    private suspend fun sendAndWait(text: String, total: Int) {
        withTimeout(5000) { runner.state.first { it.loaded && !it.generating } }
        withTimeout(5000) { while (runner.send(text) != SendResult.ACCEPTED) delay(5) }
        idleWith(total)
    }

    @Test
    fun retryReplacesOnlyTheNewestAnswerAndKeepsOlderOnes() = runBlocking {
        sendAndWait("one", 2)
        sendAndWait("two", 4)
        val before = runner.state.value.conversation.messages
        assertEquals(listOf("one", "answer 1", "two", "answer 2"), before.map { it.text })

        withTimeout(5000) { while (runner.regenerateLast() != SendResult.ACCEPTED) delay(5) }
        val after = idleWith(4).conversation.messages

        assertEquals(listOf("one", "answer 1", "two", "answer 3"), after.map { it.text })
        assertEquals("the older answer is the same stored message", before[1].id, after[1].id)
        assertTrue("the replaced one is a different message", before[3].id != after[3].id)
        val saved = storage.load(runner.state.value.conversation.id)!!
        assertEquals("the file agrees with the screen", after.map { it.text }, saved.messages.map { it.text })
        assertEquals("the request did not include the removed answer", listOf("one", "answer 1", "two"), requests.last().messages.map { it.text })
    }

    @Test
    fun nothingToRetryWhenTheChatIsEmptyOrEndsWithTheUsersMessage() = runBlocking {
        withTimeout(5000) { runner.state.first { it.loaded } }
        assertEquals(SendResult.EMPTY, runner.regenerateLast())
        assertEquals(0, calls.get())
    }

    @Test
    fun editReplacesTheNewestMessageAndItsAnswerAndKeepsOlderOnes() = runBlocking {
        sendAndWait("one", 2)
        sendAndWait("two", 4)
        withTimeout(5000) { while (runner.editLast("two, fixed") != SendResult.ACCEPTED) delay(5) }
        val after = idleWith(4).conversation.messages
        assertEquals(listOf("one", "answer 1", "two, fixed", "answer 3"), after.map { it.text })
        val saved = storage.load(runner.state.value.conversation.id)!!
        assertEquals("the file agrees with the screen", after.map { it.text }, saved.messages.map { it.text })
        assertEquals("the request did not include the old message or its answer", listOf("one", "answer 1", "two, fixed"), requests.last().messages.map { it.text })
    }

    @Test
    fun editAlsoWorksWhenTheNewestMessageHasNoAnswerYet() = runBlocking {
        sendAndWait("one", 2)
        // Remove the answer to leave a user message waiting for a reply.
        val conv = runner.state.value.conversation
        storage.save(conv.copy(messages = conv.messages.take(1)))
        runner.open(conv.id)
        withTimeout(5000) { runner.state.first { it.conversation.messages.size == 1 && !it.generating } }
        withTimeout(5000) { while (runner.editLast("one again") != SendResult.ACCEPTED) delay(5) }
        assertEquals(listOf("one again", "answer 2"), idleWith(2).conversation.messages.map { it.text })
    }

    @Test
    fun editRefusesEmptyTextAndAnEmptyChat() = runBlocking {
        withTimeout(5000) { runner.state.first { it.loaded } }
        assertEquals(SendResult.EMPTY, runner.editLast("hello"))
        sendAndWait("one", 2)
        assertEquals(SendResult.EMPTY, runner.editLast("   "))
        assertEquals(1, calls.get())
    }
}
