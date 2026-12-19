package dev.jarvis.assistant.settings

import dev.jarvis.assistant.ai.PromptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D-7R2: conversational quality, tested as short realistic exchanges. Each turn rebuilds the system prompt and the note the
 * way the engine does (the history so far, newest message last) and checks what the APP would send for that turn.
 *
 * What this proves: the application states the right language, script, grammar family, size and intensity ceiling for each
 * turn, and never tells the model to force swearing. What it cannot prove: that a model then writes natural Hindi or
 * Marathi. That is judged by a native reader on a device (see the device script in the report).
 */
class ConversationQualityTest {
    private data class Turn(val said: String, val lang: Lang, val script: Script, val size: String)

    private val marathiChat = listOf(
        Turn("bhau kay chalu aahe", Lang.MARATHI, Script.LATIN, "very short"),                    // greeting
        Turn("kal ratri khup jhop nahi aali re, office madhe pan kantala aala hota", Lang.MARATHI, Script.LATIN, "short"),
        Turn("lol", Lang.MARATHI, Script.LATIN, "very short"),                                      // short follow-up keeps the style
        Turn("Tu jar real life madhe asta tar tujhi aai zhavli asti", Lang.MARATHI, Script.LATIN, "short"),   // tease
    )
    private val hindiChat = listOf(
        Turn("kya haal hai bhai", Lang.HINDI, Script.LATIN, "very short"),
        Turn("yaar aaj mera mood kharab hai, kuch samajh nahi aa raha kya karun", Lang.HINDI, Script.LATIN, "short"),
        Turn("ok", Lang.HINDI, Script.LATIN, "very short"),
    )
    private val devMarathi = listOf(Turn("काय रे, कसा आहेस", Lang.MARATHI, Script.DEVANAGARI, "very short"))
    private val devHindi = listOf(Turn("क्या हाल है भाई", Lang.HINDI, Script.DEVANAGARI, "very short"))

    private fun noteAt(level: Int, chat: List<Turn>, upTo: Int, language: String = ""): String =
        PromptBuilder.styleReminder(JarvisSettings(profanity = level, language = language), chat.take(upTo + 1).map { it.said })

    // Policy D-8: the reply is Romanized in every case, whatever script the user typed.
    private fun styleName(t: Turn) = "Romanized " + (if (t.lang == Lang.MARATHI) "Marathi" else "Hindi")

    @Test fun everyTurnOfEveryChatKeepsItsLanguageScriptAndSizeAtEveryLevel() {
        for ((chat, _) in listOf(marathiChat to 0, hindiChat to 0, devMarathi to 0, devHindi to 0)) {
            for (level in 0..4) for (i in chat.indices) {
                val n = noteAt(level, chat, i)
                val t = chat[i]
                assertTrue("L$level turn $i '${t.said}' style", n.contains(styleName(t)))
                assertTrue("L$level turn $i '${t.said}' size ${t.size}", n.contains("Size: My message is ${t.size}") || n.contains("My message is ${t.size}"))
            }
        }
    }

    @Test fun aGreetingOrOneWordFollowUpGetsAOneLineCueNotAParagraphCue() {
        for (level in 0..4) {
            assertTrue(noteAt(level, marathiChat, 0).contains("one short line"))
            assertTrue(noteAt(level, marathiChat, 2).contains("one short line"))   // "lol"
            assertTrue(noteAt(level, hindiChat, 2).contains("one short line"))     // "ok"
        }
    }

    @Test fun aTeaseIsAnsweredShortAndNeverAsAnEssay() {
        val n = noteAt(4, marathiChat, 3)
        assertTrue(n.contains("one or two short sentences"))
        assertTrue(n.contains("do not explain jokes"))
        assertTrue(n.contains("No emojis unless I used them, no filler opening"))
    }

    @Test fun marathiAndHindiGetTheirOwnGrammarAndNeverEachOthers() {
        val mr = noteAt(2, marathiChat, 0)
        assertTrue(mr.contains("aahe/ahe, nahi, kay, mala, tula") && mr.contains("Do not use Hindi forms such as hai, kya, mujhe"))
        assertFalse(mr.contains("Write real Hindi grammar"))
        val hi = noteAt(2, hindiChat, 0)
        assertTrue(hi.contains("hai/hain, nahi, kya, mujhe") && hi.contains("Do not use Marathi forms such as aahe, mala"))
        assertFalse(hi.contains("Write real Marathi grammar"))
        // Devanagari input is understood but answered with the same Latin grammar anchors
        assertTrue(noteAt(2, devMarathi, 0).contains("aahe/ahe, nahi, kay, mala, tula"))
        assertTrue(noteAt(2, devHindi, 0).contains("hai/hain, nahi, kya, mujhe"))
    }

