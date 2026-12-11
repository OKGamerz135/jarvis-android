package dev.jarvis.assistant.settings

import dev.jarvis.assistant.ai.PromptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D-8.4: the personality and profanity policy follows the BASE language of the conversation. A table of realistic
 * messages (not keywords) is pushed through the real detector and the real [PromptBuilder.styleReminder] at every slider
 * level. English-base messages must get the full English slider note; Hindi- or Marathi-base messages must get the tone
 * ladder and never an English swearing ladder; Off adds neither.
 *
 * Detection is a word-list heuristic. This table documents what it does; it does not prove it is right for every message.
 */
class BaseLanguagePolicyTest {
    private enum class Base { ENGLISH, INDIC }

    private val table = listOf(
        // plain English
        Base.ENGLISH to "Can you tell me what the weather is like and why it is so cold today",
        Base.ENGLISH to "I think the build is broken and I do not know what to do about it",
        Base.ENGLISH to "what the hell is going on with my phone, it keeps restarting for no reason",
        // English-base with a few Hindi or Marathi words
        Base.ENGLISH to "honestly this is so stupid and I think it is broken, mujhe samajh nahi aa raha",
        Base.ENGLISH to "I really do not know what to do about this project yaar, mujhe kuch samajh nahi aa raha",
        Base.ENGLISH to "can you please tell me what the plan is for tomorrow, mujhe bhi chalna hai",
        // Hindi-base, Romanized, with and without English words
        Base.INDIC to "kya haal hai bhai",
        Base.INDIC to "aaj mera mood kharab hai yaar, kuch samajh nahi aa raha",
        Base.INDIC to "yaar mujhe this project ka deadline bahut stress de raha hai, what should I do",
        Base.INDIC to "bhai tu pura pagal hai, mujhe nahi pata kya karna hai",
        // Marathi-base, Romanized, with and without English words
        Base.INDIC to "bhau kay chalu aahe",
        Base.INDIC to "mala khup bore hotay aaj",
        Base.INDIC to "Tu mala chutiya vatto",
        Base.INDIC to "Tu jar real life madhe asta tar tujhi aai zhavli asti",
        Base.INDIC to "mala ha meeting cancel karaychi aahe, tu mail la reply kar na",
        // Devanagari input (still Hindi/Marathi-base; the reply is Romanized)
        Base.INDIC to "मुझे नहीं पता क्या करना है",
        Base.INDIC to "मला काही कळत नाही, तू काय करतोस",
    )

    private fun note(level: Int, text: String) = PromptBuilder.styleReminder(JarvisSettings(profanity = level), listOf(text))

    @Test fun everyTableRowGetsThePolicyOfItsBaseLanguageAtEveryLevel() {
        for ((base, text) in table) for (level in 1..4) {
            val n = note(level, text)
            val english = Profanity.reminder(level, languageClause = false)
            when (base) {
                Base.ENGLISH -> {
                    assertTrue("L$level English slider for: $text", n.contains(english))
                    assertFalse("L$level no tone ladder for: $text", n.contains("personality level"))
                    assertFalse("L$level no Romanized-reply order for an English-base message: $text", n.contains("Reply in Romanized"))
                }
                Base.INDIC -> {
                    assertTrue("L$level tone ladder for: $text", n.contains("personality level $level"))
                    assertFalse("L$level no English swearing ladder for: $text", n.contains(english))
                    assertTrue("L$level Romanized reply for: $text", n.contains("Reply in Romanized"))
                    assertTrue(n.contains("Do not add swear words on purpose"))
                }
            }
        }
    }

    @Test fun offAddsNoPersonalityNoteForAnyRow() {
        for ((_, text) in table) {
            val n = note(0, text)
            assertFalse(text, n.contains("personality level"))
            assertFalse(text, n.contains(Profanity.reminder(1, languageClause = false)))
            assertFalse(text, n.contains("swear", true) && !n.contains("Do not add swear"))
        }
    }

    @Test fun aConversationKeepsItsBaseThroughShortFollowUpsAndChangesWhenTheUserDoes() {
        fun n(vararg t: String) = PromptBuilder.styleReminder(JarvisSettings(profanity = 3), t.toList())
        // Marathi-base chat, then "ok" and a lone English word: still the tone ladder
        assertTrue(n("mala khup bore hotay aaj", "ok").contains("personality level 3"))
        assertTrue(n("mala khup bore hotay aaj", "lol", "thanks").contains("personality level 3"))
        // then a clear English message: English slider
        val sw = n("mala khup bore hotay aaj", "Okay now please explain how the internet works and why it is so fast")
        assertTrue(sw.contains(Profanity.reminder(3, languageClause = false))); assertFalse(sw.contains("personality level"))
        // and back to Hindi: tone ladder again, and it is Hindi, not Marathi
        val back = n("Okay now please explain how the internet works and why it is so fast", "mujhe nahi pata kya karna hai yaar")
        assertTrue(back.contains("personality level 3") && back.contains("Reply in Romanized Hindi"))
    }

    @Test fun theNoteForEachBaseIsDeterministic() {
        for ((_, text) in table) assertEquals(note(2, text), note(2, text))
    }

    @Test fun userSwearingInHindiOrMarathiIsNeverTurnedIntoARefusalByTheNote() {
        for (t in listOf("Tu mala chutiya vatto", "bhai tu pura chutiya hai yaar, kya karu ab")) for (level in 1..4) {
            val n = note(level, t)
            assertTrue(n.contains("if I swear, do not scold or correct me"))
            for (w in listOf("refuse", "not allowed", "inappropriate", "cannot")) assertFalse("$w", n.contains(w, true))
        }
    }
}
