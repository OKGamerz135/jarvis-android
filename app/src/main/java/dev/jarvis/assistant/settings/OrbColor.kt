package dev.jarvis.assistant.settings

import dev.jarvis.assistant.ui.theme.AccentDerivation

/**
 * The orb's own colour, chosen with the colour wheel in Appearance. Pure Kotlin so every rule is tested on the JVM.
 * Nothing stored means "follow the theme" (the default blue/cyan identity).
 */
object OrbColorCodec {
    /** The one stored preference name (in the settings file, written on its own so no other setting can be affected). */
    const val KEY_NAME = "orb_color"

    /** Fixed lightness: the wheel picks hue and saturation, so the orb is bright enough on a dark and a light background. */
    const val LIGHTNESS = 0.55f

    /** A missing, unreadable or wrong-length value is "no choice" (the theme colour). It is never repaired on disk. */
    fun decode(raw: String?): Int? = raw?.let { HexColor.parse(it) }

    fun encode(argb: Int): String = HexColor.format(argb)

    /** The opaque colour for a point on the wheel. */
    fun fromWheel(hue: Float, saturation: Float): Int =
        AccentDerivation.fromHsl(hue.coerceIn(0f, 359.99f), saturation.coerceIn(0f, 1f), LIGHTNESS)

    /** Where a stored colour sits on the wheel, so the marker starts in the right place. */
    fun toWheel(argb: Int): Pair<Float, Float> {
        val h = Hsl.of(argb)
        return h.h to h.s
    }
}

/** [loaded] is false until the saved value has really been read; a choice is never written before that. */
data class OrbColorState(val color: Int? = null, val loaded: Boolean = false)
