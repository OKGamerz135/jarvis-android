package dev.jarvis.assistant.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfirmTextTest {
    @Test fun aShortMemoryIsShownWhole() {
        assertEquals("Favourite colour is orange", ConfirmText.memoryPreview("Favourite colour is orange"))
        assertEquals("", ConfirmText.memoryPreview("   "))
    }

    @Test fun whitespaceAndLineBreaksAreCollapsedSoOneMemoryIsOneLine() {
        assertEquals("a b c", ConfirmText.memoryPreview("  a\n\n b \t c  "))
    }

    @Test fun theBoundaryIsInclusive() {
        val exact = "x".repeat(ConfirmText.MEMORY_PREVIEW_MAX)
        assertEquals(exact, ConfirmText.memoryPreview(exact))
        assertTrue(ConfirmText.memoryPreview(exact + "y").endsWith("…"))
    }

    @Test fun aLongMemoryIsCutAtAWordAndMarkedWithAnEllipsis() {
        val long = (1..60).joinToString(" ") { "word$it" }
        val p = ConfirmText.memoryPreview(long)
        assertTrue(p.length <= ConfirmText.MEMORY_PREVIEW_MAX + 1)
        assertTrue(p.endsWith("…"))
        assertFalse("never ends mid-word", p.removeSuffix("…").endsWith("wor"))
        assertTrue(long.startsWith(p.removeSuffix("…")))
    }

    @Test fun anEmojiIsNeverSplitInHalf() {
        val s = "a".repeat(9) + "😀" + "b".repeat(30)
        val p = ConfirmText.memoryPreview(s, max = 10)
        assertFalse(p.any { Character.isHighSurrogate(it) && !p.contains("😀") })
        assertTrue(p.endsWith("…"))
    }

    @Test fun aWordlessLongRunIsStillCutAtTheLimit() {
        val p = ConfirmText.memoryPreview("z".repeat(500))
        assertEquals(ConfirmText.MEMORY_PREVIEW_MAX + 1, p.length)
    }
}
