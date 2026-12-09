package dev.jarvis.assistant.ui.theme

import dev.jarvis.assistant.settings.ColorPair
import dev.jarvis.assistant.settings.SeedField
import dev.jarvis.assistant.settings.ThemeSpec

/** Block stops a theme from being saved. Warn is shown with an explanation and does not. */
enum class Severity { Block, Warn }

enum class AuditGroup(val label: String) {
    Text("Text"),
    Bubble("Chat bubbles"),
    Component("Buttons, fields and banners"),
    Edge("Edges"),
    Distinction("Distinction"),
}

/** One rule: [fg] drawn on [bg] must reach [min]. [fg] and [bg] are role names from [PaletteRoles] or [ChatPalette]. */
data class AuditCheck(
    val id: String,
    val group: AuditGroup,
    val label: String,
    val fg: String,
    val bg: String,
    val min: Double,
    val severity: Severity,
)

data class AuditFinding(
    val check: AuditCheck,
    val mode: PaletteMode,
    val fg: Int,
    val bg: Int,
    val ratio: Double,
    val passed: Boolean,
)

data class AuditReport(val findings: List<AuditFinding>, val adjustments: List<SeedAdjustment>) {
    val blocked: List<AuditFinding> get() = findings.filter { !it.passed && it.check.severity == Severity.Block }
    val warnings: List<AuditFinding> get() = findings.filter { !it.passed && it.check.severity == Severity.Warn }

    /** False while any text rule fails in either mode. Warnings never prevent saving. */
    val canSave: Boolean get() = blocked.isEmpty()
}

/**
 * The complete contrast audit of a theme: text, surfaces, chat bubbles, component edges and the bubble distinction, in the
 * Dark and the Light variant. Text rules are 4.5:1 and block saving; edge rules are 3:1 and only warn (decided in the D-5
 * review). Pure Kotlin.
 *
 * What this proves is arithmetic on colour values. It does not say how a theme looks, and it knows nothing about images,
 * translucency or the person's eyesight beyond the WCAG formula.
 */
object ContrastAudit {
    private const val TEXT = 4.5
    private const val EDGE = 3.0

    /** Two bubbles count as "too alike" when their fills differ by less than this AND their borders differ by less than [MIN_BORDER_DIFFERENCE]. */
    const val MIN_FILL_DIFFERENCE = 1.15
    const val MIN_BORDER_DIFFERENCE = 1.5

    val checks: List<AuditCheck> = buildList {
        fun text(group: AuditGroup, label: String, fg: String, bg: String) = add(AuditCheck("$fg/$bg", group, label, fg, bg, TEXT, Severity.Block))
        fun edge(group: AuditGroup, label: String, fg: String, bg: String) = add(AuditCheck("$fg/$bg", group, label, fg, bg, EDGE, Severity.Warn))

        text(AuditGroup.Text, "Text on the background", "onBackground", "background")
        for (s in listOf("surfaceContainerLowest", "surfaceContainerLow", "surfaceContainer", "surfaceContainerHigh", "surfaceContainerHighest")) {
            text(AuditGroup.Text, "Text on cards and fields", "onSurface", s)
        }
        for (s in listOf("background", "surfaceContainerHigh", "surfaceContainerHighest")) {
            text(AuditGroup.Text, "Secondary text and hints", "onSurfaceVariant", s)
            text(AuditGroup.Text, "Accent colour used as text", "primary", s)
        }
        for (s in listOf("background", "surfaceContainerHigh")) text(AuditGroup.Text, "Support colour used as text", "secondary", s)
        for (s in listOf("background", "surfaceContainerHigh")) text(AuditGroup.Text, "Error text", "error", s)

        text(AuditGroup.Component, "Text on accent buttons", "onPrimary", "primary")
        text(AuditGroup.Component, "Text on support buttons", "onSecondary", "secondary")
        text(AuditGroup.Component, "Text on accent containers", "onPrimaryContainer", "primaryContainer")
        text(AuditGroup.Component, "Text on support containers (memory banner)", "onSecondaryContainer", "secondaryContainer")
        text(AuditGroup.Component, "Text on tertiary buttons", "onTertiary", "tertiary")
        text(AuditGroup.Component, "Text on tertiary containers", "onTertiaryContainer", "tertiaryContainer")
        text(AuditGroup.Component, "Text on error buttons", "onError", "error")
        text(AuditGroup.Component, "Text and buttons on the problem banner", "onErrorContainer", "errorContainer")
        text(AuditGroup.Component, "Text on inverse surfaces", "inverseOnSurface", "inverseSurface")

        text(AuditGroup.Bubble, "Text on the chat background", "onSurface", "chatBackground")
        text(AuditGroup.Bubble, "Secondary text on the chat background", "onSurfaceVariant", "chatBackground")
        text(AuditGroup.Bubble, "Wordmark and accents on the chat background", "primary", "chatBackground")
        text(AuditGroup.Bubble, "Text in your bubbles", "onUser", "userFill")
        text(AuditGroup.Bubble, "Text in assistant bubbles", "onAssistant", "assistantFill")
        text(AuditGroup.Bubble, "Provider footer in assistant bubbles", "onSurfaceVariant", "assistantFill")
        text(AuditGroup.Bubble, "Links and accents in assistant bubbles", "primary", "assistantFill")
        text(AuditGroup.Bubble, "'Response interrupted' in assistant bubbles", "error", "assistantFill")
        text(AuditGroup.Bubble, "Text in code blocks", "onAssistant", "surfaceContainerLowest")

        for (s in listOf("background", "surfaceContainerLowest", "surfaceContainerHigh", "surfaceContainerHighest")) {
            edge(AuditGroup.Edge, "Card and field borders", "outlineVariant", s)
        }
        edge(AuditGroup.Edge, "Strong outlines", "outline", "background")
        // The accent is already held to the stricter 4.5:1 text rule on the background and on cards, which covers its use for
        // focus borders and other edges, so there is no separate 3:1 rule for it.
        edge(AuditGroup.Component, "Problem banner border", "error", "errorContainer")
        edge(AuditGroup.Bubble, "Assistant bubble edge against the chat background", "assistantBorder", "chatBackground")
        edge(AuditGroup.Bubble, "Assistant bubble edge against its fill", "assistantBorder", "assistantFill")
        edge(AuditGroup.Bubble, "Your bubble edge against the chat background", "userBorder", "chatBackground")
        edge(AuditGroup.Bubble, "Your bubble edge against its fill", "userBorder", "userFill")
    }

