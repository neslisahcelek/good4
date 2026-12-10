package com.good4.campuscats

import com.good4.campus.domain.CampusPoints
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sqrt
import kotlinx.datetime.Clock

/**
 * Prototype store for the cats this phone's player has met, kept on the device until the shared
 * cat records exist on the server. Photos are kept as files next to it ([CatJournalStorage]).
 */
@Serializable
internal data class JournalEntry(
    val catId: String,
    val name: String,
    val coat: CoatType? = null,
    val zone: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val discoveredByMe: Boolean,
    val sightings: Int,
    val firstSeenAtMs: Long,
    val lastSeenAtMs: Long,
    val hasPhoto: Boolean = false,
    /** The shared record's id once the server registered a cat this player discovered. */
    val serverId: String? = null
)

/** A place on the campus map, as a plain latitude/longitude pair. */
internal data class GeoPoint(val latitude: Double, val longitude: Double)

internal expect object CatJournalStorage {
    fun loadJson(): String?
    fun saveJson(value: String)
    fun loadTalkJson(): String?
    fun saveTalkJson(value: String)
    fun savePhoto(catId: String, png: ByteArray)
    fun loadPhoto(catId: String): ByteArray?
    /** Every catch photo of a cat, kept apart from the album picture. */
    fun saveGalleryPhoto(catId: String, atMs: Long, png: ByteArray)
    fun galleryTimes(catId: String): List<Long>
    fun loadGalleryPhoto(catId: String, atMs: Long): ByteArray?
    fun deleteGalleryPhoto(catId: String, atMs: Long)
}

/** One catch photo of a cat; [author] is null for the player's own. */
internal class CatPhoto(val atMs: Long, val png: ByteArray, val author: String? = null)

private const val GALLERY_MAX = 30
private const val LOCAL_ID_PREFIX = "mine-"

internal object CatJournal {
    private val json = Json { ignoreUnknownKeys = true }
    private val state = MutableStateFlow(load())
    val entries: StateFlow<List<JournalEntry>> = state.asStateFlow()

    private fun load(): List<JournalEntry> =
        CatJournalStorage.loadJson()?.let { runCatching { json.decodeFromString(ListSerializer(JournalEntry.serializer()), it) }.getOrNull() }.orEmpty()

    private fun save(entries: List<JournalEntry>) {
        state.value = entries
        CatJournalStorage.saveJson(json.encodeToString(ListSerializer(JournalEntry.serializer()), entries))
    }

    /** The player says the catch was [cat], a cat already in the atlas. */
    fun recordMeet(cat: CampusCat, where: GeoPoint?, photo: ByteArray?) {
        val now = Clock.System.now().toEpochMilliseconds()
        val current = state.value
        val existing = entryFor(cat.id)
        // A cat this player discovered keeps its album id; the server knows it by its shared id.
        val localId = existing?.catId ?: cat.id
        val savePhoto = photo != null && existing?.hasPhoto != true
        if (savePhoto) CatJournalStorage.savePhoto(localId, photo!!)
        if (photo != null) addToGallery(localId, now, photo)
        val updated = existing?.copy(
            sightings = existing.sightings + 1,
            lastSeenAtMs = now,
            latitude = where?.latitude ?: existing.latitude,
            longitude = where?.longitude ?: existing.longitude,
            hasPhoto = existing.hasPhoto || savePhoto
        ) ?: JournalEntry(
            catId = localId,
            name = cat.name,
            coat = cat.coatType,
            zone = cat.zone,
            latitude = where?.latitude ?: cat.latitude,
            longitude = where?.longitude ?: cat.longitude,
            discoveredByMe = false,
            sightings = 1,
            firstSeenAtMs = now,
            lastSeenAtMs = now,
            hasPhoto = savePhoto
        )
        save(current.filterNot { it.catId == localId } + updated)
        sharedIdOf(updated)?.let { CampusCatsCloud.meet(it, where, photo) }
    }

    /** The album entry for a cat, whether [id] is the album's own id or the shared one. */
    private fun entryFor(id: String): JournalEntry? = state.value.firstOrNull { it.catId == id || it.serverId == id }

    /** Null while the server has not registered a cat this player discovered. */
    private fun sharedIdOf(entry: JournalEntry): String? = entry.serverId ?: entry.catId.takeUnless { it.startsWith(LOCAL_ID_PREFIX) }

    /** Undoes [recordMeet] when the player says it was another cat after all. */
    fun undoMeet(id: String) {
        val current = state.value
        val existing = entryFor(id) ?: return
        val catId = existing.catId
        // The photo of that catch was of another cat.
        CatJournalStorage.deleteGalleryPhoto(catId, existing.lastSeenAtMs)
        save(
            if (existing.sightings <= 1 && !existing.discoveredByMe) current.filterNot { it.catId == catId }
            else current.map { if (it.catId == catId) it.copy(sightings = it.sightings - 1) else it }
        )
        if (!existing.discoveredByMe) sharedIdOf(existing)?.let(CampusCatsCloud::undoMeet)
    }

