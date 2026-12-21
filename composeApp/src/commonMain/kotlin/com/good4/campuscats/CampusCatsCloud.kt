package com.good4.campuscats

import com.good4.core.network.callV2Function
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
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

internal data class CatErrorEvent(val id: Long, val message: String)
internal data class CatNoticeEvent(val id: Long, val notice: CatNotice)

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

internal fun CloudCat.toCampusCat(localSightings: Int = 0, localId: String? = null): CampusCat {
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
        confirmed = confirmed,
        mySightings = maxOf(mySightings, localSightings),
        localId = localId,
        coverThumbUrl = coverThumbUrl ?: coverUrl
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
    private val voteJobs = mutableMapOf<String, Job>()
    private var eventSeq = 0L

    private val atlasState = MutableStateFlow<CloudAtlas?>(null)
    /** Null until the first answer; the shared cats otherwise. */
    val atlas: StateFlow<CloudAtlas?> = atlasState.asStateFlow()

    private val atlasLoadingState = MutableStateFlow(false)
    val atlasLoading: StateFlow<Boolean> = atlasLoadingState.asStateFlow()

    private val atlasErrorState = MutableStateFlow(false)
    val atlasError: StateFlow<Boolean> = atlasErrorState.asStateFlow()

    private val pagesState = MutableStateFlow<Map<String, CloudCatPage>>(emptyMap())
    val pages: StateFlow<Map<String, CloudCatPage>> = pagesState.asStateFlow()

    private val pageLoadingState = MutableStateFlow<Set<String>>(emptySet())
    val pageLoadingIds: StateFlow<Set<String>> = pageLoadingState.asStateFlow()

    private val pageErrorState = MutableStateFlow<Set<String>>(emptySet())
    val pageErrors: StateFlow<Set<String>> = pageErrorState.asStateFlow()

    private val errorState = MutableStateFlow<CatErrorEvent?>(null)
    /** Last failed request, for a short notice on screen; cleared with [clearError]. */
    val error: StateFlow<CatErrorEvent?> = errorState.asStateFlow()
    fun clearError() { errorState.value = null }

    private val noticeState = MutableStateFlow<CatNoticeEvent?>(null)
    /** A short "done" message for the player, such as a report sent; cleared with [clearNotice]. */
    val notice: StateFlow<CatNoticeEvent?> = noticeState.asStateFlow()
    fun clearNotice() { noticeState.value = null }

    private val leaderboardState = MutableStateFlow<CloudLeaderboard?>(null)
    val leaderboard: StateFlow<CloudLeaderboard?> = leaderboardState.asStateFlow()

    private val leaderboardLoadingState = MutableStateFlow(false)
    val leaderboardLoading: StateFlow<Boolean> = leaderboardLoadingState.asStateFlow()

    private val leaderboardErrorState = MutableStateFlow(false)
    val leaderboardError: StateFlow<Boolean> = leaderboardErrorState.asStateFlow()

    private fun reportError(throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        errorState.value = CatErrorEvent(++eventSeq, throwable.message?.takeIf { it.isNotBlank() } ?: "GENERIC")
    }

    private fun emitNotice(notice: CatNotice) {
        noticeState.value = CatNoticeEvent(++eventSeq, notice)
    }

    /** Clears all in-memory state and cancels in-flight network requests on sign-out or user switch. */
    fun reset() {
        scope.coroutineContext.cancelChildren()
        voteJobs.clear()
        atlasState.value = null
        atlasLoadingState.value = false
        atlasErrorState.value = false
        pagesState.value = emptyMap()
        pageLoadingState.value = emptySet()
        pageErrorState.value = emptySet()
        leaderboardState.value = null
        leaderboardLoadingState.value = false
        leaderboardErrorState.value = false
        errorState.value = null
        noticeState.value = null
    }

    private suspend inline fun <reified T> call(name: String, data: JsonObject = JsonObject(emptyMap())): T =
        json.decodeFromJsonElement(callV2Function(name, data))

    private fun launchReporting(onFailure: (() -> Unit)? = null, block: suspend () -> Unit): Job? {
        if (!enabled) return null
        return scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                onFailure?.invoke()
                reportError(e)
            }
        }
    }

    fun refreshLeaderboard() {
        if (!enabled) {
            leaderboardState.value = SampleLeaderboard
            leaderboardLoadingState.value = false
            leaderboardErrorState.value = false
            return
        }
        leaderboardLoadingState.value = true
        leaderboardErrorState.value = false
        scope.launch {
            try {
                leaderboardState.value = call<CloudLeaderboard>("getCampusCatsLeaderboard")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                leaderboardErrorState.value = true
                reportError(e)
            } finally {
                leaderboardLoadingState.value = false
            }
        }
    }

    fun refreshAtlas() {
        if (!enabled) return
        atlasLoadingState.value = true
        atlasErrorState.value = false
        scope.launch {
            try {
                atlasState.value = call<CloudAtlas>("getCampusCatsAtlas")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                atlasErrorState.value = true
                reportError(e)
            } finally {
                atlasLoadingState.value = false
            }
        }
    }

    fun refreshPage(catId: String) {
        if (!enabled) return
        pageLoadingState.update { it + catId }
        pageErrorState.update { it - catId }
        scope.launch {
            try {
                val page = call<CloudCatPage>("getCampusCat", buildJsonObject { put("catId", catId) })
                pagesState.update { it + (catId to page) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                pageErrorState.update { it + catId }
                reportError(e)
            } finally {
                pageLoadingState.update { it - catId }
            }
        }
    }

    @OptIn(ExperimentalEncodingApi::class)
    private fun photoField(photo: ByteArray?) = photo?.let { Base64.encode(it) }

    /** Sends a sighting of a shared cat; rolls back via [onFailure] if the server rejects it. */
    fun meet(catId: String, where: GeoPoint?, photo: ByteArray?, onFailure: () -> Unit = {}) {
        launchReporting(onFailure = onFailure) {
            call<CloudMeet>("meetCampusCat", buildJsonObject {
                put("catId", catId)
                where?.let {
                    put("latitude", it.latitude); put("longitude", it.longitude)
                    // Used by the server only for a cat that has no place yet.
                    zoneFor(it).takeIf { zone -> zone.isNotBlank() }?.let { zone -> put("zone", zone) }
                }
                photoField(photo)?.let { put("photo", it) }
            })
            atlasState.value = call<CloudAtlas>("getCampusCatsAtlas")
        }
    }

    fun undoMeet(catId: String) {
        launchReporting {
            call<JsonObject>("undoCampusCatMeet", buildJsonObject { put("catId", catId) })
            atlasState.value = call<CloudAtlas>("getCampusCatsAtlas")
        }
    }

    /** Registers a cat the player named; [onRegistered] gets the shared id, [onFailure] rolls back local state. */
    fun discover(
        name: String,
        coat: CoatType?,
        zone: String,
        where: GeoPoint?,
        photo: ByteArray?,
        onRegistered: (String) -> Unit,
        onFailure: () -> Unit = {}
    ) {
        launchReporting(onFailure = onFailure) {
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
    }

    fun vote(catId: String, traits: Set<CatTrait>) {
        val previousPage = pagesState.value[catId] ?: return
        // Shown at once; rolled back if the server rejects it.
        pagesState.update { pages ->
            val page = pages[catId] ?: return@update pages
            val before = page.traits.mine.toSet()
            val after = traits.map { it.name }.toSet()
            val counts = page.traits.counts.toMutableMap()
            CatTrait.entries.forEach { trait ->
                val delta = (trait.name in after).compareTo(false) - (trait.name in before).compareTo(false)
                if (delta != 0) counts[trait.name] = ((counts[trait.name] ?: 0) + delta).coerceAtLeast(0)
            }
            val voters = (page.traits.voters + (after.isNotEmpty()).compareTo(false) - (before.isNotEmpty()).compareTo(false)).coerceAtLeast(0)
            pages + (catId to page.copy(traits = CloudTraits(voters, counts, after.toList())))
        }
        voteJobs[catId]?.cancel()
        val job = launchReporting(onFailure = {
            pagesState.update { it + (catId to previousPage) }
            refreshPage(catId)
        }) {
            call<JsonObject>("voteCampusCat", buildJsonObject {
                put("catId", catId)
                putJsonArray("traits") { traits.forEach { add(kotlinx.serialization.json.JsonPrimitive(it.name)) } }
            })
        }
        if (job != null) voteJobs[catId] = job
    }

    /** Sends a note and returns true only when accepted by the server so the UI can preserve drafts on failure. */
    suspend fun addNoteResult(catId: String, text: String): Boolean {
        if (!enabled) return true
        return try {
            call<JsonObject>("addCampusCatNote", buildJsonObject { put("catId", catId); put("text", text) })
            val page = call<CloudCatPage>("getCampusCat", buildJsonObject { put("catId", catId) })
            pagesState.update { it + (catId to page) }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            reportError(e)
            false
        }
    }

    /** Reports a photo or note; it disappears for the reporter at once. */
    fun report(targetType: CatReportTarget, targetId: String, reason: CatReportReason, catId: String) {
        val previousPage = pagesState.value[catId]
        pagesState.update { pages ->
            val page = pages[catId] ?: return@update pages
            pages + (catId to page.copy(
                photos = page.photos.filterNot { it.id == targetId },
                notes = page.notes.filterNot { it.id == targetId }
            ))
        }
        if (!enabled) { emitNotice(CatNotice.REPORTED); return }
        launchReporting(onFailure = {
            if (previousPage != null) pagesState.update { it + (catId to previousPage) }
        }) {
            call<JsonObject>("reportCampusCatContent", buildJsonObject {
                put("targetType", targetType.wire); put("targetId", targetId); put("reason", reason.wire)
            })
            emitNotice(CatNotice.REPORTED)
        }
    }
}

/**
 * Coordinates user-scoped session transitions across all Campus Cats caches and device storage so
 * sign-out, account switching and account deletion never leak one account's album/photos to another.
 */
object CampusCatsSession {
    private var activeUid: String? = null
    private var initialized = false

    fun syncUser(uid: String?) {
        if (initialized && activeUid == uid) return
        initialized = true
        activeUid = uid
        CampusCatsCloud.reset()
        CatPhotoCache.clear()
        CatJournalStorage.setScope(uid)
        CatJournal.reload()
        CatTalk.reload()
    }

    fun onSignOut() {
        syncUser(null)
    }

    fun onDeleteAccount(uid: String?) {
        val target = uid ?: activeUid
        syncUser(null)
        CatJournalStorage.clearScope(target)
    }
}
