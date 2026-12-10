package dev.jarvis.assistant.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import dev.jarvis.assistant.settings.TextScalePolicy

/**
 * The type scale, with one slot for a font family. With the default family this returns Material's own scale
 * unchanged, so nothing reflows. No custom typeface is adopted in D-1: the typeface and its licence are still being
 * evaluated (PD-2), so no font file or font dependency exists.
 *
 * [factor] (D-5e) is the text-size scale already combined with the phone's font scale (see [TextScalePolicy.appliedFactor]).
 * It multiplies every font size and line height. A factor of 1 returns Material's own scale unchanged.
 */
fun jarvisTypography(family: FontFamily = FontFamily.Default, factor: Float = 1f): Typography {
    val base = Typography()
    if (family == FontFamily.Default && factor == 1f) return base
    fun TextUnit.by(): TextUnit = if (isSpecified) TextScalePolicy.scaled(value, factor).sp else this
    fun TextStyle.fit(): TextStyle {
        val sized = copy(fontSize = fontSize.by(), lineHeight = lineHeight.by())
        return if (family == FontFamily.Default) sized else sized.copy(fontFamily = family)
    }
    return Typography(
        displayLarge = base.displayLarge.fit(),
        displayMedium = base.displayMedium.fit(),
        displaySmall = base.displaySmall.fit(),
        headlineLarge = base.headlineLarge.fit(),
        headlineMedium = base.headlineMedium.fit(),
        headlineSmall = base.headlineSmall.fit(),
        titleLarge = base.titleLarge.fit(),
        titleMedium = base.titleMedium.fit(),
        titleSmall = base.titleSmall.fit(),
        bodyLarge = base.bodyLarge.fit(),
        bodyMedium = base.bodyMedium.fit(),
        bodySmall = base.bodySmall.fit(),
        labelLarge = base.labelLarge.fit(),
        labelMedium = base.labelMedium.fit(),
        labelSmall = base.labelSmall.fit(),
    )
}
