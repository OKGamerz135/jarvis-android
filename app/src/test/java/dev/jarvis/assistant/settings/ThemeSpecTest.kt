package dev.jarvis.assistant.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeSpecTest {
    @Test fun textSizeFactorsAreTheApprovedOnes() {
        assertEquals(listOf(0.90f, 1.00f, 1.15f, 1.30f), TextSize.entries.map { it.factor })
        assertEquals(listOf("Small", "Default", "Large", "Larger"), TextSize.entries.map { it.label })
    }

    @Test fun unknownTextSizeReadsAsDefault() {
        assertEquals(TextSize.Default, TextSize.decode(null))
        assertEquals(TextSize.Default, TextSize.decode("huge"))
        assertEquals(TextSize.Large, TextSize.decode("large"))
    }

    @Test fun textScaleOnANormalPhoneIsTheStepFactor() {
        for (s in TextSize.entries) assertEquals(s.factor, TextScalePolicy.appliedFactor(s, 1.0f), 1e-6f)
    }

    @Test fun textScaleNeverPushesTheProductPastTheSystemMaximum() {
        for (system in listOf(0.85f, 1.0f, 1.15f, 1.3f, 1.5f, 1.7f, 2.0f)) {
            for (s in TextSize.entries) {
                val eff = TextScalePolicy.effectiveScale(s, system)
                assertTrue("system $system $s -> $eff", eff <= TextScalePolicy.MAX_EFFECTIVE + 1e-4f)
            }
        }
    }

    @Test fun textScaleNeverShrinksBelowTheMinimum() {
        for (system in listOf(0.5f, 0.7f, 0.85f, 1.0f)) {
            val eff = TextScalePolicy.effectiveScale(TextSize.Small, system)
            // A phone already set below the minimum is the person's choice; the app adds no further shrink.
            assertTrue("system $system -> $eff", eff >= minOf(system, TextScalePolicy.MIN_EFFECTIVE) - 1e-4f)
        }
    }

    @Test fun workedExamples() {
        assertEquals(1.30f, TextScalePolicy.appliedFactor(TextSize.Larger, 1.3f), 1e-5f)      // 1.69 on screen
        assertEquals(2.0f / 1.7f, TextScalePolicy.appliedFactor(TextSize.Larger, 1.7f), 1e-5f) // capped, 2.0 on screen
        assertEquals(1.0f, TextScalePolicy.appliedFactor(TextSize.Larger, 2.0f), 1e-5f)        // phone already at maximum
        assertEquals(1.0f, TextScalePolicy.appliedFactor(TextSize.Small, 0.85f), 1e-5f)        // already at the minimum
        assertEquals(0.9f, TextScalePolicy.appliedFactor(TextSize.Small, 1.0f), 1e-5f)
    }

    @Test fun nonsenseSystemScaleCountsAsNormal() {
        assertEquals(1.15f, TextScalePolicy.appliedFactor(TextSize.Large, Float.NaN), 1e-6f)
        assertEquals(1.15f, TextScalePolicy.appliedFactor(TextSize.Large, 0f), 1e-6f)
        assertEquals(1.15f, TextScalePolicy.appliedFactor(TextSize.Large, -2f), 1e-6f)
    }

    @Test fun defaultStepNeverChangesAnythingOnNormalPhones() {
        for (system in listOf(0.85f, 1.0f, 1.3f, 2.0f)) assertEquals(1.0f, TextScalePolicy.appliedFactor(TextSize.Default, system), 1e-6f)
    }

    @Test fun colourPairKeepsTwoSeparateValuesAndForcesOpaque() {
        val p = ColorPair(0x112233, 0xAABBCC).opaque()
        assertEquals(0xFF112233.toInt(), p.dark)
        assertEquals(0xFFAABBCC.toInt(), p.light)
        assertEquals(p.dark, p.pick(true))
        assertEquals(p.light, p.pick(false))
        assertEquals(0xFF000001.toInt(), p.withDark(0xFF000001.toInt()).dark)
        assertEquals(p.light, p.withDark(1).light)
    }

    @Test fun opaqueForcesEveryColour() {
        val o = ThemeFixtures.full.copy(accent = 0x00112233, userBubble = 0x00223344).opaque()
        assertEquals(0xFF, (o.accent ushr 24))
        assertEquals(0xFF, (o.userBubble!! ushr 24))
        assertEquals(0xFF, (o.background.dark ushr 24))
    }

    @Test fun themeRefParsesAndFormats() {
        assertEquals(ThemeRef.Preset("jarvis"), ThemeRef.parse("preset:jarvis"))
        assertEquals(ThemeRef.Custom("abc-123"), ThemeRef.parse("custom:abc-123"))
        assertEquals("preset:jarvis", ThemeRef.format(ThemeRef.DEFAULT))
        assertEquals("custom:abc", ThemeRef.format(ThemeRef.Custom("abc")))
        for (bad in listOf(null, "", "jarvis", "preset:", "preset:a b", "other:x", "custom:../x", ":x")) assertNull(bad, ThemeRef.parse(bad))
    }

    @Test fun anActiveThemeThatNoLongerExistsResolvesToTheDefault() {
        val t = listOf(ThemeFixtures.full)
        assertEquals(ThemeRef.Custom(ThemeFixtures.full.id), ThemeRef.resolve("custom:${ThemeFixtures.full.id}", t))
        assertEquals(ThemeRef.DEFAULT, ThemeRef.resolve("custom:gone", t))
        assertEquals(ThemeRef.DEFAULT, ThemeRef.resolve("preset:unknown", t))
        assertEquals(ThemeRef.DEFAULT, ThemeRef.resolve("garbage", t))
        assertEquals(ThemeRef.DEFAULT, ThemeRef.resolve(null, t))
        assertEquals(ThemeRef.Preset("aurora"), ThemeRef.resolve("preset:aurora", t, setOf("jarvis", "aurora")))
    }

    @Test fun idRule() {
        assertTrue(ThemeRef.isValidId("0f8fad5b-d9cb-469f-a165-70867728950e"))
        assertFalse(ThemeRef.isValidId(""))
        assertFalse(ThemeRef.isValidId("a".repeat(65)))
        assertFalse(ThemeRef.isValidId("has space"))
    }
}
