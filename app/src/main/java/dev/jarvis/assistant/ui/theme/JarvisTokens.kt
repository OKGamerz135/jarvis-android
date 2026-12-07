package dev.jarvis.assistant.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Spacing scale. Defined for new work; existing screens are not migrated to it in D-1. */
@Immutable
class JarvisSpacing(
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
)

/** Corner shapes. [small] and [medium] equal the literals they replace (8 dp code block, 16 dp chat surfaces). */
@Immutable
class JarvisShapes(
    val small: RoundedCornerShape = RoundedCornerShape(8.dp),
    val medium: RoundedCornerShape = RoundedCornerShape(16.dp),
    val large: RoundedCornerShape = RoundedCornerShape(28.dp),
)

/** Tonal elevation levels, as values only. No component reads them yet. */
@Immutable
class JarvisElevation(
    val level0: Dp = 0.dp,
    val level1: Dp = 1.dp,
    val level2: Dp = 3.dp,
    val level3: Dp = 6.dp,
    val level4: Dp = 8.dp,
    val level5: Dp = 12.dp,
)

/**
 * Motion durations in milliseconds, as values only. No animation reads them yet, and reduced-motion handling belongs
 * to D-2, so nothing here changes how the app moves today.
 */
@Immutable
class JarvisMotion(
    val shortMs: Int = 150,
    val mediumMs: Int = 300,
    val longMs: Int = 500,
)

/**
 * Design tokens that Material's `ColorScheme`, `Typography` and `Shapes` do not carry. Colours and type reach screens
 * through `MaterialTheme` as before; these add the remaining scales. Reserved for later stages and deliberately
 * absent: orb glow roles (waiting for the orb artwork) and glass surfaces (D-5c).
 */
@Immutable
class JarvisTokens(
    val spacing: JarvisSpacing = JarvisSpacing(),
    val shapes: JarvisShapes = JarvisShapes(),
    val elevation: JarvisElevation = JarvisElevation(),
    val motion: JarvisMotion = JarvisMotion(),
) {
    companion object {
        /** The tokens in effect at this point of the composition. */
        val current: JarvisTokens
            @Composable
            @ReadOnlyComposable
            get() = LocalJarvisTokens.current
    }
}

internal val LocalJarvisTokens = staticCompositionLocalOf { JarvisTokens() }
