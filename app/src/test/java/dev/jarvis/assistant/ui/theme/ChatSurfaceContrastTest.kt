package dev.jarvis.assistant.ui.theme

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Layer 1: colour arithmetic on the palette for the surfaces D-4 uses in Chat and History. A filled surface that is only
 * 1.1 to 1.4 times lighter than its background is not enough to see its edge, so every bubble also gets a 1 dp border and
 * the border is held to the 3:1 non-text threshold against both the fill and the background, in Dark and in Light.
 * The two bubbles also differ by alignment and by which corner is squared, never by colour alone.
 * This proves numbers, not appearance: the palette still needs your eyes on the devices.
 */
class ChatSurfaceContrastTest {
    private val dark = JarvisPalettes.dark(0xFF060B1A.toInt()).asNamedMap()
    private val light = JarvisPalettes.light(0xFFF4F8FC.toInt()).asNamedMap()

    private fun need(failures: MutableList<String>, mode: String, m: Map<String, Int>, fg: String, bg: String, min: Double) {
        val r = Contrast.ratio(m.getValue(fg), m.getValue(bg))
        if (r < min) failures += "$mode $fg on $bg = %.2f (< $min)".format(r)
    }

    private fun check(mode: String, m: Map<String, Int>) {
        val f = mutableListOf<String>()
        // Assistant bubble: surfaceContainerHigh fill, outlineVariant border, onSurface text, onSurfaceVariant footer.
        need(f, mode, m, "outlineVariant", "surfaceContainerHigh", 3.0)
        need(f, mode, m, "outlineVariant", "background", 3.0)
        need(f, mode, m, "onSurface", "surfaceContainerHigh", 4.5)
        need(f, mode, m, "onSurfaceVariant", "surfaceContainerHigh", 4.5)
        need(f, mode, m, "primary", "surfaceContainerHigh", 4.5)   // links or accents inside it
        need(f, mode, m, "error", "surfaceContainerHigh", 4.5)     // "Response interrupted"
        // User bubble: primaryContainer fill, primary border, onPrimaryContainer text.
        need(f, mode, m, "onPrimaryContainer", "primaryContainer", 4.5)
        need(f, mode, m, "primary", "primaryContainer", 3.0)
        need(f, mode, m, "primary", "background", 3.0)
        // Composer: surfaceContainerHigh field, outlineVariant resting border, primary focused border, placeholder text.
        need(f, mode, m, "primary", "surfaceContainerHigh", 3.0)
        need(f, mode, m, "onSurfaceVariant", "surfaceContainerHighest", 4.5) // disabled-looking send button label
        // Code block inside an assistant bubble: surfaceContainerLowest with the same border, on the bubble fill.
        need(f, mode, m, "onSurface", "surfaceContainerLowest", 4.5)
        need(f, mode, m, "outlineVariant", "surfaceContainerLowest", 3.0)
        // Problem banner.
        need(f, mode, m, "onErrorContainer", "errorContainer", 4.5)
        // Banners: problem banner uses onErrorContainer for every control (primary on errorContainer is only 3.4:1 in Dark),
        // with an error border; memory banner uses secondaryContainer, an outline border and primary buttons.
        need(f, mode, m, "error", "background", 3.0)
        need(f, mode, m, "outline", "background", 3.0)
        need(f, mode, m, "outline", "secondaryContainer", 3.0)
        need(f, mode, m, "primary", "secondaryContainer", 4.5)
        need(f, mode, m, "onPrimary", "primary", 4.5)
        need(f, mode, m, "onSecondaryContainer", "secondaryContainer", 4.5)
        // Welcome and dispatch captions sit on the background.
        need(f, mode, m, "primary", "background", 4.5)
        need(f, mode, m, "onSurfaceVariant", "background", 4.5)
        // History: secondary text and the open-chat bar on the card surface.
        need(f, mode, m, "onSurfaceVariant", "surfaceVariant", 4.5)
        need(f, mode, m, "primary", "surfaceVariant", 3.0)
        assertTrue(f.joinToString("\n"), f.isEmpty())
    }

    @Test fun darkChatSurfacesMeetTheirThresholds() = check("dark", dark)
    @Test fun lightChatSurfacesMeetTheirThresholds() = check("light", light)

    @Test fun theFillsAloneAreNotRelied_OnBordersCarryTheEdge() {
        // Documents the reason for the borders: the fills alone are visibly weak against the background.
        for ((mode, m) in listOf("dark" to dark, "light" to light)) {
            val fill = Contrast.ratio(m.getValue("surfaceContainerHigh"), m.getValue("background"))
            assertTrue("$mode fill separation is only %.2f".format(fill), fill < 1.5)
            val border = Contrast.ratio(m.getValue("outlineVariant"), m.getValue("background"))
            assertTrue("$mode border separation %.2f".format(border), border >= 3.0)
        }
    }
}
