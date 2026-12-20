package dev.jarvis.assistant.chat

import dev.jarvis.assistant.ai.CallOptions
import dev.jarvis.assistant.ai.ChatRequest
import dev.jarvis.assistant.ai.ChatRole
import dev.jarvis.assistant.ai.LlmError
import dev.jarvis.assistant.ai.LlmException
import dev.jarvis.assistant.ai.LlmProvider
import dev.jarvis.assistant.providers.ProviderId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.UUID

/** Everything needed to make one request, already checked for key and consent. */
class ChatTarget(
    val provider: ProviderId,
    /** The name to show for [provider] (from its descriptor). Display only. */
    val providerLabel: String,
    val historyBudgetChars: Int,
    val model: String,
    val apiKey: String,
    val systemPrompt: String,
    /** Restates the personality setting on the newest user message of the request (not saved). Empty = none. */
    val styleReminder: String = "",
    /**
     * Builds the note from the user's recent messages (oldest first) so it can state the language and script they actually
     * wrote. When set it is used instead of [styleReminder]. Nothing here is sent anywhere or saved.
     */
    val styleFor: ((List<String>) -> String)? = null,
)

sealed interface GenResult {
    val conversation: Conversation

    data class Success(override val conversation: Conversation) : GenResult

    /** [error] is null only for a failure that isn't an LlmError. The conversation may hold a partial reply. */
    data class Failure(
        override val conversation: Conversation,
        val error: LlmError?,
        val exception: LlmException?,
        /** True when some reply text had already arrived (and was saved as an interrupted reply). */
        val partial: Boolean = false,
    ) : GenResult
}

class ChatEngine(
    private val storage: ChatStorage,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val memory: MemoryContext = NoMemory,
) {
    /**
     * Adds the user's message and saves it right away, so it survives a crash or a failed request.
     * A caller may supply [messageId] (DM-01 send identity). Adding is then idempotent: if the conversation already holds
     * a message with that id, nothing is added and nothing is saved.
     */
    fun addUserMessage(conv: Conversation, text: String, messageId: String? = null): Conversation {
        if (messageId != null && conv.messages.any { it.id == messageId }) return conv
        val now = clock()
        val base = if (conv.isEmpty) conv.copy(title = Conversation.titleFrom(text)) else conv
        val updated = base.withMessage(StoredMessage(messageId ?: newId(), ChatRole.USER, text, timeMillis = now))
        storage.save(updated)
        return updated
    }

    /** Removes the last message if it is an assistant answer, saves the shorter chat, and returns it. Anything else is returned unchanged. */
    fun dropLastAnswer(conv: Conversation): Conversation {
        if (conv.messages.lastOrNull()?.role != ChatRole.ASSISTANT) return conv
        val updated = conv.copy(messages = conv.messages.dropLast(1))
        storage.save(updated)
        return updated
    }

    /**
     * Removes the newest user message and the answer after it (if there is one), saves the shorter chat and returns it. Used by
     * Edit. Only the newest exchange can go; if the chat holds no user message it is returned unchanged.
     */
    fun dropLastExchange(conv: Conversation): Conversation {
        val lastUser = conv.messages.indexOfLast { it.role == ChatRole.USER }
        if (lastUser < 0) return conv
        val updated = conv.copy(messages = conv.messages.take(lastUser))
        storage.save(updated)
        return updated
    }

    /**
     * Asks the provider to answer the conversation as it stands. Saves the reply, or a partial reply marked
     * interrupted. Cancellation (the Stop button) saves the partial reply and then propagates.
     */
    suspend fun generate(
        conv: Conversation,
        target: ChatTarget,
        llm: LlmProvider,
        options: CallOptions,
        memoryNote: String = "",
        onPartial: (String) -> Unit,
    ): GenResult {
        val trimmed = HistoryTrimmer.select(conv.messages, target.historyBudgetChars).messages
        val recentUser = trimmed.filter { it.role == ChatRole.USER }.map { it.text }
        val history = withReminder(trimmed, target.styleFor?.invoke(recentUser) ?: target.styleReminder)
        // Relevant memories are added to a COPY of the system prompt for this request only. The saved conversation and
        // its history are never changed, and any memory failure just means "no memories", never a failed chat.
        val extra = try {
            memory.contextFor(conv.messages.filter { it.role == ChatRole.USER }.map { it.text })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ""
        }
        val system = listOf(target.systemPrompt, extra, memoryNote).filter { it.isNotBlank() }.joinToString("\n\n")
        val request = ChatRequest(target.model, target.apiKey, system, history)
        val reply = StringBuilder()
        try {
            llm.stream(request, options).collect { chunk ->
                // After Stop, nothing more may be appended or shown, even if a chunk was already in flight.
                currentCoroutineContext().ensureActive()
                reply.append(chunk)
                onPartial(reply.toString())
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) { savePartial(conv, target, reply.toString()) }
            throw e
        } catch (e: LlmException) {
            val saved = savePartial(conv, target, reply.toString())
            return GenResult.Failure(saved, e.error, e, partial = saved.messages.size > conv.messages.size)
        }
        val text = reply.toString()
        if (text.isBlank()) {
            return GenResult.Failure(conv, LlmError.Blocked("the model returned an empty reply"), null)
        }
        val done = conv.withMessage(assistantMessage(target, text, interrupted = false))
        storage.save(done)
        return GenResult.Success(done)
    }

    /** Adds the note to a copy of the newest user message. The saved conversation is never touched. */
    private fun withReminder(messages: List<dev.jarvis.assistant.ai.ChatMessage>, note: String): List<dev.jarvis.assistant.ai.ChatMessage> {
        val last = messages.lastOrNull()
        if (note.isBlank() || last == null || last.role != ChatRole.USER) return messages
        return messages.dropLast(1) + last.copy(text = last.text + "\n\n" + note)
    }

    private fun savePartial(conv: Conversation, target: ChatTarget, text: String): Conversation {
        if (text.isBlank()) return conv
        val updated = conv.withMessage(assistantMessage(target, text, interrupted = true))
        storage.save(updated)
        return updated
    }

    private fun assistantMessage(target: ChatTarget, text: String, interrupted: Boolean) = StoredMessage(
        id = newId(),
        role = ChatRole.ASSISTANT,
        text = text,
        provider = target.providerLabel,
        model = target.model,
        timeMillis = clock(),
        interrupted = interrupted,
    )
}
