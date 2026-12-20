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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Shape
import androidx.compose.runtime.CompositionLocalProvider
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
    /** The window the glass lives in. Dialogs and menus are other windows and must not use this layer. */
    var window: android.view.View? = null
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
fun Modifier.glassSource(state: GlassSourceState, visible: Boolean = false): Modifier =
    this.onGloballyPositioned { state.origin = it.positionInRoot() }.drawWithContent {
        val layer = state.layer ?: return@drawWithContent drawContent()
        layer.record(this, layoutDirection, IntSize(size.width.roundToInt(), size.height.roundToInt())) {
            this@drawWithContent.drawContent()
        }
        if (visible) drawLayer(layer)
    }

@Composable
fun rememberGlassSource(): GlassSourceState {
    val state = remember { GlassSourceState() }
    state.window = androidx.compose.ui.platform.LocalView.current.rootView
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
    float rim = clamp(-d / (radius * 1.1), 0.0, 1.0);
    float bend = pow(1.0 - rim, 2.2);
    float2 dir = p - c;
    dir = dir / max(length(dir), 0.001);
    float2 src = p - dir * bend * radius * 1.1;
    float2 lo = float2(0.5);
    float2 hi = size - float2(0.5);
    half4 g = content.eval(clamp(src, lo, hi));
    half4 r = content.eval(clamp(src + dir * bend * 3.0, lo, hi));
    half4 b = content.eval(clamp(src - dir * bend * 3.0, lo, hi));
    half3 col = half3(r.r, g.g, b.b) + half3(pow(1.0 - rim, 3.0) * 0.22);
    return half4(col, g.a);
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
    val cm = AndroidColorMatrix().apply { setSaturation(1.8f) }
    e = RenderEffect.createChainEffect(RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(cm)), e)
    return e.asComposeRenderEffect()
}

/** Draws liquid glass over [state]'s content, with the touch glow from [glow]. [corner] null means a fully rounded pill. */
@Composable
fun Modifier.liquidGlass(state: GlassSourceState, glow: GlassGlow, shape: Shape = CircleShape): Modifier {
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
            val radius = if (shape is CornerBasedShape) min(shape.topStart.toPx(size, this), maxRadius) else maxRadius
            val pill = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(radius))) }
            val source = state.layer
            var glassDrawn = false
            if (source != null) {
                try {
                    if (cache.effect == null || cache.w != w || cache.h != h) {
                        cache.effect = buildEffect(size.width, size.height, radius, 5.dp.toPx())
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
            // Tint: only a very light veil, so the colour behind the glass shows through.
            val veil = if (dark) Color.White.copy(alpha = if (glassDrawn) 0.05f else 0.12f) else Color.White.copy(alpha = if (glassDrawn) 0.22f else 0.5f)
            drawPath(pill, veil)
            // Ambient glow under the finger.
            val lv = glow.level.value
            if (lv > 0.01f) {
                val centre = glow.position
                val tint = lerp(Color.White, accent, 0.25f)
                clipPath(pill) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(tint.copy(alpha = 0.70f * lv), tint.copy(alpha = 0.24f * lv), Color.Transparent),
                            center = centre,
                            radius = 84.dp.toPx(),
                        ),
                        radius = 84.dp.toPx(),
                        center = centre,
                    )
                }
            }
            // Specular band along the top inside edge, like light on the curve of the glass.
            clipPath(pill) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.30f), Color.Transparent),
                        startY = 0f,
                        endY = min(size.height * 0.45f, 26.dp.toPx()),
                    ),
                )
            }
            // Rim: bright at the top-left and again at the bottom-right, faint in between (as in the reference).
            drawPath(
                path = pill,
                brush = Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.70f)),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                ),
                style = Stroke(width = 1.6.dp.toPx()),
            )
        }
}

/**
 * Glass for any button, card or chip: touch glow + press-in + the glass itself, all in one. Without a [LocalGlassSource] (for
 * example in a preview) it does nothing. [shape] must match the shape of the element.
 */
@Composable
fun Modifier.glassInteractive(shape: Shape = CircleShape, pressScale: Float = 0.035f): Modifier {
    val source = LocalGlassSource.current ?: return this
    if (androidx.compose.ui.platform.LocalView.current.rootView !== source.window) return this
    val glow = remember { GlassGlow() }
    return this.glassTouch(glow, pressScale).liquidGlass(source, glow, shape)
}

/** True inside a glass element, so buttons inside it do not add a second layer of glass. */
val LocalInsideGlass = staticCompositionLocalOf { false }

/**
 * The colour field the glass blurs and bends. It is recorded for the glass only and never drawn on screen, so black screens
 * stay black and the colour shows only through glass elements. Blobs are spread across the screen so neighbouring glass
 * elements show different parts of it.
 */
@Composable
fun Modifier.ambientBackdrop(): Modifier {
    val scheme = MaterialTheme.colorScheme
    val colors = listOf(scheme.primary, scheme.tertiary, scheme.secondary)
    val base = lerp(scheme.background, scheme.primary, 0.10f)
    val blobs = listOf(
        Triple(0.88f, 0.06f, 0), Triple(0.15f, 0.12f, 1), Triple(0.55f, 0.22f, 2), Triple(0.90f, 0.40f, 1),
        Triple(0.10f, 0.45f, 0), Triple(0.50f, 0.52f, 1), Triple(0.85f, 0.68f, 2), Triple(0.20f, 0.74f, 2),
        Triple(0.60f, 0.86f, 0), Triple(0.05f, 0.96f, 1), Triple(0.95f, 0.95f, 1), Triple(0.35f, 0.33f, 0),
    )
    return this.drawBehind {
        drawRect(base)
        val r = size.width * 0.55f
        blobs.forEach { (fx, fy, ci) ->
            val centre = Offset(size.width * fx, size.height * fy)
            drawCircle(
                brush = Brush.radialGradient(listOf(colors[ci].copy(alpha = 0.95f), colors[ci].copy(alpha = 0.35f), Color.Transparent), center = centre, radius = r),
                radius = r,
                center = centre,
            )
        }
    }
}
