package com.good4.campuscats

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.posix.memcpy

private const val JOURNAL_KEY = "good4_campus_cats_journal"
private const val TALK_KEY = "good4_campus_cats_talk"

@OptIn(ExperimentalForeignApi::class)
internal actual object CatJournalStorage {
    actual fun loadJson(): String? = NSUserDefaults.standardUserDefaults.stringForKey(JOURNAL_KEY)

    actual fun saveJson(value: String) = NSUserDefaults.standardUserDefaults.setObject(value, JOURNAL_KEY)

    actual fun loadTalkJson(): String? = NSUserDefaults.standardUserDefaults.stringForKey(TALK_KEY)

    actual fun saveTalkJson(value: String) = NSUserDefaults.standardUserDefaults.setObject(value, TALK_KEY)

    actual fun savePhoto(catId: String, png: ByteArray) {
        val folder = folder() ?: return
        NSFileManager.defaultManager.createDirectoryAtPath(folder, true, null, null)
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

    actual fun saveGalleryPhoto(catId: String, atMs: Long, png: ByteArray) {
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
    }

    private fun galleryFolder(catId: String): String? = folder()?.let { "$it/${safe(catId)}-photos" }

    private fun folder(): String? =
        (NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true).firstOrNull() as? String)
            ?.let { "$it/CampusCats/album" }

    private fun safe(id: String) = id.filter { it.isLetterOrDigit() || it == '-' }
}
