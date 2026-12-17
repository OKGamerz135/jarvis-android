package dev.jarvis.assistant.settings

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Pure maths for the colour wheel and the red/green/blue sliders. No Android types, so it is tested on the JVM. */
object ColorPad {
    enum class Channel { Red, Green, Blue }

    fun channel(argb: Int, c: Channel): Int = when (c) {
        Channel.Red -> (argb shr 16) and 0xFF
        Channel.Green -> (argb shr 8) and 0xFF
        Channel.Blue -> argb and 0xFF
    }

    /** The colour with one channel changed (clamped to 0..255). Always fully opaque. */
    fun withChannel(argb: Int, c: Channel, value: Int): Int {
        val v = value.coerceIn(0, 255)
        var r = channel(argb, Channel.Red)
        var g = channel(argb, Channel.Green)
        var b = channel(argb, Channel.Blue)
        when (c) { Channel.Red -> r = v; Channel.Green -> g = v; Channel.Blue -> b = v }
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    /** A touch at ([x], [y]) from the wheel's centre, on a wheel of [radius]: hue in degrees (0 = right, clockwise) and saturation 0..1. A touch outside the rim counts as the rim. */
    fun wheelToHueSat(x: Float, y: Float, radius: Float): Pair<Float, Float> {
        if (radius <= 0f) return 0f to 0f
        var deg = Math.toDegrees(atan2(y.toDouble(), x.toDouble())).toFloat()
        if (deg < 0f) deg += 360f
        val s = min(1f, sqrt(x * x + y * y) / radius)
        return deg.coerceIn(0f, 359.99f) to s
    }

    /** Where a colour's hue and saturation sit on the wheel, as an offset from the centre. The reverse of [wheelToHueSat]. */
    fun hueSatToWheel(hue: Float, sat: Float, radius: Float): Pair<Float, Float> {
        val rad = Math.toRadians(hue.toDouble())
        val d = sat.coerceIn(0f, 1f) * radius
        return (cos(rad) * d).toFloat() to (sin(rad) * d).toFloat()
    }
}
