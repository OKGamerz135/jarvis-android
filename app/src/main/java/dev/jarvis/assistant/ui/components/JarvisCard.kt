package dev.jarvis.assistant.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.jarvis.assistant.ui.glass.LocalGlassSource
import dev.jarvis.assistant.ui.glass.glassInteractive
import dev.jarvis.assistant.ui.theme.JarvisTokens

/** Standard cards pad 16 dp with 8 dp between items; compact cards (lists of items) pad 12 dp with 4 dp between items. */
enum class CardSize { Standard, Compact }

/**
 * The one card used on settings screens. The container colour is set here once (surfaceVariant unless a caller needs another
 * role). With [onClick] the whole card is a button with the proper role and ripple.
 */
@Composable
fun JarvisCard(
    modifier: Modifier = Modifier,
    size: CardSize = CardSize.Standard,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    onClick: (() -> Unit)? = null,
    border: BorderStroke? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val spacing = JarvisTokens.current.spacing
    val inner = if (size == CardSize.Standard) spacing.lg else spacing.md
    val gap = if (size == CardSize.Standard) spacing.sm else spacing.xs
    val glass = LocalGlassSource.current != null
    val colors = CardDefaults.cardColors(containerColor = if (glass) containerColor.copy(alpha = 0.40f) else containerColor)
    val body: @Composable ColumnScope.() -> Unit = {
        Column(Modifier.padding(inner), verticalArrangement = Arrangement.spacedBy(gap), content = content)
    }
    if (onClick != null) {
        // Clickable cards are liquid glass (T-13 spike); the shape is set here so the glass matches the card's corners exactly.
        Card(
            onClick = onClick,
            modifier = modifier.fillMaxWidth().glassInteractive(JarvisTokens.current.shapes.medium, pressScale = if (onClick != null) 0.012f else 0f),
            shape = JarvisTokens.current.shapes.medium,
            colors = colors,
            border = border,
            content = body,
        )
    } else {
        Card(
            modifier = modifier.fillMaxWidth().glassInteractive(JarvisTokens.current.shapes.medium, pressScale = 0f),
            shape = JarvisTokens.current.shapes.medium,
            colors = colors,
            border = border,
            content = body,
        )
    }
}
