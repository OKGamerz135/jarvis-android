package dev.jarvis.assistant.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import dev.jarvis.assistant.ui.glass.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private enum class PopupExit { None, ToList, Vanish }

/** A rounded card that narrows into a circle as [q] goes from 0 to 1. */
private class NarrowingShape(private val q: Float, private val startRadiusPx: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val width = PopupMotion.lerp(size.width, size.height, q)
        val radius = PopupMotion.lerp(startRadiusPx, size.height / 2f, q)
        val left = (size.width - width) / 2f
        return Outline.Rounded(RoundRect(left, 0f, left + width, size.height, CornerRadius(radius)))
    }
}

/**
 * DM-01 S2. The launch popup, drawn inside the chat screen so it can move. "Open drafts" shrinks the card into the corner
 * where the draft list lives while the list grows open; "Not now" narrows the card into a circle that shrinks until it
 * can't be seen. Back and a tap outside the card also mean "Not now". Nothing is changed or deleted.
 */
@Composable
internal fun DraftLaunchOverlay(count: Int, onOpenList: () -> Unit, onFinished: () -> Unit, modifier: Modifier = Modifier) {
    var exit by remember { mutableStateOf(PopupExit.None) }
    val enter = remember { Animatable(0f) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(260, easing = FastOutSlowInEasing)) }
    LaunchedEffect(exit) {
        if (exit != PopupExit.None) {
            progress.animateTo(1f, tween(if (exit == PopupExit.ToList) 420 else 380, easing = FastOutSlowInEasing))
            onFinished()
        }
    }
    fun leave(kind: PopupExit) {
        if (exit == PopupExit.None) {
            exit = kind
            if (kind == PopupExit.ToList) onOpenList()
        }
    }
    BackHandler(enabled = exit == PopupExit.None) { leave(PopupExit.Vanish) }

    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val p = progress.value
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = enter.value * (1f - p) }
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Not now", role = Role.Button) {
                    leave(PopupExit.Vanish)
                },
        )
        val q1 = if (exit == PopupExit.Vanish) PopupMotion.q1(p) else 0f
        val q2 = if (exit == PopupExit.Vanish) PopupMotion.q2(p) else 0f
        // The card's centre, the list's corner: 12 dp from the top and right edge, about 60 dp wide and 48 dp tall.
        val targetX = w - with(density) { (12 + 30).dp.toPx() }
        val targetY = with(density) { (12 + 24).dp.toPx() }
        Surface(
            shape = NarrowingShape(q1, with(density) { 28.dp.toPx() }),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 32.dp)
                .widthIn(max = 360.dp)
                .semantics { paneTitle = "Unsent drafts" }
                .graphicsLayer {
                    val toList = if (exit == PopupExit.ToList) p else 0f
                    val scale = (0.92f + 0.08f * enter.value) * (1f - 0.8f * toList) * (1f - q2)
                    scaleX = scale
                    scaleY = scale
                    translationX = toList * (targetX - w / 2f)
                    translationY = toList * (targetY - h / 2f)
                    alpha = enter.value * (if (exit == PopupExit.ToList) 1f - ((p - 0.6f) / 0.4f).coerceIn(0f, 1f) else PopupMotion.fade(p))
                },
        ) {
            Column(
                Modifier.padding(start = 24.dp, end = 12.dp, top = 24.dp, bottom = 12.dp).graphicsLayer { alpha = 1f - q1 },
            ) {
                Text("Unsent drafts", style = MaterialTheme.typography.headlineSmall)
                Text(DraftBubbleModel.popupText(count), Modifier.padding(top = 12.dp, end = 12.dp), style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { leave(PopupExit.Vanish) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Not now") }
                    TextButton(onClick = { leave(PopupExit.ToList) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Open drafts") }
                }
            }
        }
    }
}