    /** A cat nobody has registered yet: the player found it and gives it its name. */
    fun recordDiscovery(name: String, coat: CoatType?, where: GeoPoint?, photo: ByteArray?): CampusCat {
        val now = Clock.System.now().toEpochMilliseconds()
        val id = "$LOCAL_ID_PREFIX$now"
        if (photo != null) {
            CatJournalStorage.savePhoto(id, photo)
            addToGallery(id, now, photo)
        }
        val entry = JournalEntry(
            catId = id,
            name = name.trim(),
            coat = coat,
            zone = zoneFor(where),
            latitude = where?.latitude,
            longitude = where?.longitude,
            discoveredByMe = true,
            sightings = 1,
            firstSeenAtMs = now,
            lastSeenAtMs = now,
            hasPhoto = photo != null
        )
        save(state.value + entry)
        CampusCatsCloud.discover(entry.name, coat, entry.zone, where, photo) { sharedId ->
            save(state.value.map { if (it.catId == id) it.copy(serverId = sharedId) else it })
        }
        return entry.toCat()
    }

    fun photo(id: String): ByteArray? = CatJournalStorage.loadPhoto(entryFor(id)?.catId ?: id)

    private fun addToGallery(catId: String, atMs: Long, png: ByteArray) {
        if (CatJournalStorage.galleryTimes(catId).size < GALLERY_MAX) CatJournalStorage.saveGalleryPhoto(catId, atMs, png)
    }

    /** The player's photos of a cat, newest first. Catches from before the gallery count with their album picture. */
    fun gallery(id: String): List<CatPhoto> {
        val catId = entryFor(id)?.catId ?: id
        val times = CatJournalStorage.galleryTimes(catId).sortedDescending()
        if (times.isEmpty()) {
            val entry = state.value.firstOrNull { it.catId == catId } ?: return emptyList()
            val legacy = if (entry.hasPhoto) CatJournalStorage.loadPhoto(catId) else null
            return listOfNotNull(legacy?.let { CatPhoto(entry.firstSeenAtMs, it) })
        }
        return times.mapNotNull { at -> CatJournalStorage.loadGalleryPhoto(catId, at)?.let { CatPhoto(at, it) } }
    }
}

internal fun JournalEntry.toCat(sample: CampusCat? = null) = CampusCat(
    id = catId,
    name = name,
    zone = zone,
    coatType = coat,
    metCount = sample?.metCount?.plus(sightings) ?: 1,
    firstFinder = sample?.firstFinder ?: "",
    coat = coat?.let(::coatArt) ?: TabbyCoat,
    latitude = latitude ?: sample?.latitude,
    longitude = longitude ?: sample?.longitude,
    discoveredByMe = discoveredByMe,
    mySightings = sightings
)

/**
 * Every cat on the campus: the shared cats from the server, with this player's sightings from the
 * album, plus discoveries the server has not registered yet. Before the first answer (or offline)
 * only the album is shown; the drawn-scene previews use the guides' sample cats.
 */
internal fun atlasCats(entries: List<JournalEntry>, cloud: CloudAtlas?): List<CampusCat> {
    if (!CampusCatsCloud.enabled) return sampleAtlasCats(entries)
    val local = entries.associateBy { it.serverId ?: it.catId }
    val shared = cloud?.cats.orEmpty().map { cat -> cat.toCampusCat(local[cat.id]?.sightings ?: 0) }
    val sharedIds = shared.mapTo(HashSet()) { it.id }
    val pending = entries.filter { (it.serverId ?: it.catId) !in sharedIds }.sortedBy { it.firstSeenAtMs }.map { it.toCat() }
    return shared + pending
}

private fun sampleAtlasCats(entries: List<JournalEntry>): List<CampusCat> {
    val byId = entries.associateBy { it.catId }
    val samples = CampusCatsSample.atlas.map { sample ->
        byId[sample.id]?.let { it.toCat(sample).copy(latitude = sample.latitude, longitude = sample.longitude) } ?: sample
    }
    val mine = entries.filter { it.discoveredByMe }.sortedBy { it.firstSeenAtMs }.map { it.toCat() }
    return samples + mine
}

/** Cats to offer after a catch: the closest to where the player stands first. */
internal fun candidatesNear(cats: List<CampusCat>, where: GeoPoint?): List<CampusCat> {
    if (where == null) return cats.sortedByDescending { it.mySightings }.take(4)
    return cats.sortedBy { cat -> distanceMeters(where, cat.latitude, cat.longitude) }.take(4)
}

/** Whether the first candidate was seen close enough to call it "nearest". */
internal fun isNearby(cat: CampusCat?, where: GeoPoint?): Boolean =
    cat != null && where != null && distanceMeters(where, cat.latitude, cat.longitude) < NEARBY_METERS

/** The campus place the player is standing at, or a general label away from known buildings. */
internal fun zoneFor(where: GeoPoint?): String {
    if (where == null) return OFF_MAP_ZONE
    val nearest = CampusPoints.all.minByOrNull { distanceMeters(where, it.latitude, it.longitude) } ?: return OFF_MAP_ZONE
    return if (distanceMeters(where, nearest.latitude, nearest.longitude) <= ZONE_METERS) nearest.name else OFF_MAP_ZONE
}

internal const val OFF_MAP_ZONE = "Kampüs dışı"
private const val ZONE_METERS = 350.0
private const val NEARBY_METERS = 300.0

internal fun distanceMeters(from: GeoPoint, latitude: Double?, longitude: Double?): Double {
    if (latitude == null || longitude == null) return Double.MAX_VALUE
    val metersPerDegree = 111_320.0
    val dy = (latitude - from.latitude) * metersPerDegree
    val dx = (longitude - from.longitude) * metersPerDegree * cos(from.latitude * PI / 180)
    return sqrt(dx * dx + dy * dy)
}
