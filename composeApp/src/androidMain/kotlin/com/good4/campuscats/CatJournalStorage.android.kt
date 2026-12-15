package com.good4.campuscats

import android.content.Context
import com.good4.core.util.Logger
import java.io.File
import java.io.IOException
import org.koin.core.context.GlobalContext

private const val PREFERENCES = "good4_campus_cats"
private const val JOURNAL_KEY = "journal"
private const val TALK_KEY = "talk"

/** The album in the app's private storage: records in preferences, photos as files (as on iOS). */
internal actual object CatJournalStorage {
    private val context: Context get() = GlobalContext.get().get()
    private val preferences get() = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val album: File get() = File(context.filesDir, "CampusCats/album")

    actual fun loadJson(): String? = preferences.getString(JOURNAL_KEY, null)
    actual fun saveJson(value: String) = preferences.edit().putString(JOURNAL_KEY, value).apply()
    actual fun loadTalkJson(): String? = preferences.getString(TALK_KEY, null)
    actual fun saveTalkJson(value: String) = preferences.edit().putString(TALK_KEY, value).apply()

    actual fun savePhoto(catId: String, png: ByteArray) = write(photoFile(catId), png)
    actual fun loadPhoto(catId: String): ByteArray? = read(photoFile(catId))

    actual fun saveGalleryPhoto(catId: String, atMs: Long, png: ByteArray) = write(galleryFile(catId, atMs), png)
    actual fun galleryTimes(catId: String): List<Long> =
        galleryFolder(catId).list().orEmpty().mapNotNull { it.removeSuffix(".png").toLongOrNull() }
    actual fun loadGalleryPhoto(catId: String, atMs: Long): ByteArray? = read(galleryFile(catId, atMs))
    actual fun deleteGalleryPhoto(catId: String, atMs: Long) {
        galleryFile(catId, atMs).delete()
    }

    private fun photoFile(catId: String) = File(album, "${safe(catId)}.png")
    private fun galleryFolder(catId: String) = File(album, "${safe(catId)}-photos")
    private fun galleryFile(catId: String, atMs: Long) = File(galleryFolder(catId), "$atMs.png")

    private fun read(file: File): ByteArray? = try {
        if (file.isFile) file.readBytes().takeIf { it.isNotEmpty() } else null
    } catch (_: IOException) {
        null
    }

    // Written beside the target first, so a full disk or a kill never leaves half a photo.
    private fun write(file: File, bytes: ByteArray) {
        val partial = File(file.path + ".tmp")
        try {
            file.parentFile?.mkdirs()
            partial.writeBytes(bytes)
            if (!partial.renameTo(file)) throw IOException("rename failed")
        } catch (error: IOException) {
            partial.delete()
            Logger.e("CampusCats", "Cat photo could not be saved", error)
        }
    }

    private fun safe(id: String) = id.filter { it.isLetterOrDigit() || it == '-' }
}
