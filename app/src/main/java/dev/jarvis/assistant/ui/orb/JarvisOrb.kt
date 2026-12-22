package dev.jarvis.assistant.ui.orb

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import dev.jarvis.assistant.settings.OrbLook
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.jarvis.assistant.ui.theme.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.sin

/**
 * The JARVIS orb: a glowing glass ball with light ribbons that swirl inside it. Drawn with plain canvas gradients, so it
 * works on every supported Android version and needs no image. Everything between states is animated; with the phone's
 * animations turned off it is drawn still. The colour comes from the theme unless one is given.
 *
 * [compact] draws the small solid ball used beside a reply while the words are written.
 */
@Composable
fun JarvisOrb(
    state: OrbState,
    modifier: Modifier = Modifier,
    size: Dp = OrbModel.MARBLE_DP.dp,
    compact: Boolean = false,
    color: Color = if (state == OrbState.Error) MaterialTheme.colorScheme.error else (LocalOrbColor.current ?: MaterialTheme.colorScheme.primary),
) {
    val reduced = rememberReducedMotion()
    val spin by animateFloatAsState(OrbModel.speed(state), tween(600), label = "orbSpeed")
    val glowAnim by animateFloatAsState(OrbModel.glow(state), tween(500), label = "orbGlow")
    val pulse by animateFloatAsState(OrbModel.pulse(state), tween(500), label = "orbPulse")
    val tintAnim by animateColorAsState(color, tween(500), label = "orbColour")
    // On a light screen the glow has nothing dark to shine against and looks hazy, so the colour is made deeper and the glow weaker.
    val lightScreen = MaterialTheme.colorScheme.background.luminance() > 0.5f
    // The person's own Darkness and Glow levels (Appearance) replace those automatic amounts once they have moved a slider.
    val look = LocalOrbLook.current
    val tint = lerp(tintAnim, Color.Black, OrbLook.darkenAmount(look.darkness, lightScreen))
    val glow = glowAnim * OrbLook.glowScale(look.glow, lightScreen)
    var phase by remember { mutableFloatStateOf(0f) }
    var breath by remember { mutableFloatStateOf(0f) }
    var clock by remember { mutableFloatStateOf(0f) }
    val rate by animateFloatAsState(OrbModel.timeRate(state), tween(600), label = "orbRate")
    val energy by animateFloatAsState(OrbModel.energy(state), tween(500), label = "orbEnergy")
    // Android 13+ draws the liquid-glass shader. Anywhere else (or if the phone refuses it) the canvas version below is used.
    val shader = remember { if (Build.VERSION.SDK_INT >= 33) OrbShader.create() else null }
    LaunchedEffect(reduced) {
        if (!reduced) {
            var last = 0L
            while (true) {
                androidx.compose.runtime.withFrameNanos { now ->
                    if (last != 0L) {
                        val dt = (now - last) / 1_000_000_000f
                        phase = (phase + dt * spin) % 1f
                        breath = (breath + dt * 0.6f) % 1f
                        clock = (clock + dt * rate) % 2000f
                    }
                    last = now
                }
            }
        }
    }
    Canvas(modifier.size(size).semantics { contentDescription = OrbModel.description(state) }) {
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val full = this.size.minDimension / 2f
        if (!compact && shader != null && Build.VERSION.SDK_INT >= 33) {
            drawRect(OrbShader.brush(shader, this.size.width, this.size.height, clock, tint, glow, energy))
            return@Canvas
        }
        val breathe = 1f + pulse * sin(breath * 2f * PI.toFloat())
        if (compact) {
            val r = full * 0.5f * breathe
            drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = 0.55f * glow), Color.Transparent), c, full), full, c)
            drawCircle(Color.White.copy(alpha = 0.95f), r, c)
            return@Canvas
        }
        val r = full * 0.62f * breathe
        // halo
        drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = 0.5f * glow), tint.copy(alpha = 0.16f * glow), Color.Transparent), c, full), full, c)
        // glass body: dark in the middle, lit towards the edge
        drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.55f), tint.copy(alpha = 0.18f + 0.2f * glow)), c, r), r, c)
        val circle = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c.x - r, c.y - r, c.x + r, c.y + r)) }
        // light ribbons swirling inside the ball
        clipPath(circle) {
            for (i in 0 until 3) {
                rotate(degrees = (phase * 360f * (0.7f + 0.35f * i)) + i * 120f, pivot = c) {
                    val bend = sin((phase * 2f * PI.toFloat() * (1 + i)) + i) * r * 0.35f
                    val p = Path().apply {
                        moveTo(c.x - r, c.y + bend * 0.4f)
                        cubicTo(c.x - r * 0.4f, c.y - r * 0.7f + bend, c.x + r * 0.2f, c.y + r * 0.8f - bend, c.x + r, c.y - bend * 0.3f)
                    }
                    drawPath(
                        p,
                        Brush.linearGradient(
                            listOf(Color.Transparent, tint.copy(alpha = 0.55f * glow), Color.White.copy(alpha = 0.8f * glow), Color.Transparent),
                            Offset(c.x - r, c.y), Offset(c.x + r, c.y),
                        ),
                        style = Stroke(width = r * (0.09f - 0.02f * i), cap = StrokeCap.Round),
                    )
                }
            }
        }
        // bright rim that travels around the edge
        rotate(degrees = phase * 360f, pivot = c) {
            drawCircle(
                Brush.sweepGradient(
                    listOf(Color.Transparent, tint.copy(alpha = 0.9f), Color.White.copy(alpha = 0.95f), tint.copy(alpha = 0.9f), Color.Transparent, Color.Transparent),
                    c,
                ),
                r, c, style = Stroke(width = r * 0.09f, cap = StrokeCap.Round),
            )
        }
        drawCircle(tint.copy(alpha = 0.35f), r, c, style = Stroke(width = r * 0.025f))
    }
}
