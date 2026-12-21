package dev.jarvis.assistant.ui.settings

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import dev.jarvis.assistant.ui.glass.Button
import androidx.compose.material3.MaterialTheme
import dev.jarvis.assistant.ui.glass.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jarvis.assistant.BuildConfig
import dev.jarvis.assistant.diag.DiagnosticsFormat
import dev.jarvis.assistant.diag.DiagnosticsLog
import dev.jarvis.assistant.ui.common.ActionRow
import dev.jarvis.assistant.ui.components.EmptyState
import dev.jarvis.assistant.ui.components.JarvisCard
import dev.jarvis.assistant.ui.components.Notice
import dev.jarvis.assistant.ui.components.NoticeKind
import dev.jarvis.assistant.ui.components.ScreenContainer
import dev.jarvis.assistant.ui.components.SectionHeader
import java.time.Instant
import java.time.ZoneId

private const val REPORT_URL = "https://github.com/OKGamerz135/jarvis-android/issues/new"

@Composable
fun DiagnosticsScreen(modifier: Modifier = Modifier) {
    val entries by DiagnosticsLog.entries.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<Boolean?>(null) }
    val text = DiagnosticsFormat.toText(entries, "build ${BuildConfig.VERSION_CODE}", Instant.now(), ZoneId.systemDefault())

    // The phone's own "save as" screen picks the place, so no storage permission is needed. Only the text shown below is written.
    val saveAs = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            saved = try {
                context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } != null
            } catch (e: Exception) {
                Log.w("Diagnostics", "could not save log: ${e.javaClass.simpleName}")
                false
            }
        }
    }

    ScreenContainer(modifier) {
        Text(
            "Metadata of the last ${entries.size} AI calls (max 100), newest first. Never contains API keys, " +
                "prompts or replies. Stored only on this phone.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ActionRow {
            Button(enabled = entries.isNotEmpty(), onClick = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("JARVIS diagnostics", text))
                copied = true
            }) { Text("Copy log") }
            OutlinedButton(enabled = entries.isNotEmpty(), onClick = { saved = null; saveAs.launch("jarvis-diagnostics.txt") }) { Text("Download log") }
            OutlinedButton(onClick = {
                // Opens the project's new-issue page in the browser. Nothing is sent from the app; paste the copied log there if useful.
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(REPORT_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: Exception) {
                    Log.w("Diagnostics", "no app can open the report page: ${e.javaClass.simpleName}")
                }
            }) { Text("Report a problem") }
            OutlinedButton(enabled = entries.isNotEmpty(), onClick = { DiagnosticsLog.clear(); copied = false }) {
                Text("Clear")
            }
        }
        if (copied) Notice("Copied. Paste it into the chat with me.", NoticeKind.Success)
        when (saved) {
            true -> Notice("Saved. The file has the same text as the log below.", NoticeKind.Success)
            false -> Notice("The log could not be saved. Nothing was changed.", NoticeKind.Error)
            null -> Unit
        }
        if (entries.isEmpty()) {
            EmptyState("No calls recorded yet.")
        } else {
            SectionHeader("Recent calls")
            JarvisCard {
                // Selectable, so a single line can be copied without copying the whole log.
                SelectionContainer {
                    Text(
                        text,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
