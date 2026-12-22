package com.good4.community

import com.good4.core.presentation.components.Good4LoadingState

import good4.composeapp.generated.resources.*
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource


import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.good4.campuscloset.ClosetCard
import com.good4.campuscloset.ClosetSectionHeading
import com.good4.campuscloset.TiltedIcon
import com.good4.core.presentation.*
import com.good4.core.presentation.components.StandardButtonHeight
import com.good4.core.presentation.components.StandardButtonLoadingIndicatorSize
import com.good4.core.presentation.components.Good4ConfirmDialog
import com.good4.core.presentation.components.Good4NestedScaffold
import com.good4.core.presentation.components.Good4TopBar
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.scale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.good4.core.domain.Result
import com.good4.quiz.data.QuizRepository
import com.good4.quiz.domain.QuizSummary
import kotlinx.coroutines.launch
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime

private fun CommunityEntry.isEvent() = data.kind == "event"

/**
 * The community manager area: an overview, one page per event and a full-screen event form.
 * The pages are local state so the student-facing community screens stay untouched.
 */
@Composable
internal fun CommunityManagerFlow(
    state: CommunityState,
    community: Community,
    viewModel: CommunityViewModel,
    onExit: () -> Unit,
    onPreviewStudent: () -> Unit,
    onNavigateToQuizHost: (sessionId: String) -> Unit = {}
) {
    var openEventId by rememberSaveable(community.id) { mutableStateOf<String?>(null) }
    val editor = state.eventEditor
    var tab by rememberSaveable(community.id) { mutableStateOf(EventsTab.UPCOMING) }
    val uriHandler = LocalUriHandler.current
    var now by remember { mutableStateOf(eventNow()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(60_000)
            now = eventNow()
        }
    }
    var editingProfile by rememberSaveable(community.id) { mutableStateOf(false) }
    // The profile form handles its own back gesture.
    if (editor == null && !editingProfile) CommunityBackHandler {
        if (openEventId != null) { openEventId = null; viewModel.clearAdmissionMessage() } else onExit()
    }
    val openEvent = state.entries.firstOrNull { it.id == openEventId }
    val target = editor
    when {
        editingProfile && editor == null -> ManagerProfileEditor(
            community = community,
            saving = state.saving,
            error = state.error,
            onClose = { if (!state.saving) { editingProfile = false; viewModel.clearError() } },
            onSave = { data, logo, cover -> viewModel.updateProfile(data, logo, cover) { editingProfile = false } },
        )
        target != null -> ManagerEventEditor(
            target = target,
            saving = state.saving,
            error = state.error,
            stickersEnabled = community.data.runCardEnabled,
            onClose = viewModel::closeEventEditor,
            onDraftChange = viewModel::updateEventDraft,
            onImageChange = viewModel::setEventImage,
            onSubmit = { status ->
                viewModel.submitEventEditor(status)
                if (viewModel.state.value.eventEditor?.fieldErrors.isNullOrEmpty() && target.entryId == null)
                    tab = if (status == "draft") EventsTab.DRAFT else EventsTab.UPCOMING
            }
        )
        openEvent != null && openEvent.data.status != "draft" -> ManagerEventGate(
            entry = openEvent,
            community = community,
            now = now,
            state = state,
            viewModel = viewModel,
            onBack = { openEventId = null; viewModel.clearAdmissionMessage(); viewModel.clearGate() },
            onPreviewStudent = onPreviewStudent,
        )
        openEvent != null -> ManagerEventPage(
            entry = openEvent,
            now = now,
            state = state,
            onBack = { openEventId = null; viewModel.clearAdmissionMessage() },
            onEdit = { viewModel.openEventEditor(openEvent) },
            onPublish = { viewModel.save(openEvent.id, openEvent.data.copy(status = "published"), null) {} },
            onCancelEvent = { viewModel.cancel(openEvent.id) {} },
            onScanned = { viewModel.admit(openEvent, scanned = it) },
            onError = viewModel::reportError,
            onDismissMessage = viewModel::clearAdmissionMessage
        )
        else -> {
            val events = state.entries.filter { it.isEvent() }
            val currentMonth = now.date.toString().take(7)
            CommunityEventsPage(
                community = community,
                followerCount = state.followerCount,
                monthlyArrivals = events.filter { it.data.date.startsWith(currentMonth) }.sumOf { state.attendanceByEntry[it.id]?.size ?: 0 },
                now = now,
                events = events,
                counts = events.associate { it.id to EventCounts(state.registrationsByEntry[it.id]?.size ?: 0, state.attendanceByEntry[it.id]?.size ?: 0) },
                tab = tab,
                canLoadMore = state.entriesCursor != null,
                onTab = { tab = it },
                onBack = onExit,
                onPreviewStudent = onPreviewStudent,
                onOpenEvent = { entry ->
                    viewModel.clearAdmissionMessage()
                    // A draft has no guests yet, so it opens straight into the form.
                    if (entry.data.status == "draft" && state.canEditEvents) viewModel.openEventEditor(entry) else openEventId = entry.id
                },
                onCreateEvent = if (state.canEditEvents) ({ viewModel.openEventEditor() }) else null,
                // Door helpers work events only; the profile is the manager's.
                onEditProfile = if (state.canEditEvents) ({ viewModel.clearError(); editingProfile = true }) else null,
                onLoadMore = viewModel::loadMoreEntries,
                loading = state.loading,
                error = state.error,
                onRetry = { viewModel.select(community) },
                onOpenWebPanel = { uriHandler.openUri(config.ReleaseFeatures.COMMUNITY_PANEL_URL) },
                // Starting a live quiz is a manager's job; door helpers only see the events.
                quizSection = if (state.canEditEvents) ({ ManagerQuizSection(community.id, onNavigateToQuizHost) }) else null,
            )
        }
    }
}

