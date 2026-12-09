package dev.jarvis.assistant.settings

import dev.jarvis.assistant.ui.theme.ThemePresets
import dev.jarvis.assistant.ui.theme.ThemeResolver
import dev.jarvis.assistant.ui.theme.WindowStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeStateTest {
    private val loading = AppearanceLoadStatus.Loading
    private val loaded = AppearanceLoadStatus.Loaded
    private val failed = AppearanceLoadStatus.Failed

    // ---- the saved state ---------------------------------------------------------------------------------------------

    @Test fun nothingStoredIsJarvisAndLoaded() {
        val s = ThemeStateFactory.fromStored(null, null)
        assertEquals(ThemeRef.DEFAULT, s.activeRef)
        assertEquals(loaded, s.status)
        assertTrue(s.themes.isEmpty())
        assertFalse(s.hasReadProblem)
    }

    @Test fun theInitialValueIsAFallbackNotALoadedState() {
        val s = ThemeState()
        assertEquals(loading, s.status)
        assertEquals(ThemeRef.DEFAULT, s.activeRef)
    }

    @Test fun aSavedPresetIsActive() {
        assertEquals(ThemeRef.Preset("ember"), ThemeStateFactory.fromStored("preset:ember", null).activeRef)
    }

    @Test fun unknownOrMalformedActiveValuesFallBackToJarvisWithoutBeingTreatedAsAProblem() {
        for (raw in listOf("preset:neon", "custom:gone", "junk", "")) {
            val s = ThemeStateFactory.fromStored(raw, null)
            assertEquals(raw, ThemeRef.DEFAULT, s.activeRef)
            assertEquals(raw, raw, s.activeRaw) // the stored text itself is kept as read, never rewritten
        }
    }

    @Test fun customThemesAreReadAndCanBeActive() {
        val raw = ThemeCodec.encode(listOf(ThemeFixtures.full))
        val s = ThemeStateFactory.fromStored("custom:${ThemeFixtures.full.id}", raw)
        assertEquals(ThemeRef.Custom(ThemeFixtures.full.id), s.activeRef)
        assertEquals(1, s.themes.size)
    }

    @Test fun corruptThemesNeverBreakTheStateAndAreReported() {
        val s = ThemeStateFactory.fromStored("custom:${ThemeFixtures.full.id}", "{not json")
        assertEquals(loaded, s.status)
        assertEquals(ThemeRef.DEFAULT, s.activeRef)
        assertTrue(s.themes.isEmpty())
        assertTrue(s.hasReadProblem)
    }

    @Test fun aNewerVersionOfTheThemesIsReportedAndLeftAlone() {
        val s = ThemeStateFactory.fromStored(null, "{\"v\":9,\"themes\":[]}")
        assertEquals(LibraryStatus.FutureVersion, s.library)
        assertTrue(s.hasReadProblem)
    }

    @Test fun aFailedReadIsAProblemToo() {
        assertTrue(ThemeState(status = failed).hasReadProblem)
    }

    @Test fun oneBadEntryStillLoadsTheOthersAndIsNotAProblem() {
        val good = ThemeCodec.encode(listOf(ThemeFixtures.full)).removePrefix("{\"v\":1,\"themes\":[").removeSuffix("]}")
        val s = ThemeStateFactory.fromStored(null, "{\"v\":1,\"themes\":[{\"id\":\"x\"},$good]}")
        assertEquals(1, s.themes.size)
        assertEquals(1, s.droppedEntries)
        assertFalse(s.hasReadProblem)
    }

    // ---- bounded startup ---------------------------------------------------------------------------------------------

    @Test fun theHoldWaitsForEitherReadWithinTheOneSharedLimit() {
        assertTrue(AppearanceStartup.shouldHold(loading, loaded, 0))
        assertTrue(AppearanceStartup.shouldHold(loaded, loading, 100))
        assertTrue(AppearanceStartup.shouldHold(loading, loading, 849))
        assertFalse(AppearanceStartup.shouldHold(loaded, loaded, 0))
    }

    @Test fun theLimitIsNotExtendedByTheThemeRead() {
        assertEquals(850L, AppearanceStartup.DEFAULT_HOLD_TIMEOUT_MS)
        assertFalse(AppearanceStartup.shouldHold(loading, loading, 850))
        assertFalse(AppearanceStartup.shouldHold(loaded, loading, 5_000))
    }

    @Test fun aFailedReadOfEitherStoreReleasesTheHoldAtOnce() {
        assertFalse(AppearanceStartup.shouldHold(failed, failed, 0))
        assertFalse(AppearanceStartup.shouldHold(loaded, failed, 0))
        assertFalse(AppearanceStartup.shouldHold(failed, loaded, 0))
    }

    @Test fun theOriginalSingleStatusRuleIsUnchanged() {
        assertTrue(AppearanceStartup.shouldHold(loading, 0))
        assertFalse(AppearanceStartup.shouldHold(loaded, 0))
        assertFalse(AppearanceStartup.shouldHold(failed, 0))
        assertFalse(AppearanceStartup.shouldHold(loading, 850))
    }

    // ---- default theme keeps the shipped path ------------------------------------------------------------------------

    @Test fun jarvisIsTheDefaultAndUsesTheShippedPath() {
        assertTrue(ThemeResolver.isDefault(null, emptyList()))
        assertTrue(ThemeResolver.isDefault("preset:jarvis", emptyList()))
        assertTrue(ThemeResolver.isDefault("custom:deleted", emptyList()))
        assertTrue(ThemeResolver.isDefault("garbage", emptyList()))
        assertFalse(ThemeResolver.isDefault("preset:aurora", emptyList()))
        assertFalse(ThemeResolver.isDefault("custom:${ThemeFixtures.full.id}", listOf(ThemeFixtures.full)))
        assertEquals(setOf("jarvis", "aurora", "ember", "graphite"), ThemePresets.ids)
    }

    // ---- window and bars follow the real background ------------------------------------------------------------------

    @Test fun theShippedBackgroundsGiveTheSameBarStyleTheModeFlagDid() {
        assertTrue(WindowStyle.isDarkBackground(0xFF060B1A.toInt()))   // jarvis_background_dark: light icons
        assertFalse(WindowStyle.isDarkBackground(0xFFF4F8FC.toInt()))  // jarvis_background_light: dark icons
    }

    @Test fun everyPresetBackgroundGetsTheRightIcons() {
        for (p in listOf(ThemePresets.aurora, ThemePresets.ember, ThemePresets.graphite)) {
            assertTrue(p.name, WindowStyle.isDarkBackground(p.background.dark))
            assertFalse(p.name, WindowStyle.isDarkBackground(p.background.light))
        }
    }

    @Test fun aLightBackgroundInDarkModeGetsDarkIcons() {
        // The case the mode flag got wrong: a custom theme whose Dark background is light.
        assertFalse(WindowStyle.isDarkBackground(0xFFE8F3F0.toInt()))
        assertTrue(WindowStyle.isDarkBackground(0xFF101010.toInt()))
        assertTrue(WindowStyle.isDarkBackground(0xFF000000.toInt()))
        assertFalse(WindowStyle.isDarkBackground(0xFFFFFFFF.toInt()))
    }
}
