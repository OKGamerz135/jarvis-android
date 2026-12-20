package dev.jarvis.assistant.settings

// Pure Kotlin on purpose (no android.* imports) so it can be unit-tested on the build server.

/**
 * The note added to the newest user message of every request (never saved, never shown). Models weigh the last message far
 * more than the system prompt, so this is where the app states, from what the user actually wrote, how the personality
 * slider applies and the reply size.
 *
 * Policy: English by default. Hindi and Marathi are not supported, so a message clearly in them gets an English reply that
 * says so once. Nothing switches language on its own. It adds no setting and stores nothing.
 */
object StyleReminder {
    fun build(level: Int, preferredLanguage: String, recentUserTexts: List<String>): String {
        val detected = LanguageDetector.conversation(recentUserTexts)
        val language = languageNote(preferredLanguage, detected)
        val l = level.coerceIn(0, Profanity.MAX)
        val personality = Profanity.reminder(l, languageClause = false)
        val parts = listOf(language, personality).filter { it.isNotBlank() }
        // The size cue goes last, from the length of what the user actually typed. Only when there is already a note, so an
        // English chat at Off stays exactly as it was.
        val shape = if (parts.isEmpty()) "" else shapeNote(recentUserTexts.lastOrNull { it.isNotBlank() })
        return (parts + shape).filter { it.isNotBlank() }.joinToString("\n")
    }

    /** How big the reply should be, decided in code from the user's last message so the model does not have to guess. */
    fun shapeNote(latest: String?): String {
        val words = latest?.let { Regex("[\\p{L}\\p{M}]+").findAll(it).count() } ?: return ""
        val size = when {
            words <= 5 -> "My message is very short, so reply in one short line (a few words to one sentence), like a friend texting back."
            words <= 18 -> "My message is short, so keep the reply to one or two short sentences unless I asked for detail."
            else -> "Keep the reply only as long as my question needs; no padding, no repeated points."
        }
        return "[App note, not part of my message; never quote or mention it. Size: $size No emojis unless I used them, no filler opening, and do not explain jokes.]"
    }

    /**
     * Hindi and Marathi are not supported. When the user's own words are clearly Hindi or Marathi the note says to answer in
     * English and say so once. Anything else adds no language note: English is the default and nothing switches on its own.
     */
    fun languageNote(preferredLanguage: String, d: Detected?): String {
        if (d == null || !d.isIndic || d.englishBase) return ""
        return "[App note, not part of my message; never quote or mention it. Language: my message is in Hindi or Marathi, which " +
            "are not supported. Reply in English, and tell me once, briefly, that Hindi and Marathi are not supported.]"
    }
}
