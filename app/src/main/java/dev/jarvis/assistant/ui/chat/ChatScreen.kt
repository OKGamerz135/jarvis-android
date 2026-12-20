package dev.jarvis.assistant.ui.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.ui.graphics.Color
import android.content.Intent
import android.os.SystemClock
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlin.math.PI
import kotlin.math.cos
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import dev.jarvis.assistant.chat.SendResult
import androidx.compose.foundation.lazy.LazyColumn
import dev.jarvis.assistant.ui.glass.LocalGlassSource
import dev.jarvis.assistant.ui.glass.glassInteractive
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import dev.jarvis.assistant.ui.glass.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import dev.jarvis.assistant.ui.glass.OutlinedButton
import androidx.compose.material3.AlertDialog
import dev.jarvis.assistant.ui.glass.FilledIconButton
import dev.jarvis.assistant.ui.glass.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import dev.jarvis.assistant.ui.glass.TextButton
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jarvis.assistant.ai.ChatRole
import dev.jarvis.assistant.chat.ChatProblem
import dev.jarvis.assistant.chat.ChatViewModel
import dev.jarvis.assistant.ui.common.ActionRow
import dev.jarvis.assistant.ui.components.CardSize
import dev.jarvis.assistant.ui.components.EmptyState
import dev.jarvis.assistant.ui.components.JarvisCard
import dev.jarvis.assistant.ui.components.LoadingState
import dev.jarvis.assistant.ui.components.Notice
import dev.jarvis.assistant.ui.components.SectionHeader
import dev.jarvis.assistant.ui.components.NoticeKind
import dev.jarvis.assistant.ui.layout.ResponsiveLayout
import dev.jarvis.assistant.ui.layout.contentMaxWidth
import dev.jarvis.assistant.ui.layout.rememberWidthClass
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import dev.jarvis.assistant.ui.orb.JarvisOrb
import dev.jarvis.assistant.ui.tour.TourAnchor
import dev.jarvis.assistant.ui.tour.tourAnchor
import dev.jarvis.assistant.ui.orb.OrbChoreography
import dev.jarvis.assistant.ui.orb.OrbModel
import dev.jarvis.assistant.ui.orb.OrbState
import dev.jarvis.assistant.ui.theme.rememberReducedMotion
import dev.jarvis.assistant.ui.theme.JarvisChat
import dev.jarvis.assistant.ui.theme.JarvisTokens
import dev.jarvis.assistant.chat.ConversationSummary
import dev.jarvis.assistant.chat.StoredMessage
import java.time.ZoneId
import java.util.Locale

