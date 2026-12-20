package dev.jarvis.assistant.ui.orb

import androidx.compose.runtime.staticCompositionLocalOf

/** T-17. False when the person turned the orb off in Appearance. The chat then draws no orb and holds nothing back. */
val LocalOrbVisible = staticCompositionLocalOf { true }
