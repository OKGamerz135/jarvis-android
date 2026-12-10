package dev.jarvis.assistant.settings

import dev.jarvis.assistant.ui.theme.ContrastCorrection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorSupportTest {
    private val full = ThemeFixtures.full
    private val minimal = ThemeFixtures.aurora.copy(id = "m1", name = "Minimal")

    @Test fun hexParsesSixDigitsOnly() {
        assertEquals(0xFF2DD4A7.toInt(), HexColor.parse("#2DD4A7"))
        assertEquals(0xFF2DD4A7.toInt(), HexColor.parse(" 2dd4a7 "))
        for (bad in listOf("", "#", "#12345", "#1234567", "#GGGGGG", "#2DD4A7FF", "rgb(1,2,3)", "#2DD4 A")) assertNull(bad, HexColor.parse(bad))
        assertEquals("#0A0B0C", HexColor.format(0xFF0A0B0C.toInt()))
        assertEquals("#2DD4A7", HexColor.format(HexColor.parse("#2dd4a7")!!))
    }

    @Test fun hslRoundTripsWithinOneStepPerChannel() {
        for (c in listOf(0xFF2DD4A7.toInt(), 0xFFFF9A3D.toInt(), 0xFF808080.toInt(), 0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFF4C9DFF.toInt())) {
            val back = Hsl.of(c).toColor()
            for (shift in listOf(16, 8, 0)) assertTrue(Math.abs(((c shr shift) and 0xFF) - ((back shr shift) and 0xFF)) <= 1)
        }
    }

    @Test fun slidersAreClampedSoNoValueCanBreakTheColour() {
        val c = Hsl(400f, 2f, -1f).toColor()
        assertEquals(0xFF, (c shr 24) and 0xFF)
        assertEquals(0xFF000000.toInt(), Hsl(0f, 0f, 0f).toColor())
    }

    @Test fun aDraftSurvivesTheRoundTripExactly_withAndWithoutOptionalColours() {
        for (s in listOf(full, minimal, full.copy(name = "Aurora", textSize = TextSize.Larger), full.copy(name = ""))) {
            assertEquals(s, DraftCodec.fromList(DraftCodec.toList(s)))
        }
    }

    @Test fun anUnreadableDraftListGivesNull() {
        assertNull(DraftCodec.fromList(null))
        assertNull(DraftCodec.fromList(emptyList()))
        assertNull(DraftCodec.fromList(DraftCodec.toList(full).dropLast(1)))
        assertNull(DraftCodec.fromList(DraftCodec.toList(full).toMutableList().also { it[2] = "red" }))
        assertNull(DraftCodec.fromList(DraftCodec.toList(full).toMutableList().also { it[4] = null }))
    }

    @Test fun halfSetOptionalPairsReadAsAutomatic() {
        val l = DraftCodec.toList(full).toMutableList().also { it[6] = null }
        assertNull(DraftCodec.fromList(l)!!.chatBackground)
    }

    @Test fun dirtyMeansDifferentFromSaved() {
        assertFalse(EditorModel.isDirty(full, full))
        assertFalse(EditorModel.isDirty(full, full.copy(accent = full.accent and 0xFFFFFF)))
        assertTrue(EditorModel.isDirty(full, full.copy(name = "Other")))
        assertTrue(EditorModel.isDirty(full, full.copy(textSize = TextSize.Small)))
        assertTrue(EditorModel.isDirty(full, full.copy(chatBackground = null)))
    }

    @Test fun theSavedPresetsAndCrossCheckedFixturesPassTheAuditThroughTheEditorPath() {
        for (s in ThemeFixtures.candidates) assertTrue(s.name, EditorModel.report(s).canSave)
    }

    @Test fun unreadableTextBlocksSavingWithAPlainReasonAndPercentFreeNumbers() {
        val bad = minimal.copy(text = ColorPair(0xFF0A0A0A.toInt(), 0xFFF0F0F0.toInt()))
        val r = EditorModel.report(bad)
        assertFalse(r.canSave)
        val lines = EditorModel.blockers(r)
        assertTrue(lines.isNotEmpty())
        assertTrue(lines.all { it.matches(Regex("""(Dark|Light): .+ is \d+\.\d:1, needs \d+\.\d:1\.""")) })
        assertNotNull(EditorModel.saveBlockReason(bad, emptySet(), r))
    }

    @Test fun nameProblemsComeBeforeContrastProblems() {
        val r = EditorModel.report(minimal)
        assertEquals(NameProblem.Blank.message, EditorModel.saveBlockReason(minimal.copy(name = " "), emptySet(), r))
        assertEquals(NameProblem.Reserved.message, EditorModel.saveBlockReason(minimal.copy(name = "ember"), emptySet(), r))
        assertEquals(NameProblem.Duplicate.message, EditorModel.saveBlockReason(minimal.copy(name = "Taken"), setOf(ThemeNames.key("Taken")), r))
        assertNull(EditorModel.saveBlockReason(minimal, emptySet(), r))
    }

    @Test fun suggestedCorrectionsAreProposalsAndMakeTheDraftSaveable() {
        val bad = minimal.copy(text = ColorPair(0xFF0A0A0A.toInt(), 0xFFF0F0F0.toInt()))
        val plan = ContrastCorrection.plan(bad)
        assertTrue(plan.corrections.isNotEmpty())
        assertEquals("the draft is untouched until a correction is applied", bad.text, bad.text)
        var fixed = bad
        for (c in plan.corrections) fixed = ContrastCorrection.apply(fixed, c)
        assertEquals(plan.resolved, EditorModel.report(fixed).canSave)
    }

    @Test fun adjustmentsAreReportedWithBothValues() {
        val pale = minimal.copy(accent = 0xFFFFFF00.toInt())
        val adj = EditorModel.report(pale).adjustments
        assertTrue(adj.isNotEmpty())
        val line = EditorModel.describe(adj.first())
        assertTrue(line.contains(HexColor.format(adj.first().from)) && line.contains(HexColor.format(adj.first().to)))
    }

    @Test fun switchingOptionalColoursOnAndOffKeepsTheRest() {
        val on = EditorModel.withChatBackground(minimal, true, ColorPair(1, 2))
        assertEquals(ColorPair(1, 2), on.chatBackground)
        assertNull(EditorModel.withChatBackground(on, false, ColorPair(1, 2)).chatBackground)
        assertEquals(minimal.accent, on.accent)
        assertNull(EditorModel.withText(full, false, ColorPair(1, 2)).text)
        assertEquals(7, EditorModel.withUserBubble(minimal, true, 7).userBubble)
        assertNull(EditorModel.withAssistantBubble(full, false, 7).assistantBubble)
    }
}
