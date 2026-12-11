package dev.jarvis.assistant.settings

import dev.jarvis.assistant.ai.PromptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D-8: the note on the user's newest message, built through the real [PromptBuilder.styleReminder] with the real settings.
 * Policy: English-base chats get the full slider; Hindi and Marathi (always Romanized unless Devanagari is explicitly
 * requested) get a tone ladder with no profanity prompting; mixed chats follow their base language.
 */
class StyleReminderTest {
    private val marathiLatin = listOf("Tu mala chutiya vatto")
    private val hindiLatin = listOf("mujhe nahi pata kya karna hai yaar")
    private val marathiDev = listOf("मला काही कळत नाही, तू काय करतोस")
    private val hindiDev = listOf("मुझे नहीं पता क्या करना है")
    private val english = listOf("Can you tell me what the weather is like and why it is so cold today")
    private val englishBaseMix = listOf("honestly this is so stupid and I think it is broken, mujhe samajh nahi aa raha")

    private val swearWords = listOf("saala", "chutiya (", "bhenchod", "madarchod", "bavlat", "dhakkan", "chirkut", "bakchodi", "bhasad", "bakwaas", "चूतिया", "साला", "बावळट")

    private fun note(level: Int, texts: List<String>, language: String = "") =
        PromptBuilder.styleReminder(JarvisSettings(profanity = level, language = language), texts)

    @Test fun theObservedMessageGetsRomanizedMarathiInstructionsAtEveryLevel() {
        for (lvl in 0..4) {
            val n = note(lvl, marathiLatin, "Marathi")
            assertTrue("level $lvl", n.contains("Reply in Romanized Marathi"))
            assertTrue(n.contains("Write in Latin letters only"))
            assertTrue(n.contains("do not use Devanagari unless I explicitly ask for it"))
            assertTrue(n.contains("not Hindi"))
            assertTrue(n.contains("tu / tula, not tumhi"))
            assertTrue(n.contains("not formal, bookish or textbook Marathi"))
        }
    }

    @Test fun everyStyleOfInputIsAnsweredInRomanizedLetters() {
        for (texts in listOf(hindiLatin, hindiDev, marathiLatin, marathiDev)) for (lvl in 0..4) {
            val n = note(lvl, texts)
            assertTrue(n.contains("Reply in Romanized "))
            assertTrue(n.contains("Write in Latin letters only"))
            assertFalse("no instruction to write Devanagari", n.contains("Write in Devanagari"))
        }
        assertTrue(note(2, hindiDev).contains("I wrote in Devanagari, but still reply in Latin letters unless I ask for Devanagari"))
        assertTrue(note(2, marathiDev).contains("I wrote in Devanagari, but still reply in Latin letters unless I ask for Devanagari"))
        assertFalse(note(2, hindiLatin).contains("I wrote in Devanagari"))
    }

    @Test fun devanagariInputIsStillRecognisedAsTheRightLanguage() {
        assertTrue(note(1, hindiDev).contains("Reply in Romanized Hindi"))
        assertTrue(note(1, marathiDev).contains("Reply in Romanized Marathi"))
        assertTrue(note(1, marathiDev).contains("This is Marathi, not Hindi"))
        assertTrue(note(1, hindiDev).contains("This is Hindi, not Marathi"))
    }

    @Test fun grammarAnchorsAreLatinForBothLanguages() {
        val mr = note(2, marathiLatin)
        assertTrue(mr.contains("aahe/ahe, nahi, kay, mala, tula") && mr.contains("Do not use Hindi forms such as hai, kya, mujhe"))
        val hi = note(2, hindiLatin)
        assertTrue(hi.contains("hai/hain, nahi, kya, mujhe") && hi.contains("Do not use Marathi forms such as aahe, mala"))
        for (n in listOf(note(2, marathiDev), note(2, hindiDev))) assertFalse(n.contains("आहे, नाही") || n.contains("है, नहीं"))
    }

