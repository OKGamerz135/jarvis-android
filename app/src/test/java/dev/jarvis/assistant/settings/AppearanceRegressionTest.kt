package dev.jarvis.assistant.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Layer 1: provider-settings regression, plus source-text checks of the wiring. The text checks show the files say what
 * they should. They do not prove behaviour on a device. Real DataStore persistence is NOT exercised here: reaching it from
 * a JVM test would need a production constructor seam, which was ruled out. It is a documented gap covered on the device.
 */
class AppearanceRegressionTest {
    private fun mainRoot(): File =
        listOf(File("src/main"), File("app/src/main")).firstOrNull { File(it, "java/dev/jarvis/assistant/settings/SettingsRepository.kt").isFile }
            ?: throw AssertionError("cannot find src/main from ${File(".").absoluteFile}")

    private fun src(rel: String): String {
        val f = File(mainRoot(), "java/dev/jarvis/assistant/$rel")
        if (!f.isFile) throw AssertionError("missing file: ${f.path}")
        return f.readText()
    }

    // ---- provider settings stay as they were --------------------------------------------------------------------

    @Test fun providerDefaultsAreUnchanged() {
        val d = JarvisSettings()
        assertEquals(AiProvider.GEMINI, d.provider)
        assertEquals(AiProvider.entries, d.providerOrder)
        assertTrue(d.disabledProviders.isEmpty())
        assertTrue(d.acknowledged.isEmpty())
        assertTrue(d.failoverEnabled)
        assertTrue(d.memoryEnabled)
        for (p in AiProvider.entries) assertEquals(p.defaultModel, d.modelFor(p))
    }

    @Test fun changingAppearanceChangesNothingElse() {
        val base = JarvisSettings(provider = AiProvider.GROQ, failoverEnabled = false, disabledProviders = setOf(AiProvider.ZAI), profanity = 3)
        for (m in AppearanceMode.entries) assertEquals(base, base.copy(appearance = m).copy(appearance = base.appearance))
        val changed = base.copy(appearance = AppearanceMode.Dark)
        assertEquals(base.provider, changed.provider)
        assertEquals(base.providerOrder, changed.providerOrder)
        assertEquals(base.disabledProviders, changed.disabledProviders)
        assertEquals(base.acknowledged, changed.acknowledged)
        assertEquals(base.failoverEnabled, changed.failoverEnabled)
    }

    @Test fun everyProviderReadAndWriteLineIsStillInTheRepository() {
        val t = src("settings/SettingsRepository.kt")
        val lines = listOf(
            "val PROVIDER = stringPreferencesKey(\"provider\")", "val ACKNOWLEDGED = stringSetPreferencesKey(\"acknowledged_providers\")",
            "val ORDER = stringPreferencesKey(\"provider_order\")", "val DISABLED = stringSetPreferencesKey(\"disabled_providers\")",
            "val FAILOVER = booleanPreferencesKey(\"failover_enabled\")", "val GEMINI_MODEL = stringPreferencesKey(\"gemini_model\")",
            "provider = providers.provider,", "acknowledged = providers.acknowledged,", "providerOrder = providers.order,",
            "disabledProviders = providers.disabled,", "this[PROVIDER] = providers.provider", "this[ACKNOWLEDGED] = providers.acknowledged",
            "this[ORDER] = providers.order", "this[DISABLED] = providers.disabled", "ProviderPrefsCodec.encode(", "ProviderPrefsCodec.decode(",
        )
        for (l in lines) assertTrue("SettingsRepository.kt must still contain: $l", t.contains(l))
    }

    // ---- storage rules -------------------------------------------------------------------------------------------

    @Test fun appearanceIsOnlyWrittenOnAChangeOrAnExplicitPick() {
        val t = src("settings/SettingsRepository.kt")
        assertEquals("exactly two writes of the key", 2, Regex("""\[APPEARANCE\]\s*=""").findAll(t).count())
        assertTrue(t.contains("if (s.appearance != before.appearance) this[APPEARANCE] = AppearanceCodec.encode(s.appearance)"))
        assertTrue(t.contains("store.edit { it[APPEARANCE] = AppearanceCodec.encode(mode) }"))
        assertTrue(t.contains("stringPreferencesKey(AppearanceCodec.KEY_NAME)"))
    }

    @Test fun theViewModelNeverWritesTheFallback() {
        val t = src("settings/AppearanceViewModel.kt")
        assertEquals("two callers: setMode and the Studio reset (D-5f), both gated on a real read", 2, Regex("""repo\.setAppearance\(""").findAll(t).count())
        assertFalse(t.contains("repo.update"))
        assertFalse(t.contains(".edit"))
        assertTrue("setMode must be ignored until the value was really read", t.contains("if (_state.value.status != AppearanceLoadStatus.Loaded) return"))
    }

    // ---- startup wiring ------------------------------------------------------------------------------------------

    @Test fun startupDoesNotBlockTheMainThreadOrUseASplashDependency() {
        val t = src("MainActivity.kt")
        assertFalse("no runBlocking in MainActivity", t.contains("runBlocking"))
        assertFalse(t.contains("installSplashScreen"))
        assertFalse(t.contains("androidx.core.splashscreen"))
        assertFalse("no runBlocking in the ViewModel", src("settings/AppearanceViewModel.kt").contains("runBlocking"))
        assertTrue(t.contains("addOnPreDrawListener"))
        assertTrue(t.contains("AppearanceStartup.shouldHold("))
        assertTrue(t.contains("AppearanceStartup.DEFAULT_HOLD_TIMEOUT_MS"))
    }

    @Test fun composeWindowAndSystemBarsAllTakeTheSameResolvedValue() {
        val t = src("MainActivity.kt")
        assertTrue("one resolve() helper", t.contains("private fun resolve(state: AppearanceState, systemDark: Boolean)"))
        assertEquals("one definition plus four uses (initial window, mode collector, theme collector, Compose)", 5, Regex("""(?<![.\w])resolve\(""").findAll(t).count())
        assertTrue(t.contains("JarvisTheme(darkTheme = resolve(state, systemDark).dark, theme = theme)"))
        assertTrue(t.contains("applyWindowAppearance(resolve(appearance.state.value, systemDark))"))
        assertTrue(t.contains("applyWindowAppearance(resolve(it, systemDark))"))
        assertTrue("bar icons follow the background lightness (D-5c)", t.contains("val detectDark: (Resources) -> Boolean = { barsDark }"))
        assertTrue(t.contains("SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT, detectDark)"))
        assertTrue(t.contains("R.color.jarvis_background_dark") && t.contains("R.color.jarvis_background_light"))
        assertFalse("Compose must not use isSystemInDarkTheme() any more", t.contains("isSystemInDarkTheme"))
    }

    @Test fun theModeControlsLiveInTheAppearanceScreenAndOnlyWorkOnceTheSavedValueIsRead() {
        val t = src("ui/settings/AppearanceStudioScreen.kt")
        assertTrue(t.contains("enabled = mode.status == AppearanceLoadStatus.Loaded"))
        assertTrue(t.contains("onSelect = { vm.setMode(it) }"))
        assertTrue(t.contains("options = AppearanceMode.entries"))
        assertTrue("the System sentence still says what is shown now", t.contains("System follows your phone. Showing"))
        assertTrue(src("ui/settings/SettingsScreens.kt").contains("onClick = onOpenAppearance"))
    }
}
