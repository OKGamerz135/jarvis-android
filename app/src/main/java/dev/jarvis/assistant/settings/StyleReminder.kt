package dev.jarvis.assistant.settings

// Pure Kotlin on purpose (no android.* imports) so it can be unit-tested on the build server.

/**
 * The note added to the newest user message of every request (never saved, never shown). Models weigh the last message far
 * more than the system prompt, so this is where the app states, concretely and from what the user actually wrote, which
 * language to answer in and how the existing personality slider applies.
 *
 * Policy (D-8):
 *  - English-base chats get the full profanity slider ([Profanity.reminder]).
 *  - Hindi and Marathi chats (always answered in Romanized letters unless the user explicitly asks for Devanagari) get a
 *    tone ladder instead: the slider changes humour, teasing, sarcasm, directness and length, and swear words are never
 *    prompted. The user's own swearing is not censored or scolded.
 *  - A message that is mostly English with a few Hindi or Marathi words is English-base, see [Detected.englishBase].
 *
 * It adds no setting and stores nothing.
 */
object StyleReminder {
    fun build(level: Int, preferredLanguage: String, recentUserTexts: List<String>): String {
        val detected = LanguageDetector.conversation(recentUserTexts)
        val language = languageNote(preferredLanguage, detected)
        val l = level.coerceIn(0, Profanity.MAX)
        val personality = if (detected != null && detected.indicBase) toneNote(l, detected) else Profanity.reminder(l, languageClause = false)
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

    private fun prefersMarathi(p: String) = p.contains("marathi", true) || p.contains("मराठी")
    private fun prefersHindi(p: String) = p.contains("hindi", true) || p.contains("हिंदी") || p.contains("हिन्दी")

    private fun langName(d: Detected) = when (d.lang) {
        Lang.HINDI -> "Hindi"
        Lang.MARATHI -> "Marathi"
        else -> "Hindi or Marathi"
    }

    fun languageNote(preferredLanguage: String, d: Detected?): String {
        val preferred = preferredLanguage.trim()
        if (d == null) return ""
        if (!d.isIndic) {
            // English (or nothing clear): the preference, if any, is what the system prompt already says. Stay quiet otherwise.
            return if (d.lang == Lang.ENGLISH && d.confident && preferred.isNotEmpty()) {
                "[App note, not part of my message; never quote or mention it. Language: my message is in English and my preferred " +
                    "language setting is $preferred, so reply in $preferred, in Romanized letters and a natural spoken style.]"
            } else ""
        }
        val lang = langName(d)
        if (d.englishBase) {
            return "[App note, not part of my message; never quote or mention it. Language: my latest message is mostly English with " +
                "a few Romanized $lang words. Reply mostly in English and use a few of those words naturally, like I do; do not " +
                "switch fully to $lang.]"
        }
        val wroteDevanagari = d.script == Script.DEVANAGARI
        val style = buildString {
            append("Romanized ").append(lang)
            if (d.mixedWithEnglish) append(", mixed with English words")
        }
        val script = "Write in Latin letters only, with casual chat spelling the way a native speaker types it, and do not use " +
            "Devanagari unless I explicitly ask for it." +
            if (wroteDevanagari) " I wrote in Devanagari, but still reply in Latin letters unless I ask for Devanagari." else ""
        val guard = when (d.lang) {
            Lang.MARATHI -> " This is Marathi, not Hindi: do not answer in Hindi. $MARATHI_GRAMMAR"
            Lang.HINDI -> " This is Hindi, not Marathi: do not answer in Marathi. $HINDI_GRAMMAR"
            else -> " Decide Hindi or Marathi from my words and keep to it; do not answer in the other one."
        }
        val register = "Reply the way a friend replies to a text: casual spoken $lang, not formal, bookish or textbook $lang. " +
            "Use the same familiar form of \"you\" that I use (${familiar(d.lang)}) and do not become formal unless I do. " +
            "Match my slang and my mix of English words. Same personality as in English."
        val conflict = when {
            preferred.isEmpty() -> ""
            d.lang == Lang.MARATHI && !prefersMarathi(preferred) -> " My preferred-language setting says $preferred, but this message is clearly Marathi, so follow the message."
            d.lang == Lang.HINDI && !prefersHindi(preferred) -> " My preferred-language setting says $preferred, but this message is clearly Hindi, so follow the message."
            else -> " My preferred language is $preferred; it names the language, not the script, so reply in Latin letters."
        }
        return "[App note, not part of my message; never quote or mention it. Language: my latest message is $style. " +
            "Reply in Romanized $lang. $script$guard $register$conflict]"
    }

    /**
     * The personality slider for Hindi and Marathi: tone only. Level 0 (Off) adds nothing here; the Off rule in the system
     * prompt is unchanged. No swear words are suggested at any level, and none is required.
     */
    fun toneNote(level: Int, d: Detected): String {
        if (level <= 0) return ""
        val lang = langName(d)
        val tone = when (level) {
            1 -> "friendly and relaxed, light teasing only when it fits, polite but not stiff"
            2 -> "casual friend tone, playful teasing and mild sarcasm, direct"
            3 -> "dry sarcasm, sharper roasts of my decisions and excuses, blunt and direct"
            else -> "the boldest personality: big deadpan roasts and quick, very blunt banter, still short and specific"
        }
        return "[App note, not part of my message; never quote or mention it: personality level $level (${Profanity.levels[level].label}) in $lang. " +
            "Tone: $tone. Do not add swear words on purpose in $lang, and no English swear words either: the humour comes from " +
            "the situation and the wording. If something mild comes out naturally that is fine, and if I swear, do not scold or " +
            "correct me. Roast only what I actually said or did, invent nothing, skip the roast when there is nothing to roast, " +
            "keep the reply as short as my message deserves, and be warm instead if I am hurting.]"
    }

    // Grammar anchors, so Romanized Marathi is written as Marathi and not as Hindi in Latin letters, and the reverse.
    private const val MARATHI_GRAMMAR = "Write real Marathi grammar the way a Marathi speaker types it: aahe/ahe, nahi, kay, mala, tula, " +
        "tujha/tujhi, khup, mhanje, karto/karte, zhala/zhali, madhe. Do not use Hindi forms such as hai, kya, mujhe, tera, bahut, " +
        "matlab, karna hai."
    private const val HINDI_GRAMMAR = "Write real Hindi grammar the way people type it: hai/hain, nahi, kya, mujhe, mera/teri, bahut, " +
        "matlab, karna. Do not use Marathi forms such as aahe, mala, tula, khup, kay, madhe."

    private fun familiar(lang: Lang) = when (lang) {
        Lang.MARATHI -> "tu / tula, not tumhi"
        Lang.HINDI -> "tu / tum, not aap"
        else -> "tu / tum, not aap or tumhi"
    }
}
