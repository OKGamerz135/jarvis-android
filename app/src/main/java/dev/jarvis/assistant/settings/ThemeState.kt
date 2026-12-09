package dev.jarvis.assistant.settings

import dev.jarvis.assistant.ui.theme.ThemePresets

/**
 * What the app knows about the saved theme: which one is active and which custom themes could be read. Until the first read
 * finishes (or fails) it is the JARVIS default, as a display value only; it is never written back. A failed or unreadable
 * theme store therefore always means "JARVIS, no custom themes", and never stops the app from starting.
 */
data class ThemeState(
    val activeRaw: String? = null,
    val themes: List<ThemeSpec> = emptyList(),
    val library: LibraryStatus = LibraryStatus.Empty,
    val droppedEntries: Int = 0,
    val status: AppearanceLoadStatus = AppearanceLoadStatus.Loading,
) {
    /** The theme really in effect: a dangling or unknown stored reference counts as JARVIS. */
    val activeRef: ThemeRef get() = ThemeRef.resolve(activeRaw, themes, ThemePresets.ids)

    /** True when the saved themes could not be fully read, so the Studio can say so. */
    val hasReadProblem: Boolean
        get() = status == AppearanceLoadStatus.Failed || library == LibraryStatus.Corrupt || library == LibraryStatus.FutureVersion
}

object ThemeStateFactory {
    /** Builds the state from the two stored strings. Never throws; unreadable parts are simply left out. */
    fun fromStored(activeRaw: String?, themesRaw: String?): ThemeState {
        val lib = ThemeCodec.decode(themesRaw)
        return ThemeState(activeRaw, lib.themes, lib.status, lib.droppedEntries, AppearanceLoadStatus.Loaded)
    }
}