@Composable
fun ChatScreen(
    onOpenProvider: () -> Unit,
    vm: ChatViewModel,
    modifier: Modifier = Modifier,
) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val drafts by vm.draftState.collectAsStateWithLifecycle()
    // The text belongs to the conversation the composer is bound to; for any other conversation the box is empty.
    val input = drafts.composer.takeIf { it.conversationId == ui.conversation.id }?.text.orEmpty()
    val listState = rememberLazyListState()

    // The failover countdown only runs while the app is on screen, so a switch is never silent.
    LifecycleStartEffect(Unit) {
        vm.setVisible(true)
        vm.checkRecovery()
        vm.retryDrafts() // the app is active again: a new save round for anything that is not saved
        onStopOrDispose {
            vm.setVisible(false)
            vm.flushDrafts() // stopping or leaving Home: write every unsaved draft now
        }
    }
    val messages = ui.conversation.messages
    // A question sent while this screen is open starts a sequence: the thinking orb waits in the middle for at least
    // OrbModel.MIN_THINKING_MS, flies to the answer, the letters come out of it, and it returns (see ReplyReveal).
    // With animations turned off nothing is held back: the answer simply appears.
    val reducedMotion = rememberReducedMotion()
    // T-17: with the orb turned off nothing is drawn for it and nothing is held back, exactly like reduced motion.
    val orbVisible = dev.jarvis.assistant.ui.orb.LocalOrbVisible.current
    val reveal = remember { ReplyReveal() }
    ReplyRevealEffect(reveal, ui.conversation.id, messages, ui.generating, holdOn = orbVisible && !OrbModel.revealText(0L, reducedMotion))
    val revealTarget = reveal.target(messages)
    val hiddenId = reveal.hiddenId(messages, ui.generating)

    // The list is reversed (newest at the bottom, anchored there), so index 0 is the newest item.
    LaunchedEffect(ui.conversation.id, messages.size, ui.generating) {
        listState.scrollToItem(0)
    }

    if (!ui.loaded) {
        LoadingState(modifier)
        return
    }

    // null = not known yet (nothing is shown). Re-read on every return to this screen, so a key added in Settings clears the prompt.
    var providerConnected by remember { mutableStateOf<Boolean?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { providerConnected = null }
    LaunchedEffect(providerConnected) { if (providerConnected == null) providerConnected = vm.hasUsableProvider() }

    // Only the chat area gets the chat background; with the default theme it is the same colour as the screen behind it.
    WidthLimited(modifier, JarvisChat.colors.background) { columnModifier ->
        Column(columnModifier.imePadding()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (messages.isEmpty() && !ui.generating) {
                    WelcomeState(ui.preferredProvider?.let { vm.labelOf(it) })
                    if (providerConnected == false) SetupPrompt(onOpenProvider, Modifier.align(Alignment.BottomCenter))
                } else {
                    // Resting behind the conversation; red while a failed request's message is on screen. Bubbles are opaque, so
                    // it never sits between a reader and the words. While a question is being answered the sequence draws it instead.
                    if (!reveal.active && orbVisible) {
                        JarvisOrb(
                            OrbModel.stateFor(generating = ui.generating, hasText = false, problem = ui.problem != null),
                            Modifier.align(Alignment.Center).graphicsLayer { alpha = OrbModel.BEHIND_ALPHA },
                            size = OrbModel.BEHIND_DP.dp,
                        )
                    }
                    if (reveal.active) ReplyRevealOverlay(reveal, front = false)
                    LazyColumn(
                        state = listState,
                        reverseLayout = true,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        // Spacing comes from ConversationLayout: tight inside one speaker's run, open where the speaker changes.
                        val newestFirst = messages.asReversed().let { all -> if (hiddenId == null) all else all.filter { it.id != hiddenId } }
                        if (ui.generating || (reveal.active && reveal.phase == RevealPhase.Hold && hiddenId != null)) {
                            val gap = ConversationLayout.gapDp(newestFirst.firstOrNull()?.let(::senderOf), Sender.Assistant)
                            item(key = "live") { LiveBubble(ui.note, gap) }
                        }
                        val latestUserId = newestFirst.firstOrNull { it.role == ChatRole.USER }?.id
                        itemsIndexed(newestFirst, key = { _, m -> m.id }) { i, m ->
                            Bubble(
                                m,
                                ConversationLayout.gapDp(newestFirst.getOrNull(i + 1)?.let(::senderOf), senderOf(m)),
                                onRetry = if (i == 0 && m.role != ChatRole.USER && !ui.generating) vm::regenerateLast else null,
                                reveal = reveal.takeIf { reveal.active && reveal.phase != RevealPhase.Hold && m.id == revealTarget?.id },
                                // Stays until another message is sent: the newest message is the user's and has no answer yet.
                                onRetryUnsent = if (i == 0 && m.role == ChatRole.USER && ui.conversation.awaitingReply && !ui.generating) ({ vm.retry() }) else null,
                                // Edit: only on your newest message.
                                onEdit = if (m.role == ChatRole.USER && m.id == latestUserId && !ui.generating) ({ t: String -> vm.editLast(t) }) else null,
                            )
                        }
                    }
                    // The orb while it flies, the dot the letters come out of, and the orb flying back: on top of the words.
                    if (reveal.active) ReplyRevealOverlay(reveal, front = true)
                }
            }

            ui.memoryNotice?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                )
            }

            MemoryApprovalBanner()

            ui.failover?.let { f ->
                JarvisCard(Modifier.padding(horizontal = 12.dp), size = CardSize.Compact) {
                    Text(f.announcement, style = MaterialTheme.typography.titleSmall)
                    Text(f.disclosure, style = MaterialTheme.typography.bodySmall)
                    Text(
                        "${f.fromLabel}: ${f.resetNote}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(onClick = vm::cancelFailover) { Text("Cancel") }
                }
            }

            // The routing trace is technical, so a normal chat does not show it (the dispatch state itself is unchanged).
            // It is still shown when something is wrong (adapter mismatch) or nothing was really sent (simulation).
            ui.dispatch?.takeIf { it.mismatch || it.simulated }?.let { d ->
                // Both diagnostic lines, unchanged in wording, as one muted caption block read as a single item.
                val captionColor = if (d.mismatch) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).semantics(mergeDescendants = true) { },
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        "Last request: ${d.line}" + if (d.simulated) " (simulated, nothing sent)" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = captionColor,
                    )
                    Text(
                        "Confirmed by the adapter: ${d.stageText}." + if (d.mismatch) " WARNING: adapter does not match the provider." else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = captionColor,
                    )
                }
            }

            val temp = ui.temporaryProvider
            if (temp != null && !ui.generating) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val offer = ui.recoveryOffer
                    Text(
                        if (offer != null) "${vm.labelOf(offer)} should be available again. Switch back to it?"
                        else "Temporarily using ${vm.labelOf(temp)} (${ui.preferredProvider?.let { vm.labelOf(it) } ?: "your preferred provider"} used up its quota).",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (offer != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (offer != null) {
                        TextButton(onClick = vm::acceptRecovery) { Text("Switch back") }
                        TextButton(onClick = vm::declineRecovery) { Text("Stay") }
                    }
                }
            }

            ui.problem?.let { p ->
                ProblemBanner(
                    problem = p,
                    canRetry = ui.conversation.awaitingReply && !ui.generating,
                    onRetry = vm::retry,
                    onOpenProvider = { vm.dismissProblem(); onOpenProvider() },
                    onDismiss = vm::dismissProblem,
                )
            }

            if (ui.generating) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (ui.stopping) "Stopping..." else "JARVIS is answering...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
            ui.rejection?.let { text ->
                Notice(text, NoticeKind.Error, Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    TextButton(onClick = vm::dismissRejection) { Text("OK") }
                }
            }

            DraftNotices(drafts, vm)

            // Remembered only for the two short "double tap" guards in ComposerPolicy.
            var lastStopAt by remember { mutableStateOf<Long?>(null) }
            var lastSendAt by remember { mutableStateOf<Long?>(null) }
            // Hint text: moves on only after an accepted send (never by timer, never while typing). Not stored anywhere.
            val profanity by vm.profanityLevel.collectAsStateWithLifecycle(initialValue = 0)
            var sentCount by rememberSaveable { mutableIntStateOf(0) }
            val hintStart = rememberSaveable { kotlin.random.Random.nextInt(ComposerPlaceholder.PER_SET) }
            var tick by remember { mutableIntStateOf(0) }
            LaunchedEffect(lastStopAt) {
                if (lastStopAt != null) { delay(ComposerPolicy.SEND_AFTER_STOP_GUARD_MS + 30); tick++ }
            }
            LaunchedEffect(lastSendAt) {
                if (lastSendAt != null) { delay(ComposerPolicy.STOP_AFTER_SEND_GUARD_MS + 30); tick++ }
            }
            // Reading the counter makes this screen re-evaluate the button when a guard window ends.
            val guardWindowsEnded = tick
            fun actionNow() = ComposerPolicy.action(
                generating = ui.generating, stopping = ui.stopping, hasText = input.isNotBlank(),
                lastStopPressedAtMs = lastStopAt, nowMs = SystemClock.elapsedRealtime(), lastSendAtMs = lastSendAt,
            )
            // The round Send button uses this function, with the same lock and guards as before.
            val submit: () -> Unit = {
                val a = actionNow()
                if (a.button == ComposerButton.Send && a.enabled && vm.send() == SendResult.ACCEPTED) {
                    lastSendAt = SystemClock.elapsedRealtime()
                    sentCount++
                }
            }
            val onStop: () -> Unit = {
                val a = actionNow()
                if (a.button == ComposerButton.Stop && a.enabled) {
                    lastStopAt = SystemClock.elapsedRealtime()
                    vm.stop()
                }
            }
            ChatComposer(
                input = input,
                onInput = { vm.onComposerInput(ui.conversation.id, it.take(8000)) },
                action = actionNow(),
                hint = ComposerPlaceholder.pick(profanity, sentCount, hintStart),
                onSend = submit,
                onStop = onStop,
            )
        }
    }
}

