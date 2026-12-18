package dev.jarvis.assistant.ui.settings

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.net.Uri
import dev.jarvis.assistant.R
import dev.jarvis.assistant.settings.CustomIconModel

/** What happened when a picture was turned into a home-screen shortcut request. */
enum class CustomIconResult { Asked, Unsupported, Unreadable }

/**
 * Turns the chosen picture into a square on the launcher's icon background and asks the launcher to pin it as a shortcut
 * that opens JARVIS. The picture is handed to the system's shortcut service and not kept by JARVIS: nothing is stored,
 * and the picker needs no storage permission. Call from a background thread.
 */
fun requestCustomIcon(context: Context, uri: Uri): CustomIconResult {
    val manager = context.getSystemService(ShortcutManager::class.java)
    if (manager == null || !manager.isRequestPinShortcutSupported) return CustomIconResult.Unsupported
    val bitmap = try {
        val photo = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val (w, h) = CustomIconModel.decodeSize(info.size.width, info.size.height)
            decoder.setTargetSize(w, h)
        }
        val crop = CustomIconModel.centerCrop(photo.width, photo.height)
        val layer = Bitmap.createBitmap(CustomIconModel.LAYER_PX, CustomIconModel.LAYER_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(layer)
        canvas.drawColor(context.getColor(R.color.ic_background))
        val inset = CustomIconModel.INSET_PX
        canvas.drawBitmap(
            photo,
            Rect(crop.x, crop.y, crop.x + crop.size, crop.y + crop.size),
            Rect(inset, inset, inset + CustomIconModel.VISIBLE_PX, inset + CustomIconModel.VISIBLE_PX),
            Paint(Paint.FILTER_BITMAP_FLAG),
        )
        layer
    } catch (_: Exception) {
        return CustomIconResult.Unreadable
    }
    val intent = Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LAUNCHER)
        .setClassName(context, "dev.jarvis.assistant.MainActivity")
    val info = ShortcutInfo.Builder(context, "custom-icon-" + System.currentTimeMillis())
        .setShortLabel(context.getString(R.string.app_name))
        .setIcon(Icon.createWithAdaptiveBitmap(bitmap))
        .setIntent(intent)
        .build()
    return if (manager.requestPinShortcut(info, null)) CustomIconResult.Asked else CustomIconResult.Unsupported
}
