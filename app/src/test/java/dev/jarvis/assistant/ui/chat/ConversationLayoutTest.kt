package dev.jarvis.assistant.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/** Layer 1: pure rule checks. They say nothing about how Chat or History look or feel on a device. */
class ConversationLayoutTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int, z: ZoneId = zone) = ZonedDateTime.of(y, mo, d, h, mi, 0, 0, z).toInstant().toEpochMilli()
    private val now = at(2026, 12, 8, 18, 30)

    // ---- message gaps
    @Test fun firstMessageHasNoGap() = assertEquals(0, ConversationLayout.gapDp(null, Sender.User))
    @Test fun sameSenderIsTight() {
        assertEquals(4, ConversationLayout.gapDp(Sender.User, Sender.User))
        assertEquals(4, ConversationLayout.gapDp(Sender.Assistant, Sender.Assistant))
    }
    @Test fun senderChangeIsOpen() {
        assertEquals(16, ConversationLayout.gapDp(Sender.User, Sender.Assistant))
        assertEquals(16, ConversationLayout.gapDp(Sender.Assistant, Sender.User))
    }
    @Test fun messageCountSingularAndPlural() {
        assertEquals("1 message", ConversationLayout.messageCountLabel(1))
        assertEquals("0 messages", ConversationLayout.messageCountLabel(0))
        assertEquals("12 messages", ConversationLayout.messageCountLabel(12))
    }

    // ---- history buckets
    @Test fun sameDayIsTodayEvenJustAfterMidnight() {
        assertEquals(HistoryBucket.Today, HistoryGrouping.bucketOf(at(2026, 12, 8, 0, 0), now, zone))
        assertEquals(HistoryBucket.Today, HistoryGrouping.bucketOf(now, now, zone))
    }
    @Test fun lastMinuteOfYesterdayIsYesterday() {
        assertEquals(HistoryBucket.Yesterday, HistoryGrouping.bucketOf(at(2026, 12, 7, 23, 59), now, zone))
        assertEquals(HistoryBucket.Yesterday, HistoryGrouping.bucketOf(at(2026, 12, 7, 0, 0), now, zone))
    }
    @Test fun twoDaysAgoIsEarlier() = assertEquals(HistoryBucket.Earlier, HistoryGrouping.bucketOf(at(2026, 12, 6, 23, 59), now, zone))
    @Test fun monthAndYearBoundariesAreByCalendarDay() {
        val jan1 = at(2027, 1, 1, 9, 0)
        assertEquals(HistoryBucket.Yesterday, HistoryGrouping.bucketOf(at(2026, 12, 31, 22, 0), jan1, zone))
        assertEquals(HistoryBucket.Earlier, HistoryGrouping.bucketOf(at(2026, 12, 30, 22, 0), jan1, zone))
    }
    @Test fun aClockSetBackNeverLosesAConversation() {
        assertEquals(HistoryBucket.Earlier, HistoryGrouping.bucketOf(at(2026, 12, 20, 9, 0), now, zone))
    }
    @Test fun theSameInstantCanBeADifferentDayInAnotherZone() {
        val t = at(2026, 12, 8, 23, 0, ZoneId.of("UTC")) // 04:30 on 9 Dec in Kolkata
        assertEquals(HistoryBucket.Today, HistoryGrouping.bucketOf(t, t, ZoneId.of("UTC")))
        assertEquals(HistoryBucket.Today, HistoryGrouping.bucketOf(t, t, zone))
        assertEquals(HistoryBucket.Yesterday, HistoryGrouping.bucketOf(t, t + 86_400_000L, zone))
    }
    @Test fun dstTransitionDaysStillBucketByCalendarDay() {
        val ny = ZoneId.of("America/New_York") // 8 Mar 2026: clocks go forward
        val springNow = at(2026, 3, 9, 12, 0, ny)
        assertEquals(HistoryBucket.Yesterday, HistoryGrouping.bucketOf(at(2026, 3, 8, 0, 30, ny), springNow, ny))
        assertEquals(HistoryBucket.Yesterday, HistoryGrouping.bucketOf(at(2026, 3, 8, 23, 30, ny), springNow, ny))
        assertEquals(HistoryBucket.Earlier, HistoryGrouping.bucketOf(at(2026, 3, 7, 23, 30, ny), springNow, ny))
    }

    // ---- grouping
    private data class Row(val id: String, val updatedAt: Long)

    @Test fun groupingKeepsOrderDropsNothingAndSkipsEmptyGroups() {
        val rows = listOf(
            Row("a", at(2026, 12, 8, 18, 0)), Row("b", at(2026, 12, 8, 9, 0)),
            Row("c", at(2026, 12, 7, 20, 0)), Row("d", at(2026, 11, 1, 8, 0)), Row("e", at(2025, 1, 1, 8, 0)),
        )
        val g = HistoryGrouping.group(rows, { it.updatedAt }, now, zone)
        assertEquals(listOf(HistoryBucket.Today, HistoryBucket.Yesterday, HistoryBucket.Earlier), g.map { it.bucket })
        assertEquals(listOf("a", "b"), g[0].items.map { it.id })
        assertEquals(listOf("c"), g[1].items.map { it.id })
        assertEquals(listOf("d", "e"), g[2].items.map { it.id })
        assertEquals(rows.map { it.id }.toSet(), g.flatMap { it.items }.map { it.id }.toSet())
    }
    @Test fun emptyInputGivesNoGroups() = assertTrue(HistoryGrouping.group(emptyList<Row>(), { it.updatedAt }, now, zone).isEmpty())
    @Test fun groupsWithoutTodayDoNotShowAnEmptyTodayHeader() {
        val g = HistoryGrouping.group(listOf(Row("x", at(2026, 11, 1, 8, 0))), { it.updatedAt }, now, zone)
        assertEquals(listOf(HistoryBucket.Earlier), g.map { it.bucket })
    }

    // ---- date labels
    @Test fun labelsUseTheBucketWords() {
        val today = HistoryGrouping.whenLabel(at(2026, 12, 8, 9, 5), now, zone, Locale.US)
        val yesterday = HistoryGrouping.whenLabel(at(2026, 12, 7, 9, 5), now, zone, Locale.US)
        assertTrue(today, today.startsWith("Today, ") && today.any { it.isDigit() })
        assertTrue(yesterday, yesterday.startsWith("Yesterday, ") && yesterday.any { it.isDigit() })
    }
    @Test fun olderLabelsAreDatesWithYearOnlyWhenDifferent() {
        assertEquals("1 Nov", HistoryGrouping.whenLabel(at(2026, 11, 1, 8, 0), now, zone, Locale.UK))
        assertEquals("5 Jan 2025", HistoryGrouping.whenLabel(at(2025, 1, 5, 8, 0), now, zone, Locale.UK))
    }

    // ---- composer button
    private fun act(gen: Boolean = false, stopping: Boolean = false, text: Boolean = true, lastStop: Long? = null, t: Long = 10_000L) =
        ComposerPolicy.action(gen, stopping, text, lastStop, t)

    @Test fun idleWithTextIsEnabledSend() { val a = act(); assertEquals(ComposerButton.Send, a.button); assertTrue(a.enabled) }
    @Test fun idleWithoutTextIsDisabledSend() { val a = act(text = false); assertEquals(ComposerButton.Send, a.button); assertFalse(a.enabled) }
    @Test fun generatingIsAlwaysStopNeverSend() {
        for (text in listOf(true, false)) for (stopping in listOf(true, false)) assertEquals(ComposerButton.Stop, act(gen = true, stopping = stopping, text = text).button)
    }
    @Test fun stopIsEnabledUntilItIsPressed() {
        assertTrue(act(gen = true).enabled)
        assertFalse(act(gen = true, stopping = true).enabled)
    }
    @Test fun sendStaysDisabledJustAfterStopSoADoubleTapCannotSubmit() {
        val stopAt = 10_000L
        assertFalse(act(lastStop = stopAt, t = stopAt).enabled)
        assertFalse(act(lastStop = stopAt, t = stopAt + ComposerPolicy.SEND_AFTER_STOP_GUARD_MS - 1).enabled)
        assertTrue(act(lastStop = stopAt, t = stopAt + ComposerPolicy.SEND_AFTER_STOP_GUARD_MS).enabled)
    }
    @Test fun aStopTimeInTheFutureOrNullDoesNotBlockSendForever() {
        assertTrue(act(lastStop = null).enabled)
        assertTrue("clock moved back", act(lastStop = 20_000L, t = 10_000L).enabled)
    }

    @Test fun stopStaysDisabledJustAfterSendSoADoubleTapCannotCancelTheReply() {
        val sendAt = 10_000L
        assertFalse(ComposerPolicy.action(true, false, false, null, sendAt, sendAt).enabled)
        assertFalse(ComposerPolicy.action(true, false, false, null, sendAt + ComposerPolicy.STOP_AFTER_SEND_GUARD_MS - 1, sendAt).enabled)
        assertTrue(ComposerPolicy.action(true, false, false, null, sendAt + ComposerPolicy.STOP_AFTER_SEND_GUARD_MS, sendAt).enabled)
        assertEquals(ComposerButton.Stop, ComposerPolicy.action(true, false, false, null, sendAt, sendAt).button)
        assertTrue("clock moved back", ComposerPolicy.action(true, false, false, null, 5_000L, 10_000L).enabled)
    }

    // ---- purity
    @Test fun theLogicFileImportsOnlyJavaTime() {
        val f = listOf(File("src/main/java/dev/jarvis/assistant/ui/chat/ConversationLayout.kt"), File("app/src/main/java/dev/jarvis/assistant/ui/chat/ConversationLayout.kt")).first { it.isFile }
        val imports = f.readLines().filter { it.startsWith("import ") }
        assertTrue(imports.toString(), imports.all { it.startsWith("import java.") })
    }
}
