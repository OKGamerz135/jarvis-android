package dev.jarvis.assistant.ui.chat

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.jarvis.assistant.ui.orb.JarvisOrb
import dev.jarvis.assistant.ui.orb.OrbChoreography
import dev.jarvis.assistant.ui.orb.OrbModel
import dev.jarvis.assistant.ui.orb.OrbState

/**
 * Draws the orb for the answer sequence over the chat area. It is placed twice: once behind the list ([front] = false; the
 * waiting orb in the middle, which bubbles may cover) and once in front of it ([front] = true; the orb while it flies, the
 * dot the letters come out of, and the orb flying back, which must be seen on top of the words).
 */
@Composable
fun ReplyRevealOverlay(reveal: ReplyReveal, front: Boolean, modifier: Modifier = Modifier) {
    var origin by remember { mutableStateOf(Offset.Zero) }
    BoxWithConstraints(modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        val density = LocalDensity.current
        val bigPx = with(density) { OrbModel.BEHIND_DP.dp.toPx() }
        val dotBoxPx = with(density) { OrbModel.COMPACT_DP.dp.toPx() }
        val dotVisiblePx = with(density) { OrbModel.DOT_DP.dp.toPx() }
        val center = Offset(constraints.maxWidth / 2f, constraints.maxHeight / 2f)
        val endScale = OrbChoreography.dotScale(OrbModel.BEHIND_DP.toFloat(), OrbModel.DOT_DP.toFloat())

        // The insertion point in this box's own coordinates; the dot sits just after the last letter. Null until the answer is laid out.
        val caret = reveal.caret
        val dotTarget = caret?.let { Offset(it.x - origin.x + dotVisiblePx / 2f + 1f, it.y - origin.y) }

        // The dot jumps to the next line: it shrinks where it is, then regrows on the new line.
        val phase = reveal.phase
        var lineY by remember { mutableFloatStateOf(Float.NaN) }
        val tele = remember { Animatable(1f) }
        LaunchedEffect(dotTarget?.y, phase) {
            val t = dotTarget
            if (t == null || phase != RevealPhase.Type) {
                lineY = t?.y ?: Float.NaN
                tele.snapTo(1f)
                return@LaunchedEffect
            }
            if (lineY.isNaN() || kotlin.math.abs(lineY - t.y) < 2f) {
                lineY = t.y
                return@LaunchedEffect
            }
            tele.animateTo(0f, tween(OrbChoreography.TELEPORT_HALF_MS))
            lineY = t.y
            tele.animateTo(1f, tween(OrbChoreography.TELEPORT_HALF_MS))
        }
        // While a jump is under way the dot stays exactly where it was (it only shrinks), then it regrows on the new line.
        var lastDot by remember { mutableStateOf<Offset?>(null) }
        val sameLine = dotTarget == null || lineY.isNaN() || kotlin.math.abs(lineY - dotTarget.y) < 2f
        val dotCenter: Offset? = if (sameLine) dotTarget else (lastDot ?: dotTarget)
        SideEffect { if (sameLine) lastDot = dotTarget }

        val bigState = when (phase) {
            RevealPhase.Hold -> OrbState.Thinking
            RevealPhase.Fly -> OrbState.Thinking
            RevealPhase.Type -> OrbState.Responding
            RevealPhase.Return -> OrbState.Idle
        }
        val showBig = if (front) phase != RevealPhase.Hold else phase == RevealPhase.Hold
        if (showBig) {
            JarvisOrb(
                bigState,
                Modifier.graphicsLayer {
                    transformOrigin = TransformOrigin.Center
                    val k = reveal.progress
                    val p = reveal.phase
                    val dot = dotCenter ?: center
                    var pos = center
                    var s = 1f
                    var sq = 0f
                    var a = OrbModel.BEHIND_ALPHA
                    when (p) {
                        RevealPhase.Hold -> Unit
                        RevealPhase.Fly -> {
                            val e = OrbChoreography.smooth(k)
                            pos = Offset(OrbChoreography.lerp(center.x, dot.x, e), OrbChoreography.lerp(center.y, dot.y, e))
                            s = OrbChoreography.flightScale(k, endScale)
                            sq = OrbChoreography.squeeze(k)
                            a = OrbChoreography.bigAlphaOut(k)
                        }
                        RevealPhase.Type -> a = 0f
                        RevealPhase.Return -> {
                            val e = OrbChoreography.smooth(k)
                            pos = Offset(OrbChoreography.lerp(dot.x, center.x, e), OrbChoreography.lerp(dot.y, center.y, e))
                            s = OrbChoreography.flightScale(1f - k, endScale)
                            sq = OrbChoreography.squeeze(k)
                            a = OrbChoreography.bigAlphaBack(k) * OrbModel.BEHIND_ALPHA
                        }
                    }
                    translationX = pos.x - bigPx / 2f
                    translationY = pos.y - bigPx / 2f
                    // Narrower across the path and longer along it while moving.
                    scaleX = s * (1f - 0.30f * sq)
                    scaleY = s * (1f + 0.12f * sq)
                    alpha = a
                },
                size = OrbModel.BEHIND_DP.dp,
            )
        }
        if (front && phase != RevealPhase.Hold) {
            Box(Modifier.fillMaxSize()) {
                JarvisOrb(
                    OrbState.Responding,
                    Modifier.graphicsLayer {
                        val k = reveal.progress
                        val p = reveal.phase
                        val dot = dotCenter ?: center
                        val at = when (p) {
                            RevealPhase.Fly -> OrbChoreography.dotAlphaOut(k)
                            RevealPhase.Type -> 1f
                            RevealPhase.Return -> OrbChoreography.dotAlphaBack(k)
                            RevealPhase.Hold -> 0f
                        }
                        // On the way back the dot travels with the big orb.
                        val pos = if (p == RevealPhase.Return) {
                            val e = OrbChoreography.smooth(k)
                            Offset(OrbChoreography.lerp(dot.x, center.x, e), OrbChoreography.lerp(dot.y, center.y, e))
                        } else if (p == RevealPhase.Fly) {
                            val e = OrbChoreography.smooth(k)
                            Offset(OrbChoreography.lerp(center.x, dot.x, e), OrbChoreography.lerp(center.y, dot.y, e))
                        } else dot
                        translationX = pos.x - dotBoxPx / 2f
                        translationY = pos.y - dotBoxPx / 2f
                        transformOrigin = TransformOrigin.Center
                        val jump = if (p == RevealPhase.Type) tele.value else 1f
                        scaleX = jump
                        scaleY = jump
                        alpha = at
                    },
                    size = OrbModel.COMPACT_DP.dp,
                    compact = true,
                )
            }
        }
    }
}
