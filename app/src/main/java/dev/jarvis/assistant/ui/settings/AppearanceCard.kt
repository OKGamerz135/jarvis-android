package dev.jarvis.assistant.ui.settings

import android.content.res.Configuration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.jarvis.assistant.settings.AppearanceLimit
import dev.jarvis.assistant.settings.AppearanceLoadStatus
import dev.jarvis.assistant.settings.AppearanceMode
import dev.jarvis.assistant.settings.AppearanceResolver
import dev.jarvis.assistant.settings.AppearanceViewModel
import dev.jarvis.assistant.ui.components.ChipGroup
import dev.jarvis.assistant.ui.components.JarvisCard

/** The inline Appearance selector on the Settings hub: System, Light or Dark. */
@Composable
fun AppearanceCard(vm: AppearanceViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val uiMode = LocalConfiguration.current.uiMode
    val systemDark = (uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    val resolved = AppearanceResolver.resolve(state.mode, systemDark)
    val loaded = state.status == AppearanceLoadStatus.Loaded

    JarvisCard {
        Text("Appearance", style = MaterialTheme.typography.titleMedium)
        Text(
            when (state.mode) {
                AppearanceMode.System -> "System follows your phone. Showing ${if (resolved.dark) "Dark" else "Light"} now."
                AppearanceMode.Light -> "Always Light, whatever your phone is set to."
                AppearanceMode.Dark -> "Always Dark, whatever your phone is set to."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChipGroup(
            options = AppearanceMode.entries,
            selected = state.mode,
            label = { it.label },
            onSelect = { vm.setMode(it) },
            enabled = loaded,
        )
        // Only a future theme that lacks a variant can trigger this. The saved choice is kept as it is.
        resolved.limit?.let { limit ->
            Text(
                when (limit) {
                    AppearanceLimit.NoDarkVariant -> "This theme has no Dark version, so it is shown in Light. Your choice is kept."
                    AppearanceLimit.NoLightVariant -> "This theme has no Light version, so it is shown in Dark. Your choice is kept."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