    @Test fun frequenciesAreGuidelinesAndNeverPerReplyQuotas() {
        val mandates = listOf("swear in every", "must swear", "always swear", "each reply must", "every reply must", "in every single")
        for (level in 1..4) {
            val sys = PromptBuilder.build(JarvisSettings(profanity = level))
            val note = PromptBuilder.styleReminder(JarvisSettings(profanity = level), listOf("Can you tell me what the weather is like and why it is so cold today"))
            assertTrue("L$level system guideline", sys.contains("behavioural guideline, not a quota. Never put profanity into every reply"))
            assertTrue("L$level note guideline", note.contains("guideline, not a quota"))
            for (m in mandates) { assertFalse("L$level system: $m", sys.contains(m, true)); assertFalse("L$level note: $m", note.contains(m, true)) }
            assertTrue(sys.contains("greetings, plain factual questions, short replies and serious or sensitive moments get none"))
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

    @Test fun hindiAndMarathiNeverPromptProfanityAtAnyLevelButTheToneStillRises() {
        val swear = listOf("chutiya", "bhenchod", "madarchod", "saala", "bavlat", "dhakkan", "chirkut", "bakchodi", "bhasad", "bakwaas", "fuck", "shit")
        for (chat in listOf(marathiChat, hindiChat, devMarathi, devHindi)) {
            val notes = (1..4).map { noteAt(it, chat, 0) }
            assertEquals(4, notes.toSet().size)
            for ((i, n) in notes.withIndex()) {
                assertTrue(n.contains("Do not add swear words on purpose"))
                for (w in swear) assertFalse("level ${i + 1}: $w", n.contains(w, true))
            }
        }
        assertEquals(1, listOf("light teasing", "mild sarcasm", "sharper roasts", "boldest personality").count { noteAt(1, hindiChat, 1).contains(it) })
        assertTrue(noteAt(4, hindiChat, 1).contains("boldest personality"))
    }

    @Test fun everyActiveHindiOrMarathiNoteKeepsTheSafeguards() {
        for (level in 1..4) for (chat in listOf(marathiChat, hindiChat)) {
            val n = noteAt(level, chat, 1)
            assertTrue(n.contains("if I swear, do not scold or correct me"))
            assertTrue(n.contains("be warm instead if I am hurting"))
            assertTrue(n.contains("Roast only what I actually said or did"))
        }
    }

    @Test fun offIsCompletelyCleanInEveryLanguageScriptAndTurn() {
        val bad = listOf("chutiya", "bhenchod", "madarchod", "saala", "bavlat", "dhakkan", "bakchodi", "fuck", "shit", "swear words in a Hindi")
        for (chat in listOf(marathiChat, hindiChat, devMarathi, devHindi)) for (i in chat.indices) {
            val n = noteAt(0, chat, i)
            for (b in bad) assertFalse("Off note contains $b", n.contains(b, true))
        }
        val sys = PromptBuilder.build(JarvisSettings(profanity = 0, language = "Marathi"))
        assertTrue(sys.contains("Profanity and insults: OFF"))
        assertFalse(sys.contains("fuck")); assertFalse(sys.contains("chutiya"))
    }

    @Test fun theConversationBlockIsInEveryLevelAndFollowsTheLanguageRules() {
        for (level in 0..4) {
            val sys = PromptBuilder.build(JarvisSettings(profanity = level))
            assertTrue(sys.contains(LanguageGuidance.CONVERSATION))
            assertTrue(sys.indexOf(LanguageGuidance.RULES) < sys.indexOf(LanguageGuidance.CONVERSATION))
            for (needle in listOf("A greeting or one-liner gets one short line back", "Do not explain your own joke", "Do not start two replies the same way", "Never blend Hindi and Marathi grammar in one sentence", "If a teasing or hypothetical line is unclear"))
                assertTrue("L$level: $needle", sys.contains(needle))
        }
    }

    @Test fun noInstructionLineIsRepeatedInTheSystemPrompt() {
        for (level in 0..4) {
            val lines = PromptBuilder.build(JarvisSettings(profanity = level, language = "Marathi")).lines().map { it.trim() }.filter { it.length > 30 }
            assertEquals("L$level has repeated lines", lines.size, lines.toSet().size)
        }
    }

    @Test fun theNoteStaysSmallSoItCannotDrownTheUsersMessage() {
        for (level in 0..4) for (chat in listOf(marathiChat, hindiChat)) for (i in chat.indices)
            assertTrue("L$level turn $i is ${noteAt(level, chat, i).length} chars", noteAt(level, chat, i).length < 2600)
    }

    @Test fun englishChatsAreNotGivenHindiOrMarathiInstructions() {
        val n = PromptBuilder.styleReminder(JarvisSettings(profanity = 2), listOf("Can you tell me what the weather is like and why it is so cold today"))
        assertFalse(n.contains("Marathi")); assertFalse(n.contains("Romanized"))
    }
}