    private val DISTINCT = AuditCheck(
        "userFill~assistantFill", AuditGroup.Distinction, "Your bubbles and assistant bubbles look alike", "userFill", "assistantFill",
        MIN_FILL_DIFFERENCE, Severity.Warn,
    )

    /** Audits both variants of [spec]. */
    fun audit(spec: ThemeSpec): AuditReport =
        auditThemes(listOf(ThemeDeriver.derive(spec, PaletteMode.Dark), ThemeDeriver.derive(spec, PaletteMode.Light)))

    fun auditThemes(themes: List<DerivedTheme>): AuditReport {
        val findings = ArrayList<AuditFinding>()
        for (t in themes) {
            val named = t.roles.asNamedMap() + t.chat.asNamedMap()
            for (c in checks) {
                val fg = named.getValue(c.fg)
                val bg = named.getValue(c.bg)
                val r = Contrast.ratio(fg, bg)
                findings += AuditFinding(c, t.mode, fg, bg, r, r >= c.min)
            }
            // The bubbles are told apart by side and corner shape too, so this is only a warning, and it is fine when either the
            // fills or the borders differ enough.
            val fillRatio = Contrast.ratio(t.chat.userFill, t.chat.assistantFill)
            val borderRatio = Contrast.ratio(t.chat.userBorder, t.chat.assistantBorder)
            findings += AuditFinding(
                DISTINCT, t.mode, t.chat.userFill, t.chat.assistantFill, fillRatio,
                fillRatio >= MIN_FILL_DIFFERENCE || borderRatio >= MIN_BORDER_DIFFERENCE,
            )
        }
        return AuditReport(findings, themes.flatMap { it.adjustments })
    }
}

/** A PROPOSED change to one colour a person owns, shown as before and after. Nothing changes until it is applied on request. */
data class Correction(val field: SeedField, val mode: PaletteMode?, val from: Int, val to: Int, val reason: String)

/** A proposed set of corrections and whether, once all are applied, the theme can be saved. */
data class CorrectionPlan(val corrections: List<Correction>, val resolved: Boolean)

/**
 * Proposes the smallest changes that make a blocked theme saveable, and applies them only when asked. Text colours are moved
 * along their own lightness; a background that leaves no readable text colour is moved toward black (Dark) or white (Light).
 * The accent and support colours need no correction here: their tonal adjustment is already shown as a [SeedAdjustment].
 */
object ContrastCorrection {
    private const val MAX_STEPS = 8
    private val TEXT_ROLES = setOf("onBackground", "onSurface", "onSurfaceVariant", "onAssistant")

