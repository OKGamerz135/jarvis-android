package dev.jarvis.assistant.ui.glass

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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.min

/*
 * T-13 SPIKE (scratch branch, never merged): dark liquid glass for buttons, cards, chips and the composer. See [liquidGlass].
 * Dark only, no colour backdrop, no dependency. Performance is NOT measured.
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

/**
 * Dark liquid glass, drawn on the element itself (no backdrop capture, no colour). On a dark screen there is nothing behind
 * the glass to bend, so the look comes from light on the glass, as on iOS in dark mode: a lit body, a soft glowing inner
 * edge, a bright specular line along the top, a second faint one along the bottom and a thin bright rim that is strongest at
 * the top-left and bottom-right. Touching it adds a white glow under the finger. [shape] must match the element's shape.
 */
@Composable
fun Modifier.liquidGlass(glow: GlassGlow, shape: Shape = CircleShape): Modifier {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return this.drawBehind {
        if (size.width <= 0f || size.height <= 0f) return@drawBehind
        val maxRadius = min(size.width, size.height) / 2f
        val radius = if (shape is CornerBasedShape) min(shape.topStart.toPx(size, this), maxRadius) else maxRadius
        val body = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(radius))) }
        val ink = if (dark) Color.White else Color.Black
        // 1. Lit body: lighter at the top, almost clear at the bottom.
        drawPath(
            body,
            Brush.verticalGradient(
                if (dark) listOf(Color.White.copy(alpha = 0.13f), Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.07f))
                else listOf(Color.Black.copy(alpha = 0.06f), Color.Black.copy(alpha = 0.03f), Color.Black.copy(alpha = 0.04f)),
            ),
        )
        clipPath(body) {
            // 2. Soft glowing inner edge, three strokes of falling width.
            for ((w, a) in listOf(10f to 0.035f, 6f to 0.05f, 2.5f to 0.08f)) {
                drawPath(body, ink.copy(alpha = if (dark) a else a * 0.6f), style = Stroke(width = w.dp.toPx() * 2f))
            }
            // 3. Specular line under the top edge and a faint one above the bottom edge.
            val top = min(size.height * 0.5f, 22.dp.toPx())
            drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) 0.30f else 0.55f), Color.Transparent), startY = 0f, endY = top))
            val bottom = min(size.height * 0.35f, 14.dp.toPx())
            drawRect(
                Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = if (dark) 0.10f else 0.25f)), startY = size.height - bottom, endY = size.height),
            )
            // 4. Glow under the finger.
            val lv = glow.level.value
            if (lv > 0.01f) {
                val r = 90.dp.toPx()
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(ink.copy(alpha = 0.55f * lv), ink.copy(alpha = 0.18f * lv), Color.Transparent),
                        center = glow.position,
                        radius = r,
                    ),
                    radius = r,
                    center = glow.position,
                )
            }
        }
        // 5. Rim: bright top-left and bottom-right, faint in between.
        val rim = if (dark) Color.White else Color.Black
        drawPath(
            body,
            Brush.linearGradient(
                listOf(rim.copy(alpha = 0.85f), rim.copy(alpha = 0.12f), rim.copy(alpha = 0.12f), rim.copy(alpha = 0.60f)),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            ),
            style = Stroke(width = 1.4.dp.toPx()),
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
    return this.glassTouch(glow, pressScale).liquidGlass(glow, shape)
}

/** True inside a glass element, so buttons inside it do not add a second layer of glass. */
val LocalInsideGlass = staticCompositionLocalOf { false }
