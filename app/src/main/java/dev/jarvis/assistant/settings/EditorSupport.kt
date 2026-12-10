package dev.jarvis.assistant.settings

import dev.jarvis.assistant.ui.theme.AccentDerivation
import dev.jarvis.assistant.ui.theme.AuditFinding
import dev.jarvis.assistant.ui.theme.AuditReport
import dev.jarvis.assistant.ui.theme.ContrastAudit
import dev.jarvis.assistant.ui.theme.PaletteMode
import dev.jarvis.assistant.ui.theme.SeedAdjustment
import dev.jarvis.assistant.ui.theme.Severity
import java.util.Locale

/** Reading and writing colours as `#RRGGBB`. Anything that is not exactly six hex digits (with or without `#`) is refused. */
object HexColor {
    fun parse(text: String): Int? {
        val t = text.trim().removePrefix("#")
        if (t.length != 6 || !t.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
        return (0xFF shl 24) or t.toInt(16)
    }

    fun format(argb: Int): String = String.format(Locale.ROOT, "#%06X", argb and 0xFFFFFF)
}

/** Hue (0..360), saturation and lightness (0..1) of an opaque colour. */
data class Hsl(val h: Float, val s: Float, val l: Float) {
    fun toColor(): Int = AccentDerivation.fromHsl(h.coerceIn(0f, 359.99f), s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))

    companion object {
        fun of(argb: Int): Hsl = AccentDerivation.toHsl(argb).let { Hsl(it[0], it[1], it[2]) }
    }
}

/**
 * The editor's draft is a plain [ThemeSpec] (the name may be unfinished, so it is not stored with [ThemeCodec], which would refuse
 * a half-typed or reserved name). These two functions turn a draft into a list of simple values the system can keep across a
 * screen rotation, and back. A list that does not make sense gives null, and the editor starts again from the saved theme.
 */
object DraftCodec {
    fun toList(s: ThemeSpec): List<Any?> = listOf(
        s.id, s.name, s.accent, s.support, s.background.dark, s.background.light,
        s.chatBackground?.dark, s.chatBackground?.light, s.userBubble, s.assistantBubble,
        s.text?.dark, s.text?.light, s.textSize.wire,
    )

    fun fromList(l: List<Any?>?): ThemeSpec? {
        if (l == null || l.size != 13) return null
        fun i(n: Int) = l[n] as? Int
        fun pair(a: Int, b: Int): ColorPair? {
            val x = i(a)
            val y = i(b)
            return if (x != null && y != null) ColorPair(x, y) else null
        }
        val id = l[0] as? String ?: return null
        val name = l[1] as? String ?: return null
        val bg = pair(4, 5) ?: return null
        return ThemeSpec(
            id = id, name = name, accent = i(2) ?: return null, support = i(3) ?: return null, background = bg,
            chatBackground = pair(6, 7), userBubble = i(8), assistantBubble = i(9), text = pair(10, 11),
            textSize = TextSize.decode(l[12] as? String),
        )
    }
}

/** What the editor shows and decides, as pure functions of the draft. */
object EditorModel {
    /** True when the draft differs from the saved theme. Colours are compared as opaque values, as they are stored. */
    fun isDirty(saved: ThemeSpec, draft: ThemeSpec): Boolean = saved.opaque() != draft.opaque().copy(id = saved.id)

    fun report(draft: ThemeSpec): AuditReport = ContrastAudit.audit(draft.opaque())

    private fun modeName(m: PaletteMode) = if (m == PaletteMode.Dark) "Dark" else "Light"

    private fun ratio(r: Double) = String.format(Locale.ROOT, "%.1f", r)

    /** One plain sentence for a failed check, with the measured and the required contrast. */
    fun describe(f: AuditFinding): String =
        "${modeName(f.mode)}: ${f.check.label} is ${ratio(f.ratio)}:1, needs ${ratio(f.check.min)}:1."

    fun blockers(report: AuditReport): List<String> = report.blocked.map(::describe).distinct()

    fun warnings(report: AuditReport): List<String> = report.warnings.map(::describe).distinct()

    /** The visible record of an automatic change to the accent or support colour. The person's own value is never overwritten. */
    fun describe(a: SeedAdjustment): String =
        "${a.seed} in ${modeName(a.mode)} is shown as ${HexColor.format(a.to)} instead of ${HexColor.format(a.from)}, so it stays readable."

    /** Whether Save is allowed, and if not, the one reason shown next to the button. */
    fun saveBlockReason(draft: ThemeSpec, others: Set<String>, report: AuditReport): String? {
        (ThemeNames.check(draft.name, others) as? NameCheck.Bad)?.let { return it.problem.message }
        if (!report.canSave) return "Some text is too hard to read. Fix the items under Contrast, or use the suggested changes."
        return null
    }

    /** The draft with the optional colours switched between automatic and custom. [seed] is the colour shown when switching on. */
    fun withChatBackground(d: ThemeSpec, on: Boolean, seed: ColorPair): ThemeSpec = d.copy(chatBackground = if (on) seed else null)
    fun withText(d: ThemeSpec, on: Boolean, seed: ColorPair): ThemeSpec = d.copy(text = if (on) seed else null)
    fun withUserBubble(d: ThemeSpec, on: Boolean, seed: Int): ThemeSpec = d.copy(userBubble = if (on) seed else null)
    fun withAssistantBubble(d: ThemeSpec, on: Boolean, seed: Int): ThemeSpec = d.copy(assistantBubble = if (on) seed else null)
}
