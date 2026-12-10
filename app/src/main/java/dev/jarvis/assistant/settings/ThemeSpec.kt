package dev.jarvis.assistant.settings

/**
 * The theme specification used by Appearance Studio (D-5). Pure Kotlin (opaque ARGB Ints, no Android or Compose types) so
 * every rule can be tested on the build server. D-5a only defines the model; nothing reads it at runtime yet.
 *
 * ## One shared specification, two backgrounds
 * A theme is ONE specification from which both the Light and the Dark variant are derived. Some seeds are single colours
 * (the derivation adjusts them per mode, and shows what it changed). Surface-type seeds, which cannot be right in both modes,
 * are stored as a [ColorPair]: a Dark value and a Light value that belong to the same specification. They are
 * not per-mode overrides of derived output: nothing derived can be overridden per mode in D-5, and the editor presents each
 * pair as one control with two fields.
 *
 * ## Who owns which colour
 *  - User-owned seeds (stored, edited): [ThemeSpec.accent], [ThemeSpec.support], [ThemeSpec.background] (pair),
 *    [ThemeSpec.chatBackground] (optional pair), [ThemeSpec.userBubble] and [ThemeSpec.assistantBubble] (optional tints), and
 *    [ThemeSpec.text] (optional pair, the body text colour).
 *  - Derived (never stored, never user-picked): every on-colour that sits on a filled role (onPrimary, onSecondary, the
 *    container on-colours, onError, the user bubble text, inverseOnSurface), the container and surface tones, outlines,
 *    secondary text, inversePrimary and surfaceTint.
 *  - Fixed (identical in every theme, copied from the shipped JARVIS palette): the tertiary family, errorContainer and
 *    onErrorContainer, inverseSurface, scrim.
 * The body text colour is the one text colour a user can own. It drives onBackground, onSurface and the assistant bubble
 * text. Secondary text (onSurfaceVariant) is derived from it. If a user-owned colour fails a rule it is reported and a
 * correction is PROPOSED; it is never changed on its own. The only automatic change is the tonal adjustment of the accent and
 * support seeds, which is listed to the user as a [dev.jarvis.assistant.ui.theme.SeedAdjustment].
 */
data class ColorPair(val dark: Int, val light: Int) {
    /** The value for a mode. [dark] true picks the Dark value. */
    fun pick(dark: Boolean): Int = if (dark) this.dark else this.light

    fun withDark(value: Int) = copy(dark = value)
    fun withLight(value: Int) = copy(light = value)

    /** Both values forced opaque. */
    fun opaque() = ColorPair(opaque(dark), opaque(light))

    companion object {
        fun opaque(argb: Int): Int = argb or (0xFF shl 24)
    }
}

/**
 * The text-size scale. Factors multiply the Material text sizes (and their line heights). [TextScalePolicy] decides what
 * factor is really applied once the phone's own font-size setting is taken into account.
 */
enum class TextSize(val wire: String, val label: String, val factor: Float) {
    Small("small", "Small", 0.90f),
    Default("default", "Default", 1.00f),
    Large("large", "Large", 1.15f),
    Larger("larger", "Larger", 1.30f);

    companion object {
        /** Unknown or missing values read as [Default]; nothing is rewritten. */
        fun decode(raw: String?): TextSize = entries.firstOrNull { it.wire == raw } ?: Default
    }
}

/**
 * How the app's text size and the phone's font scale combine. Android multiplies text by the system font scale; the app
 * factor multiplies on top, so the product is what the person sees. The product is kept inside [MIN_EFFECTIVE, MAX_EFFECTIVE]:
 * 2.0 is the largest system scale Android offers, so the app never makes text bigger than the phone's own maximum, and
 * 0.85 stops a small system scale plus "Small" from shrinking text below a readable size. A larger system scale simply
 * leaves less (or no) room for "Large" and "Larger"; the person's accessibility choice wins.
 * Android 14+ scales large text non-linearly, so the real on-screen growth is at most this product; the cap is conservative.
 */
object TextScalePolicy {
    const val MIN_EFFECTIVE = 0.85f
    const val MAX_EFFECTIVE = 2.0f

    /** The factor to apply to the app's text on a phone whose font scale is [systemFontScale]. A nonsense scale counts as 1.0. */
    fun appliedFactor(size: TextSize, systemFontScale: Float): Float {
        val system = if (systemFontScale.isNaN() || systemFontScale <= 0f) 1f else systemFontScale
        val lo = MIN_EFFECTIVE / system
        val hi = MAX_EFFECTIVE / system
        return size.factor.coerceIn(lo, hi)
    }