/**
 * The hint wraps onto a second or third line instead of being cut, so a long sentence makes the box a little taller and the
 * whole sentence stays readable. It keeps one size; only after three lines is it cut with an ellipsis.
 */
@Composable
private fun HintText(text: String) {
    Text(text, fontSize = 16.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
}

/**
 * One rounded surface holding the text field and a single round button. The button is Send (arrow, filled with the accent)
 * or Stop (square, error container) and is never both: while a reply is generated it is Stop, so tapping it cannot send.
 * It lives inside the chat Column that carries the one imePadding(), so it stays directly above the keyboard.
 */
@Composable
private fun ChatComposer(input: String, onInput: (String) -> Unit, action: ComposerAction, hint: String, onSend: () -> Unit, onStop: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    androidx.compose.runtime.CompositionLocalProvider(dev.jarvis.assistant.ui.glass.LocalInsideGlass provides true) {
    Surface(
        shape = JarvisTokens.current.shapes.large,
        color = if (LocalGlassSource.current != null) colors.surfaceContainerHigh.copy(alpha = 0.40f) else colors.surfaceContainerHigh,
        border = BorderStroke(if (focused) 2.dp else 1.dp, if (focused) colors.primary else colors.outlineVariant),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).tourAnchor(TourAnchor.Composer)
            .glassInteractive(JarvisTokens.current.shapes.large, pressScale = 0.008f),
    ) {
        Row(Modifier.padding(start = 6.dp, end = 10.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.Bottom) {
            // Placeholder for now: the entries are listed so the button has a clear place, but they do nothing yet.
            var plusOpen by remember { mutableStateOf(false) }
            // The plus and the round button sit on the bottom row with the same 4 dp, so they stay level with the first line when the box grows.
            Box(Modifier.align(Alignment.Bottom).padding(bottom = 2.dp)) {
                IconButton(onClick = { plusOpen = true }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = "Add to message", tint = colors.onSurfaceVariant)
                }
                DropdownMenu(expanded = plusOpen, onDismissRequest = { plusOpen = false }) {
                    DropdownMenuItem(text = { Text("Photo from gallery (coming later)") }, enabled = false, onClick = { })
                    DropdownMenuItem(text = { Text("Take a photo (coming later)") }, enabled = false, onClick = { })
                }
            }
            TextField(
                value = input,
                onValueChange = onInput,
                placeholder = { Crossfade(targetState = hint, animationSpec = tween(350), label = "hint") { HintText(it) } },
                modifier = Modifier.weight(1f),
                maxLines = 6,
                interactionSource = interaction,
                // Multi-line: the keyboard's bottom-right key is Enter and inserts a new line (paragraphs, lists). Only the
                // round button sends, and it goes through the guarded submit path.
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                ),
            )
            val isStop = action.button == ComposerButton.Stop
            // T-08: with nothing typed and nothing generating, the round button shows a waveform. It is a placeholder for voice: it does
            // nothing but list "Voice (coming later)", asks for no permission and records nothing. Typing brings the Send arrow back.
            val showVoice = !isStop && input.isBlank()
            if (showVoice) {
                var voiceOpen by remember { mutableStateOf(false) }
                Box(Modifier.align(Alignment.Bottom).padding(bottom = 2.dp, start = 4.dp)) {
                    // A plain round surface, not the Send/Stop button: that one stays the only FilledIconButton here.
                    Box(
                        Modifier.size(48.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(colors.surfaceContainerHighest)
                            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Voice, coming later") { voiceOpen = true }
                            .semantics { contentDescription = "Voice (coming later)" },
                        contentAlignment = Alignment.Center,
                    ) {
                        CompositionLocalProvider(LocalContentColor provides colors.onSurfaceVariant) { WaveformIcon() }
                    }
                    DropdownMenu(expanded = voiceOpen, onDismissRequest = { voiceOpen = false }) {
                        DropdownMenuItem(text = { Text("Voice (coming later)") }, enabled = false, onClick = { })
                    }
                }
            } else {
                FilledIconButton(
                    onClick = if (isStop) onStop else onSend,
                    enabled = action.enabled,
                    modifier = Modifier.padding(bottom = 2.dp, start = 4.dp).size(48.dp).semantics {
                        contentDescription = if (isStop) "Stop generating" else "Send message"
                    },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isStop) colors.errorContainer else colors.primary,
                        contentColor = if (isStop) colors.onErrorContainer else colors.onPrimary,
                        disabledContainerColor = if (isStop) colors.errorContainer else colors.surfaceContainerHighest,
                        disabledContentColor = if (isStop) colors.onErrorContainer else colors.onSurfaceVariant,
                    ),
                ) {
                    if (isStop) {
                        Box(Modifier.size(14.dp).background(LocalContentColor.current, JarvisTokens.current.shapes.small))
                    } else {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                    }
                }
            }
        }
    }
    }
}

