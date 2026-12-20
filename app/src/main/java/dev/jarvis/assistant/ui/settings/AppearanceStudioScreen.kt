package dev.jarvis.assistant.ui.settings

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import dev.jarvis.assistant.ui.glass.Button
import androidx.compose.material3.MaterialTheme
import dev.jarvis.assistant.ui.glass.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import dev.jarvis.assistant.ui.glass.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.jarvis.assistant.R
import dev.jarvis.assistant.settings.AppearanceLoadStatus
import dev.jarvis.assistant.settings.AppearanceMode
import dev.jarvis.assistant.settings.AppearanceResolver
import dev.jarvis.assistant.settings.AppearanceViewModel
import dev.jarvis.assistant.settings.ColorPair
import dev.jarvis.assistant.settings.DraftCodec
import dev.jarvis.assistant.settings.GalleryItem
import dev.jarvis.assistant.settings.NameCheck
import dev.jarvis.assistant.settings.StudioModel
import dev.jarvis.assistant.settings.ThemeNames
import dev.jarvis.assistant.settings.ThemeRef
import dev.jarvis.assistant.ui.components.ChipGroup
import dev.jarvis.assistant.ui.components.JarvisCard
import dev.jarvis.assistant.ui.theme.JarvisTokens
import dev.jarvis.assistant.ui.components.SectionHeader
import dev.jarvis.assistant.ui.components.ConfirmDialog
import dev.jarvis.assistant.ui.components.ScreenContainer
import dev.jarvis.assistant.ui.theme.ThemeResolver
import androidx.compose.ui.graphics.toArgb

