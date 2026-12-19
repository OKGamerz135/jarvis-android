package dev.jarvis.assistant.ui.orb

/** What the orb is doing. Error is the red state shown while a failed request's message is on screen. */
enum class OrbState { Idle, Thinking, Responding, Error }

/**
 * Pure rules for the JARVIS orb, so the JVM can test them. The drawing itself is in JarvisOrb.kt.
 */
object OrbModel {
    /** A reply that starts streaming sooner than this is held back until this time has passed, so the thinking orb is seen. */
    const val MIN_THINKING_MS = 5000L

    /** The marble. Small on purpose: it must never cover the words. */
    const val MARBLE_DP = 112

    /** The orb beside the "Thinking..." bubble. */
    const val THINKING_DP = 96

    /** The compact ball beside a reply as the words are written. */
    const val COMPACT_DP = 18

    /** The idle orb resting behind the conversation. */
    const val BEHIND_DP = 140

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
