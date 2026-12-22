package dev.jarvis.assistant.settings

/**
 * How dark and how glowy the orb is. Two optional whole-number levels from 0 to [MAX_LEVEL], each stored on its own
 * (`orb_darkness`, `orb_glow`). Nothing stored means "automatic": no extra darkening on a dark screen, and on a light screen
 * the deeper colour and weaker glow the orb has always used there. Moving a slider stores a level that is used on both dark and
 * light screens.
 */
object OrbLook {
    const val KEY_DARKNESS = "orb_darkness"
    const val KEY_GLOW = "orb_glow"
    const val MAX_LEVEL = 10

    /** How far the orb colour is mixed towards black. Level 0 = none, level 10 = half. Automatic: none on dark, 40% on light. */
    fun darkenAmount(level: Int?, lightScreen: Boolean): Float =
        level?.coerceIn(0, MAX_LEVEL)?.let { it * 0.05f } ?: if (lightScreen) 0.40f else 0f

    /** How much of the glow is kept. Level 10 = all of it, level 0 = none. Automatic: all on dark, 45% on light. */
    fun glowScale(level: Int?, lightScreen: Boolean): Float =
        level?.coerceIn(0, MAX_LEVEL)?.let { it * 0.1f } ?: if (lightScreen) 0.45f else 1f

    /** The level a slider shows while nothing is stored: the nearest level to what automatic does on this screen. */
    fun shownDarkness(level: Int?, lightScreen: Boolean): Int =
        (level ?: Math.round(darkenAmount(null, lightScreen) / 0.05f)).coerceIn(0, MAX_LEVEL)

    fun shownGlow(level: Int?, lightScreen: Boolean): Int =
        (level ?: Math.round(glowScale(null, lightScreen) / 0.1f)).coerceIn(0, MAX_LEVEL)

    fun percent(level: Int): String = "${level.coerceIn(0, MAX_LEVEL) * 10}%"
}

/** The saved levels (null = automatic). Used by the drawing code through a composition local. */
data class OrbLookLevels(val darkness: Int? = null, val glow: Int? = null)

/** [loaded] is false until the saved values have really been read; a change is never written before that. */
data class OrbLookState(val levels: OrbLookLevels = OrbLookLevels(), val loaded: Boolean = false)