/**
 * The Appearance Studio (D-5f): see the built-in themes and your own, use one, make an editable copy, rename or delete your
 * own, edit your own (D-5g), and reset. Nothing here changes how the app looks until a theme is used.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceStudioScreen(modifier: Modifier = Modifier, vm: AppearanceViewModel = viewModel()) {
    val mode by vm.state.collectAsStateWithLifecycle()
    val themeState by vm.themeState.collectAsStateWithLifecycle()
    val notice by vm.notice.collectAsStateWithLifecycle()
    val ready = themeState.status == AppearanceLoadStatus.Loaded
    val systemDark = (LocalConfiguration.current.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    val resolvedMode = AppearanceResolver.resolve(mode.mode, systemDark)
    val bg = ColorPair(
        colorResource(R.color.jarvis_background_dark).toArgb(),
        colorResource(R.color.jarvis_background_light).toArgb(),
    )
    val gallery = StudioModel.gallery(themeState)
    val customCount = themeState.themes.size

    // The editor's open/closed state and its draft live here, so they survive a screen rotation (not process death).
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var draftList by rememberSaveable { mutableStateOf<ArrayList<Any?>?>(null) }
    val editing = themeState.themes.firstOrNull { it.id == editingId }
    val draft = editing?.let { e -> DraftCodec.fromList(draftList)?.takeIf { it.id == e.id } ?: e }

    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmResetAll by rememberSaveable { mutableStateOf(false) }
    var confirmJarvis by rememberSaveable { mutableStateOf(false) }

    var previewDark by rememberSaveable { mutableStateOf(true) }
    // While a theme is being edited, its preview stays pinned above the scrolling editor.
    val pinnedPreview: (@Composable () -> Unit)? = if (editing != null && draft != null) {
        {
            Column(verticalArrangement = Arrangement.spacedBy(JarvisTokens.current.spacing.xs)) {
                SectionHeader("Preview")
                Text(
                    "Preview only. Nothing changes in the app until you save and use the theme.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ChipGroup(options = listOf(true, false), selected = previewDark, label = { if (it) "Dark" else "Light" }, onSelect = { previewDark = it })
                ThemePreview(draft.opaque(), previewDark, compact = true)
            }
        }
    } else null

    ScreenContainer(modifier, pinned = pinnedPreview) {
        notice?.let { msg ->
            JarvisCard {
                Text(msg, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { vm.dismissNotice() }) { Text("Dismiss") }
            }
        }
        if (editing != null && draft != null) {
            ThemeEditor(
                saved = editing,
                draft = draft,
                otherNameKeys = themeState.themes.filter { it.id != editing.id }.map { ThemeNames.key(it.name) }.toSet(),
                onDraft = { draftList = ArrayList(DraftCodec.toList(it)) },
                onSave = { useAfter -> vm.saveTheme(draft.opaque(), useAfter) { editingId = null; draftList = null } },
                onClose = { editingId = null; draftList = null },
            )
        } else {
        if (themeState.hasReadProblem) {
            Text(
                "Your saved themes couldn't be read, so JARVIS is shown. Nothing was changed.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        JarvisCard {
            SectionHeader("Mode")
            Text(
                when (mode.mode) {
                    AppearanceMode.System -> "System follows your phone. Showing ${if (resolvedMode.dark) "Dark" else "Light"} now."
                    AppearanceMode.Light -> "Always Light, whatever your phone is set to."
                    AppearanceMode.Dark -> "Always Dark, whatever your phone is set to."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Every theme has a Light and a Dark version. This decides which one you see.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ChipGroup(
                options = AppearanceMode.entries,
                selected = mode.mode,
                label = { it.label },
                onSelect = { vm.setMode(it) },
                enabled = mode.status == AppearanceLoadStatus.Loaded,
            )
        }

        OrbColorCard(vm)

        SectionHeader("Themes")
        Text(
            StudioModel.countLabel(customCount),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        JarvisCard {
            SectionHeader("Create your own theme")
            Text(
                "Start from the JARVIS look and change the colours, bubbles and text yourself. Your theme is saved here and only used when you choose it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = { vm.createOwnTheme { id -> draftList = null; editingId = id } },
                enabled = ready && StudioModel.canAddMore(customCount),
                modifier = Modifier.semantics { contentDescription = "Create your own theme" },
            ) { Text("Create your own theme") }
        }
        gallery.forEach { item ->
            val swatches = ThemeResolver.resolve(ThemeRef.format(item.ref), themeState.themes, bg)
            JarvisCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(JarvisTokens.current.spacing.md)) {
                    // Decorative: the name and the buttons carry the meaning.
                    Row(Modifier.clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Swatch(swatches.dark.roles.background, swatches.dark.roles.primary)
                        Swatch(swatches.light.roles.background, swatches.light.roles.primary)
                    }
                    Text(
                        if (item.inUse) "${item.name} (in use)" else item.name,
                        style = MaterialTheme.typography.titleSmall,
                        // Takes the remaining width and wraps, so a long name stays readable at the largest text size.
                        modifier = Modifier.weight(1f),
                    )
                }
                if (item.ref == ThemeRef.DEFAULT) {
                    Text("A copy of JARVIS is a close match, not an exact one.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (item.custom) {
                    Text("Your theme", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(JarvisTokens.current.spacing.sm), verticalArrangement = Arrangement.spacedBy(JarvisTokens.current.spacing.xs)) {
                    if (!item.inUse) {
                        Button(
                            onClick = { vm.useTheme(item.ref) },
                            enabled = ready,
                            modifier = Modifier.semantics { contentDescription = "Use ${item.name}" },
                        ) { Text("Use") }
                    }
                    OutlinedButton(
                        onClick = { vm.duplicate(item.ref) },
                        enabled = ready && StudioModel.canAddMore(customCount),
                        modifier = Modifier.semantics { contentDescription = "Make a copy of ${item.name}" },
                    ) { Text("Make a copy") }
                    if (item.custom) {
                        val id = (item.ref as ThemeRef.Custom).id
                        OutlinedButton(
                            onClick = { draftList = null; editingId = id },
                            enabled = ready,
                            modifier = Modifier.semantics { contentDescription = "Edit ${item.name}" },
                        ) { Text("Edit") }
                        OutlinedButton(
                            onClick = { renaming = id },
                            enabled = ready,
                            modifier = Modifier.semantics { contentDescription = "Rename ${item.name}" },
                        ) { Text("Rename") }
                        TextButton(
                            onClick = { deleting = id },
                            enabled = ready,
                            modifier = Modifier.semantics { contentDescription = "Delete ${item.name}" },
                        ) { Text("Delete") }
                    }
                }
            }
        }
        if (!StudioModel.canAddMore(customCount)) {
            Text(
                "You have the most themes you can keep. Delete one to make another copy.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        JarvisCard {
            SectionHeader("Reset")
            Text(
                "Go back to JARVIS, or reset the mode as well. Your own themes are never deleted by a reset.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(JarvisTokens.current.spacing.sm), verticalArrangement = Arrangement.spacedBy(JarvisTokens.current.spacing.xs)) {
                OutlinedButton(onClick = { confirmJarvis = true }, enabled = ready) { Text("Use the JARVIS theme") }
                OutlinedButton(onClick = { confirmResetAll = true }, enabled = ready && mode.status == AppearanceLoadStatus.Loaded) { Text("Reset all appearance") }
            }
        }
        }
    }

    val renamingItem = gallery.firstOrNull { it.custom && (it.ref as ThemeRef.Custom).id == renaming }
    if (renaming != null && renamingItem != null) {
        RenameDialog(
            item = renamingItem,
            otherKeys = themeState.themes.filter { it.id != renaming }.map { ThemeNames.key(it.name) }.toSet(),
            onDismiss = { renaming = null },
            onConfirm = { name -> vm.rename(renaming!!, name); renaming = null },
        )
    } else if (renaming != null) {
        renaming = null
    }

    val deletingItem = gallery.firstOrNull { it.custom && (it.ref as ThemeRef.Custom).id == deleting }
    if (deleting != null && deletingItem != null) {
        ConfirmDialog(
            title = "Delete “${deletingItem.name}”?",
            text = if (deletingItem.inUse) "This theme is in use. JARVIS will be shown instead. This cannot be undone."
            else "This permanently deletes the theme. It cannot be undone.",
            confirmLabel = "Delete theme",
            onConfirm = { vm.delete(deleting!!); deleting = null },
            onDismiss = { deleting = null },
        )
    } else if (deleting != null) {
        deleting = null
    }

    if (confirmJarvis) {
        ConfirmDialog(
            title = "Use the JARVIS theme?",
            text = "The mode stays as it is. Your own themes are kept.",
            confirmLabel = "Use JARVIS",
            onConfirm = { vm.useJarvisTheme(); confirmJarvis = false },
            onDismiss = { confirmJarvis = false },
        )
    }
    if (confirmResetAll) {
        ConfirmDialog(
            title = "Reset all appearance?",
            text = "This sets the mode to System, uses the JARVIS theme and the default text size. Your own themes are kept.",
            confirmLabel = "Reset",
            onConfirm = { vm.resetAll(); confirmResetAll = false },
            onDismiss = { confirmResetAll = false },
        )
    }
}

@Composable
private fun Swatch(background: Int, accent: Int) {
    androidx.compose.foundation.layout.Box(
        Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(Color(background)),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.layout.Box(Modifier.size(12.dp).clip(RoundedCornerShape(6.dp)).background(Color(accent)))
    }
}

@Composable
private fun RenameDialog(item: GalleryItem, otherKeys: Set<String>, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(item.name) }
    val check = ThemeNames.check(text, otherKeys)
    val problem = (check as? NameCheck.Bad)?.problem?.message
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename theme") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(ThemeNames.MAX_LENGTH + 10) },
                label = { Text("Theme name") },
                singleLine = true,
                isError = problem != null,
                supportingText = { if (problem != null) Text(problem) },
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(text) }, enabled = check is NameCheck.Ok) { Text("Rename") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
