package dev.jarvis.assistant.ui.theme

import dev.jarvis.assistant.settings.ColorPair
import dev.jarvis.assistant.settings.SeedField
import dev.jarvis.assistant.settings.ThemeFixtures
import dev.jarvis.assistant.settings.ThemeSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class ContrastAuditTest {
    private fun c(rgb: Int) = rgb or (0xFF shl 24)
    private val modes = listOf(PaletteMode.Dark, PaletteMode.Light)

    /** The shipped JARVIS palette with the D-4 chat mapping, exactly as the app renders it today. */
    private fun jarvisLiteral() = listOf(
        JarvisPalettes.dark(c(0x000000)).let { DerivedTheme(PaletteMode.Dark, it, ChatPalette.defaultFor(it), emptyList()) },
        JarvisPalettes.light(c(0xF4F8FC)).let { DerivedTheme(PaletteMode.Light, it, ChatPalette.defaultFor(it), emptyList()) },
    )

    // ---- what the audit covers --------------------------------------------------------------------------------------

    @Test fun theAuditCoversTextSurfacesBubblesBordersAndComponents() {
        val ids = ContrastAudit.checks.map { it.id }.toSet()
        for (needed in listOf(
            "onBackground/background", "onSurface/surfaceContainerHighest", "onSurfaceVariant/surfaceContainerHigh",
            "primary/background", "primary/surfaceContainerHighest", "secondary/background",
            "onPrimary/primary", "onSecondaryContainer/secondaryContainer", "onErrorContainer/errorContainer", "error/assistantFill",
            "onSurface/chatBackground", "onUser/userFill", "onAssistant/assistantFill", "onAssistant/surfaceContainerLowest",
            "outlineVariant/surfaceContainerHigh", "assistantBorder/chatBackground", "userBorder/userFill", "primary/surfaceContainerHigh",
            "error/errorContainer",
        )) assertTrue("missing check $needed", needed in ids)
        assertEquals("ids must be unique", ids.size, ContrastAudit.checks.size)
        assertEquals(AuditGroup.entries.toSet() - AuditGroup.Distinction, ContrastAudit.checks.map { it.group }.toSet())
    }

    @Test fun everyRuleIsEvaluatedInBothVariants() {
        val report = ContrastAudit.audit(ThemeFixtures.aurora)
        for (mode in modes) assertEquals(ContrastAudit.checks.size + 1, report.findings.count { it.mode == mode }) // +1: the bubble distinction
    }

    @Test fun textRulesBlockAt4Point5AndEdgeRulesOnlyWarnAt3() {
        for (c in ContrastAudit.checks) {
            if (c.severity == Severity.Block) assertEquals(c.id, 4.5, c.min, 0.0) else assertEquals(c.id, 3.0, c.min, 0.0)
        }
        // No edge rule can block, and no text rule can merely warn.
        assertTrue(ContrastAudit.checks.filter { it.group == AuditGroup.Edge }.all { it.severity == Severity.Warn })
        assertTrue(ContrastAudit.checks.filter { it.group == AuditGroup.Text }.all { it.severity == Severity.Block })
    }

    // ---- the shipped palette ----------------------------------------------------------------------------------------

    @Test fun theShippedJarvisPaletteHasNoBlockedPairs() {
        val report = ContrastAudit.auditThemes(jarvisLiteral())
        assertEquals(emptyList<String>(), report.blocked.map { "${it.mode} ${it.check.id}" })
    }

    @Test fun theShippedJarvisPaletteHasExactlyOneKnownEdgeWarning() {
        // 19 Dec: the dark palette became neutral grey on pure black and its outlineVariant now clears 3:1, so only the Light warning remains.
        // Recorded baseline, not changed by D-5: outlineVariant is 2.97 and 2.98 on surfaceContainerHighest (the D-4 tests hold it
        // to 3:1 on surfaceContainerHigh, the surface actually used by the bubbles). The palette stays byte-identical.
        val report = ContrastAudit.auditThemes(jarvisLiteral())
        assertEquals(
            listOf("Light outlineVariant/surfaceContainerHighest"),
            report.warnings.map { "${it.mode} ${it.check.id}" },
        )
        for (w in report.warnings) assertTrue(w.ratio > 2.9)
    }

    // ---- the candidate presets --------------------------------------------------------------------------------------

    @Test fun everyCandidatePresetPassesEveryTextRuleInBothVariants() {
        for (spec in ThemeFixtures.candidates) {
            val report = ContrastAudit.audit(spec)
            assertEquals(spec.name, emptyList<String>(), report.blocked.map { "${it.mode} ${it.check.id} %.2f".format(it.ratio) })
            assertTrue(report.canSave)
        }
    }

    @Test fun candidatePresetWarningsAreOnlyTheBubbleDistinction() {
        // Reported to the owner, not hidden: in Light the derived bubble fills are close, and the edge colours are too.
        for (spec in ThemeFixtures.candidates) {
            val warnings = ContrastAudit.audit(spec).warnings
            assertTrue(spec.name + " " + warnings.map { it.check.id }, warnings.all { it.check.group == AuditGroup.Distinction })
        }
    }

    // ---- blocking and warnings --------------------------------------------------------------------------------------

    @Test fun unreadableTextBlocksSaving() {
        val bad = ThemeFixtures.aurora.copy(text = ColorPair(c(0x1A2A28), c(0xE8F3F0)))
        val report = ContrastAudit.audit(bad)
        assertFalse(report.canSave)
        assertTrue(report.blocked.any { it.check.fg == "onBackground" })
        assertTrue(report.blocked.any { it.mode == PaletteMode.Dark } && report.blocked.any { it.mode == PaletteMode.Light })
    }

    @Test fun aTextColourJustBelowAndJustAtTheLimit() {
        // Grey text on a dark background: find the boundary and check both sides of 4.5.
        val bg = c(0x101010)
        val base = ThemeFixtures.aurora.copy(background = ColorPair(bg, c(0xF2F9F7)))
        var below: Int? = null
        var atOrAbove: Int? = null
        for (v in 0x30..0xFF) {
            val grey = c((v shl 16) or (v shl 8) or v)
            val report = ContrastAudit.audit(base.copy(text = ColorPair(grey, c(0x0A1A17))))
            val darkBlocked = report.blocked.any { it.mode == PaletteMode.Dark }
            if (darkBlocked) below = v else { atOrAbove = v; break }
        }
        assertTrue(below != null && atOrAbove != null && atOrAbove > below)
    }

    @Test fun lowEdgeContrastWarnsButDoesNotBlock() {
        // Chat background identical in tone to the assistant fill makes the bubble edge hard to see: a warning only.
        val spec = ThemeFixtures.aurora.copy(chatBackground = ColorPair(c(0x0E1F1D), c(0xE4EFEB)), assistantBubble = c(0x2DD4A7))
        val report = ContrastAudit.audit(spec)
        assertEquals(emptyList<String>(), report.blocked.map { "${it.mode} ${it.check.id} %.2f".format(it.ratio) })
        assertTrue(report.canSave)
    }

    @Test fun bubblesWithTheSameFillAndTheSameBorderWarn() {
        val r = JarvisPalettes.dark(c(0x000000))
        val same = ChatPalette.defaultFor(r).let { it.copy(userFill = it.assistantFill, userBorder = it.assistantBorder) }
        val report = ContrastAudit.auditThemes(listOf(DerivedTheme(PaletteMode.Dark, r, same, emptyList())))
        assertTrue(report.warnings.any { it.check.group == AuditGroup.Distinction })
        assertTrue(report.canSave)
    }

    @Test fun bubblesThatShareAFillButHaveDifferentBordersDoNotWarn() {
        // Fill alone is only 1.1 to 1.4:1 in the shipped palette too; the border (and side and corner) tell the speakers apart.
        val r = JarvisPalettes.dark(c(0x000000))
        val sameFill = ChatPalette.defaultFor(r).let { it.copy(userFill = it.assistantFill) }
        val report = ContrastAudit.auditThemes(listOf(DerivedTheme(PaletteMode.Dark, r, sameFill, emptyList())))
        assertTrue(report.warnings.none { it.check.group == AuditGroup.Distinction })
    }

    @Test fun clearlyDifferentBubblesDoNotWarnAboutDistinction() {
        // Fill ratio alone passes: a light tint against the dark neutral fill.
        val spec = ThemeFixtures.aurora.copy(userBubble = c(0xFF6B6B))
        val dark = ContrastAudit.audit(spec).findings.filter { it.mode == PaletteMode.Dark && it.check.group == AuditGroup.Distinction }
        assertTrue(dark.all { it.passed })
    }

    // ---- no silent changes ------------------------------------------------------------------------------------------

    @Test fun auditNeverAltersTheSpec() {
        val bad = ThemeFixtures.full.copy(text = ColorPair(c(0x333333), c(0xCCCCCC)))
        val before = bad.opaque()
        ContrastAudit.audit(bad)
        ContrastCorrection.plan(bad)
        assertEquals(before, bad.opaque())
    }

    @Test fun aPlanProposesEveryChangeAsBeforeAndAfter() {
        val bad = ThemeFixtures.aurora.copy(text = ColorPair(c(0x1A2A28), c(0xE8F3F0)))
        val plan = ContrastCorrection.plan(bad)
        assertTrue(plan.corrections.isNotEmpty())
        for (corr in plan.corrections) {
            assertNotEquals(corr.from, corr.to)
            assertTrue(corr.reason.isNotBlank())
            assertTrue(corr.field in setOf(SeedField.Text, SeedField.Background, SeedField.ChatBackground))
        }
    }

    @Test fun applyingTheWholePlanMakesAnUnreadableTextColourSaveable() {
        val bad = ThemeFixtures.full.copy(text = ColorPair(c(0x1A2A28), c(0xE8F3F0)))
        assertFalse(ContrastAudit.audit(bad).canSave)
        val plan = ContrastCorrection.plan(bad)
        assertTrue("plan: ${plan.corrections}", plan.resolved)
        val fixed = plan.corrections.fold(bad.opaque()) { s, corr -> ContrastCorrection.apply(s, corr) }
        assertTrue(ContrastAudit.audit(fixed).canSave)
    }

    @Test fun aCorrectionChangesOnlyTheFieldItNames() {
        val bad = ThemeFixtures.full.copy(text = ColorPair(c(0x1A2A28), c(0xE8F3F0)))
        val corr = ContrastCorrection.plan(bad).corrections.first()
        val after = ContrastCorrection.apply(bad.opaque(), corr)
        assertEquals(SeedField.Text, corr.field)
        val expectedText = if (corr.mode == PaletteMode.Dark) bad.text!!.opaque().withDark(corr.to) else bad.text!!.opaque().withLight(corr.to)
        assertEquals(bad.opaque().copy(text = expectedText), after)
    }

    @Test fun aSaveableThemeNeedsNoCorrection() {
        val plan = ContrastCorrection.plan(ThemeFixtures.aurora)
        assertTrue(plan.resolved)
        assertTrue(plan.corrections.isEmpty())
    }

    @Test fun aMidGreyBackgroundIsFixedByMovingTheBackgroundAndSaidSo() {
        // Mid-grey: neither near-white nor near-black text reaches 4.5:1 on every surface step.
        val bad = ThemeFixtures.aurora.copy(background = ColorPair(c(0x767676), c(0x767676)))
        val report = ContrastAudit.audit(bad)
        assertFalse(report.canSave)
        val plan = ContrastCorrection.plan(bad)
        assertTrue(plan.corrections.all { it.field == SeedField.Background })
        if (plan.resolved) {
            val fixed = plan.corrections.fold(bad.opaque()) { s, corr -> ContrastCorrection.apply(s, corr) }
            assertTrue(ContrastAudit.audit(fixed).canSave)
        }
    }

    // ---- properties over many seeds ---------------------------------------------------------------------------------

    @Test fun randomThemesNeverBreakTheAuditAndPlansAreHonest() {
        val rnd = Random(20261209L)
        fun colour() = c(rnd.nextInt(0x1000000))
        repeat(150) { i ->
            val spec = ThemeSpec(
                id = "r$i", name = "R$i", accent = colour(), support = colour(),
                background = ColorPair(colour(), colour()),
                chatBackground = if (rnd.nextBoolean()) ColorPair(colour(), colour()) else null,
                userBubble = if (rnd.nextBoolean()) colour() else null,
                assistantBubble = if (rnd.nextBoolean()) colour() else null,
                text = if (rnd.nextBoolean()) ColorPair(colour(), colour()) else null,
            )
            val report = ContrastAudit.audit(spec)
            assertTrue(report.findings.all { it.ratio >= 1.0 && it.ratio <= 21.0 })
            assertEquals(report.blocked.isEmpty(), report.canSave)
            val plan = ContrastCorrection.plan(spec)
            val applied = plan.corrections.fold(spec.opaque()) { s, corr -> ContrastCorrection.apply(s, corr) }
            // "resolved" is a promise: applying the whole plan really yields a saveable theme.
            if (plan.resolved) assertTrue("seed $i", ContrastAudit.audit(applied).canSave)
            // A plan only ever touches colours the person owns, never anything else.
            assertEquals(spec.opaque().copy(background = applied.background, chatBackground = applied.chatBackground, text = applied.text), applied)
        }
    }

    @Test fun mostRandomThemesWithAutomaticTextAreSaveableOrFixable() {
        // Automatic text means the only way to fail is a background in the middle of the lightness range.
        val rnd = Random(7L)
        var fixable = 0
        repeat(100) {
            val spec = ThemeFixtures.aurora.copy(background = ColorPair(c(rnd.nextInt(0x1000000)), c(rnd.nextInt(0x1000000))))
            val plan = ContrastCorrection.plan(spec)
            if (plan.resolved) fixable++
        }
        assertTrue("only $fixable of 100 were saveable or fixable", fixable >= 90)
    }
}
