package dev.jarvis.assistant.chat

import dev.jarvis.assistant.ai.CallOptions
import dev.jarvis.assistant.ai.ChatRequest
import dev.jarvis.assistant.ai.ChatRole
import dev.jarvis.assistant.ai.CloudflareParsing
import dev.jarvis.assistant.ai.GeminiParsing
import dev.jarvis.assistant.ai.GroqParsing
import dev.jarvis.assistant.ai.LlmProvider
import dev.jarvis.assistant.ai.OpenRouterParsing
import dev.jarvis.assistant.ai.ZaiParsing
import dev.jarvis.assistant.providers.ProviderRegistry
import dev.jarvis.assistant.providers.toAiProviderOrNull
import dev.jarvis.assistant.providers.toId
import dev.jarvis.assistant.settings.AiProvider
import dev.jarvis.assistant.settings.JarvisSettings
import dev.jarvis.assistant.settings.Profanity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

/**
 * D-7R: the REAL path, end to end, with no source-text checks. Saved settings -> SettingsProviderSource.resolve ->
 * ChatTarget -> ChatEngine.generate (history trimming, note on the last user message) -> the ChatRequest a provider
 * receives -> the real request-body builders of the providers. A fake provider only records what it was handed.
 * This proves what the APP sends. It cannot prove how a model answers; that is checked on a device.
 */
class RealPromptPathTest {
    private val G = AiProvider.GROQ
    private class Rec : LlmProvider {
        var last: ChatRequest? = null
        override fun stream(request: ChatRequest, options: CallOptions): Flow<String> { last = request; return flow { emit("ok") } }
    }

    private var n = 0
    private fun sent(settings: JarvisSettings, userTurns: List<String>, memory: Boolean = false): ChatRequest = runBlocking {
        val rec = Rec()
        val registry = ProviderRegistry.withBuiltIns()
        val source = SettingsProviderSource(
            registry = registry, settings = { settings.copy(provider = G, acknowledged = setOf(G)) },
            readKey = { "key" }, hasKey = { true }, llmFor = { id -> id.toAiProviderOrNull()?.let { rec } },
            ledger = newLedger(), savePreferred = {},
        )
        val ready = source.resolve(G.toId()) as Resolved.Ready
        val engine = ChatEngine(FileChatStorage(Files.createTempDirectory("rp").toFile()), clock = { 1L + n }, newId = { "i${n++}" })
        var conv = Conversation.empty("c", 0)
        for ((i, t) in userTurns.withIndex()) {
            conv = engine.addUserMessage(conv, t)
            if (i < userTurns.lastIndex) conv = (engine.generate(conv, ready.target, rec, CallOptions()) {} as GenResult.Success).conversation
        }
        engine.generate(conv, ready.target, rec, CallOptions()) {}
        rec.last!!
    }

    private fun lastUser(r: ChatRequest) = r.messages.last { it.role == ChatRole.USER }.text

    @Test fun theObservedMessageReachesTheProviderWithRomanizedMarathiInstructions() {
        val r = sent(JarvisSettings(profanity = 4, language = "Marathi"), listOf("Tu mala chutiya vatto"))
        val u = lastUser(r)
        assertTrue(u.startsWith("Tu mala chutiya vatto"))                    // the user's words come first, untouched
        assertTrue(u.contains("Reply in Romanized Marathi"))
        assertTrue(u.contains("do not use Devanagari unless I explicitly ask for it"))
        assertTrue("Hindi/Marathi get the tone ladder", u.contains("personality level 4 (Unhinged) in Marathi"))
        assertTrue(u.contains("Do not add swear words on purpose"))
        assertFalse("no English swearing ladder for a Marathi-base message", u.contains(Profanity.reminder(4, languageClause = false)))
        assertFalse(u.contains("Words for this level"))
        assertTrue(r.systemPrompt.contains("Profanity and roast intensity: level 4 of 4 (Unhinged)"))
        assertTrue(r.systemPrompt.indexOf("Reply in Marathi by default") >= 0)
    }

    @Test fun everySliderLevelChangesWhatIsSentAndOffSendsNoProfanityWords() {
        val texts = listOf("Tu mala chutiya vatto")
        val sentFor = (0..4).map { lvl -> lastUser(sent(JarvisSettings(profanity = lvl, language = "Marathi"), texts)) }
        assertEquals(5, sentFor.toSet().size)
        val off = sentFor[0]
        assertFalse(off.contains("Words for this level")); assertFalse(off.contains("bavlat")); assertFalse(off.contains("bhenchod")); assertFalse(off.contains("personality level"))
        assertTrue(off.contains("Romanized Marathi"))                           // language help still works with the slider Off
        assertTrue(sentFor[4].contains("boldest personality")); assertFalse(sentFor[4].contains("bavlat"))
        assertEquals(4, sentFor.drop(1).toSet().size)
    }

    @Test fun offIsOffInTheSystemPromptForEveryLanguageAndScript() {
        for (t in listOf("mala khup bore hotay aaj", "मला काही कळत नाही, तू काय करतोस", "mujhe nahi pata kya karna hai", "मुझे नहीं पता क्या करना है")) {
            val r = sent(JarvisSettings(profanity = 0, language = ""), listOf(t))
            assertEquals(1, Regex("Profanity and insults: OFF").findAll(r.systemPrompt).count())
            assertTrue(r.systemPrompt.contains("Hindi and Marathi"))
            assertFalse(lastUser(r).contains("Words for this level"))
        }
    }

