package dev.jarvis.assistant.ui.tour

import dev.jarvis.assistant.ui.Screen

/** The parts of the screen the tour can point at. Each is marked with Modifier.tourAnchor where it is drawn. */
enum class TourAnchor { SettingsButton, ProvidersRow, PersonalityRow, AppearanceRow, Composer }

/** The tour is split into parts so a person can skip one part (for example, the AI setup they already did) and keep the rest. */
enum class TourPart { Welcome, Ai, Personal, Chat, Finish }

/** One step: what to say, which screen to be on, and what (if anything) to light up on it. */
data class TourStep(val part: TourPart, val title: String, val body: String, val screen: Screen, val anchor: TourAnchor? = null)

/**
 * The onboarding tour as plain data and plain functions (no Android types), so every rule is tested on the JVM.
 * The tour only explains and moves between screens; it never changes a setting, a key or a provider.
 */
object OnboardingModel {
    /** The one stored flag (a boolean in the settings file, written on its own). Absent means the tour has not been finished or skipped. */
    const val KEY_NAME = "onboarding_done"

    val steps: List<TourStep> = listOf(
        TourStep(
            TourPart.Welcome, "Welcome to JARVIS",
            "I'm your personal AI assistant. This short tour shows you how to get set up. You can skip it at any time and replay it later from Settings.",
            Screen.Home,
        ),
        TourStep(
            TourPart.Ai, "Settings is where you set me up",
            "This gear opens Settings. I'll open it for you on the next step.",
            Screen.Home, TourAnchor.SettingsButton,
        ),
        TourStep(
            TourPart.Ai, "Choose an AI to think with",
            "I need an AI provider to answer you. AI providers is where you add one.",
            Screen.Settings, TourAnchor.ProvidersRow,
        ),
        TourStep(
            TourPart.Ai, "Add your key",
            "Pick a provider, open it, paste the API key from that provider's website, then press Test. Gemini and Groq have free plans; check each site for its current limits. Your keys are stored on this phone.",
            Screen.Providers,
        ),
        TourStep(
            TourPart.Personal, "Set my personality",
            "Personal Intelligence is where you choose how I talk: how much I joke, roast and swear, what I call you, and your own instructions.",
            Screen.Settings, TourAnchor.PersonalityRow,
        ),
        TourStep(
            TourPart.Personal, "Make it look like yours",
            "Appearance has themes, light and dark mode, text size and the colour of the orb.",
            Screen.Settings, TourAnchor.AppearanceRow,
        ),
        TourStep(
            TourPart.Chat, "Ask me anything",
            "Type here and send. While I think, the orb glows. Then my answer is written out.",
            Screen.Home, TourAnchor.Composer,
        ),
        TourStep(
            TourPart.Chat, "Chats and drafts",
            "Chats, at the top, has every conversation. A message you leave unsent is kept as a draft you can bring back.",
            Screen.Home,
        ),
        TourStep(
            TourPart.Finish, "You're ready",
            "That's it. You can replay this tour any time from Settings.",
            Screen.Home,
        ),
    )

    /** Starts by itself only when the saved flag has really been read and says the tour was never finished. Unknown (null) never starts it. */
    fun shouldAutoStart(done: Boolean?): Boolean = done == false

    fun isFirst(i: Int) = i <= 0
    fun isLast(i: Int) = i >= steps.lastIndex

    /** The next step, or null when [i] was the last (the tour is finished). */
    fun next(i: Int): Int? = if (isLast(i)) null else i + 1

    /** The step before [i]; the first step stays the first. */
    fun back(i: Int): Int = (i - 1).coerceAtLeast(0)

    /** The first step of the next part, or null when there is no later part. Skipping a part never skips the finish. */
    fun skipPart(i: Int): Int? {
        val part = steps.getOrNull(i)?.part ?: return null
        val at = (i + 1..steps.lastIndex).firstOrNull { steps[it].part != part }
        return at
    }

    /** Whether "Skip this part" is worth showing: there is a later part and this one is not the welcome or the finish. */
    fun canSkipPart(i: Int): Boolean {
        val part = steps.getOrNull(i)?.part ?: return false
        return part != TourPart.Welcome && part != TourPart.Finish && skipPart(i) != null
    }

    fun counter(i: Int): String = "${(i + 1).coerceIn(1, steps.size)} of ${steps.size}"
}
