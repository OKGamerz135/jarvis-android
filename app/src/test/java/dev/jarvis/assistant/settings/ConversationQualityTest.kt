package dev.jarvis.assistant.settings

import dev.jarvis.assistant.ai.PromptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Conversational quality, as seen in the prompt the app sends. Hindi and Marathi guidance was removed on 20 Dec 2026
 * (owner request): see [EnglishOnlyLanguageTest] for the language rules. What remains here is the English slider ladder,
 * the conversation block and the size cue.
 */
class ConversationQualityTest {
    @Test fun aGreetingGetsAOneLineCueAndALongQuestionDoesNot() {
        for (level in 1..4) {
            assertTrue(PromptBuilder.styleReminder(JarvisSettings(profanity = level), listOf("hey")).contains("one short line"))
            assertFalse(PromptBuilder.styleReminder(JarvisSettings(profanity = level), listOf("Can you explain how the build pipeline of this project works and why the install matrix runs on four versions of Android"))
                .contains("one short line"))
        }
    }

    @Test fun englishProgressionIsTheApprovedLadderFromC9697e5() {
        fun lvl(n: Int) = PromptBuilder.build(JarvisSettings(profanity = n))
        // 19 Dec: levels 1 and 2 are roast-only (no swearing); swearing starts at level 3.
        assertTrue(lvl(1).contains("Roughly every other reply can carry a light touch"))
        assertTrue(lvl(2).contains("Roast and banter like a close friend"))
        assertTrue(lvl(3).contains("Swear frequently and strongly through the whole reply, not only at the start"))
        assertTrue(lvl(4).contains("all the way through the reply"))
        assertTrue(lvl(4).contains("This is your default voice"))
        // each level asks for strictly more than the one before it, and Off is clean
        assertEquals(5, (0..4).map { lvl(it) }.toSet().size)
        assertFalse(lvl(0).contains("swear word"))
        val notes = (1..4).map { PromptBuilder.styleReminder(JarvisSettings(profanity = it), listOf("Can you tell me what the weather is like today please")) }
        assertEquals(4, notes.toSet().size)
        assertTrue(notes[0].contains("light teasing and mild roasts") && notes[1].contains("regular roasts and playful banter") && notes[2].contains("frequent strong swearing"))
        assertTrue(notes[3].contains("swearing throughout"))
    }

    @Test fun theConversationBlockIsInEveryLevelAndFollowsTheLanguageRules() {
        for (level in 0..4) {
            val sys = PromptBuilder.build(JarvisSettings(profanity = level))
            assertTrue(sys.contains(LanguageGuidance.CONVERSATION))
            assertTrue(sys.indexOf(LanguageGuidance.RULES) < sys.indexOf(LanguageGuidance.CONVERSATION))
            for (needle in listOf("A greeting or one-liner gets one short line back", "Do not explain your own joke", "Do not start two replies the same way", "If a teasing or hypothetical line is unclear"))
                assertTrue("L$level: $needle", sys.contains(needle))
        }
    }

    @Test fun noInstructionLineIsRepeatedInTheSystemPrompt() {
        for (level in 0..4) {
            val lines = PromptBuilder.build(JarvisSettings(profanity = level)).lines().map { it.trim() }.filter { it.length > 30 }
            assertEquals("L$level has repeated lines", lines.size, lines.toSet().size)
        }
    }

    @Test fun englishChatsAreNotGivenAnyHindiOrMarathiInstructions() {
        val n = PromptBuilder.styleReminder(JarvisSettings(profanity = 2), listOf("Can you tell me what the weather is like and why it is so cold today"))
        assertFalse(n.contains("Marathi")); assertFalse(n.contains("Romanized")); assertFalse(n.contains("Hindi"))
    }
}
