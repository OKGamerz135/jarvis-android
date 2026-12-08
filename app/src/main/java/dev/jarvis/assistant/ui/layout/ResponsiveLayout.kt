package dev.jarvis.assistant.ui.layout

// Pure Kotlin on purpose (no android.* or Compose imports) so every rule here can be unit-tested on the build server.

/** How much horizontal room the window has. Same thresholds as Material's window size classes, without the extra library. */
enum class WidthClass { Compact, Medium, Expanded }

object ResponsiveLayout {
    /** Windows at least this wide (dp) are [WidthClass.Medium]. */
    const val MEDIUM_MIN_DP: Int = 600

    /** Windows at least this wide (dp) are [WidthClass.Expanded]. */
    const val EXPANDED_MIN_DP: Int = 840

    /** Widest the main content column gets on a [WidthClass.Medium] window. */
    const val CONTENT_MAX_MEDIUM_DP: Int = 640

    /** Widest the main content column gets on a [WidthClass.Expanded] window. */
    const val CONTENT_MAX_EXPANDED_DP: Int = 720

    /** A chat bubble takes this share of the room it is given (the value ChatScreen already uses). */
    const val BUBBLE_FRACTION: Float = 0.88f

    /** A chat bubble never gets wider than this (dp). It only binds when the room exceeds about 636 dp, so phones are unchanged. */
    const val BUBBLE_MAX_DP: Float = 560f

    /** Zero or negative widths (not yet measured) count as [WidthClass.Compact]. */
    fun widthClassOf(widthDp: Int): WidthClass = when {
        widthDp >= EXPANDED_MIN_DP -> WidthClass.Expanded
        widthDp >= MEDIUM_MIN_DP -> WidthClass.Medium
        else -> WidthClass.Compact
    }

    /** The width limit for the content column in dp, or null for no limit. Compact windows are never limited. */
    fun contentMaxWidthDp(widthClass: WidthClass): Int? = when (widthClass) {
        WidthClass.Compact -> null
        WidthClass.Medium -> CONTENT_MAX_MEDIUM_DP
        WidthClass.Expanded -> CONTENT_MAX_EXPANDED_DP
    }

    /** The width a chat bubble should take out of [availableDp]: the usual share, capped. Never negative, never more than the room. */
    fun bubbleWidthDp(availableDp: Float): Float {
        if (!(availableDp > 0f)) return 0f
        return minOf(availableDp * BUBBLE_FRACTION, BUBBLE_MAX_DP)
    }
}
