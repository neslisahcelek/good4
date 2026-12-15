package com.good4.campuscats

import android.content.Context
import android.content.SharedPreferences
import com.good4.core.util.Logger
import java.io.File
import java.io.IOException
import org.koin.core.context.GlobalContext

private const val PREFERENCES_PREFIX = "good4_campus_cats"
private const val JOURNAL_KEY = "journal"
private const val TALK_KEY = "talk"

/** User-scoped album in the app's private storage: records in preferences, photos as files (as on iOS). */
internal actual object CatJournalStorage {
    @Volatile private var activeScope: String? = null

    private val context: Context get() = GlobalContext.get().get()
    private fun scopeFor(uid: String?): String? = uid?.let { safe(it) }?.takeIf { it.isNotEmpty() }
    private fun preferences(scope: String): SharedPreferences =
        context.getSharedPreferences("${PREFERENCES_PREFIX}_$scope", Context.MODE_PRIVATE)
    private fun album(scope: String): File = File(context.filesDir, "CampusCats/$scope/album")

    actual fun setScope(uid: String?) {
        activeScope = scopeFor(uid)
    }

    actual fun clearScope(uid: String?) {
        val scope = scopeFor(uid) ?: return
        runCatching { preferences(scope).edit().clear().apply() }
        runCatching { File(context.filesDir, "CampusCats/$scope").deleteRecursively() }
        // Also clear legacy unscoped files/prefs if present from older builds.
        runCatching { context.getSharedPreferences(PREFERENCES_PREFIX, Context.MODE_PRIVATE).edit().clear().apply() }
        runCatching { File(context.filesDir, "CampusCats/album").deleteRecursively() }
    }

    actual fun loadJson(): String? = activeScope?.let { preferences(it).getString(JOURNAL_KEY, null) }
    actual fun saveJson(value: String) {
        activeScope?.let { preferences(it).edit().putString(JOURNAL_KEY, value).apply() }
    }
    actual fun loadTalkJson(): String? = activeScope?.let { preferences(it).getString(TALK_KEY, null) }
    actual fun saveTalkJson(value: String) {
        activeScope?.let { preferences(it).edit().putString(TALK_KEY, value).apply() }
    }

    actual fun savePhoto(catId: String, png: ByteArray) {
        activeScope?.let { write(photoFile(it, catId), png) }
    }
    actual fun loadPhoto(catId: String): ByteArray? = activeScope?.let { read(photoFile(it, catId)) }
    actual fun deletePhoto(catId: String) {
        val scope = activeScope ?: return
        photoFile(scope, catId).delete()
        val dir = galleryFolder(scope, catId)
        if (dir.isDirectory && dir.list().isNullOrEmpty()) dir.delete()
    }

    actual fun saveGalleryPhoto(catId: String, atMs: Long, png: ByteArray) {
        activeScope?.let { write(galleryFile(it, catId, atMs), png) }
    }
    actual fun galleryTimes(catId: String): List<Long> = activeScope?.let { scope ->
        galleryFolder(scope, catId).list().orEmpty().mapNotNull { it.removeSuffix(".png").toLongOrNull() }
    }.orEmpty()
    actual fun loadGalleryPhoto(catId: String, atMs: Long): ByteArray? = activeScope?.let { read(galleryFile(it, catId, atMs)) }
    actual fun deleteGalleryPhoto(catId: String, atMs: Long) {
        val scope = activeScope ?: return
        galleryFile(scope, catId, atMs).delete()
        val dir = galleryFolder(scope, catId)
        if (dir.isDirectory && dir.list().isNullOrEmpty()) dir.delete()
    }

    private fun photoFile(scope: String, catId: String) = File(album(scope), "${safe(catId)}.png")
    private fun galleryFolder(scope: String, catId: String) = File(album(scope), "${safe(catId)}-photos")
    private fun galleryFile(scope: String, catId: String, atMs: Long) = File(galleryFolder(scope, catId), "$atMs.png")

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

    private fun safe(id: String) = id.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.ifEmpty { "cat" }
}
