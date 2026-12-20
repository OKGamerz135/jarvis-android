package dev.jarvis.assistant.ui.settings

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import dev.jarvis.assistant.ui.glass.OutlinedButton
import androidx.compose.material3.Text
import dev.jarvis.assistant.ui.glass.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jarvis.assistant.chat.ChatViewModel
import dev.jarvis.assistant.chat.drafts.DiscardResult
import dev.jarvis.assistant.ui.chat.DraftsDeleteModel
import dev.jarvis.assistant.ui.components.CardSize
import dev.jarvis.assistant.ui.components.JarvisCard

/**
 * DM-01 S4. Settings -> Drafts: one button that deletes every draft after a confirmation. It uses the same discard call as
 * the Drafts screen for each draft, so a draft that is being sent is refused and stays, and nothing else is touched.
 */
@Composable
fun DraftsSettingsCard(vm: ChatViewModel) {
    val drafts by vm.draftState.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    val count = drafts.items.size
    JarvisCard(size = CardSize.Compact) {
        Text("Drafts", style = MaterialTheme.typography.titleMedium)
        Text(DraftsDeleteModel.summary(count, drafts.loadFailed), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        OutlinedButton(
            onClick = { confirm = true },
            enabled = drafts.loaded && !drafts.loadFailed && count > 0,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) { Text("Delete all drafts") }
    }
    if (confirm) {
        val ids = drafts.items.map { it.id }
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(DraftsDeleteModel.confirmTitle(ids.size)) },
            text = { Text(DraftsDeleteModel.CONFIRM_TEXT) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirm = false
                        var left = ids.size
                        var failed = 0
                        ids.forEach { id ->
                            vm.discardDraft(id) { result ->
                                if (result != DiscardResult.DISCARDED && result != DiscardResult.NOT_FOUND) failed++
                                left--
                                if (left == 0) note = DraftsDeleteModel.result(ids.size, failed)
                            }
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Delete all") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}
