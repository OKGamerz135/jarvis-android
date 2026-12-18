package dev.jarvis.assistant.ui.chat

/**
 * DM-01 S2. Pure rules for the launch popup and the in-app draft bubble. Nothing here reads or changes a draft: the
 * count comes from the existing draft list, and both pieces only lead to the existing Drafts screen. No permission, no
 * system overlay, no stored key.
 */
internal object DraftBubbleModel {
    /** The popup is offered once per app launch, only when the store was read cleanly and at least one draft is parked. */
    fun showLaunchPopup(loaded: Boolean, loadFailed: Boolean, count: Int, handled: Boolean): Boolean =
        loaded && !loadFailed && count > 0 && !handled

    fun popupText(count: Int): String =
        if (count == 1) "You have 1 unsent draft. It is kept safely on this phone."
        else "You have $count unsent drafts. They are kept safely on this phone."

    fun bubbleLabel(count: Int): String = if (count == 1) "1 draft" else "$count drafts"

    fun bubbleDescription(count: Int): String = "Open drafts, ${bubbleLabel(count)}"
    fun panelDescription(count: Int): String = "Drafts, ${bubbleLabel(count)}"

    /** Paste and restore are off while a reply is being written, the same rule as the Drafts screen. */
    fun canAct(busy: Boolean, canBind: Boolean): Boolean = canBind && !busy

    /** Restore needs the original chat to still exist. */
    fun canRestore(busy: Boolean, canBind: Boolean, originalTitle: String?): Boolean = canAct(busy, canBind) && originalTitle != null
}

/** DM-01 S4. Wording and counting for Settings -> Delete all drafts. Pure, so the JVM can test it. */
internal object DraftsDeleteModel {
    fun summary(count: Int, loadFailed: Boolean): String = when {
        loadFailed -> "Your drafts could not be read right now, so nothing can be deleted."
        count == 0 -> "No drafts. Unsent text from the message box is kept here."
        count == 1 -> "1 unsent draft is kept on this phone."
        else -> "$count unsent drafts are kept on this phone."
    }

    fun confirmTitle(count: Int): String = if (count == 1) "Delete 1 draft?" else "Delete all $count drafts?"

    const val CONFIRM_TEXT = "They will be permanently deleted. This cannot be undone. Chats are not affected."

    /** [failed] counts drafts that could not be deleted (for example one that is being sent). Those stay in the list. */
    fun result(total: Int, failed: Int): String = when {
        failed <= 0 -> if (total == 1) "Deleted 1 draft." else "Deleted $total drafts."
        failed >= total -> "Couldn't delete the drafts. They are still in the list."
        else -> "Deleted ${total - failed}. $failed could not be deleted and ${if (failed == 1) "is" else "are"} still in the list."
    }
}

/**
 * Timing for the launch popup's exit. [q1] runs 0..1 over the first half of the animation (the card narrows into a circle),
 * [q2] over the second half (the circle shrinks until it can't be seen), and the card fades out at the very end.
 */
internal object PopupMotion {
    fun q1(p: Float): Float = (p / 0.5f).coerceIn(0f, 1f)
    fun q2(p: Float): Float = ((p - 0.5f) / 0.5f).coerceIn(0f, 1f)
    fun fade(p: Float): Float = 1f - ((p - 0.7f) / 0.3f).coerceIn(0f, 1f)
    fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
