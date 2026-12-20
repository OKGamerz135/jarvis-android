package dev.jarvis.assistant.ui.tour

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import dev.jarvis.assistant.ui.glass.Button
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.jarvis.assistant.ui.Screen

/**
 * Runs the onboarding tour on top of the whole app. [step] is the current step (or negative for no tour). The tour moves to the
 * screen each step needs through [onNavigate], and it never changes a setting. While it is open, touches do not reach the app
 * underneath, so nothing can be tapped by accident.
 */
@Composable
fun TourHost(step: Int, anchors: TourAnchors, onStep: (Int) -> Unit, onNavigate: (Screen) -> Unit, onFinish: () -> Unit) {
    val current = OnboardingModel.steps.getOrNull(step) ?: return
    LaunchedEffect(step) { onNavigate(current.screen) }
    // System Back goes one step back; on the first step it ends the tour.
    BackHandler(enabled = true) { if (OnboardingModel.isFirst(step)) onFinish() else onStep(OnboardingModel.back(step)) }
    TourOverlay(
        step = current,
        counter = OnboardingModel.counter(step),
        target = current.anchor?.let { anchors.rects[it] },
        first = OnboardingModel.isFirst(step),
        last = OnboardingModel.isLast(step),
        onNext = { OnboardingModel.next(step)?.let(onStep) ?: onFinish() },
        onBack = { onStep(OnboardingModel.back(step)) },
        onSkipPart = if (OnboardingModel.canSkipPart(step)) ({ OnboardingModel.skipPart(step)?.let(onStep) }) else null,
        onSkipAll = onFinish,
    )
}

@Composable
internal fun TourOverlay(
    step: TourStep,
    counter: String,
    target: Rect?,
    first: Boolean,
    last: Boolean,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onSkipPart: (() -> Unit)?,
    onSkipAll: () -> Unit,
) {
    var origin by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val scrim = MaterialTheme.colorScheme.scrim.copy(alpha = 0.78f)
    val ring = MaterialTheme.colorScheme.primary
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot(); size = it.size }
            // Swallows touches so the app underneath cannot be used while the tour is open.
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.clearAndSetSemantics { }) {
            drawRect(scrim)
            if (target != null) {
                val pad = 8.dp.toPx()
                val topLeft = Offset(target.left - origin.x - pad, target.top - origin.y - pad)
                val box = Size(target.width + 2 * pad, target.height + 2 * pad)
                val corner = CornerRadius(16.dp.toPx())
                drawRoundRect(Color.Transparent, topLeft, box, corner, blendMode = BlendMode.Clear)
                drawRoundRect(ring, topLeft, box, corner, style = Stroke(width = 2.dp.toPx()))
            }
        }
        // The card goes on the opposite half from the lit part, so it never covers it.
        val lit = target != null && size.height > 0 && (target.center.y - origin.y) > size.height / 2f
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .align(if (lit) Alignment.TopCenter else Alignment.BottomCenter)
                .safeDrawingPadding()
                .padding(16.dp)
                .widthIn(max = 480.dp)
                .fillMaxWidth(),
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(counter, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(step.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                Text(step.body, style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    if (!first) TextButton(onClick = onBack) { Text("Back") }
                    Button(onClick = onNext) { Text(if (last) "Done" else if (first) "Start tour" else "Next") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (onSkipPart != null) TextButton(onClick = onSkipPart) { Text("Skip this part") }
                    if (!last) TextButton(onClick = onSkipAll) { Text("Skip tour") }
                }
            }
        }
    }
}
