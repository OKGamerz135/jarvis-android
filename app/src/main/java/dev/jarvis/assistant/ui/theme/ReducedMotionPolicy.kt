package dev.jarvis.assistant.ui.theme

// Pure Kotlin on purpose (no android.* imports) so it can be unit-tested on the build server.

/**
 * Decides when the app should skip its own animations. Android's "Remove animations" accessibility option (and the
 * developer "Animator duration scale = off") sets the animator duration scale to 0, which is what counts as reduced motion.
 */
object ReducedMotionPolicy {
    /** True when the animator duration scale is 0 or below. An unreadable (NaN) value is not treated as reduced. */
    fun isReduced(animatorDurationScale: Float): Boolean = animatorDurationScale <= 0f

    /** The duration to use: zero when motion is reduced, otherwise [baseMs] (never negative). */
    fun durationMs(baseMs: Int, reduced: Boolean): Int = if (reduced) 0 else baseMs.coerceAtLeast(0)
}
