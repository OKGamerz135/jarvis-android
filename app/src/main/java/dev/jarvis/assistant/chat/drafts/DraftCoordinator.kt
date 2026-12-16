package dev.jarvis.assistant.chat.drafts

import dev.jarvis.assistant.chat.ChatRunner
import dev.jarvis.assistant.chat.SendResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The outcome of paste or restore. [Refused.message] is the sentence to show; nothing was changed unless said otherwise. */
sealed interface TransferResult {
    data object Done : TransferResult
    data class Refused(val message: String) : TransferResult
}

/**
 * Connects the draft logic to the chat runner (DM-01 S1). It holds no state of its own beyond what [DraftManager] holds.
 * Everything here is Android-free, so paste, restore and send are tested together with the real [ChatRunner].
 *
 * The one rule it keeps: a recovered draft is only ever placed in the box. [send] is the only function that reaches the
 * runner's send, and it is called only from the Send action, never from here on its own (O11).
 */
class DraftCoordinator(
    private val runner: ChatRunner,
    private val manager: DraftManager,
    private val scope: CoroutineScope,
) {
    val state get() = manager.state

    init {
        // Whenever the chat shows a different conversation, the box's draft is parked and the box is empty for the new one.
        scope.launch {
            runner.state.map { it.conversation.id }.distinctUntilChanged().collect { manager.onConversationChanged(it) }
        }
    }

    fun start() = manager.start()

    /** The user edited the box that belongs to [conversationId]. */
    fun onInput(conversationId: String, text: String) = manager.edit(conversationId, text)

    /**
     * The Send action. The box's own text is sent (the same function as always); if the runner refuses, the text goes
     * back into the box and no intent was written.
     */
    fun send(): SendResult {
        val conversationId = runner.state.value.conversation.id
        val composer = manager.state.value.composer
        val text = if (composer.conversationId == conversationId) composer.text else ""
        val handle = manager.beginSend(conversationId)
        val result = runner.send(text, handle)
        if (result != SendResult.ACCEPTED) handle?.abort()
        return result
    }

    /** W2: a fresh chat (or the current one if it is already fresh and empty), then the draft's own record is bound. */
    suspend fun pasteIntoNewChat(id: String, acknowledgeUnverified: Boolean = false): TransferResult {
        if (runner.state.value.generating) return TransferResult.Refused(DraftMessages.BUSY)
        refusal(manager.verifyBindable(id, acknowledgeUnverified))?.let { return it }
        val before = runner.state.value.conversation
        if (!before.isEmpty) {
            runner.newChat()
            // New chat does nothing while a reply or a provider switch is in progress; then nothing is changed here either.
            if (runner.state.value.conversation.id == before.id) return TransferResult.Refused(DraftMessages.BUSY)
        }
        return bindHere(id, acknowledgeUnverified)
    }

    /** W3: open the draft's original conversation (a failed load is reported), then bind the same record. */
    suspend fun restoreIntoOriginal(id: String): TransferResult {
        if (runner.state.value.generating) return TransferResult.Refused(DraftMessages.BUSY)
        val original = manager.state.value.items.firstOrNull { it.id == id }?.originalConversationId
            ?: return TransferResult.Refused(DraftMessages.ORIGINAL_MISSING)
        refusal(manager.verifyBindable(id))?.let { return it }
        if (runner.state.value.conversation.id != original) {
            val opened = CompletableDeferred<Boolean>()
            runner.open(original) { opened.complete(it) }
            if (!opened.await()) return TransferResult.Refused(DraftMessages.RESTORE_FAILED)
        }
        return bindHere(id)
    }

    private fun bindHere(id: String, acknowledgeUnverified: Boolean = false): TransferResult =
        refusal(manager.bind(id, runner.state.value.conversation.id, acknowledgeUnverified)) ?: TransferResult.Done

    private fun refusal(check: BindCheck): TransferResult? = when (check) {
        BindCheck.Ok -> null
        is BindCheck.Refused -> TransferResult.Refused(
            when (check.reason) {
                Refusal.UNREADABLE -> DraftMessages.UNREADABLE
                Refusal.UNREADABLE_LATER -> DraftMessages.UNREADABLE_LATER
                Refusal.NOT_FOUND, Refusal.REMOVED -> "This draft is no longer available."
                Refusal.SEND_UNCERTAIN -> DraftMessages.SEND_UNCERTAIN
                Refusal.SENDING, Refusal.NOT_VERIFIED -> "JARVIS is still checking this draft. Try again in a moment."
                Refusal.NOT_PARKED -> "This draft is already in the message box."
                Refusal.NO_CONVERSATION -> DraftMessages.BUSY
            },
        )
    }

    suspend fun discard(id: String): DiscardResult = manager.discard(id)

    // Fire-and-forget forms for the ViewModel, so it needs no coroutine code of its own. [onDone] gets null on success,
    // or the sentence to show when nothing was changed.
    fun pasteAsync(id: String, acknowledgeUnverified: Boolean, onDone: (String?) -> Unit) {
        scope.launch { onDone((pasteIntoNewChat(id, acknowledgeUnverified) as? TransferResult.Refused)?.message) }
    }

    fun restoreAsync(id: String, onDone: (String?) -> Unit) {
        scope.launch { onDone((restoreIntoOriginal(id) as? TransferResult.Refused)?.message) }
    }

    fun discardAsync(id: String, onDone: (DiscardResult) -> Unit) {
        scope.launch { onDone(discard(id)) }
    }

    fun flush() = manager.flush()
    fun retry() {
        manager.retryLoad()
        manager.retryNow()
        manager.retryUnreadable()
        manager.retryVerification()
    }
    fun dismissSendNotice() = manager.dismissSendNotice()
    fun dismissInfoNotice() = manager.dismissInfoNotice()
}
