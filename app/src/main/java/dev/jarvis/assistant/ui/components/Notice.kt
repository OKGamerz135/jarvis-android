package dev.jarvis.assistant.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import dev.jarvis.assistant.ui.common.ActionRow
import dev.jarvis.assistant.ui.theme.JarvisTokens

enum class NoticeKind { Error, Success }

/**
 * A short message about what just happened, with optional actions. Screen readers announce it politely when it appears.
 * Colours come from the theme (error, or primary for success), so contrast follows the palette tests.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Notice(
    message: String,
    kind: NoticeKind,
    modifier: Modifier = Modifier,
    actions: (@Composable FlowRowScope.() -> Unit)? = null,
) {
    val color = when (kind) {
        NoticeKind.Error -> MaterialTheme.colorScheme.error
        NoticeKind.Success -> MaterialTheme.colorScheme.primary
    }
    Column(
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(JarvisTokens.current.spacing.xs),
    ) {
        Text(message, color = color)
        if (actions != null) ActionRow(content = actions)
    }
}
