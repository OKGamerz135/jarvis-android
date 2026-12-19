package dev.jarvis.assistant.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Layer 1: reads source and resource files as text and does colour arithmetic. It proves the files say what they
 * should and that the numbers meet the thresholds. It does not prove the theme resolves at runtime or looks right.
 * The background hex is read from colors.xml, never pinned here, so the palette stays revisable after device review.
 */
class PaletteTest {
    private val expectedRoles = listOf(
        "primary", "onPrimary", "primaryContainer", "onPrimaryContainer", "inversePrimary",
        "secondary", "onSecondary", "secondaryContainer", "onSecondaryContainer",
        "tertiary", "onTertiary", "tertiaryContainer", "onTertiaryContainer",
        "error", "onError", "errorContainer", "onErrorContainer",
        "background", "onBackground", "surface", "onSurface", "surfaceVariant", "onSurfaceVariant",
        "surfaceTint", "outline", "outlineVariant", "inverseSurface", "inverseOnSurface", "scrim",
        "surfaceDim", "surfaceBright", "surfaceContainerLowest", "surfaceContainerLow", "surfaceContainer",
        "surfaceContainerHigh", "surfaceContainerHighest",
    )

    private fun mainRoot(): File {
        val candidates = listOf(File("src/main"), File("app/src/main"))
        return candidates.firstOrNull { File(it, "res/values/colors.xml").isFile }
            ?: throw AssertionError("cannot find src/main/res/values/colors.xml from ${File(".").absoluteFile}")
    }

    private fun read(rel: String): String {
        val f = File(mainRoot(), rel)
        if (!f.isFile) throw AssertionError("missing file: ${f.path}")
        return f.readText()
    }

    private fun colorFromXml(name: String): Int {
        val m = Regex("""<color\s+name="$name">#([0-9A-Fa-f]{6})</color>""").find(read("res/values/colors.xml"))
            ?: throw AssertionError("colors.xml has no #RRGGBB entry named $name")
        return 0xFF000000.toInt() or m.groupValues[1].toInt(16)
    }

    private val darkBg get() = colorFromXml("jarvis_background_dark")
    private val lightBg get() = colorFromXml("jarvis_background_light")
    private val dark get() = JarvisPalettes.dark(darkBg)
    private val light get() = JarvisPalettes.light(lightBg)

    // ---- completeness -------------------------------------------------------------------------------------------

    @Test fun bothPalettesDefineExactlyTheThirtySixRolesInOrder() {
        assertEquals(36, expectedRoles.size)
        assertEquals(expectedRoles, dark.asNamedMap().keys.toList())
        assertEquals(expectedRoles, light.asNamedMap().keys.toList())
    }

    @Test fun everyRoleIsFullyOpaque() {
        for ((mode, p) in listOf("dark" to dark, "light" to light))
            for ((name, v) in p.asNamedMap()) assertEquals("$mode $name alpha", 0xFF, (v ushr 24) and 0xFF)
    }

    @Test fun backgroundAndSurfaceComeFromTheXmlValue() {
        assertEquals(darkBg, dark.background); assertEquals(darkBg, dark.surface)
        assertEquals(lightBg, light.background); assertEquals(lightBg, light.surface)
    }

    @Test fun mappingFileAssignsEveryRoleFromItsOwnField() {
        val text = read("java/dev/jarvis/assistant/ui/theme/ColorSchemeMapping.kt")
        for (r in expectedRoles)
            assertTrue("ColorSchemeMapping.kt must contain `$r = Color($r)`", Regex("""\b$r\s*=\s*Color\($r\)""").containsMatchIn(text))
        for (r in expectedRoles)
            assertEquals("role $r should be mapped exactly once", 1, Regex("""\b$r\s*=\s*Color\(""").findAll(text).count())
    }

    // ---- the XML-owned background -------------------------------------------------------------------------------

    @Test fun bothThemeFilesUseOnlyTheBackgroundColourResources() {
        val colors = read("res/values/colors.xml")
        for ((file, expected) in listOf("res/values/themes.xml" to "jarvis_background_light", "res/values-night/themes.xml" to "jarvis_background_dark")) {
            val text = read(file)
            assertTrue("$file must set windowBackground to @color/$expected",
                Regex("""<item\s+name="android:windowBackground">@color/$expected</item>""").containsMatchIn(text))
            assertTrue("$file must not contain a hex literal", !Regex("""#[0-9A-Fa-f]{3,8}\b""").containsMatchIn(text))
            assertTrue("colors.xml must define $expected", colors.contains("name=\"$expected\""))
            assertTrue("$file must define Theme.Jarvis", text.contains("<style name=\"Theme.Jarvis\""))
        }
    }

    @Test fun themeJarvisIsNotNightQualifiedInColorsFile() {
        assertTrue("values-night must not redefine the background colours",
            !File(mainRoot(), "res/values-night/colors.xml").exists())
    }

    // ---- contrast over the whole role sheet ---------------------------------------------------------------------

