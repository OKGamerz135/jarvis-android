package dev.jarvis.assistant.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Layer 1, source text, for D-5c. It proves the wiring is present and that the protected storage was not touched. It does not
 * prove DataStore persistence or what is on screen: those need the device.
 */
class ThemeWiringTest {
    private val root = listOf(File("src/main/java/dev/jarvis/assistant"), File("app/src/main/java/dev/jarvis/assistant")).first { it.isDirectory }
    private fun src(p: String) = File(root, p).readText()

    @Test fun themesLiveInTheirOwnDataStoreFile() {
        val t = src("settings/AppearanceThemeRepository.kt")
        assertTrue(t.contains("""preferencesDataStore(name = "jarvis_appearance")"""))
        assertFalse(t.contains("""preferencesDataStore(name = "jarvis_settings")"""))
        assertTrue(src("settings/SettingsRepository.kt").contains("""preferencesDataStore(name = "jarvis_settings")"""))
    }

    @Test fun theProviderSettingsFilesDoNotKnowAboutThemes() {
        for (f in listOf("settings/SettingsRepository.kt", "settings/JarvisSettings.kt")) {
            val t = src(f)
            assertFalse(f, t.contains("appearance_theme") || t.contains("appearance_themes") || t.contains("ThemeRef") || t.contains("ThemeCodec"))
        }
    }

    @Test fun theThemeStoreIsOnlyWrittenBySetActiveInOneKeyWrite() {
        val t = src("settings/AppearanceThemeRepository.kt")
        // two writers: setActive (one key) and apply (D-5f, the library's own output inside one edit)
        assertEquals(2, Regex("""\.edit\s*(\{|\()""").findAll(t).count())
        assertTrue(t.contains("store.edit { it[ACTIVE] = ThemeRef.format(ref) }"))
        assertFalse("reads must not write", t.substringBefore("suspend fun setActive").contains("store.edit"))
        assertTrue(t.contains("if (it is IOException) emit(emptyPreferences()) else throw it"))
    }

    @Test fun theViewModelReadsBothStoresIndependentlyAndNeverWritesTheFallback() {
        val t = src("settings/AppearanceViewModel.kt")
        assertTrue(t.contains("themeRepo.stored.collect"))
        assertTrue(t.contains("_themeState.value = ThemeState(status = AppearanceLoadStatus.Failed)"))
        assertTrue("selectPreset must wait for a real read", t.contains("if (_themeState.value.status != AppearanceLoadStatus.Loaded) return"))
        assertTrue(t.contains("if (id !in ThemePresets.ids) return"))
        assertEquals("selectPreset, useTheme, resetAll and saveTheme (use after save)", 4, Regex("""themeRepo\.setActive\(""").findAll(t).count())
        assertFalse(t.contains("runBlocking"))
        assertFalse(t.contains(".edit"))
    }

    @Test fun startupHoldCoversBothReadsWithinTheSameLimit() {
        val t = src("MainActivity.kt")
        assertTrue(t.contains("appearance.themeState.value.status"))
        assertTrue(t.contains("AppearanceStartup.DEFAULT_HOLD_TIMEOUT_MS"))
        assertFalse(t.contains("runBlocking"))
    }

    @Test fun theWindowFollowsTheActiveThemeAndFallsBackToTheXmlColours() {
        val t = src("MainActivity.kt")
        assertTrue(t.contains("activeTheme?.variant(dark)?.roles?.background"))
        assertTrue(t.contains("getColor(if (dark) R.color.jarvis_background_dark else R.color.jarvis_background_light)"))
        assertTrue(t.contains("WindowStyle.isDarkBackground(background)"))
    }

    @Test fun plainJarvisKeepsTheShippedPaletteAtTheCallSite() {
        val t = src("MainActivity.kt")
        assertTrue(t.contains("if (ThemeResolver.isDefault(t.activeRaw, t.themes)) null"))
    }

    @Test fun theAppearanceScreenOffersTheFourBuiltInThemesAndSavesOnlyOnceRead() {
        val m = src("settings/StudioModel.kt")
        assertTrue(m.contains("ThemePresets.all.map"))
        val t = src("ui/settings/AppearanceStudioScreen.kt")
        assertTrue(t.contains("vm.useTheme(item.ref)"))
        assertTrue(t.contains("val ready = themeState.status == AppearanceLoadStatus.Loaded"))
        assertTrue("the mode chips are intact", t.contains("options = AppearanceMode.entries") && t.contains("onSelect = { vm.setMode(it) }"))
        assertTrue(t.contains("themeState.hasReadProblem"))
    }

    @Test fun noProviderScreenOrProviderCodeIsTouchedByTheWiring() {
        for (f in listOf("settings/AppearanceThemeRepository.kt", "settings/AppearanceViewModel.kt", "ui/settings/AppearanceStudioScreen.kt", "ui/settings/ThemeEditor.kt")) {
            val t = src(f)
            for (banned in listOf("ProviderId", "SecureKeyStore", "OkHttp", "ProvidersScreen", "ProviderScreen")) assertFalse("$f mentions $banned", t.contains(banned))
        }
    }
}
