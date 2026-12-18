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
}
