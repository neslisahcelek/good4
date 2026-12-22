package com.good4.community

import com.good4.analytics.*

import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.getString
import com.good4.core.presentation.UiText
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.good4.core.util.AppEnvironment
import com.good4.core.util.FirebaseBackend
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.toLocalDateTime

data class EventEditorState(
    val entryId: String?,
    val initial: CommunityEntryDto,
    val draft: CommunityEntryDto,
    val image: ByteArray? = null,
    val showErrors: Boolean = false,
    val fieldErrors: Map<EventField, UiText> = emptyMap()
) {
    val dirty: Boolean get() = draft != initial.withSuggestedEnd() || image != null
}

data class CommunityState(
    val communities: List<Community> = emptyList(),
    val communitiesLoaded: Boolean = false,
    val featuredEvents: List<CommunityFeaturedEvent> = emptyList(),
    val featuredCoupons: List<CommunityFeaturedEvent> = emptyList(),
    val couponsError: UiText? = null,
    val selectedCouponsError: UiText? = null,
    val featuredEventsLoading: Boolean = false,
    val featuredEventsError: String? = null,
    val selectedCategoryId: String = "",
    val followedOnly: Boolean = false,
    val followedCommunityIds: Set<String> = emptySet(),
    val followingLoading: Boolean = false,
    val followingLoaded: Boolean = false,
    val followingError: String? = null,
    val selected: Community? = null,
    val entries: List<CommunityEntry> = emptyList(),
    val entriesCursor: String? = null,
    val access: CommunityAccessDto = CommunityAccessDto(),
    val businesses: List<CommunityBusiness> = emptyList(),
    val isFollowing: Boolean = false,
    val followLoading: Boolean = false,
    val generatedCouponCode: String? = null,
    val generatedCouponEntryId: String? = null,
    val codeGenerating: Boolean = false,
    val couponCodeSeconds: Int = 0,
    val couponCodeExpiresAt: kotlinx.datetime.Instant? = null,
    val couponCodeMessage: UiText? = null,
    val registrationsByEntry: Map<String, List<CommunityEventRegistrationDto>> = emptyMap(),
    val attendanceByEntry: Map<String, List<EventAttendanceDto>> = emptyMap(),
    val followerCount: Int? = null,
    val ticket: CommunityEventRegistrationDto? = null,
    val ticketEventId: String? = null,
    val admissionBusy: Boolean = false,
    val admissionMessage: String? = null,
    val registeredEventIds: Set<String> = emptySet(),
    val registrationLoadingIds: Set<String> = emptySet(),
    /** Subset of [registrationLoadingIds] whose pending request cancels a registration. */
    val cancellingRegistrationIds: Set<String> = emptySet(),
    val justRegisteredEntryId: String? = null,
    val loading: Boolean = true,
    val saving: Boolean = false,
    val eventEditor: EventEditorState? = null,
    val error: String? = null,
    val blockedCommunityIds: Set<String> = emptySet(),
    val reportSending: Boolean = false,
    val reportSentEntryId: String? = null,
    val reportError: String? = null,
    /** The door page's last answer: who was just let in, or why not. */
    val gateResult: AdmissionResult? = null,
    val gateError: String? = null,
    val gateNotice: String? = null,
    val staffMembers: List<GateMember> = emptyList(),
    val staffLoading: Boolean = false,
    val staffInviteCode: String? = null,
    val announcementSending: Boolean = false,
    val eventMessages: Map<String, List<EventAnnouncement>> = emptyMap(),
    /** Student side: the place in line for each event the student waits on. */
    val waitlistPositions: Map<String, Int> = emptyMap(),
    val waitlistLoadingIds: Set<String> = emptySet(),
    /** Ticket codes shown inline on the student's event page, keyed by event. */
    val ticketTokens: Map<String, String> = emptyMap(),
    /** The student's runs with the open community, oldest first; null until they are loaded. */
    val runs: List<EarnedRun>? = null,
    val runCardFailed: Boolean = false,
    /** A sticker the student just won and has not seen yet. */
    val newRun: EarnedRun? = null
) {
    val canManage: Boolean get() = access.active && selected?.id in access.communityIds
    /** Door helpers scan and admit; editing, notes and the team stay with managers. */
    val canEditEvents: Boolean get() = canManage && selected?.id !in access.staffOnlyIds
    val filteredFeaturedEvents: List<CommunityFeaturedEvent> get() = filterFeaturedCommunityEvents(
        featuredEvents, selectedCategoryId, followedOnly, followedCommunityIds,
    )
}

internal fun CommunityState.withStudentRegistration(entryId: String, registered: Boolean, showFeedback: Boolean = false): CommunityState {
    val adjustment = if (registered == (entryId in registeredEventIds)) 0 else if (registered) 1 else -1
    return copy(
        registeredEventIds = if (registered) registeredEventIds + entryId else registeredEventIds - entryId,
        registrationLoadingIds = registrationLoadingIds - entryId,
        cancellingRegistrationIds = cancellingRegistrationIds - entryId,
        justRegisteredEntryId = if (registered && showFeedback) entryId else null,
        entries = entries.map { entry ->
            if (entry.id == entryId) entry.copy(data = entry.data.copy(registrationCount = (entry.data.registrationCount + adjustment).coerceAtLeast(0)))
            else entry
        }
    )
}

/** How often the event page asks whether the door let the student in. */
private const val RUN_CARD_REFRESH_MS = 20_000L

/**
 * A run club's event goes live with a sticker. Drafts can wait, and an event that was already live
 * without one stays editable.
 */
internal fun CommunityState.needsSticker(editor: EventEditorState, status: String): Boolean =
    selected?.data?.runCardEnabled == true && status == "published" &&
        (editor.entryId == null || editor.initial.status == "draft" || editor.initial.runStickerId.isNotBlank())

class CommunityViewModel(private val repository: CommunityRepository, private val admission: EventAdmissionGateway = NativeEventAdmissionGateway, private val analytics: AnalyticsTracker = NoOpAnalyticsTracker) : ViewModel() {
    private val mutable = MutableStateFlow(CommunityState())
    val state = mutable.asStateFlow()
    private var couponCountdownJob: Job? = null
    private var couponIssueJob: Job? = null
    private var loadingJob: Job? = null
    private var registrationJob: Job? = null
    private var runCardJob: Job? = null
    private var runCardUpdatesJob: Job? = null
    private var featuredEventsJob: Job? = null
    private var featuredEventsKey: String? = null
    private var followingJob: Job? = null
    private var followingUserId: String? = null
    private var observedUserId = repository.currentUserId
    private var updatesVisible = false
    private var visibleStudentEventId: String? = null
    private var selectionGeneration = 0
    private var loadingGeneration = 0
    private var hasLoadedCommunities = false
    private var pendingAutoSelectManaged = false

