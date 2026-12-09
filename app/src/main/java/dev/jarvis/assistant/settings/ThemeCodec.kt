package dev.jarvis.assistant.settings

/** What reading the stored custom themes found. */
enum class LibraryStatus {
    /** Nothing stored yet. */
    Empty,

    /** Read normally. Individual unreadable entries may still have been skipped, see [ThemeLibraryState.droppedEntries]. */
    Ok,

    /** The stored text is not valid. No themes are shown; the stored text is left alone until the person saves something. */
    Corrupt,

    /** Written by a newer version of the app. No themes are shown and nothing may overwrite them. */
    FutureVersion,
}

data class ThemeLibraryState(val themes: List<ThemeSpec>, val status: LibraryStatus, val droppedEntries: Int = 0)

/**
 * The stored form of the custom themes: one JSON text, `{"v":1,"themes":[...]}`, kept under one storage key.
 * Reading never throws and never writes. A bad entry is skipped on its own and the rest still load; unknown fields are ignored
 * so a later version can add some. The JSON is read by a small strict parser in this file instead of org.json, which keeps
 * the model free of Android types (org.json is a stub in unit tests) and adds no dependency.
 */
object ThemeCodec {
    /** Storage key names (the storage itself arrives in a later stage). */
    const val KEY_THEMES = "appearance_themes"
    const val KEY_ACTIVE = "appearance_theme_id"
    const val VERSION = 1

    private const val MAX_INPUT_CHARS = 256 * 1024
    private const val MAX_DEPTH = 8

    fun encode(themes: List<ThemeSpec>): String {
        val sb = StringBuilder()
        sb.append("{\"v\":").append(VERSION).append(",\"themes\":[")
        themes.forEachIndexed { i, t ->
            if (i > 0) sb.append(',')
            writeTheme(sb, t.opaque())
        }
        sb.append("]}")
        return sb.toString()
    }

    fun decode(raw: String?): ThemeLibraryState {
        if (raw == null) return ThemeLibraryState(emptyList(), LibraryStatus.Empty)
        if (raw.length > MAX_INPUT_CHARS) return ThemeLibraryState(emptyList(), LibraryStatus.Corrupt)
        val root = try {
            Parser(raw).parseDocument()
        } catch (e: ParseError) {
            return ThemeLibraryState(emptyList(), LibraryStatus.Corrupt)
        }
        @Suppress("UNCHECKED_CAST")
        val obj = root as? Map<String, Any?> ?: return ThemeLibraryState(emptyList(), LibraryStatus.Corrupt)
        val version = (obj["v"] as? Double)?.takeIf { it == Math.floor(it) }?.toInt()
            ?: return ThemeLibraryState(emptyList(), LibraryStatus.Corrupt)
        if (version > VERSION) return ThemeLibraryState(emptyList(), LibraryStatus.FutureVersion)
        if (version < 1) return ThemeLibraryState(emptyList(), LibraryStatus.Corrupt)
        val list = obj["themes"] as? List<*> ?: return ThemeLibraryState(emptyList(), LibraryStatus.Corrupt)

        val themes = ArrayList<ThemeSpec>()
        val ids = HashSet<String>()
        val names = HashSet<String>()
        var dropped = 0
        for (entry in list) {
            val spec = readTheme(entry)
            if (spec == null || spec.id in ids || ThemeNames.key(spec.name) in names || themes.size >= ThemeLibrary.MAX_THEMES) {
                dropped++
                continue
            }
            ids += spec.id
            names += ThemeNames.key(spec.name)
            themes += spec
        }
        return ThemeLibraryState(themes, if (themes.isEmpty() && dropped == 0) LibraryStatus.Empty else LibraryStatus.Ok, dropped)
    }

    // ---- one theme -------------------------------------------------------------------------------------------------

    private fun writeTheme(sb: StringBuilder, t: ThemeSpec) {
        sb.append("{\"id\":").append(quote(t.id))
        sb.append(",\"name\":").append(quote(t.name))
        sb.append(",\"accent\":").append(quote(hex(t.accent)))
        sb.append(",\"support\":").append(quote(hex(t.support)))
        sb.append(",\"bgDark\":").append(quote(hex(t.background.dark)))
        sb.append(",\"bgLight\":").append(quote(hex(t.background.light)))
        t.chatBackground?.let {
            sb.append(",\"chatBgDark\":").append(quote(hex(it.dark)))
            sb.append(",\"chatBgLight\":").append(quote(hex(it.light)))
        }
        t.userBubble?.let { sb.append(",\"userBubble\":").append(quote(hex(it))) }
        t.assistantBubble?.let { sb.append(",\"assistantBubble\":").append(quote(hex(it))) }
        t.text?.let {
            sb.append(",\"textDark\":").append(quote(hex(it.dark)))
            sb.append(",\"textLight\":").append(quote(hex(it.light)))
        }
        sb.append(",\"textSize\":").append(quote(t.textSize.wire))
        sb.append('}')
    }

