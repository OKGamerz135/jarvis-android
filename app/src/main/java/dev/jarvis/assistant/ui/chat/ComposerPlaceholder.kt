package dev.jarvis.assistant.ui.chat

/**
 * The hint text in an empty message box. It follows the profanity slider (three sets of six sentences) and moves to the
 * next sentence only after a message is sent, so it never changes while someone types and never repeats a sentence until
 * all six have been shown. No timer is involved.
 */
object ComposerPlaceholder {
    const val PER_SET = 6

    private val off = listOf(
        "Ask anything.",
        "How may I assist you?",
        "What can I help you with today?",
        "Need something? I'm here.",
        "What's on your mind?",
        "Let's figure it out together.",
    )
    private val casual = listOf(
        "Ask away. Don't make it boring.",
        "What's cooking in that brain?",
        "Need help, or are we winging it again?",
        "Go on, let's hear your latest problem.",
        "What's the plan? Hopefully a good one.",
        "Got a question? Don't keep me waiting.",
    )
    private val unhinged = listOf(
        "Spit it out. What the hell do you need?",
        "What disaster are we dealing with today?",
        "Come on, drop the damn question.",
        "What the fuck are we fixing now?",
        "Got a problem? Let's tear that shit apart.",
        "Alright, what's the chaos",
    )

    /** Slider level (0 Off, 1 Mild, 2 Casual, 3 Savage, 4 Unhinged) to its set. Mild and Casual share the casual set; Savage and Unhinged share the strongest. */
    fun setFor(profanityLevel: Int): List<String> = when {
        profanityLevel <= 0 -> off
        profanityLevel <= 2 -> casual
        else -> unhinged
    }

    /** The sentence for the [sent]th message sent this session, starting at [start]. Six sends in a row give six different sentences. */
    fun pick(profanityLevel: Int, sent: Int, start: Int): String {
        val set = setFor(profanityLevel)
        return set[Math.floorMod(start + sent, PER_SET)]
    }
}
