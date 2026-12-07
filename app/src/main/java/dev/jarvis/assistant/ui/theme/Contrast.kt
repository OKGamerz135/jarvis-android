package dev.jarvis.assistant.ui.theme

import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * WCAG 2.x contrast maths on opaque ARGB Ints.
 *
 * Pure Kotlin: no Android or Compose types, so plain JVM tests can use it. The sRGB linearisation threshold is
 * 0.04045 (the sRGB specification value; WCAG 2.0 text quotes 0.03928, which gives the same ratios to the precision
 * used here). Alpha is ignored; use [blend] first for translucent layers.
 */
object Contrast {
    fun relativeLuminance(argb: Int): Double {
        val r = linear((argb shr 16) and 0xFF)
        val g = linear((argb shr 8) and 0xFF)
        val b = linear(argb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /** Contrast ratio between two colours, from 1.0 (identical) to 21.0 (black on white). Symmetric. */
    fun ratio(a: Int, b: Int): Double {
        val la = relativeLuminance(a)
        val lb = relativeLuminance(b)
        val hi = maxOf(la, lb)
        val lo = minOf(la, lb)
        return (hi + 0.05) / (lo + 0.05)
    }

    /** [fg] drawn over [bg] at [alpha] (0.0 to 1.0), as an opaque colour. */
    fun blend(fg: Int, bg: Int, alpha: Double): Int {
        fun mix(shift: Int): Int {
            val f = (fg shr shift) and 0xFF
            val b = (bg shr shift) and 0xFF
            return (f * alpha + b * (1.0 - alpha)).roundToInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    private fun linear(channel: Int): Double {
        val c = channel / 255.0
        return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
}
