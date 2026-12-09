package dev.jarvis.assistant.ui.chat

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/*
 * Pure layout and interaction rules for the Chat and History screens. No Android, Compose or app imports, so every rule
 * here is checked by plain JVM tests. What it cannot show is how any of it looks or feels on a device.
 */

/** Who wrote a message, as far as spacing is concerned. */
enum class Sender { User, Assistant }

object ConversationLayout {
    /** Gap between two messages from the same sender, in dp. */
    const val SAME_SENDER_GAP_DP = 4

    /** Gap where the sender changes, in dp. */
    const val SENDER_CHANGE_GAP_DP = 16

    /**
     * Space between a message and the one before it, in dp. [previous] is null for the first message of the list.
     * Same sender: tight, so a run reads as one thought. Different sender: open, so turns are easy to tell apart.
     */
    fun gapDp(previous: Sender?, next: Sender): Int = when (previous) {
        null -> 0
        next -> SAME_SENDER_GAP_DP
        else -> SENDER_CHANGE_GAP_DP
    }

    /** "1 message", "12 messages". The old text said "1 messages". */
    fun messageCountLabel(count: Int): String = if (count == 1) "1 message" else "$count messages"
}

/** The groups the History list is split into, in display order. */
enum class HistoryBucket(val title: String) { Today("Today"), Yesterday("Yesterday"), Earlier("Earlier") }

class HistoryGroup<T>(val bucket: HistoryBucket, val items: List<T>)

object HistoryGrouping {
    /** Which group a conversation last updated at [updatedAtMillis] belongs to, by calendar day in [zone]. */
    fun bucketOf(updatedAtMillis: Long, nowMillis: Long, zone: ZoneId): HistoryBucket {
        val day = Instant.ofEpochMilli(updatedAtMillis).atZone(zone).toLocalDate()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        return when {
            day == today -> HistoryBucket.Today
            day == today.minusDays(1) -> HistoryBucket.Yesterday
            else -> HistoryBucket.Earlier // includes dates in the future (a clock that was changed), never lost
        }
    }

    /**
     * Splits [items] into Today, Yesterday and Earlier. Item order inside a group is the input order, nothing is
     * dropped or duplicated, and empty groups are left out.
     */
    fun <T> group(items: List<T>, updatedAt: (T) -> Long, nowMillis: Long, zone: ZoneId): List<HistoryGroup<T>> {
        val by = items.groupBy { bucketOf(updatedAt(it), nowMillis, zone) }
        return HistoryBucket.entries.mapNotNull { b -> by[b]?.let { HistoryGroup(b, it) } }
    }

    /**
     * The date text of a History row: "Today, 6:32 PM" / "Yesterday, 6:32 PM", otherwise "8 Dec" (same year) or
     * "8 Dec 2025". The time uses the phone's own short style, so 24-hour phones show 24-hour time.
     */
    fun whenLabel(updatedAtMillis: Long, nowMillis: Long, zone: ZoneId, locale: Locale): String {
        val at = Instant.ofEpochMilli(updatedAtMillis).atZone(zone)
        val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(at)
        return when (bucketOf(updatedAtMillis, nowMillis, zone)) {
            HistoryBucket.Today -> "Today, $time"
            HistoryBucket.Yesterday -> "Yesterday, $time"
            HistoryBucket.Earlier -> {
                val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
                val pattern = if (at.year == now.year) "d MMM" else "d MMM yyyy"
                DateTimeFormatter.ofPattern(pattern, locale).format(at)
            }
        }
    }
}

/** What the single composer button is, and whether it can be pressed. */
enum class ComposerButton { Send, Stop }

class ComposerAction(val button: ComposerButton, val enabled: Boolean)

/**
 * Decides the composer's one button. Rules, all tested:
 *  - while a reply is being generated the button is Stop, never Send, so a tap during generation can never submit text;
 *  - once Stop was pressed it is disabled until generation has really ended (no repeated stop requests);
 *  - for [SEND_AFTER_STOP_GUARD_MS] after Stop was pressed, Send stays disabled, so a second tap meant for Stop cannot
 *    send the text that is still in the box when the button turns back into Send;
 *  - for [STOP_AFTER_SEND_GUARD_MS] after a message was sent, Stop stays disabled, so a double tap on Send cannot land
 *    on the Stop button and cancel the reply that was just asked for;
 *  - otherwise Send is enabled only when there is text to send.
 */
object ComposerPolicy {
    const val SEND_AFTER_STOP_GUARD_MS = 700L
    const val STOP_AFTER_SEND_GUARD_MS = 400L

    fun action(
        generating: Boolean,
        stopping: Boolean,
        hasText: Boolean,
        lastStopPressedAtMs: Long?,
        nowMs: Long,
        lastSendAtMs: Long? = null,
    ): ComposerAction {
        if (generating) {
            val justSent = lastSendAtMs != null && nowMs - lastSendAtMs in 0 until STOP_AFTER_SEND_GUARD_MS
            return ComposerAction(ComposerButton.Stop, enabled = !stopping && !justSent)
        }
        val guarded = lastStopPressedAtMs != null && nowMs - lastStopPressedAtMs in 0 until SEND_AFTER_STOP_GUARD_MS
        return ComposerAction(ComposerButton.Send, enabled = hasText && !guarded)
    }
}
