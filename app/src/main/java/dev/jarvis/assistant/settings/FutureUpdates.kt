package dev.jarvis.assistant.settings

/** One planned feature. Plain text only: no dates, no promises, nothing stored. */
class FutureEntry(val title: String, val text: String)

object FutureUpdates {
    const val NOTE = "These are plans, not promises, and none of them has a date. Nothing on this page works yet."

    val entries: List<FutureEntry> = listOf(
        FutureEntry("Voice", "Talk to JARVIS and hear it answer. Push-to-talk first; a wake word may come later."),
        FutureEntry("Advanced memory", "A more reliable memory that follows corrections and keeps what matters."),
        FutureEntry("Photos and files", "Attach photos and files to a message."),
        FutureEntry("Android actions", "Ask JARVIS to make calls, send texts and open apps, always with your confirmation."),
    )
}
