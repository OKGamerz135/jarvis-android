package dev.jarvis.assistant.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * T-21 (PD-12): screens take their colours from the theme, never from fixed values, so every theme and both modes keep working.
 *
 * This reads source text only. It finds fixed colours written in the code of the screens (everything under ui/ except ui/theme,
 * where the themes themselves are defined). It does not see colours that come from a variable, a resource or the theme, and it
 * says nothing about how anything looks; that needs the phone. Transparent and Unspecified are not colours and are allowed.
 *
 * Every fixed colour that exists today (including the glass tint, added to the list when the glass look joined this branch on 21 Dec 2026) is listed below with the reason, and the count per file is exact. A new one fails the
 * test; so does removing one without updating the list, so the list cannot go stale. To add an exception, add the file and its
 * reason here on purpose.
 */
class ColorLiteralScanTest {
    private val root = listOf(File("src/main/java/dev/jarvis/assistant"), File("app/src/main/java/dev/jarvis/assistant")).first { it.isDirectory }

    /** file (relative to the app package) -> number of lines with a fixed colour, and why they are allowed. */
    private val allowed: Map<String, Pair<Int, String>> = mapOf(
        "ui/orb/JarvisOrb.kt" to (5 to "the orb's own white highlights and dark core, and the black it is mixed with on a light screen to deepen it; its tint comes from the theme or the orb colour"),
        "ui/chat/DraftLaunchOverlay.kt" to (1 to "a black scrim behind the launch popup, black at 45% in every theme"),
        "ui/chat/ChatScreen.kt" to (1 to "the fill of the hand-drawn Copy icon; it is tinted by the button, so the value is never shown"),
        "ui/glass/LiquidGlass.kt" to (3 to "the glass tint is white in dark mode and black in light mode, drawn as a faint translucent layer over whatever theme is behind it"),
        "ui/settings/ThemeEditor.kt" to (3 to "the colour wheel itself: neutral grey centre fade and the white and black handle ring"),
    )

    private val patterns = listOf(
        Regex("""\bColor\(\s*0[xX]"""),
        Regex("""\bColor\(\s*\d"""),
        Regex("""\bColor\(\s*(red|green|blue|alpha)\s*="""),
        Regex("""\bColor\.(Black|White|Red|Green|Blue|Yellow|Cyan|Magenta|Gray|DarkGray|LightGray)\b"""),
        Regex("""\bColor\.parseColor\("""),
        Regex("""\b0[xX][0-9A-Fa-f]{8}\b"""),
        Regex("""\bandroid\.graphics\.Color\.(rgb|argb)\("""),
    )

    /** True when [line] writes a fixed colour in code (a comment is ignored). */
    private fun hasLiteral(line: String): Boolean {
        val code = line.substringBefore("//").trim()
        if (code.startsWith("*") || code.startsWith("/*")) return false
        return patterns.any { it.containsMatchIn(code) }
    }

    private fun screenFiles(): List<File> =
        File(root, "ui").walkTopDown().filter { it.isFile && it.extension == "kt" }.filterNot { it.relativeTo(root).path.replace('\\', '/').startsWith("ui/theme/") }.toList()

    @Test fun theDetectorFindsFixedColoursAndIgnoresTheRest() {
        for (bad in listOf("val c = Color(0xFF112233)", "x = Color.White.copy(alpha = 0.5f)", "Color(red = 1f, green = 0f, blue = 0f)", "Color(255, 0, 0)", "Color.parseColor(\"#fff\")", "val a = 0xFF00FF00.toInt()", "Color.Black")) {
            assertTrue(bad, hasLiteral(bad))
        }
        for (fine in listOf("color = MaterialTheme.colorScheme.primary", "Color.Transparent", "Color.Unspecified", "// Color.Red in a comment", "    * Color.Black in a doc comment", "val x = 0xFF", "ink.copy(alpha = 0.2f)", "val s = Color(it)")) {
            assertFalse(fine, hasLiteral(fine))
        }
    }

    @Test fun screensHaveNoFixedColoursBeyondTheListedOnes() {
        val found = screenFiles().associate { f -> f.relativeTo(root).path.replace('\\', '/') to f.readLines().count { hasLiteral(it) } }.filterValues { it > 0 }
        val unexpected = found.filter { (file, n) -> n != (allowed[file]?.first ?: 0) }
        assertTrue(
            "Fixed colours outside the list (file=count found; the list says otherwise): $unexpected. " +
                "Use a theme colour from MaterialTheme.colorScheme, or add the file with a reason to the list in this test.",
            unexpected.isEmpty(),
        )
        val stale = allowed.keys.filter { it !in found }
        assertTrue("These listed files no longer have a fixed colour; remove them from the list: $stale", stale.isEmpty())
    }

    @Test fun everyExceptionHasAReasonAndTheListIsSmall() {
        assertTrue(allowed.values.all { it.second.length > 20 })
        assertEquals("keep the list short; each entry is a decision", 5, allowed.size)
        assertTrue(allowed.keys.none { it.startsWith("ui/theme/") })
    }
}
