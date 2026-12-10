package dev.jarvis.assistant.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.jarvis.assistant.settings.ColorPair
import dev.jarvis.assistant.settings.EditorModel
import dev.jarvis.assistant.settings.HexColor
import dev.jarvis.assistant.settings.Hsl
import dev.jarvis.assistant.settings.TextSize
import dev.jarvis.assistant.settings.ThemeNames
import dev.jarvis.assistant.settings.ThemeRef
import dev.jarvis.assistant.settings.ThemeSpec
import dev.jarvis.assistant.ui.components.ChipGroup
import dev.jarvis.assistant.ui.components.JarvisCard
import dev.jarvis.assistant.ui.theme.ContrastCorrection
import dev.jarvis.assistant.ui.theme.JarvisChat
import dev.jarvis.assistant.ui.theme.JarvisTheme
import dev.jarvis.assistant.ui.theme.PaletteMode
import dev.jarvis.assistant.ui.theme.ThemeDeriver
import dev.jarvis.assistant.ui.theme.ThemePresets

/**
 * The theme editor (D-5g). It edits a DRAFT only: nothing reaches the saved theme or the rest of the app until Save, and the
 * preview is a separate nested theme, so the screen around it keeps the theme you are really using. Called inside the Studio's
 * column; the draft and the open/close state are kept by the caller so they survive a screen rotation.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ThemeEditor(
    saved: ThemeSpec,
    draft: ThemeSpec,
    otherNameKeys: Set<String>,
    onDraft: (ThemeSpec) -> Unit,
    onSave: (useAfter: Boolean) -> Unit,
    onClose: () -> Unit,
) {
    val dirty = EditorModel.isDirty(saved, draft)
    val clean = draft.opaque()
    val report = EditorModel.report(clean)
    val reason = EditorModel.saveBlockReason(clean, otherNameKeys, report)
    var previewDark by rememberSaveable { mutableStateOf(true) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    // Back (system or the top bar) asks before throwing away unsaved edits.
    BackHandler(enabled = true) { if (dirty) confirmDiscard = true else onClose() }
    val darkSeed = ThemeDeriver.derive(clean, PaletteMode.Dark)
    val lightSeed = ThemeDeriver.derive(clean, PaletteMode.Light)

    JarvisCard {
        Text("Edit theme", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        OutlinedTextField(
            value = draft.name,
            onValueChange = { onDraft(draft.copy(name = it.take(ThemeNames.MAX_LENGTH + 10))) },
            label = { Text("Theme name") },
            singleLine = true,
            isError = ThemeNames.check(draft.name, otherNameKeys) !is dev.jarvis.assistant.settings.NameCheck.Ok,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    JarvisCard {
        Text("Preview", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Text(
            "This is only a preview. Nothing changes in the app until you save and use the theme.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChipGroup(
            options = listOf(true, false),
            selected = previewDark,
            label = { if (it) "Dark" else "Light" },
            onSelect = { previewDark = it },
        )
        ThemePreview(clean, previewDark)
    }

    JarvisCard {
        Text("Colours", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        ColorField("Accent", draft.accent) { onDraft(draft.copy(accent = it)) }
        ColorField("Support colour", draft.support) { onDraft(draft.copy(support = it)) }
        ColorField("Dark background", draft.background.dark) { onDraft(draft.copy(background = draft.background.withDark(it))) }
        ColorField("Light background", draft.background.light) { onDraft(draft.copy(background = draft.background.withLight(it))) }
    }

    JarvisCard {
        Text("Chat", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Text(
            "The chat background only applies to the chat area. Leave these automatic unless you want to choose them.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val cb = draft.chatBackground
        OptionalSwitch("Choose the chat background", cb != null) { on ->
            onDraft(EditorModel.withChatBackground(draft, on, ColorPair(darkSeed.chat.chatBackground, lightSeed.chat.chatBackground)))
        }
        if (cb != null) {
            ColorField("Dark chat background", cb.dark) { onDraft(draft.copy(chatBackground = cb.withDark(it))) }
            ColorField("Light chat background", cb.light) { onDraft(draft.copy(chatBackground = cb.withLight(it))) }
        }
        val ub = draft.userBubble
        OptionalSwitch("Choose the colour of your bubbles", ub != null) { on -> onDraft(EditorModel.withUserBubble(draft, on, draft.accent)) }
        if (ub != null) ColorField("Your bubbles", ub) { onDraft(draft.copy(userBubble = it)) }
        val ab = draft.assistantBubble
        OptionalSwitch("Choose the tint of assistant bubbles", ab != null) { on -> onDraft(EditorModel.withAssistantBubble(draft, on, draft.support)) }
        if (ab != null) ColorField("Assistant bubbles", ab) { onDraft(draft.copy(assistantBubble = it)) }
    }

    JarvisCard {
        Text("Text", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        val tx = draft.text
        OptionalSwitch("Choose the text colour", tx != null) { on ->
            onDraft(EditorModel.withText(draft, on, ColorPair(darkSeed.roles.onBackground, lightSeed.roles.onBackground)))
        }
        if (tx != null) {
            ColorField("Dark text", tx.dark) { onDraft(draft.copy(text = tx.withDark(it))) }
            ColorField("Light text", tx.light) { onDraft(draft.copy(text = tx.withLight(it))) }
        }
        Text("Text size", style = MaterialTheme.typography.titleSmall)
        Text(
            "Works together with your phone's font size. It never goes below or above the sizes Android itself allows.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChipGroup(
            options = TextSize.entries,
            selected = draft.textSize,
            label = { it.label },
            onSelect = { onDraft(draft.copy(textSize = it)) },
        )
    }

    JarvisCard {
        Text("Contrast", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        val blockers = EditorModel.blockers(report)
        val warnings = EditorModel.warnings(report)
        if (blockers.isEmpty() && warnings.isEmpty()) {
            Text("All text is easy to read in both modes.", style = MaterialTheme.typography.bodyMedium)
        }
        if (blockers.isNotEmpty()) {
            Text("Must fix before saving", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
            blockers.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
        }
        if (warnings.isNotEmpty()) {
            Text("Worth a look (you can still save)", style = MaterialTheme.typography.titleSmall)
            warnings.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
        }
        if (report.adjustments.isNotEmpty()) {
            Text("Shown slightly differently", style = MaterialTheme.typography.titleSmall)
            Text(
                "Your colours are kept as you chose them. These two are shown a little lighter or darker so they stay readable.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            report.adjustments.forEach { Text("• ${EditorModel.describe(it)}", style = MaterialTheme.typography.bodySmall) }
        }
        if (!report.canSave) {
            val plan = remember(clean) { ContrastCorrection.plan(clean) }
            if (plan.corrections.isNotEmpty()) {
                Text("Suggested changes", style = MaterialTheme.typography.titleSmall)
                plan.corrections.forEach { c ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.clearAndSetSemantics { }.size(20.dp).clip(RoundedCornerShape(4.dp)).background(Color(c.from)))
                        Text("→", style = MaterialTheme.typography.bodySmall)
                        Box(Modifier.clearAndSetSemantics { }.size(20.dp).clip(RoundedCornerShape(4.dp)).background(Color(c.to)))
                        Text(
                            "${c.field.label}: ${HexColor.format(c.from)} to ${HexColor.format(c.to)}. ${c.reason}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (!plan.resolved) {
                    Text("These changes alone are not enough. Adjust the colours above as well.", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedButton(onClick = {
                    var next = clean
                    plan.corrections.forEach { next = ContrastCorrection.apply(next, it) }
                    onDraft(next.copy(name = draft.name))
                }) { Text("Apply suggested changes") }
            } else {
                Text("No automatic suggestion is available. Adjust the colours above.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    JarvisCard {
        if (reason != null) {
            Text(reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        } else if (!dirty) {
            Text("No changes to save.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Button(onClick = { onSave(false) }, enabled = reason == null && dirty) { Text("Save") }
            OutlinedButton(onClick = { onSave(true) }, enabled = reason == null) { Text("Save and use") }
            TextButton(onClick = { if (dirty) confirmDiscard = true else onClose() }) { Text(if (dirty) "Discard changes" else "Close") }
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard your changes?") },
            text = { Text("The edits to this theme have not been saved. They will be lost.") },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; onClose() }) { Text("Discard") } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing") } },
        )
    }
}

/** A small, non-interactive chat drawn in its own nested theme, so it can show the draft without touching the real app. */
@Composable
private fun ThemePreview(spec: ThemeSpec, dark: Boolean) {
    val resolved = remember(spec) { ThemePresets.resolveSpec(ThemeRef.Custom(spec.id), spec) }
    JarvisTheme(darkTheme = dark, theme = resolved) {
        val chat = JarvisChat.colors
        val shape = RoundedCornerShape(16.dp)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(chat.background)
                .padding(12.dp)
                .semantics { contentDescription = "Preview of the theme in ${if (dark) "Dark" else "Light"}" },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier.align(Alignment.End).background(chat.userFill, shape).border(1.dp, chat.userBorder, shape).padding(12.dp),
            ) { Text("Good morning, JARVIS.", style = MaterialTheme.typography.bodyMedium, color = chat.onUser) }
            Box(
                Modifier.align(Alignment.Start).background(chat.assistantFill, shape).border(1.dp, chat.assistantBorder, shape).padding(12.dp),
            ) { Text("Good morning. Here is what is on today.", style = MaterialTheme.typography.bodyMedium, color = chat.onAssistant) }
            Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = shape) {
                Text(
                    "Message JARVIS",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Surface(color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(20.dp)) {
                Text(
                    "Sample button",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun OptionalSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        // The row is the control; the switch only shows its state.
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** One colour: a swatch, a hex field and, on request, hue, saturation and lightness sliders. No picker library is used. */
@Composable
private fun ColorField(label: String, color: Int, onChange: (Int) -> Unit) {
    var text by rememberSaveable(label, color) { mutableStateOf(HexColor.format(color)) }
    var sliders by rememberSaveable(label) { mutableStateOf(false) }
    val parsed = HexColor.parse(text)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.clearAndSetSemantics { }.size(36.dp).clip(RoundedCornerShape(8.dp)).background(Color(color))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp)),
            )
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it.take(8)
                    HexColor.parse(it)?.let(onChange)
                },
                label = { Text(label) },
                singleLine = true,
                isError = parsed == null,
                supportingText = { if (parsed == null) Text("Use six digits, like #2DD4A7.") },
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { sliders = !sliders }) { Text(if (sliders) "Hide sliders" else "Sliders") }
        }
        if (sliders) {
            val hsl = Hsl.of(color)
            Text("Hue", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = hsl.h,
                onValueChange = { onChange(hsl.copy(h = it).toColor()) },
                valueRange = 0f..360f,
                modifier = Modifier.semantics { contentDescription = "$label hue" },
            )
            Text("Saturation", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = hsl.s,
                onValueChange = { onChange(hsl.copy(s = it).toColor()) },
                valueRange = 0f..1f,
                modifier = Modifier.semantics { contentDescription = "$label saturation" },
            )
            Text("Lightness", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = hsl.l,
                onValueChange = { onChange(hsl.copy(l = it).toColor()) },
                valueRange = 0f..1f,
                modifier = Modifier.semantics { contentDescription = "$label lightness" },
            )
        }
    }
}