// ---------------------------------------------------------------- Profile

/** The community's description, Instagram, logo and cover; new images upload only when the manager saves. */
@Composable
private fun ManagerProfileEditor(
    community: Community,
    saving: Boolean,
    error: String?,
    onClose: () -> Unit,
    onSave: (CommunityDto, logo: ByteArray?, cover: ByteArray?) -> Unit,
) {
    var description by rememberSaveable(community.id) { mutableStateOf(community.data.description) }
    var instagram by rememberSaveable(community.id) { mutableStateOf(community.data.instagram.let { if (it.isBlank()) "" else "@$it" }) }
    var logo by remember(community.id) { mutableStateOf<ByteArray?>(null) }
    var cover by remember(community.id) { mutableStateOf<ByteArray?>(null) }
    var pickerError by remember(community.id) { mutableStateOf<String?>(null) }
    var pickingLogo by remember { mutableStateOf(false) }
    val picker = rememberCoverImagePicker(
        onPicked = { bytes -> if (pickingLogo) logo = bytes else cover = bytes; pickerError = null },
        onError = { pickerError = it },
    )
    val handle = InstagramHandle.normalize(instagram)
    CommunityBackHandler(onClose)
    CommunityProfileEditorPage(
        community = community,
        coverModel = cover,
        logoModel = logo ?: community.data.logoUrl.ifBlank { null },
        description = description,
        instagram = instagram,
        instagramError = if (handle == null) stringResource(Res.string.community_profile_instagram_invalid) else null,
        saving = saving || picker.preparing,
        canSave = handle != null,
        message = pickerError ?: error,
        onPickCover = { pickingLogo = false; picker.open() },
        onPickLogo = { pickingLogo = true; picker.open() },
        onDescription = { description = it.take(PROFILE_DESCRIPTION_MAX) },
        onInstagram = { instagram = it },
        onClose = onClose,
        onSave = {
            val normalized = InstagramHandle.normalize(instagram) ?: return@CommunityProfileEditorPage
            onSave(community.data.copy(description = description.trim(), instagram = normalized), logo, cover)
        },
    )
}

/** Matches the server's limit in updateCommunityProfile. */
private const val PROFILE_DESCRIPTION_MAX = 2000

// ---------------------------------------------------------------- Event page

