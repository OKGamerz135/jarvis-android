package dev.jarvis.assistant.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Layer 1, source text, for D-5d. It proves the chat reads its colours through one place, that the default of that place is the
 * D-4 role mapping, and that the chat background reaches only the chat area. It does not show how anything looks.
 */
class ChatColorsWiringTest {
    private val root = listOf(File("src/main/java/dev/jarvis/assistant"), File("app/src/main/java/dev/jarvis/assistant")).first { it.isDirectory }
    private fun src(p: String) = File(root, p).readText()
    private val chat = src("ui/chat/ChatScreen.kt")
    private val colors = src("ui/theme/ChatColors.kt")

    @Test fun theDefaultMappingIsTheD4RolesInTheSameOrderAsChatPaletteDefaultFor() {
        assertTrue(colors.contains("ChatColors(s.background, s.primaryContainer, s.primary, s.onPrimaryContainer, s.surfaceContainerHigh, s.outlineVariant, s.onSurface)"))
        val derived = src("ui/theme/ThemeDeriver.kt")
        for (pair in listOf("chatBackground = r.background", "userFill = r.primaryContainer", "userBorder = r.primary", "onUser = r.onPrimaryContainer",
            "assistantFill = r.surfaceContainerHigh", "assistantBorder = r.outlineVariant", "onAssistant = r.onSurface")) {
            assertTrue(pair, derived.contains(pair))
        }
    }

    @Test fun jarvisThemeProvidesTheChatPaletteOnlyForANonDefaultTheme() {
        val t = src("ui/theme/Theme.kt")
        assertTrue(t.contains("val chatPalette = theme?.variant(darkTheme)?.chat"))
        assertTrue(t.contains("LocalChatPalette provides chatPalette"))
        assertTrue(colors.contains("staticCompositionLocalOf<ChatPalette?> { null }"))
    }

    @Test fun bubblesAndTheThinkingBubbleReadTheChatColoursNotTheSchemeRoles() {
        assertEquals(2, Regex("""JarvisChat\.colors""").findAll(chat).count { true } - 1) // BubbleBody + LiveBubble; the third is the background
        assertTrue(chat.contains("color = chat.assistantFill,"))
        assertTrue(chat.contains("contentColor = chat.onAssistant,"))
        assertTrue(chat.contains("border = BorderStroke(1.dp, chat.assistantBorder),"))
        // The old direct role reads for bubble fills are gone.
        assertFalse(chat.contains("color = MaterialTheme.colorScheme.surfaceContainerHigh"))
        assertFalse(chat.contains("colors.primaryContainer"))
    }

    @Test fun theChatBackgroundOnlyReachesTheChatArea() {
        assertTrue(chat.contains("WidthLimited(modifier, JarvisChat.colors.background) { columnModifier ->"))
        assertTrue(chat.contains("val fill = if (background == Color.Unspecified) Modifier else Modifier.background(background)"))
        // History keeps the plain call, so the normal background stays on every other screen.
        assertTrue(chat.contains("WidthLimited(modifier) { columnModifier ->"))
        for (other in listOf("ui/chat/MarkdownText.kt", "ui/chat/MemoryApprovalBanner.kt", "ui/settings/SettingsScreens.kt", "ui/components/ScreenContainer.kt")) {
            assertFalse(other, src(other).contains("JarvisChat"))
        }
    }

    @Test fun composerBannersAndWelcomeStayOnTheSchemeRoles() {
        // Contrast for these against the chat background is checked by the audit (primary and onSurfaceVariant on chatBackground).
        assertTrue(chat.contains("BorderStroke(if (focused) 2.dp else 1.dp, if (focused) colors.primary else colors.outlineVariant)"))
        assertTrue(chat.contains("containerColor = colors.errorContainer"))
    }

    @Test fun theKeyboardFixIsUntouched() {
        assertEquals(1, root.walkTopDown().filter { it.extension == "kt" }.sumOf { Regex("""\.imePadding\(\)""").findAll(it.readText()).count() })
        assertTrue(chat.contains("Column(columnModifier.imePadding()) {"))
        assertTrue(chat.contains("verticalScroll(rememberScrollState()).padding(32.dp)"))
    }
}
