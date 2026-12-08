package dev.jarvis.assistant.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Layer 1: reads source as text. It proves the accessibility semantics are present in the code. It does not prove what
 * TalkBack announces; that needs a real device with TalkBack on.
 */
class AccessibilityWiringTest {
    private val root = listOf(File("src/main/java/dev/jarvis/assistant"), File("app/src/main/java/dev/jarvis/assistant")).first { it.isDirectory }
    private fun src(rel: String) = File(root, rel).readText()

    @Test fun historyDeleteNamesTheChat() {
        assertTrue(src("ui/chat/ChatScreen.kt").contains("""contentDescription = "Delete chat ${'$'}{c.title}""""))
    }

    @Test fun memoryButtonsNameTheMemory() {
        val t = src("ui/settings/MemoryScreen.kt")
        assertTrue(t.contains("""contentDescription = "Edit memory: ${'$'}{m.content}""""))
        assertTrue(t.contains("""contentDescription = "Delete memory: ${'$'}{m.content}""""))
    }

    @Test fun errorsAndStatusAreAnnouncedPolitelyAndTitleIsAHeading() {
        val t = src("ui/chat/ChatScreen.kt")
        assertEquals(2, Regex("""liveRegion = LiveRegionMode\.Polite""").findAll(t).count())
        assertTrue(t.contains("semantics { heading() }"))
    }

    @Test fun streamingTextIsNotALiveRegion() {
        // Announcing every streamed token would make the reply unusable with a screen reader.
        assertTrue(!src("ui/chat/MarkdownText.kt").contains("liveRegion"))
    }

    @Test fun movingProgressBarIsSkippedWhenAnimationsAreOff() {
        assertTrue(src("ui/chat/ChatScreen.kt").contains("if (!rememberReducedMotion()) LinearProgressIndicator("))
    }
}
