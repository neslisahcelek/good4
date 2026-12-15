package com.good4.community

import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.ui.text.style.TextOverflow
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.good4.core.presentation.GatePalette
import com.good4.core.presentation.Good4Theme
import good4.composeapp.generated.resources.*
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.painterResource

/**
 * Debug-only, clickable trial of the running club's stickers on one phone: the person plays the manager
 * and the student in turn, on the app's real event pages. Everything lives in memory; nothing is sent.
 * iOS: `-runStickerDemo on` (remembered until `-runStickerDemo off`).
 */
@Composable
fun RunStickerDemo(reduceMotion: () -> Boolean = { false }) = Good4Theme(darkTheme = isSystemInDarkTheme()) {
    ProvideGateType { RunStickerDemoContent(reduceMotion) }
}

private const val CLUB_ID = "demo-kosu"
private const val CLUB_NAME = "Akdeniz Üniversitesi Koşu Topluluğu"
private const val ME = "me"

private data class DemoEvent(
    val entry: CommunityEntry,
    val sticker: RunSticker,
    val registered: Boolean = false,
    val arrivals: List<EventAttendanceDto> = emptyList(),
)

private enum class ManagerStep { LIST, EDITOR, GATE }
private enum class StudentStep { CLUB, EVENT, CARD }

private val guests = listOf("Mert Kaya", "Zeynep Demir", "Bora Şahin", "Selin Çelik", "Deniz Arslan", "Arda Koç", "Elif Aydın", "Kaan Öztürk").mapIndexed { i, name ->
    CommunityEventRegistrationDto("guest$i", name, 1_700_000_000L + i * 60, "demo-token-$i")
}
private val meRegistration = CommunityEventRegistrationDto(ME, "Sen", 1_700_000_900L, "3f2b8c1e-9a4d-4e7b-8c21-5d6f7a8b9c01")

private fun nextRunDraft(): CommunityEntryDto {
    val today = eventNow().date
    var day = today
    while (day.dayOfWeek != DayOfWeek.WEDNESDAY && day.dayOfWeek != DayOfWeek.SATURDAY) day = day.plus(1, DateTimeUnit.DAY)
    val night = day.dayOfWeek == DayOfWeek.WEDNESDAY
    return CommunityEntryDto(
        title = "Run and Coffee", description = "Her seviyeye uygun. Birlikte koşuyoruz, sonunda kahve içiyoruz.",
        date = day.toString(), time = if (night) "19:00" else "12:00", endDate = day.toString(), endTime = if (night) "21:00" else "14:00",
        location = "Beach Park, dev ekran", categoryId = EventCategory.entries.firstOrNull { it.id == "sports-nature" }?.id ?: EventCategory.entries.first().id,
        status = "published",
    )
}

/** Four earlier runs, so the fifth one shows a badge without repeating every step. */
private fun pastRuns(): List<EarnedRun> {
    val today = eventNow().date
    return listOf(
        Triple(RunSticker.NIGHT, "Run and Coffee", 14), Triple(RunSticker.MORNING, "Morning Run", 11),
        Triple(RunSticker.RAIN, "Run and Coffee", 7), Triple(RunSticker.COAST, "Run and Volleyball", 4),
    ).map { (sticker, title, ago) -> EarnedRun("past-$ago", sticker, title, today.minus(ago, DateTimeUnit.DAY).toString()) }
}