@Composable
internal fun ManagerEventPage(
    entry: CommunityEntry,
    now: kotlinx.datetime.LocalDateTime,
    state: CommunityState,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onPublish: () -> Unit,
    onCancelEvent: () -> Unit,
    onScanned: (String) -> Unit,
    onError: (String) -> Unit,
    onDismissMessage: () -> Unit
) {
    val data = entry.data
    val registrations = state.registrationsByEntry[entry.id].orEmpty()
    val arrivals = state.attendanceByEntry[entry.id].orEmpty().associateBy { it.userId }
    val ended = data.hasEnded(now)
    val admissionOpen = data.status == "published" && !ended
    var menuOpen by remember { mutableStateOf(false) }
    var confirmCancel by remember { mutableStateOf(false) }
    var viewingPoster by remember { mutableStateOf(false) }
    var search by rememberSaveable(entry.id) { mutableStateOf("") }
    var arrivedOnly by rememberSaveable(entry.id) { mutableStateOf(false) }
    val shownPeople = registrations.filter {
        (!arrivedOnly || it.userId in arrivals) && it.displayName.contains(search.trim(), ignoreCase = true)
    }

    Good4NestedScaffold(
        topBar = {
            Good4TopBar(
                title = stringResource(Res.string.community_etkinlik),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.campus_closet_back)) } },
                actions = {
                    if (data.status != "cancelled") {
                        Box {
                            RoundIconAction(Icons.Outlined.MoreVert, stringResource(Res.string.community_diger_islemler)) { menuOpen = true }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, containerColor = SurfaceDefault) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.edit)) },
                                    leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                                    onClick = { menuOpen = false; onEdit() }
                                )
                                if (!ended) DropdownMenuItem(
                                    text = { Text(if (data.status == "draft") stringResource(Res.string.community_taslagi_kaldir) else stringResource(Res.string.community_etkinligi_iptal_et), color = ErrorRed) },
                                    leadingIcon = { Icon(Icons.Outlined.EventBusy, null, tint = ErrorRed) },
                                    onClick = { menuOpen = false; confirmCancel = true }
                                )
                            }
                        }
                    }
                }
            )
        },
        bottomBar = {
            when {
                data.status == "draft" -> StickyActionBar {
                    Text(stringResource(Res.string.community_taslaklar_ogrencilere_gorunmez), color = TextSecondary, fontSize = 12.sp)
                    Button(
                        onClick = onPublish, enabled = !state.saving,
                        modifier = Modifier.fillMaxWidth().height(StandardButtonHeight), shape = RoundedCornerShape(16.dp)
                    ) { Text(if (state.saving) stringResource(Res.string.community_yayinlaniyor) else stringResource(Res.string.community_yayinla), fontWeight = FontWeight.SemiBold) }
                }
                admissionOpen -> StickyActionBar {
                    EventScannerButton(
                        enabled = !state.admissionBusy,
                        onScanned = onScanned,
                        onError = onError,
                        modifier = Modifier.fillMaxWidth().height(StandardButtonHeight)
                    )
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().background(AppBackground).padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "info") {
                ClosetCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
                        if (data.imageUrl.isNotBlank()) {
                            AsyncImage(
                                model = data.imageUrl, contentDescription = stringResource(Res.string.community_kapak_gorseli), contentScale = ContentScale.Crop,
                                modifier = Modifier.width(96.dp).aspectRatio(CoverImageSpec.ASPECT_RATIO)
                                    .clip(RoundedCornerShape(12.dp)).background(SurfaceMuted).clickable { viewingPoster = true }
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            EventStatusChip(data, now)
                            Text(data.title, fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                        }
                    }
                    InfoLine(Icons.Outlined.CalendarMonth, formatEventSchedule(data))
                    if (data.location.isNotBlank()) InfoLine(Icons.Outlined.LocationOn, data.location)
                    InfoLine(Icons.Outlined.Sell, EventCategory.labelFor(data.categoryId))
                    if (data.description.isNotBlank()) {
                        HorizontalDivider(color = BorderMuted.copy(alpha = 0.35f))
                        CollapsibleDescription(data.description, key = entry.id)
                    }
                }
            }
            if (data.status != "draft") {
                item(key = "counts") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile(
                            stringResource(Res.string.community_kayit), if (data.capacity > 0) "${registrations.size}/${data.capacity}" else registrations.size.toString(),
                            Icons.Outlined.ConfirmationNumber, PrimaryGreen, Modifier.weight(1f)
                        )
                        StatTile(stringResource(Res.string.community_giris_yapti), arrivals.size.toString(), Icons.Outlined.HowToReg, CommunityAttendanceAccent, Modifier.weight(1f))
                    }
                }
            }
            state.admissionMessage?.let { message ->
                item(key = "message") { NoticeCard(message, MaterialTheme.colorScheme.primary, actionLabel = "Tamam", onAction = onDismissMessage) }
            }
            state.error?.let { error ->
                item(key = "error") { NoticeCard(error, ErrorRed, actionLabel = "Tamam", onAction = onDismissMessage) }
            }
            if (data.status != "draft") {
                item(key = "people-heading") {
                    ClosetSectionHeading(
                        stringResource(Res.string.community_katilimcilar), Icons.Outlined.Groups,
                        if (admissionOpen) stringResource(Res.string.community_girisler_yalnizca_ogrencinin_qr_bileti_okutularak_onaylanir)
                        else stringResource(Res.string.community_registered_students, registrations.size)
                    )
                }
                if (registrations.size > 5) item(key = "search") {
                    OutlinedTextField(
                        value = search, onValueChange = { search = it }, modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(stringResource(Res.string.community_ogrenci_ara), color = TextSecondary) },
                        leadingIcon = { Icon(Icons.Outlined.Search, null, tint = TextSecondary) },
                        singleLine = true, shape = RoundedCornerShape(18.dp), colors = managerFieldColors()
                    )
                }
                if (registrations.isNotEmpty()) item(key = "people-filter") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallToggle(stringResource(Res.string.community_people_all, registrations.size), !arrivedOnly) { arrivedOnly = false }
                        SmallToggle(stringResource(Res.string.community_people_arrived, arrivals.size), arrivedOnly) { arrivedOnly = true }
                    }
                }
                item(key = "people") {
                    ClosetCard {
                        if (shownPeople.isEmpty()) {
                            Text(
                                when {
                                    search.isNotBlank() -> stringResource(Res.string.community_aramana_uygun_ogrenci_yok)
                                    arrivedOnly -> stringResource(Res.string.community_henuz_giris_yapan_yok)
                                    else -> stringResource(Res.string.community_henuz_kayitli_ogrenci_yok)
                                },
                                fontSize = 13.sp, color = TextSecondary
                            )
                        }
                        shownPeople.forEachIndexed { index, person ->
                            if (index > 0) HorizontalDivider(color = BorderMuted.copy(alpha = 0.3f))
                            ParticipantRow(person, arrivals[person.userId])
                        }
                    }
                }
            }
        }
    }

    if (viewingPoster && data.imageUrl.isNotBlank()) PosterViewer(data.imageUrl) { viewingPoster = false }
    if (confirmCancel) {
        Good4ConfirmDialog(
            title = if (data.status == "draft") stringResource(Res.string.community_taslagi_kaldir) else stringResource(Res.string.community_etkinligi_iptal_et),
            message = if (data.status == "draft") stringResource(Res.string.community_taslak_yayinlanmadan_gecmis_e_tasinir)
            else stringResource(Res.string.community_cancel_registered_message, registrations.size),
            confirmLabel = if (data.status == "draft") stringResource(Res.string.community_kaldir) else stringResource(Res.string.community_iptal_et),
            dismissLabel = stringResource(Res.string.campus_closet_cancel),
            icon = Icons.Outlined.EventBusy,
            enabled = !state.saving,
            onConfirm = { confirmCancel = false; onCancelEvent() },
            onDismiss = { confirmCancel = false }
        )
    }
}

