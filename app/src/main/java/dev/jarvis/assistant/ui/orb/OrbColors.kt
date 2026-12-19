package dev.jarvis.assistant.ui.orb

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** The colour the person chose for the orb in Appearance; null means "use the theme colour". Provided once, at the top of the app. */
val LocalOrbColor = staticCompositionLocalOf<Color?> { null }
