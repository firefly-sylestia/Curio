package com.curio.app.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.IOException

/**
 * SAVES A PIXEL PICTURE TO THE PHONE'S GALLERY (v521).
 *
 * The Experiments studio produces a bitmap, not a file: the traced SVG is the
 * thing the app stores, and an SVG cannot be written to the gallery directly.
 * This is the one small bridge to MediaStore.
 *
 * Android 10+ uses a scoped `Pictures/Curio` folder with the IS_PENDING dance,
 * so the half-written file never shows up in a gallery. API 26–28 use the
 * legacy insert (the caller asks for WRITE_EXTERNAL_STORAGE on those phones
 * only; the permission is capped at API 28 in the manifest).
 */
object GallerySaver {

    /** [bitmap] as `Pictures/Curio/<name>.png`; answers the row's URI. */
    fun savePng(context: Context, bitmap: Bitmap, name: String): Result<Uri> =
        runCatching {
            val resolver = context.contentResolver
            val fileName = if (name.endsWith(".png", true)) name else "$name.png"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        Environment.DIRECTORY_PICTURES + "/Curio"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
            val uri = resolver.insert(collection, values)
                ?: throw IOException("The gallery did not accept the picture.")
            try {
                resolver.openOutputStream(uri)?.use { stream ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                        throw IOException("The picture could not be written.")
                    }
                } ?: throw IOException("The picture could not be written.")
            } catch (failure: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw failure
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        }

    /**
     * The 320px trace saved at a size a gallery can show: nearest-neighbour,
     * so the blocks stay square and the picture keeps the look it had in the
     * app instead of going soft at the edges.
     */
    fun upscaleNearest(bitmap: Bitmap, factor: Int = 3): Bitmap {
        if (factor <= 1) return bitmap
        val out = Bitmap.createBitmap(
            bitmap.width * factor,
            bitmap.height * factor,
            Bitmap.Config.ARGB_8888
        )
        val paint = Paint().apply {
            isFilterBitmap = false
            isAntiAlias = false
        }
        Canvas(out).drawBitmap(
            bitmap,
            null,
            Rect(0, 0, out.width, out.height),
            paint
        )
        return out
    }
}
