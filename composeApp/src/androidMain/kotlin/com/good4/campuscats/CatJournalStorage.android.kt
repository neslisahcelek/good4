package com.good4.campuscats

// Prototype: the cat camera is iOS-only for now, so Android keeps the journal in memory.
internal actual object CatJournalStorage {
    private var json: String? = null
    private var talk: String? = null
    private val photos = mutableMapOf<String, ByteArray>()

    actual fun loadJson(): String? = json
    actual fun saveJson(value: String) { json = value }
    actual fun loadTalkJson(): String? = talk
    actual fun saveTalkJson(value: String) { talk = value }
    actual fun savePhoto(catId: String, png: ByteArray) { photos[catId] = png }
    actual fun loadPhoto(catId: String): ByteArray? = photos[catId]
    private val gallery = mutableMapOf<String, MutableMap<Long, ByteArray>>()
    actual fun saveGalleryPhoto(catId: String, atMs: Long, png: ByteArray) { gallery.getOrPut(catId) { mutableMapOf() }[atMs] = png }
    actual fun galleryTimes(catId: String): List<Long> = gallery[catId]?.keys?.toList().orEmpty()
    actual fun loadGalleryPhoto(catId: String, atMs: Long): ByteArray? = gallery[catId]?.get(atMs)
    actual fun deleteGalleryPhoto(catId: String, atMs: Long) { gallery[catId]?.remove(atMs) }
}