    init {
        loadAccessOnly()
        viewModelScope.launch {
            repository.authStateFlow.collect { user ->
                if (user?.uid != observedUserId) {
                    repository.invalidateAccessCache()
                    selectionGeneration++
                    loadingGeneration++
                    hasLoadedCommunities = false
                    pendingAutoSelectManaged = false
                    couponIssueJob?.cancel()
                    couponCountdownJob?.cancel()
                    observedUserId = user?.uid
                    loadingJob?.cancel()
                    registrationJob?.cancel()
                    stopRunCard()
                    featuredEventsJob?.cancel()
                    followingJob?.cancel()
                    featuredEventsKey = null
                    followingUserId = null
                    mutable.value = CommunityState(loading = false, communitiesLoaded = false)
                    if (user != null) loadAccessOnly()
                }
            }
        }
    }

    /**
     * Opens the manager's single managed community when entering Communities from Home.
     * If communities have not loaded yet, queues selection for right after [load] completes.
     */
    fun openManagedIfSingle() {
        val snapshot = mutable.value
        if (snapshot.communitiesLoaded) {
            pendingAutoSelectManaged = false
            val managed = snapshot.communities.filter { snapshot.access.active && it.id in snapshot.access.communityIds }
            if (managed.size == 1) select(managed.first()) else back()
        } else {
            pendingAutoSelectManaged = true
            back()
            refreshCommunities()
        }
    }