    @Test fun mixedHindiOrMarathiBaseKeepsItsMixAndTheIndicPolicy() {
        val n = note(2, listOf("yaar mujhe this project ka deadline bahut stress de raha hai, what should I do"))
        assertTrue(n.contains("mixed with English words"))
        assertTrue(n.contains("Match my slang and my mix of English words"))
        assertTrue(n.contains("Tone: "))                       // Hindi-base: tone ladder
    }

    @Test fun englishBaseMessageWithAHindiWordUsesTheEnglishPolicy() {
        for (lvl in 1..4) {
            val n = note(lvl, englishBaseMix)
            assertTrue("level $lvl English slider note", n.contains(Profanity.reminder(lvl, languageClause = false)))
            assertTrue(n.contains("mostly English"))
            assertFalse(n.contains("Tone: "))
            assertFalse(n.contains("Reply in Romanized"))
        }
    }

    @Test fun levelZeroHasLanguageGuidanceButNoToneOrProfanityText() {
        for (texts in listOf(marathiLatin, hindiLatin, marathiDev, hindiDev)) {
            val n = note(0, texts)
            assertTrue(n.contains("Reply in Romanized"))
            assertFalse(n.contains("Tone: "))
            for (bad in swearWords + listOf("swear", "profan", "roast")) assertFalse(bad, n.contains(bad, true))
        }
    }

    @Test fun englishChatWithNoPreferenceAtLevelZeroAddsNothing() {
        assertEquals("", note(0, english))
        assertEquals("", note(0, emptyList()))
    }

    @Test fun englishChatsKeepTheFullSliderNoteAtEveryLevel() {
        for (lvl in 1..4) assertTrue(note(lvl, english).contains(Profanity.reminder(lvl, languageClause = false)))
        assertEquals(4, (1..4).map { note(it, english) }.toSet().size)
    }

    @Test fun theToneLadderDiffersPerLevelAndNeverPromptsProfanity() {
        for (texts in listOf(marathiLatin, hindiLatin, marathiDev, hindiDev)) {
            val notes = (1..4).map { note(it, texts) }
            assertEquals("each level is different", 4, notes.toSet().size)
            for ((i, n) in notes.withIndex()) {
                assertTrue(n.contains("personality level ${i + 1} (${Profanity.levels[i + 1].label})"))
                assertTrue(n.contains("Do not add swear words on purpose"))
                assertTrue(n.contains("if I swear, do not scold or correct me"))
                assertTrue(n.contains("be warm instead if I am hurting"))
                assertTrue(n.contains("Roast only what I actually said or did"))
                for (w in swearWords) assertFalse("$w at level ${i + 1}", n.contains(w, true))
                assertFalse(n.contains("Words for this level"))
            }
        }
        val t = (1..4).map { note(it, hindiLatin) }
        assertTrue(t[0].contains("light teasing") && t[1].contains("mild sarcasm") && t[2].contains("sharper roasts") && t[3].contains("boldest personality"))
    }

    @Test fun theUsersInputStyleBeatsAConflictingPreference() {
        assertTrue(note(4, marathiLatin, "Hindi").contains("preferred-language setting says Hindi, but this message is clearly Marathi, so follow the message"))
        assertTrue(note(4, hindiDev, "Marathi").contains("says Marathi, but this message is clearly Hindi"))
        assertTrue(note(2, marathiLatin, "Marathi").contains("names the language, not the script, so reply in Latin letters"))
    }

    @Test fun englishMessageWithAPreferenceUsesThePreferenceInRomanizedLetters() {
        val n = note(0, english, "Hindi")
        assertTrue(n.contains("reply in Hindi, in Romanized letters"))
    }

    @Test fun shortFollowUpKeepsTheEstablishedStyle() {
        assertTrue(note(2, marathiLatin + "lol").contains("Romanized Marathi"))
        assertTrue(note(2, marathiLatin + "lol").contains("Tone: "))
    }

    @Test fun orderIsLanguageThenPersonalityThenSize() {
        val n = note(3, marathiLatin)
        val a = n.indexOf("Language: my latest message")
        val b = n.indexOf("personality level 3")
        val c = n.indexOf("Size:")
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
