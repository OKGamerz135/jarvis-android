package dev.jarvis.assistant.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Layer 1: reads `ChatViewModel.kt` as text. It proves the saved-state wiring is declared once and in the documented
 * way (T-01 plan 5.4). It does NOT prove that Android restores the conversation after activity recreation or process
 * death, that the default ViewModel factory accepts this constructor, or that the code compiles against the
 * saved-state library; only a build and a device can show those.
 */
class ChatViewModelWiringTest {
    private val main = listOf(File("src/main"), File("app/src/main")).first { File(it, "AndroidManifest.xml").isFile }
    private val raw = File(main, "java/dev/jarvis/assistant/chat/ChatViewModel.kt").readText()

    /** The source without comments, so wording in KDoc cannot satisfy or break a structural check. */
    private val code: String = raw
        .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), "")
        .lines().joinToString("\n") { it.substringBefore("//") }

    private fun count(regex: Regex, text: String = code) = regex.findAll(text).count()

    /** The brace-balanced block that follows [marker]'s first opening brace. */
    private fun blockAfter(marker: String): String {
        val start = code.indexOf(marker)
        require(start >= 0) { "missing: $marker" }
        val open = code.indexOf('{', start)
        var depth = 0
        for (i in open until code.length) {
            if (code[i] == '{') depth++
            if (code[i] == '}') { depth--; if (depth == 0) return code.substring(open + 1, i) }
        }
        throw AssertionError("unbalanced block after $marker")
    }

    @Test fun viewModelReceivesTheApplicationAndASavedStateHandle() {
        assertTrue(
            code.contains("class ChatViewModel(app: Application, savedStateHandle: SavedStateHandle) : AndroidViewModel(app)"),
        )
        assertTrue(raw.contains("import androidx.lifecycle.SavedStateHandle"))
    }

    @Test fun theCanonicalKeyConstantIsUsedAndTheLiteralIsNotRepeated() {
        assertTrue(count(Regex("""ACTIVE_CONVERSATION_KEY""")) >= 1)
        assertFalse("the key literal must not be repeated", raw.contains("\"active_conversation\""))
    }

    @Test fun theRestoredIdIsReadExactlyOnce() {
        assertEquals(1, count(Regex("""savedStateHandle\s*\.\s*get\b""")))
        assertEquals(1, count(Regex("""savedStateHandle\s*\[""")) + count(Regex("""savedStateHandle\s*\.\s*get\b""")))
        assertTrue(code.contains("private val restoredId: String?"))
    }

    @Test fun startupModeComesFromStartupDecisionAndIsPassedToTheRunner() {
        assertEquals(1, count(Regex("""StartupDecision\.decide\(restoredId\)""")))
        assertTrue(code.contains("private val startupMode: StartupMode = StartupDecision.decide(restoredId)"))
        val parenStart = code.indexOf("private val runner = ChatRunner(")
        val parenBody = code.substring(parenStart, code.indexOf("\n    )\n", parenStart))
        assertTrue(parenBody.contains("startup = startupMode"))
    }

    @Test fun theSaveTimeProviderReadsTheCurrentRunnerStateAndDelegatesToIdToSave() {
        assertEquals(1, count(Regex("""savedStateHandle\s*\.\s*setSavedStateProvider\(ACTIVE_CONVERSATION_KEY\)""")))
        val provider = blockAfter("setSavedStateProvider(ACTIVE_CONVERSATION_KEY)")
        assertTrue(provider.contains("ActiveIdSnapshot.idToSave(runner.state.value, restoredId)"))
        assertEquals("the id is selected only by idToSave", 1, count(Regex("""idToSave\("""), provider))
    }

    @Test fun thereIsNoStateMirrorOrSecondWriterToTheHandle() {
        // Exactly two uses of the handle: the single read and the single provider registration.
        assertEquals(2, count(Regex("""savedStateHandle\b""")) - 1) // minus the constructor parameter
        for (forbidden in listOf("collect", "onEach", "stateIn", "distinctUntilChanged", "launch", "savedStateHandle[", ".set(", "getStateFlow", "getLiveData")) {
            assertFalse("must not contain <$forbidden>", code.contains(forbidden))
        }
        // The runner state is read only inside the provider; there is no cached copy of the id.
        assertEquals(1, count(Regex("""runner\.state\.value""")))
        assertFalse(code.contains("var "))
    }

    @Test fun noComposerOrDraftTextIsSaved() {
        // The ViewModel now also owns drafts (DM-01), so the T-01 rule "no composer or draft text anywhere in this file"
        // can no longer hold. What it protected is that none of it reaches saved state: no line that touches the handle
        // or the Bundle may mention it, and the provider block itself must not either.
        val provider = blockAfter("setSavedStateProvider(ACTIVE_CONVERSATION_KEY)")
        assertFalse(Regex("""(?i)composer|draft|input|text""").containsMatchIn(provider))
        val touching = code.lines().filter { Regex("""savedStateHandle|Bundle|\bput[A-Za-z]*\(""").containsMatchIn(it) }
        assertTrue(touching.isNotEmpty())
        for (line in touching) assertFalse("saved state line mentions draft text: $line", Regex("""(?i)composer|draft|input|text""").containsMatchIn(line))
        assertEquals("one Bundle entry only", 1, count(Regex("""\bput[A-Za-z]*\(""")))
    }

    @Test fun noCredentialsOrKeyValuesAreWrittenToSavedState() {
        val provider = blockAfter("setSavedStateProvider(ACTIVE_CONVERSATION_KEY)")
        for (forbidden in listOf("keyBook", "readKey", "apiKey", "settings", "token", "secret", "credential", "ledger", "source")) {
            assertFalse("saved state must not touch <$forbidden>", provider.contains(forbidden, ignoreCase = true))
        }
        assertTrue(provider.contains("putString(ACTIVE_CONVERSATION_KEY, id)"))
    }
}
