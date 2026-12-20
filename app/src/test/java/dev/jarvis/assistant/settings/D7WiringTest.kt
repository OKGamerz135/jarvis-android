package dev.jarvis.assistant.settings

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** D-7: the multilingual work reuses the existing language and profanity settings and changes no plumbing. Source-text wiring only. */
class D7WiringTest {
    private fun src(p: String): String {
        val c = listOf("app/src/main/java/dev/jarvis/assistant/", "src/main/java/dev/jarvis/assistant/")
        return c.map { File(it + p) }.first { it.exists() }.readText()
    }

    @Test fun noNewSettingOrPersistenceKeyWasAdded() {
        val repo = src("settings/SettingsRepository.kt")
        assertEquals(1, Regex("""stringPreferencesKey\("language"\)""").findAll(repo).count())
        assertEquals(1, Regex("""intPreferencesKey\("profanity"\)""").findAll(repo).count())
        val settings = src("settings/JarvisSettings.kt")
        assertEquals(1, Regex("""val profanity: Int""").findAll(settings).count())
        assertFalse(settings.contains("val multilingual"))
        assertFalse(settings.contains("val hinglish"))
    }

    @Test fun theSliderIsStillTheOnlyProfanityControlAndStillRangesZeroToFour() {
        assertTrue(src("settings/JarvisSettings.kt").contains("const val MAX = 4"))
        val ui = src("ui/settings/SettingsScreens.kt")
        assertTrue(ui.contains("Profanity.MAX"))
        assertEquals(1, Regex("""SliderRow\(""").findAll(ui).count())  // 19 Dec: humour merged into this slider
    }

    @Test fun theGuidanceReachesTheModelThroughTheSameTwoExistingPaths() {
        val builder = src("ai/PromptBuilder.kt")
        assertTrue(builder.contains("appendLine(LanguageGuidance.RULES)"))
        assertTrue(builder.contains("appendLine(Profanity.of(s.profanity).prompt)"))
        val source = src("chat/SettingsProviderSource.kt")
        assertTrue(source.contains("systemPrompt = PromptBuilder.build(s)"))
        assertTrue(source.contains("styleReminder = PromptBuilder.styleReminder(s)"))
    }

    @Test fun guidanceIsPurePromptTextWithNoNetworkOrStorageCode() {
        val g = src("settings/LanguageGuidance.kt")
        for (banned in listOf("import android", "http", "DataStore", "okhttp", "Uri", "Intent")) assertFalse(banned, g.contains(banned))
    }

    @Test fun theLanguageFieldWasRemovedFromTheScreenButTheSettingAndPromptRulesRemain() {
        // The owner removed the Preferred language field (19 Dec 2026). The stored value stays; since 20 Dec 2026 the prompt defaults to English and ignores Hindi/Marathi values.
        val ui = src("ui/settings/SettingsScreens.kt")
        assertFalse(ui.contains("Preferred language"))
        assertTrue(src("settings/JarvisSettings.kt").contains("val language: String = \"\""))
        assertTrue(src("ai/PromptBuilder.kt").contains("Reply in English by default. Never switch language on your own."))
    }
}
