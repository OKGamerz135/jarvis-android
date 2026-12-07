package dev.jarvis.assistant.ui.theme

/**
 * The Proposed Dark and Proposed Light palettes from the D-1 palette sheet. This is an implementation direction that
 * still awaits the owner's device review, so every value lives here, in one place, and can be revised without
 * touching any screen.
 *
 * Which roles follow which seed:
 *  - Accent family (primary, onPrimary, primaryContainer, onPrimaryContainer, inversePrimary, surfaceTint): the
 *    azure seed. For the shipped seed the values below are the source; [AccentDerivation] exists for future themes.
 *  - Support family (secondary, onSecondary, secondaryContainer, onSecondaryContainer): the cyan seed.
 *  - Everything else is fixed: neutrals, error, and the tertiary family (kept, unused by the app today).
 *
 * The base background is NOT defined here. It is defined once, in XML (`res/values/colors.xml`, the two
 * `jarvis_background_*` colours), because the window needs it before any Kotlin runs. Callers pass it in; `surface`
 * is the same colour, as in the sheet.
 */
object JarvisPalettes {
    private fun c(rgb: Int): Int = (0xFF shl 24) or rgb

    fun dark(background: Int): PaletteRoles = PaletteRoles(
        primary = c(0x5BA8FF),
        onPrimary = c(0x041E3A),
        primaryContainer = c(0x0F3A6B),
        onPrimaryContainer = c(0xD3E6FF),
        inversePrimary = c(0x0A5BC4),
        secondary = c(0x4FD8EB),
        onSecondary = c(0x00363D),
        secondaryContainer = c(0x123540),
        onSecondaryContainer = c(0xCFF4FA),
        tertiary = c(0xA9B8FF),
        onTertiary = c(0x1B2457),
        tertiaryContainer = c(0x2B3573),
        onTertiaryContainer = c(0xDDE2FF),
        error = c(0xFFB4AB),
        onError = c(0x690005),
        errorContainer = c(0x93000A),
        onErrorContainer = c(0xFFDAD6),
        background = background,
        onBackground = c(0xE6EBF2),
        surface = background,
        onSurface = c(0xE6EBF2),
        surfaceVariant = c(0x172033),
        onSurfaceVariant = c(0xAEB9C9),
        surfaceTint = c(0x5BA8FF),
        outline = c(0x8E9BB1),
        outlineVariant = c(0x62718A),
        inverseSurface = c(0xE6EBF2),
        inverseOnSurface = c(0x1A2233),
        scrim = c(0x000000),
        surfaceDim = c(0x080C15),
        surfaceBright = c(0x222E46),
        surfaceContainerLowest = c(0x070B12),
        surfaceContainerLow = c(0x0E1522),
        surfaceContainer = c(0x121A2A),
        surfaceContainerHigh = c(0x172033),
        surfaceContainerHighest = c(0x1C273D),
    )

    fun light(background: Int): PaletteRoles = PaletteRoles(
        primary = c(0x0A5BC4),
        onPrimary = c(0xFFFFFF),
        primaryContainer = c(0xD6E6FF),
        onPrimaryContainer = c(0x00285A),
        inversePrimary = c(0x5BA8FF),
        secondary = c(0x00687A),
        onSecondary = c(0xFFFFFF),
        secondaryContainer = c(0xD2F0F5),
        onSecondaryContainer = c(0x06323B),
        tertiary = c(0x4A55B8),
        onTertiary = c(0xFFFFFF),
        tertiaryContainer = c(0xDEE1FF),
        onTertiaryContainer = c(0x0B1561),
        error = c(0xB3261E),
        onError = c(0xFFFFFF),
        errorContainer = c(0xF9DEDC),
        onErrorContainer = c(0x410E0B),
        background = background,
        onBackground = c(0x101722),
        surface = background,
        onSurface = c(0x101722),
        surfaceVariant = c(0xE1E9F3),
        onSurfaceVariant = c(0x445267),
        surfaceTint = c(0x0A5BC4),
        outline = c(0x5A687C),
        outlineVariant = c(0x748298),
        inverseSurface = c(0x1A2233),
        inverseOnSurface = c(0xE6EBF2),
        scrim = c(0x000000),
        surfaceDim = c(0xD5DEE9),
        surfaceBright = c(0xFAFCFF),
        surfaceContainerLowest = c(0xFFFFFF),
        surfaceContainerLow = c(0xEEF3F9),
        surfaceContainer = c(0xE8EEF6),
        surfaceContainerHigh = c(0xE1E9F3),
        surfaceContainerHighest = c(0xD9E2EE),
    )
}
