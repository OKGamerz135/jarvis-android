package dev.jarvis.assistant.settings

/** The four groups on the Settings hub, in the order they are shown. */
enum class HubGroup(val title: String) {
    Assistant("Assistant"),
    Connections("Connections"),
    Look("Look"),
    Support("Support"),
}

/** Everything that appears on the hub. [Updates] is the app-update card. */
enum class HubEntry { PersonalIntelligence, Memory, Drafts, Providers, Appearance, AppIcon, Help, Tour, Diagnostics, FutureUpdates, Updates }

/** What the Settings hub shows, as plain functions with no Android types so the JVM can test it. */
object SettingsHubModel {
    /** Which entries sit in which group, in display order. Every entry appears exactly once. */
    val layout: List<Pair<HubGroup, List<HubEntry>>> = listOf(
        HubGroup.Assistant to listOf(HubEntry.PersonalIntelligence, HubEntry.Memory, HubEntry.Drafts),
        HubGroup.Connections to listOf(HubEntry.Providers),
        HubGroup.Look to listOf(HubEntry.Appearance, HubEntry.AppIcon),
        HubGroup.Support to listOf(HubEntry.Help, HubEntry.Tour, HubEntry.Diagnostics, HubEntry.FutureUpdates, HubEntry.Updates),
    )

    /** Shown before the saved choice has been read, and whenever it could not be read. */
    const val APPEARANCE_FALLBACK = "Mode, themes and text size"

    /**
     * "JARVIS · System": the theme in use and the mode. It never waits for a read and never guesses: until BOTH saved values
     * have been read, and when the themes could not be read, the static fallback is shown instead.
     */
    fun appearanceSubtitle(mode: AppearanceState, themes: ThemeState): String {
        if (mode.status != AppearanceLoadStatus.Loaded) return APPEARANCE_FALLBACK
        if (themes.status != AppearanceLoadStatus.Loaded || themes.hasReadProblem) return APPEARANCE_FALLBACK
        val name = StudioModel.gallery(themes).firstOrNull { it.inUse }?.name ?: return APPEARANCE_FALLBACK
        return "$name · ${mode.mode.label}"
    }
}
