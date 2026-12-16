package dev.jarvis.assistant.chat.drafts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Source-text boundary checks (not behaviour): the drafts package must not reach diagnostics, memory, providers,
 * or API-key code; only one call site may send; the draft Keystore alias differs from the API-key alias.
 * These prove the text of the code only. They do not prove runtime behaviour.
 */
class DraftSourceBoundaryTest {
    private val main = listOf(File("src/main"), File("app/src/main")).first { File(it, "AndroidManifest.xml").isFile }
    private val root = File(main, "java/dev/jarvis/assistant")
    private fun strip(t: String) = t.replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), "")
        .lines().joinToString("\n") { it.substringBefore("//") }
    private val draftFiles = File(root, "chat/drafts").listFiles { f -> f.name.endsWith(".kt") }!!.toList()

    @Test fun draftPackageDoesNotTouchDiagnosticsMemoryProvidersOrKeys() {
        assertTrue(draftFiles.isNotEmpty())
        for (f in draftFiles) {
            val code = strip(f.readText())
            for (forbidden in listOf("dev.jarvis.assistant.diag", "dev.jarvis.assistant.memory", "dev.jarvis.assistant.ai",
                "dev.jarvis.assistant.providers", "dev.jarvis.assistant.net", "DiagnosticsLog", "android.util.Log", "println(", "KeyBook")) {
                assertFalse("${f.name} must not reference <$forbidden>", code.contains(forbidden))
            }
        }
    }

    @Test fun onlyTheCoordinatorSendsAndOnlyThroughTheSendAttempt() {
        val coordinator = strip(File(root, "chat/drafts/DraftCoordinator.kt").readText())
        assertEquals(1, Regex("""runner\.send\(""").findAll(coordinator).count())
        assertTrue(coordinator.contains("runner.send(") && coordinator.contains("handle"))
        for (f in draftFiles.filter { it.name != "DraftCoordinator.kt" }) {
            assertFalse(f.name, strip(f.readText()).contains(".send("))
        }
        // No other main code outside the ViewModel calls the runner's send on a draft.
        assertFalse(strip(File(root, "chat/ChatViewModel.kt").readText()).contains("runner.send("))
    }

    @Test fun draftStoreAliasIsSeparateFromTheApiKeyAlias() {
        val draftAlias = Regex("""ALIAS\s*=\s*"([^"]+)"""").find(File(root, "chat/drafts/AndroidDraftCrypto.kt").readText())!!.groupValues[1]
        assertEquals("jarvis_drafts", draftAlias)
        val others = root.walkTopDown().filter { it.isFile && it.extension == "kt" && !it.path.contains("/chat/drafts/") }
            .filter { Regex("""AndroidKeyStore""").containsMatchIn(it.readText()) }.toList()
        assertTrue(others.isNotEmpty())
        for (f in others) assertFalse(f.name, f.readText().contains("\"$draftAlias\""))
    }

    @Test fun noPlaintextFallbackExistsInTheAndroidCipher() {
        val code = strip(File(root, "chat/drafts/AndroidDraftCrypto.kt").readText())
        assertTrue(code.contains("AES/GCM/NoPadding"))
        assertFalse(code.contains("catch (e: Exception) { return"))
        assertFalse("no path may return the input unencrypted", Regex("""return\s+(plain|text|bytes)\b""").containsMatchIn(code))
    }
}