/** Five rounded bars, drawn by hand so no icon library is needed. Decoration only. */
@Composable
private fun WaveformIcon() {
    val color = LocalContentColor.current
    androidx.compose.foundation.Canvas(Modifier.size(24.dp)) {
        val heights = floatArrayOf(0.30f, 0.60f, 0.90f, 0.55f, 0.25f)
        val gap = size.width / 5f
        val stroke = 3.dp.toPx()
        heights.forEachIndexed { i, h ->
            val x = gap * (i + 0.5f)
            val half = size.height * h / 2f
            drawLine(color, androidx.compose.ui.geometry.Offset(x, size.height / 2f - half), androidx.compose.ui.geometry.Offset(x, size.height / 2f + half), strokeWidth = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}

/** Centres the screen's content and limits its width on tablets and landscape; on phones it fills the window as before. */
@Composable
private fun WidthLimited(modifier: Modifier, background: Color = Color.Unspecified, content: @Composable (Modifier) -> Unit) {
    val limit = rememberWidthClass().contentMaxWidth()
    val fill = if (background == Color.Unspecified) Modifier else Modifier.background(background)
    Box(modifier.fillMaxSize().then(fill), contentAlignment = Alignment.TopCenter) {
        content(if (limit != null) Modifier.widthIn(max = limit).fillMaxSize() else Modifier.fillMaxSize())
    }
}

/** Shown in an empty chat only while no provider is connected. It is a prompt, not an error, and has one action. */
@Composable
private fun SetupPrompt(onOpenProvider: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "JARVIS needs an AI provider to reply. Add an API key to get started.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onOpenProvider) { Text("Open AI providers") }
    }
}

@Composable
private fun WelcomeState(providerLabel: String?) {
    // Scrollable so that a short area (landscape, keyboard open, large fonts) scrolls instead of clipping.
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "JARVIS",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            if (providerLabel != null) "At your service. Type a message below."
            else "At your service. Type a message below. Your replies come from the provider selected in Settings.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp),
        )
        if (providerLabel != null) {
            Text(
                "Replying via $providerLabel",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        // The marble, resting under the words.
        if (dev.jarvis.assistant.ui.orb.LocalOrbVisible.current) JarvisOrb(OrbState.Idle, Modifier.padding(top = 28.dp))
    }
}

private fun senderOf(m: StoredMessage): Sender = if (m.role == ChatRole.USER) Sender.User else Sender.Assistant

/**
 * One border colour pair per speaker. Fill alone is only 1.1 to 1.4 times lighter than the background, so the 1 dp border
 * carries the edge (checked in ChatSurfaceContrastTest). The speakers also differ by side and by which corner is squared.
 */
@Composable
private fun bubbleShape(mine: Boolean): Shape {
    val base = JarvisTokens.current.shapes.medium
    val tail = CornerSize(4.dp)
    return if (mine) base.copy(bottomEnd = tail) else base.copy(topStart = tail)
}

@Composable
private fun Bubble(m: StoredMessage, gapDp: Int, onRetry: (() -> Unit)?, onRetryUnsent: (() -> Unit)?, reveal: ReplyReveal? = null, onEdit: ((String) -> Unit)? = null) {
    val mine = m.role == ChatRole.USER
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = gapDp.dp), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
        // The bubble holds only the message. Copy, Share and the model name sit below it, outside its border.
        Column(
            Modifier.widthIn(max = ResponsiveLayout.bubbleWidthDp(maxWidth.value).dp),
            horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
        ) {
            // While the orb is writing the answer the bubble fades in as the orb arrives; its size never changes.
            BubbleBody(
                mine = mine,
                text = m.text,
                interrupted = m.interrupted,
                modifier = if (reveal == null) Modifier else Modifier.graphicsLayer {
                    alpha = if (reveal.phase == RevealPhase.Fly) OrbChoreography.smooth(reveal.progress * 2f) else 1f
                },
                reveal = reveal,
            )
            // The row below a reply stays out of sight and out of reach until the letters are all written.
            Box(Modifier.graphicsLayer { alpha = if (reveal == null) 1f else 0f }.then(if (reveal == null) Modifier else Modifier.clearAndSetSemantics { })) {
                MessageMeta(
                    text = m.text,
                    timeMillis = m.timeMillis,
                    modelLine = if (mine) null else m.provider?.let { it + (m.model?.let { model -> " · $model" } ?: "") },
                    onRetry = onRetry,
                    onRetryUnsent = onRetryUnsent,
                    onEdit = onEdit,
                )
                if (reveal != null) Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { } })
            }
        }
    }
}

