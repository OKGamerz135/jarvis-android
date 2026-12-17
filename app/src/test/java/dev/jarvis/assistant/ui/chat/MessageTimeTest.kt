package dev.jarvis.assistant.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

class MessageTimeTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int) = ZonedDateTime.of(y, m, d, h, min, 0, 0, zone).toInstant().toEpochMilli()
    private val now = at(2026, 12, 17, 17, 20)

    @Test fun sameDayIsToday() = assertEquals("Today, 5:13 PM", MessageTime.label(at(2026, 12, 17, 17, 13), now, zone, Locale.US).replace('\u202f', ' '))
    @Test fun previousDayIsYesterday() = assertEquals("Yesterday, 11:05 PM", MessageTime.label(at(2026, 12, 16, 23, 5), now, zone, Locale.US).replace('\u202f', ' '))
    @Test fun olderShowsTheDate() = assertEquals("3 Dec 2026, 9:00 AM", MessageTime.label(at(2026, 12, 3, 9, 0), now, zone, Locale.US).replace('\u202f', ' '))
    @Test fun midnightBoundaryUsesTheLocalDayNotUtc() = assertEquals("Today, 12:10 AM", MessageTime.label(at(2026, 12, 17, 0, 10), now, zone, Locale.US).replace('\u202f', ' '))
}
