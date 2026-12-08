package dev.jarvis.assistant.ui.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Layer 1: pure logic. Says nothing about how anything is drawn or about any real window. */
class ResponsiveLayoutTest {
    @Test fun widthClassBoundaries() {
        assertEquals(WidthClass.Compact, ResponsiveLayout.widthClassOf(0))
        assertEquals(WidthClass.Compact, ResponsiveLayout.widthClassOf(-5))
        assertEquals(WidthClass.Compact, ResponsiveLayout.widthClassOf(320))
        assertEquals(WidthClass.Compact, ResponsiveLayout.widthClassOf(599))
        assertEquals(WidthClass.Medium, ResponsiveLayout.widthClassOf(600))
        assertEquals(WidthClass.Medium, ResponsiveLayout.widthClassOf(839))
        assertEquals(WidthClass.Expanded, ResponsiveLayout.widthClassOf(840))
        assertEquals(WidthClass.Expanded, ResponsiveLayout.widthClassOf(2000))
    }

    @Test fun thresholdsMatchTheMaterialWindowSizeClasses() {
        assertEquals(600, ResponsiveLayout.MEDIUM_MIN_DP)
        assertEquals(840, ResponsiveLayout.EXPANDED_MIN_DP)
    }

    @Test fun phonesAreNeverLimited() = assertNull(ResponsiveLayout.contentMaxWidthDp(WidthClass.Compact))

    @Test fun limitsGrowWithTheWindowAndStayInsideIt() {
        val medium = ResponsiveLayout.contentMaxWidthDp(WidthClass.Medium)!!
        val expanded = ResponsiveLayout.contentMaxWidthDp(WidthClass.Expanded)!!
        assertTrue(medium < expanded)
        assertTrue("limit must fit the narrowest Medium window", medium <= ResponsiveLayout.MEDIUM_MIN_DP + 40)
        assertTrue(expanded <= ResponsiveLayout.EXPANDED_MIN_DP)
    }

    @Test fun bubblesAreUnchangedOnEveryPhoneWidth() {
        // Up to the widest Compact window (599 dp, a 16 dp-padded 600 dp area is narrower still) the cap never binds.
        var w = 240f
        while (w <= 636f) {
            assertEquals("at $w dp", w * ResponsiveLayout.BUBBLE_FRACTION, ResponsiveLayout.bubbleWidthDp(w), 1e-3f)
            w += 1f
        }
    }

    @Test fun bubblesAreCappedOnWideWindows() {
        assertEquals(560f, ResponsiveLayout.bubbleWidthDp(700f), 1e-3f)
        assertEquals(560f, ResponsiveLayout.bubbleWidthDp(1200f), 1e-3f)
        assertEquals(560f, ResponsiveLayout.bubbleWidthDp(100_000f), 1e-3f)
    }

    @Test fun bubbleWidthNeverDecreasesAndNeverExceedsTheRoom() {
        var previous = 0f
        var w = 1f
        while (w <= 2000f) {
            val b = ResponsiveLayout.bubbleWidthDp(w)
            assertTrue(b >= previous)
            assertTrue(b <= w)
            previous = b
            w += 3f
        }
    }

    @Test fun badInputGivesZero() {
        assertEquals(0f, ResponsiveLayout.bubbleWidthDp(0f), 0f)
        assertEquals(0f, ResponsiveLayout.bubbleWidthDp(-10f), 0f)
        assertEquals(0f, ResponsiveLayout.bubbleWidthDp(Float.NaN), 0f)
    }
}
