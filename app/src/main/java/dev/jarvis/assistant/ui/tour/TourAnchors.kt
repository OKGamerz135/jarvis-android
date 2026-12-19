package dev.jarvis.assistant.ui.tour

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned

/** Where each marked part of the screen is right now, in window coordinates. An anchor leaves the map when it leaves the screen. */
@Stable
class TourAnchors {
    val rects = mutableStateMapOf<TourAnchor, Rect>()
}

val LocalTourAnchors = staticCompositionLocalOf<TourAnchors?> { null }

/** Marks this element as something the tour can light up. It changes nothing about how the element looks or behaves. */
fun Modifier.tourAnchor(anchor: TourAnchor): Modifier = composed {
    val anchors = LocalTourAnchors.current
    DisposableEffect(anchors, anchor) { onDispose { anchors?.rects?.remove(anchor) } }
    if (anchors == null) Modifier else Modifier.onGloballyPositioned { anchors.rects[anchor] = it.boundsInRoot() }
}
