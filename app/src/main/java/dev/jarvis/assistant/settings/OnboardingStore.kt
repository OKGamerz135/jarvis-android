package dev.jarvis.assistant.settings

/** What the app knows about the onboarding flag. [done] is null until the saved value has really been read; the tour never starts on null. */
data class OnboardingState(val done: Boolean? = null)
