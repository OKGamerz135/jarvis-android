package dev.jarvis.assistant.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Layer 1: pure calculation checks on the accent helper. They say nothing about how anything is drawn. */
class AccentDerivationTest {
    private val darkSurface = 0xFF0A0F1A.toInt()
    private val lightSurface = 0xFFF4F8FC.toInt()
    private val seeds = listOf(0x5BA8FF, 0x4FD8EB, 0x0A5BC4, 0x00687A, 0xFF0000, 0x00FF00, 0xFFFF00, 0x7A00CC, 0x808080)
        .map { 0xFF000000.toInt() or it }

    @Test fun aSeedThatAlreadyPassesIsReturnedUnchanged() {
        assertEquals(0xFF5BA8FF.toInt(), AccentDerivation.tone(0xFF5BA8FF.toInt(), PaletteMode.Dark, darkSurface))
        assertEquals(0xFF0A5BC4.toInt(), AccentDerivation.tone(0xFF0A5BC4.toInt(), PaletteMode.Light, lightSurface))
    }

    @Test fun everyDerivedToneReachesTheRequiredContrast() {
        for (seed in seeds) {
            val dark = AccentDerivation.tone(seed, PaletteMode.Dark, darkSurface)
            val light = AccentDerivation.tone(seed, PaletteMode.Light, lightSurface)
            assertTrue("dark ${hex(seed)} -> ${hex(dark)} = ${Contrast.ratio(dark, darkSurface)}", Contrast.ratio(dark, darkSurface) >= 4.5)
            assertTrue("light ${hex(seed)} -> ${hex(light)} = ${Contrast.ratio(light, lightSurface)}", Contrast.ratio(light, lightSurface) >= 4.5)
        }
    }

    @Test fun darkModeMovesLighterAndLightModeMovesDarker() {
        val darkSeed = 0xFF0A5BC4.toInt()
        val lightSeed = 0xFF5BA8FF.toInt()
        assertTrue(Contrast.relativeLuminance(AccentDerivation.tone(darkSeed, PaletteMode.Dark, darkSurface)) > Contrast.relativeLuminance(darkSeed))
        assertTrue(Contrast.relativeLuminance(AccentDerivation.tone(lightSeed, PaletteMode.Light, lightSurface)) < Contrast.relativeLuminance(lightSeed))
    }

    @Test fun onColourAlwaysReachesFourPointFive() {
        for (grey in 0..255 step 5) {
            val c = 0xFF000000.toInt() or (grey shl 16) or (grey shl 8) or grey
            assertTrue("grey $grey", Contrast.ratio(AccentDerivation.onColor(c), c) >= 4.5)
        }
        for (seed in seeds) assertTrue(hex(seed), Contrast.ratio(AccentDerivation.onColor(seed), seed) >= 4.5)
    }

    private fun hex(argb: Int) = "#%06X".format(argb and 0xFFFFFF)
}
