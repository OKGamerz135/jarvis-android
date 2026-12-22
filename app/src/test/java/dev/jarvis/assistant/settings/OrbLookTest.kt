package dev.jarvis.assistant.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class OrbLookTest {
    private fun src(p: String) = File("src/main/java/dev/jarvis/assistant/$p").readText()

    @Test fun automaticKeepsTheLookTheOrbAlreadyHad() {
        assertEquals(0f, OrbLook.darkenAmount(null, lightScreen = false), 0f)
        assertEquals(1f, OrbLook.glowScale(null, lightScreen = false), 0f)
        assertEquals(0.40f, OrbLook.darkenAmount(null, lightScreen = true), 0f)
        assertEquals(0.45f, OrbLook.glowScale(null, lightScreen = true), 0f)
    }

    @Test fun aChosenLevelAppliesOnDarkAndLightScreensAlikeAndIsClamped() {
        for (light in listOf(false, true)) {
            assertEquals(0.25f, OrbLook.darkenAmount(5, light), 0.0001f)
            assertEquals(0.5f, OrbLook.glowScale(5, light), 0.0001f)
            assertEquals(0.5f, OrbLook.darkenAmount(99, light), 0.0001f)
            assertEquals(0f, OrbLook.glowScale(-4, light), 0f)
        }
        assertEquals(0f, OrbLook.darkenAmount(0, lightScreen = true), 0f)
    }

    @Test fun theSlidersStartNearWhatAutomaticDoes() {
        assertEquals(0, OrbLook.shownDarkness(null, false))
        assertEquals(8, OrbLook.shownDarkness(null, true))
        assertEquals(10, OrbLook.shownGlow(null, false))
        assertEquals(5, OrbLook.shownGlow(null, true))
        assertEquals(3, OrbLook.shownDarkness(3, true))
        assertEquals("30%", OrbLook.percent(3))
    }

    @Test fun twoNewKeysAreWrittenOnTheirOwnAndNothingStoredMeansAutomatic() {
        assertEquals("orb_darkness", OrbLook.KEY_DARKNESS)
        assertEquals("orb_glow", OrbLook.KEY_GLOW)
        val repo = src("settings/SettingsRepository.kt")
        assertTrue(repo.contains("intPreferencesKey(OrbLook.KEY_DARKNESS)"))
        assertTrue(repo.contains("intPreferencesKey(OrbLook.KEY_GLOW)"))
        assertTrue(repo.contains("if (level == null) it.remove(ORB_DARKNESS)"))
        assertTrue(repo.contains("if (level == null) it.remove(ORB_GLOW)"))
        val vm = src("settings/AppearanceViewModel.kt")
        assertTrue("nothing is written before the saved values were read", vm.contains("if (!_orbLook.value.loaded) return"))
        assertTrue(src("MainActivity.kt").contains("LocalOrbLook provides orbLook.levels"))
    }

    @Test fun theCardHasTwoSlidersAndAResetThatClearsBoth() {
        val card = src("ui/settings/OrbColorCard.kt")
        assertTrue(card.contains("title = \"Orb darkness\""))
        assertTrue(card.contains("title = \"Orb glow\""))
        assertTrue(card.contains("vm.setOrbDarkness(null); vm.setOrbGlow(null)"))
    }
}
