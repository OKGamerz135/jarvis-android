package dev.jarvis.assistant.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jarvis.assistant.chat.ChatViewModel
import dev.jarvis.assistant.chat.drafts.DiscardResult
import dev.jarvis.assistant.chat.drafts.DraftItem
import dev.jarvis.assistant.chat.drafts.DraftMessages
import dev.jarvis.assistant.chat.drafts.DraftStatus
import dev.jarvis.assistant.chat.drafts.DraftsState
import dev.jarvis.assistant.chat.drafts.InfoNotice
import dev.jarvis.assistant.chat.drafts.SaveNotice
import dev.jarvis.assistant.chat.drafts.SendNotice
import dev.jarvis.assistant.ui.common.ActionRow
import dev.jarvis.assistant.ui.components.CardSize
import dev.jarvis.assistant.ui.components.EmptyState
import dev.jarvis.assistant.ui.components.JarvisCard
import dev.jarvis.assistant.ui.components.LoadingState
import dev.jarvis.assistant.ui.components.Notice
import dev.jarvis.assistant.ui.components.NoticeKind
import androidx.compose.ui.text.style.TextAlign
import java.time.ZoneId
import java.util.Locale

/**
 * What the draft logic has to say about saving and sending, in PD-1's wording. Shown above the message box and on the
 * draft list. A save failure always offers Retry; nothing here hides text.
 */
@Composable
fun DraftNotices(drafts: DraftsState, vm: ChatViewModel, modifier: Modifier = Modifier) {
    val pad = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp)
    if (drafts.loadFailed) {
        Notice(DraftMessages.LOAD_FAILED, NoticeKind.Error, pad) { TextButton(onClick = vm::retryDrafts) { Text("Retry") } }
    }
    when (drafts.saveNotice) {
        SaveNotice.RETRYING -> Notice(DraftMessages.SAVE_RETRYING, NoticeKind.Error, pad)
        SaveNotice.FAILED -> Notice(DraftMessages.SAVE_FAILED, NoticeKind.Error, pad) {
            TextButton(onClick = vm::retryDrafts) { Text("Retry") }
        }
        SaveNotice.SAVED -> Notice(DraftMessages.SAVE_DONE, NoticeKind.Success, pad)
        null -> Unit
    }
    when (drafts.sendNotice) {
        SendNotice.COULDNT_RECORD -> Notice(DraftMessages.SEND_NOT_RECORDED, NoticeKind.Error, pad) {
            TextButton(onClick = vm::dismissSendNotice) { Text("OK") }
        }
        SendNotice.SENT -> Notice(DraftMessages.SEND_DONE, NoticeKind.Success, pad)
        SendNotice.NOT_SENT_KEPT -> Notice(DraftMessages.SEND_NOT_SENT, NoticeKind.Error, pad) {
            TextButton(onClick = vm::dismissSendNotice) { Text("OK") }
        }
        null -> Unit
    }
    if (drafts.infoNotice == InfoNotice.SENT_DRAFT_CLEARED) {
        Notice(DraftMessages.SENT_DRAFT_CLEARED, NoticeKind.Success, pad) {
            TextButton(onClick = vm::dismissDraftInfo) { Text("OK") }
        }
    }
}

/**
 * The plain draft list (DM-01 S1): a list, no animation. Each row offers paste into a new chat, restore into the
 * original chat, and discard; an unreadable draft offers only discard. Nothing here ever sends a draft.
 */
