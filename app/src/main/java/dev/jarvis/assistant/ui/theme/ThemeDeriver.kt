package dev.jarvis.assistant.ui.theme

import dev.jarvis.assistant.settings.ColorPair
import dev.jarvis.assistant.settings.RoleOwner
import dev.jarvis.assistant.settings.ThemeSpec

/**
 * The colours the chat area needs beyond Material's roles. All opaque ARGB Ints. [defaultFor] is the mapping D-4 uses today,
 * so a theme with no chat customisation renders exactly as the shipped chat does.
 */
data class ChatPalette(
    val chatBackground: Int,
    val userFill: Int,
    val userBorder: Int,
    val onUser: Int,
    val assistantFill: Int,
    val assistantBorder: Int,
    val onAssistant: Int,
) {
    fun asNamedMap(): Map<String, Int> = linkedMapOf(
        "chatBackground" to chatBackground,
        "userFill" to userFill,
        "userBorder" to userBorder,
        "onUser" to onUser,
        "assistantFill" to assistantFill,
        "assistantBorder" to assistantBorder,
        "onAssistant" to onAssistant,
    )

    companion object {
        /** The D-4 chat mapping: the roles the bubbles read today. */
        fun defaultFor(r: PaletteRoles) = ChatPalette(
            chatBackground = r.background,
            userFill = r.primaryContainer,
            userBorder = r.primary,
            onUser = r.onPrimaryContainer,
            assistantFill = r.surfaceContainerHigh,
            assistantBorder = r.outlineVariant,
            onAssistant = r.onSurface,
        )
    }
}

/** A seed the deriver had to change so it stays readable. Shown to the person; never hidden. */
data class SeedAdjustment(val seed: String, val mode: PaletteMode, val from: Int, val to: Int)

/** One variant of a theme: every Material role, the chat colours, and what was adjusted on the way. */
data class DerivedTheme(
    val mode: PaletteMode,
    val roles: PaletteRoles,
    val chat: ChatPalette,
    val adjustments: List<SeedAdjustment>,
)

/**
 * Builds the Light and the Dark variant of a [ThemeSpec]. Pure and deterministic. See the ownership notes on [ThemeSpec]:
 * user-owned colours are used as given (the accent and support seeds are only tonally adjusted, and every adjustment is
 * recorded); on-colours and surface tones are derived; the tertiary and error-container families, inverse colours and scrim are
 * the shipped JARVIS values.
 *
 * This is NOT how the JARVIS preset gets its colours: that preset keeps using the hand-tuned literals in [JarvisPalettes],
 * so the default look cannot drift. Duplicating JARVIS therefore gives a derived approximation, not an identical copy.
 */
object ThemeDeriver {
    private const val TEXT_MIN = 4.5
    private const val EDGE_MIN = 3.0

    /** Dark and Light container lightness for a bubble or accent container. */
    private const val CONTAINER_L_DARK = 0.26f
    private const val CONTAINER_L_LIGHT = 0.91f

