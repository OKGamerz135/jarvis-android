package dev.jarvis.assistant.ui.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.jarvis.assistant.settings.FutureUpdates
import dev.jarvis.assistant.ui.components.JarvisCard
import dev.jarvis.assistant.ui.components.ScreenContainer
import dev.jarvis.assistant.ui.components.SectionHeader

/** A read-only list of what is planned. It has no controls and stores nothing. */
@Composable
fun FutureUpdatesScreen(modifier: Modifier = Modifier) {
    ScreenContainer(modifier) {
        Text(FutureUpdates.NOTE, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FutureUpdates.entries.forEach { e ->
            JarvisCard {
                SectionHeader(e.title)
                Text(e.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
