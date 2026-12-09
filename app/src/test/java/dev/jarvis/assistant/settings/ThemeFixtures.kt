package dev.jarvis.assistant.settings

/**
 * Test data only. The three candidate presets are the seed sets approved in the D-5 review (JARVIS keeps its hand-tuned
 * literals and is not a seed set). D-5b will define the real catalogue; these exist so D-5a can run the full audit on them.
 */
object ThemeFixtures {
    private fun c(rgb: Int) = rgb or (0xFF shl 24)

    val aurora = ThemeSpec("aurora", "Aurora", c(0x2DD4A7), c(0x7C9CFF), ColorPair(c(0x04100F), c(0xF2F9F7)))
    val ember = ThemeSpec("ember", "Ember", c(0xFF9A3D), c(0xF2C14E), ColorPair(c(0x120A06), c(0xFBF5EF)))
    val graphite = ThemeSpec("graphite", "Graphite", c(0xB8C0CC), c(0x8EA2C8), ColorPair(c(0x0C0D10), c(0xF5F6F8)))
    val candidates = listOf(aurora, ember, graphite)

    /** A custom theme that exercises every optional field. */
    val full = ThemeSpec(
        id = "11111111-2222-3333-4444-555555555555",
        name = "My theme",
        accent = c(0x2DD4A7),
        support = c(0x7C9CFF),
        background = ColorPair(c(0x04100F), c(0xF2F9F7)),
        chatBackground = ColorPair(c(0x071A18), c(0xE8F3F0)),
        userBubble = c(0x2DD4A7),
        assistantBubble = c(0x7C9CFF),
        text = ColorPair(c(0xE6F4F1), c(0x0A1A17)),
        textSize = TextSize.Large,
    )
}
