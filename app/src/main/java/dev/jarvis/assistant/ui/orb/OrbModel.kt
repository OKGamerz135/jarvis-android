package dev.jarvis.assistant.ui.orb

/** What the orb is doing. Error is the red state shown while a failed request's message is on screen. */
enum class OrbState { Idle, Thinking, Responding, Error }

/**
 * Pure rules for the JARVIS orb, so the JVM can test them. The drawing itself is in JarvisOrb.kt.
 */
object OrbModel {
    /** A reply is held back until this long after the question was sent, so the thinking orb is seen. */
    const val MIN_THINKING_MS = 5000L

    /** The marble under the welcome words (owner asked for 50% more than 112). */
    const val MARBLE_DP = 168

    /** Kept for callers that want the thinking size on its own: 50% more than 96. */
    const val THINKING_DP = 144

    /** The box of the small ball the words come out of. The ball drawn inside is half of this wide (see [DOT_DP]). */
    const val COMPACT_DP = 32

    /** The visible width of that ball: the size of one line of text in the chat (bodyLarge is 16 sp). */
    const val DOT_DP = 16

    /** The orb resting behind the conversation, and the place the thinking orb stays (50% more than 140). */
    const val BEHIND_DP = 210

    /** How see-through the resting orb is, so a bubble that crosses it stays readable. */
    const val BEHIND_ALPHA = 0.85f

    /** The orb is drawn in the middle 62% of its box; the rest is glow. */
    const val BODY_FRACTION = 0.62f

    /** [problem] is true while a failed request's message is shown. A request in progress wins over an old problem. */
    fun stateFor(generating: Boolean, hasText: Boolean, problem: Boolean): OrbState = when {
        generating && hasText -> OrbState.Responding
        generating -> OrbState.Thinking
        problem -> OrbState.Error
        else -> OrbState.Idle
    }

    /** Whether the streamed words may be shown yet. Without animations there is nothing to watch, so nothing is held back. */
    fun revealText(elapsedMs: Long, reducedMotion: Boolean): Boolean = reducedMotion || elapsedMs >= MIN_THINKING_MS

    /** Turns per second of the swirl. */
    fun speed(state: OrbState): Float = when (state) {
        OrbState.Idle -> 0.06f
        OrbState.Thinking -> 0.35f
        OrbState.Responding -> 0.2f
        OrbState.Error -> 0.03f
    }

    /** How fast the liquid-glass animation runs, in animation seconds per real second. */
    fun timeRate(state: OrbState): Float = when (state) {
        OrbState.Idle -> 0.45f
        OrbState.Thinking -> 2.2f
        OrbState.Responding -> 1.2f
        OrbState.Error -> 0.15f
    }

    /** Brightness of the light folds. */
    fun energy(state: OrbState): Float = when (state) {
        OrbState.Idle -> 0.8f
        OrbState.Thinking -> 1.3f
        OrbState.Responding -> 1.0f
        OrbState.Error -> 0.9f
    }

    /** 0..1 brightness of the glow around the orb. */
    fun glow(state: OrbState): Float = when (state) {
        OrbState.Idle -> 0.45f
        OrbState.Thinking -> 1.0f
        OrbState.Responding -> 0.7f
        OrbState.Error -> 0.85f
    }

    /** How far the orb breathes in and out (fraction of its radius). */
    fun pulse(state: OrbState): Float = when (state) {
        OrbState.Idle -> 0.015f
        OrbState.Thinking -> 0.07f
        OrbState.Responding -> 0.03f
        OrbState.Error -> 0.0f
    }

    fun description(state: OrbState): String = when (state) {
        OrbState.Idle -> "JARVIS is ready"
        OrbState.Thinking -> "JARVIS is thinking"
        OrbState.Responding -> "JARVIS is replying"
        OrbState.Error -> "Something went wrong"
    }
}