    private fun check(mode: String, p: PaletteRoles) {
        val m = p.asNamedMap()
        fun v(n: String) = m.getValue(n)
        val failures = mutableListOf<String>()
        fun need(fg: String, bg: String, min: Double) {
            val r = Contrast.ratio(v(fg), v(bg))
            if (r < min) failures += "$mode $fg on $bg = %.2f (< $min)".format(r)
        }
        // on-colour pairs (text, 4.5)
        for ((fg, bg) in listOf(
            "onPrimary" to "primary", "onPrimaryContainer" to "primaryContainer",
            "onSecondary" to "secondary", "onSecondaryContainer" to "secondaryContainer",
            "onTertiary" to "tertiary", "onTertiaryContainer" to "tertiaryContainer",
            "onError" to "error", "onErrorContainer" to "errorContainer",
            "onBackground" to "background", "inverseOnSurface" to "inverseSurface",
            "onSurfaceVariant" to "surfaceVariant",
        )) need(fg, bg, 4.5)
        val surfaces = listOf("background", "surface", "surfaceDim", "surfaceBright", "surfaceContainerLowest",
            "surfaceContainerLow", "surfaceContainer", "surfaceContainerHigh", "surfaceContainerHighest", "surfaceVariant")
        for (s in surfaces) need("onSurface", s, 4.5)
        for (s in listOf("background", "surface", "surfaceDim", "surfaceBright", "surfaceContainerLowest",
            "surfaceContainerLow", "surfaceContainer", "surfaceContainerHigh", "surfaceContainerHighest"))
            need("onSurfaceVariant", s, 4.5)
        // accent / support / tertiary / error as text or icons on the main surfaces (4.5)
        for (fg in listOf("primary", "secondary", "tertiary", "error"))
            for (bg in listOf("background", "surfaceVariant", "surfaceContainerHighest")) need(fg, bg, 4.5)
        // component boundaries (3.0)
        for (bg in listOf("background", "surfaceVariant")) {
            need("outline", bg, 3.0); need("outlineVariant", bg, 3.0)
        }
        need("primary", "background", 3.0)
        // code block: surface at 0.6 alpha over surfaceVariant, with onSurface text (4.5)
        val code = Contrast.blend(v("surface"), v("surfaceVariant"), 0.6)
        val r = Contrast.ratio(v("onSurface"), code)
        if (r < 4.5) failures += "$mode onSurface on code-block blend = %.2f".format(r)
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun darkPaletteMeetsContrastThresholds() = check("dark", dark)

    @Test fun lightPaletteMeetsContrastThresholds() = check("light", light)

    // ---- dark-blue identity (structure only; exact hex stays revisable) -------------------------------------------

    private fun ch(argb: Int, shift: Int) = (argb ushr shift) and 0xFF

    @Test fun darkSurfacesAreNeutralGreyOnPureBlack() {
        // Owner request 19 Dec: ChatGPT-style black. Replaces the earlier blue-undertone rule; the accent stays blue.
        val d = dark
        for ((name, v) in listOf("background" to d.background, "surfaceDim" to d.surfaceDim, "surfaceContainerLowest" to d.surfaceContainerLowest,
            "surfaceContainerLow" to d.surfaceContainerLow, "surfaceContainer" to d.surfaceContainer, "surfaceContainerHigh" to d.surfaceContainerHigh,
            "surfaceContainerHighest" to d.surfaceContainerHighest, "surfaceVariant" to d.surfaceVariant, "surfaceBright" to d.surfaceBright)) {
            val r = ch(v, 16); val g = ch(v, 8); val b = ch(v, 0)
            assertTrue("$name must be neutral: r=$r g=$g b=$b", r == g && g == b)
            assertTrue("$name must stay dark", Contrast.relativeLuminance(v) < 0.05)
        }
    }

    @Test fun darkSurfaceStepsRiseInOrderAndAreTellApart() {
        val d = dark
        val steps = listOf(d.surfaceDim, d.background, d.surfaceContainerLow, d.surfaceContainer, d.surfaceContainerHigh, d.surfaceContainerHighest, d.surfaceBright)
        // Pure black background: surfaceDim cannot go below it, so the first pair may be equal; every later step must rise.
        assertTrue("background must not be darker than surfaceDim", Contrast.relativeLuminance(steps[1]) >= Contrast.relativeLuminance(steps[0]))
        for (i in 1 until steps.size - 1)
            assertTrue("surface step $i must be lighter than the one before", Contrast.relativeLuminance(steps[i + 1]) > Contrast.relativeLuminance(steps[i]))
        assertTrue("cards must stand off the background", Contrast.ratio(d.surfaceContainerHigh, d.background) >= 1.2)
    }

    @Test fun primaryIsBlueAndSecondaryIsCyan() {
        for (p in listOf(dark, light)) {
            assertTrue("primary must be blue-dominant", ch(p.primary, 0) > ch(p.primary, 8) && ch(p.primary, 8) > ch(p.primary, 16))
            assertTrue("secondary must be cyan (g and b both well above r)", ch(p.secondary, 8) > ch(p.secondary, 16) + 30 && ch(p.secondary, 0) > ch(p.secondary, 16) + 30)
        }
    }
}
