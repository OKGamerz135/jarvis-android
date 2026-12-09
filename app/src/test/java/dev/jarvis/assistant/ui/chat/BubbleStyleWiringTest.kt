package dev.jarvis.assistant.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Layer 1: reads source as text. It proves the bubble roles, borders, spacing and thinking indicator are wired as
 * designed and that every colour pair used is one ChatSurfaceContrastTest checks. It does not show how bubbles look.
 */
class BubbleStyleWiringTest {
    private val root = listOf(File("src/main/java/dev/jarvis/assistant"), File("app/src/main/java/dev/jarvis/assistant")).first { it.isDirectory }
    private val chat = File(root, "ui/chat/ChatScreen.kt").readText()
    private val md = File(root, "ui/chat/MarkdownText.kt").readText()

    @Test fun userAndAssistantUseTheCheckedRolePairs() {
        // D-5d: the same pairs, now read through JarvisChat.colors, whose default is exactly the role mapping that used to be here
        // (pinned in ChatColorsWiringTest).
        assertTrue(chat.contains("if (mine) chat.userFill else chat.assistantFill"))
        assertTrue(chat.contains("if (mine) chat.onUser else chat.onAssistant"))
        assertTrue(chat.contains("BorderStroke(1.dp, if (mine) chat.userBorder else chat.assistantBorder)"))
        assertTrue("the old solid-primary user bubble is gone", !chat.contains("colorScheme.onPrimary"))
    }

    @Test fun speakersDifferByCornerNotOnlyByColour() {
        assertTrue(chat.contains("base.copy(bottomEnd = tail) else base.copy(topStart = tail)"))
        assertTrue(chat.contains("shapes.medium"))
    }

    @Test fun spacingComesFromTheTestedRules() {
        assertEquals(2, Regex("""ConversationLayout\.gapDp\(""").findAll(chat).count())
        assertTrue(!chat.contains("spacedBy(8.dp),\n                    ) {\n                        // Spacing"))
        assertTrue(chat.contains("itemsIndexed(newestFirst, key = { _, m -> m.id })"))
        assertTrue(chat.contains("reverseLayout = true"))
    }

    @Test fun thinkingIndicatorIsSilentAndSkippedWithoutAnimations() {
        assertTrue(chat.contains("if (!rememberReducedMotion()) ThinkingDots()"))
        assertTrue(chat.contains("clearAndSetSemantics { }"))
        assertTrue("the moving bar is replaced", !chat.contains("LinearProgressIndicator"))
        assertTrue("draws in a layer, no per-frame recomposition", chat.contains("graphicsLayer {"))
    }

    @Test fun markdownCodeBlocksHaveASurfaceAndABorder() {
        assertTrue(md.contains("surfaceContainerLowest"))
        assertTrue(md.contains(".border(1.dp, codeBorder, JarvisTokens.current.shapes.small)"))
        assertTrue(md.contains("verticalArrangement = Arrangement.spacedBy(8.dp)"))
    }

    @Test fun noHexColoursInChatFiles() {
        for ((n, t) in listOf("ChatScreen" to chat, "MarkdownText" to md)) assertTrue(n, !Regex("""Color\(0x""").containsMatchIn(t))
    }

    @Test fun selectableTextAndInterruptedMarkerAreKept() {
        assertTrue(chat.contains("SelectionContainer {"))
        assertTrue(chat.contains("\"Response interrupted\""))
    }
}
