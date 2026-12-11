package dev.jarvis.assistant.settings

// Pure Kotlin on purpose (no android.* imports) so it can be unit-tested on the build server.

enum class Script { DEVANAGARI, LATIN, MIXED, NONE }

enum class Lang { ENGLISH, HINDI, MARATHI, INDIC_UNSURE, UNKNOWN }

/**
 * What one message looks like. [lang] is [Lang.INDIC_UNSURE] when the message is clearly Hindi or Marathi but the words
 * don't tell which. [mixedWithEnglish] is true when Hindi or Marathi is mixed with English words (Hinglish and the like).
 * [confident] is false for short or ambiguous messages ("ok", "haha", "lol bhai"), which must never change the language.
 */
data class Detected(
    val script: Script,
    val lang: Lang,
    val mixedWithEnglish: Boolean,
    val confident: Boolean,
    /**
     * True when a message with Hindi or Marathi words is built on English: English clearly outnumbers the Hindi or Marathi
     * words. The personality and profanity policy follows this base language, not the foreign words. Ties go to Hindi or
     * Marathi, which is the side that never forces profanity.
     */
    val englishBase: Boolean = false,
) {
    val isIndic: Boolean get() = lang == Lang.HINDI || lang == Lang.MARATHI || lang == Lang.INDIC_UNSURE
    /** Hindi or Marathi is the base language of the message (the policy for those languages applies). */
    val indicBase: Boolean get() = isIndic && !englishBase
}

/**
 * A small word-list detector for the styles JARVIS supports: English, Hindi and Marathi, in Devanagari or in Latin letters,
 * and mixes of them. It is a heuristic and says so through [Detected.confident]; it never replaces the model's own
 * judgement, it gives the model a concrete, checked statement about the user's latest message so that it does not have to
 * guess the script and register.
 *
 * Words that both languages share ("nahi", "yaar", "tu", "ho") score nothing. Only words that point one way count.
 */
object LanguageDetector {
    private const val DEV_START = 'ऀ'
    private const val DEV_END = 'ॿ'
    private val WORD = Regex("[\\p{L}\\p{M}]+")

    // ---- Latin (Romanized). Spelling varies a lot in chat, so common variants are listed.
    private val marathiLatin = setOf(
        "mala", "tula", "tuzha", "tujha", "tuzhi", "tujhi", "majha", "mazha", "maza", "majhi", "mazhi", "mazya", "majhya", "tujhya", "tuzhya",
        "aahe", "ahe", "aahes", "ahes", "aahet", "ahet", "aahot", "nako", "nakos", "kay", "kaay", "kasa", "kashi", "kase", "kuthe", "kuthun",
        "kadhi", "khup", "khupach", "mhanje", "mhanun", "mhantat", "vatto", "vatte", "vatata", "vatat", "bhau", "aho", "amhi", "tumhi", "mi",
        "karto", "karte", "karaycha", "karayla", "kela", "keli", "kele", "zala", "jhala", "zali", "jhali", "zale", "jhale", "pahije", "pahijet",
        "kiti", "barobar", "bagh", "baghto", "ata", "udya", "kalchya", "aaplya", "aapla", "tar", "hoy", "nahiye", "nahis", "nahit", "ase", "asa",
        "tyala", "tila", "tyani", "tyachi", "tyacha", "ithe", "tithe", "kunala", "kon", "aani", "jhakaas", "jhakkas", "lai", "bavlat", "baavlat",
        "chavat", "mhatla", "mhanalo", "sangto", "sangte", "sang", "bolto", "bolte", "chalto", "chalte", "yeto", "yete", "jato", "jate",
        "basla", "basto", "basat", "dya", "de", "ghe", "ghya", "pan", "mag", "kasla", "kasli", "kaisa",
        "madhe", "hotay", "hotoy", "hoto", "hote", "zhavla", "zhavli", "jhavla", "jhavli", "asta", "asti", "asto", "jar", "aai", "lagto", "lagte",
        "disto", "diste", "dista", "bolu", "karu", "karuya", "jauya", "bhetuya", "bhetu", "chalel", "mhanto", "mhanate", "kuthla", "kuthli",
        "tumhala", "amhala", "tyachya", "tichya", "nahiye", "nahich", "ka", "re", "ga",
    ) - setOf("de", "kaisa", "pan", "tar", "ase", "asa", "mi", "kon", "mag", "sang", "ata", "ghe", "lai", "dya", "ka", "re", "ga")
    private val marathiLatinWeak = setOf("pan", "tar", "mi", "kon", "mag", "sang", "ata", "ghe", "lai", "dya", "asa", "ase")

