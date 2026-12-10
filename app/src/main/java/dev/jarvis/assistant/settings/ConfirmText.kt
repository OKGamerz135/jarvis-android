package dev.jarvis.assistant.settings

/** Words used by confirmation dialogs. Pure, so the JVM can test them. */
object ConfirmText {
    const val MEMORY_PREVIEW_MAX = 160

    /**
     * The memory being deleted, shown inside the confirmation so the person can see exactly which one it is. Whitespace is
     * collapsed, and a long memory is cut at a word boundary with an ellipsis, never in the middle of a surrogate pair.
     */
    fun memoryPreview(content: String, max: Int = MEMORY_PREVIEW_MAX): String {
        val one = content.trim().replace(Regex("\\s+"), " ")
        if (one.length <= max) return one
        var end = max
        if (end > 0 && Character.isHighSurrogate(one[end - 1])) end -= 1
        val cut = one.substring(0, end)
        val space = cut.lastIndexOf(' ')
        val trimmed = if (space >= max / 2) cut.substring(0, space) else cut
        return trimmed.trimEnd() + "…"
    }
}
