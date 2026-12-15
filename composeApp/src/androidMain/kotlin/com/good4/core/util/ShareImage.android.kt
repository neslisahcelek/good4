package com.good4.core.util

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.FileProvider
import java.io.File
import org.koin.core.context.GlobalContext

/** A drawn layer can be a GPU bitmap, which cannot be compressed. */
private fun ImageBitmap.software(): Bitmap = asAndroidBitmap().let { if (it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, false) }

actual fun shareImage(image: ImageBitmap, name: String) {
    val context: Context = GlobalContext.get().get()
    try {
        val file = File(context.cacheDir, "$name.png")
        file.outputStream().use { image.software().compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION))
    } catch (error: java.io.IOException) {
        Logger.e("Share", "Picture could not be prepared", error)
    } catch (_: ActivityNotFoundException) {
        Logger.e("Share", "No application is available to share a picture", null)
    }
}

actual fun saveImageToPhotos(image: ImageBitmap, name: String, onDone: (Boolean) -> Unit) {
    // Older phones need a storage permission the app does not ask for; their share sheet can save it instead.
    if (Build.VERSION.SDK_INT < 29) {
        shareImage(image, name)
        return
    }
    val context: Context = GlobalContext.get().get()
    val saved = runCatching {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$name.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Good4")
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching false
        // A failed write must not leave an empty picture in the gallery.
        val written = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { image.software().compress(Bitmap.CompressFormat.PNG, 100, it) } ?: false
        }.getOrDefault(false)
        if (!written) context.contentResolver.delete(uri, null, null)
        written
    }.getOrDefault(false)
    onDone(saved)
}
