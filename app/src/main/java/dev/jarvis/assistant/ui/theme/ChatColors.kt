package dev.jarvis.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** The colours of the chat area. Only the chat screen reads these; every other screen keeps using the Material roles. */
@Immutable
data class ChatColors(
    val background: Color,
    val userFill: Color,
    val userBorder: Color,
    val onUser: Color,
    val assistantFill: Color,
    val assistantBorder: Color,
    val onAssistant: Color,
)

/** Set by [JarvisTheme] when a non-default theme is active. Null means "use the shipped mapping from the colour scheme". */
internal val LocalChatPalette = staticCompositionLocalOf<ChatPalette?> { null }

object JarvisChat {
    /**
     * The active chat colours. With no theme palette (plain JARVIS, previews) they are read from the colour scheme exactly the
     * way the D-4 chat always did, so the default look is unchanged; with one, they are that theme's chat colours.
     */
    val colors: ChatColors
        @Composable get() {
            val p = LocalChatPalette.current
            val s = MaterialTheme.colorScheme
            return if (p == null) {
                ChatColors(s.background, s.primaryContainer, s.primary, s.onPrimaryContainer, s.surfaceContainerHigh, s.outlineVariant, s.onSurface)
            } else {
                ChatColors(
                    Color(p.chatBackground), Color(p.userFill), Color(p.userBorder), Color(p.onUser),
                    Color(p.assistantFill), Color(p.assistantBorder), Color(p.onAssistant),
                )
            }
        }
}
