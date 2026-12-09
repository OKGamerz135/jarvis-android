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
import dev.jarvis.assistant.settings.ThemeRef
import dev.jarvis.assistant.ui.theme.PresetInfo
import dev.jarvis.assistant.ui.theme.ThemePresets
import dev.jarvis.assistant.ui.components.ChipGroup
import dev.jarvis.assistant.ui.components.JarvisCard

/** The inline Appearance selector on the Settings hub: System, Light or Dark. */
@Composable
fun AppearanceCard(vm: AppearanceViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val themeState by vm.themeState.collectAsStateWithLifecycle()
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
        Text("Theme", style = MaterialTheme.typography.titleSmall)
        val active = themeState.activeRef
        val customName = (active as? ThemeRef.Custom)?.let { c -> themeState.themes.firstOrNull { it.id == c.id }?.name }
        Text(
            "Every theme has a Light and a Dark version. The choice above decides which one you see.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChipGroup(
            options = ThemePresets.all,
            // A custom theme is not one of these chips, so none is highlighted while one is in use.
            selected = ThemePresets.all.firstOrNull { active is ThemeRef.Preset && it.id == active.id } ?: NO_PRESET,
            label = { it.name },
            onSelect = { vm.selectPreset(it.id) },
            enabled = themeState.status == AppearanceLoadStatus.Loaded,
        )
        customName?.let {
            Text("Using your theme \u201c$it\u201d.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (themeState.hasReadProblem) {
            Text(
                "Your saved themes couldn't be read, so JARVIS is shown. Nothing was changed.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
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

private val NO_PRESET = PresetInfo(id = "", name = "")
