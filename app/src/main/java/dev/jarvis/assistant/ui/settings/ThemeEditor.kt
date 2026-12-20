package dev.jarvis.assistant.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import dev.jarvis.assistant.settings.ColorPad
import dev.jarvis.assistant.ui.theme.AccentDerivation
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
import dev.jarvis.assistant.ui.glass.Button
import androidx.compose.material3.MaterialTheme
import dev.jarvis.assistant.ui.glass.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import dev.jarvis.assistant.ui.glass.TextButton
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
import dev.jarvis.assistant.ui.theme.JarvisTokens
import dev.jarvis.assistant.ui.components.SectionHeader
import dev.jarvis.assistant.ui.components.ConfirmDialog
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
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    // Back (system or the top bar) asks before throwing away unsaved edits.
    BackHandler(enabled = true) { if (dirty) confirmDiscard = true else onClose() }
    val darkSeed = ThemeDeriver.derive(clean, PaletteMode.Dark)
    val lightSeed = ThemeDeriver.derive(clean, PaletteMode.Light)

    JarvisCard {
        SectionHeader("Edit theme")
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
        SectionHeader("Colours")
        ColorField("Accent", draft.accent) { onDraft(draft.copy(accent = it)) }
        ColorField("Support colour", draft.support) { onDraft(draft.copy(support = it)) }
        ColorField("Dark background", draft.background.dark) { onDraft(draft.copy(background = draft.background.withDark(it))) }
        ColorField("Light background", draft.background.light) { onDraft(draft.copy(background = draft.background.withLight(it))) }
    }

    JarvisCard {
        SectionHeader("Chat")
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
        SectionHeader("Text")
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
        SectionHeader("Contrast")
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(JarvisTokens.current.spacing.sm)) {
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
        FlowRow(horizontalArrangement = Arrangement.spacedBy(JarvisTokens.current.spacing.sm), verticalArrangement = Arrangement.spacedBy(JarvisTokens.current.spacing.xs)) {
            Button(onClick = { onSave(false) }, enabled = reason == null && dirty) { Text("Save") }
            OutlinedButton(onClick = { onSave(true) }, enabled = reason == null) { Text("Save and use") }
            TextButton(onClick = { if (dirty) confirmDiscard = true else onClose() }) { Text(if (dirty) "Discard changes" else "Close") }
        }
    }

    if (confirmDiscard) {
        ConfirmDialog(
            title = "Discard your changes?",
            text = "The edits to this theme have not been saved. They will be lost.",
            confirmLabel = "Discard",
            cancelLabel = "Keep editing",
            onConfirm = { confirmDiscard = false; onClose() },
            onDismiss = { confirmDiscard = false },
        )
    }
}

/**
 * A small, non-interactive chat drawn in its own nested theme, so it can show the draft without touching the real app.
 * [compact] keeps just the two bubbles, for the strip that stays pinned above the editor.
 */
@Composable
internal fun ThemePreview(spec: ThemeSpec, dark: Boolean, compact: Boolean = false) {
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
            verticalArrangement = Arrangement.spacedBy(JarvisTokens.current.spacing.sm),
        ) {
            Box(
                Modifier.align(Alignment.End).background(chat.userFill, shape).border(1.dp, chat.userBorder, shape).padding(12.dp),
            ) { Text("Good morning, JARVIS.", style = MaterialTheme.typography.bodyMedium, color = chat.onUser) }
            Box(
                Modifier.align(Alignment.Start).background(chat.assistantFill, shape).border(1.dp, chat.assistantBorder, shape).padding(12.dp),
            ) { Text("Good morning. Here is what is on today.", style = MaterialTheme.typography.bodyMedium, color = chat.onAssistant) }
            if (!compact) Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = shape) {
                Text(
                    "Message JARVIS",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!compact) Surface(color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(20.dp)) {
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
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange).padding(vertical = JarvisTokens.current.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(JarvisTokens.current.spacing.md),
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
    Column(verticalArrangement = Arrangement.spacedBy(JarvisTokens.current.spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(JarvisTokens.current.spacing.md)) {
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
            TextButton(onClick = { sliders = !sliders }) { Text(if (sliders) "Hide tools" else "Colour tools") }
        }
        if (sliders) {
            val hsl = Hsl.of(color)
            // The wheel is a quick way to pick; the sliders below do the same thing exactly and are what a screen reader uses.
            ColorWheel(hsl.h, hsl.s) { h, sat -> onChange(hsl.copy(h = h, s = sat).toColor()) }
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
            for (ch in ColorPad.Channel.entries) {
                val name = ch.name
                Text(name, style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = ColorPad.channel(color, ch).toFloat(),
                    onValueChange = { onChange(ColorPad.withChannel(color, ch, Math.round(it))) },
                    valueRange = 0f..255f,
                    modifier = Modifier.semantics { contentDescription = "$label ${name.lowercase()} value" },
                )
            }
        }
    }
}

/**
 * A hue and saturation wheel: round and around for hue, towards the middle for less colour. Lightness stays as it is.
 * Dragging or tapping picks. It is drawn here with no library. Screen readers skip it; the sliders next to it do the same job.
 */
@Composable
internal fun ColorWheel(hue: Float, saturation: Float, onPick: (hue: Float, saturation: Float) -> Unit) {
    val sweep = remember {
        Brush.sweepGradient(List(7) { Color(AccentDerivation.fromHsl((it * 60f).coerceAtMost(359.99f), 1f, 0.5f)) })
    }
    val fade = Brush.radialGradient(listOf(Color(0xFF808080), Color(0x00808080)))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .size(180.dp)
                .clearAndSetSemantics { }
                .pointerInput(Unit) {
                    fun pick(o: Offset) {
                        val r = size.width / 2f
                        val (h, s) = ColorPad.wheelToHueSat(o.x - r, o.y - r, r)
                        onPick(h, s)
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        pick(down.position)
                        do {
                            val e = awaitPointerEvent()
                            e.changes.firstOrNull()?.let { if (it.pressed) { pick(it.position); it.consume() } }
                        } while (e.changes.any { it.pressed })
                    }
                },
        ) {
            val r = size.minDimension / 2f
            drawCircle(sweep, radius = r)
            drawCircle(fade, radius = r)
            val (mx, my) = ColorPad.hueSatToWheel(hue, saturation, r)
            val c = Offset(r + mx, r + my)
            drawCircle(Color.White, radius = 9.dp.toPx(), center = c, style = Stroke(width = 3.dp.toPx()))
            drawCircle(Color.Black, radius = 11.dp.toPx(), center = c, style = Stroke(width = 1.dp.toPx()))
        }
    }
}