@Composable
private fun RunStickerDemoContent(reduceMotion: () -> Boolean) {
    val club = remember { Community(CLUB_ID, CommunityDto(name = CLUB_NAME, university = "Akdeniz Üniversitesi")) }
    var events by remember { mutableStateOf(emptyList<DemoEvent>()) }
    var runs by remember { mutableStateOf(emptyList<EarnedRun>()) }
    var unseen by remember { mutableStateOf<EarnedRun?>(null) }
    var asManager by remember { mutableStateOf(true) }
    var managerStep by remember { mutableStateOf(ManagerStep.LIST) }
    var studentStep by remember { mutableStateOf(StudentStep.CLUB) }
    var openId by remember { mutableStateOf<String?>(null) }
    var story by remember { mutableStateOf<RunStory?>(null) }
    var menu by remember { mutableStateOf(false) }
    val open = events.firstOrNull { it.entry.id == openId }
    fun update(id: String, change: (DemoEvent) -> DemoEvent) { events = events.map { if (it.entry.id == id) change(it) else it } }

    Box(Modifier.fillMaxSize().background(GatePalette.background)) {
        Column(Modifier.fillMaxSize()) {
            RoleBar(asManager, studentHasNews = unseen != null, onManager = { asManager = true }, onStudent = { asManager = false }, onMenu = { menu = true })
            Box(Modifier.weight(1f).fillMaxWidth().consumeWindowInsets(WindowInsets.statusBars)) {
                if (asManager) when {
                    managerStep == ManagerStep.EDITOR -> DemoEditor(
                        onClose = { managerStep = ManagerStep.LIST },
                        onPublish = { draft, sticker ->
                            events = listOf(DemoEvent(CommunityEntry("run-${Clock.System.now().toEpochMilliseconds()}", draft), sticker)) + events
                            managerStep = ManagerStep.LIST
                        },
                    )
                    managerStep == ManagerStep.GATE && open != null -> DemoGate(
                        open, onBack = { managerStep = ManagerStep.LIST },
                        onArrive = { id ->
                            update(open.entry.id) { it.copy(arrivals = it.arrivals + EventAttendanceDto(id, "manager", Clock.System.now().epochSeconds, "qr")) }
                            if (id == ME) {
                                val run = EarnedRun(open.entry.id, open.sticker, open.entry.data.title, open.entry.data.date)
                                runs = runs + run
                                unseen = run
                            }
                        },
                        onUndo = { id ->
                            update(open.entry.id) { it.copy(arrivals = it.arrivals.filterNot { a -> a.userId == id }) }
                            if (id == ME) { runs = runs.filterNot { it.eventId == open.entry.id }; unseen = null }
                        },
                    )
                    else -> CommunityEventsPage(
                        community = club, followerCount = 214, monthlyArrivals = events.sumOf { it.arrivals.size }, now = eventNow(),
                        events = events.map { it.entry },
                        counts = events.associate { it.entry.id to EventCounts(guests.size + if (it.registered) 1 else 0, it.arrivals.size) },
                        tab = EventsTab.UPCOMING, canLoadMore = false, onTab = {}, onBack = null, onPreviewStudent = null,
                        onOpenEvent = { openId = it.id; managerStep = ManagerStep.GATE },
                        onCreateEvent = { managerStep = ManagerStep.EDITOR }, onLoadMore = {},
                    )
                } else when {
                    studentStep == StudentStep.CARD -> RunCardPage(
                        CLUB_NAME, runs, onBack = { studentStep = StudentStep.CLUB },
                        onShare = { story = it },
                    )
                    studentStep == StudentStep.EVENT && open != null -> DemoStudentEvent(
                        open, earned = runs.any { it.eventId == open.entry.id }, onBack = { studentStep = StudentStep.CLUB }, onRegister = { update(open.entry.id) { it.copy(registered = true) } },
                    )
                    else -> DemoClub(events, runs, onCard = { studentStep = StudentStep.CARD }, onOpen = { openId = it; studentStep = StudentStep.EVENT })
                }
            }
        }
        if (!asManager) unseen?.let { run ->
            StickerEarnedPage(
                run, runs.size, reduceMotion = reduceMotion,
                onStick = { unseen = null; studentStep = StudentStep.CARD },
                onShare = { story = it },
            )
        }
        story?.let { RunStoryPage(it, CLUB_NAME, painterResource(Res.drawable.run_club_demo_logo), onClose = { story = null }) }
        GateActionSheet(
            visible = menu, title = "Deneme seçenekleri",
            actions = listOf(
                SheetAction(Icons.Rounded.AddCircleOutline, "4 eski koşu ekle (5. koşu rozetini görmek için)") { runs = pastRuns() + runs.filterNot { it.eventId.startsWith("past-") } },
                SheetAction(Icons.Rounded.Refresh, "Baştan başla", destructive = true) {
                    events = emptyList(); runs = emptyList(); unseen = null; openId = null
                    asManager = true; managerStep = ManagerStep.LIST; studentStep = StudentStep.CLUB
                },
            ),
            cancelLabel = "Vazgeç", onDismiss = { menu = false },
        )
    }
}

