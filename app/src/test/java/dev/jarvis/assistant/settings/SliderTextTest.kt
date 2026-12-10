package dev.jarvis.assistant.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class SliderTextTest {
    @Test fun announcesTheLevelNameAndPosition() {
        assertEquals("Medium, level 3 of 6", SliderText.state("Medium", 2, Humour.MAX))
        assertEquals("Off, level 1 of 5", SliderText.state("Off", 0, Profanity.MAX))
        assertEquals("Unhinged, level 5 of 5", SliderText.state("Unhinged", Profanity.MAX, Profanity.MAX))
    }

    @Test fun everyRealLevelHasANonBlankAnnouncement() {
        for (v in 0..Humour.MAX) assertEquals("level ${v + 1} of ${Humour.MAX + 1}", SliderText.state(Humour.of(v).label, v, Humour.MAX).substringAfter(", "))
        for (v in 0..Profanity.MAX) assertEquals("level ${v + 1} of ${Profanity.MAX + 1}", SliderText.state(Profanity.of(v).label, v, Profanity.MAX).substringAfter(", "))
    }

    @Test fun outOfRangeValuesAreClampedNotShownAsNonsense() {
        assertEquals("x, level 1 of 6", SliderText.state("x", -3, 5))
        assertEquals("x, level 6 of 6", SliderText.state("x", 99, 5))
        assertEquals("x, level 1 of 1", SliderText.state("x", 4, -2))
    }
}