@Composable
fun DraftsScreen(vm: ChatViewModel, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val drafts by vm.draftState.collectAsStateWithLifecycle()
    val chat by vm.state.collectAsStateWithLifecycle()
    var message by remember { mutableStateOf<String?>(null) }
    var pendingDiscard by remember { mutableStateOf<DraftItem?>(null) }
    var pendingPasteAnyway by remember { mutableStateOf<DraftItem?>(null) }
    if (drafts.loadFailed) {
        // Not "no drafts": the store could not be read, so saved drafts may exist. Nothing has been changed.
        Column(modifier.fillMaxSize()) {
            Notice(DraftMessages.LOAD_FAILED, NoticeKind.Error, Modifier.fillMaxWidth().padding(16.dp)) {
                TextButton(onClick = vm::retryDrafts) { Text("Retry") }
            }
        }
        return
    }
    if (!drafts.loaded || !chat.loaded) {
        LoadingState(modifier)
        return
    }
    val zone = ZoneId.systemDefault()
    val locale = Locale.getDefault()
    val now = remember(drafts.items) { System.currentTimeMillis() }
    val titles = remember(chat.history) { chat.history.associate { it.id to it.title } }

    Column(modifier.fillMaxSize()) {
        DraftNotices(drafts, vm)
        message?.let { text ->
            Notice(text, NoticeKind.Error, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                TextButton(onClick = { message = null }) { Text("OK") }
            }
        }
        if (drafts.items.isEmpty()) {
            // Centred, with side space so the sentence does not touch the screen edges.
            Box(Modifier.fillMaxSize().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
                EmptyState("No drafts yet. Unsent text from the message box is kept here.", textAlign = TextAlign.Center)
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(drafts.items, key = { it.id }) { item ->
                    val originalTitle = item.originalConversationId?.let { titles[it] }
                    DraftRow(
                        item = item,
                        whenText = HistoryGrouping.whenLabel(item.savedAtMillis, now, zone, locale),
                        originalTitle = originalTitle,
                        busy = chat.generating,
                        onPaste = { vm.pasteDraft(item.id) { err -> if (err == null) onDone() else message = err } },
                        onRestore = { vm.restoreDraft(item.id) { err -> if (err == null) onDone() else message = err } },
                        onTryAgain = vm::retryDrafts,
                        onPasteAnyway = { pendingPasteAnyway = item },
                        onDiscard = { pendingDiscard = item },
                    )
                }
            }
        }
    }

    pendingPasteAnyway?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingPasteAnyway = null },
            title = { Text("Paste this draft anyway?") },
            text = {
                Text(
                    "This message may already have been sent. Pasting only puts the text in the message box; nothing is " +
                        "sent until you press Send, and sending it again could make a duplicate.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingPasteAnyway = null
                    vm.pasteDraft(item.id, acknowledgeUnverified = true) { err -> if (err == null) onDone() else message = err }
                }) { Text("Paste anyway") }
            },
            dismissButton = { TextButton(onClick = { pendingPasteAnyway = null }) { Text("Cancel") } },
        )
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
                        vm.discardDraft(item.id) { result ->
                            if (result == DiscardResult.FAILED) message = DraftMessages.DISCARD_FAILED
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Discard") }
            },
            dismissButton = { TextButton(onClick = { pendingDiscard = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun DraftRow(
    item: DraftItem,
    whenText: String,
    originalTitle: String?,
    busy: Boolean,
    onPaste: () -> Unit,
    onRestore: () -> Unit,
    onTryAgain: () -> Unit,
    onPasteAnyway: () -> Unit,
    onDiscard: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    JarvisCard(size = CardSize.Compact) {
        if (item.preview.isNotEmpty()) {
            Text(item.preview, style = MaterialTheme.typography.titleMedium, maxLines = 2)
        }
        val place = when {
            item.originalConversationId == null -> null
            originalTitle != null -> "In: $originalTitle"
            else -> DraftMessages.ORIGINAL_MISSING
        }
        Text(
            listOfNotNull("Saved $whenText".takeIf { item.status != DraftStatus.UNREADABLE && item.status != DraftStatus.UNREADABLE_LATER }, place)
                .joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
        val statusText = when (item.status) {
            DraftStatus.UNSAVED -> DraftMessages.UNSAVED
            DraftStatus.SAVE_FAILED -> DraftMessages.SAVE_FAILED
            DraftStatus.CANNOT_VERIFY -> DraftMessages.CANNOT_VERIFY
            DraftStatus.UNREADABLE -> DraftMessages.UNREADABLE
            DraftStatus.UNREADABLE_LATER -> DraftMessages.UNREADABLE_LATER
            DraftStatus.READY -> null
        }
        statusText?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
        if (busy && item.canBind) {
            Text(DraftMessages.BUSY, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        ActionRow {
            if (item.canBind) {
                OutlinedButton(onClick = onPaste, enabled = !busy) { Text("Paste into new chat") }
                OutlinedButton(onClick = onRestore, enabled = !busy && originalTitle != null) { Text("Restore to original chat") }
            } else if (item.status == DraftStatus.UNREADABLE_LATER) {
                OutlinedButton(onClick = onTryAgain) { Text("Try again") }
            } else if (item.canPasteAnyway) {
                OutlinedButton(onClick = onTryAgain) { Text("Check again") }
                OutlinedButton(onClick = onPasteAnyway, enabled = !busy) { Text("Paste anyway…") }
            }
            TextButton(onClick = onDiscard, colors = ButtonDefaults.textButtonColors(contentColor = colors.error)) { Text("Discard") }
        }
    }
}
