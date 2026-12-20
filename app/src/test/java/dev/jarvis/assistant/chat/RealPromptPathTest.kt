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


    @Test fun aHindiOrMarathiMessageIsAnsweredInEnglishWithANoteOnTheRealPath() {
        for (text in listOf("Tu mala chutiya vatto", "mujhe nahi pata kya karna hai yaar, kuch samajh nahi aa raha", "मला काही कळत नाही, तू काय करतोस")) {
            val u = lastUser(sent(JarvisSettings(profanity = 2), listOf(text)))
            assertTrue(text, u.startsWith(text.take(10)))
            assertTrue(text, u.contains("Reply in English, and tell me once, briefly, that Hindi and Marathi are not supported"))
            assertFalse(text, u.contains("Romanized"))
        }
    }

    @Test fun aStoredHindiOrMarathiLanguageCannotPullTheRealPromptIntoThem() {
        for (lang in listOf("Hindi", "Marathi")) {
            val r = sent(JarvisSettings(profanity = 4, language = lang), listOf("hello there my friend how are you doing today"))
            assertTrue(lang, r.systemPrompt.contains("Reply in English by default. Never switch language on your own."))
            assertFalse(lang, r.systemPrompt.contains("Reply in $lang by default"))
            assertFalse(lang, lastUser(r).contains("Romanized"))
        }
    }

    @Test fun englishChatKeepsTheFullSliderOnTheRealPath() {
        for (lvl in 1..4) {
            val u = lastUser(sent(JarvisSettings(profanity = lvl), listOf("Can you tell me what the weather is like and why it is so cold today")))
            assertTrue("level $lvl", u.contains(Profanity.reminder(lvl, languageClause = false)))
            assertFalse(u.contains("Language:"))
        }
        val sys = sent(JarvisSettings(profanity = 4), listOf("hello there my friend how are you doing today")).systemPrompt
        assertTrue(sys.contains("This is your default voice"))
    }

    @Test fun englishBaseMessageWithAHindiWordIsTreatedAsEnglishOnTheRealPath() {
        val u = lastUser(sent(JarvisSettings(profanity = 4), listOf("honestly this is so stupid and I think it is broken, mujhe samajh nahi aa raha")))
        assertTrue(u.contains(Profanity.reminder(4, languageClause = false)))
        assertFalse(u.contains("Language:"))
    }
}
