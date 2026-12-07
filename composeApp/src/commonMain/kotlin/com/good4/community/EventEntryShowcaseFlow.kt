package com.good4.community

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.good4.core.presentation.Good4Theme
import kotlinx.coroutines.delay
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlin.time.TimeSource

/**
 * Design-only walkthrough of QR event entry for the feature video, with sample data (no sign-in, no network).
 * Two phones play on their own fixed clocks so they can be recorded separately and cut side by side:
 * `-eventAdmissionShowcase flow-community` (create, publish, door scanning, team, announcement, summary) and
 * `flow-student` (discover, register, ticket QR, My events, announcement). The door scenes run the real
 * ticket payload/parse code. Event posters are served from the Mac: python3 -m http.server 8765.
 */
object EventEntryFlowData {
    const val COMMUNITY_ID = "demo-community"
    const val EVENT_ID = "yz-soylesi"
    const val HOST = "Akdeniz Yazılım ve Teknoloji"
    const val POSTER = "http://127.0.0.1:8765/yapay.jpg"
    const val STUDENT = "Ece Yıldız"
    const val TOKEN = "3f2b8c1e-9a4d-4e7b-8c21-5d6f7a8b9c01"
    const val ANNOUNCEMENT = "Söyleşi Merkez Amfi’de, kapılar 18.45’te açılıyor. Biletini hazır tut!"

    val today = eventNow().date
    fun day(offset: Int) = today.plus(offset, DateTimeUnit.DAY).toString()
    fun at(hour: Int, minute: Int) = LocalDateTime(today, LocalTime(hour, minute))

    /** Morning while the event is made and students sign up; just before the doors open; after it ends. */
    val morning = at(10, 0)
    val doors = at(18, 56)
    val after = at(21, 20)

    val draft = CommunityEntryDto(
        title = "Yapay Zekâ Söyleşisi",
        description = "Sektörden konuklarla yapay zekânın kampüse ve kariyere etkisini konuşuyoruz. Söyleşi sonrası soru-cevap ve tanışma.",
        date = today.toString(), time = "19:00", endDate = today.toString(), endTime = "21:00",
        location = "Merkez Amfi", capacity = 120, categoryId = "technology", status = "published",
    )
    val event = CommunityEntry(EVENT_ID, draft.copy(imageUrl = POSTER))

    private val first = listOf("Mert", "Zeynep", "Bora", "Selin", "Deniz", "Arda", "Elif", "Kaan", "İrem", "Yusuf", "Defne", "Emre", "Ayşe", "Can", "Melis", "Ozan", "Ceren", "Berk", "Nehir", "Umut")
    private val last = listOf("Kaya", "Demir", "Şahin", "Çelik", "Arslan", "Koç", "Aydın", "Öztürk", "Yılmaz", "Kılıç", "Doğan", "Aksoy")
    /** The door scenes happen at 18:55 on the event day (the recordings pin the status bar to the same time). */
    val clipStart = LocalDateTime(today, LocalTime(18, 55)).toInstant(EventTimeZone).epochSeconds
    private val nowSec = clipStart

    val me = CommunityEventRegistrationDto("ece", STUDENT, nowSec - 30_000, TOKEN)
    /** 86 sample sign-ups; Ece is one of them. */
    val registrations: List<CommunityEventRegistrationDto> = buildList {
        add(me)
        for (i in 0 until 85) {
            add(CommunityEventRegistrationDto("u$i", "${first[i % first.size]} ${last[(i * 7) % last.size]}", nowSec - 29_000 + i * 200, "token-$i-0000-0000"))
        }
    }
    /** 41 already inside when the clip starts. */
    val arrivedBefore: List<EventAttendanceDto> = registrations.drop(1).take(41).mapIndexed { i, r ->
        EventAttendanceDto(r.userId, "manager", nowSec - 1_800 + i * 30, if (i % 9 == 4) "manual" else "qr")
    }
    val manualGuest = registrations[57]

    val otherEvents = listOf(
        CommunityEntry("e2", CommunityEntryDto(title = "Kodlama Akşamı", date = day(6), time = "19:00", endDate = day(6), endTime = "22:00", location = "Mühendislik Fakültesi B-204", capacity = 60, imageUrl = "http://127.0.0.1:8765/kodlama.jpg", status = "published")),
        CommunityEntry("e3", CommunityEntryDto(title = "Hackathon Tanıtımı", date = day(13), time = "18:00", endDate = day(13), endTime = "20:00", location = "B Blok Seminer Salonu", capacity = 80, status = "published")),
    )
}

