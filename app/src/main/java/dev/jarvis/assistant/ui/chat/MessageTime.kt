package dev.jarvis.assistant.ui.chat

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The time shown for one message: "Today, 5:13 PM", "Yesterday, 5:13 PM", or "17 Dec 2026, 5:13 PM". Pure, so it can be tested. */
object MessageTime {
    fun label(timeMillis: Long, nowMillis: Long, zone: ZoneId, locale: Locale): String {
        val then = Instant.ofEpochMilli(timeMillis).atZone(zone)
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val clock = DateTimeFormatter.ofPattern("h:mm a", locale).format(then)
        return when (then.toLocalDate()) {
            today -> "Today, $clock"
            today.minusDays(1) -> "Yesterday, $clock"
            else -> DateTimeFormatter.ofPattern("d MMM yyyy", locale).format(then) + ", " + clock
        }
    }
}