    fun derive(input: ThemeSpec, mode: PaletteMode): DerivedTheme {
        val spec = input.opaque()
        val dark = mode == PaletteMode.Dark
        val adjustments = ArrayList<SeedAdjustment>()
        val fixed = if (dark) JarvisPalettes.dark(0) else JarvisPalettes.light(0)

        val bg = spec.background.pick(dark)
        val s = surfaces(bg, dark)

        // Text: the user's own colour as given, or an automatic tinted near-white / near-black.
        val text = spec.text?.pick(dark) ?: autoText(bg, s.highest, dark)
        val onSurfaceVariant = secondaryText(text, bg, s.highest)
        val outlineVariant = edgeColor(text, listOf(bg, s.highest, s.lowest), EDGE_MIN, 0.40)
        val outline = edgeColor(text, listOf(bg, s.highest), TEXT_MIN, 0.55)

        // Accent and support: tonal adjustment against the strictest surface, recorded when it changes the seed.
        val primary = readable(spec.accent, mode, s.highest, bg, "accent", adjustments)
        val secondary = readable(spec.support, mode, s.highest, bg, "support", adjustments)
        val primaryContainer = container(spec.accent, dark)
        val secondaryContainer = container(spec.support, dark)
        val error = AccentDerivation.tone(AccentDerivation.tone(fixed.error, mode, s.highest, TEXT_MIN), mode, bg, TEXT_MIN)
        val inverseOpposite = if (dark) PaletteMode.Light else PaletteMode.Dark

        val roles = PaletteRoles(
            primary = primary,
            onPrimary = onFill(primary),
            primaryContainer = primaryContainer,
            onPrimaryContainer = onFill(primaryContainer),
            inversePrimary = AccentDerivation.tone(spec.accent, inverseOpposite, fixed.inverseSurface, TEXT_MIN),
            secondary = secondary,
            onSecondary = onFill(secondary),
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onFill(secondaryContainer),
            tertiary = fixed.tertiary,
            onTertiary = fixed.onTertiary,
            tertiaryContainer = fixed.tertiaryContainer,
            onTertiaryContainer = fixed.onTertiaryContainer,
            error = error,
            onError = onFill(error),
            errorContainer = fixed.errorContainer,
            onErrorContainer = fixed.onErrorContainer,
            background = bg,
            onBackground = text,
            surface = bg,
            onSurface = text,
            surfaceVariant = s.high,
            onSurfaceVariant = onSurfaceVariant,
            surfaceTint = primary,
            outline = outline,
            outlineVariant = outlineVariant,
            inverseSurface = fixed.inverseSurface,
            inverseOnSurface = fixed.inverseOnSurface,
            scrim = fixed.scrim,
            surfaceDim = s.dim,
            surfaceBright = s.bright,
            surfaceContainerLowest = s.lowest,
            surfaceContainerLow = s.low,
            surfaceContainer = s.container,
            surfaceContainerHigh = s.high,
            surfaceContainerHighest = s.highest,
        )
        return DerivedTheme(mode, roles, chatPalette(spec, roles, mode), adjustments)
    }

    private fun chatPalette(spec: ThemeSpec, roles: PaletteRoles, mode: PaletteMode): ChatPalette {
        val dark = mode == PaletteMode.Dark
        val base = ChatPalette.defaultFor(roles)
        val chatBg = spec.chatBackground?.pick(dark) ?: roles.background

        val userFill: Int
        val userBorder: Int
        if (spec.userBubble == null) {
            userFill = base.userFill
            userBorder = base.userBorder
        } else {
            userFill = container(spec.userBubble, dark)
            userBorder = AccentDerivation.tone(AccentDerivation.tone(spec.userBubble, mode, chatBg, EDGE_MIN), mode, userFill, EDGE_MIN)
        }
        // The assistant fill carries the secondary text, accent text and error text, which are all derived against the card surfaces,
        // so a tinted fill keeps the lightness of surfaceContainerHigh and only borrows the seed's hue and (limited) saturation.
        val assistantFill = if (spec.assistantBubble == null) base.assistantFill else {
            val seed = AccentDerivation.toHsl(spec.assistantBubble)
            val l = AccentDerivation.toHsl(roles.surfaceContainerHigh)[2]
            fitAssistantFill(seed[0], seed[1].coerceAtMost(0.45f), l, roles, dark)
        }
        val assistantBorder =
            if (spec.assistantBubble == null && chatBg == roles.background) base.assistantBorder
            else edgeColor(roles.onSurface, listOf(chatBg, assistantFill), EDGE_MIN, 0.40)

        return ChatPalette(
            chatBackground = chatBg,
            userFill = userFill,
            userBorder = userBorder,
            onUser = if (spec.userBubble == null) base.onUser else onFill(userFill),
            assistantFill = assistantFill,
            assistantBorder = assistantBorder,
            onAssistant = roles.onSurface,
        )
    }