@Composable
private fun rememberElapsedMs(): Long {
    val start = remember { TimeSource.Monotonic.markNow() }
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            elapsed = start.elapsedNow().inWholeMilliseconds
            delay(40)
        }
    }
    return elapsed
}

@Composable
fun EventEntryShowcaseFlow(side: String) {
    Good4Theme(darkTheme = false) {
        Box(Modifier.fillMaxSize()) {
            if (side == "student") StudentSide(rememberElapsedMs()) else CommunitySide(rememberElapsedMs())
        }
    }
}

/** Community phone. Timeline (s): list 0–3, editor 3–13, publish 13–15.5, list 15.5–20, door 20–42, team 42–47, announcement 47–52, summary 52+. */
@Composable
private fun CommunitySide(t: Long) {
    val d = EventEntryFlowData
    val club = remember { Community(d.COMMUNITY_ID, CommunityDto(name = d.HOST, university = "Akdeniz Üniversitesi")) }
    when {
        t < 3_000 || t in 15_500 until 20_000 -> {
            val published = t >= 15_500
            val events = if (published) listOf(d.event) + d.otherEvents else d.otherEvents
            CommunityEventsPage(
                community = club, followerCount = 312, monthlyArrivals = 184, now = d.morning, events = events,
                counts = mapOf(d.EVENT_ID to EventCounts(0, 0), "e2" to EventCounts(38, 0), "e3" to EventCounts(21, 0)),
                tab = EventsTab.UPCOMING, canLoadMore = false, onTab = {}, onBack = {}, onPreviewStudent = {},
                onOpenEvent = {}, onCreateEvent = {}, onLoadMore = {}, onEditProfile = {},
            )
        }
        t < 15_500 -> {
            val e = t - 3_000
            fun typed(text: String, from: Long, msPerChar: Long) = text.take(((e - from) / msPerChar).toInt().coerceIn(0, text.length))
            val draft = d.draft.copy(
                title = typed(d.draft.title, 600, 70),
                imageUrl = if (e >= 3_000) d.POSTER else "",
                description = typed(d.draft.description, 3_400, 22),
                location = if (e >= 6_600) d.draft.location else "",
                capacity = if (e >= 7_400) d.draft.capacity else 0,
                categoryId = if (e >= 7_800) d.draft.categoryId else "",
            )
            Box(Modifier.fillMaxSize()) {
                EventEditorPage(
                    isNew = true, draft = draft, cover = null, fieldErrors = emptyMap(), saving = t in 15_000 until 15_500, canDraft = true,
                    customEnd = false, onCustomEnd = {}, onDraftChange = {}, onPickCover = {}, onPickDate = {}, onPickTime = {},
                    onClose = {}, onPreview = {}, onSaveDraft = {}, onPublish = {},
                )
                GateConfirm(
                    visible = t in 13_000 until 15_000, title = "Etkinlik yayınlansın mı?",
                    message = "Yayınlanınca takipçilerin ve kampüsteki öğrenciler etkinliği görür ve kaydolabilir.",
                    confirmLabel = "Yayınla", cancelLabel = "Vazgeç", destructive = false, onConfirm = {}, onDismiss = {},
                )
            }
        }
        else -> DoorSide(t - 20_000)
    }
}

