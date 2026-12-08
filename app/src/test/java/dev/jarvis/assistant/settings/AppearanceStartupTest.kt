package dev.jarvis.assistant.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Layer 1: the hold rule as pure logic. It does not show that the splash is actually held on a device. */
class AppearanceStartupTest {
    private val limit = AppearanceStartup.DEFAULT_HOLD_TIMEOUT_MS

    @Test fun initialTimeoutIs850Ms() = assertEquals(850L, limit)

    @Test fun holdsWhileLoadingAndUnderTheLimit() {
        assertTrue(AppearanceStartup.shouldHold(AppearanceLoadStatus.Loading, 0))
        assertTrue(AppearanceStartup.shouldHold(AppearanceLoadStatus.Loading, limit - 1))
    }

    @Test fun releasesAtTheLimitWhenStillLoading() {
        assertFalse(AppearanceStartup.shouldHold(AppearanceLoadStatus.Loading, limit))
        assertFalse(AppearanceStartup.shouldHold(AppearanceLoadStatus.Loading, limit + 5_000))
    }

    @Test fun releasesAsSoonAsLoadedOrFailed() {
        assertFalse(AppearanceStartup.shouldHold(AppearanceLoadStatus.Loaded, 0))
        assertFalse(AppearanceStartup.shouldHold(AppearanceLoadStatus.Failed, 0))
    }

    @Test fun limitIsAParameter() {
        assertTrue(AppearanceStartup.shouldHold(AppearanceLoadStatus.Loading, 999, timeoutMs = 1_000))
        assertFalse(AppearanceStartup.shouldHold(AppearanceLoadStatus.Loading, 1_000, timeoutMs = 1_000))
    }

    @Test fun theFallbackStateIsSystemAndNotLoaded() {
        val s = AppearanceState()
        assertEquals(AppearanceMode.System, s.mode)
        assertEquals(AppearanceLoadStatus.Loading, s.status)
    }
}
