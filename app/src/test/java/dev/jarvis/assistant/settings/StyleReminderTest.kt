package dev.jarvis.assistant.settings

import dev.jarvis.assistant.ai.PromptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D-7R: the note that goes on the user's newest message, built through the real [PromptBuilder.styleReminder] with the
 * real settings object, at every level of the EXISTING profanity slider.
 */
class StyleReminderTest {
    private val marathiLatin = listOf("Tu mala chutiya vatto")
    private val hindiLatin = listOf("mujhe nahi pata kya karna hai yaar")
    private val marathiDev = listOf("मला काही कळत नाही, तू काय करतोस")
    private val hindiDev = listOf("मुझे नहीं पता क्या करना है")
    private val english = listOf("Can you tell me what the weather is like and why it is so cold today")

    private fun note(level: Int, texts: List<String>, language: String = "") =
        PromptBuilder.styleReminder(JarvisSettings(profanity = level, language = language), texts)

    @Test fun theObservedMessageGetsRomanizedMarathiInstructionsAtEveryLevel() {
        for (lvl in 0..4) {
            val n = note(lvl, marathiLatin, "Marathi")
            assertTrue("level $lvl", n.contains("Romanized Marathi (written in Latin letters)"))
            assertTrue(n.contains("do not use Devanagari"))
            assertTrue(n.contains("not Hindi"))
            assertTrue(n.contains("tu / tula, not tumhi"))
            assertTrue(n.contains("not formal, bookish or textbook Marathi"))
        }
    }

    @Test fun eachOfTheFourStylesGetsItsOwnScriptInstruction() {
        assertTrue(note(2, hindiLatin).contains("Romanized Hindi") && note(2, hindiLatin).contains("Latin letters only"))
        assertTrue(note(2, hindiDev).contains("Devanagari Hindi") && note(2, hindiDev).contains("Write in Devanagari"))
        assertTrue(note(2, marathiDev).contains("Devanagari Marathi") && note(2, marathiDev).contains("Write in Devanagari"))
        assertFalse(note(2, marathiDev).contains("do not use Devanagari"))
    }

    @Test fun mixedInputGetsAMixedStyle() {
        val n = note(2, listOf("yaar mujhe this project ka deadline bahut stress de raha hai, what should I do"))
        assertTrue(n.contains("mixed with English words"))
        assertTrue(n.contains("Match my slang and my mix of English words"))
    }

    @Test fun levelZeroHasLanguageGuidanceButNoProfanityAndNoVocabulary() {
        for (texts in listOf(marathiLatin, hindiLatin, marathiDev, hindiDev)) {
            val n = note(0, texts)
            assertTrue(n.contains("Reply in"))
            for (bad in listOf("chutiya (", "bhenchod", "madarchod", "bavlat", "dhakkan", "swear", "profan", "roast")) assertFalse(bad, n.contains(bad, true))
        }
    }

    @Test fun englishChatWithNoPreferenceAtLevelZeroAddsNothing() {
        assertEquals("", note(0, english))
        assertEquals("", note(0, emptyList()))
    }

    @Test fun sliderNoteAndVocabularyAppearOnlyWhenTheSliderIsOn() {
        for (lvl in 1..4) {
            val n = note(lvl, marathiLatin)
            assertTrue("level $lvl slider note", n.contains(Profanity.reminder(lvl, languageClause = false)))
            assertTrue("level $lvl vocabulary", n.contains("Words for this level in my language"))
            assertTrue(n.contains("A swear word is optional"))
            assertTrue(n.contains("never use English swear words in a Hindi or Marathi reply"))
        }
    }

    @Test fun vocabularyGrowsWithTheLevelAndStaysBounded() {
        assertTrue(note(1, hindiLatin).contains("saala, bakwaas, pagal"))
        assertFalse(note(1, hindiLatin).contains("chutiya"))
        assertTrue(note(1, hindiLatin).contains("no stronger"))
        assertTrue(note(2, hindiLatin).contains("dhakkan"))
        assertTrue(note(3, hindiLatin).contains("chutiya"))
        assertFalse(note(3, hindiLatin).contains("bhenchod"))
        val unhinged = note(4, hindiLatin)
        assertTrue(unhinged.contains("bhenchod or madarchod only as a casual exclamation about the situation"))
        assertFalse(unhinged.contains("no stronger"))
    }

    @Test fun marathiNeverGetsInventedWords() {
        for (lvl in 1..4) {
            val n = note(lvl, marathiLatin)
            assertTrue(n.contains("Do not invent Marathi swear words"))
            assertTrue(n.contains("bavlat"))
            for (unverified in listOf("zavadya", "gadhav", "ghanta", "harami", "kamina")) assertFalse(unverified, n.contains(unverified))
        }
    }

    @Test fun theUsersInputStyleBeatsAConflictingPreference() {
        val n = note(4, marathiLatin, "Hindi")
        assertTrue(n.contains("preferred-language setting says Hindi, but this message is clearly Marathi, so follow the message"))
        val m = note(4, hindiDev, "Marathi")
        assertTrue(m.contains("says Marathi, but this message is clearly Hindi"))
        // A matching preference only names the language; the script stays the user's.
        assertTrue(note(2, marathiLatin, "Marathi").contains("names the language, not the script, so keep my script"))
    }

    @Test fun englishMessageWithAPreferenceUsesThePreference() {
        assertTrue(note(0, english, "Hindi").contains("reply in Hindi"))
    }

    @Test fun shortFollowUpKeepsTheEstablishedStyle() {
        val n = note(2, marathiLatin + "lol")
        assertTrue(n.contains("Romanized Marathi"))
    }

    @Test fun orderIsLanguageThenSliderThenVocabulary() {
        val n = note(3, marathiLatin)
        val a = n.indexOf("Language: my latest message")
        val b = n.indexOf(Profanity.reminder(3, languageClause = false))
        val c = n.indexOf("Words for this level")
        assertTrue(a in 0 until b && b < c)
    }

    @Test fun safetyLimitsAndTheOffRuleAreNotWeakenedByTheNote() {
        val sys = PromptBuilder.build(JarvisSettings(profanity = 4, language = "Marathi"))
        assertTrue(sys.contains(LanguageGuidance.SWEARING_LIMITS))
        assertTrue(sys.contains(LanguageGuidance.SWEARING_STRONG))
        val off = PromptBuilder.build(JarvisSettings(profanity = 0, language = "Marathi"))
        assertTrue(off.contains(LanguageGuidance.OFF_COVERS_LANGUAGES))
        assertFalse(off.contains(LanguageGuidance.SWEARING_STRONG))
    }

    @Test fun withoutRecentTextsTheOldBehaviourIsUnchanged() {
        for (lvl in 0..4) assertEquals(Profanity.reminder(lvl), PromptBuilder.styleReminder(JarvisSettings(profanity = lvl)))
    }

    @Test fun noNewSettingOrStorageKeyWasAdded() {
        val src = java.io.File("src/main/java/dev/jarvis/assistant/settings").walkTopDown().filter { it.extension == "kt" }
            .joinToString("\n") { it.readText() }
        val keys = Regex("""(?:stringPreferencesKey|intPreferencesKey|booleanPreferencesKey)\("([^"]+)"\)""").findAll(src).map { it.groupValues[1] }.toList()
        assertTrue(keys.contains("profanity") && keys.contains("language"))
        assertFalse(keys.any { it.contains("script", true) || it.contains("hinglish", true) || it.contains("marathi", true) })
    }
}
