package dev.jarvis.assistant.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import dev.jarvis.assistant.ui.glass.Button
import androidx.compose.material3.MaterialTheme
import dev.jarvis.assistant.ui.glass.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import dev.jarvis.assistant.ui.glass.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.jarvis.assistant.memory.Memory
import dev.jarvis.assistant.memory.MemoryCategory
import dev.jarvis.assistant.memory.MemorySource
import dev.jarvis.assistant.memory.MemoryStatus
import dev.jarvis.assistant.memory.MemoryViewModel
import dev.jarvis.assistant.settings.ConfirmText
import dev.jarvis.assistant.settings.SettingsViewModel
import dev.jarvis.assistant.ui.common.ActionRow
import dev.jarvis.assistant.ui.components.CardSize
import dev.jarvis.assistant.ui.components.ChipGroup
import dev.jarvis.assistant.ui.components.ConfirmDialog
import dev.jarvis.assistant.ui.components.EmptyState
import dev.jarvis.assistant.ui.components.JarvisCard
import dev.jarvis.assistant.ui.components.Notice
import dev.jarvis.assistant.ui.components.NoticeKind
import dev.jarvis.assistant.ui.components.ScreenContainer
import dev.jarvis.assistant.ui.components.SectionHeader
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal const val MEMORY_NOTICE =
    "Memory is basic for now and can be inconsistent. A more advanced memory system is planned."

private val DATE = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.getDefault()).withZone(ZoneId.systemDefault())

@Composable
fun MemoryScreen(
    modifier: Modifier = Modifier,
    vm: MemoryViewModel = viewModel(),
    settingsVm: SettingsViewModel = viewModel(),
) {
    val all by vm.memories.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val settings by settingsVm.settings.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Memory?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Memory?>(null) }

    androidx.compose.runtime.LaunchedEffect(Unit) { vm.refresh() }

    val pending = all.filter { it.status == MemoryStatus.PENDING }
    val active = all.filter { it.status == MemoryStatus.ACTIVE }

    ScreenContainer(modifier) {
        // Static, honest note about the current state of memory. No date is promised.
        Text(
            MEMORY_NOTICE,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        JarvisCard {
            val memoryOn = settings?.memoryEnabled ?: true
            // The whole row is the switch, so a screen reader announces "Use memory" with its state.
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(value = memoryOn, role = Role.Switch, onValueChange = { v -> settingsVm.update { it.copy(memoryEnabled = v) } }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Use memory", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Switch(checked = memoryOn, onCheckedChange = null)
            }
            Text(
                "JARVIS notes useful, lasting facts you tell it and adds the few relevant ones to each request. " +
                    "Everything stays on this phone. Only the relevant memories are sent to your AI provider, " +
                    "as part of the request, like the rest of your message. Passwords, keys, card and account " +
                    "numbers are never saved. Health, identity, money and facts about other people are only " +
                    "saved if you approve.",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "Turning it off stops saving and using memories. Existing ones are kept until you delete them.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        message?.let {
            Notice(it, NoticeKind.Error) { TextButton(onClick = vm::clearMessage) { Text("OK") } }
        }

        ActionRow {
            Button(onClick = { adding = true }) { Text("Add memory") }
            OutlinedButton(enabled = all.isNotEmpty(), onClick = { confirmClear = true }) { Text("Clear all") }
        }

        if (pending.isNotEmpty()) {
            SectionHeader("Needs your approval")
            pending.forEach { m -> PendingCard(m, onYes = { vm.approve(m.id) }, onNo = { vm.dismiss(m.id) }) }
        }

        if (active.isEmpty()) {
            EmptyState(
                "Nothing remembered yet. Tell JARVIS things like \"my favourite colour is orange\" or \"remember that I use " +
                    "an iQOO 13\", or add a memory above.",
            )
        }
        for (category in MemoryCategory.entries) {
            val items = active.filter { it.category == category }
            if (items.isEmpty()) continue
            SectionHeader("${category.label} (${items.size})")
            items.forEach { m -> MemoryCard(m, onEdit = { editing = m }, onDelete = { deleting = m }) }
        }
    }

    if (adding) {
        MemoryEditDialog(
            title = "Add memory", initialText = "", initialCategory = MemoryCategory.OTHER, showCategory = true,
            onDismiss = { adding = false },
            onSave = { cat, text -> vm.add(cat, text); adding = false },
        )
    }
    editing?.let { m ->
        MemoryEditDialog(
            title = "Edit memory", initialText = m.content, initialCategory = m.category, showCategory = false,
            onDismiss = { editing = null },
            onSave = { _, text -> vm.edit(m.id, text); editing = null },
        )
    }
    deleting?.let { m ->
        ConfirmDialog(
            title = "Delete this memory?",
            detail = ConfirmText.memoryPreview(m.content),
            text = "JARVIS will forget it. This cannot be undone.",
            confirmLabel = "Delete memory",
            onConfirm = { vm.delete(m.id); deleting = null },
            onDismiss = { deleting = null },
        )
    }
    if (confirmClear) {
        ConfirmDialog(
            title = "Clear all memories?",
            text = "This permanently deletes everything JARVIS remembers, including proposals waiting for approval. It cannot be undone.",
            confirmLabel = "Delete everything",
            onConfirm = { vm.clearAll(); confirmClear = false },
            onDismiss = { confirmClear = false },
        )
    }
}

@Composable
private fun MemoryCard(m: Memory, onEdit: () -> Unit, onDelete: () -> Unit) {
    JarvisCard(size = CardSize.Compact) {
        Text(m.content, style = MaterialTheme.typography.bodyLarge)
        val saved = DATE.format(Instant.ofEpochMilli(m.createdAt))
        val updated = DATE.format(Instant.ofEpochMilli(m.updatedAt))
        val how = if (m.source == MemorySource.MANUAL) "added by you" else "noted from chat"
        Text(
            "Saved $saved" + (if (updated != saved) " · updated $updated" else "") + " · $how",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row {
            TextButton(onClick = onEdit, modifier = Modifier.semantics { contentDescription = "Edit memory: ${m.content}" }) { Text("Edit") }
            TextButton(onClick = onDelete, modifier = Modifier.semantics { contentDescription = "Delete memory: ${m.content}" }) { Text("Delete") }
        }
    }
}

@Composable
private fun PendingCard(m: Memory, onYes: () -> Unit, onNo: () -> Unit) {
    JarvisCard(size = CardSize.Compact, containerColor = MaterialTheme.colorScheme.secondaryContainer) {
        Text(m.content, style = MaterialTheme.typography.bodyLarge)
        Text(
            "Waiting for your OK: ${m.reason ?: "it may be sensitive"}.",
            style = MaterialTheme.typography.labelMedium,
        )
        ActionRow {
            Button(onClick = onYes) { Text(if (m.replacesId != null) "Update" else "Save") }
            OutlinedButton(onClick = onNo) { Text("Don't save") }
        }
    }
}

@Composable
private fun MemoryEditDialog(
    title: String,
    initialText: String,
    initialCategory: MemoryCategory,
    showCategory: Boolean,
    onDismiss: () -> Unit,
    onSave: (MemoryCategory, String) -> Unit,
) {
    var text by remember { mutableStateOf(initialText) }
    var category by remember { mutableStateOf(initialCategory) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(300) },
                    label = { Text("What should JARVIS remember?") },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (showCategory) {
                    Text("Category", style = MaterialTheme.typography.labelMedium)
                    ChipGroup(
                        options = MemoryCategory.entries,
                        selected = category,
                        label = { it.label },
                        onSelect = { category = it },
                    )
                }
            }
        },
        confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { onSave(category, text) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
