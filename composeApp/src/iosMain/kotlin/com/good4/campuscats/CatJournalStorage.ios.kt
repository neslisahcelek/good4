package com.good4.campuscats

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSData
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSNumber
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.posix.memcpy

private const val JOURNAL_KEY_PREFIX = "good4_campus_cats_journal"
private const val TALK_KEY_PREFIX = "good4_campus_cats_talk"

@OptIn(ExperimentalForeignApi::class)
internal actual object CatJournalStorage {
    private var activeScope: String? = null

    private fun scopeFor(uid: String?): String? = uid?.let { safe(it) }?.takeIf { it.isNotEmpty() }
    private fun journalKey(scope: String) = "${JOURNAL_KEY_PREFIX}_$scope"
    private fun talkKey(scope: String) = "${TALK_KEY_PREFIX}_$scope"

    actual fun setScope(uid: String?) {
        activeScope = scopeFor(uid)
    }

    actual fun clearScope(uid: String?) {
        val scope = scopeFor(uid) ?: return
        val defaults = NSUserDefaults.standardUserDefaults
        defaults.removeObjectForKey(journalKey(scope))
        defaults.removeObjectForKey(talkKey(scope))
        defaults.removeObjectForKey(JOURNAL_KEY_PREFIX)
        defaults.removeObjectForKey(TALK_KEY_PREFIX)
        scopeRoot(scope)?.let { NSFileManager.defaultManager.removeItemAtPath(it, null) }
        legacyDocumentsAlbum()?.let { NSFileManager.defaultManager.removeItemAtPath(it, null) }
    }

    actual fun loadJson(): String? = activeScope?.let { NSUserDefaults.standardUserDefaults.stringForKey(journalKey(it)) }

    actual fun saveJson(value: String) {
        activeScope?.let { NSUserDefaults.standardUserDefaults.setObject(value, journalKey(it)) }
    }

    actual fun loadTalkJson(): String? = activeScope?.let { NSUserDefaults.standardUserDefaults.stringForKey(talkKey(it)) }

    actual fun saveTalkJson(value: String) {
        activeScope?.let { NSUserDefaults.standardUserDefaults.setObject(value, talkKey(it)) }
    }

    actual fun savePhoto(catId: String, png: ByteArray) {
        val folder = ensureFolder() ?: return
        val data = png.usePinned { NSData.create(bytes = it.addressOf(0), length = png.size.toULong()) }
        data.writeToFile("$folder/${safe(catId)}.png", true)
    }

    actual fun loadPhoto(catId: String): ByteArray? {
        val folder = folder() ?: return null
        val data = NSData.dataWithContentsOfFile("$folder/${safe(catId)}.png") ?: return null
        val bytes = ByteArray(data.length.toInt())
        if (bytes.isEmpty()) return null
        bytes.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
        return bytes
    }

    actual fun deletePhoto(catId: String) {
        val folder = folder() ?: return
        NSFileManager.defaultManager.removeItemAtPath("$folder/${safe(catId)}.png", null)
        galleryFolder(catId)?.let { dir ->
            val contents = NSFileManager.defaultManager.contentsOfDirectoryAtPath(dir, null)
            if (contents != null && contents.isEmpty()) {
                NSFileManager.defaultManager.removeItemAtPath(dir, null)
            }
        }
    }

    actual fun saveGalleryPhoto(catId: String, atMs: Long, png: ByteArray) {
        ensureFolder() ?: return
        val folder = galleryFolder(catId) ?: return
        NSFileManager.defaultManager.createDirectoryAtPath(folder, true, null, null)
        val data = png.usePinned { NSData.create(bytes = it.addressOf(0), length = png.size.toULong()) }
        data.writeToFile("$folder/$atMs.png", true)
    }

    actual fun galleryTimes(catId: String): List<Long> {
        val folder = galleryFolder(catId) ?: return emptyList()
        val names = NSFileManager.defaultManager.contentsOfDirectoryAtPath(folder, null) ?: return emptyList()
        return names.mapNotNull { (it as? String)?.removeSuffix(".png")?.toLongOrNull() }
    }

    actual fun loadGalleryPhoto(catId: String, atMs: Long): ByteArray? {
        val folder = galleryFolder(catId) ?: return null
        val data = NSData.dataWithContentsOfFile("$folder/$atMs.png") ?: return null
        val bytes = ByteArray(data.length.toInt())
        if (bytes.isEmpty()) return null
        bytes.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
        return bytes
    }

    actual fun deleteGalleryPhoto(catId: String, atMs: Long) {
        val folder = galleryFolder(catId) ?: return
        NSFileManager.defaultManager.removeItemAtPath("$folder/$atMs.png", null)
        val contents = NSFileManager.defaultManager.contentsOfDirectoryAtPath(folder, null)
        if (contents != null && contents.isEmpty()) {
            NSFileManager.defaultManager.removeItemAtPath(folder, null)
        }
    }

    private fun ensureFolder(): String? {
        val dir = folder() ?: return null
        NSFileManager.defaultManager.createDirectoryAtPath(dir, true, null, null)
        // Exclude cached cat album PNGs from iCloud backup per Apple Data Storage Guidelines.
        NSURL.fileURLWithPath(dir).setResourceValue(NSNumber(bool = true), forKey = NSURLIsExcludedFromBackupKey, error = null)
        return dir
    }

    private fun galleryFolder(catId: String): String? = folder()?.let { "$it/${safe(catId)}-photos" }

    private fun scopeRoot(scope: String): String? =
        (NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).firstOrNull() as? String)
            ?.let { "$it/CampusCats/$scope" }

    private fun folder(): String? = activeScope?.let { scope -> scopeRoot(scope)?.let { "$it/album" } }

    private fun legacyDocumentsAlbum(): String? =
        (NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true).firstOrNull() as? String)
            ?.let { "$it/CampusCats/album" }

    private fun safe(id: String) = id.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.ifEmpty { "cat" }
}
