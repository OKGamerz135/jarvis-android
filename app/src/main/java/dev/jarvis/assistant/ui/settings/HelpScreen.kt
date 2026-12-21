package dev.jarvis.assistant.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import dev.jarvis.assistant.ui.glass.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.jarvis.assistant.R
import dev.jarvis.assistant.providers.ProviderDescriptor
import dev.jarvis.assistant.settings.HelpContent
import dev.jarvis.assistant.ui.components.JarvisCard
import dev.jarvis.assistant.ui.components.ScreenContainer
import dev.jarvis.assistant.ui.components.SectionHeader
import dev.jarvis.assistant.ui.theme.JarvisFonts

/**
 * T-18. Help: how to get started, what each setting does, where to get a key (each provider's own key text, no links of ours) and
 * the open-source font licence. Read-only; the only action replays the tour.
 */
@Composable
fun HelpScreen(providers: List<ProviderDescriptor>, onReplayTour: () -> Unit, modifier: Modifier = Modifier) {
    ScreenContainer(modifier) {
        HelpContent.sections.forEach { section ->
            JarvisCard {
                SectionHeader(section.title)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    section.lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                if (section.title == HelpContent.sections.first().title) {
                    OutlinedButton(onClick = onReplayTour) { Text("Replay the tour") }
                }
            }
        }
        if (providers.isNotEmpty()) {
            JarvisCard {
                SectionHeader(HelpContent.KEYS_TITLE)
                Text(HelpContent.KEYS_INTRO, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                providers.forEach { p ->
                    Column(Modifier.padding(top = 6.dp)) {
                        Text(p.label, style = MaterialTheme.typography.titleSmall)
                        Text(p.keyHelp, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        FontLicenceCard()
    }
}

@Composable
private fun FontLicenceCard() {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    // Read only when shown; the text is the licence file that ships with the font.
    val licence = remember(open) {
        if (!open) "" else runCatching {
            context.resources.openRawResource(R.raw.inter_license).bufferedReader().use { it.readText() }
        }.getOrDefault("The licence text could not be read.")
    }
    JarvisCard {
        SectionHeader(HelpContent.FONT_TITLE)
        Text(HelpContent.fontLine(JarvisFonts.NAME, JarvisFonts.LICENSE_NAME), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(JarvisFonts.COPYRIGHT, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = { open = !open }) { Text(if (open) "Hide the full licence" else "Show the full licence") }
        if (open) Text(licence, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
