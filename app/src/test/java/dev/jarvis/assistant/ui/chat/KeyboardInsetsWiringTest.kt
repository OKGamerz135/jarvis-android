package dev.jarvis.assistant.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Layer 1: reads the manifest and sources as text. It proves the keyboard-handling setup is declared once and in the
 * documented way. It does NOT prove the keyboard behaves on a phone or tablet; only a device with the keyboard open does.
 */
class KeyboardInsetsWiringTest {
    private val main = listOf(File("src/main"), File("app/src/main")).first { File(it, "AndroidManifest.xml").isFile }
    private fun read(rel: String) = File(main, rel).readText()

    @Test fun manifestDeclaresAdjustResizeOnTheActivity() {
        val m = read("AndroidManifest.xml")
        val activity = Regex("""<activity\b[^>]*android:name="\.MainActivity"[^>]*>""").find(m)?.value ?: throw AssertionError("no MainActivity")
        assertTrue(activity.contains("""android:windowSoftInputMode="adjustResize""""))
        assertTrue("adjustPan must not be used", !m.contains("adjustPan"))
    }

    @Test fun keyboardPaddingIsAppliedExactlyOnceInChat() {
        val all = File(main, "java").walkTopDown().filter { it.extension == "kt" }.map { it.readText() }.joinToString("\n")
        assertEquals(1, Regex("""\.imePadding\(\)""").findAll(all).count())
        assertTrue(read("java/dev/jarvis/assistant/ui/chat/ChatScreen.kt").contains("columnModifier.imePadding()"))
    }

    @Test fun scaffoldPaddingIsConsumedSoInsetsAreNotCountedTwice() {
        assertTrue(read("java/dev/jarvis/assistant/MainActivity.kt").contains("Modifier.padding(padding).consumeWindowInsets(padding)"))
    }

    @Test fun welcomeStateScrollsInsteadOfClipping() {
        val t = read("java/dev/jarvis/assistant/ui/chat/ChatScreen.kt")
        assertTrue(t.contains("verticalScroll(rememberScrollState()).padding(32.dp)"))
    }
}