    private val hindiLatin = setOf(
        "hai", "hain", "mujhe", "tujhe", "tumhe", "tumhein", "mera", "meri", "mere", "tera", "teri", "tere", "tumhara", "tumhari", "hamara",
        "kya", "kyun", "kyu", "kyon", "kaise", "kaisa", "kaisi", "kahan", "kab", "kaun", "kisne", "kisko", "aap", "tum", "main", "mein",
        "hum", "bohot", "bahut", "accha", "acha", "achha", "theek", "thik", "abhi", "yahan", "wahan", "karna", "karo", "karta", "karti",
        "kiya", "tha", "thi", "hoga", "hogi", "raha", "rahi", "rahe", "lekin", "aur", "bhi", "toh", "kuch", "chahiye", "matlab", "samajh",
        "samajhta", "samajhti", "bol", "bolo", "bata", "batao", "dekh", "dekho", "chal", "chalo", "nahin", "mat", "kal", "aaj", "sab", "kyunki",
        "isliye", "phir", "fir", "ab", "agar", "jab", "tab", "kisi", "unko", "usko", "isko", "unhe", "use", "wo", "woh", "ye", "yeh", "is", "us",
    ) - setOf("is", "us", "ye", "kal", "aaj", "chal", "bol", "dekh", "ab", "use", "tum", "main", "hum", "mein", "ye")
    private val hindiLatinWeak = setOf("tum", "main", "hum", "mein", "ye", "ab", "chal", "bol", "dekh", "kal", "aaj")

    // Words that point to English when Hindi or Marathi is mixed in.
    private val english = setOf(
        "the", "is", "are", "was", "were", "you", "your", "what", "why", "how", "when", "where", "who", "i", "am", "my", "me", "it", "this",
        "that", "and", "of", "to", "in", "on", "for", "with", "can", "do", "don't", "dont", "not", "hello", "hi", "please", "thanks", "thank",
        "just", "really", "so", "but", "be", "have", "has", "will", "would", "should", "tell", "give", "make", "a", "an", "about", "from",
        "there", "here", "if", "or", "no", "yes", "okay", "ok", "good", "bad", "like", "know", "think", "going", "want", "need", "get", "got",
    )

    // ---- Devanagari
    private val marathiDev = setOf(
        "आहे", "आहेस", "आहेत", "आहोत", "नाही", "नको", "नकोस", "मला", "तुला", "तुझा", "तुझी", "तुझे", "माझा", "माझी", "माझे", "काय", "आणि", "करतो", "करते",
        "करायचं", "होतं", "होता", "होती", "वाटतो", "वाटते", "वाटतं", "खूप", "म्हणजे", "म्हणून", "मी", "आम्ही", "तुम्ही", "पण", "कसा", "कशी", "कसं",
        "कुठे", "कधी", "झालं", "झाला", "झाली", "पाहिजे", "किती", "बरोबर", "आता", "उद्या", "हो", "ते", "त्याला", "तिला", "इथे", "तिथे", "कोण", "सांग",
    ) - setOf("हो", "ते", "मी", "पण", "कोण", "सांग")
    private val hindiDev = setOf(
        "है", "हैं", "नहीं", "नहि", "मुझे", "तुझे", "तुम्हें", "तुम्हे", "मेरा", "मेरी", "मेरे", "तेरा", "तेरी", "तेरे", "तुम्हारा", "क्या", "क्यों", "कैसे", "कैसा",
        "कहाँ", "कहां", "कब", "कौन", "आप", "तुम", "मैं", "हम", "बहुत", "अच्छा", "ठीक", "अभी", "यहाँ", "यहां", "वहाँ", "करना", "करो", "करता", "करती", "किया",
        "था", "थी", "थे", "होगा", "होगी", "रहा", "रही", "रहे", "लेकिन", "और", "भी", "तो", "कुछ", "चाहिए", "मतलब", "समझ", "समझता", "समझती", "बोल", "बता",
        "देख", "चल", "चलो", "मत", "कल", "आज", "सब", "क्योंकि", "इसलिए", "फिर", "अगर", "जब", "तब", "उसको", "उसे", "इसे",
    ) - setOf("तो", "और", "भी", "कल", "आज", "सब", "चल", "देख", "बोल", "बता", "तुम", "हम", "मत", "समझ", "फिर", "जब", "तब")

