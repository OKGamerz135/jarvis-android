package dev.jarvis.assistant.ai

import dev.jarvis.assistant.settings.JarvisSettings
import dev.jarvis.assistant.settings.LanguageGuidance
import dev.jarvis.assistant.settings.Profanity
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D-7: Hindi, Marathi, Romanized and mixed-language behaviour, and how it works with the EXISTING profanity slider.
 * These are checks on the prompt text. They prove the instructions are present and bounded; they cannot prove how well a
 * model follows them in Hindi or Marathi (that needs a real model and native readers).
 */
class MultilingualPromptTest {
    private fun prompt(level: Int, language: String = "") = PromptBuilder.build(JarvisSettings(profanity = level, language = language))

    @Test fun languageRulesAreInEveryPromptAndNameAllSupportedStyles() {
        for (level in 0..4) {
            val p = prompt(level)
            assertTrue(p.contains(LanguageGuidance.RULES))
            for (needle in listOf("Devanagari", "Romanized Hindi", "Romanized Marathi", "English with Hindi or Marathi words", "Always reply in Romanized Hindi or Romanized Marathi")) {
                assertTrue("level $level: $needle", p.contains(needle))
            }
        }
    }

    @Test fun theyKeepHindiAndMarathiApartAndDoNotSwitchAtRandom() {
        val r = LanguageGuidance.RULES
        assertTrue(r.contains("Keep Hindi and Marathi apart"))
        assertTrue(r.contains("never answer Marathi in Hindi"))
        assertTrue(r.contains("Once the user has settled on a language or a mix, stay in it"))
        assertTrue(r.contains("A single English word or name inside a Hindi or Marathi sentence is not a switch"))
        assertTrue(r.contains("not a translation"))
        assertTrue(r.contains("personality, humour and tone stay the same in every language"))
    }

    @Test fun theExistingLanguageSettingStillWorksAndIsNotDuplicated() {
        assertTrue(prompt(0).contains("Reply in the language the user writes in."))
        val hindi = prompt(0, "Hindi")
        assertTrue(hindi.contains("Reply in Hindi by default."))
        assertFalse(hindi.contains("language the user writes in."))
        // still the only language field
        val src = listOf("app/src/main/java/dev/jarvis/assistant/settings/JarvisSettings.kt", "src/main/java/dev/jarvis/assistant/settings/JarvisSettings.kt")
            .map { File(it) }.first { it.exists() }.readText()
        assertEquals(1, Regex("""val language: String""").findAll(src).count())
        assertEquals(1, Regex("""val profanity: Int""").findAll(src).count())
    }

    @Test fun levelZeroStaysCleanInEveryLanguage() {
        val p = prompt(0)
        assertTrue(p.contains(Profanity.OFF_RULE))
        for (lang in listOf("Hindi", "Marathi", "Romanized Hindi", "Romanized Marathi", "mixed-language")) assertTrue(lang, Profanity.OFF_RULE.contains(lang))
        // none of the swearing guidance, and no swear word at all, reaches a level-0 prompt
        for (banned in listOf(LanguageGuidance.SWEARING, LanguageGuidance.SWEARING_STRONG, LanguageGuidance.SWEARING_LIMITS, "saala", "chutiya", "ghanta", "bhenchod", "fuck")) {
            assertFalse(banned, p.contains(banned))
        }
        assertEquals(1, Regex("Profanity and insults: OFF").findAll(p).count())
        assertEquals("", PromptBuilder.styleReminder(JarvisSettings(profanity = 0)))
    }

    @Test fun swearingGuidanceComesOnlyFromTheExistingSliderLevels() {
        for (level in 1..4) {
            val p = prompt(level)
            assertTrue("level $level", p.contains(LanguageGuidance.SWEARING))
            assertTrue(p.contains(LanguageGuidance.SWEARING_LIMITS))
            assertFalse(p.contains("Profanity and insults: OFF"))
        }
        assertFalse(prompt(1).contains(LanguageGuidance.SWEARING_STRONG))
        assertFalse(prompt(2).contains(LanguageGuidance.SWEARING_STRONG))
        assertTrue(prompt(3).contains(LanguageGuidance.SWEARING_STRONG))
        assertTrue(prompt(4).contains(LanguageGuidance.SWEARING_STRONG))
        assertEquals(5, (0..4).map { prompt(it) }.toSet().size)
    }

    @Test fun profanityPolicyIsEnglishBaseOnlyAndNoHindiMarathiVocabularyIsPrompted() {
        val s = LanguageGuidance.SWEARING
        assertTrue(s.contains("conversations whose base language is English"))
        assertTrue(s.contains("do not add swear words on purpose in Hindi or Marathi"))
        assertTrue(s.contains("If a mild expression comes out naturally, that is fine"))
        assertTrue(s.contains("If the user themselves swears in Hindi or Marathi, don't scold, refuse or correct them"))
        assertTrue(s.contains("mostly English with a few Hindi or Marathi words counts as English"))
        for (level in 0..4) {
            val p = prompt(level, "Marathi")
            for (w in listOf("saala", "chutiya", "bavlat", "dhakkan", "chirkut", "bakchodi", "bhasad", "bhenchod", "madarchod", "bakwaas", "चूतिया", "साला", "बावळट"))
                assertFalse("level $level prompt must not prompt Hindi/Marathi profanity: $w", p.contains(w, true))
        }
    }

    @Test fun safetyBoundariesHoldInEveryLanguageAndLevel() {
        val l = LanguageGuidance.SWEARING_LIMITS
        for (needle in listOf("caste", "religion", "no threats", "no targeted harassment", "vulnerable or serious moment", "Permission to swear is not permission to be hostile", "resume")) {
            assertTrue(needle, l.contains(needle))
        }
        assertTrue(LanguageGuidance.SWEARING_STRONG.contains("sharper roasts and firmer words are fine in English"))
        for (level in 1..4) {
            val p = prompt(level)
            assertTrue(p.contains("no slurs, no hateful or discriminatory language, no threats")) // the existing hard limits are still there
            assertTrue(p.contains("genuinely sad, hurt or grieving"))
        }
    }

    @Test fun theProfanityPromptIsStillTheLastWordAndTheReminderCarriesTheLanguage() {
        val p = prompt(3, "Marathi")
        assertTrue(p.indexOf("Profanity and roast intensity: level 3") > p.indexOf(LanguageGuidance.RULES))
        for (level in 1..4) {
            val r = PromptBuilder.styleReminder(JarvisSettings(profanity = level))
            assertTrue(r.contains("Use the language and script I wrote in"))
            assertTrue(r.contains("be warm instead if I am hurting"))
        }
    }
}
