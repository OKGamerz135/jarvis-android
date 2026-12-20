package dev.jarvis.assistant.ui.tour

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.jarvis.assistant.ai.PromptBuilder

/** T-18. Asked once when the tour ends. Saving uses the same "what JARVIS calls you" setting as Personal Intelligence; Not now saves nothing. */
@Composable
fun AddressPromptDialog(current: String, onSave: (String) -> Unit, onNotNow: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val clean = AddressPromptModel.clean(text)
    AlertDialog(
        onDismissRequest = onNotNow,
        title = { Text(AddressPromptModel.question()) },
        text = {
            Column {
                Text(AddressPromptModel.explain(current))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(PromptBuilder.MAX_SHORT_FIELD) },
                    label = { Text("What JARVIS calls you") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = { clean?.let(onSave) }, enabled = clean != null) { Text("Save") } },
        dismissButton = { TextButton(onClick = onNotNow) { Text("Not now") } },
    )
}