    private fun readTheme(entry: Any?): ThemeSpec? {
        @Suppress("UNCHECKED_CAST")
        val o = entry as? Map<String, Any?> ?: return null
        val id = o["id"] as? String ?: return null
        if (!ThemeRef.isValidId(id)) return null
        val rawName = o["name"] as? String ?: return null
        val name = (ThemeNames.check(rawName, emptySet()) as? NameCheck.Ok)?.name ?: return null
        if (name != rawName) return null // stored names are already normalised; anything else was not written by this code

        fun color(key: String): Int? = (o[key] as? String)?.let(::parseHex)
        val accent = color("accent") ?: return null
        val support = color("support") ?: return null
        val bgDark = color("bgDark") ?: return null
        val bgLight = color("bgLight") ?: return null

        // Optional pair: both or neither. One without the other, or a malformed one, makes the entry unusable.
        fun pair(dk: String, lk: String): Pair<Boolean, ColorPair?> {
            val hasD = o.containsKey(dk)
            val hasL = o.containsKey(lk)
            if (!hasD && !hasL) return true to null
            if (hasD != hasL) return false to null
            val d = color(dk) ?: return false to null
            val l = color(lk) ?: return false to null
            return true to ColorPair(d, l)
        }
        val (chatOk, chat) = pair("chatBgDark", "chatBgLight")
        if (!chatOk) return null
        val (textOk, text) = pair("textDark", "textLight")
        if (!textOk) return null

        val user = if (o.containsKey("userBubble")) color("userBubble") ?: return null else null
        val assistant = if (o.containsKey("assistantBubble")) color("assistantBubble") ?: return null else null
        // Unknown or missing text size is read as Default (forward-compatible: a later version may add steps).
        val size = TextSize.decode(o["textSize"] as? String)
        return ThemeSpec(id, name, accent, support, ColorPair(bgDark, bgLight), chat, user, assistant, text, size)
    }

    private fun hex(argb: Int): String = "#%06X".format(argb and 0xFFFFFF)

    private val HEX = Regex("#[0-9A-Fa-f]{6}")

    private fun parseHex(s: String): Int? = if (HEX.matches(s)) (0xFF shl 24) or s.substring(1).toInt(16) else null

    private fun quote(s: String): String {
        val sb = StringBuilder("\"")
        for (c in s) {
            when {
                c == '"' -> sb.append("\\\"")
                c == '\\' -> sb.append("\\\\")
                c == '\n' -> sb.append("\\n")
                c == '\r' -> sb.append("\\r")
                c == '\t' -> sb.append("\\t")
                c < ' ' -> sb.append("\\u%04x".format(c.code))
                else -> sb.append(c)
            }
        }
        return sb.append('"').toString()
    }

    // ---- a small strict JSON parser -------------------------------------------------------------------------------

    private class ParseError : Exception()

    /** Objects become Map, arrays List, numbers Double, plus String, Boolean and null. Anything else is a [ParseError]. */
    private class Parser(private val s: String) {
        private var i = 0

        fun parseDocument(): Any? {
            skipWs()
            val v = value(0)
            skipWs()
            if (i != s.length) throw ParseError()
            return v
        }

        private fun skipWs() {
            while (i < s.length && (s[i] == ' ' || s[i] == '\n' || s[i] == '\r' || s[i] == '\t')) i++
        }

        private fun value(depth: Int): Any? {
            if (depth > MAX_DEPTH) throw ParseError()
            if (i >= s.length) throw ParseError()
            return when (s[i]) {
                '{' -> obj(depth)
                '[' -> arr(depth)
                '"' -> str()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> num()
            }
        }

        private fun literal(word: String, v: Any?): Any? {
            if (!s.startsWith(word, i)) throw ParseError()
            i += word.length
            return v
        }

        private fun obj(depth: Int): Map<String, Any?> {
            i++ // {
            val m = LinkedHashMap<String, Any?>()
            skipWs()
            if (i < s.length && s[i] == '}') { i++; return m }
            while (true) {
                skipWs()
                if (i >= s.length || s[i] != '"') throw ParseError()
                val k = str()
                skipWs()
                if (i >= s.length || s[i] != ':') throw ParseError()
                i++
                skipWs()
                m[k] = value(depth + 1)
                skipWs()
                if (i >= s.length) throw ParseError()
                if (s[i] == ',') { i++; continue }
                if (s[i] == '}') { i++; return m }
                throw ParseError()
            }
        }

        private fun arr(depth: Int): List<Any?> {
            i++ // [
            val l = ArrayList<Any?>()
            skipWs()
            if (i < s.length && s[i] == ']') { i++; return l }
            while (true) {
                skipWs()
                l += value(depth + 1)
                skipWs()
                if (i >= s.length) throw ParseError()
                if (s[i] == ',') { i++; continue }
                if (s[i] == ']') { i++; return l }
                throw ParseError()
            }
        }

        private fun str(): String {
            i++ // opening quote
            val sb = StringBuilder()
            while (true) {
                if (i >= s.length) throw ParseError()
                val c = s[i++]
                when {
                    c == '"' -> return sb.toString()
                    c == '\\' -> {
                        if (i >= s.length) throw ParseError()
                        when (val e = s[i++]) {
                            '"', '\\', '/' -> sb.append(e)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (i + 4 > s.length) throw ParseError()
                                val code = s.substring(i, i + 4).toIntOrNull(16) ?: throw ParseError()
                                sb.append(code.toChar())
                                i += 4
                            }
                            else -> throw ParseError()
                        }
                    }
                    c < ' ' -> throw ParseError()
                    else -> sb.append(c)
                }
            }
        }

        private fun num(): Double {
            val start = i
            if (i < s.length && s[i] == '-') i++
            while (i < s.length && (s[i].isDigit() || s[i] == '.' || s[i] == 'e' || s[i] == 'E' || s[i] == '+' || s[i] == '-')) i++
            if (i == start) throw ParseError()
            return s.substring(start, i).toDoubleOrNull() ?: throw ParseError()
        }
    }
}