/** Door, from 0: idle 0–3, Ece's QR 3, same QR again 7, another event's ticket 11, manual entry 15–18, team 22, announcement 27, summary 32. */
@Composable
private fun DoorSide(e: Long) {
    val d = EventEntryFlowData
    val payload = remember { eventTicketPayload(d.COMMUNITY_ID, d.EVENT_ID, d.TOKEN) }
    val manual = d.manualGuest
    // Same steps as CommunityViewModel.admit: parse the scanned text, match the ticket, record once.
    fun scan(value: String, attendance: List<EventAttendanceDto>): Pair<AdmissionResult?, String?> = try {
        val token = parseEventTicket(value, d.COMMUNITY_ID, d.EVENT_ID)
        val student = d.registrations.singleOrNull { it.ticketToken == token } ?: error("Öğrencinin kaydı bulunamadı veya bilet iptal edilmiş.")
        val already = attendance.any { it.userId == student.userId }
        AdmissionResult(student.userId, student.displayName, if (already) AdmissionOutcome.ALREADY_IN else AdmissionOutcome.ADMITTED) to null
    } catch (ex: Exception) {
        null to ex.message
    }
    val base = d.arrivedBefore
    val withEce = base + EventAttendanceDto(d.me.userId, "manager", d.clipStart, "qr")
    val withManual = withEce + EventAttendanceDto(manual.userId, "manager", d.clipStart + 18, "manual")
    val attendance = when {
        e < 3_000 -> base
        e < 18_000 -> withEce
        e < 32_000 -> withManual
        // By the end of the evening.
        else -> withManual + d.registrations.drop(42).take(29).map { EventAttendanceDto(it.userId, "manager", d.clipStart + 600, "qr") }
    }
    val (result, error) = when {
        e in 3_000 until 7_000 -> scan(payload, base)
        e in 7_000 until 11_000 -> scan(payload, withEce)
        e in 11_000 until 15_000 -> scan("good4:event:v2/kodlama-aksami/${d.TOKEN}", withEce)
        e in 18_000 until 22_000 -> AdmissionResult(manual.userId, manual.displayName, AdmissionOutcome.ADMITTED) to null
        else -> null to null
    }
    val gateEntry = d.event
    Box(Modifier.fillMaxSize()) {
        EventGatePage(
            entry = gateEntry, hostName = d.HOST, now = if (e >= 32_000) d.after else d.doors,
            registrations = d.registrations, attendance = attendance, result = result, error = error,
            scanEnabled = e < 32_000, scanning = false,
            onBack = {}, onEdit = {}, onMore = {}, onScan = {}, onClearResult = {},
            notice = if (e in 30_500 until 32_000) "Duyuru 86 kayıtlı öğrenciye gönderildi." else null,
            onExport = if (e >= 32_000) ({}) else null,
        )
        ManualAdmitSheet(guestName = if (e in 15_000 until 18_000) manual.displayName else null, onAdmit = {}, onDismiss = {})
        GateStaffSheet(
            visible = e in 22_000 until 27_000,
            members = listOf(GateMember("m1", "Deniz Arslan", true), GateMember("m2", "Can Öztürk", false), GateMember("m3", "Elif Koç", false)),
            inviteLink = if (e >= 24_000) "good4tr.com/gorevli/K7Q2-M9XD" else null,
            onCreateInvite = {}, onCopyInvite = {}, onShareInvite = {}, onRemove = {}, onDismiss = {},
        )
        val text = d.ANNOUNCEMENT.take(((e - 27_600) / 30).toInt().coerceIn(0, d.ANNOUNCEMENT.length))
        AnnouncementSheet(
            visible = e in 27_000 until 30_500, registeredCount = d.registrations.size, text = text, sending = e in 30_000 until 30_500,
            onText = {}, onSend = {}, onDismiss = {},
        )
    }
}

