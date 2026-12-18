package dev.jarvis.assistant.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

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

/** A small floating pill on the chat screen. It appears when a draft exists and goes when none is left. */
@Composable
internal fun DraftBubble(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = count > 0,
        modifier = modifier,
        enter = fadeIn(tween(250)) + scaleIn(tween(250), initialScale = 0.6f),
        exit = fadeOut(tween(200)) + scaleOut(tween(200), targetScale = 0.6f),
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            tonalElevation = 3.dp,
            shadowElevation = 4.dp,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .semantics(mergeDescendants = true) { contentDescription = DraftBubbleModel.bubbleDescription(count) }
                .clickable(role = Role.Button, onClick = onClick),
        ) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(DraftBubbleModel.bubbleLabel(count), Modifier.padding(start = 8.dp))
            }
        }
    }
}