@Composable
private fun ParticipantRow(person: CommunityEventRegistrationDto, arrival: EventAttendanceDto?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val name = person.displayName.ifBlank { stringResource(Res.string.community_good4_ogrencisi) }
        Surface(Modifier.size(38.dp), shape = CircleShape, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    name.split(Regex("\\s+")).filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() },
                    color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp
                )
            }
        }
        Text(name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (arrival != null) {
            val time = Instant.fromEpochSeconds(arrival.checkedInAt).toLocalDateTime(EventTimeZone)
            val color = MaterialTheme.colorScheme.primary
            Surface(shape = RoundedCornerShape(8.dp), color = color.copy(alpha = 0.14f), border = BorderStroke(1.dp, color.copy(alpha = 0.5f))) {
                Text(
                    "Geldi · ${time.hour.toString().padStart(2, '0')}:${time.minute.toString().padStart(2, '0')}",
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp), color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold
                )
            }
        } else {
            Text(stringResource(Res.string.community_bekleniyor), fontSize = 12.sp, color = TextSecondary)
        }
    }
}

// ---------------------------------------------------------------- Event form

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManagerEventEditor(
    target: EventEditorState,
    saving: Boolean,
    error: String?,
    onClose: () -> Unit,
    onDraftChange: (CommunityEntryDto) -> Unit,
    onImageChange: (ByteArray?) -> Unit,
    onSubmit: (String) -> Unit,
    stickersEnabled: Boolean = false
) {
    var pickingSticker by remember(target.entryId) { mutableStateOf(false) }
    val isNew = target.entryId == null
    val canDraft = isNew || target.initial.status == "draft"
    val startingDraft = remember(target.entryId) { target.initial.withSuggestedEnd() }
    val draft = target.draft
    val image = target.image
    var pickerError by remember(target.entryId) { mutableStateOf<String?>(null) }
    var customEnd by remember(target.entryId) { mutableStateOf(startingDraft.matchingDuration() == EventDuration.CUSTOM) }
    var previewing by remember { mutableStateOf(false) }
    val coverPicker = rememberCoverImagePicker(
        onPicked = { onImageChange(it); pickerError = null },
        onError = { pickerError = it }
    )
    var confirmDiscard by remember { mutableStateOf(false) }
    var dateTarget by remember { mutableStateOf<ScheduleField?>(null) }
    var timeTarget by remember { mutableStateOf<ScheduleField?>(null) }
    val dirty = target.dirty
    val fieldErrors = target.fieldErrors.mapValues { (_, message) -> message.asString() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)
    // The form sits above the home tab bar, so only the part of the keyboard that rises past it is padded.
    var spaceBelow by remember { mutableIntStateOf(0) }
    val keyboardPadding = with(density) { (imeBottom - spaceBelow).coerceAtLeast(0).toDp() }
    val dismissKeyboard = { focusManager.clearFocus(); keyboard?.hide(); Unit }
    val close = { if (dirty && !saving) confirmDiscard = true else onClose() }
    fun submit(status: String) {
        dismissKeyboard()
        onSubmit(status)
    }
    LaunchedEffect(fieldErrors) {
        if (fieldErrors.keys.firstOrNull() == EventField.END) customEnd = true
    }
    CommunityBackHandler { if (pickingSticker) pickingSticker = false else if (!saving) close() }
    var confirmPublish by remember { mutableStateOf(false) }
    val message = when {
        error != null -> error
        pickerError != null -> pickerError
        fieldErrors.size == 1 -> fieldErrors.entries.first().let { (field, text) -> stringResource(Res.string.community_field_error, field.label, text) }
        fieldErrors.isNotEmpty() -> stringResource(Res.string.community_check_fields, fieldErrors.size)
        else -> null
    }

    Box(Modifier.fillMaxSize().onGloballyPositioned { coordinates ->
        val rootHeight = coordinates.findRootCoordinates().size.height
        spaceBelow = (rootHeight - (coordinates.positionInRoot().y + coordinates.size.height)).toInt().coerceAtLeast(0)
    }) {
        EventEditorPage(
            isNew = isNew,
            draft = draft,
            cover = image,
            fieldErrors = fieldErrors,
            saving = saving,
            canDraft = canDraft,
            customEnd = customEnd,
            onCustomEnd = { customEnd = it },
            onDraftChange = onDraftChange,
            onPickCover = coverPicker.open,
            onPickDate = { dismissKeyboard(); dateTarget = it },
            onPickTime = { dismissKeyboard(); timeTarget = it },
            onClose = { if (!saving) close() },
            onPreview = { dismissKeyboard(); previewing = true },
            onSaveDraft = { submit("draft") },
            // Publishing tells followers, so a new event or a draft asks once; an edit of a live event just saves.
            onPublish = { if (canDraft) { dismissKeyboard(); confirmPublish = true } else if (dirty) submit("published") },
            message = message,
            preparing = coverPicker.preparing,
            stickerRow = if (stickersEnabled) ({
                RunStickerRow(RunSticker.fromId(draft.runStickerId), enabled = !saving) { dismissKeyboard(); pickingSticker = true }
            }) else null,
            modifier = Modifier.padding(bottom = keyboardPadding),
        )
        // Inside the editor's Box so the sheets cover the form and the dimmed page catches taps.
        EventSchedulePickers(draft, dateTarget, timeTarget, eventNow().date, onChange = onDraftChange,
            onCloseDate = { dateTarget = null }, onCloseTime = { timeTarget = null })
        if (stickersEnabled) RunStickerPicker(
            pickingSticker, RunSticker.fromId(draft.runStickerId), draft.title, draft.date.takeIf { it.isNotBlank() }?.let(::stickerDate),
            onPick = { onDraftChange(draft.copy(runStickerId = it.id)); pickingSticker = false }, onDismiss = { pickingSticker = false },
        )
        GateConfirm(
            visible = confirmPublish, title = stringResource(Res.string.event_publish_confirm_title),
            message = stringResource(Res.string.event_publish_confirm_body), confirmLabel = stringResource(Res.string.event_publish_confirm),
            cancelLabel = stringResource(Res.string.event_manual_cancel), destructive = false,
            onConfirm = { confirmPublish = false; submit("published") }, onDismiss = { confirmPublish = false },
        )
        GateConfirm(
            visible = confirmDiscard, title = stringResource(Res.string.community_degisiklikler_kaydedilmedi),
            message = stringResource(Res.string.community_cikarsan_bu_formda_yaptigin_degisiklikler_kaybolacak),
            confirmLabel = stringResource(Res.string.community_cik), cancelLabel = stringResource(Res.string.campus_closet_cancel),
            destructive = true, onConfirm = { confirmDiscard = false; onClose() }, onDismiss = { confirmDiscard = false },
        )
    }
    if (previewing) {
        ModalBottomSheet(
            onDismissRequest = { previewing = false }, containerColor = AppBackground,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ClosetSectionHeading(stringResource(Res.string.community_ogrencilerin_gorecegi), Icons.Outlined.Visibility, stringResource(Res.string.community_topluluk_sayfasinda_etkinligin_boyle_gorunecek))
                EventPreviewCard(draft, image)
            }
        }
    }
}

