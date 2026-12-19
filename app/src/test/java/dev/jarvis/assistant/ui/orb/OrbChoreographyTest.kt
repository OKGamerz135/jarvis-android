package dev.jarvis.assistant.ui.orb

import dev.jarvis.assistant.ui.chat.Markdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrbChoreographyTest {
    @Test fun theHoldIsFiveSecondsFromTheSendNotFromTheAnswer() {
        assertEquals(5000L, OrbChoreography.holdRemainingMs(sentAtMs = 1_000, nowMs = 1_000))
        assertEquals("a fast answer waits for the rest of the 5 s", 3500L, OrbChoreography.holdRemainingMs(1_000, 2_500))
        assertEquals("a slow answer waits for nothing more", 0L, OrbChoreography.holdRemainingMs(1_000, 9_000))
        assertEquals("a clock that went backwards never holds longer than 5 s", 5000L, OrbChoreography.holdRemainingMs(10_000, 1_000))
    }

    @Test fun typingIsFortyLettersASecondAndNeverLongerThanSixSeconds() {
        assertEquals(2000L, OrbChoreography.typeDurationMs(80))
        assertEquals(OrbChoreography.MIN_TYPE_MS, OrbChoreography.typeDurationMs(1))
        assertEquals(OrbChoreography.MAX_TYPE_MS, OrbChoreography.typeDurationMs(700))
        for (n in 1..OrbChoreography.MAX_TYPED_CHARS) assertTrue(OrbChoreography.typeDurationMs(n) in OrbChoreography.MIN_TYPE_MS..OrbChoreography.MAX_TYPE_MS)
    }

    @Test fun onlyShortEnoughRepliesAreTyped() {
        assertFalse(OrbChoreography.animates(0))
        assertTrue(OrbChoreography.animates(1))
        assertTrue(OrbChoreography.animates(OrbChoreography.MAX_TYPED_CHARS))
        assertFalse(OrbChoreography.animates(OrbChoreography.MAX_TYPED_CHARS + 1))
    }

    @Test fun countingFollowsTheVisibleTextOfEveryBlock() {
        val md = "Hello **bold** world\n\n- one\n- two\n\n```\ncode here\n```\n\n# Head"
        val blocks = Markdown.parse(md, false)
        val lengths = blocks.map { OrbChoreography.blockLength(it) }
        assertEquals("Hello bold world".length, lengths[0])
        assertEquals(3, lengths[1]); assertEquals(3, lengths[2])
        assertEquals("a code block counts as one", 1, lengths[3])
        assertEquals("Head".length, lengths[4])
        assertEquals(lengths.sum(), OrbChoreography.countChars(blocks))
        assertEquals(0, OrbChoreography.countChars(emptyList()))
    }

    @Test fun eachBlockShowsItsOwnShareOfTheRevealedLetters() {
        assertEquals(0, OrbChoreography.visibleIn(10, 5, 4))
        assertEquals(3, OrbChoreography.visibleIn(10, 5, 13))
        assertEquals(5, OrbChoreography.visibleIn(10, 5, 99))
    }

    @Test fun theInsertionPointIsInTheFirstBlockThatIsNotFinished() {
        val len = listOf(5, 3, 1, 4)
        assertEquals(0, OrbChoreography.caretBlock(len, 0))
        assertEquals(0, OrbChoreography.caretBlock(len, 4))
        assertEquals("when a block is done the dot is already in the next one", 1, OrbChoreography.caretBlock(len, 5))
        assertEquals(2, OrbChoreography.caretBlock(len, 8))
        assertEquals(3, OrbChoreography.caretBlock(len, 9))
        assertEquals("when everything is written it rests at the end", 3, OrbChoreography.caretBlock(len, 13))
        assertEquals(0, OrbChoreography.caretBlock(emptyList(), 0))
        assertEquals("an empty block is skipped", 2, OrbChoreography.caretBlock(listOf(2, 0, 3), 2))
    }

    @Test fun theOrbShrinksToTheDotAndTheDotHandsOver() {
        val end = OrbChoreography.dotScale(OrbModel.BEHIND_DP.toFloat(), OrbModel.DOT_DP.toFloat())
        assertEquals("the visible body ends up as wide as the dot", OrbModel.DOT_DP.toFloat(), OrbModel.BEHIND_DP * OrbModel.BODY_FRACTION * end, 0.001f)
        assertEquals(1f, OrbChoreography.flightScale(0f, end), 0f)
        assertEquals(end, OrbChoreography.flightScale(1f, end), 1e-6f)
        var last = 1f
        for (i in 0..20) { val s = OrbChoreography.flightScale(i / 20f, end); assertTrue(s <= last + 1e-6f); last = s }
        assertEquals(0f, OrbChoreography.squeeze(0f), 1e-6f)
        assertEquals(0f, OrbChoreography.squeeze(1f), 1e-6f)
        assertEquals(1f, OrbChoreography.squeeze(0.5f), 1e-6f)
        assertEquals(1f, OrbChoreography.bigAlphaOut(0f), 0f); assertEquals(0f, OrbChoreography.bigAlphaOut(1f), 0f)
        assertEquals(0f, OrbChoreography.dotAlphaOut(0f), 0f); assertEquals(1f, OrbChoreography.dotAlphaOut(1f), 0f)
        assertEquals(1f, OrbChoreography.dotAlphaBack(0f), 0f); assertEquals(0f, OrbChoreography.dotAlphaBack(1f), 0f)
        assertEquals(0f, OrbChoreography.bigAlphaBack(0f), 0f); assertEquals(1f, OrbChoreography.bigAlphaBack(1f), 0f)
        for (i in 0..20) { val k = i / 20f; assertTrue("one of the two is always visible", OrbChoreography.bigAlphaOut(k) + OrbChoreography.dotAlphaOut(k) >= 0.999f) }
    }
}
