package dev.jarvis.assistant.settings

/**
 * "Add custom icon to home screen". Android cannot replace the app's own launcher icon with a picture, so JARVIS asks the
 * launcher to add an extra home-screen shortcut that opens JARVIS and shows the chosen picture. These are the pure rules
 * for shaping the picture; the Android parts live in ui/settings/CustomIconShortcut.kt.
 */
object CustomIconModel {
    /** Shown under the button, always: why this adds a second icon instead of changing JARVIS's own. */
    const val RESTRICTION_NOTE = "Because of Android restrictions, an app can't change its own icon to a picture you choose. This adds a separate shortcut with your picture to the home screen instead."

    /** An adaptive icon layer is 108 dp; at 4x that is 432 px. The launcher shows the middle 72 dp (two thirds) of it. */
    const val LAYER_PX = 432
    const val VISIBLE_PX = 288
    const val INSET_PX = (LAYER_PX - VISIBLE_PX) / 2
    const val MAX_DECODE_SIDE = 1024

    data class Crop(val x: Int, val y: Int, val size: Int)

    /** The largest centred square. A picture is never stretched. */
    fun centerCrop(width: Int, height: Int): Crop {
        val side = minOf(width, height)
        return Crop((width - side) / 2, (height - side) / 2, side)
    }

    /** Decode size: never larger than [MAX_DECODE_SIDE] on the long side, never enlarged, always at least 1 px. */
    fun decodeSize(width: Int, height: Int): Pair<Int, Int> {
        val longSide = maxOf(width, height)
        if (longSide <= MAX_DECODE_SIDE) return width to height
        val scale = MAX_DECODE_SIDE.toFloat() / longSide
        return maxOf(1, Math.round(width * scale)) to maxOf(1, Math.round(height * scale))
    }

    const val ASKED = "Your launcher was asked to add the icon. Confirm it on the next screen. The original JARVIS icon stays as it is."
    const val UNSUPPORTED = "This launcher can't add shortcuts. Nothing was added."
    const val UNREADABLE = "That picture couldn't be read. Nothing was added."
}