    fun plan(spec: ThemeSpec): CorrectionPlan {
        var working = spec.opaque()
        val out = ArrayList<Correction>()
        repeat(MAX_STEPS) {
            val report = ContrastAudit.audit(working)
            val first = report.blocked.firstOrNull() ?: return CorrectionPlan(out, true)
            val c = proposeFor(working, first) ?: return CorrectionPlan(out, false)
            out += c
            working = apply(working, c)
        }
        return CorrectionPlan(out, ContrastAudit.audit(working).canSave)
    }

    /** Applies one accepted correction. Only the field it names changes. */
    fun apply(spec: ThemeSpec, c: Correction): ThemeSpec {
        val dark = c.mode == PaletteMode.Dark
        return when (c.field) {
            SeedField.Text -> spec.copy(text = spec.text?.let { if (dark) it.withDark(c.to) else it.withLight(c.to) })
            SeedField.Background -> spec.copy(background = if (dark) spec.background.withDark(c.to) else spec.background.withLight(c.to))
            SeedField.ChatBackground -> spec.copy(
                chatBackground = spec.chatBackground?.let { if (dark) it.withDark(c.to) else it.withLight(c.to) },
            )
            SeedField.Accent -> spec.copy(accent = c.to)
            SeedField.Support -> spec.copy(support = c.to)
            SeedField.UserBubble -> spec.copy(userBubble = c.to)
            SeedField.AssistantBubble -> spec.copy(assistantBubble = c.to)
        }
    }

    private fun proposeFor(spec: ThemeSpec, f: AuditFinding): Correction? {
        val mode = f.mode
        val dark = mode == PaletteMode.Dark
        if (spec.text != null && f.check.fg in TEXT_ROLES) {
            val from = spec.text.pick(dark)
            val to = fixText(spec, mode)
            if (to != from) {
                return Correction(SeedField.Text, mode, from, to, "Your ${modeName(mode)} text colour is too faint on some surfaces. This is the closest colour that reads clearly.")
            }
        }
        if (f.check.bg == "chatBackground" && spec.chatBackground != null) {
            val from = spec.chatBackground.pick(dark)
            val to = moveBackground(from, mode) { c -> ContrastAudit.audit(spec.copy(chatBackground = replace(spec.chatBackground, dark, c))).blockedIn(mode) == 0 }
            if (to != null) return Correction(SeedField.ChatBackground, mode, from, to, "No readable text colour exists on this ${modeName(mode)} chat background. This is the nearest background that works.")
        }
        val from = spec.background.pick(dark)
        val to = moveBackground(from, mode) { c -> ContrastAudit.audit(spec.copy(background = replace(spec.background, dark, c))).blockedIn(mode) == 0 }
        return to?.let { Correction(SeedField.Background, mode, from, it, "No readable text colour exists on this ${modeName(mode)} background. This is the nearest background that works.") }
    }

    private fun AuditReport.blockedIn(mode: PaletteMode) = blocked.count { it.mode == mode }

    private fun replace(p: ColorPair, dark: Boolean, c: Int) = if (dark) p.withDark(c) else p.withLight(c)

    private fun modeName(m: PaletteMode) = if (m == PaletteMode.Dark) "Dark" else "Light"

    /** The user's text colour moved just far enough to read on every surface it appears on, in [mode]. */
    private fun fixText(spec: ThemeSpec, mode: PaletteMode): Int {
        val dark = mode == PaletteMode.Dark
        var t = spec.text!!.pick(dark)
        repeat(12) {
            val d = ThemeDeriver.derive(spec.copy(text = replace(spec.text, dark, t)), mode)
            val surfaces = listOf(
                d.roles.background, d.chat.chatBackground, d.roles.surfaceContainerLowest, d.roles.surfaceContainerLow,
                d.roles.surfaceContainer, d.roles.surfaceContainerHigh, d.roles.surfaceContainerHighest, d.chat.assistantFill,
            )
            val worst = surfaces.minByOrNull { Contrast.ratio(t, it) }!!
            if (Contrast.ratio(t, worst) >= 4.5) return t
            val next = AccentDerivation.tone(t, mode, worst, 4.5)
            if (next == t) return t
            t = next
        }
        return t
    }

    /** Steps [from] toward black (Dark) or white (Light) one percent of lightness at a time until [ok] holds. Null when it never does. */
    private fun moveBackground(from: Int, mode: PaletteMode, ok: (Int) -> Boolean): Int? {
        val hsl = AccentDerivation.toHsl(from)
        var l = hsl[2]
        val step = if (mode == PaletteMode.Dark) -0.01f else 0.01f
        while (true) {
            l += step
            if (l < 0f || l > 1f) return null
            val c = AccentDerivation.fromHsl(hsl[0], hsl[1], l)
            if (ok(c)) return c
        }
    }
}
