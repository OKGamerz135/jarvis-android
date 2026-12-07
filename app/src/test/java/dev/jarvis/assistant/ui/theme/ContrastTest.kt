package dev.jarvis.assistant.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

/** Layer 1: pure calculation checks. They say nothing about how anything is drawn. */
class ContrastTest {
    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()

    @Test fun blackOnWhiteIsTwentyOne() = assertEquals(21.0, Contrast.ratio(black, white), 1e-9)

    @Test fun identicalColoursAreOne() = assertEquals(1.0, Contrast.ratio(0xFF5BA8FF.toInt(), 0xFF5BA8FF.toInt()), 1e-9)

    @Test fun ratioIsSymmetric() {
        val a = 0xFF0A5BC4.toInt()
        val b = 0xFFF4F8FC.toInt()
        assertEquals(Contrast.ratio(a, b), Contrast.ratio(b, a), 1e-12)
    }

    /** Reference values from the palette sheet, computed independently of this code. */
    @Test fun matchesTheSheetReferenceValues() {
        assertEquals(15.99, Contrast.ratio(0xFFE6EBF2.toInt(), 0xFF0A0F1A.toInt()), 0.01)
        assertEquals(16.85, Contrast.ratio(0xFF101722.toInt(), 0xFFF4F8FC.toInt()), 0.01)
        assertEquals(6.78, Contrast.ratio(0xFF041E3A.toInt(), 0xFF5BA8FF.toInt()), 0.01)
        assertEquals(3.88, Contrast.ratio(0xFF62718A.toInt(), 0xFF0A0F1A.toInt()), 0.01)
    }

    @Test fun blendMatchesTheSheetCodeBlockColours() {
        assertEquals(0xFF0F1624.toInt(), Contrast.blend(0xFF0A0F1A.toInt(), 0xFF172033.toInt(), 0.6))
        assertEquals(0xFFECF2F8.toInt(), Contrast.blend(0xFFF4F8FC.toInt(), 0xFFE1E9F3.toInt(), 0.6))
    }

    @Test fun blendEndpoints() {
        assertEquals(0xFF112233.toInt(), Contrast.blend(0xFF112233.toInt(), 0xFFAABBCC.toInt(), 1.0))
        assertEquals(0xFFAABBCC.toInt(), Contrast.blend(0xFF112233.toInt(), 0xFFAABBCC.toInt(), 0.0))
    }
}
