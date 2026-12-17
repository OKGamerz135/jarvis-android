package dev.jarvis.assistant.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class ColorPadTest {
    @Test fun channelsAreReadAndChangedOneAtATime() {
        val c = 0xFF2DD4A7.toInt()
        assertEquals(0x2D, ColorPad.channel(c, ColorPad.Channel.Red))
        assertEquals(0xD4, ColorPad.channel(c, ColorPad.Channel.Green))
        assertEquals(0xA7, ColorPad.channel(c, ColorPad.Channel.Blue))
        assertEquals(0xFF102DA7.toInt(), ColorPad.withChannel(0xFF2DD4A7.toInt(), ColorPad.Channel.Red, 0x10).let { ColorPad.withChannel(it, ColorPad.Channel.Green, 0x2D) })
    }

    @Test fun valuesOutsideTheRangeAreClamped() {
        assertEquals(0xFFFF0000.toInt(), ColorPad.withChannel(0xFF000000.toInt(), ColorPad.Channel.Red, 999))
        assertEquals(0xFF000000.toInt(), ColorPad.withChannel(0xFF0000FF.toInt(), ColorPad.Channel.Blue, -5))
    }

    @Test fun resultIsAlwaysOpaque() = assertEquals(0xFF, ColorPad.withChannel(0x00123456, ColorPad.Channel.Green, 1) ushr 24)

    @Test fun wheelTouchesGiveHueAndSaturation() {
        assertEquals(0f to 1f, ColorPad.wheelToHueSat(100f, 0f, 100f))        // right, rim = hue 0
        val down = ColorPad.wheelToHueSat(0f, 50f, 100f)                      // y grows downward, so 90 degrees
        assertEquals(90f, down.first, 0.01f); assertEquals(0.5f, down.second, 0.001f)
        assertEquals(1f, ColorPad.wheelToHueSat(500f, 0f, 100f).second, 0f)   // outside the rim = rim
        assertEquals(0f, ColorPad.wheelToHueSat(0f, 0f, 100f).second, 0f)     // centre = grey
    }

    @Test fun markerPositionRoundTrips() {
        for (h in listOf(0f, 33f, 90f, 200f, 359f)) for (s in listOf(0.2f, 0.7f, 1f)) {
            val (x, y) = ColorPad.hueSatToWheel(h, s, 120f)
            val (h2, s2) = ColorPad.wheelToHueSat(x, y, 120f)
            assertEquals(h, h2, 0.05f); assertEquals(s, s2, 0.001f)
        }
    }

    @Test fun zeroRadiusIsSafe() = assertEquals(0f to 0f, ColorPad.wheelToHueSat(3f, 4f, 0f))
}