/** The line under the waiting orb: what JARVIS is doing ("Thinking..." or a status note). The answer itself is never shown here. */
@Composable
private fun LiveBubble(note: String?, gapDp: Int) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = gapDp.dp), contentAlignment = Alignment.CenterStart) {
        val cap = Modifier.widthIn(max = ResponsiveLayout.bubbleWidthDp(maxWidth.value).dp)
        val chat = JarvisChat.colors
        Surface(
            shape = bubbleShape(mine = false),
            color = chat.assistantFill,
            contentColor = chat.onAssistant,
            border = BorderStroke(1.dp, chat.assistantBorder),
            modifier = cap,
        ) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(note ?: "Thinking...", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f, fill = false))
                // The words already say what is happening, so with animations turned off the dots are simply left out.
                if (!rememberReducedMotion()) ThinkingDots()
            }
        }
    }
}

/** Three dots that pulse one after another. Driven by frame time, drawn in a layer so it does not recompose. */
@Composable
private fun ThinkingDots() {
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        while (true) withFrameNanos { nanos -> phase = ((nanos / 1_000_000L) % DOT_CYCLE_MS).toFloat() / DOT_CYCLE_MS }
    }
    val color = MaterialTheme.colorScheme.primary
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.clearAndSetSemantics { }) {
        repeat(3) { i ->
            Box(
                Modifier
                    .size(7.dp)
                    .graphicsLayer {
                        val x = ((phase - i * 0.18f) % 1f + 1f) % 1f
                        alpha = 0.3f + 0.7f * (0.5f - 0.5f * cos(2f * PI.toFloat() * x))
                    }
                    .background(color, CircleShape),
            )
        }
    }
}

