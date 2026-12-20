package dev.jarvis.assistant.settings

import dev.jarvis.assistant.ai.PromptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 20 Dec 2026 (owner request): Hindi and Marathi are not supported. JARVIS answers in English by default, never switches
 * language on its own, and when the user writes Hindi or Marathi it answers in English and says so once.
 * This replaces the earlier Romanized Hindi/Marathi policy tests. It checks the text the app sends; it cannot prove how a
 * model behaves.
 */
class EnglishOnlyLanguageTest {
    private val hindi = "yaar aaj mera mood kharab hai, kuch samajh nahi aa raha kya karun"
    private val marathi = "mala khup bore hotay aaj, kay karu mhanje tula kahi kalat nahi ka"
    private val english = "Can you tell me what the weather is like and why it is so cold today"
    private fun sys(level: Int = 0, language: String = "") = PromptBuilder.build(JarvisSettings(profanity = level, language = language))

    @Test fun theSystemPromptDefaultsToEnglishAndNeverSwitchesOnItsOwn() {
        for (level in 0..4) {
            val p = sys(level)
            assertTrue(p.contains("Reply in English by default. Never switch language on your own."))
            assertTrue(p.contains("Never switch language on your own. Use another language only when the user's latest message is clearly written in it"))
            assertTrue(p.contains("Hindi and Marathi are not supported"))
            assertFalse(p.contains("Reply in the language the user writes in"))
        }
    }

    @Test fun noPromptTellsTheModelToUseHindiMarathiOrRomanizedReplies() {
        val banned = listOf("Romanized", "Arre wah", "bas\"", "chhod", "thamb", "udya bhetuya", "kal milte hain", "Devanagari unless")
        for (level in 0..4) for (b in banned) assertFalse("L$level contains $b", sys(level).contains(b, true))
        for (level in 0..4) for (t in listOf(hindi, marathi, english))
            for (b in banned) assertFalse("note L$level contains $b", PromptBuilder.styleReminder(JarvisSettings(profanity = level), listOf(t)).contains(b, true))
    }

    @Test fun anOldStoredHindiOrMarathiLanguageValueIsIgnored() {
        for (v in listOf("Hindi", "Marathi", "marathi", "Romanized Hindi", "मराठी", "हिंदी")) {
            val p = sys(language = v)
            assertTrue(v, p.contains("Reply in English by default. Never switch language on your own."))
            assertFalse(v, p.contains("Reply in $v"))
        }
    }

    @Test fun anotherStoredLanguageStillWorks() {
        val p = sys(language = "French")
        assertTrue(p.contains("Reply in French by default"))
        assertFalse(p.contains("Reply in English by default. Never switch"))
    }

    @Test fun aHindiOrMarathiMessageGetsAnEnglishReplyNoteThatSaysSo() {
        for (t in listOf(hindi, marathi, "मुझे नहीं पता क्या करना है", "मला काही कळत नाही, तू काय करतोस")) for (level in 0..4) {
            val n = PromptBuilder.styleReminder(JarvisSettings(profanity = level), listOf(t))
            assertTrue("L$level $t", n.contains("Reply in English, and tell me once, briefly, that Hindi and Marathi are not supported"))
            assertFalse(n.contains("Reply in Romanized"))
        }
    }

    @Test fun anEnglishMessageGetsNoLanguageNote() {
        for (level in 0..4) assertFalse(PromptBuilder.styleReminder(JarvisSettings(profanity = level), listOf(english)).contains("Language:"))
    }

    @Test fun anEnglishMessageWithAFewHindiWordsIsTreatedAsEnglish() {
        val n = PromptBuilder.styleReminder(JarvisSettings(profanity = 2), listOf("I really do not know what to do about this project yaar, mujhe kuch samajh nahi aa raha"))
        assertFalse(n.contains("Language:"))
    }

    @Test fun theSafetyLimitsAndOffRuleSurviveTheLanguageRemoval() {
        for (level in 1..4) assertTrue(sys(level).contains("no insults based on caste, religion"))
        assertTrue(sys(0).contains("Profanity and insults: OFF"))
        assertTrue(sys(0).contains("This applies in every language."))
        assertTrue(sys(2).contains("drop all swearing until they say \"resume\""))
    }

    @Test fun theSizeCueStillFollowsTheLengthOfTheMessage() {
        assertTrue(StyleReminder.shapeNote("hey").contains("one short line"))
        assertTrue(StyleReminder.shapeNote("what is the plan for tomorrow then").contains("one or two short sentences"))
        assertEquals("", StyleReminder.shapeNote(null))
    }
}
