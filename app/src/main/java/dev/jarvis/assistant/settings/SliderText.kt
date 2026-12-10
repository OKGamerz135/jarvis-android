package dev.jarvis.assistant.settings

/** The words a screen reader says for a stepped slider: the level's name and where it sits, for example "Medium, level 3 of 6". */
object SliderText {
    /** [value] runs from 0 to [max] inclusive, so there are max + 1 levels. Out-of-range values are clamped, never shown as nonsense. */
    fun state(valueLabel: String, value: Int, max: Int): String {
        val top = max.coerceAtLeast(0)
        val v = value.coerceIn(0, top)
        return "$valueLabel, level ${v + 1} of ${top + 1}"
    }
}
