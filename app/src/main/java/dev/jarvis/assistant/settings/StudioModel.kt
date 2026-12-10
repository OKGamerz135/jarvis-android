package dev.jarvis.assistant.settings

import dev.jarvis.assistant.ui.theme.ThemePresets

/** One row of the Appearance Studio gallery. [custom] themes can be renamed and deleted; built-in ones cannot. */
data class GalleryItem(val ref: ThemeRef, val name: String, val custom: Boolean, val inUse: Boolean)

/** What the Studio shows and says, as plain functions of the saved state. No Android types, so the JVM can test it. */
object StudioModel {
    /** Built-in themes first (JARVIS leading), then the person's own in saved order. Exactly one row is in use. */
    fun gallery(state: ThemeState): List<GalleryItem> {
        val active = state.activeRef
        val presets = ThemePresets.all.map { GalleryItem(ThemeRef.Preset(it.id), it.name, custom = false, inUse = active == ThemeRef.Preset(it.id)) }
        val custom = state.themes.map { GalleryItem(ThemeRef.Custom(it.id), it.name, custom = true, inUse = active == ThemeRef.Custom(it.id)) }
        return presets + custom
    }

    fun countLabel(customCount: Int): String = "$customCount of ${ThemeLibrary.MAX_THEMES} of your own themes"

    fun canAddMore(customCount: Int): Boolean = customCount < ThemeLibrary.MAX_THEMES

    /** A plain sentence for a refused change. Nothing is saved when one of these is shown. */
    fun refusalMessage(reason: ThemeRefusal): String = when (reason) {
        is ThemeRefusal.Name -> reason.problem.message
        ThemeRefusal.LimitReached -> "You have ${ThemeLibrary.MAX_THEMES} themes already. Delete one to make room."
        ThemeRefusal.NotFound -> "That theme is no longer there."
        is ThemeRefusal.Unreadable -> "Some text in this theme is too hard to read, so it was not saved."
        ThemeRefusal.FutureVersion -> "Your saved themes come from a newer version of JARVIS, so they were left untouched."
        ThemeRefusal.InvalidId -> "That theme could not be saved. Try again."
    }

    /** The sentence shown after a change succeeded. */
    fun savedMessage(op: ThemeOp, name: String?): String = when (op) {
        is ThemeOp.Duplicate -> "Made \u201c${name.orEmpty()}\u201d."
        is ThemeOp.Rename -> "Renamed to \u201c${name.orEmpty()}\u201d."
        is ThemeOp.Delete -> "Theme deleted."
        is ThemeOp.Create -> "Saved \u201c${name.orEmpty()}\u201d."
        is ThemeOp.Update -> "Saved \u201c${name.orEmpty()}\u201d."
    }

    /** What the active key should become after a delete: the default when the deleted theme was the one in use, else unchanged. */
    fun activeAfterDelete(activeRaw: String?, removedId: String): String? =
        if (ThemeRef.parse(activeRaw) == ThemeRef.Custom(removedId)) null else activeRaw
}
