package dev.jarvis.assistant.settings

/**
 * How the app picks Light or Dark. [System] follows the phone; [Light] and [Dark] force one.
 * Pure Kotlin (no android.*) so every rule here can be unit-tested on the build server.
 */
enum class AppearanceMode(val wire: String, val label: String) {
    System("System", "System"),
    Light("Light", "Light"),
    Dark("Dark", "Dark"),
}

/** The stored form. A missing, unknown or corrupt value is read as [AppearanceMode.System]; it is never "repaired" on disk. */
object AppearanceCodec {
    /** The DataStore preference name. */
    const val KEY_NAME = "appearance_mode"

    fun decode(raw: String?): AppearanceMode = AppearanceMode.entries.firstOrNull { it.wire == raw } ?: AppearanceMode.System

    fun encode(mode: AppearanceMode): String = mode.wire
}

/** Which variants a theme provides. The shipped JARVIS theme has both; future themes may declare only one. */
enum class ThemeVariants { Both, LightOnly, DarkOnly }

/** Why the variant shown differs from the one that was asked for. */
enum class AppearanceLimit { NoDarkVariant, NoLightVariant }

/** [dark] is what is shown. [limit] is non-null when the requested variant was unavailable and the theme's other one is shown. */
data class ResolvedAppearance(val dark: Boolean, val limit: AppearanceLimit?)

object AppearanceResolver {
    /**
     * The one place that turns a saved mode plus the phone's mode into what is shown. Compose, the window background and the
     * system-bar icons all take [ResolvedAppearance.dark] from here. The saved mode is never changed by this: if the theme
     * lacks the requested variant it shows the one it has and reports [ResolvedAppearance.limit] so the UI can say so.
     */
    fun resolve(mode: AppearanceMode, systemDark: Boolean, supports: ThemeVariants = ThemeVariants.Both): ResolvedAppearance {
        val wantDark = when (mode) {
            AppearanceMode.System -> systemDark
            AppearanceMode.Light -> false
            AppearanceMode.Dark -> true
        }
        return when {
            wantDark && supports == ThemeVariants.LightOnly -> ResolvedAppearance(false, AppearanceLimit.NoDarkVariant)
            !wantDark && supports == ThemeVariants.DarkOnly -> ResolvedAppearance(true, AppearanceLimit.NoLightVariant)
            else -> ResolvedAppearance(wantDark, null)
        }
    }
}
