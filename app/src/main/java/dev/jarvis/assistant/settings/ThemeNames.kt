package dev.jarvis.assistant.settings

import java.text.Normalizer
import java.util.Locale

/** Why a theme name was refused. */
enum class NameProblem(val message: String) {
    Blank("Give the theme a name."),
    TooLong("Use at most ${ThemeNames.MAX_LENGTH} characters."),
    ControlCharacters("The name can't contain control characters."),
    Reserved("That name is used by a built-in theme."),
    Duplicate("You already have a theme with that name."),
}

/** The outcome of checking a name. [Ok.name] is the normalised form that gets stored. */
sealed interface NameCheck {
    data class Ok(val name: String) : NameCheck
    data class Bad(val problem: NameProblem) : NameCheck
}

/**
 * Name rules for custom themes. Pure Kotlin. A name is NFKC-normalised, has every run of whitespace collapsed to one space
 * and is trimmed; it must then be 1 to [MAX_LENGTH] characters (counted as code points) without control characters. Two names
 * are the same when their normalised, lower-cased (root locale) forms match, the same rule C3 uses for provider labels.
 * The built-in names are reserved, so a custom theme can never be confused with a preset.
 */
object ThemeNames {
    const val MAX_LENGTH = 40

    /** Names of the built-in presets. D-5b's catalogue must use exactly these (a test will pin that). */
    val RESERVED: List<String> = listOf("JARVIS", "Aurora", "Ember", "Graphite")

    private val WHITESPACE = Regex("[\\s\\u00A0\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000]+")

    fun normalize(raw: String): String =
        Normalizer.normalize(raw, Normalizer.Form.NFKC).replace(WHITESPACE, " ").trim()

    /** The comparison key: two names that share it count as the same name. */
    fun key(raw: String): String = normalize(raw).lowercase(Locale.ROOT)

    /**
     * Checks [raw] against the rules. [existingKeys] are the [key]s of the other custom themes (leave out the theme being
     * renamed, so keeping its own name is fine).
     */
    fun check(raw: String, existingKeys: Set<String>): NameCheck {
        val name = normalize(raw)
        if (name.isEmpty()) return NameCheck.Bad(NameProblem.Blank)
        if (name.codePointCount(0, name.length) > MAX_LENGTH) return NameCheck.Bad(NameProblem.TooLong)
        if (name.codePoints().anyMatch { Character.isISOControl(it) }) return NameCheck.Bad(NameProblem.ControlCharacters)
        val k = key(name)
        if (RESERVED.any { key(it) == k }) return NameCheck.Bad(NameProblem.Reserved)
        if (k in existingKeys) return NameCheck.Bad(NameProblem.Duplicate)
        return NameCheck.Ok(name)
    }

    /**
     * A free name for a copy of [baseName]: "X copy", then "X copy 2", "X copy 3" and so on. The base is shortened when needed
     * so the result still fits. [existingKeys] are the keys already taken, and the built-in names are always taken.
     */
    fun copyName(baseName: String, existingKeys: Set<String>): String {
        // Copying a copy continues the numbering instead of stacking "copy copy": "X copy 2" is based on "X".
        val base = normalize(baseName).replace(Regex(" copy( \\d+)?$"), "").ifEmpty { "Theme" }
        val taken = existingKeys + RESERVED.map { key(it) }
        var n = 1
        while (true) {
            val suffix = if (n == 1) " copy" else " copy $n"
            val room = MAX_LENGTH - suffix.length
            var cut = base
            while (cut.codePointCount(0, cut.length) > room) cut = cut.substring(0, cut.offsetByCodePoints(cut.length, -1))
            val candidate = normalize(cut) + suffix
            if (key(candidate) !in taken) return candidate
            n++
        }
    }
}
