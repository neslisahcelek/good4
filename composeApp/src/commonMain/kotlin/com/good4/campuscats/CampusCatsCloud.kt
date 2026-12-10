package com.good4.campuscats

import com.good4.core.network.callV2Function
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

@Serializable
internal data class CloudCat(
    val id: String,
    val name: String = "",
    val coat: String? = null,
    val zone: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val metCount: Int = 0,
    val firstFinderName: String = "",
    val confirmed: Boolean = false,
    val coverThumbUrl: String? = null,
    val coverUrl: String? = null,
    val mySightings: Int = 0,
    val discoveredByMe: Boolean = false
)

@Serializable
internal data class CloudAtlas(val canPlay: Boolean = false, val cats: List<CloudCat> = emptyList())

@Serializable
internal data class CloudTraits(val voters: Int = 0, val counts: Map<String, Int> = emptyMap(), val mine: List<String> = emptyList())

@Serializable
internal data class CloudPhoto(
    val id: String,
    val url: String,
    val thumbUrl: String,
    val authorName: String = "",
    val isMine: Boolean = false,
    val createdAt: String? = null
)

@Serializable
internal data class CloudNote(val id: String, val text: String, val authorName: String = "", val isMine: Boolean = false, val createdAt: String? = null)

@Serializable
internal data class CloudCatPage(
    val canPlay: Boolean = false,
    val cat: CloudCat,
    val traits: CloudTraits = CloudTraits(),
    val photos: List<CloudPhoto> = emptyList(),
    val notes: List<CloudNote> = emptyList()
)

@Serializable
internal data class CloudMeet(val catId: String, val firstMeet: Boolean = false, val meetNumber: Int = 0, val sightings: Int = 0)

@Serializable
private data class CloudDiscovery(val cat: CloudCat)

internal enum class CatNotice { REPORTED }

internal enum class CatReportTarget(val wire: String) { PHOTO("photo"), NOTE("note") }

internal enum class CatReportReason(val wire: String) {
    INAPPROPRIATE("inappropriate"), NOT_A_CAT("notACat"), WRONG_CAT("wrongCat"), HARASSMENT("harassment"), OTHER("other")
}

@Serializable
internal data class CloudRankRow(val rank: Int, val name: String = "", val points: Int = 0, val isMe: Boolean = false)

@Serializable
internal data class CloudMyRank(val rank: Int, val points: Int)

@Serializable
internal data class CloudMonthAward(val month: String, val rank: Int)

@Serializable
internal data class CloudBadges(
    val friendCount: Int = 0,
    val friendTier: Int = 0,
    val friendTiers: List<Int> = listOf(3, 10, 25),
    val discoveries: Int = 0,
    val monthAwards: List<CloudMonthAward> = emptyList()
)

/** This month's "Kedi Dostları" table and the player's badges. */
@Serializable
internal data class CloudLeaderboard(
    val canPlay: Boolean = false,
    val month: String = "",
    val top: List<CloudRankRow> = emptyList(),
    val me: CloudMyRank? = null,
    val badges: CloudBadges = CloudBadges()
)

/** Drawn-scene preview data: the player is 12th, below the top ten. */
internal val SampleLeaderboard = CloudLeaderboard(
    canPlay = true,
    month = "2026-12",
    top = listOf(
        CloudRankRow(1, "E.. D..", 14), CloudRankRow(2, "S.. A..", 11), CloudRankRow(3, "B.. K..", 9),
        CloudRankRow(4, "M.. Y..", 8), CloudRankRow(5, "C.. Ö..", 7), CloudRankRow(6, "D.. T..", 6),
        CloudRankRow(7, "Z.. E..", 6), CloudRankRow(8, "H.. Ş..", 5), CloudRankRow(9, "O.. B..", 5),
        CloudRankRow(10, "İ.. Ç..", 4)
    ),
    me = CloudMyRank(rank = 12, points = 3),
    badges = CloudBadges(friendCount = 7, friendTier = 1, discoveries = 1, monthAwards = emptyList())
)

internal fun CloudCat.toCampusCat(localSightings: Int = 0): CampusCat {
    val coatType = coat?.let { value -> CoatType.entries.firstOrNull { it.name == value } }
    return CampusCat(
        id = id,
        name = name,
        zone = zone,
        coatType = coatType,
        metCount = metCount,
        firstFinder = firstFinderName,
        coat = coatType?.let(::coatArt) ?: TabbyCoat,
        latitude = latitude,
        longitude = longitude,
        discoveredByMe = discoveredByMe,
        mySightings = maxOf(mySightings, localSightings)
    )
}

/**
 * The shared campus cat records on the server. The device journal ([CatJournal]) keeps the
 * player's own album and photos so the camera flow never waits on the network; this object sends
 * each catch to the server in the background and holds the shared atlas and cat pages.
 *
 * Off ([enabled] false) in the drawn-scene previews, which use the guides' sample cats instead.
 */
internal object CampusCatsCloud {
    var enabled = true
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val atlasState = MutableStateFlow<CloudAtlas?>(null)
    /** Null until the first answer; the shared cats otherwise. */
    val atlas: StateFlow<CloudAtlas?> = atlasState.asStateFlow()

    private val pagesState = MutableStateFlow<Map<String, CloudCatPage>>(emptyMap())
    val pages: StateFlow<Map<String, CloudCatPage>> = pagesState.asStateFlow()

