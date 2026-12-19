package dev.jarvis.assistant.ui.orb

import dev.jarvis.assistant.ui.chat.Block

/**
 * The timing and geometry of the answer sequence, as plain numbers so the JVM can test them. The drawing is in
 * ReplyRevealOverlay.kt and the state machine in ReplyReveal.kt.
 *
 * Sequence: the thinking orb waits in the middle (at least [OrbModel.MIN_THINKING_MS] after the question was sent), flies
 * to the start of the answer while squeezing to a dot the size of a line of text, the letters come out of the dot one by
 * one (the dot jumps to the next line when the text wraps), then the dot returns to the middle and grows into the big
 * resting orb.
 */
object OrbChoreography {
    const val FLY_MS = 900L
    const val RETURN_MS = 800L

    /** Letters per second; long replies are sped up so the whole reveal never takes more than [MAX_TYPE_MS]. */
    const val CHARS_PER_SECOND = 40
    const val MIN_TYPE_MS = 400L
    const val MAX_TYPE_MS = 6000L

    /** Replies longer than this appear at once after the hold: the dot could leave the screen, and nobody waits for a page. */
    const val MAX_TYPED_CHARS = 700

    /** The dot shrinks and regrows around the jump to the next line; each half takes this long. */
    const val TELEPORT_HALF_MS = 90

    /** If no answer arrives right after the request ends, the request failed (or was stopped): nothing to reveal. */
    const val ARRIVAL_GRACE_MS = 300L

    /** How much longer the hold must still last, given when the question was sent. */
    fun holdRemainingMs(sentAtMs: Long, nowMs: Long): Long =
        (OrbModel.MIN_THINKING_MS - (nowMs - sentAtMs)).coerceIn(0L, OrbModel.MIN_THINKING_MS)

    fun typeDurationMs(chars: Int): Long = (chars * 1000L / CHARS_PER_SECOND).coerceIn(MIN_TYPE_MS, MAX_TYPE_MS)

    fun animates(chars: Int): Boolean = chars in 1..MAX_TYPED_CHARS

    /**
     * How many characters the reveal counts for these blocks: the text of every paragraph, heading and list item, and one
     * for a code block (a code block appears whole when the reveal reaches it).
     */
    fun countChars(blocks: List<Block>): Int = blocks.sumOf { blockLength(it) }

    fun blockLength(b: Block): Int = when (b) {
        is Block.Paragraph -> b.spans.sumOf { it.text.length }
        is Block.Heading -> b.spans.sumOf { it.text.length }
        is Block.Bullet -> b.spans.sumOf { it.text.length }
        is Block.Numbered -> b.spans.sumOf { it.text.length }
        is Block.CodeBlock -> 1
    }

    /** How many of a block's characters are visible when [revealed] characters of the whole reply are. */
    fun visibleIn(blockStart: Int, blockLength: Int, revealed: Int): Int = (revealed - blockStart).coerceIn(0, blockLength)

    /**
     * Which block holds the insertion point: the first block that is not completely revealed (so the dot is already at the
     * start of the next block's first line when the previous one is done), or the last block when everything is.
     */
    fun caretBlock(lengths: List<Int>, revealed: Int): Int {
        var start = 0
        for ((i, len) in lengths.withIndex()) {
            if (revealed < start + len) return i
            start += len
        }
        return (lengths.size - 1).coerceAtLeast(0)
    }

    fun smooth(k: Float): Float {
        val x = k.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    /** smoothstep between two edges. */
    fun band(from: Float, to: Float, k: Float): Float = smooth((k - from) / (to - from))

    fun lerp(a: Float, b: Float, k: Float): Float = a + (b - a) * k

    /** Scale of the big orb that makes its visible body as wide as the dot. */
    fun dotScale(bigDp: Float, dotDp: Float): Float = dotDp / (bigDp * OrbModel.BODY_FRACTION)

    /** Scale of the big orb part-way (k = 0 big, 1 dot). */
    fun flightScale(k: Float, endScale: Float): Float = lerp(1f, endScale, smooth(k))

    /** The orb is stretched along its path and narrowed across it while it moves: 0 at both ends, strongest in the middle. */
    fun squeeze(k: Float): Float = kotlin.math.sin(Math.PI.toFloat() * k.coerceIn(0f, 1f))

    /** Opacity of the big orb on the way out; the dot takes over at the end. */
    fun bigAlphaOut(k: Float): Float = 1f - band(0.7f, 1f, k)
    fun dotAlphaOut(k: Float): Float = band(0.7f, 1f, k)

    /** On the way back the dot hands over to the big orb. */
    fun dotAlphaBack(k: Float): Float = 1f - band(0f, 0.3f, k)
    fun bigAlphaBack(k: Float): Float = band(0.15f, 0.5f, k)
}
