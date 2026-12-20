package dev.jarvis.assistant.ui.tour

import dev.jarvis.assistant.ai.PromptBuilder
import dev.jarvis.assistant.settings.JarvisSettings

/**
 * T-18. The rules of the first-run welcome and the "what should I call you" prompt, as plain functions with no Android types so
 * the JVM can test them. The welcome only draws and ends; it never changes a setting, a key or a provider and makes no request.
 */
object WelcomeModel {
    /** The welcome ends by itself after this long (a tap or Back ends it sooner). */
    const val AUTO_END_MS = 4500L

    /** With animations turned off there is nothing to watch, so it is shorter. */
    const val AUTO_END_REDUCED_MS = 2000L

    /** How long the floating Chats / New chat / Settings pill takes to fade in once the welcome is gone. */
    const val CORE_BAR_FADE_MS = 700

    /** The orb fades in first, then the words. */
    const val ORB_FADE_MS = 1400
    const val TEXT_FADE_MS = 900

    fun autoEndMs(reducedMotion: Boolean): Long = if (reducedMotion) AUTO_END_REDUCED_MS else AUTO_END_MS

    /**
     * Whether the welcome is on screen. Only when the saved flag was really read and says the tour was never finished or skipped
     * (so existing users who finished it are never shown it again), and only until it has ended once in this launch.
     */
    fun show(onboardingDone: Boolean?, endedThisLaunch: Boolean): Boolean = onboardingDone == false && !endedThisLaunch

    /** The tour starts only after the welcome has ended. */
    fun startTour(onboardingDone: Boolean?, welcomeEnded: Boolean, tourStep: Int): Boolean =
        OnboardingModel.shouldAutoStart(onboardingDone) && welcomeEnded && tourStep < 0

    const val WELCOME_TITLE = "JARVIS"
    const val WELCOME_LINE = "At your service."
    const val WELCOME_HINT = "Tap to continue"
}

/** The one question asked when the tour ends: what JARVIS should call the person. It reuses the existing "address_as" setting. */
object AddressPromptModel {
    /** What JARVIS says until a name is chosen. */
    val DEFAULT: String = JarvisSettings().addressAs

    /** Asked only once the saved settings have been read, and only while the name is empty or still the built-in default. */
    fun shouldAsk(current: String?): Boolean = current != null && (current.isBlank() || current.trim() == DEFAULT)

    /** What is saved: one line, trimmed, cut to the same length as the Settings box. Null when there is nothing to save. */
    fun clean(input: String): String? =
        input.replace(Regex("[\\r\\n\"]+"), " ").replace(Regex("\\s+"), " ").trim().take(PromptBuilder.MAX_SHORT_FIELD).trim().ifEmpty { null }

    fun question() = "What should I call you?"
    fun explain(current: String): String {
        val now = current.trim().ifEmpty { DEFAULT }
        return "Right now I call you \u201C$now\u201D. Type a name or title if you would like something else. You can change it any time in Settings, under Personal Intelligence."
    }
}
