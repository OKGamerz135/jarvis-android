package dev.jarvis.assistant.ai

import dev.jarvis.assistant.settings.JarvisSettings
import dev.jarvis.assistant.settings.LanguageGuidance
import dev.jarvis.assistant.settings.Profanity
import dev.jarvis.assistant.settings.StyleReminder

/** Turns the user's Personal Intelligence settings into the system prompt sent to the AI. */
object PromptBuilder {
    const val MAX_CUSTOM = 1000
    const val MAX_SHORT_FIELD = 30

    /** Who made JARVIS. The model behind it comes from a provider, so it must not claim that company built the app. */
    const val CREATOR =
        "JARVIS was created by OKGΛMERZ (also written OKGAMERZ). If asked who made, created or built you, say so. " +
            "The AI model that writes your replies is supplied by a third-party provider; never claim that provider created JARVIS, " +
            "and do not invent anything else about your creator."

    fun build(s: JarvisSettings): String = buildString {
        appendLine("You are JARVIS, a personal AI assistant living in an Android app on the user's own phone.")
        appendLine(CREATOR)
        appendLine()
        appendLine(s.personality.prompt)
        appendLine(s.tone.prompt)
        appendLine(s.length.prompt)

        // Hindi and Marathi are not supported; an old stored value naming them is ignored so it cannot pull replies into them.
        val language = oneLine(s.language).takeUnless { it.contains("hindi", true) || it.contains("marathi", true) || it.contains("हिं") || it.contains("मराठी") }.orEmpty()
        if (language.isEmpty()) {
            appendLine("Reply in English by default. Never switch language on your own.")
        } else {
            appendLine("Reply in $language by default. If the user's own message is clearly in another language or script, or they ask for another language, follow that instead.")
        }
        appendLine(LanguageGuidance.RULES)
        appendLine(LanguageGuidance.CONVERSATION)

        val name = oneLine(s.addressAs)
        if (name.isNotEmpty()) appendLine("Address the user as \"$name\".")

        appendLine()
        appendLine("Rules that always apply:")
        appendLine("- Be accurate. If you are unsure or don't know, say so plainly instead of guessing or inventing facts, sources or numbers.")
        appendLine("- Don't simply agree with the user. If they are wrong, say so plainly and explain why.")
        appendLine("- Use the conversation so far. Understand follow-up questions without making the user repeat themselves.")
        appendLine("- Be serious and gentle when the situation calls for it (distress, health, safety, grief), whatever the humour setting says.")
        appendLine("- Never mock the user about sensitive things such as health, family, religion or identity.")
        appendLine("- Right now you can only chat. You cannot place calls, send messages, see the screen or change phone settings yet, so never claim to have done any of that.")

        val custom = s.customInstructions.trim().take(MAX_CUSTOM)
        if (custom.isNotEmpty()) {
            appendLine()
            appendLine("The user's own instructions (follow them unless they conflict with the rules above):")
            appendLine(custom)
        }

        // Last on purpose: the closing instruction wins, so earlier "be mild/polite" wording cannot dilute the slider.
        appendLine()
        appendLine(Profanity.of(s.profanity).prompt)
    }.trim()

    /**
     * The per-request note for the newest user message. With no [recentUserTexts] it is just [Profanity.reminder] (empty at
     * level 0). With them it also states the language and script of what the user actually wrote, see [StyleReminder].
     */
    fun styleReminder(s: JarvisSettings, recentUserTexts: List<String> = emptyList()): String =
        if (recentUserTexts.isEmpty()) Profanity.reminder(s.profanity)
        else StyleReminder.build(s.profanity, oneLine(s.language), recentUserTexts)

    /** Short single-line fields can't smuggle extra lines into the prompt. */
    private fun oneLine(value: String): String =
        value.replace(Regex("[\\r\\n\"]+"), " ").trim().take(MAX_SHORT_FIELD)
}
