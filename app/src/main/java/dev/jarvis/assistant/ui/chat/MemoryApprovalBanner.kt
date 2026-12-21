package dev.jarvis.assistant.ui.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.padding
import dev.jarvis.assistant.ui.glass.Button
import androidx.compose.material3.MaterialTheme
import dev.jarvis.assistant.ui.glass.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.jarvis.assistant.memory.MemoryStatus
import dev.jarvis.assistant.memory.MemoryViewModel
import dev.jarvis.assistant.ui.common.ActionRow
import dev.jarvis.assistant.ui.components.CardSize
import dev.jarvis.assistant.ui.components.JarvisCard

/** Asks for permission before anything sensitive or uncertain is remembered. Shows one proposal at a time. */
@Composable
fun MemoryApprovalBanner(modifier: Modifier = Modifier, vm: MemoryViewModel = viewModel()) {
    val all by vm.memories.collectAsStateWithLifecycle()
    val proposal = all.firstOrNull { it.status == MemoryStatus.PENDING } ?: return
    JarvisCard(
        modifier = modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        size = CardSize.Compact,
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Text(
            if (proposal.replacesId != null) "Update what JARVIS remembers?" else "Remember this?",
            style = MaterialTheme.typography.titleSmall,
        )
        Text(proposal.content, style = MaterialTheme.typography.bodyMedium)
        Text("Asking because ${proposal.reason ?: "it may be sensitive"}. Stays on this phone.", style = MaterialTheme.typography.labelSmall)
        ActionRow {
            Button(onClick = { vm.approve(proposal.id) }) { Text(if (proposal.replacesId != null) "Update" else "Save") }
            OutlinedButton(onClick = { vm.dismiss(proposal.id) }) { Text("Don't save") }
        }
    }
}
