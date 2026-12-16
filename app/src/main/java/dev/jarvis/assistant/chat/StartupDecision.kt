package dev.jarvis.assistant.chat

/**
 * The one saved-instance-state key for the active conversation (T-01 plan, 5.4 rule 10).
 * Defined once here; the ViewModel references the constant instead of repeating the literal.
 * One test deliberately asserts the exact value ("active_conversation") to pin it.
 */
const val ACTIVE_CONVERSATION_KEY = "active_conversation"

/**
 * The placeholder id of the conversation shown before the runner has loaded
 * (the same value as `ChatUiState`'s default). It is never a real conversation and must never be saved.
 */
const val PENDING_ID = "pending"

private fun isUsableId(id: String?): Boolean = id != null && id.isNotBlank() && id != PENDING_ID

/** How a launch must start: a genuine cold launch, or the restoration of one exact conversation. */
sealed interface StartupMode {
    /** A new empty chat; the newest saved chat is not opened. */
    data object ColdLaunch : StartupMode

    /** The conversation with exactly this id comes back. */
    data class Restore(val id: String) : StartupMode
}

/** The pure, Android-free startup decision. */
object StartupDecision {
    /**
     * [restoredId] is the value read from saved instance state, or null when there is none.
     * A missing, blank or placeholder id is treated as a cold launch, never as an id to restore.
     */
    fun decide(restoredId: String?): StartupMode =
        if (isUsableId(restoredId)) StartupMode.Restore(restoredId!!) else StartupMode.ColdLaunch
}

/** The save-time value of the active conversation id. */
object ActiveIdSnapshot {
    /**
     * Evaluated at the moment Android saves state, from the runner's current [state]; nothing is cached.
     *
     * - Before the runner has loaded: the originally restored id (null on a cold launch), never the placeholder.
     * - After it has loaded: the displayed conversation's id.
     * - A blank or placeholder id is never returned; the (valid) restored id, or null, is returned instead.
     *
     * Null means "save nothing", so a cold launch stays a cold launch.
     */
    fun idToSave(state: ChatUiState, restoredId: String?): String? {
        val restored = restoredId?.takeIf { isUsableId(it) }
        if (!state.loaded) return restored
        val current = state.conversation.id
        return if (isUsableId(current)) current else restored
    }
}
