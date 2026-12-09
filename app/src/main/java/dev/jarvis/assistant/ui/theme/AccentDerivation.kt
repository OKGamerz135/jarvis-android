package dev.jarvis.assistant.ui.theme

/** Which palette a tone is being picked for. D-1 only follows the system; D-2 will supply a user choice. */
enum class PaletteMode { Dark, Light }

/**
 * Mode-aware tonal adjustment of one accent seed, so a single JARVIS accent stays readable on a dark and a light
 * surface. This is the compatibility foundation for user themes (D-5). D-1 does not use it for the shipped palette:
 * the approved literal values in [JarvisPalettes] are the source, and tests only require that this function meets
 * the same contrast rules.
 *
 * Pure Kotlin (opaque ARGB Ints), no Android or Compose types.
 */
object AccentDerivation {
    private const val STEP = 0.01f

    /**
     * Returns [seed] unchanged when it already reaches [minRatio] against [surface]. Otherwise it keeps the hue and
     * saturation and moves lightness (lighter on [PaletteMode.Dark], darker on [PaletteMode.Light]) until it does.
     * If even the extreme cannot reach [minRatio] (a surface in the middle of the range), the extreme is returned.
     */
    fun tone(seed: Int, mode: PaletteMode, surface: Int, minRatio: Double = 4.5): Int {
        if (Contrast.ratio(seed, surface) >= minRatio) return seed
        val hsl = toHsl(seed)
        var l = hsl[2]
        var best = seed
        while (true) {
            l = if (mode == PaletteMode.Dark) l + STEP else l - STEP
            if (l < 0f || l > 1f) return best
            best = fromHsl(hsl[0], hsl[1], l)
            if (Contrast.ratio(best, surface) >= minRatio) return best
        }
    }

    /** Black or white, whichever reads better on [color]. Always at least 4.5:1 for any opaque colour. */
    fun onColor(color: Int): Int {
        val black = 0xFF000000.toInt()
        val white = 0xFFFFFFFF.toInt()
        return if (Contrast.ratio(black, color) >= Contrast.ratio(white, color)) black else white
    }

    internal fun toHsl(argb: Int): FloatArray {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val l = (max + min) / 2f
        val d = max - min
        if (d == 0f) return floatArrayOf(0f, 0f, l)
        val s = d / (1f - kotlin.math.abs(2f * l - 1f))
        val h = when (max) {
            r -> ((g - b) / d) % 6f
            g -> (b - r) / d + 2f
            else -> (r - g) / d + 4f
        } * 60f
        return floatArrayOf(if (h < 0f) h + 360f else h, s, l)
    }

    internal fun fromHsl(h: Float, s: Float, l: Float): Int {
        val c = (1f - kotlin.math.abs(2f * l - 1f)) * s
        val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
        val m = l - c / 2f
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        fun ch(v: Float) = ((v + m) * 255f).let { kotlin.math.round(it).toInt().coerceIn(0, 255) }
        return (0xFF shl 24) or (ch(r1) shl 16) or (ch(g1) shl 8) or ch(b1)
    }
}