    private fun wordsOf(text: String): List<String> = WORD.findAll(text.lowercase()).map { it.value }.toList()

    private fun isDevanagari(c: Char) = c in DEV_START..DEV_END

    fun detect(text: String): Detected {
        val dev = text.count { isDevanagari(it) && Character.isLetter(it) }
        val lat = text.count { it.isLetter() && it.code < 0x250 }
        val script = when {
            dev == 0 && lat == 0 -> Script.NONE
            lat == 0 -> Script.DEVANAGARI
            dev == 0 -> Script.LATIN
            else -> Script.MIXED
        }
        if (script == Script.NONE) return Detected(Script.NONE, Lang.UNKNOWN, false, false)

        val words = wordsOf(text)
        var mr = 0
        var hi = 0
        var en = 0
        var latinWords = 0
        var indicLatinWords = 0
        for (w in words) {
            val isDevWord = w.any { isDevanagari(it) }
            if (isDevWord) {
                if (w in marathiDev) mr += 3
                if (w in hindiDev) hi += 3
            } else {
                latinWords++
                if (w in marathiLatin || w in marathiLatinWeak || w in hindiLatin || w in hindiLatinWeak) indicLatinWords++
                if (w in marathiLatin) mr += 3
                if (w in marathiLatinWeak) mr += 1
                if (w in hindiLatin) hi += 3
                if (w in hindiLatinWeak) hi += 1
                if (w in english) en++
            }
        }
        // Devanagari with no recognised word is still Indic (Hindi or Marathi), just unsure which.
        val indicScore = mr + hi
        val devWordCount = words.count { w -> w.any { isDevanagari(it) } }
        val indic = indicScore >= 3 || (devWordCount > 0 && dev >= lat)
        if (!indic) {
            val englishy = en >= 1 || latinWords >= 1
            return Detected(script, if (englishy) Lang.ENGLISH else Lang.UNKNOWN, false, confident = en >= 3 && indicScore == 0)
        }
        val lang = when {
            mr - hi >= 3 -> Lang.MARATHI
            hi - mr >= 3 -> Lang.HINDI
            else -> Lang.INDIC_UNSURE
        }
        // English words mixed into an Indic message (or Indic words into an English one) make it a mix.
        val mixed = en >= 2 || (script == Script.MIXED) || (script == Script.DEVANAGARI && latinWords >= 1)
        val confident = indicScore >= 3 && lang != Lang.INDIC_UNSURE || (devWordCount >= 2 && lang != Lang.INDIC_UNSURE)
        // Base language: English only when it clearly outnumbers the Hindi or Marathi words (Latin letters only).
        val englishBase = script == Script.LATIN && en >= 3 && en - indicLatinWords >= 2
        return Detected(script, lang, mixed || englishBase, confident, englishBase)
    }

    /**
     * The style to reply in, from the most recent user messages (oldest first). The newest message decides, unless it is
     * short or unclear (a single English word, "ok", an emoji): then the conversation's established Hindi or Marathi style
     * stays. A clear, longer English message ends it. Returns null when there is nothing to go on.
     */
    fun conversation(recentUserTexts: List<String>): Detected? {
        val texts = recentUserTexts.filter { it.isNotBlank() }.takeLast(4)
        if (texts.isEmpty()) return null
        val latest = detect(texts.last())
        if (latest.confident) return latest
        val earlier = texts.dropLast(1).map { detect(it) }.lastOrNull { it.isIndic && it.confident }
        if (latest.lang == Lang.ENGLISH && !latest.confident && earlier != null) return earlier
        if (latest.script == Script.NONE && earlier != null) return earlier
        if (latest.isIndic) {
            // Unsure which language: use an earlier clear one if it is the same script, otherwise stay unsure.
            if (earlier != null && earlier.script == latest.script) return earlier.copy(mixedWithEnglish = latest.mixedWithEnglish || earlier.mixedWithEnglish)
            return latest
        }
        return latest
    }
}