    private val errorState = MutableStateFlow<String?>(null)
    /** Last failed request, for a short notice on screen; cleared with [clearError]. */
    val error: StateFlow<String?> = errorState.asStateFlow()
    fun clearError() { errorState.value = null }

    private val noticeState = MutableStateFlow<CatNotice?>(null)
    /** A short "done" message for the player, such as a report sent; cleared with [clearNotice]. */
    val notice: StateFlow<CatNotice?> = noticeState.asStateFlow()
    fun clearNotice() { noticeState.value = null }

    private suspend inline fun <reified T> call(name: String, data: JsonObject = JsonObject(emptyMap())): T =
        json.decodeFromJsonElement(callV2Function(name, data))

    private fun launchReporting(block: suspend () -> Unit) {
        if (!enabled) return
        scope.launch {
            runCatching { block() }.onFailure { errorState.value = it.message }
        }
    }

    private val leaderboardState = MutableStateFlow<CloudLeaderboard?>(null)
    val leaderboard: StateFlow<CloudLeaderboard?> = leaderboardState.asStateFlow()

    fun refreshLeaderboard() {
        if (!enabled) { leaderboardState.value = SampleLeaderboard; return }
        launchReporting { leaderboardState.value = call<CloudLeaderboard>("getCampusCatsLeaderboard") }
    }

    fun refreshAtlas() = launchReporting { atlasState.value = call<CloudAtlas>("getCampusCatsAtlas") }

    fun refreshPage(catId: String) = launchReporting {
        val page = call<CloudCatPage>("getCampusCat", buildJsonObject { put("catId", catId) })
        pagesState.update { it + (catId to page) }
    }

    @OptIn(ExperimentalEncodingApi::class)
    private fun photoField(photo: ByteArray?) = photo?.let { Base64.encode(it) }

    /** Sends a sighting of a shared cat; the album already has it. */
    fun meet(catId: String, where: GeoPoint?, photo: ByteArray?) = launchReporting {
        call<CloudMeet>("meetCampusCat", buildJsonObject {
            put("catId", catId)
            where?.let { put("latitude", it.latitude); put("longitude", it.longitude) }
            photoField(photo)?.let { put("photo", it) }
        })
        atlasState.value = call<CloudAtlas>("getCampusCatsAtlas")
    }

    fun undoMeet(catId: String) = launchReporting {
        call<JsonObject>("undoCampusCatMeet", buildJsonObject { put("catId", catId) })
        atlasState.value = call<CloudAtlas>("getCampusCatsAtlas")
    }

    /** Registers a cat the player named; [onRegistered] gets the shared id for the album entry. */
    fun discover(name: String, coat: CoatType?, zone: String, where: GeoPoint?, photo: ByteArray?, onRegistered: (String) -> Unit) =
        launchReporting {
            val result = call<CloudDiscovery>("discoverCampusCat", buildJsonObject {
                put("name", name)
                coat?.let { put("coat", it.name) }
                put("zone", zone)
                where?.let { put("latitude", it.latitude); put("longitude", it.longitude) }
                photoField(photo)?.let { put("photo", it) }
            })
            onRegistered(result.cat.id)
            atlasState.value = call<CloudAtlas>("getCampusCatsAtlas")
        }

    fun vote(catId: String, traits: Set<CatTrait>) {
        // Shown at once; the server's counts replace it when the page reloads.
        pagesState.update { pages ->
            val page = pages[catId] ?: return@update pages
            val before = page.traits.mine.toSet()
            val after = traits.map { it.name }.toSet()
            val counts = page.traits.counts.toMutableMap()
            CatTrait.entries.forEach { trait ->
                val delta = (trait.name in after).compareTo(false) - (trait.name in before).compareTo(false)
                if (delta != 0) counts[trait.name] = (counts[trait.name] ?: 0) + delta
            }
            val voters = page.traits.voters + (after.isNotEmpty()).compareTo(false) - (before.isNotEmpty()).compareTo(false)
            pages + (catId to page.copy(traits = CloudTraits(voters, counts, after.toList())))
        }
        launchReporting {
            call<JsonObject>("voteCampusCat", buildJsonObject {
                put("catId", catId)
                putJsonArray("traits") { traits.forEach { add(kotlinx.serialization.json.JsonPrimitive(it.name)) } }
            })
        }
    }

    fun addNote(catId: String, text: String) = launchReporting {
        call<JsonObject>("addCampusCatNote", buildJsonObject { put("catId", catId); put("text", text) })
        val page = call<CloudCatPage>("getCampusCat", buildJsonObject { put("catId", catId) })
        pagesState.update { it + (catId to page) }
    }

    /** Reports a photo or note; it disappears for the reporter at once. */
    fun report(targetType: CatReportTarget, targetId: String, reason: CatReportReason, catId: String) {
        pagesState.update { pages ->
            val page = pages[catId] ?: return@update pages
            pages + (catId to page.copy(
                photos = page.photos.filterNot { it.id == targetId },
                notes = page.notes.filterNot { it.id == targetId }
            ))
        }
        if (!enabled) { noticeState.value = CatNotice.REPORTED; return }
        launchReporting {
            call<JsonObject>("reportCampusCatContent", buildJsonObject {
                put("targetType", targetType.wire); put("targetId", targetId); put("reason", reason.wire)
            })
            noticeState.value = CatNotice.REPORTED
        }
    }
}
