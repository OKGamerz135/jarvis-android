package dev.jarvis.assistant.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.jarvis.assistant.ui.layout.contentMaxWidth
import dev.jarvis.assistant.ui.layout.rememberWidthClass
import dev.jarvis.assistant.ui.theme.JarvisTokens

/**
 * The scrolling page every non-provider settings screen sits in. On a phone it is identical to the old ScreenColumn (full
 * width, 16 dp sides, 12 dp between items). On a wider window the column is centred and limited in width so lines stay readable.
 */
@Composable
fun ScreenContainer(modifier: Modifier = Modifier, pinned: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val spacing = JarvisTokens.current.spacing
    val limit = rememberWidthClass().contentMaxWidth()
    if (pinned != null) {
        // Something that stays in view while the rest scrolls (the theme editor's preview). Without it, nothing below applies.
        androidx.compose.foundation.layout.Column(modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Box(
                    (if (limit != null) Modifier.widthIn(max = limit) else Modifier).fillMaxWidth().padding(horizontal = spacing.lg, vertical = spacing.sm),
                ) { pinned() }
            }
            ScreenContainer(Modifier.weight(1f), null, content)
        }
        return
    }
    Box(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = (if (limit != null) Modifier.widthIn(max = limit) else Modifier)
                .fillMaxWidth()
                .padding(horizontal = spacing.lg, vertical = spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
            content = content,
        )
    }
}