@Composable
private fun RoleBar(asManager: Boolean, studentHasNews: Boolean, onManager: () -> Unit, onStudent: () -> Unit, onMenu: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Color(0xFF07402D)).statusBarsPadding().padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Deneme", color = Color(0xFFD3EDE1), style = GateType.label)
        Spacer(Modifier.width(12.dp))
        Row(Modifier.weight(1f).clip(CircleShape).background(Color(0xFF0B4F38)).padding(3.dp)) {
            RoleTab("Yönetici", asManager, false, Modifier.weight(1f), onManager)
            RoleTab("Öğrenci", !asManager, studentHasNews, Modifier.weight(1f), onStudent)
        }
        Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onMenu), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.MoreHoriz, "Deneme seçenekleri", tint = Color.White)
        }
    }
}

@Composable
private fun RoleTab(label: String, active: Boolean, dot: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(44.dp).clip(CircleShape).background(if (active) Color.White else Color.Transparent).clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = if (active) Color(0xFF1D1D1B) else Color.White, style = GateType.body)
        if (dot && !active) Box(Modifier.padding(start = 7.dp).size(9.dp).clip(CircleShape).background(Color(0xFFFFE600)))
    }
}

@Composable
private fun DemoEditor(onClose: () -> Unit, onPublish: (CommunityEntryDto, RunSticker) -> Unit) {
    var draft by remember { mutableStateOf(nextRunDraft()) }
    var sticker by remember { mutableStateOf<RunSticker?>(null) }
    var picking by remember { mutableStateOf(false) }
    var customEnd by remember { mutableStateOf(false) }
    var dateTarget by remember { mutableStateOf<ScheduleField?>(null) }
    var timeTarget by remember { mutableStateOf<ScheduleField?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    Box(Modifier.fillMaxSize()) {
        EventEditorPage(
            isNew = true, draft = draft, cover = null, fieldErrors = emptyMap(), saving = false, canDraft = false,
            customEnd = customEnd, onCustomEnd = { customEnd = it }, onDraftChange = { draft = it; message = null },
            onPickCover = { message = "Deneme sürümünde kapak eklenmiyor." }, onPickDate = { dateTarget = it }, onPickTime = { timeTarget = it },
            onClose = onClose, onPreview = {}, onSaveDraft = {},
            onPublish = {
                val picked = sticker
                when {
                    draft.title.isBlank() -> message = "Etkinliğe bir başlık ver."
                    picked == null -> { message = "Gelenlerin kazanacağı stickerı seç."; picking = true }
                    else -> onPublish(draft, picked)
                }
            },
            message = message,
            stickerRow = { RunStickerRow(sticker, enabled = true) { picking = true } },
        )
        EventSchedulePickers(
            draft, dateTarget, timeTarget, eventNow().date, onChange = { draft = it },
            onCloseDate = { dateTarget = null }, onCloseTime = { timeTarget = null },
        )
        RunStickerPicker(
            picking, sticker, draft.title, stickerDate(draft.date),
            onPick = { sticker = it; picking = false; message = null }, onDismiss = { picking = false },
        )
    }
}

@Composable
private fun DemoGate(event: DemoEvent, onBack: () -> Unit, onArrive: (String) -> Unit, onUndo: (String) -> Unit) {
    var result by remember { mutableStateOf<AdmissionResult?>(null) }
    val registrations = if (event.registered) listOf(meRegistration) + guests else guests
    val arrived = event.arrivals.map { it.userId }.toSet()
    fun admit(person: CommunityEventRegistrationDto) {
        result = AdmissionResult(person.userId, person.displayName, if (person.userId in arrived) AdmissionOutcome.ALREADY_IN else AdmissionOutcome.ADMITTED)
        if (person.userId !in arrived) onArrive(person.userId)
    }
    EventGatePage(
        entry = event.entry, hostName = CLUB_NAME, now = eventDateTime(event.entry.data.date, event.entry.data.time) ?: eventNow(),
        registrations = registrations, attendance = event.arrivals, result = result, error = null, scanEnabled = true, scanning = false,
        onBack = onBack, onEdit = null, onMore = null,
        // One phone cannot scan its own screen, so the scan button admits the next waiting ticket: yours first.
        onScan = { registrations.firstOrNull { it.userId !in arrived }?.let(::admit) },
        onClearResult = { result = null }, onGuestClick = ::admit,
        onUndo = { result?.let { onUndo(it.userId) }; result = null },
        notice = null,
    )
}

@Composable
private fun DemoStudentEvent(event: DemoEvent, earned: Boolean, onBack: () -> Unit, onRegister: () -> Unit) {
    var ticket by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    Box(Modifier.fillMaxSize()) {
        StudentEventPage(
            communityId = CLUB_ID, entry = event.entry, hostName = CLUB_NAME, now = eventNow(),
            status = if (event.registered) EventSeatStatus.REGISTERED else EventSeatStatus.OPEN,
            goingCount = guests.size + if (event.registered) 1 else 0, spotsLeft = null, waitlistPosition = null,
            ticketToken = meRegistration.ticketToken.takeIf { event.registered }, announcements = emptyList(), busy = false,
            onBack = onBack, onMore = {}, onOpenHost = onBack,
            onRegister = { onRegister(); message = "Kaydın tamamlandı. Girişte QR biletini göster." },
            onShowTicket = { ticket = true }, onJoinWaitlist = {}, onLeaveWaitlist = {},
            message = message, onDismissMessage = { message = null },
            reward = { RunStickerReward(event.sticker, event.entry.data, earned) },
        )
        if (ticket) EventTicketDialog(CLUB_ID, event.entry, meRegistration, onDismiss = { ticket = false })
    }
}

/** The trial has no follow, coupon or social actions. Keep the club and the next run in view. */
@Composable
private fun DemoClub(events: List<DemoEvent>, runs: List<EarnedRun>, onCard: () -> Unit, onOpen: (String) -> Unit) {
    val attended = remember(runs) { runs.map { it.eventId }.toSet() }
    LazyColumn(
        Modifier.fillMaxSize().navigationBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 26.dp),
    ) {
        item("club") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(Res.drawable.run_club_demo_logo), null,
                    Modifier.size(80.dp).clip(CircleShape).border(1.dp, GatePalette.stroke, CircleShape))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(Res.string.run_club_campus), color = GatePalette.textSecondary, style = GateType.meta)
                    Text(stringResource(Res.string.run_club_heading), color = GatePalette.textPrimary,
                        style = GateType.display.copy(fontSize = 25.sp, lineHeight = 31.sp))
                    Text(stringResource(Res.string.community_profile_followers, 214), color = GatePalette.textSecondary,
                        style = GateType.label, modifier = Modifier.padding(top = 4.dp))
                }
            }
            Text(stringResource(Res.string.run_club_schedule), color = GatePalette.textPrimary,
                style = GateType.meta, modifier = Modifier.padding(top = 16.dp))
        }
        item("card") { RunCardEntry(runs, Modifier.padding(top = 20.dp, bottom = 26.dp), onCard) }
        item("upcoming") {
            Text(stringResource(Res.string.run_upcoming), color = GatePalette.textPrimary, style = GateType.title)
            if (events.isEmpty()) Text(stringResource(Res.string.run_upcoming_empty), color = GatePalette.textSecondary,
                style = GateType.meta, modifier = Modifier.padding(top = 8.dp))
        }
        items(events, key = { it.entry.id }) { event ->
            val data = event.entry.data
            val earned = event.entry.id in attended
            val shape = RoundedCornerShape(20.dp)
            Row(
                Modifier.padding(top = 12.dp).fillMaxWidth().clip(shape).background(GatePalette.toast)
                    .border(.5.dp, GatePalette.stroke, shape).clickable { onOpen(event.entry.id) }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RunStickerArt(event.sticker, data.title, stickerDate(data.date), Modifier.width(84.dp).rotate(-5f), locked = !earned)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(listOfNotNull(eventShortDate(data.date) ?: data.date, data.time).joinToString(" · "),
                        color = GatePalette.success, style = GateType.label)
                    Text(data.title, color = GatePalette.textPrimary, style = GateType.headline, maxLines = 2,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 3.dp))
                    if (data.location.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.LocationOn, null, tint = GatePalette.textSecondary, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(data.location, color = GatePalette.textSecondary, style = GateType.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (event.registered) Text(stringResource(if (earned) Res.string.run_sticker_received else Res.string.community_kayitlisin),
                        color = GatePalette.success, style = GateType.label, modifier = Modifier.padding(top = 4.dp))
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = GatePalette.textSecondary, modifier = Modifier.size(20.dp))
            }
        }
    }
}
