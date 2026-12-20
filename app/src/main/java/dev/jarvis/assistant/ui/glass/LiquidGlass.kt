package dev.jarvis.assistant.ui.glass

import android.graphics.ColorMatrix as AndroidColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * T-13 SPIKE (scratch branch, never merged): real "liquid glass" for the floating Chats / New chat / Settings pill.
 *
 *  1. The chat is recorded once per frame into a GraphicsLayer ([glassSource]).
 *  2. The pill draws that layer again, shifted so it lines up with what is behind the pill, into its own layer that carries a
 *     RenderEffect: blur -> (API 33+) lens refraction shader -> stronger colour. It is clipped to the pill shape.
 *  3. A bright rim and a faint tint are drawn on top.
 *  4. Touching any part of the pill lights an ambient glow under the finger and presses the glass in slightly.
 *
 * No dependency. API 33+ gets the full effect, API 31-32 get blur + saturation + rim (no refraction). Any failure falls back to
 * the plain tinted pill (the draw code is wrapped in try/catch). Performance is NOT measured.
 */

/** Holds the layer the chat is recorded into and where the chat sits on screen. */
class GlassSourceState {
    var layer: GraphicsLayer? = null
    var origin: Offset by mutableStateOf(Offset.Zero)
}

val LocalGlassSource = staticCompositionLocalOf<GlassSourceState?> { null }

/** Where and how strongly the finger is lighting the glass. */
class GlassGlow {
    var position: Offset by mutableStateOf(Offset.Zero)
    val level = Animatable(0f)
}

/** Mark the content that sits BEHIND glass. Glass must be a sibling of this content, never inside it. */
fun Modifier.glassSource(state: GlassSourceState): Modifier =
    this.onGloballyPositioned { state.origin = it.positionInRoot() }.drawWithContent {
        val layer = state.layer ?: return@drawWithContent drawContent()
        layer.record(this, layoutDirection, IntSize(size.width.roundToInt(), size.height.roundToInt())) {
            this@drawWithContent.drawContent()
        }
        drawLayer(layer)
    }

@Composable
fun rememberGlassSource(): GlassSourceState {
    val state = remember { GlassSourceState() }
    state.layer = rememberGraphicsLayer()
    return state
}

/** Presses the glass in a little and records where the finger is. Does not consume touches, so the buttons still work. */
@Composable
fun Modifier.glassTouch(glow: GlassGlow, pressScale: Float = 0.035f): Modifier {
    val scope = rememberCoroutineScope()
    return this
        .graphicsLayer {
            val s = 1f + pressScale * glow.level.value
            scaleX = s
            scaleY = s
        }
        .pointerInput(glow) {
            awaitEachGesture {
                val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                glow.position = first.position
                scope.launch { glow.level.animateTo(1f, tween(130)) }
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull() ?: break
                    if (event.changes.any { it.pressed }) glow.position = change.position else break
                }
                scope.launch { glow.level.animateTo(0f, tween(520)) }
            }
        }
}

private class EffectCache {
    var w = -1
    var h = -1
    var effect: androidx.compose.ui.graphics.RenderEffect? = null
}

private const val AGSL = """
uniform shader content;
uniform float2 size;
uniform float radius;
half4 main(float2 p) {
    float2 c = size * 0.5;
    float2 q = abs(p - c) - (c - float2(radius));
    float d = length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - radius;
    float rim = clamp(-d / (radius * 0.9), 0.0, 1.0);
    float bend = pow(1.0 - rim, 2.0);
    float2 dir = p - c;
    dir = dir / max(length(dir), 0.001);
    float2 src = p - dir * bend * radius * 0.7;
    src = clamp(src, float2(0.5), size - float2(0.5));
    return content.eval(src);
}
"""

private fun buildEffect(w: Float, h: Float, radius: Float, blurPx: Float): androidx.compose.ui.graphics.RenderEffect {
    var e = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
    if (Build.VERSION.SDK_INT >= 33) {
        val shader = RuntimeShader(AGSL)
        shader.setFloatUniform("size", w, h)
        shader.setFloatUniform("radius", radius)
        e = RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader, "content"), e)
    }
    val cm = AndroidColorMatrix().apply { setSaturation(1.5f) }
    e = RenderEffect.createChainEffect(RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(cm)), e)
    return e.asComposeRenderEffect()
}

