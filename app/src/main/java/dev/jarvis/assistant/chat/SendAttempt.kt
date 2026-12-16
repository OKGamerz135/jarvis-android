package dev.jarvis.assistant.chat

/**
 * One attempt to send a user message whose id and surrounding bookkeeping the caller owns (DM-01, PD-1 part 4A).
 * [ChatRunner] calls these in order, after its send gate has accepted the message:
 * [beforeSave], the message is saved under [messageId], then [saved]; or [notSaved] if the save failed.
 * None of them may throw, and none of them is a condition of sending.
 */
interface SendAttempt {
    /** The id the saved user message will carry. The chat engine adds a message with this id at most once. */
    val messageId: String

    /** Called before the message is saved. A failure here is handled by the implementation; the send goes on. */
    suspend fun beforeSave()

    /** Called after the message was saved under [messageId]. */
    suspend fun saved()

    /** Called when the message could not be saved. */
    suspend fun notSaved()
}
