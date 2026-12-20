package dev.jarvis.assistant.settings

/**
 * T-17. Whether the JARVIS orb is drawn in the chat and on the empty chat screen. One stored yes/no value, written on its own.
 * Nothing stored means shown. The preview in Appearance is always shown, so the colour can still be picked while the orb is off.
 */
object OrbVisibility {
    const val KEY_NAME = "orb_visible"
    const val DEFAULT = true
}

/** [loaded] is false until the saved value has really been read; a choice is never written before that. */
data class OrbVisibleState(val visible: Boolean = OrbVisibility.DEFAULT, val loaded: Boolean = false)
