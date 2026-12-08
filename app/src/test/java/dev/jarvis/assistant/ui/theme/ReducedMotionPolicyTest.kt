package dev.jarvis.assistant.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Layer 1: pure logic. It does not show that the phone's setting is really read or honoured; that needs a device. */
class ReducedMotionPolicyTest {
    @Test fun scaleZeroOrBelowIsReduced() {
        assertTrue(ReducedMotionPolicy.isReduced(0f))
        assertTrue(ReducedMotionPolicy.isReduced(-1f))
    }

    @Test fun anyPositiveScaleIsNotReduced() {
        assertFalse(ReducedMotionPolicy.isReduced(0.5f))
        assertFalse(ReducedMotionPolicy.isReduced(1f))
        assertFalse(ReducedMotionPolicy.isReduced(10f))
    }

    @Test fun anUnreadableValueIsNotTreatedAsReduced() = assertFalse(ReducedMotionPolicy.isReduced(Float.NaN))

    @Test fun durationsAreZeroOnlyWhenReduced() {
        assertEquals(0, ReducedMotionPolicy.durationMs(300, reduced = true))
        assertEquals(300, ReducedMotionPolicy.durationMs(300, reduced = false))
        assertEquals(0, ReducedMotionPolicy.durationMs(-5, reduced = false))
    }
}