    /** A text size or line height of [value] scaled by [factor]. A factor of 1 returns [value] untouched, so the default never reflows. */
    fun scaled(value: Float, factor: Float): Float = if (factor == 1f) value else value * factor

    /** What the person actually sees relative to the base size: the system scale times [appliedFactor]. */
    fun effectiveScale(size: TextSize, systemFontScale: Float): Float {
        val system = if (systemFontScale.isNaN() || systemFontScale <= 0f) 1f else systemFontScale
        return system * appliedFactor(size, systemFontScale)
    }
}

/**
 * One theme. All colours are opaque. Optional seeds are null when the theme wants the automatic value.
 *
 * @property id stable identifier for a custom theme ([ThemeRef.isValidId]); presets use their own fixed ids.
 * @property name display name, already normalised ([ThemeNames]).
 * @property accent the identity colour. Adjusted per mode for readability; the adjustment is shown.
 * @property support the second accent. Same treatment.
 * @property background the app background in Dark and Light. Two values of one specification.
 * @property chatBackground the chat area only. Null means "same as [background]".
 * @property userBubble tint of the user's bubbles. Null means derived from [accent].
 * @property assistantBubble tint of the assistant's bubbles. Null means the standard surface.
 * @property text body text colour in Dark and Light. Null means automatic.
 */
data class ThemeSpec(
    val id: String,
    val name: String,
    val accent: Int,
    val support: Int,
    val background: ColorPair,
    val chatBackground: ColorPair? = null,
    val userBubble: Int? = null,
    val assistantBubble: Int? = null,
    val text: ColorPair? = null,
    val textSize: TextSize = TextSize.Default,
) {
    /** The same theme with every colour forced opaque. Stored and derived values are always opaque. */
    fun opaque(): ThemeSpec = copy(
        accent = ColorPair.opaque(accent),
        support = ColorPair.opaque(support),
        background = background.opaque(),
        chatBackground = chatBackground?.opaque(),
        text = text?.opaque(),
        userBubble = userBubble?.let(ColorPair::opaque),
        assistantBubble = assistantBubble?.let(ColorPair::opaque),
    )
}

/** Which colour fields of a [ThemeSpec] a person can edit. Used to say what a proposed correction would change. */
enum class SeedField(val label: String) {
    Accent("Accent"),
    Support("Support colour"),
    Background("Background"),
    ChatBackground("Chat background"),
    UserBubble("Your bubbles"),
    AssistantBubble("Assistant bubbles"),
    Text("Text"),
}

/** How a role's value comes about. See the ownership table in the [ThemeSpec] notes. */
enum class RoleOwner { Seed, Derived, Fixed }

/** A reference to the active theme as stored: `preset:<id>` or `custom:<id>`. */
sealed interface ThemeRef {
    data class Preset(val id: String) : ThemeRef
    data class Custom(val id: String) : ThemeRef

    companion object {
        const val DEFAULT_PRESET_ID = "jarvis"
        val DEFAULT: ThemeRef = Preset(DEFAULT_PRESET_ID)
        private val ID = Regex("[A-Za-z0-9-]{1,64}")

        fun isValidId(id: String): Boolean = ID.matches(id)

        fun format(ref: ThemeRef): String = when (ref) {
            is Preset -> "preset:${ref.id}"
            is Custom -> "custom:${ref.id}"
        }

        /** Null for anything that is not a well-formed reference. */
        fun parse(raw: String?): ThemeRef? {
            if (raw == null) return null
            val kind = raw.substringBefore(':', "")
            val id = raw.substringAfter(':', "")
            if (!isValidId(id)) return null
            return when (kind) {
                "preset" -> Preset(id)
                "custom" -> Custom(id)
                else -> null
            }
        }

        /**
         * The theme that is really in effect. A missing, malformed or dangling reference (a deleted custom theme, or a preset this
         * version does not have) resolves to [DEFAULT]. The stored value is not changed by this.
         */
        fun resolve(raw: String?, customThemes: List<ThemeSpec>, knownPresetIds: Set<String> = setOf(DEFAULT_PRESET_ID)): ThemeRef {
            return when (val ref = parse(raw)) {
                is Preset -> if (ref.id in knownPresetIds) ref else DEFAULT
                is Custom -> if (customThemes.any { it.id == ref.id }) ref else DEFAULT
                null -> DEFAULT
            }
        }
    }
}