    @Test fun conflictingPreferenceIsResolvedInTheMessageNote() {
        val r = sent(JarvisSettings(profanity = 2, language = "Hindi"), listOf("Tu mala chutiya vatto"))
        assertTrue(lastUser(r).contains("this message is clearly Marathi, so follow the message"))
        assertTrue(r.systemPrompt.contains("Reply in Hindi by default"))
        assertTrue(r.systemPrompt.contains("follow that instead"))
    }

    @Test fun styleIsRememberedAcrossAShortFollowUpAndEndsOnClearEnglish() {
        val r = sent(JarvisSettings(profanity = 2), listOf("Tu mala chutiya vatto", "lol"))
        assertTrue(lastUser(r).contains("Romanized Marathi"))
        val e = sent(JarvisSettings(profanity = 2), listOf("Tu mala chutiya vatto", "Please explain how the internet works and why it is so fast"))
        assertFalse(lastUser(e).contains("Romanized Marathi"))
    }

    @Test fun theNoteIsNotSavedIntoTheHistoryOrRepeatedOnOlderMessages() {
        val r = sent(JarvisSettings(profanity = 3), listOf("mujhe nahi pata kya karna hai", "tu bahut bada pagal hai yaar"))
        val users = r.messages.filter { it.role == ChatRole.USER }
        assertFalse(users.first().text.contains("App note"))
        assertEquals(1, users.count { it.text.contains("App note") })
        assertTrue(users.last().text.contains("Romanized Hindi"))
    }

    @Test fun theRealAdapterBodiesCarryTheSystemPromptAndTheNote() {
        val r = sent(JarvisSettings(profanity = 4, language = "Marathi"), listOf("Tu mala chutiya vatto"))
        val gem = JSONObject(GeminiParsing.buildBody(r))
        assertEquals(r.systemPrompt, gem.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text"))
        assertTrue(gem.toString().contains("Romanized Marathi"))
        for (body in listOf(GroqParsing.buildBody(r, true), OpenRouterParsing.buildBody(r, "x:free", true), CloudflareParsing.buildBody(r, true), ZaiParsing.buildBody(r, true))) {
            val m = JSONObject(body).getJSONArray("messages")
            assertEquals("system", m.getJSONObject(0).getString("role"))
            assertEquals(r.systemPrompt, m.getJSONObject(0).getString("content"))
            assertTrue(m.getJSONObject(m.length() - 1).getString("content").contains("Romanized Marathi"))
        }
    }

    @Test fun promptOrderAndSafetyRulesSurviveIntoTheSentRequest() {
        val r = sent(JarvisSettings(profanity = 4, language = "Hindi"), listOf("mujhe nahi pata kya karna hai"))
        val s = r.systemPrompt
        val lang = s.indexOf("Reply in Hindi by default")
        val prof = s.lastIndexOf("Profanity")
        assertTrue(lang >= 0 && prof > lang)                                   // the slider block still comes after the language line
        assertTrue(s.contains(dev.jarvis.assistant.settings.LanguageGuidance.SWEARING_LIMITS))
        assertTrue(lastUser(r).contains("be warm instead if I am hurting"))   // the serious-moment rule rides on the message too
    }

    @Test fun devanagariInputIsAnsweredRomanizedOnTheRealPath() {
        val u = lastUser(sent(JarvisSettings(profanity = 2), listOf("मला काही कळत नाही, तू काय करतोस")))
        assertTrue(u.contains("Reply in Romanized Marathi"))
        assertTrue(u.contains("I wrote in Devanagari, but still reply in Latin letters unless I ask for Devanagari"))
    }

    @Test fun englishChatKeepsTheFullSliderOnTheRealPath() {
        for (lvl in 1..4) {
            val u = lastUser(sent(JarvisSettings(profanity = lvl), listOf("Can you tell me what the weather is like and why it is so cold today")))
            assertTrue("level $lvl", u.contains(Profanity.reminder(lvl, languageClause = false)))
            assertFalse(u.contains("personality level"))
        }
        val sys = sent(JarvisSettings(profanity = 4), listOf("hello there my friend how are you doing today")).systemPrompt
        assertTrue(sys.contains("This is your default voice"))
    }

    @Test fun englishBaseMessageWithAHindiWordUsesTheEnglishSliderOnTheRealPath() {
        val u = lastUser(sent(JarvisSettings(profanity = 4), listOf("honestly this is so stupid and I think it is broken, mujhe samajh nahi aa raha")))
        assertTrue(u.contains(Profanity.reminder(4, languageClause = false)))
        assertTrue(u.contains("mostly English"))
        assertFalse(u.contains("personality level"))
    }

    @Test fun usersOwnHindiSwearingIsNotRejectedOrScoldedByTheNote() {
        val u = lastUser(sent(JarvisSettings(profanity = 3), listOf("bhai tu pura chutiya hai yaar, mujhe nahi pata kya karna hai")))
        assertTrue(u.startsWith("bhai tu pura chutiya hai yaar"))
        assertTrue(u.contains("if I swear, do not scold or correct me"))
        assertFalse(u.contains("refuse"))
    }
}