    /** Lightweight startup check: resolves manager/staff access without triggering the full community list waterfall. */
    private fun loadAccessOnly() {
        val uid = repository.currentUserId ?: return
        val generation = ++loadingGeneration
        loadingJob?.cancel()
        loadingJob = viewModelScope.launch {
            try {
                val access = repository.access()
                if (generation != loadingGeneration || uid != repository.currentUserId) return@launch
                mutable.update { it.copy(access = access) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Full load() will surface errors when the user opens Communities.
            }
        }
    }

    fun selectCategory(categoryId: String) {
        if (categoryId.isNotEmpty() && categoryId != EventCategory.UNCATEGORIZED && EventCategory.fromId(categoryId) == null) return
        mutable.update { it.copy(selectedCategoryId = categoryId) }
    }

    fun setFollowedOnly(selected: Boolean) {
        mutable.update { it.copy(followedOnly = selected) }
        if (selected) refreshFollowing()
    }

    fun refreshFollowing(force: Boolean = false) {
        if (AppEnvironment.firebaseBackend != FirebaseBackend.V2) return
        val uid = repository.currentUserId
        if (uid == null) {
            followingJob?.cancel()
            followingUserId = null
            mutable.update { it.copy(followedCommunityIds = emptySet(), followingLoaded = false, followingLoading = false, followingError = null) }
            return
        }
        val snapshot = mutable.value
        if (!force && followingUserId == uid && (snapshot.followingLoading || snapshot.followingLoaded)) return
        followingUserId = uid
        followingJob?.cancel()
        mutable.update { it.copy(followingLoading = true, followingError = null) }
        followingJob = viewModelScope.launch {
            try {
                val ids = repository.followingCommunityIds()
                if (repository.currentUserId == uid) {
                    mutable.update { it.copy(followedCommunityIds = ids, followingLoading = false, followingLoaded = true, followingError = null) }
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                if (repository.currentUserId == uid) {
                    mutable.update { it.copy(followingLoading = false, followingLoaded = false, followingError = "Takip ettiğiniz topluluklar yüklenemedi.") }
                }
            }
        }
    }

    /**
     * Reloads the list in place when the student comes back to it, so a community approved while the
     * app stayed open shows up without a restart. A load that is already running is left alone.
     */
    fun refreshCommunities() {
        if (mutable.value.loading || repository.currentUserId == null) return
        load(silent = hasLoadedCommunities)
    }

    fun load(silent: Boolean = false) {
        val generation = ++loadingGeneration
        val uid = repository.currentUserId
        loadingJob?.cancel()
        loadingJob = viewModelScope.launch {
            if (!silent) mutable.update { it.copy(loading = true, error = null) }
            try {
                val (communities, access, blocked) = coroutineScope {
                    val communitiesDeferred = async { repository.list() }
                    val accessDeferred = async { repository.access() }
                    val blockedDeferred = async { loadBlockedCommunityIds() }
                    Triple(communitiesDeferred.await(), accessDeferred.await(), blockedDeferred.await())
                }
                val businesses = if (access.active && access.communityIds.isNotEmpty()) {
                    repository.businesses()
                } else emptyList()
                val visibleCommunities = filterVisibleCommunities(communities, access, blocked)
                var couponFailure: String? = null
                // One quiet retry covers a dropped connection right after the app comes to the front.
                val coupons = (0..1).firstNotNullOfOrNull { attempt ->
                    if (attempt > 0) delay(1_500)
                    try {
                        repository.featuredCoupons(visibleCommunities)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        couponFailure = e.message
                        null
                    }
                }
                if (generation != loadingGeneration || uid != repository.currentUserId) return@launch
                hasLoadedCommunities = true
                mutable.update {
                    it.copy(
                        // Managers always keep their own community, even if it was blocked earlier.
                        communities = visibleCommunities,
                        communitiesLoaded = true,
                        blockedCommunityIds = blocked,
                        access = access,
                        businesses = businesses,
                        featuredCoupons = coupons.orEmpty(),
                        couponsError = when {
                            coupons != null -> null
                            // Test builds show the technical reason so a device-only failure can be diagnosed.
                            AppEnvironment.isDebug -> UiText.DynamicString("Kuponlar yüklenemedi: ${couponFailure.orEmpty()}")
                            else -> UiText.StringResourceId(Res.string.community_coupon_load_error)
                        },
                        loading = false,
                        error = null
                    )
                }
                if (pendingAutoSelectManaged && mutable.value.selected == null) {
                    pendingAutoSelectManaged = false
                    val managed = visibleCommunities.filter { access.active && it.id in access.communityIds }
                    if (managed.size == 1) select(managed.first())
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (generation != loadingGeneration || uid != repository.currentUserId) return@launch
                // A failed background refresh keeps the list that is already on screen.
                if (!silent) mutable.update { it.copy(loading = false, error = e.message) }
            }
        }
    }

    fun refreshFeaturedEvents(today: String, force: Boolean = false) {
        val snapshot = mutable.value
        if (!snapshot.loading && snapshot.selected == null) refreshFollowing(force)
        if (snapshot.loading || snapshot.selected != null || snapshot.communities.isEmpty()) return
        val communityKey = snapshot.communities.joinToString("|") {
            "${it.id}:${it.data.name}:${it.data.logoUrl}"
        }
        val key = "$today:$communityKey"
        if (!force && featuredEventsKey == key) return
        featuredEventsKey = key
        featuredEventsJob?.cancel()
        mutable.update { it.copy(featuredEventsLoading = true, featuredEventsError = null) }
        featuredEventsJob = viewModelScope.launch {
            try {
                val events = repository.featuredEvents(snapshot.communities, today)
                mutable.update {
                    it.copy(featuredEvents = events, featuredEventsLoading = false, featuredEventsError = null)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutable.update {
                    it.copy(
                        featuredEvents = emptyList(),
                        featuredEventsLoading = false,
                        featuredEventsError = e.message ?: "Etkinlikler yüklenemedi."
                    )
                }
            }
        }
    }

    fun select(community: Community, targetEventId: String? = null) {
        if (community.id in mutable.value.blockedCommunityIds && community.id !in mutable.value.access.communityIds) return
        selectionGeneration++
        val generation = ++loadingGeneration
        val uid = repository.currentUserId
        couponIssueJob?.cancel()
        couponCountdownJob?.cancel()
        loadingJob?.cancel()
        registrationJob?.cancel()
        stopRunCard()
        mutable.update {
            it.copy(
                selected = community,
                entries = emptyList(),
                entriesCursor = null,
                loading = true,
                error = null,
                selectedCouponsError = null,
                generatedCouponCode = null,
                generatedCouponEntryId = null,
                couponCodeSeconds = 0,
                couponCodeExpiresAt = null,
                couponCodeMessage = null,
                codeGenerating = false,
                registrationsByEntry = emptyMap(),
                attendanceByEntry = emptyMap(),
                followerCount = null,
                ticket = null,
                ticketEventId = null,
                admissionMessage = null,
                registeredEventIds = emptySet(),
                registrationLoadingIds = emptySet(),
                cancellingRegistrationIds = emptySet(),
                justRegisteredEntryId = null,
                eventEditor = null,
                gateResult = null, gateError = null, gateNotice = null,
                staffMembers = emptyList(), staffInviteCode = null,
                eventMessages = emptyMap(), waitlistPositions = emptyMap(), ticketTokens = emptyMap(),
                runs = null, runCardFailed = false, newRun = null
            )
        }
        loadingJob = viewModelScope.launch {
            try {
                val access = repository.access()
                val manager = access.active && community.id in access.communityIds
                // Door helpers only see published events; the rules refuse them drafts, so a query that
                // could return a draft would fail as a whole.
                val (page, coupons, following) = coroutineScope {
                    val pageDeferred = async {
                        repository.entryPage(community.id, manager && community.id !in access.staffOnlyIds)
                    }
                    // An unavailable coupon query must not hide successfully loaded events.
                    val couponsDeferred = async {
                        try {
                            repository.couponEntries(community.id)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                    }
                    val followingDeferred = async { repository.isFollowing(community.id) }
                    Triple(pageDeferred.await(), couponsDeferred.await(), followingDeferred.await())
                }
                val loadedEntries = page.first + coupons.orEmpty()
                val target = targetEventId?.takeIf { id -> loadedEntries.none { it.id == id } }
                    ?.let { repository.publishedEntry(community.id, it) }
                val entries = loadedEntries + listOfNotNull(target)
                val events = entries.filter { it.data.kind == "event" && it.data.status == "published" }
                val registrations = if (manager) {
                    coroutineScope {
                        events.map { event ->
                            async {
                                event.id to repository.registrations(community.id, event.id, skipManagerCheck = true)
                            }
                        }.awaitAll().toMap()
                    }
                } else emptyMap()
                val registered = if (manager) emptySet() else {
                    coroutineScope {
                        events.map { event ->
                            async {
                                if (repository.isRegistered(community.id, event.id)) event.id else null
                            }
                        }.awaitAll().filterNotNull().toSet()
                    }
                }
                if (generation != loadingGeneration || uid != repository.currentUserId) return@launch
                mutable.update {
                    it.copy(
                        access = access,
                        entries = entries,
                        entriesCursor = page.second,
                        selectedCouponsError = if (coupons == null) UiText.StringResourceId(Res.string.community_coupon_load_error) else null,
                        isFollowing = following,
                        registrationsByEntry = registrations,
                        registeredEventIds = registered,
                        loading = false
                    )
                }
                if (manager && updatesVisible) startRegistrationUpdates(community.id)
                if (!manager) loadRunCard()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (generation == loadingGeneration && uid == repository.currentUserId) {
                    mutable.update { it.copy(loading = false, error = communityErrorMessage(e)) }
                }
            }
        }
    }

    fun loadMoreEntries() {
        val snapshot = mutable.value
        val community = snapshot.selected ?: return
        val cursor = snapshot.entriesCursor ?: return
        if (snapshot.loading) return
        val generation = ++loadingGeneration
        val uid = repository.currentUserId
        mutable.update { it.copy(loading = true) }
        loadingJob = viewModelScope.launch {
            try {
                val page = repository.entryPage(community.id, snapshot.canEditEvents, cursor)
                val registered = if (snapshot.canManage) emptySet() else coroutineScope {
                    page.first.map { entry ->
                        async {
                            if (repository.isRegistered(community.id, entry.id)) entry.id else null
                        }
                    }.awaitAll().filterNotNull().toSet()
                }
                if (generation != loadingGeneration || uid != repository.currentUserId) return@launch
                mutable.update { it.copy(entries = (it.entries + page.first).distinctBy { entry -> entry.id }, entriesCursor = page.second, registeredEventIds = it.registeredEventIds + registered, loading = false) }
                if (snapshot.canManage && updatesVisible) startRegistrationUpdates(community.id)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (generation == loadingGeneration && uid == repository.currentUserId) {
                    mutable.update { it.copy(loading = false, error = communityErrorMessage(e)) }
                }
            }
        }
    }

    fun back() {
        selectionGeneration++
        loadingGeneration++
        couponIssueJob?.cancel()
        couponCountdownJob?.cancel()
        loadingJob?.cancel()
        registrationJob?.cancel()
        stopRunCard()
        mutable.update {
            it.copy(
                selected = null,
                selectedCouponsError = null,
                error = null,
                loading = false,
                entries = emptyList(),
                generatedCouponCode = null,
                generatedCouponEntryId = null,
                couponCodeSeconds = 0,
                couponCodeExpiresAt = null,
                couponCodeMessage = null,
                codeGenerating = false,
                registrationsByEntry = emptyMap(),
                attendanceByEntry = emptyMap(),
                registeredEventIds = emptySet(),
                registrationLoadingIds = emptySet(),
                cancellingRegistrationIds = emptySet(),
                justRegisteredEntryId = null,
                eventEditor = null,
                gateResult = null, gateError = null, gateNotice = null,
                staffMembers = emptyList(), staffInviteCode = null,
                eventMessages = emptyMap(), waitlistPositions = emptyMap(), ticketTokens = emptyMap(),
                runs = null, runCardFailed = false, newRun = null
            )
        }
    }
    fun clearError() { mutable.update { it.copy(error = null) } }
    fun clearRegistrationFeedback() { mutable.update { it.copy(justRegisteredEntryId = null) } }
    fun setStudentEventVisible(entryId: String?) {
        visibleStudentEventId = entryId
        clearRegistrationFeedback()
    }

    fun blockCommunity(community: Community) {
        val blocked = mutable.value.blockedCommunityIds + community.id
        saveBlockedCommunityIds(blocked)
        com.good4.notification.PushSignals.refresh()
        back()
        mutable.update { state ->
            state.copy(
                blockedCommunityIds = blocked,
                communities = state.communities.filterNot { it.id == community.id },
                featuredEvents = state.featuredEvents.filterNot { it.community.id == community.id },
                featuredCoupons = state.featuredCoupons.filterNot { it.community.id == community.id }
            )
        }
    }

    fun unblockAllCommunities() {
        saveBlockedCommunityIds(emptySet())
        com.good4.notification.PushSignals.refresh()
        featuredEventsKey = null
        load()
    }

    fun reportEntry(entry: CommunityEntry, reason: String, details: String) {
        val community = mutable.value.selected ?: return
        if (mutable.value.reportSending) return
        viewModelScope.launch {
            mutable.update { it.copy(reportSending = true, reportError = null, reportSentEntryId = null) }
            try {
                repository.reportContent(community, entry, reason, details)
                mutable.update { it.copy(reportSending = false, reportSentEntryId = entry.id) }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                mutable.update {
                    it.copy(reportSending = false, reportError = e.message ?: "Bildirim gönderilemedi. Tekrar deneyin.")
                }
            }
        }
    }

    fun clearReportStatus() { mutable.update { it.copy(reportSentEntryId = null, reportError = null) } }
    fun pauseUpdates() { updatesVisible = false; registrationJob?.cancel() }
    fun resumeUpdates() {
        updatesVisible = true
        val state = mutable.value
        if (state.canManage && !state.loading) state.selected?.let { startRegistrationUpdates(it.id) }
    }
    fun reportError(message: String) { mutable.update { it.copy(error = message) } }
    fun clearAdmissionMessage() { mutable.update { it.copy(admissionMessage = null, error = null) } }
    fun closeTicket() { mutable.update { it.copy(ticket = null, ticketEventId = null) } }

    fun showTicket(entry: CommunityEntry) {
        val community = mutable.value.selected ?: return
        viewModelScope.launch {
            try {
                val ticket = repository.ticket(community.id, entry)
                if (mutable.value.selected?.id == community.id) mutable.update { it.copy(ticket = ticket, ticketEventId = entry.id, error = null) }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { reportError(e.message ?: "Bilet yüklenemedi.") }
        }
    }

    fun admit(entry: CommunityEntry, userId: String? = null, scanned: String? = null, undo: Boolean = false) {
        val snapshot = mutable.value
        val community = snapshot.selected ?: return
        if (!snapshot.canManage || snapshot.admissionBusy) return
        viewModelScope.launch {
            mutable.update { it.copy(admissionBusy = true, admissionMessage = null, error = null, gateResult = null, gateError = null, gateNotice = null) }
            try {
                val token = scanned?.let { parseEventTicket(it, community.id, entry.id) }
                val registrations = repository.registrations(community.id, entry.id)
                val student = if (token != null) registrations.singleOrNull { it.ticketToken == token }
                    else registrations.firstOrNull { it.userId == userId }
                check(student != null) { "Öğrencinin kaydı bulunamadı veya bilet iptal edilmiş." }
                val changed = admission.record(community.id, entry.id, student.userId, token, undo)
                val outcome = when {
                    undo -> AdmissionOutcome.UNDONE
                    changed -> AdmissionOutcome.ADMITTED
                    else -> AdmissionOutcome.ALREADY_IN
                }
                mutable.update { it.copy(
                    gateResult = AdmissionResult(student.userId, student.displayName, outcome),
                    admissionMessage = when (outcome) {
                        AdmissionOutcome.UNDONE -> "${student.displayName}: giriş işareti geri alındı."
                        AdmissionOutcome.ADMITTED -> "${student.displayName}: giriş onaylandı."
                        AdmissionOutcome.ALREADY_IN -> "${student.displayName}: bu öğrencinin girişi zaten yapılmış."
                    }
                ) }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                val detail = e.message.orEmpty()
                val message = when {
                    detail in communityServerMessages -> communityErrorMessage(e)
                    "Bu bilet" in detail || "Bu bir Good4" in detail || "Bilet geçersiz" in detail || "Öğrencinin" in detail || "giriş almıyor" in detail -> detail.take(200)
                    else -> "Giriş onayı alınamadı. Bağlantınızı ve yönetim yetkinizi kontrol edip tekrar deneyin."
                }
                mutable.update { it.copy(error = message, gateError = message) }
            }
            finally { mutable.update { it.copy(admissionBusy = false) } }
        }
    }

    // ---------------------------------------------------------------- Door page

    fun clearGate() { mutable.update { it.copy(gateResult = null, gateError = null, gateNotice = null, error = null) } }
    fun reportGateError(message: String) { mutable.update { it.copy(gateError = message, gateResult = null, gateNotice = null) } }

    /** Lets a registered guest in without a ticket scan, recording why. */
    fun admitManually(entry: CommunityEntry, guest: CommunityEventRegistrationDto, reason: String) = gateAction {
        val changed = repository.admitManually(entry.id, guest.ticketToken, reason)
        mutable.update { it.copy(gateResult = AdmissionResult(guest.userId, guest.displayName,
            if (changed) AdmissionOutcome.ADMITTED else AdmissionOutcome.ALREADY_IN)) }
    }

    /** Takes back the entry shown in the door page's answer card. */
    fun undoLastAdmission(entry: CommunityEntry) {
        val last = mutable.value.gateResult ?: return
        val guest = mutable.value.registrationsByEntry[entry.id].orEmpty().firstOrNull { it.userId == last.userId } ?: return
        gateAction {
            repository.undoAdmission(entry.id, guest.ticketToken)
            mutable.update { it.copy(gateResult = AdmissionResult(guest.userId, guest.displayName, AdmissionOutcome.UNDONE)) }
        }
    }

    private fun gateAction(action: suspend () -> Unit) {
        val snapshot = mutable.value
        if (!snapshot.canManage || snapshot.admissionBusy) return
        val generation = selectionGeneration
        viewModelScope.launch {
            mutable.update { it.copy(admissionBusy = true, gateResult = null, gateError = null, gateNotice = null) }
            try { action() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                val message = communityErrorMessage(e)
                if (generation == selectionGeneration) mutable.update { it.copy(gateError = message) }
            }
            finally { mutable.update { it.copy(admissionBusy = false) } }
        }
    }

    fun loadEventMessages(eventId: String) {
        val generation = selectionGeneration
        viewModelScope.launch {
            try {
                val messages = repository.eventMessages(eventId)
                if (generation == selectionGeneration) mutable.update { it.copy(eventMessages = it.eventMessages + (eventId to messages)) }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* Notes are secondary; the page keeps what it had. */ }
        }
    }

    private var announcementRequestId: String? = null

    /** A fresh id per note; a retry after a lost answer reuses it so students get the note once. */
    fun startAnnouncement() { announcementRequestId = newEventTicketToken() }

    fun sendAnnouncement(entry: CommunityEntry, body: String, onSent: () -> Unit) {
        val community = mutable.value.selected ?: return
        if (!mutable.value.canEditEvents || mutable.value.announcementSending || body.isBlank()) return
        val requestId = announcementRequestId ?: newEventTicketToken().also { announcementRequestId = it }
        viewModelScope.launch {
            mutable.update { it.copy(announcementSending = true, gateError = null, gateNotice = null) }
            try {
                repository.sendEventMessage(community.id, entry.id, body.trim(), requestId)
                announcementRequestId = null
                mutable.update { it.copy(announcementSending = false, gateNotice = getString(Res.string.event_announce_sent)) }
                onSent()
                loadEventMessages(entry.id)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                val message = communityErrorMessage(e)
                mutable.update { it.copy(announcementSending = false, gateError = message) }
            }
        }
    }

    // ---------------------------------------------------------------- Door team

    fun loadStaff() {
        val community = mutable.value.selected ?: return
        if (!mutable.value.canEditEvents) return
        viewModelScope.launch {
            mutable.update { it.copy(staffLoading = true, staffInviteCode = null) }
            try {
                val members = repository.staff(community.id)
                if (mutable.value.selected?.id == community.id) mutable.update { it.copy(staffMembers = members) }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { val message = communityErrorMessage(e); mutable.update { it.copy(gateError = message) } }
            finally { mutable.update { it.copy(staffLoading = false) } }
        }
    }

    fun createStaffInvite() {
        val community = mutable.value.selected ?: return
        if (!mutable.value.canEditEvents || mutable.value.staffLoading) return
        viewModelScope.launch {
            mutable.update { it.copy(staffLoading = true, gateError = null) }
            try {
                val code = repository.createStaffInvite(community.id)
                if (mutable.value.selected?.id == community.id) mutable.update { it.copy(staffInviteCode = code) }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { val message = communityErrorMessage(e); mutable.update { it.copy(gateError = message) } }
            finally { mutable.update { it.copy(staffLoading = false) } }
        }
    }

    fun removeStaff(member: GateMember) {
        val community = mutable.value.selected ?: return
        if (!mutable.value.canEditEvents || mutable.value.staffLoading || member.isManager) return
        viewModelScope.launch {
            mutable.update { it.copy(staffLoading = true, gateError = null) }
            try {
                repository.removeStaff(community.id, member.userId)
                val notice = getString(Res.string.event_staff_removed, member.name)
                mutable.update { it.copy(staffMembers = it.staffMembers - member, gateNotice = notice) }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { val message = communityErrorMessage(e); mutable.update { it.copy(gateError = message) } }
            finally { mutable.update { it.copy(staffLoading = false) } }
        }
    }

    fun showGateNotice(message: String) { mutable.update { it.copy(gateNotice = message, gateError = null) } }

    // ---------------------------------------------------------------- Student: waitlist and my events

    fun refreshWaitlist(entry: CommunityEntry) {
        if (AppEnvironment.firebaseBackend != FirebaseBackend.V2 || mutable.value.canManage) return
        val generation = selectionGeneration
        viewModelScope.launch {
            try {
                val position = repository.waitlistPosition(entry.id)
                if (generation == selectionGeneration) mutable.update { it.withWaitlist(entry.id, position) }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* The page falls back to "full"; joining again reports any real problem. */ }
        }
    }

    fun setWaitlist(entry: CommunityEntry, waiting: Boolean) {
        if (entry.id in mutable.value.waitlistLoadingIds) return
        val generation = selectionGeneration
        mutable.update { it.copy(waitlistLoadingIds = it.waitlistLoadingIds + entry.id, error = null) }
        viewModelScope.launch {
            try {
                val position = repository.setWaitlist(entry.id, waiting)
                if (generation == selectionGeneration) mutable.update { it.withWaitlist(entry.id, position) }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                val message = communityErrorMessage(e)
                if (generation == selectionGeneration) mutable.update { it.copy(error = message) }
                // "Seats opened" means the page is stale: refresh it so the register button shows.
                if (e.message == "EVENT_HAS_SEATS") mutable.value.selected?.let { select(it, entry.id) }
            } finally { mutable.update { it.copy(waitlistLoadingIds = it.waitlistLoadingIds - entry.id) } }
        }
    }

    private fun CommunityState.withWaitlist(eventId: String, position: Int?) =
        copy(waitlistPositions = if (position == null) waitlistPositions - eventId else waitlistPositions + (eventId to position))

    // ---------------------------------------------------------------- Student: run card

    private fun stopRunCard() {
        runCardJob?.cancel()
        runCardUpdatesJob?.cancel()
    }

    /** Reads the card again; a read that is already running is left alone. */
    fun loadRunCard() {
        val community = mutable.value.selected ?: return
        val uid = repository.currentUserId ?: return
        if (!community.data.runCardEnabled || mutable.value.canManage || runCardJob?.isActive == true) return
        val generation = selectionGeneration
        runCardJob = viewModelScope.launch {
            try {
                val runs = repository.runCard(community.id)
                if (generation != selectionGeneration || uid != repository.currentUserId) return@launch
                if (runs == null) {
                    mutable.update { it.copy(runs = null, runCardFailed = false, newRun = null) }
                    return@launch
                }
                val fresh = newlyEarnedRun(runs, loadSeenRunIds(uid), eventNow().date)
                mutable.update {
                    // The ticket is a dialog of its own and would cover the celebration.
                    if (fresh != null) it.copy(runs = runs, runCardFailed = false, newRun = fresh, ticket = null, ticketEventId = null)
                    else it.copy(runs = runs, runCardFailed = false, newRun = null)
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (generation == selectionGeneration && uid == repository.currentUserId) {
                    if ("ROLE_NOT_ALLOWED" in e.message.orEmpty()) {
                        mutable.update { it.copy(runs = null, runCardFailed = false, newRun = null) }
                    } else {
                        mutable.update { it.copy(runCardFailed = true) }
                    }
                }
            }
        }
    }

    /** While the student waits at the door, the sticker should appear without leaving the page. */
    fun startRunCardUpdates() {
        runCardUpdatesJob?.cancel()
        runCardUpdatesJob = viewModelScope.launch {
            while (true) {
                loadRunCard()
                delay(RUN_CARD_REFRESH_MS)
            }
        }
    }

    fun stopRunCardUpdates() { runCardUpdatesJob?.cancel() }

    fun markRunsSeen() {
        val uid = repository.currentUserId ?: return
        saveSeenRunIds(uid, loadSeenRunIds(uid) + mutable.value.runs.orEmpty().map { it.eventId })
        mutable.update { it.copy(newRun = null) }
    }

    /** Loads the student's ticket code for the inline QR, without opening the ticket dialog. */
    fun loadTicketToken(entry: CommunityEntry) {
        val community = mutable.value.selected ?: return
        if (entry.id !in mutable.value.registeredEventIds || entry.id in mutable.value.ticketTokens) return
        val generation = selectionGeneration
        viewModelScope.launch {
            try {
                val ticket = repository.ticket(community.id, entry)
                if (generation == selectionGeneration) mutable.update { it.copy(ticketTokens = it.ticketTokens + (entry.id to ticket.ticketToken)) }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* The "show ticket" button still loads it and reports a failure. */ }
        }
    }

    fun openEventEditor(entry: CommunityEntry? = null) {
        val initial = entry?.data ?: CommunityEntryDto()
        mutable.update { it.copy(error = null, eventEditor = EventEditorState(entry?.id, initial, initial.withSuggestedEnd())) }
    }

    fun closeEventEditor() {
        if (!mutable.value.saving) mutable.update { it.copy(eventEditor = null, error = null) }
    }

    fun updateEventDraft(draft: CommunityEntryDto) {
        mutable.update { state ->
            val editor = state.eventEditor ?: return@update state
            state.copy(eventEditor = editor.copy(draft = draft, fieldErrors = if (editor.showErrors)
                validateEventFields(draft, editor.initial.takeIf { editor.entryId != null }, eventNow(), state.needsSticker(editor, draft.status)) else emptyMap()))
        }
    }

    fun setEventImage(image: ByteArray?) {
        mutable.update { it.copy(eventEditor = it.eventEditor?.copy(image = image)) }
    }

    fun submitEventEditor(status: String) {
        val editor = mutable.value.eventEditor ?: return
        if (mutable.value.saving) return
        val draft = editor.draft.copy(title = editor.draft.title.trim(), description = editor.draft.description.trim(),
            location = editor.draft.location.trim(), kind = "event", status = status)
        val errors = validateEventFields(draft, editor.initial.takeIf { editor.entryId != null }, eventNow(), mutable.value.needsSticker(editor, status))
        mutable.update { it.copy(eventEditor = editor.copy(draft = draft, showErrors = errors.isNotEmpty(), fieldErrors = errors)) }
        if (errors.isEmpty()) save(editor.entryId, draft, editor.image) { closeEventEditor() }
    }

    fun save(entryId: String?, entry: CommunityEntryDto, image: ByteArray?, onSaved: () -> Unit) = change(onSaved) { community ->
        val url = image?.let { uploadCommunityImage(it) } ?: entry.imageUrl
        repository.saveEntry(community.id, entryId, entry.copy(imageUrl = url))
    }
    fun cancel(entryId: String, onSaved: () -> Unit) = change(onSaved) { community ->
        val kind = mutable.value.entries.firstOrNull { it.id == entryId }?.data?.kind ?: "event"
        repository.cancelEntry(community.id, entryId, kind)
    }
    fun updateProfile(data: CommunityDto, logo: ByteArray?, cover: ByteArray?, onSaved: () -> Unit) = change(onSaved) { community ->
        val updated = data.copy(
            logoUrl = logo?.let { uploadCommunityImage(it) } ?: data.logoUrl,
            coverUrl = cover?.let { uploadCommunityImage(it) } ?: data.coverUrl
        )
        repository.saveCommunity(community.id, updated)
        mutable.update { state -> state.copy(selected = Community(community.id, updated), communities = state.communities.map { if (it.id == community.id) Community(it.id, updated) else it }) }
    }

    /** Follows or unfollows [target] (the Discover shelf), or the open community when it is null. */
    fun toggleFollow(target: Community? = null) {
        val snapshot = mutable.value
        val community = target ?: snapshot.selected ?: return
        if (snapshot.followLoading) return
        // Off the open page the current state comes from the followed list, so it must be loaded first.
        if (snapshot.selected?.id != community.id && !snapshot.followingLoaded) return
        val next = if (snapshot.selected?.id == community.id) !snapshot.isFollowing
        else community.id !in snapshot.followedCommunityIds
        val tracking = analytics.click(if (next) Interaction.COMMUNITY_FOLLOW else Interaction.COMMUNITY_UNFOLLOW, AnalyticsTarget.COMMUNITIES)
        val uid = repository.currentUserId
        viewModelScope.launch {
            mutable.update { it.copy(followLoading = true, error = null) }
            try {
                repository.setFollowing(community.id, next)
                analytics.result(tracking, InteractionStatus.SUCCESS)
                if (repository.currentUserId == uid) {
                    mutable.update { state -> state.copy(
                        isFollowing = if (state.selected?.id == community.id) next else state.isFollowing,
                        followLoading = false,
                        followedCommunityIds = if (next) state.followedCommunityIds + community.id else state.followedCommunityIds - community.id,
                    ) }
                    refreshFollowing(force = true)
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                analytics.result(tracking, InteractionStatus.ERROR)
                if (repository.currentUserId == uid) {
                    mutable.update { it.copy(followLoading = false, error = "Takip tercihi kaydedilemedi. Tekrar deneyin.") }
                }
            }
        }
    }

    fun toggleRegistration(entry: CommunityEntry) {
        val community = mutable.value.selected ?: return
        if (entry.id in mutable.value.registrationLoadingIds) return
        val next = entry.id !in mutable.value.registeredEventIds
        val studentV2 = AppEnvironment.firebaseBackend == FirebaseBackend.V2 && !mutable.value.canManage
        val tracking = if (studentV2) analytics.click(if (next) Interaction.EVENT_REGISTER else Interaction.EVENT_UNREGISTER) else null
        val requestGeneration = selectionGeneration
        val userId = repository.currentUserId
        mutable.update {
                it.copy(
                    registrationLoadingIds = it.registrationLoadingIds + entry.id,
                    cancellingRegistrationIds = if (next) it.cancellingRegistrationIds else it.cancellingRegistrationIds + entry.id,
                    error = null
                )
            }
        viewModelScope.launch {
            try {
                repository.setRegistration(community.id, entry, next)
                analytics.result(tracking, InteractionStatus.SUCCESS)
                if (requestGeneration != selectionGeneration || userId != repository.currentUserId) return@launch
                mutable.update {
                    if (studentV2) it.withStudentRegistration(entry.id, next, showFeedback = visibleStudentEventId == entry.id) else it.copy(
                        registeredEventIds = if (next) it.registeredEventIds + entry.id else it.registeredEventIds - entry.id,
                        registrationLoadingIds = it.registrationLoadingIds - entry.id,
                        cancellingRegistrationIds = it.cancellingRegistrationIds - entry.id
                    )
                }
                if (next) {
                    if (!studentV2) showTicket(entry)
                } else {
                    closeTicket()
                    mutable.update { it.copy(ticketTokens = it.ticketTokens - entry.id) }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                analytics.result(tracking, InteractionStatus.ERROR)
                if (requestGeneration != selectionGeneration || userId != repository.currentUserId) return@launch
                mutable.update { it.copy(registrationLoadingIds = it.registrationLoadingIds - entry.id, cancellingRegistrationIds = it.cancellingRegistrationIds - entry.id, error = e.message) }
            }
        }
    }

    fun createCouponCode(entry: CommunityEntry) {
        val community = mutable.value.selected ?: return
        if (mutable.value.codeGenerating) return
        val tracking = if (AppEnvironment.firebaseBackend == FirebaseBackend.V2 && !mutable.value.canManage)
            analytics.click(Interaction.COUPON_ISSUE) else null
        val generation = selectionGeneration
        val uid = repository.currentUserId
        couponIssueJob?.cancel()
        couponCountdownJob?.cancel()
        mutable.update {
            it.copy(
                codeGenerating = true,
                generatedCouponCode = null,
                generatedCouponEntryId = entry.id,
                couponCodeMessage = null,
                couponCodeSeconds = 0,
                couponCodeExpiresAt = null
            )
        }
        couponIssueJob = viewModelScope.launch {
            try {
                val result = if (AppEnvironment.firebaseBackend == FirebaseBackend.V2) {
                    repository.issueCouponCode(entry)
                } else {
                    CommunityCouponIssue("issued", repository.createCouponCode(community.id, entry))
                }
                analytics.result(tracking, if (result.outcome in setOf("issued", "already_issued")) InteractionStatus.SUCCESS else InteractionStatus.ERROR)
                if (generation != selectionGeneration || uid != repository.currentUserId) return@launch
                mutable.update {
                    it.copy(
                        codeGenerating = false,
                        generatedCouponCode = result.code,
                        couponCodeExpiresAt = result.expiresAt,
                        couponCodeSeconds = couponSecondsRemaining(result.expiresAt),
                        couponCodeMessage = couponOutcomeMessage(result.outcome)
                    )
                }
                if (result.expiresAt != null) {
                    couponCountdownJob = viewModelScope.launch {
                        while (generation == selectionGeneration && uid == repository.currentUserId) {
                            val remaining = couponSecondsRemaining(result.expiresAt)
                            mutable.update {
                                it.copy(
                                    couponCodeSeconds = remaining,
                                    generatedCouponCode = if (remaining == 0) null else result.code,
                                    couponCodeMessage = if (remaining == 0) {
                                        UiText.StringResourceId(Res.string.community_coupon_expired)
                                    } else null
                                )
                            }
                            if (remaining == 0) break
                            delay(1000)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                analytics.result(tracking, InteractionStatus.ERROR)
                if (generation == selectionGeneration && uid == repository.currentUserId) {
                    mutable.update {
                        it.copy(
                            codeGenerating = false,
                            couponCodeMessage = UiText.StringResourceId(Res.string.community_coupon_code_error)
                        )
                    }
                }
            }
        }
    }

    private fun startRegistrationUpdates(communityId: String) {
        registrationJob?.cancel()
        registrationJob = viewModelScope.launch {
            launch {
                try {
                    admission.followers(communityId).collect { count -> mutable.update { it.copy(followerCount = count) } }
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { reportError("Takipçi sayısı güncellenemiyor. Tekrar deneyin.") }
            }
            val today = kotlinx.datetime.Clock.System.now()
                .toLocalDateTime(kotlinx.datetime.TimeZone.of("Europe/Istanbul"))
                .date.toString()
            val publishedEvents = mutable.value.entries
                .filter { it.data.kind == "event" && it.data.status == "published" }
            val upcoming = publishedEvents
                .filter { it.data.date >= today }
                .sortedBy { it.data.date }
                .take(3)
            val activeEvents = if (upcoming.size >= 3) upcoming else {
                val past = publishedEvents
                    .filter { it.data.date < today }
                    .sortedByDescending { it.data.date }
                    .take(3 - upcoming.size)
                upcoming + past
            }
            activeEvents.forEach { entry ->
                launch {
                    try {
                        admission.observe(communityId, entry.id).collect { snapshot ->
                            mutable.update { it.copy(registrationsByEntry = it.registrationsByEntry + (entry.id to snapshot.registrations),
                                attendanceByEntry = it.attendanceByEntry + (entry.id to snapshot.attendance)) }
                        }
                    } catch (e: CancellationException) { throw e }
                    catch (e: Exception) { reportError("Etkinlik girişleri güncellenemiyor. Tekrar deneyin.") }
                }
            }
        }
    }

    private fun change(onSaved: () -> Unit, action: suspend (Community) -> Unit) {
        val community = mutable.value.selected ?: return
        if (mutable.value.saving || !mutable.value.canEditEvents) return
        viewModelScope.launch {
            mutable.update { it.copy(saving = true, error = null) }
            try {
                action(community)
                mutable.update { it.copy(saving = false) }
                onSaved()
                select(mutable.value.selected ?: community)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                mutable.update { it.copy(saving = false, error = communityErrorMessage(e)) }
            }
        }
    }

    private suspend fun communityErrorMessage(error: Exception): String = communityErrorText(error)
}

/** Turns a community callable's error code into the Turkish message shown to the user. */
internal suspend fun communityErrorText(error: Exception): String {
    val detail = error.message.orEmpty().trim()
    val resource = communityServerMessages[detail] ?: when {
        "unauthorized" in detail.lowercase() || "permission denied" in detail.lowercase() -> Res.string.community_image_permission_error
        else -> Res.string.community_operation_error
    }
    return getString(resource)
}

/** Turkish copy for the error codes the community callables return. */
internal val communityServerMessages = mapOf(
    "COMMUNITY_COUPONS_LOAD_FAILED" to Res.string.community_coupon_load_error,
    "COMMUNITY_COUPON_PANEL_REQUIRED" to Res.string.community_coupon_panel_required,
    "TITLE_REQUIRED" to Res.string.community_error_title_required, "TITLE_INVALID" to Res.string.community_error_title_invalid,
    "DESCRIPTION_REQUIRED" to Res.string.community_error_description_required, "DESCRIPTION_INVALID" to Res.string.community_error_description_invalid,
    "LOCATION_REQUIRED" to Res.string.community_error_location_required, "LOCATION_INVALID" to Res.string.community_error_location_invalid,
    "EVENT_DATE_TIME_INVALID" to Res.string.community_error_event_date_time_invalid,
    "ENDDATE_REQUIRED" to Res.string.community_error_enddate_required, "ENDTIME_REQUIRED" to Res.string.community_error_endtime_required,
    "EVENT_START_IN_PAST" to Res.string.community_error_event_start_in_past,
    "EVENT_END_BEFORE_START" to Res.string.community_error_event_end_before_start,
    "EVENT_DURATION_TOO_LONG" to Res.string.community_error_event_duration_too_long,
    "EVENT_CATEGORY_INVALID" to Res.string.community_error_event_category_invalid,
    "RUN_CARD_NOT_ENABLED" to Res.string.run_card_error_closed, "RUN_STICKER_INVALID" to Res.string.run_sticker_row_hint,
    "CAPACITY_INVALID" to Res.string.community_error_capacity_invalid,
    "EVENT_NOT_EDITABLE" to Res.string.community_error_event_not_editable,
    "EVENT_ALREADY_PUBLISHED" to Res.string.community_error_event_already_published,
    "EVENT_NOT_FOUND" to Res.string.community_error_event_not_found,
    "IMAGE_URL_INVALID" to Res.string.community_error_image_url_invalid,
    "COMMUNITY_IMAGE_INVALID" to Res.string.community_error_community_image_invalid,
    "COMMUNITY_IMAGE_TYPE_INVALID" to Res.string.community_error_community_image_type_invalid,
    "COMMUNITY_IMAGE_SIZE_INVALID" to Res.string.community_error_community_image_size_invalid,
    "COMMUNITY_IMAGE_CONTENT_INVALID" to Res.string.community_error_community_image_content_invalid,
    "COMMUNITY_MANAGER_REQUIRED" to Res.string.community_error_community_manager_required,
    "INSTAGRAM_INVALID" to Res.string.community_profile_instagram_invalid,
    "DESCRIPTION_TOO_LONG" to Res.string.community_profile_description_too_long,
    "PROFILE_IMAGE_INVALID" to Res.string.community_error_profile_image_invalid,
    "COMMUNITY_MEMBERSHIP_NOT_FOUND" to Res.string.community_error_community_membership_not_found,
    "ACCOUNT_NOT_ACTIVE" to Res.string.community_error_account_not_active,
    "ROLE_NOT_ALLOWED" to Res.string.community_error_role_not_allowed,
    "COMMUNITY_MEMBERSHIP_REQUIRED" to Res.string.community_error_community_membership_required,
    "COMMUNITY_NOT_ACTIVE" to Res.string.community_error_community_not_active,
    "CHECKIN_NOT_OPEN" to Res.string.event_error_checkin_not_open,
    "CHECKIN_CLOSED" to Res.string.event_error_checkin_closed,
    "SELF_CHECKIN_NOT_ALLOWED" to Res.string.event_error_self_checkin,
    "CHECKIN_UNDO_EXPIRED" to Res.string.event_error_undo_expired,
    "REGISTRATION_NOT_FOUND" to Res.string.event_error_registration_not_found,
    "TICKET_REQUIRED" to Res.string.event_error_registration_not_found,
    "EVENT_NOT_OPEN" to Res.string.event_error_event_not_open,
    "EVENT_ENDED" to Res.string.event_error_event_ended,
    "EVENT_HAS_SEATS" to Res.string.event_error_has_seats,
    "ALREADY_REGISTERED" to Res.string.event_error_already_registered,
    "WAITLIST_FULL" to Res.string.event_error_waitlist_full,
    "EVENT_MESSAGE_LIMIT" to Res.string.event_error_message_limit,
    "RATE_LIMIT_EXCEEDED" to Res.string.event_error_rate_limited,
    "STAFF_INVITE_INVALID" to Res.string.staff_error_invite_invalid,
    "ALREADY_MEMBER" to Res.string.staff_error_already_member,
    "STAFF_LIMIT_REACHED" to Res.string.staff_error_limit,
    "STAFF_NOT_FOUND" to Res.string.staff_error_not_found,
)

/**
 * Production and staging test community visibility policy (AGENTS.md #14):
 * - Unlisted communities (`listed == false`) are NEVER shown to ordinary students/users.
 * - Only assigned managers/staff/admins whose `access.communityIds` contains the community ID can see and test it.
 * - Blocked communities are hidden unless the user manages that community.
 */
internal fun filterVisibleCommunities(
    communities: List<Community>,
    access: CommunityAccessDto,
    blockedCommunityIds: Set<String> = emptySet()
): List<Community> = communities
    .filter { c -> c.data.listed || c.id in access.communityIds }
    .filterNot { c -> c.id in blockedCommunityIds && c.id !in access.communityIds }

