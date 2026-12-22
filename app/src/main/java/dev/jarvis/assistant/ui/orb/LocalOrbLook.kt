package dev.jarvis.assistant.ui.orb

import androidx.compose.runtime.staticCompositionLocalOf
import dev.jarvis.assistant.settings.OrbLookLevels

/** The orb darkness and glow the person chose in Appearance (automatic when nothing is saved). */
val LocalOrbLook = staticCompositionLocalOf { OrbLookLevels() }
