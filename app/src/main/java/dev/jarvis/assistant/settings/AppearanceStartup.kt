package dev.jarvis.assistant.settings

/** Where the first read of the saved appearance stands. */
enum class AppearanceLoadStatus { Loading, Loaded, Failed }

/**
 * What the UI knows about the appearance preference. Until the first read finishes (or fails) [mode] is the temporary
 * fallback, System. That fallback is a display value only. It is never written to storage.
 */
data class AppearanceState(
    val mode: AppearanceMode = AppearanceMode.System,
    val status: AppearanceLoadStatus = AppearanceLoadStatus.Loading,
)

object AppearanceStartup {
    /**
     * How long the first frame may be held back, in milliseconds, while the saved appearance is read. An initial value to
     * tune after measuring on a device, not a guarantee that the read finishes in time: if it does not, the app shows in
     * System mode and switches in place once the saved value arrives, so a brief wrong-theme frame is possible.
     */
    const val DEFAULT_HOLD_TIMEOUT_MS: Long = 850L

    /** Hold only while the read is still pending and the time limit has not passed. A failed or finished read releases at once. */
    fun shouldHold(status: AppearanceLoadStatus, elapsedMs: Long, timeoutMs: Long = DEFAULT_HOLD_TIMEOUT_MS): Boolean =
        status == AppearanceLoadStatus.Loading && elapsedMs < timeoutMs

    /**
     * The same hold, for the mode and the theme together: still pending while EITHER read is pending, within the one shared time
     * limit (the theme read does not extend it). A failed read of either counts as finished, so a broken theme store can never
     * keep the app from starting.
     */
    fun shouldHold(
        modeStatus: AppearanceLoadStatus,
        themeStatus: AppearanceLoadStatus,
        elapsedMs: Long,
        timeoutMs: Long = DEFAULT_HOLD_TIMEOUT_MS,
    ): Boolean = elapsedMs < timeoutMs &&
        (modeStatus == AppearanceLoadStatus.Loading || themeStatus == AppearanceLoadStatus.Loading)
}
