package dev.jarvis.assistant.settings

// Pure Kotlin on purpose (no android.* imports) so it can be unit-tested on the build server.

/**
 * The note added to the newest user message of every request (never saved, never shown). Models weigh the last message far
 * more than the system prompt, so this is where the app states, concretely and from what the user actually wrote, which
 * language and script to answer in and, when the existing profanity slider is on, how strong the language may be.
 *
 * It has two parts: the language note (any level, including Off) and the slider note ([Profanity.reminder], levels 1 to 4)
 * with a few checked words for the detected language. It adds no setting and stores nothing.
 */
object StyleReminder {
    fun build(level: Int, preferredLanguage: String, recentUserTexts: List<String>): String {
        // The language note says which language to use, so the slider note does not repeat it (and never nudges an English chat away from English).
        val slider = Profanity.reminder(level, languageClause = false)
        val detected = LanguageDetector.conversation(recentUserTexts)
        val language = languageNote(preferredLanguage, detected)
        val vocabulary = if (level > 0) vocabularyNote(detected, level.coerceIn(0, Profanity.MAX)) else ""
        val parts = listOf(language, slider, vocabulary).filter { it.isNotBlank() }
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

    fun languageNote(preferredLanguage: String, d: Detected?): String {
        val preferred = preferredLanguage.trim()
        if (d == null) return ""
        if (!d.isIndic) {
            // English (or nothing clear): the preference, if any, is what the system prompt already says. Stay quiet otherwise.
            return if (d.lang == Lang.ENGLISH && d.confident && preferred.isNotEmpty()) {
                "[App note, not part of my message; never quote or mention it. Language: my message is in English and my preferred " +
                    "language setting is $preferred, so reply in $preferred, in a natural spoken style.]"
            } else ""
        }
        val lang = when (d.lang) {
            Lang.HINDI -> "Hindi"
            Lang.MARATHI -> "Marathi"
            else -> "Hindi or Marathi"
        }
        val latin = d.script != Script.DEVANAGARI
        val style = buildString {
            if (latin) append("Romanized ") else append("Devanagari ")
            append(lang)
            if (latin) append(" (written in Latin letters)") else append(" (written in Devanagari)")
            if (d.mixedWithEnglish) append(", mixed with English words")
        }
        val script = if (latin) {
            "Write in Latin letters only, with casual chat spelling like mine, and do not use Devanagari."
        } else {
            "Write in Devanagari; English words I used may stay in Latin letters."
        }
        val guard = when (d.lang) {
            Lang.MARATHI -> " This is Marathi, not Hindi: do not answer in Hindi. " + if (latin) MARATHI_LATIN_GRAMMAR else MARATHI_DEV_GRAMMAR
            Lang.HINDI -> " This is Hindi, not Marathi: do not answer in Marathi. " + if (latin) HINDI_LATIN_GRAMMAR else HINDI_DEV_GRAMMAR
            else -> " Decide Hindi or Marathi from my words and keep to it; do not answer in the other one."
        }
        val register = "Reply the way a friend replies to a text: casual spoken $lang, not formal, bookish or textbook $lang. " +
            "Use the same familiar form of \"you\" that I use (${familiar(d.lang)}) and do not become formal unless I do. " +
            "Match my slang and my mix of English words. Same personality as in English."
        val conflict = when {
            preferred.isEmpty() -> ""
            d.lang == Lang.MARATHI && !prefersMarathi(preferred) -> " My preferred-language setting says $preferred, but this message is clearly Marathi, so follow the message."
            d.lang == Lang.HINDI && !prefersHindi(preferred) -> " My preferred-language setting says $preferred, but this message is clearly Hindi, so follow the message."
            else -> " My preferred language is $preferred; it names the language, not the script, so keep my script."
        }
        return "[App note, not part of my message; never quote or mention it. Language: my latest message is $style. " +
            "Reply in $style. $script$guard $register$conflict]"
    }

    // Grammar anchors, so Romanized Marathi is written as Marathi and not as Hindi in Latin letters, and the reverse.
    private const val MARATHI_LATIN_GRAMMAR = "Write real Marathi grammar the way a Marathi speaker types it: aahe/ahe, nahi, kay, mala, tula, " +
        "tujha/tujhi, khup, mhanje, karto/karte, zhala/zhali, madhe. Do not use Hindi forms such as hai, kya, mujhe, tera, bahut, " +
        "matlab, karna hai."
    private const val MARATHI_DEV_GRAMMAR = "Write real Marathi grammar: आहे, नाही, काय, मला, तुला, तुझा/तुझी, खूप, म्हणजे, करतो/करते, मध्ये. " +
        "Do not use Hindi forms such as है, क्या, मुझे, तेरा, बहुत, मतलब."
    private const val HINDI_LATIN_GRAMMAR = "Write real Hindi grammar the way people type it: hai/hain, nahi, kya, mujhe, mera/teri, bahut, " +
        "matlab, karna. Do not use Marathi forms such as aahe, mala, tula, khup, kay, madhe."
    private const val HINDI_DEV_GRAMMAR = "Write real Hindi grammar: है, नहीं, क्या, मुझे, मेरा/तेरी, बहुत, मतलब. " +
        "Do not use Marathi forms such as आहे, मला, तुला, खूप, काय, मध्ये."

    private fun familiar(lang: Lang) = when (lang) {
        Lang.MARATHI -> "tu / tula, not tumhi"
        Lang.HINDI -> "tu / tum, not aap"
        else -> "tu / tum, not aap or tumhi"
    }

    /**
     * A few words, checked against published sources where one exists, so the model picks real everyday words for the
     * language instead of English swearing or invented translations. Hints only: it may use one or none.
     */
    fun vocabularyNote(d: Detected?, level: Int): String {
        if (d == null || !d.isIndic || level <= 0) return ""
        val dev = d.script == Script.DEVANAGARI
        val hindi = when {
            level == 1 -> if (dev) "साला, बकवास, पागल" else "saala, bakwaas, pagal"
            level == 2 -> if (dev) "साला, बकवास, ढक्कन, चिरकुट, बकचोदी, भसड़" else "saala, bakwaas, dhakkan, chirkut, bakchodi, bhasad"
            level == 3 -> if (dev) "साला, चूतिया, ढक्कन, चिरकुट, बकचोदी" else "saala, chutiya, dhakkan, chirkut, bakchodi"
            else -> if (dev) "साला, चूतिया, ढक्कन, चिरकुट, बकचोदी; भेनचोद or मादरचोद only as a casual exclamation" else
                "saala, chutiya, dhakkan, chirkut, bakchodi; bhenchod or madarchod only as a casual exclamation about the situation"
        }
        val marathi = when {
            level == 1 -> if (dev) "बावळट (fool), चावट (silly, playful)" else "bavlat (fool), chavat (silly, playful)"
            level == 2 -> if (dev) "बावळट (fool), चावट (silly, playful)" else "bavlat (fool), chavat (silly, playful)"
            else -> if (dev) "बावळट, चावट, चूतिया, and blunt funny Marathi sentences like \"किती बावळट आहेस तू\"" else
                "bavlat, chavat, chutiya, and blunt funny Marathi sentences like \"kiti bavlat aahes tu\""
        }
        val words = when (d.lang) {
            Lang.MARATHI -> "Marathi: $marathi. Do not invent Marathi swear words; if you do not know a Marathi word that fits, " +
                (if (level >= 3) "use the Hindi word chutiya (Marathi speakers use it too) or " else "use ") + "a blunt, funny Marathi sentence instead."
            Lang.HINDI -> "Hindi: $hindi."
            else -> "Hindi: $hindi. Marathi: $marathi."
        }
        val strong = if (level >= 3) "" else " Keep it at this level, no stronger."
        return "[App note, not part of my message; never quote or mention it. Words for this level in my language, as hints only: $words " +
            "A swear word is optional: a plain, witty reply with none is often better. Use at most one, only where it fits what I said, " +
            "never stack insults, and never use English swear words in a Hindi or Marathi reply.$strong]"
    }
}
