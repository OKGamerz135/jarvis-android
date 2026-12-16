package dev.jarvis.assistant.chat.drafts

/** The wording from PD-1 (part 4A, 4A-2, 4B-3, 4D). It is shown as-is; no draft text is ever put into a message. */
object DraftMessages {
    const val SAVE_RETRYING = "Draft not saved yet. JARVIS is retrying. If it closes first, this text may be lost."
    const val SAVE_FAILED =
        "Couldn't save this draft. It is kept in memory only and will be lost if JARVIS closes. Retry, or copy the text."
    const val SAVE_DONE = "Draft saved."
    const val SEND_NOT_RECORDED =
        "Couldn't record this send. If JARVIS closes before it finishes, it may not be able to tell whether this message was sent."
    const val SEND_DONE = "Sent."
    const val SEND_NOT_SENT = "This message was not sent. Your text is kept as a draft."
    const val SENT_DRAFT_CLEARED = "A draft that had already been sent was cleared."
    const val DISCARD_FAILED = "Couldn't discard this draft. It is still in the list."
    const val BUSY = "Wait for the reply to finish first."
    const val UNREADABLE = "This draft can't be read. You can only discard it."
    const val UNREADABLE_LATER = "This draft can't be read right now. You can retry later or discard it."
    const val CANNOT_VERIFY = "JARVIS couldn't check whether this draft was already sent. Check again, or paste it only if you're sure it wasn't."
    const val SEND_UNCERTAIN = "JARVIS can't tell whether this message was already sent. Check again first."
    const val LOAD_FAILED = "Couldn't read your saved drafts. They are not lost. Retry."
    const val UNSAVED = "Not saved yet"
    const val RESTORE_FAILED = "Couldn't open the original chat. The draft is unchanged."
    const val ORIGINAL_MISSING = "The original chat is not available."
}