/** Draws liquid glass over [state]'s content, with the touch glow from [glow]. [corner] null means a fully rounded pill. */
@Composable
fun Modifier.liquidGlass(state: GlassSourceState, glow: GlassGlow, corner: androidx.compose.ui.unit.Dp? = null): Modifier {
    val glassLayer = rememberGraphicsLayer()
    val cache = remember { EffectCache() }
    var position by remember { mutableStateOf(Offset.Zero) }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val accent = MaterialTheme.colorScheme.primary
    return this
        .onGloballyPositioned { position = it.positionInRoot() }
        .drawBehind {
            val w = size.width.roundToInt()
            val h = size.height.roundToInt()
            if (w <= 0 || h <= 0) return@drawBehind
            val maxRadius = min(size.width, size.height) / 2f
            val radius = if (corner == null) maxRadius else min(corner.toPx(), maxRadius)
            val pill = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(radius))) }
            val source = state.layer
            var glassDrawn = false
            if (source != null) {
                try {
                    if (cache.effect == null || cache.w != w || cache.h != h) {
                        cache.effect = buildEffect(size.width, size.height, radius, 10.dp.toPx())
                        cache.w = w
                        cache.h = h
                    }
                    glassLayer.renderEffect = cache.effect
                    val dx = position.x - state.origin.x
                    val dy = position.y - state.origin.y
                    glassLayer.record(this, layoutDirection, IntSize(w, h)) {
                        clipPath(pill) { translate(-dx, -dy) { drawLayer(source) } }
                    }
                    drawLayer(glassLayer)
                    glassDrawn = true
                } catch (_: Throwable) {
                    glassDrawn = false
                }
            }
            // Tint: a light veil so the glass reads against any chat, a stronger one if the real effect could not be drawn.
            val veil = if (dark) Color.White.copy(alpha = if (glassDrawn) 0.10f else 0.14f) else Color.White.copy(alpha = if (glassDrawn) 0.30f else 0.55f)
            drawPath(pill, veil)
            // Ambient glow under the finger.
            val lv = glow.level.value
            if (lv > 0.01f) {
                val centre = glow.position
                val tint = lerp(Color.White, accent, 0.25f)
                clipPath(pill) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(tint.copy(alpha = 0.62f * lv), tint.copy(alpha = 0.20f * lv), Color.Transparent),
                            center = centre,
                            radius = 76.dp.toPx(),
                        ),
                        radius = 76.dp.toPx(),
                        center = centre,
                    )
                }
            }
            // Rim: bright at the top-left, soft along the bottom, like light catching a glass edge.
            drawPath(
                path = pill,
                brush = Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = 0.70f), Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.30f)),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                ),
                style = Stroke(width = 1.2.dp.toPx()),
            )
        }
}

/**
 * Glass for any button, card or chip: touch glow + press-in + the glass itself, all in one. Without a [LocalGlassSource] (for
 * example in a preview) it does nothing. [corner] must match the shape of the element; null means fully rounded.
 */
@Composable
fun Modifier.glassInteractive(corner: androidx.compose.ui.unit.Dp? = null, pressScale: Float = 0.035f): Modifier {
    val source = LocalGlassSource.current ?: return this
    val glow = remember { GlassGlow() }
    return this.glassTouch(glow, pressScale).liquidGlass(source, glow, corner)
}

/** The faint colour behind every screen that the glass blurs and bends. Stays dark so the black theme stays black. */
@Composable
fun Modifier.ambientBackdrop(): Modifier {
    val scheme = MaterialTheme.colorScheme
    val bg = scheme.background
    val a = scheme.primary
    val b = scheme.tertiary
    return this.drawBehind {
        drawRect(bg)
        drawRect(
            Brush.radialGradient(listOf(a.copy(alpha = 0.22f), Color.Transparent), center = Offset(size.width * 0.9f, size.height * 0.05f), radius = size.width * 0.9f),
        )
        drawRect(
            Brush.radialGradient(listOf(b.copy(alpha = 0.16f), Color.Transparent), center = Offset(size.width * 0.05f, size.height * 0.95f), radius = size.width * 0.9f),
        )
    }
}
