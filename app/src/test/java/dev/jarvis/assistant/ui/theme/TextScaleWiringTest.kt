package dev.jarvis.assistant.ui.theme

import dev.jarvis.assistant.settings.TextScalePolicy
import dev.jarvis.assistant.settings.TextSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** D-5e. Source-text checks prove the wiring; the arithmetic is checked on the pure policy. They do not prove rendering. */
class TextScaleWiringTest {
    private fun src(rel: String) = listOf(File("src/main/java/dev/jarvis/assistant/$rel"), File("app/src/main/java/dev/jarvis/assistant/$rel")).first { it.isFile }.readText()

    @Test fun theDefaultFactorLeavesValuesUntouched() {
        for (v in listOf(11f, 12f, 14f, 16f, 22f, 57f)) assertEquals(v, TextScalePolicy.scaled(v, 1f), 0f)
    }

    @Test fun theStepsScaleSizesAndLineHeights() {
        assertEquals(12.6f, TextScalePolicy.scaled(14f, TextSize.Small.factor), 0.001f)
        assertEquals(16.1f, TextScalePolicy.scaled(14f, TextSize.Large.factor), 0.001f)
        assertEquals(18.2f, TextScalePolicy.scaled(14f, TextSize.Larger.factor), 0.001f)
    }

    @Test fun typographyReturnsMaterialsOwnScaleAtFactorOne() {
        val t = src("ui/theme/JarvisTypography.kt")
        assertTrue(t.contains("if (family == FontFamily.Default && factor == 1f) return base"))
        assertTrue(t.contains("factor: Float = 1f"))
    }

    @Test fun everyOneOfTheFifteenStylesIsScaledOnSizeAndLineHeight() {
        val t = src("ui/theme/JarvisTypography.kt")
        assertEquals(15, Regex("""base\.\w+\.fit\(\)""").findAll(t).count())
        assertTrue(t.contains("fontSize = fontSize.by()"))
        assertTrue(t.contains("lineHeight = lineHeight.by()"))
        assertTrue(t.contains("isSpecified"))
    }

    @Test fun theThemeCombinesTheStepWithThePhonesFontScaleAndRemembersByFactor() {
        val t = src("ui/theme/Theme.kt")
        assertTrue(t.contains("TextScalePolicy.appliedFactor(theme?.textSize ?: TextSize.Default, LocalDensity.current.fontScale)"))
        assertTrue(t.contains("remember(textFactor)"))
        assertFalse(t.contains("typography = jarvisTypography()"))
    }

    @Test fun codeBlocksScaleWithTheTypographyInsteadOfAFixedSize() {
        val m = src("ui/chat/MarkdownText.kt")
        assertFalse(m.contains("fontSize = 13.sp"))
        assertTrue(m.contains("MaterialTheme.typography.bodyMedium.fontSize.value * 13f / 14f"))
        assertEquals(13f, 14f * 13f / 14f, 0f)
    }
}