    // ---- building blocks -------------------------------------------------------------------------------------------

    private class Surfaces(val dim: Int, val lowest: Int, val low: Int, val container: Int, val high: Int, val highest: Int, val bright: Int)

    /** Surface tones: the background's hue and saturation with lightness stepped away from it. */
    private fun surfaces(bg: Int, dark: Boolean): Surfaces {
        fun shade(dL: Float): Int {
            val hsl = AccentDerivation.toHsl(bg)
            return AccentDerivation.fromHsl(hsl[0], hsl[1], (hsl[2] + dL).coerceIn(0f, 1f))
        }
        return if (dark) {
            Surfaces(shade(-0.012f), shade(-0.008f), shade(0.025f), shade(0.045f), shade(0.075f), shade(0.105f), shade(0.130f))
        } else {
            Surfaces(shade(-0.100f), shade(0.040f), shade(-0.025f), shade(-0.040f), shade(-0.065f), shade(-0.090f), shade(0.030f))
        }
    }

    /** Tinted near-white (Dark) or near-black (Light) in the background's hue; falls back to pure black/white if it cannot reach 4.5:1. */
    private fun autoText(bg: Int, strictest: Int, dark: Boolean): Int {
        val hsl = AccentDerivation.toHsl(bg)
        val tinted = AccentDerivation.fromHsl(hsl[0], hsl[1].coerceAtMost(0.30f), if (dark) 0.94f else 0.08f)
        return if (Contrast.ratio(tinted, bg) >= TEXT_MIN && Contrast.ratio(tinted, strictest) >= TEXT_MIN) tinted
        else AccentDerivation.onColor(bg)
    }

    /** The text colour faded toward the background as far as 4.5:1 allows, starting from 72 % strength. */
    private fun secondaryText(text: Int, bg: Int, strictest: Int): Int {
        var alpha = 0.72
        while (alpha < 1.0) {
            val c = Contrast.blend(text, bg, alpha)
            if (Contrast.ratio(c, bg) >= TEXT_MIN && Contrast.ratio(c, strictest) >= TEXT_MIN) return c
            alpha += 0.02
        }
        return text
    }

    /** The faintest blend of [fg] over [base] that reaches [min] against every colour in [against]. */
    private fun edgeColor(fg: Int, against: List<Int>, min: Double, startAlpha: Double): Int {
        val base = against.first()
        var alpha = startAlpha
        while (alpha < 1.0) {
            val c = Contrast.blend(fg, base, alpha)
            if (against.all { Contrast.ratio(c, it) >= min }) return c
            alpha += 0.02
        }
        return fg
    }

    /** A seed made readable against both [strict] and [bg]; records the change when the result differs from the seed. */
    private fun readable(seed: Int, mode: PaletteMode, strict: Int, bg: Int, name: String, out: MutableList<SeedAdjustment>): Int {
        val a = AccentDerivation.tone(seed, mode, strict, TEXT_MIN)
        val b = AccentDerivation.tone(a, mode, bg, TEXT_MIN)
        if (b != ColorPair.opaque(seed)) out += SeedAdjustment(name, mode, ColorPair.opaque(seed), b)
        return b
    }

    /** A container fill: the seed's hue and saturation at a fixed lightness for the mode. */
    private fun container(seed: Int, dark: Boolean): Int {
        val hsl = AccentDerivation.toHsl(seed)
        return AccentDerivation.fromHsl(hsl[0], hsl[1].coerceAtMost(0.90f), if (dark) CONTAINER_L_DARK else CONTAINER_L_LIGHT)
    }

