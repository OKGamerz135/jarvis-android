package dev.jarvis.assistant.settings

/**
 * T-18. The text of the Help screen, as plain data so the JVM can test it. It only describes what the app really has today;
 * it contains no web address (the app has no verified help links) and nothing here changes a setting.
 */
object HelpContent {
    data class Section(val title: String, val lines: List<String>)

    val sections: List<Section> = listOf(
        Section(
            "Getting started",
            listOf(
                "1. Open Settings with the gear in the top right corner.",
                "2. Open AI providers, pick one, paste its key and press Test.",
                "3. Type a message at the bottom and press the round button to send.",
            ),
        ),
        Section(
            "What each setting does",
            listOf(
                "Personal Intelligence: how JARVIS talks (humour, roasts and profanity), what it calls you and your own instructions.",
                "Memory: what JARVIS remembers about you, and whether it remembers at all.",
                "Drafts: messages you left unsent, kept so you can bring them back.",
                "AI providers: your keys, the Test button and which provider answers.",
                "Appearance: light, dark or system mode, themes, text size, and whether the orb is shown and what colour it is.",
                "Diagnostics log: details of recent AI calls. It never holds keys, prompts or replies.",
                "Future updates: what is planned. Nothing there works yet.",
            ),
        ),
        Section(
            "In a chat",
            listOf(
                "Under each message are Copy and Share. The three dots show the time, the model and, on the newest reply, Retry.",
                "Chats, at the top, lists every conversation. A message left unsent is kept as a draft.",
                "JARVIS replies in English. Hindi and Marathi are not supported.",
            ),
        ),
    )

    const val KEYS_TITLE = "Where to get a key"
    const val KEYS_INTRO = "Each provider gives you its own key on its own website. Your keys are stored on this phone."

    const val FONT_TITLE = "Open-source font"
    fun fontLine(name: String, licence: String) = "JARVIS uses the $name typeface, licensed under the $licence."
}