private const val DOT_CYCLE_MS = 1200L

@Composable
private fun BubbleBody(mine: Boolean, text: String, interrupted: Boolean, modifier: Modifier = Modifier, reveal: ReplyReveal? = null) {
    val colors = MaterialTheme.colorScheme
    val chat = JarvisChat.colors
    Surface(
        shape = bubbleShape(mine),
        color = if (mine) chat.userFill else chat.assistantFill,
        contentColor = if (mine) chat.onUser else chat.onAssistant,
        border = BorderStroke(1.dp, if (mine) chat.userBorder else chat.assistantBorder),
        modifier = modifier,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            // The user's own text is shown exactly as typed; only the assistant's reply is rendered as Markdown.
            SelectionContainer {
                if (mine) Text(text, style = MaterialTheme.typography.bodyLarge) else MarkdownText(text, streaming = false, reveal = reveal)
            }
            if (interrupted) {
                Text(
                    "Response interrupted",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.error,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

/**
 * Under a finished message, outside the bubble: icon-only Copy and Share, and a three-dot menu holding the model name
 * (assistant messages only), the date and time, and Retry (the newest assistant reply only). Copy and Share use the
 * message's plain text exactly as stored. No permission is needed.
 */
@Composable
private fun MessageMeta(text: String, timeMillis: Long, modelLine: String?, onRetry: (() -> Unit)?, onRetryUnsent: (() -> Unit)?, onEdit: ((String) -> Unit)? = null) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var copied by remember(text) { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    if (editing && onEdit != null) {
        EditMessageDialog(text = text, onSend = { editing = false; onEdit(it) }, onDismiss = { editing = false })
    }
    // Flat icons under the message: no glass bubble around Copy, Share or the three dots.
    androidx.compose.runtime.CompositionLocalProvider(dev.jarvis.assistant.ui.glass.LocalInsideGlass provides true) {
    Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        if (text.isNotBlank()) {
            IconButton(onClick = { clipboard.setText(AnnotatedString(text)); copied = true }, modifier = Modifier.size(48.dp)) {
                Icon(
                    if (copied) Icons.Filled.Check else CopyIcon,
                    contentDescription = if (copied) "Copied" else "Copy message",
                    tint = tint,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                try { context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { }
            }, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Filled.Share, contentDescription = "Share message", tint = tint, modifier = Modifier.size(18.dp))
            }
        }
        if (onRetryUnsent != null) {
            // The newest message has no answer (no internet, no provider, a provider error, the app closed...). This stays,
            // even after the error banner is dismissed, until another message is sent.
            TextButton(onClick = onRetryUnsent, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("No reply yet. Retry", color = MaterialTheme.colorScheme.error)
            }
        }
        Box {
            IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Filled.MoreVert, contentDescription = "More about this message", tint = tint, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                // Plain information lines first (not buttons), then the one action.
                val time = remember(timeMillis, menuOpen) {
                    MessageTime.label(timeMillis, System.currentTimeMillis(), java.time.ZoneId.systemDefault(), java.util.Locale.getDefault())
                }
                Text(time, style = MaterialTheme.typography.bodyMedium, color = tint, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                if (modelLine != null) {
                    Text(modelLine, style = MaterialTheme.typography.bodyMedium, color = tint, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                }
                if (onRetry != null) {
                    DropdownMenuItem(text = { Text("Retry") }, onClick = { menuOpen = false; onRetry() })
                }
                if (onEdit != null) {
                    DropdownMenuItem(text = { Text("Edit") }, onClick = { menuOpen = false; editing = true })
                }
            }
        }
    }
    }
}

/** Edit your newest message. Sending replaces that message and JARVIS's answer to it. Cancel, tapping outside and Back change nothing. */
@Composable
private fun EditMessageDialog(text: String, onSend: (String) -> Unit, onDismiss: () -> Unit) {
    var draft by remember(text) { mutableStateOf(text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit message") },
        text = {
            Column {
                TextField(value = draft, onValueChange = { draft = it }, modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 8)
                Text(
                    "Sending replaces this message and JARVIS's reply to it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSend(draft) }, enabled = draft.isNotBlank()) { Text("Send") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Two overlapping sheets (the usual "copy" icon), drawn here because the extended icon set is not a dependency. */
private val CopyIcon: ImageVector = ImageVector.Builder("Copy", 24.dp, 24.dp, 24f, 24f).apply {
    addPath(
        pathData = PathParser().parsePathString(
            "M16,1L4,1c-1.1,0 -2,0.9 -2,2v14h2L4,3h12L16,1zM19,5L8,5c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h11c1.1,0 2,-0.9 2,-2L21,7c0,-1.1 -0.9,-2 -2,-2zM19,21L8,21L8,7h11v14z",
        ).toNodes(),
        fill = SolidColor(Color.Black),
    )
}.build()

@Composable
private fun ProblemBanner(
    problem: ChatProblem,
    canRetry: Boolean,
    onRetry: () -> Unit,
    onOpenProvider: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    // primary text on errorContainer is only 3.4:1 in Dark, so every control here uses onErrorContainer (7.2:1 and up).
    JarvisCard(
        Modifier.padding(horizontal = 12.dp),
        size = CardSize.Compact,
        containerColor = colors.errorContainer,
        border = BorderStroke(1.dp, colors.error),
    ) {
        Text(
            problem.message,
            color = colors.onErrorContainer,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (problem.details != null) {
            Text(problem.details, style = MaterialTheme.typography.bodySmall, color = colors.onErrorContainer)
        }
        ActionRow {
            if (canRetry) {
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.onErrorContainer, contentColor = colors.errorContainer),
                ) { Text("Retry") }
            }
            if (problem.needsSetup) {
                OutlinedButton(
                    onClick = onOpenProvider,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onErrorContainer),
                    border = BorderStroke(1.dp, colors.onErrorContainer),
                ) { Text("Open AI providers") }
            }
            TextButton(onClick = onDismiss, colors = ButtonDefaults.textButtonColors(contentColor = colors.onErrorContainer)) { Text("Dismiss") }
        }
    }
}

@Composable
fun HistoryScreen(
    vm: ChatViewModel,
    onOpened: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ui by vm.state.collectAsStateWithLifecycle()
    // Nothing is known until storage has answered, so say nothing instead of flashing "No saved chats yet".
    if (!ui.loaded) {
        LoadingState(modifier)
        return
    }
    if (ui.history.isEmpty()) {
        Box(modifier.fillMaxSize().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
            EmptyState("No saved chats yet. Your conversations will appear here.", textAlign = TextAlign.Center)
        }
        return
    }
    val zone = ZoneId.systemDefault()
    val locale = Locale.getDefault()
    val now = remember(ui.history) { System.currentTimeMillis() }
    val groups = remember(ui.history, now) { HistoryGrouping.group(ui.history, { it.updatedAt }, now, zone) }
    var pendingDelete by remember { mutableStateOf<ConversationSummary?>(null) }

    WidthLimited(modifier) { columnModifier ->
        LazyColumn(
            columnModifier,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (g in groups) {
                item(key = "header-${g.bucket.name}") { SectionHeader(g.bucket.title, Modifier.padding(top = 8.dp)) }
                items(g.items, key = { it.id }) { c ->
                    HistoryRow(
                        title = c.title,
                        whenText = HistoryGrouping.whenLabel(c.updatedAt, now, zone, locale),
                        countText = ConversationLayout.messageCountLabel(c.messageCount),
                        isOpen = c.id == ui.conversation.id,
                        onOpen = { vm.open(c.id); onOpened() },
                        onDelete = { pendingDelete = c },
                    )
                }
            }
        }
    }

    pendingDelete?.let { c ->
        // The runner refuses to delete the chat that is being answered; say so instead of failing silently.
        val blocked = ui.generating && c.id == ui.conversation.id
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete this chat?") },
            text = {
                Text(
                    if (blocked) "JARVIS is still answering in this chat. Wait for the reply to finish, then delete it."
                    else "\"${c.title}\" and its ${ConversationLayout.messageCountLabel(c.messageCount)} will be permanently deleted. This cannot be undone.",
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !blocked,
                    onClick = { vm.delete(c.id); pendingDelete = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } },
        )
    }
}

/** One saved chat. The whole row opens it; the delete button is a separate 48 dp target that only asks for confirmation. */
@Composable
private fun HistoryRow(title: String, whenText: String, countText: String, isOpen: Boolean, onOpen: () -> Unit, onDelete: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    JarvisCard(
        onClick = onOpen,
        size = CardSize.Compact,
        // "Open now" is also written out, so the marker never relies on the border colour alone.
        border = if (isOpen) BorderStroke(2.dp, colors.primary) else null,
    ) {
        Row(Modifier.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (isOpen) Text("Open now", style = MaterialTheme.typography.labelMedium, color = colors.primary)
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    "$whenText · $countText",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(48.dp).semantics { contentDescription = "Delete chat $title" },
            ) { Icon(Icons.Filled.Delete, contentDescription = null, tint = colors.onSurfaceVariant) }
        }
    }
}
