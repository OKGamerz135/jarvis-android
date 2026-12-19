package dev.jarvis.assistant.ui.chat

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import dev.jarvis.assistant.ai.ChatRole
import dev.jarvis.assistant.chat.StoredMessage
import dev.jarvis.assistant.ui.orb.OrbChoreography
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Where the answer sequence is. Hold also covers "still waiting for the answer". */
enum class RevealPhase { Hold, Fly, Type, Return }

/**
 * The state of one question-and-answer sequence on the chat screen: the thinking orb waits, flies to the answer, the letters
 * come out of it, and it returns. Only the newest answer of a question sent while the screen is open is ever revealed this
 * way; everything else (old chats, other screens, reduced motion) is shown at once. Timing and geometry are in
 * OrbChoreography (tested); this class only holds the state the screen reads.
 */
@Stable
class ReplyReveal {
    /** True from the moment a question is sent until the orb is back in its resting place. */
    var active by mutableStateOf(false)
    var phase by mutableStateOf(RevealPhase.Hold)

    /** 0..1 while flying out (Fly) and flying back (Return). */
    var progress by mutableFloatStateOf(0f)

    /** How many characters of the answer are visible (see OrbChoreography.countChars). */
    var chars by mutableIntStateOf(0)

    /** The insertion point after the last visible letter, in window coordinates: left edge and vertical centre. */
    var caret by mutableStateOf<Offset?>(null)

    var conversationId: String? = null
    var baselineId: String? = null
    var sentAtMs: Long = 0L

    fun begin(conversation: String, baseline: String?, nowMs: Long) {
        conversationId = conversation
        baselineId = baseline
        sentAtMs = nowMs
        phase = RevealPhase.Hold
        progress = 0f
        chars = 0
        caret = null
        active = true
    }

    fun end() {
        active = false
        phase = RevealPhase.Hold
        progress = 0f
        chars = 0
        caret = null
        conversationId = null
        baselineId = null
    }

    /** The answer this sequence is about: the newest message, if it is a finished answer that was not there when the question was sent. */
    fun target(messages: List<StoredMessage>): StoredMessage? =
        messages.lastOrNull()?.takeIf { it.role == ChatRole.ASSISTANT && it.id != baselineId && !it.interrupted }

    /** The id of the answer to keep out of the list while the orb is still waiting; null otherwise. */
    fun hiddenId(messages: List<StoredMessage>, generating: Boolean): String? =
        if (active && phase == RevealPhase.Hold && !generating) target(messages)?.id else null
}

/**
 * Runs the sequence. [holdOn] is false with reduced motion, so nothing is held back or animated then.
 * A new question replaces a running sequence; the older answer then simply shows in full.
 */
@Composable
fun ReplyRevealEffect(reveal: ReplyReveal, conversationId: String, messages: List<StoredMessage>, generating: Boolean, holdOn: Boolean) {
    val lastId = messages.lastOrNull()?.id
    LaunchedEffect(generating, conversationId) {
        if (generating && holdOn) {
            reveal.begin(conversationId, messages.lastOrNull { it.role != ChatRole.USER }?.id, SystemClock.elapsedRealtime())
        } else if (reveal.active && reveal.conversationId != conversationId) {
            reveal.end()
        }
    }
    LaunchedEffect(generating, conversationId, lastId, reveal.active) {
        if (generating || !reveal.active || reveal.conversationId != conversationId) return@LaunchedEffect
        val target = reveal.target(messages)
        if (target == null) {
            // Failed or stopped without an answer (the red orb and the error are shown); give a late answer a moment to arrive.
            delay(OrbChoreography.ARRIVAL_GRACE_MS)
            reveal.end()
            return@LaunchedEffect
        }
        val total = OrbChoreography.countChars(Markdown.parse(target.text, false))
        delay(OrbChoreography.holdRemainingMs(reveal.sentAtMs, SystemClock.elapsedRealtime()))
        if (!OrbChoreography.animates(total)) {
            reveal.end()
            return@LaunchedEffect
        }
        reveal.chars = 0
        reveal.progress = 0f
        reveal.phase = RevealPhase.Fly
        // The answer's box is laid out by now or a frame later; the orb flies to where its first line starts.
        withTimeoutOrNull(600L) { snapshotFlow { reveal.caret }.first { it != null } }
        Animatable(0f).animateTo(1f, tween(OrbChoreography.FLY_MS.toInt(), easing = FastOutSlowInEasing)) { reveal.progress = value }
        reveal.phase = RevealPhase.Type
        Animatable(0f).animateTo(total.toFloat(), tween(OrbChoreography.typeDurationMs(total).toInt(), easing = LinearEasing)) { reveal.chars = value.toInt() }
        reveal.chars = total
        reveal.progress = 0f
        reveal.phase = RevealPhase.Return
        Animatable(0f).animateTo(1f, tween(OrbChoreography.RETURN_MS.toInt(), easing = FastOutSlowInEasing)) { reveal.progress = value }
        reveal.end()
    }
}