@Composable
private fun EventPreviewCard(draft: CommunityEntryDto, image: ByteArray?) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = SurfaceDefault,
        border = BorderStroke(0.5.dp, BorderMuted.copy(alpha = 0.55f)),
        shadowElevation = 0.dp
    ) {
        Column {
            val cover: Any? = image ?: draft.imageUrl.takeIf { it.isNotBlank() }
            if (cover != null) {
                AsyncImage(
                    model = cover, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(CoverImageSpec.ASPECT_RATIO).background(SurfaceMuted)
                )
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (EventCategory.fromId(draft.categoryId) != null) {
                    Text(EventCategory.labelFor(draft.categoryId), color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Text(draft.title.ifBlank { stringResource(Res.string.community_etkinlik_basligi) }, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                    color = if (draft.title.isBlank()) TextSecondary else TextPrimary)
                if (draft.date.isNotBlank()) InfoLine(Icons.Outlined.CalendarMonth, formatEventSchedule(draft))
                if (draft.location.isNotBlank()) InfoLine(Icons.Outlined.LocationOn, draft.location)
                InfoLine(Icons.Outlined.Groups, if (draft.capacity > 0) stringResource(Res.string.community_capacity_people, draft.capacity) else stringResource(Res.string.community_kontenjan_sinirsiz))
                if (draft.description.isNotBlank()) Text(draft.description, fontSize = 14.sp, lineHeight = 20.sp, color = TextSecondary)
                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp)) {
                    Text(stringResource(Res.string.community_etkinlige_kayit_ol), modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                        color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Shared pieces

internal enum class ScheduleField { START, END }

private fun utcMillisOf(date: String): Long? = runCatching {
    LocalDate.parse(date).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
}.getOrNull()

@OptIn(ExperimentalMaterial3Api::class)
private object TodayOrLater : SelectableDates {
    override fun isSelectableDate(utcTimeMillis: Long): Boolean =
        utcTimeMillis >= (utcMillisOf(eventNow().date.toString()) ?: 0L)
    override fun isSelectableYear(year: Int): Boolean = year >= eventNow().year
}

/** Date and time pickers for an event's start or end; moving the start keeps the event's length. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SchedulePickerDialogs(
    draft: CommunityEntryDto,
    dateTarget: ScheduleField?,
    timeTarget: ScheduleField?,
    onChange: (CommunityEntryDto) -> Unit,
    onCloseDate: () -> Unit,
    onCloseTime: () -> Unit
) {
    dateTarget?.let { target ->
        val current = if (target == ScheduleField.END) draft.endDate else draft.date
        val pickerState = key(target) {
            rememberDatePickerState(initialSelectedDateMillis = utcMillisOf(current), selectableDates = TodayOrLater)
        }
        DatePickerDialog(onDismissRequest = onCloseDate, confirmButton = {
            TextButton(enabled = pickerState.selectedDateMillis != null, onClick = {
                pickerState.selectedDateMillis?.let {
                    val picked = Instant.fromEpochMilliseconds(it).toLocalDateTime(TimeZone.UTC).date.toString()
                    onChange(if (target == ScheduleField.END) draft.copy(endDate = picked) else draft.withStart(picked, draft.time))
                }
                onCloseDate()
            }) { Text(stringResource(Res.string.community_sec)) }
        }, dismissButton = { TextButton(onClick = onCloseDate) { Text(stringResource(Res.string.campus_closet_cancel)) } }) { DatePicker(state = pickerState) }
    }
    timeTarget?.let { target ->
        val current = if (target == ScheduleField.END) draft.endTime else draft.time
        val timeState = key(target) {
            rememberTimePickerState(
                initialHour = current.substringBefore(':').toIntOrNull() ?: if (target == ScheduleField.END) 16 else 14,
                initialMinute = current.substringAfter(':', "").toIntOrNull() ?: 0,
                is24Hour = true
            )
        }
        AlertDialog(
            onDismissRequest = onCloseTime,
            title = { Text(if (target == ScheduleField.END) stringResource(Res.string.community_bitis_saati) else stringResource(Res.string.community_baslangic_saati)) },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    val picked = "${timeState.hour.toString().padStart(2, '0')}:${timeState.minute.toString().padStart(2, '0')}"
                    onChange(if (target == ScheduleField.END) draft.copy(endTime = picked) else draft.withStart(draft.date, picked))
                    onCloseTime()
                }) { Text(stringResource(Res.string.community_sec)) }
            },
            dismissButton = { TextButton(onClick = onCloseTime) { Text(stringResource(Res.string.campus_closet_cancel)) } }
        )
    }
}

@Composable
private fun managerFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = BorderMuted.copy(alpha = 0.55f),
    focusedContainerColor = SurfaceDefault,
    unfocusedContainerColor = SurfaceDefault,
    disabledContainerColor = SurfaceMuted,
    cursorColor = MaterialTheme.colorScheme.primary
)


@Preview
@Composable
private fun ManagerEventEditorPreview() {
    val initial = CommunityEntryDto()
    ManagerEventEditor(
        target = EventEditorState(null, initial, initial),
        saving = false,
        error = null,
        onClose = {},
        onDraftChange = {},
        onImageChange = {},
        onSubmit = {}
    )
}

@Composable
private fun ManagerQuizSection(
    communityId: String,
    onNavigateToQuizHost: (sessionId: String) -> Unit,
    modifier: Modifier = Modifier,
    quizRepository: QuizRepository = org.koin.compose.koinInject()
) {
    val activeSessionFlow = remember(communityId) {
        quizRepository.observeActiveQuizSession(communityId)
    }
    val activeSession by activeSessionFlow.collectAsStateWithLifecycle(null)
    var readyQuizzes by remember(communityId) { mutableStateOf<List<QuizSummary>?>(null) }
    var isLoadingQuizzes by remember(communityId) { mutableStateOf(false) }
    var isStarting by remember(communityId) { mutableStateOf(false) }
    var errorMessage by remember(communityId) { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    LaunchedEffect(communityId, activeSession?.id) {
        if (activeSession == null) {
            isLoadingQuizzes = true
            when (val res = quizRepository.listQuizzes(communityId)) {
                is Result.Success -> {
                    readyQuizzes = res.data.filter { it.status == "ready" && it.questionCount > 0 }
                    isLoadingQuizzes = false
                }
                is Result.Error -> {
                    isLoadingQuizzes = false
                }
            }
        }
    }

    ClosetCard(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val session = activeSession
            if (session != null) {
                val infiniteTransition = rememberInfiniteTransition(label = "mgr_quiz_pulse")
                val pulseScale = infiniteTransition.animateFloat(
                    initialValue = 0.85f,
                    targetValue = 1.25f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 800),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "mgr_pulse_scale"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(ErrorRed.copy(alpha = 0.12f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .graphicsLayer {
                                    val s = pulseScale.value
                                    scaleX = s
                                    scaleY = s
                                }
                                .clip(CircleShape)
                                .background(ErrorRed)
                        )
                        Text(
                            text = stringResource(Res.string.quiz_live_badge),
                            color = ErrorRed,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }

                    Text(
                        text = stringResource(Res.string.quiz_manager_quizzes_title),
                        color = TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Text(
                    text = session.title.ifBlank { stringResource(Res.string.quiz_title) },
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = TextPrimary
                )

                Text(
                    text = stringResource(Res.string.quiz_manager_active_notice),
                    color = TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )

                Button(
                    onClick = { onNavigateToQuizHost(session.id) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(StandardButtonHeight),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryGreen,
                        contentColor = androidx.compose.ui.graphics.Color.White
                    )
                ) {
                    Icon(
                        Icons.Outlined.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(Res.string.quiz_manager_resume_button),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TiltedIcon(Icons.Outlined.Quiz, CommunityAccent, size = 32, iconSize = 18)
                        Text(
                            text = stringResource(Res.string.quiz_manager_quizzes_title),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                    }
                    TextButton(
                        onClick = { uriHandler.openUri(config.ReleaseFeatures.COMMUNITY_PANEL_URL) },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = stringResource(Res.string.quiz_manager_manage_web_button),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = PrimaryGreen
                        )
                    }
                }

                if (isLoadingQuizzes) {
                    Good4LoadingState(modifier = Modifier.fillMaxWidth().padding(12.dp))
                } else {
                    val quizzes = readyQuizzes
                    if (quizzes.isNullOrEmpty()) {
                        Text(
                            text = stringResource(Res.string.quiz_manager_no_ready_quizzes),
                            color = TextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                        OutlinedButton(
                            onClick = { uriHandler.openUri(config.ReleaseFeatures.COMMUNITY_PANEL_URL) },
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryGreen)
                        ) {
                            Icon(Icons.Outlined.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(Res.string.quiz_manager_create_web_button),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            quizzes.forEach { quiz ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    color = PistachioGreen.copy(alpha = 0.5f),
                                    border = BorderStroke(1.dp, PrimaryGreen.copy(alpha = 0.2f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = quiz.title,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = stringResource(Res.string.quiz_question_count_format, quiz.questionCount),
                                                fontSize = 12.sp,
                                                color = TextSecondary
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Button(
                                            onClick = {
                                                coroutineScope.launch {
                                                    isStarting = true
                                                    errorMessage = null
                                                    when (val res = quizRepository.startQuizSession(communityId, quiz.quizId)) {
                                                        is Result.Success -> {
                                                            isStarting = false
                                                            onNavigateToQuizHost(res.data)
                                                        }
                                                        is Result.Error -> {
                                                            isStarting = false
                                                            errorMessage = res.error.message
                                                        }
                                                    }
                                                }
                                            },
                                            enabled = !isStarting,
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = PrimaryGreen,
                                                contentColor = androidx.compose.ui.graphics.Color.White
                                            ),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                        ) {
                                            if (isStarting) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    strokeWidth = 2.dp,
                                                    color = androidx.compose.ui.graphics.Color.White
                                                )
                                            } else {
                                                Text(
                                                    text = stringResource(Res.string.quiz_manager_start_button),
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                errorMessage?.let { error ->
                    NoticeCard(
                        error,
                        ErrorRed,
                        actionLabel = stringResource(Res.string.campus_closet_retry),
                        onAction = { errorMessage = null }
                    )
                }
            }
        }
    }
}
