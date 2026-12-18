package dev.jarvis.assistant.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposerPlaceholderTest {
    private val levels = 0..4

    @Test fun threeSetsOfSixDistinctSentences() {
        val sets = levels.map { ComposerPlaceholder.setFor(it) }.distinct()
        assertEquals(3, sets.size)
        sets.forEach { assertEquals(6, it.size); assertEquals(6, it.toSet().size) }
        assertEquals("no sentence is shared between sets", 18, sets.flatten().toSet().size)
    }

    @Test fun theSliderPicksTheSet() {
        assertEquals("Ask anything.", ComposerPlaceholder.pick(0, 0, 0))
        assertEquals("Ask away. Don't make it boring.", ComposerPlaceholder.pick(1, 0, 0))
        assertEquals("Ask away. Don't make it boring.", ComposerPlaceholder.pick(2, 0, 0))
        assertEquals("Spit it out. What the hell do you need?", ComposerPlaceholder.pick(3, 0, 0))
        assertEquals("Spit it out. What the hell do you need?", ComposerPlaceholder.pick(4, 0, 0))
    }

    @Test fun sixSendsShowSixDifferentSentencesAndNeverTheSameTwiceInARow() {
        for (level in levels) for (start in 0..5) {
            val seq = (0..5).map { ComposerPlaceholder.pick(level, it, start) }
            assertEquals(6, seq.toSet().size)
            for (i in 1..30) assertNotEquals(ComposerPlaceholder.pick(level, i, start), ComposerPlaceholder.pick(level, i - 1, start))
        }
    }

    @Test fun nothingChangesWithoutASend() = assertEquals(ComposerPlaceholder.pick(2, 3, 4), ComposerPlaceholder.pick(2, 3, 4))

    @Test fun outOfRangeLevelsAreSafe() {
        assertTrue(ComposerPlaceholder.setFor(-3) === ComposerPlaceholder.setFor(0))
        assertTrue(ComposerPlaceholder.setFor(99) === ComposerPlaceholder.setFor(4))
        assertEquals(ComposerPlaceholder.pick(0, 0, 5), ComposerPlaceholder.pick(0, 6, 5)) // wraps after six
    }
}
