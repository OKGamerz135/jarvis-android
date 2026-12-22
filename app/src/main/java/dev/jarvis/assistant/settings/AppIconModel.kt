package dev.jarvis.assistant.settings

/**
 * The launcher icons that ship inside the app. Android cannot change its own icon to a new picture at run time; what it
 * can do is switch between icons that are already declared in the manifest as activity aliases. Exactly one alias is
 * enabled at a time. No stored key is used: Android itself remembers which alias is enabled.
 */
enum class AppIcon(val label: String, val aliasName: String, val defaultEnabled: Boolean) {
    J("JARVIS", "LauncherJ", true),
    Orbit("Orbit", "LauncherOrbit", false),
    Halo("Halo", "LauncherHalo", false),
    Facet("Facet", "LauncherFacet", false),
    Streak("Streak", "LauncherStreak", false),
    Loop("Loop", "LauncherLoop", false),
    Node("Node", "LauncherNode", false),
}

/** What Android reports for one alias, without Android types so the JVM can test the choice. */
enum class AliasState { Default, Enabled, Disabled }

object AppIconModel {
    /** The icon in use: the first alias that is on. With nothing on (which should not happen) the default is shown. */
    fun current(states: Map<AppIcon, AliasState>): AppIcon =
        AppIcon.entries.firstOrNull { icon ->
            when (states[icon] ?: AliasState.Default) {
                AliasState.Enabled -> true
                AliasState.Disabled -> false
                AliasState.Default -> icon.defaultEnabled
            }
        } ?: AppIcon.J

    /**
     * The order of changes to make: the chosen icon is turned on FIRST, then every other icon is turned off, so the phone
     * never has a moment with no launcher icon at all.
     */
    fun plan(selected: AppIcon): List<Pair<AppIcon, Boolean>> =
        listOf(selected to true) + AppIcon.entries.filter { it != selected }.map { it to false }

    const val HINT = "Your launcher may take a few seconds to show the new icon, and on some phones the app closes once while it changes."
}
