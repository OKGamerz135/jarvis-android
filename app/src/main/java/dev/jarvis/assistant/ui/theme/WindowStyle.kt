package dev.jarvis.assistant.ui.theme

/**
 * How the window and system bars follow the active theme. Pure.
 *
 * The bar icon style used to follow the Light/Dark mode flag. A custom theme can have a light background in Dark mode (or the
 * reverse), so the icons now follow the actual background: light icons on a dark background, dark icons on a light one.
 * For the shipped JARVIS backgrounds this gives the same answer as the mode flag did.
 */
object WindowStyle {
    /** True when light (white) icons are needed because [background] is dark. Uses whichever of black or white reads better on it. */
    fun isDarkBackground(background: Int): Boolean = AccentDerivation.onColor(background) == 0xFFFFFFFF.toInt()
}