    /**
     * Starts from [l] and, if the tint made the fill too close to the derived secondary text, accent text or error text, nudges it
     * away from them (lighter in Light, darker in Dark) until each reaches 4.5:1 or the nudging runs out.
     */
    private fun fitAssistantFill(h: Float, sat: Float, l: Float, roles: PaletteRoles, dark: Boolean): Int {
        var level = l
        var fill = AccentDerivation.fromHsl(h, sat, level)
        repeat(40) {
            if (listOf(roles.onSurfaceVariant, roles.primary, roles.error).all { Contrast.ratio(it, fill) >= TEXT_MIN }) return fill
            level = (level + if (dark) -0.005f else 0.005f).coerceIn(0f, 1f)
            fill = AccentDerivation.fromHsl(h, sat, level)
        }
        return fill
    }

    /** Text for a filled role: tinted near-white or near-black in the fill's hue, or pure black/white when that is not readable enough. */
    internal fun onFill(fill: Int): Int {
        val plain = AccentDerivation.onColor(fill)
        val light = plain == (0xFFFFFFFF.toInt())
        val hsl = AccentDerivation.toHsl(fill)
        val tinted = AccentDerivation.fromHsl(hsl[0], hsl[1].coerceAtMost(0.35f), if (light) 0.95f else 0.08f)
        return if (Contrast.ratio(tinted, fill) >= TEXT_MIN) tinted else plain
    }
}

/** Who sets each Material role and each chat colour. A test keeps this complete against [PaletteRoles] and [ChatPalette]. */
object ThemeOwnership {
    val roles: Map<String, RoleOwner> = linkedMapOf(
        "primary" to RoleOwner.Seed,
        "onPrimary" to RoleOwner.Derived,
        "primaryContainer" to RoleOwner.Derived,
        "onPrimaryContainer" to RoleOwner.Derived,
        "inversePrimary" to RoleOwner.Derived,
        "secondary" to RoleOwner.Seed,
        "onSecondary" to RoleOwner.Derived,
        "secondaryContainer" to RoleOwner.Derived,
        "onSecondaryContainer" to RoleOwner.Derived,
        "tertiary" to RoleOwner.Fixed,
        "onTertiary" to RoleOwner.Fixed,
        "tertiaryContainer" to RoleOwner.Fixed,
        "onTertiaryContainer" to RoleOwner.Fixed,
        "error" to RoleOwner.Derived,
        "onError" to RoleOwner.Derived,
        "errorContainer" to RoleOwner.Fixed,
        "onErrorContainer" to RoleOwner.Fixed,
        "background" to RoleOwner.Seed,
        "onBackground" to RoleOwner.Seed,
        "surface" to RoleOwner.Seed,
        "onSurface" to RoleOwner.Seed,
        "surfaceVariant" to RoleOwner.Derived,
        "onSurfaceVariant" to RoleOwner.Derived,
        "surfaceTint" to RoleOwner.Derived,
        "outline" to RoleOwner.Derived,
        "outlineVariant" to RoleOwner.Derived,
        "inverseSurface" to RoleOwner.Fixed,
        "inverseOnSurface" to RoleOwner.Fixed,
        "scrim" to RoleOwner.Fixed,
        "surfaceDim" to RoleOwner.Derived,
        "surfaceBright" to RoleOwner.Derived,
        "surfaceContainerLowest" to RoleOwner.Derived,
        "surfaceContainerLow" to RoleOwner.Derived,
        "surfaceContainer" to RoleOwner.Derived,
        "surfaceContainerHigh" to RoleOwner.Derived,
        "surfaceContainerHighest" to RoleOwner.Derived,
    )

    val chat: Map<String, RoleOwner> = linkedMapOf(
        "chatBackground" to RoleOwner.Seed,
        "userFill" to RoleOwner.Seed,
        "userBorder" to RoleOwner.Derived,
        "onUser" to RoleOwner.Derived,
        "assistantFill" to RoleOwner.Seed,
        "assistantBorder" to RoleOwner.Derived,
        "onAssistant" to RoleOwner.Seed,
    )
}
