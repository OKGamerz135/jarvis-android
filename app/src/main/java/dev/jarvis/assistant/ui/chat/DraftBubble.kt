package dev.jarvis.assistant.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jarvis.assistant.chat.ChatViewModel
import dev.jarvis.assistant.chat.drafts.DiscardResult
import dev.jarvis.assistant.chat.drafts.DraftItem
import dev.jarvis.assistant.chat.drafts.DraftMessages
import dev.jarvis.assistant.chat.drafts.DraftStatus
import java.time.ZoneId
import java.util.Locale

/** Offered once at launch. Open goes to the Drafts screen; Not now only closes it. Nothing is changed or deleted. */
@Composable
internal fun DraftLaunchPopup(count: Int, onOpen: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Unsent drafts") },
        text = { Text(DraftBubbleModel.popupText(count)) },
        confirmButton = { TextButton(onClick = onOpen) { Text("Open drafts") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Not now") } },
    )
}

/**
 * DM-01 S2 and S3. A small pill that grows into a mini list of drafts and shrinks back, like an app opening and closing.
 * Paste, Restore and Discard use the same calls as the Drafts screen; nothing here sends a draft, and the in-app list needs
 * no permission. A draft that needs more than that (unreadable, send not checked) is handled on the Drafts screen.
 */
@Composable
internal fun DraftBubble(vm: ChatViewModel, onOpenDrafts: () -> Unit, modifier: Modifier = Modifier) {
    val drafts by vm.draftState.collectAsStateWithLifecycle()
    val chat by vm.state.collectAsStateWithLifecycle()
    val count = drafts.items.size
    var expanded by rememberSaveable { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var pendingDiscard by remember { mutableStateOf<DraftItem?>(null) }
    // The list goes away with the last draft, so the next draft starts from a closed bubble.
    LaunchedEffect(count) { if (count == 0) { expanded = false; message = null } }
    BackHandler(enabled = expanded) { expanded = false }

    AnimatedVisibility(
        visible = count > 0,
        modifier = modifier,
        enter = fadeIn(tween(250)) + scaleIn(tween(250), initialScale = 0.6f),
        exit = fadeOut(tween(200)) + scaleOut(tween(200), targetScale = 0.6f),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            tonalElevation = 3.dp,
            shadowElevation = 6.dp,
        ) {
            AnimatedContent(
                targetState = expanded,
                transitionSpec = {
                    (fadeIn(tween(220, delayMillis = 90)) togetherWith fadeOut(tween(90)))
                        .using(SizeTransform(clip = true) { _, _ -> tween(320) })
                },
                label = "draftBubble",
            ) { open ->
                if (!open) {
                    Row(
                        Modifier
                            .heightIn(min = 48.dp)
                            .semantics(mergeDescendants = true) { contentDescription = DraftBubbleModel.bubbleDescription(count) }
                            .clickable(role = Role.Button) { expanded = true }
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(DraftBubbleModel.bubbleLabel(count), Modifier.padding(start = 8.dp))
                    }
                } else {
                    DraftPanel(
                        items = drafts.items,
                        titles = remember(chat.history) { chat.history.associate { it.id to it.title } },
                        busy = chat.generating,
                        message = message,
                        count = count,
                        onClose = { expanded = false },
                        onOpenDrafts = { expanded = false; onOpenDrafts() },
                        onPaste = { item -> vm.pasteDraft(item.id) { err -> if (err == null) expanded = false else message = err } },
                        onRestore = { item -> vm.restoreDraft(item.id) { err -> if (err == null) expanded = false else message = err } },
                        onDiscard = { item -> pendingDiscard = item },
                    )
                }
            }
        }
    }

    pendingDiscard?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDiscard = null },
            title = { Text("Discard this draft?") },
            text = {
                Text(
                    if (item.preview.isEmpty()) "This draft will be permanently deleted. This cannot be undone."
                    else "\"${item.preview}\" will be permanently deleted. This cannot be undone.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDiscard = null
                        vm.discardDraft(item.id) { result -> if (result == DiscardResult.FAILED) message = DraftMessages.DISCARD_FAILED }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Discard") }
            },
            dismissButton = { TextButton(onClick = { pendingDiscard = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun DraftPanel(
    items: List<DraftItem>,
    titles: Map<String, String>,
    busy: Boolean,
    message: String?,
    count: Int,
    onClose: () -> Unit,
    onOpenDrafts: () -> Unit,
    onPaste: (DraftItem) -> Unit,
    onRestore: (DraftItem) -> Unit,
    onDiscard: (DraftItem) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val zone = remember { ZoneId.systemDefault() }
    val locale = remember { Locale.getDefault() }
    val now = remember(items) { System.currentTimeMillis() }
    Column(Modifier.widthIn(max = 340.dp).fillMaxWidth(0.92f).padding(bottom = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp).semantics { contentDescription = DraftBubbleModel.panelDescription(count) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(DraftBubbleModel.panelDescription(count), style = MaterialTheme.typography.titleSmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onOpenDrafts, modifier = Modifier.heightIn(min = 48.dp)) { Text("Open all") }
                IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.Close, contentDescription = "Close drafts") }
            }
        }
        message?.let { Text(it, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall, color = colors.error) }
        LazyColumn(Modifier.heightIn(max = 300.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp)) {
            items(items, key = { it.id }) { item ->
                val original = item.originalConversationId?.let { titles[it] }
                Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text(
                        item.preview.ifEmpty { "Draft can't be read" },
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "Saved ${HistoryGrouping.whenLabel(item.savedAtMillis, now, zone, locale)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSecondaryContainer.copy(alpha = 0.7f),
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                        if (item.canBind) {
                            TextButton(onClick = { onPaste(item) }, enabled = DraftBubbleModel.canAct(busy, item.canBind), modifier = Modifier.heightIn(min = 48.dp)) { Text("Paste") }
                            TextButton(onClick = { onRestore(item) }, enabled = DraftBubbleModel.canRestore(busy, item.canBind, original), modifier = Modifier.heightIn(min = 48.dp)) { Text("Restore") }
                        } else {
                            TextButton(onClick = onOpenDrafts, modifier = Modifier.heightIn(min = 48.dp)) { Text("Manage") }
                        }
                        TextButton(
                            onClick = { onDiscard(item) },
                            colors = ButtonDefaults.textButtonColors(contentColor = colors.error),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("Discard") }
                    }
                    if (busy && item.canBind) Text(DraftMessages.BUSY, style = MaterialTheme.typography.bodySmall)
                    if (item.status == DraftStatus.UNSAVED) Text(DraftMessages.UNSAVED, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