/** Student phone. Timeline (s): discover 0–4.5, event 4.5–9, registering 9–9.8, registered 9.8–13, ticket 13–19, My events 19–24, ticket at the door 24–36, announcement 36+. */
@Composable
private fun StudentSide(t: Long) {
    val d = EventEntryFlowData
    val host = remember { Community(d.COMMUNITY_ID, CommunityDto(name = d.HOST, university = "Akdeniz Üniversitesi")) }
    when {
        t < 4_500 -> {
            val sinema = Community("sinema", CommunityDto(name = "Sinema Kulübü", university = "Akdeniz Üniversitesi"))
            val muzik = Community("muzik", CommunityDto(name = "Müzik Topluluğu", university = "Akdeniz Üniversitesi"))
            val doga = Community("doga", CommunityDto(name = "Doğa Sporları Kulübü", university = "Akdeniz Üniversitesi"))
            fun ev(c: Community, id: String, title: String, dd: Int, time: String, end: String, place: String, image: String = "") =
                CommunityFeaturedEvent(c, CommunityEntry(id, CommunityEntryDto(title = title, date = d.day(dd), time = time, endDate = d.day(dd), endTime = end, location = place, imageUrl = image, status = "published")))
            val events = remember {
                listOf(
                    CommunityFeaturedEvent(host, d.event),
                    ev(sinema, "s1", "Kampüste Film Gecesi", 1, "20:30", "23:00", "Merkez Amfi", "http://127.0.0.1:8765/ig45.jpg"),
                    ev(muzik, "s2", "Akustik Akşam", 2, "18:00", "20:00", "Kültür Merkezi Fuaye", "http://127.0.0.1:8765/test2.jpg"),
                    ev(doga, "s3", "Saklıkent Yürüyüşü", 4, "08:30", "17:00", "Kampüs Ana Kapı"),
                    ev(host, "e2", "Kodlama Akşamı", 6, "19:00", "22:00", "Mühendislik Fakültesi B-204", "http://127.0.0.1:8765/kodlama.jpg"),
                )
            }
            StudentDiscoverPage(
                now = d.morning, query = "", onQuery = {}, followedOnly = false, onFollowedOnly = {},
                events = events, registeredEventIds = emptySet(), eventsLoading = false, eventsError = null, coupons = emptyList(),
                communities = listOf(host, sinema, muzik, doga), followedCommunityIds = setOf(d.COMMUNITY_ID),
                upcomingByCommunity = mapOf(d.COMMUNITY_ID to 3, "sinema" to 1, "muzik" to 1, "doga" to 1),
                communitiesLoading = false, showApply = false,
                onBack = {}, onOpenEvent = {}, onOpenCoupon = {}, onOpenCommunity = {}, onToggleFollow = {},
                onRetryEvents = {}, onApply = {},
            )
        }
        t < 19_000 || t >= 36_000 -> {
            val registered = t >= 9_800
            val late = t >= 36_000
            Box(Modifier.fillMaxSize()) {
                StudentEventPage(
                    communityId = d.COMMUNITY_ID, entry = d.event, hostName = d.HOST, now = if (late) d.doors else d.morning,
                    status = if (registered) EventSeatStatus.REGISTERED else EventSeatStatus.OPEN,
                    goingCount = if (registered) 86 else 85, spotsLeft = if (registered) 34 else 35, waitlistPosition = null,
                    ticketToken = if (registered) d.TOKEN else null,
                    announcements = if (late) listOf(EventAnnouncement(d.ANNOUNCEMENT, Clock.System.now().epochSeconds - 60)) else emptyList(),
                    busy = t in 9_000 until 9_800,
                    onBack = {}, onMore = {}, onOpenHost = {}, onRegister = {}, onShowTicket = {}, onJoinWaitlist = {}, onLeaveWaitlist = {},
                    message = if (t in 9_800 until 13_000) "Kaydın alındı. Biletin Etkinliklerim’de." else null,
                )
                if (t in 13_000 until 19_000) EventTicketDialog(d.COMMUNITY_ID, d.event, d.me, onDismiss = {})
            }
        }
        else -> {
            fun mine(id: String, title: String, dd: Int, time: String, end: String, place: String, image: String, status: EventSeatStatus, hostName: String = d.HOST, pos: Int? = null) =
                MyEvent(d.COMMUNITY_ID, hostName, CommunityEntry(id, CommunityEntryDto(title = title, date = d.day(dd), time = time, endDate = d.day(dd), endTime = end, location = place, imageUrl = image, status = "published")), status, d.TOKEN, pos)
            val list = remember {
                listOf(
                    MyEvent(d.COMMUNITY_ID, d.HOST, d.event, EventSeatStatus.REGISTERED, d.TOKEN, null),
                    mine("s1", "Kampüste Film Gecesi", 1, "20:30", "23:00", "Merkez Amfi", "http://127.0.0.1:8765/ig45.jpg", EventSeatStatus.WAITLISTED, "Sinema Kulübü", 3),
                    mine("e2", "Kodlama Akşamı", 6, "19:00", "22:00", "Mühendislik Fakültesi B-204", "http://127.0.0.1:8765/kodlama.jpg", EventSeatStatus.REGISTERED),
                )
            }
            Box(Modifier.fillMaxSize()) {
                MyEventsPage(if (t >= 24_000) d.doors else d.morning, list, onBack = {}, onOpen = {}, onShowTicket = {}, onBrowse = {})
                if (t >= 24_000) EventTicketDialog(d.COMMUNITY_ID, d.event, d.me, onDismiss = {})
            }
        }
    }
}
