package dev.jarvis.assistant.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The app bar for every screen ("core bar").
 *
 * Shape, not a divider: the bar is a tonal panel (surfaceContainer) with rounded bottom corners, so it reads as the surface
 * the conversation sits under. Home carries the identity: the JARVIS core mark and the wordmark on the left, and the actions
 * grouped into one rounded tonal pill on the right. Every other screen shows a round tonal Back button and a left-aligned
 * title. Only theme colours and the type scale are used, so it follows Light, Dark, System and custom themes and grows with
 * the text size; the title is one line, ends with an ellipsis if it cannot fit, and is announced as a heading.
 *
 * [onBack] is null when there is nowhere to go back to, which hides the back button. Status-bar space is added inside the
 * panel, so the tonal colour runs under the status bar.
 */
@Composable
fun JarvisTopBar(
    title: String,
    isHome: Boolean,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        color = colors.surfaceContainer,
        contentColor = colors.onSurface,
        shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
    ) {
        Row(
            modifier = Modifier.statusBarsPadding().heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    colors = IconButtonDefaults.iconButtonColors(containerColor = colors.surfaceContainerHighest, contentColor = colors.onSurface),
                ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            } else if (isHome) {
                CoreMark(Modifier.padding(start = 4.dp))
            }
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                // The Home title is the wordmark: bolder and slightly open. Other screens use a plain semibold title.
                fontWeight = if (isHome) FontWeight.Bold else FontWeight.SemiBold,
                letterSpacing = if (isHome) 2.sp else 0.sp,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            if (actions != null) ActionPill(actions)
        }
    }
}

/** The actions sit together in one rounded tonal pill. It is only composed when the screen passes actions (Home only). */
@Composable
private fun ActionPill(actions: @Composable RowScope.() -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = CircleShape) {
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

/**
 * The JARVIS core: a ring, an inner arc and a centre point, drawn from theme colours. It is decorative (the wordmark beside
 * it names the app), so it is hidden from accessibility services.
 */
@Composable
private fun CoreMark(modifier: Modifier = Modifier) {
    val ring = MaterialTheme.colorScheme.primary
    val arc = MaterialTheme.colorScheme.onSurfaceVariant
    val density = LocalDensity.current
    Box(modifier.size(28.dp).clearAndSetSemantics { }) {
        Canvas(Modifier.size(28.dp)) {
            val outer = with(density) { 2.5.dp.toPx() }
            val inner = with(density) { 2.dp.toPx() }
            val pad = outer / 2
            drawCircle(ring, radius = size.minDimension / 2 - pad, style = Stroke(width = outer))
            val gap = size.minDimension * 0.24f
            drawArc(
                color = arc, startAngle = -40f, sweepAngle = 250f, useCenter = false,
                topLeft = Offset(gap, gap), size = Size(size.width - 2 * gap, size.height - 2 * gap),
                style = Stroke(width = inner, cap = StrokeCap.Round),
            )
            drawCircle(ring, radius = size.minDimension * 0.09f)
        }
    }
}

/** Whether the Home action labels should collapse to icons: large text or a narrow window. */
@Composable
fun compactActions(): Boolean {
    val cfg = LocalConfiguration.current
    return LocalDensity.current.fontScale > 1.25f || cfg.screenWidthDp < 360
}
