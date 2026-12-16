package com.good4.community

import kotlinx.datetime.toLocalDateTime
import androidx.compose.material.icons.outlined.BakeryDining
import androidx.compose.material.icons.outlined.DinnerDining
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ContentCopy
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay
import kotlinx.datetime.Clock
import kotlinx.datetime.plus
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.Visibility
import com.good4.core.presentation.Good4Theme

/**
 * Debug-only demo of community QR event entry with sample data (no sign-in, no network).
 * iOS debug builds open it with `-eventAdmissionShowcase <ticket|admission>`.
 * `admission` simulates one valid scan after 3 s and a repeat scan of the same ticket after 7 s,
 * running the real ticket payload/parse code that the app uses.
 */
@Composable
fun EventAdmissionShowcase(stage: String) {
    val communityId = "demo-community"
    val entry = remember {
        CommunityEntry(
            "demo-event",
            CommunityEntryDto(
                title = "Kampüste Film Gecesi", date = "2026-12-12", time = "19:00",
                endDate = "2026-12-12", endTime = "22:00", location = "Merkez Amfi", capacity = 120,
            )
        )
    }
    val now = remember { Clock.System.now().epochSeconds }
    val ayse = CommunityEventRegistrationDto("u1", "Ayşe Yılmaz", now - 3600, "3f2b8c1e-9a4d-4e7b-8c21-5d6f7a8b9c01")
    val registrations = remember {
        listOf(
            ayse,
            CommunityEventRegistrationDto("u2", "Mehmet Kaya", now - 3000, "7a1c2d3e-4f50-4617-8293-a4b5c6d7e802"),
            CommunityEventRegistrationDto("u3", "Zeynep Demir", now - 2400, "b2c3d4e5-f607-4819-9a0b-c1d2e3f40503"),
            CommunityEventRegistrationDto("u4", "Emre Şahin", now - 1800, "c3d4e5f6-0718-4920-ab1c-d2e3f4050604"),
        )
    }
    var attendance by remember {
        mutableStateOf(listOf(EventAttendanceDto("u2", "manager", now - 600, "qr")))
    }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<AdmissionResult?>(null) }

    // Same steps as CommunityViewModel.admit: parse the scanned text, match the ticket, record once.
    fun scan(value: String) {
        error = null
        message = null
        result = null
        try {
            val token = parseEventTicket(value, communityId, entry.id)
            val student = registrations.singleOrNull { it.ticketToken == token }
            check(student != null) { "Öğrencinin kaydı bulunamadı veya bilet iptal edilmiş." }
            val already = attendance.any { it.userId == student.userId }
            result = AdmissionResult(student.userId, student.displayName, if (already) AdmissionOutcome.ALREADY_IN else AdmissionOutcome.ADMITTED)
            message = if (already) {
                "${student.displayName}: bu öğrencinin girişi zaten yapılmış."
            } else {
                attendance = attendance + EventAttendanceDto(student.userId, "manager", Clock.System.now().epochSeconds, "qr")
                "${student.displayName}: giriş onaylandı."
            }
        } catch (e: Exception) {
            error = e.message
        }
    }

    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
            when (stage) {
                "flow-community" -> EventEntryShowcaseFlow("community")
                "flow-student" -> EventEntryShowcaseFlow("student")
                "ticket" -> EventTicketDialog(communityId, entry, ayse, onDismiss = {})
                "gate", "gate-dark", "gate-square", "gate-square-dark", "gate-none", "gate-none-dark",
                "gate-manual", "gate-manual-dark", "gate-undo", "gate-undo-dark", "gate-ended", "gate-ended-dark" -> Good4Theme(darkTheme = stage.endsWith("dark")) {
                    // Posters are served from the Mac during the demo: python3 -m http.server 8765
                    val poster = when {
                        "square" in stage -> "http://127.0.0.1:8765/square.jpg"
                        "none" in stage -> ""
                        else -> "http://127.0.0.1:8765/ig45.jpg"
                    }
                    val ended = "ended" in stage
                    val gateEntry = remember(poster) {
                        CommunityEntry(entry.id, if (ended) entry.data.copy(imageUrl = poster, date = "2026-11-20", endDate = "2026-11-20") else entry.data.copy(imageUrl = poster))
                    }
                    val payload = eventTicketPayload(communityId, entry.id, ayse.ticketToken)
                    var manualFor by remember { mutableStateOf<CommunityEventRegistrationDto?>(null) }
                    LaunchedEffect(Unit) {
                        when {
                            "manual" in stage -> { delay(1500); manualFor = registrations[2] }
                            "undo" in stage -> { delay(1500); scan(payload) }
                            ended -> attendance = attendance + EventAttendanceDto("u1", "manager", now - 500, "qr") + EventAttendanceDto("u4", "manager", now - 400, "manual")
                            else -> {
                                delay(3000); scan(payload)
                                delay(4000); scan(payload)
                                delay(4000); scan("good4:event:v2/baska-etkinlik/3f2b8c1e-9a4d-4e7b-8c21-5d6f7a8b9c01")
                            }
                        }
                    }
                    Box(Modifier.fillMaxSize()) {
                        EventGatePage(
                            entry = gateEntry, hostName = "Sinema Kulübü", now = eventNow(), registrations = registrations, attendance = attendance,
                            result = result, error = error, scanEnabled = true, scanning = false,
                            onBack = {}, onEdit = {}, onMore = {}, onScan = {}, onClearResult = { result = null; error = null },
                            onGuestClick = { guest -> if (attendance.none { it.userId == guest.userId }) manualFor = guest },
                            onUndo = { result?.let { r -> attendance = attendance.filterNot { it.userId == r.userId } }; result = null },
                        )
                        ManualAdmitSheet(
                            guestName = manualFor?.displayName,
                            onAdmit = { _ ->
                                manualFor?.let { g ->
                                    attendance = attendance + EventAttendanceDto(g.userId, "manager", Clock.System.now().epochSeconds, "manual")
                                    result = AdmissionResult(g.userId, g.displayName, AdmissionOutcome.ADMITTED)
                                }
                            },
                            onDismiss = { manualFor = null },
                        )
                    }
                }
                "events", "events-dark", "events-draft", "events-past-dark", "profile-edit", "profile-edit-dark" -> Good4Theme(darkTheme = stage.endsWith("dark")) {
                    val today = eventNow().date
                    fun day(offset: Int) = today.plus(offset, kotlinx.datetime.DateTimeUnit.DAY).toString()
                    fun event(id: String, title: String, date: String, time: String, end: String, endTime: String, place: String, cap: Int, image: String = "", status: String = "published") =
                        CommunityEntry(id, CommunityEntryDto(title = title, date = date, time = time, endDate = end, endTime = endTime, location = place, capacity = cap, imageUrl = image, status = status))
                    val events = remember {
                        listOf(
                            event("e1", "Gece Kodlama Maratonu", day(0), "00:00", day(0), "23:59", "Mühendislik Fakültesi Lab 3", 60),
                            event("e2", "Kampüste Film Gecesi", day(10), "19:00", day(10), "22:00", "Merkez Amfi", 120, "http://127.0.0.1:8765/ig45.jpg"),
                            event("e3", "Kahve ve Sohbet", day(10), "14:00", day(10), "16:00", "Kütüphane Kafe", 30, "http://127.0.0.1:8765/square.jpg"),
                            event("e4", "Yılbaşı Konseri", day(26), "20:00", day(26), "23:00", "Kongre ve Kültür Merkezi", 400),
                            event("e5", "Bahar Kampı Tanıtımı", day(44), "18:00", day(44), "20:00", "B Blok Seminer Salonu", 80, status = "draft"),
                            event("e6", "Tanışma Kahvaltısı", day(-12), "10:00", day(-12), "12:00", "Yemekhane Teras", 50, "http://127.0.0.1:8765/square.jpg"),
                            event("e7", "Doğa Yürüyüşü", day(-4), "09:00", day(-4), "15:00", "Kampüs Ana Kapı", 25, status = "cancelled"),
                        )
                    }
                    val counts = mapOf(
                        "e1" to EventCounts(48, 31), "e2" to EventCounts(86, 0), "e3" to EventCounts(30, 0), "e4" to EventCounts(212, 0),
                        "e6" to EventCounts(40, 34), "e7" to EventCounts(18, 0),
                    )
                    var tab by remember {
                        mutableStateOf(when { "draft" in stage -> EventsTab.DRAFT; "past" in stage -> EventsTab.PAST; else -> EventsTab.UPCOMING })
                    }
                    val club = Community("demo-community", CommunityDto(name = "Sinema Kulübü", university = "Akdeniz Üniversitesi"))
                    var editing by remember { mutableStateOf(stage.startsWith("profile-edit")) }
                    var description by remember { mutableStateOf("Her hafta kampüste film gösterimi, ayda bir açık hava gecesi.") }
                    var instagram by remember { mutableStateOf("") }
                    var saving by remember { mutableStateOf(false) }
                    if (editing) {
                        val handle = InstagramHandle.normalize(instagram)
                        CommunityProfileEditorPage(
                            community = club, coverModel = null, logoModel = null, description = description, instagram = instagram,
                            instagramError = if (handle == null) stringResource(Res.string.community_profile_instagram_invalid) else null,
                            saving = saving, canSave = handle != null, message = null,
                            onPickCover = {}, onPickLogo = {}, onDescription = { description = it }, onInstagram = { instagram = it },
                            onClose = { editing = false }, onSave = { editing = false },
                        )
                    } else CommunityEventsPage(
                        community = club,
                        followerCount = 248, monthlyArrivals = 65, now = eventNow(), events = events, counts = counts,
                        tab = tab, canLoadMore = false, onTab = { tab = it }, onBack = {}, onPreviewStudent = {},
                        onOpenEvent = {}, onCreateEvent = {}, onLoadMore = {}, onEditProfile = { editing = true },
                    )
                }
                "editor", "editor-dark", "editor-filled", "editor-filled-dark",
                "picker-date", "picker-date-dark", "picker-time", "picker-time-dark", "publish", "publish-dark" -> Good4Theme(darkTheme = stage.endsWith("dark")) {
                    val filled = "filled" in stage || "picker" in stage || "publish" in stage
                    var dateFor by remember { mutableStateOf(if ("picker-date" in stage) ScheduleField.START else null) }
                    var timeFor by remember { mutableStateOf(if ("picker-time" in stage) ScheduleField.START else null) }
                    var draft by remember {
                        mutableStateOf(
                            if (filled) entry.data.copy(imageUrl = "http://127.0.0.1:8765/ig45.jpg", categoryId = "culture-arts",
                                description = "Açık havada klasik bir film, battaniyeni ve arkadaşlarını getir.")
                            else CommunityEntryDto()
                        )
                    }
                    var customEnd by remember { mutableStateOf(false) }
                    EventEditorPage(
                        isNew = true, draft = draft, cover = null,
                        fieldErrors = if (filled) emptyMap() else emptyMap(), saving = false, canDraft = true,
                        customEnd = customEnd, onCustomEnd = { customEnd = it }, onDraftChange = { draft = it },
                        onPickCover = {}, onPickDate = { dateFor = it }, onPickTime = { timeFor = it }, onClose = {}, onPreview = {}, onSaveDraft = {}, onPublish = {},
                    )
                    GateConfirm(
                        visible = "publish" in stage, title = stringResource(Res.string.event_publish_confirm_title),
                        message = stringResource(Res.string.event_publish_confirm_body), confirmLabel = stringResource(Res.string.event_publish_confirm),
                        cancelLabel = stringResource(Res.string.event_manual_cancel), destructive = false, onConfirm = {}, onDismiss = {},
                    )
                    EventSchedulePickers(draft, dateFor, timeFor, eventNow().date, onChange = { draft = it }, onCloseDate = { dateFor = null }, onCloseTime = { timeFor = null })
                }
                "sheet", "sheet-dark", "confirm", "confirm-dark", "staff", "staff-dark", "staff-invite", "staff-invite-dark",
                "announce", "announce-dark" -> Good4Theme(darkTheme = stage.endsWith("dark")) {
                    val gateEntry = remember { CommunityEntry(entry.id, entry.data.copy(imageUrl = "http://127.0.0.1:8765/ig45.jpg")) }
                    Box(Modifier.fillMaxSize()) {
                        EventGatePage(
                            entry = gateEntry, hostName = "Sinema Kulübü", now = eventNow(), registrations = registrations, attendance = attendance,
                            result = null, error = null, scanEnabled = true, scanning = false,
                            onBack = {}, onEdit = {}, onMore = {}, onScan = {}, onClearResult = {},
                        )
                        GateActionSheet(
                            visible = stage.startsWith("sheet"), title = entry.data.title,
                            actions = listOf(
                                SheetAction(androidx.compose.material.icons.Icons.Rounded.Edit, stringResource(Res.string.event_action_edit)) {},
                                SheetAction(androidx.compose.material.icons.Icons.Rounded.Groups, stringResource(Res.string.event_action_staff)) {},
                                SheetAction(androidx.compose.material.icons.Icons.Rounded.Campaign, stringResource(Res.string.event_action_announce)) {},
                                SheetAction(androidx.compose.material.icons.Icons.Rounded.ContentCopy, stringResource(Res.string.event_action_duplicate)) {},
                                SheetAction(androidx.compose.material.icons.Icons.Rounded.Visibility, stringResource(Res.string.event_action_preview)) {},
                                SheetAction(androidx.compose.material.icons.Icons.Rounded.EventBusy, stringResource(Res.string.event_action_cancel), destructive = true) {},
                            ),
                            cancelLabel = "Vazgeç", onDismiss = {},
                        )
                        GateConfirm(
                            visible = stage.startsWith("confirm"), title = "Etkinliği iptal et",
                            message = "4 kayıtlı öğrenci var. İptal edilen etkinlik öğrencilere görünmez ve geri alınamaz.",
                            confirmLabel = "İptal et", cancelLabel = "Vazgeç", destructive = true, onConfirm = {}, onDismiss = {},
                        )
                        var invite by remember { mutableStateOf(if ("invite" in stage) "good4tr.com/gorevli/K7Q2-M9XD" else null) }
                        GateStaffSheet(
                            visible = stage.startsWith("staff"),
                            members = listOf(GateMember("m1", "Deniz Arslan", true), GateMember("m2", "Can Öztürk", false), GateMember("m3", "Elif Koç", false)),
                            inviteLink = invite, onCreateInvite = { invite = "good4tr.com/gorevli/K7Q2-M9XD" },
                            onCopyInvite = {}, onShareInvite = {}, onRemove = {}, onDismiss = {},
                        )
                        var note by remember { mutableStateOf("Salon değişti: film B Blok 204’te, saat aynı. Battaniyeni unutma!") }
                        AnnouncementSheet(
                            visible = stage.startsWith("announce"), registeredCount = registrations.size, text = note, sending = false,
                            onText = { note = it }, onSend = {}, onDismiss = {},
                        )
                    }
                }
                "student-open", "student-registered", "student-registered-dark", "student-full", "student-waitlist", "student-waitlist-dark" ->
                    Good4Theme(darkTheme = stage.endsWith("dark")) {
                        val status = when {
                            "registered" in stage -> EventSeatStatus.REGISTERED
                            "full" in stage -> EventSeatStatus.FULL
                            "waitlist" in stage -> EventSeatStatus.WAITLISTED
                            else -> EventSeatStatus.OPEN
                        }
                        val e = remember {
                            CommunityEntry(entry.id, entry.data.copy(imageUrl = "http://127.0.0.1:8765/ig45.jpg",
                                description = "Açık havada klasik bir film gecesi. Battaniyeni ve arkadaşlarını getir; patlamış mısır bizden."))
                        }
                        StudentEventPage(
                            communityId = communityId, entry = e, hostName = "Sinema Kulübü", now = eventNow(), status = status,
                            goingCount = 86, spotsLeft = 34, waitlistPosition = 3, ticketToken = ayse.ticketToken,
                            announcements = if (status == EventSeatStatus.REGISTERED) listOf(EventAnnouncement("Salon değişti: film B Blok 204’te, saat aynı.", now - 900)) else emptyList(),
                            busy = false, onBack = {}, onMore = {}, onOpenHost = {}, onRegister = {}, onShowTicket = {}, onJoinWaitlist = {}, onLeaveWaitlist = {},
                            onShare = { com.good4.core.util.shareText(eventShareLink(e.id)) },
                        )
                    }
                "mine", "mine-dark", "mine-empty", "apply", "apply-dark" -> Good4Theme(darkTheme = stage.endsWith("dark")) {
                    if (stage.startsWith("apply")) {
                        Box(Modifier.fillMaxSize().background(com.good4.core.presentation.GatePalette.background).padding(16.dp), contentAlignment = Alignment.Center) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                CommunityApplyCard(pending = false, onApply = {})
                                CommunityApplyCard(pending = true, onApply = {})
                            }
                        }
                    } else {
                        val today = eventNow().date
                        fun day(offset: Int) = today.plus(offset, kotlinx.datetime.DateTimeUnit.DAY).toString()
                        fun mine(id: String, host: String, title: String, d: Int, time: String, end: String, place: String, image: String, status: EventSeatStatus, pos: Int? = null) =
                            MyEvent(communityId, host, CommunityEntry(id, CommunityEntryDto(title = title, date = day(d), time = time, endDate = day(d), endTime = end, location = place, imageUrl = image,
                                status = if (status == EventSeatStatus.CANCELLED) "cancelled" else "published")), status, ayse.ticketToken, pos)
                        val list = if ("empty" in stage) emptyList() else listOf(
                            mine("m1", "Sinema Kulübü", "Kampüste Film Gecesi", 2, "19:00", "22:00", "Merkez Amfi", "http://127.0.0.1:8765/ig45.jpg", EventSeatStatus.REGISTERED),
                            mine("m2", "Kahve Topluluğu", "Kahve ve Sohbet", 6, "14:00", "16:00", "Kütüphane Kafe", "http://127.0.0.1:8765/square.jpg", EventSeatStatus.WAITLISTED, 3),
                            mine("m3", "Müzik Kulübü", "Yılbaşı Konseri", 26, "20:00", "23:00", "Kongre ve Kültür Merkezi", "", EventSeatStatus.REGISTERED),
                            mine("m4", "Doğa Sporları", "Doğa Yürüyüşü", -4, "09:00", "15:00", "Kampüs Ana Kapı", "", EventSeatStatus.CANCELLED),
                            mine("m5", "Tanışma Topluluğu", "Tanışma Kahvaltısı", -12, "10:00", "12:00", "Yemekhane Teras", "http://127.0.0.1:8765/square.jpg", EventSeatStatus.REGISTERED),
                        )
                        MyEventsPage(eventNow(), list, onBack = {}, onOpen = {}, onShowTicket = {}, onBrowse = {})
                    }
                }
                "discover", "discover-dark", "discover-empty", "discover-empty-dark", "community", "community-dark" -> Good4Theme(darkTheme = stage.endsWith("dark")) {
                    val today = eventNow().date
                    fun day(offset: Int) = today.plus(offset, kotlinx.datetime.DateTimeUnit.DAY).toString()
                    val sinema = Community("sinema", CommunityDto(name = "Sinema Kulübü", university = "Akdeniz Üniversitesi", coverUrl = "http://127.0.0.1:8765/ig45.jpg", instagram = "akdeniz.sinema",
                        description = "Her hafta kampüste film gösterimi, ayda bir açık hava gecesi. Film seçimlerini üyelerle birlikte yapıyoruz; gösterimden sonra kısa bir sohbet de var. Battaniyeni getir, mısır bizden."))
                    val yazilim = Community("yazilim", CommunityDto(name = "Akdeniz Yazılım ve Teknoloji", university = "Akdeniz Üniversitesi",
                        description = "Kodlama akşamları, hackathonlar ve sektörden konuklarla söyleşiler. Her seviyeden öğrenciye açığız."))
                    val doga = Community("doga", CommunityDto(name = "Doğa Sporları Kulübü", university = "Akdeniz Üniversitesi"))
                    val muzik = Community("muzik", CommunityDto(name = "Müzik Topluluğu", university = "Akdeniz Üniversitesi"))
                    fun ev(c: Community, id: String, title: String, d: Int, time: String, end: String, place: String, image: String = "") =
                        CommunityFeaturedEvent(c, CommunityEntry(id, CommunityEntryDto(title = title, date = day(d), time = time, endDate = day(d), endTime = end, location = place, imageUrl = image, status = "published")))
                    val empty = "empty" in stage
                    val events = if (empty) emptyList() else listOf(
                        ev(yazilim, "d1", "Kodlama Akşamı", 0, "19:00", "22:00", "Mühendislik Fakültesi B-204", "http://127.0.0.1:8765/kodlama.jpg"),
                        ev(sinema, "d2", "Kampüste Film Gecesi", 0, "20:30", "23:00", "Merkez Amfi", "http://127.0.0.1:8765/ig45.jpg"),
                        ev(muzik, "d3", "Akustik Akşam", 1, "18:00", "20:00", "Kültür Merkezi Fuaye", "http://127.0.0.1:8765/test2.jpg"),
                        ev(doga, "d4", "Saklıkent Yürüyüşü", 3, "08:30", "17:00", "Kampüs Ana Kapı"),
                        ev(sinema, "d5", "Kahve ve Sohbet", 3, "14:00", "16:00", "Kütüphane Kafe", "http://127.0.0.1:8765/test3.jpg"),
                        ev(yazilim, "d6", "Yapay Zeka Söyleşisi", 5, "18:30", "20:30", "Merkez Amfi"),
                        ev(muzik, "d7", "Yılbaşı Konseri", 26, "20:00", "23:00", "Kongre ve Kültür Merkezi", "http://127.0.0.1:8765/square.jpg"),
                        ev(doga, "d8", "Kano Günü", 30, "09:00", "16:00", "Boğaçay"),
                    )
                    val coupons = if (empty) emptyList() else listOf(
                        CommunityFeaturedEvent(sinema, CommunityEntry("c1", CommunityEntryDto(kind = "coupon", title = "Kahvede indirim", discountType = "percentage", discountValue = 20, date = day(1)))),
                        CommunityFeaturedEvent(yazilim, CommunityEntry("c2", CommunityEntryDto(kind = "coupon", title = "Kitapçıda indirim", discountType = "fixed", discountValue = 50, date = day(9)))),
                    )
                    var query by remember { mutableStateOf("") }
                    var followedOnly by remember { mutableStateOf(false) }
                    var followed by remember { mutableStateOf(setOf("sinema", "yazilim")) }
                    var opened by remember { mutableStateOf<Community?>(if (stage.startsWith("community")) sinema else null) }
                    val open = opened
                    if (open != null) {
                        val past = listOf(
                            ev(open, "p1-${open.id}", "Tanışma Buluşması", -6, "18:00", "20:00", "Öğrenci Merkezi", "http://127.0.0.1:8765/square.jpg"),
                            ev(open, "p2-${open.id}", "Dönem Açılışı", -21, "19:00", "21:00", "Merkez Amfi"),
                        ).map { it.entry }
                        StudentCommunityPage(
                            now = eventNow(), community = open, followed = open.id in followed, followLoading = false,
                            followerCount = if (open.id == "sinema") 128 else 64,
                            upcoming = events.filter { it.community.id == open.id }.map { it.entry }, past = past,
                            coupons = coupons.filter { it.community.id == open.id }.map { it.entry },
                            registeredEventIds = setOf("d2"), loading = false, error = null,
                            onBack = { opened = null }, onToggleFollow = { followed = if (open.id in followed) followed - open.id else followed + open.id },
                            onOpenEvent = {}, onOpenCoupon = {}, onOpenInstagram = {}, onRetry = {},
                        )
                    } else StudentDiscoverPage(
                        now = eventNow(), query = query, onQuery = { query = it }, followedOnly = followedOnly, onFollowedOnly = { followedOnly = it },
                        events = events, registeredEventIds = setOf("d2"), eventsLoading = false, eventsError = null, coupons = coupons,
                        communities = listOf(yazilim, sinema, doga, muzik), followedCommunityIds = followed,
                        upcomingByCommunity = if (empty) emptyMap() else mapOf("sinema" to 2, "yazilim" to 2, "muzik" to 2, "doga" to 2),
                        communitiesLoading = false, showApply = true,
                        onBack = {}, onOpenEvent = {}, onOpenCoupon = {}, onOpenCommunity = { opened = it }, onToggleFollow = { c -> followed = if (c.id in followed) followed - c.id else followed + c.id },
                        onRetryEvents = {}, onApply = {},
                    )
                }
                "settings", "settings-dark", "settings-prompt" -> {
                    var themeMode by remember { mutableStateOf(if (stage.endsWith("dark")) com.good4.core.presentation.ThemeMode.DARK else com.good4.core.presentation.ThemeMode.AUTO) }
                    Good4Theme(darkTheme = stage.endsWith("dark")) {
                    var name by remember { mutableStateOf("Ahmet Can Kılınç") }
                    var faculty by remember { mutableStateOf("Mühendislik Fakültesi") }
                    var major by remember { mutableStateOf(if (stage == "settings-prompt") "" else "Bilgisayar Mühendisliği") }
                    var year by remember { mutableStateOf(if (stage == "settings-prompt") "" else "3. Sınıf") }
                    var analyticsOn by remember { mutableStateOf(true) }
                    com.good4.user.presentation.accountsettings.AccountSettingsPage(
                        themeMode = themeMode, onThemeMode = { themeMode = it }, profileTitle = "Profil Bilgileri",
                        nameField = com.good4.user.presentation.accountsettings.SettingsFieldUi("Ad Soyad", name, { name = it }),
                        choices = listOf(
                            com.good4.user.presentation.accountsettings.SettingsChoiceUi("Üniversite", "Akdeniz Üniversitesi", "Üniversite seç", listOf("Akdeniz Üniversitesi"), {}),
                            com.good4.user.presentation.accountsettings.SettingsChoiceUi("Fakülte", faculty, "Fakülte seç", listOf("Mühendislik Fakültesi", "Fen Fakültesi", "Hukuk Fakültesi"), { faculty = it }),
                            com.good4.user.presentation.accountsettings.SettingsChoiceUi("Bölüm", major, "Bölüm seç", listOf("Bilgisayar Mühendisliği", "Makine Mühendisliği"), { major = it }),
                            com.good4.user.presentation.accountsettings.SettingsChoiceUi("Sınıf", year, "Sınıf seç", listOf("1. Sınıf", "2. Sınıf", "3. Sınıf", "4. Sınıf"), { year = it }),
                        ),
                        academicHint = if (stage == "settings-prompt") "Ders programını görmek için fakülte, bölüm ve sınıfını seçip kaydet." else null,
                        phoneField = null, editable = true, saving = false, onSave = {}, campusTest = null,
                        passwordReset = com.good4.user.presentation.accountsettings.PasswordResetUi(true, false, 0, {}),
                        analytics = com.good4.user.presentation.accountsettings.AnalyticsSettingUi(analyticsOn, { analyticsOn = it }, null),
                        onTerms = {}, onPrivacyPolicy = {}, onKvkk = {}, onDeleteAccount = {}, onBack = {},
                    )
                    }
                }
                "profile", "profile-dark", "profile-manager", "profile-manager-dark" -> Good4Theme(darkTheme = stage.endsWith("dark")) {
                    val manager = stage.startsWith("profile-manager")
                    com.good4.student.presentation.profile.StudentProfilePage(
                        loading = false, name = "Ahmet Can Kılınç", email = "ahmet.kilinc@ogr.akdeniz.edu.tr", communityManager = manager,
                        facts = if (manager) listOf(
                            com.good4.student.presentation.profile.ProfileFactUi("Topluluk", "Yazılım Topluluğu"),
                            com.good4.student.presentation.profile.ProfileFactUi("Üniversite", "Akdeniz Üniversitesi"),
                        ) else listOf(
                            com.good4.student.presentation.profile.ProfileFactUi("Üniversite", "Akdeniz Üniversitesi"),
                            com.good4.student.presentation.profile.ProfileFactUi("Fakülte", "Mühendislik Fakültesi"),
                            com.good4.student.presentation.profile.ProfileFactUi("Bölüm", "Bilgisayar Mühendisliği"),
                            com.good4.student.presentation.profile.ProfileFactUi("Sınıf", "3. sınıf"),
                        ),
                        onBack = {}, onMyEvents = {}, onStaffCode = {}, onAccountSettings = {},
                        onWebPanel = if (manager) ({}) else null, onLogout = {},
                    )
                }
                "closet", "closet-dark", "closet-listing", "closet-listing-dark", "closet-listing-mine", "closet-offer",
                "closet-new", "closet-new-dark", "closet-chat", "closet-chat-dark", "closet-inbox", "closet-mine" -> Good4Theme(darkTheme = stage.endsWith("dark")) {
                    val iso = { ago: Long -> kotlinx.datetime.Instant.fromEpochSeconds(kotlinx.datetime.Clock.System.now().epochSeconds - ago).toString() }
                    val me = com.good4.campuscloset.MarketMe(eduVerified = true, campusAccessAllowed = true, termsAccepted = true, universityName = "Akdeniz Üniversitesi", unreadCount = 2)
                    fun l(id: String, title: String, price: Int, cat: String, cond: String, ago: Long, status: String = "published", mine: Boolean = false, fav: Boolean = false) =
                        com.good4.campuscloset.MarketListing(id = id, title = title, price = price, category = cat, condition = cond, sellerName = "Elif Yıldız", universityName = "Akdeniz Üniversitesi", status = status, publishedAt = iso(ago), createdAt = iso(ago), isMine = mine, isFavorite = fav,
                            description = "İki dönem kullandım, temiz ve çalışıyor. Kampüste elden teslim ederim; Merkez Kütüphane önünde buluşabiliriz.", expiresAt = iso(-12 * 86400), renewsLeft = 2)
                    val listings = listOf(
                        l("1", "Kışlık mont, M beden", 450, "clothing", "likeNew", 40 * 60, fav = true),
                        l("2", "Calculus kitabı (Thomas)", 200, "books", "good", 3 * 3600),
                        l("3", "Masa lambası", 0, "dorm", "good", 26 * 3600),
                        l("4", "Kablosuz kulaklık", 900, "electronics", "likeNew", 2 * 86400, status = "reserved"),
                        l("5", "Basketbol topu", 150, "sports", "fair", 3 * 86400),
                        l("6", "Akustik gitar", 1800, "hobby", "good", 4 * 86400),
                    )
                    when (stage.removeSuffix("-dark")) {
                        "closet" -> com.good4.campuscloset.CampusClosetFeedPage(
                            state = com.good4.campuscloset.CampusClosetFeedState(isLoading = false, me = me, listings = listings),
                            codeSentTo = null, pushCard = {}, onBack = {}, onOpenFavorites = {}, onOpenMyListings = {}, onOpenInbox = {}, onNewListing = {},
                            onOpenListing = {}, onVerify = {}, onSelectCategory = {}, onQueryChange = {}, onToggleFavorite = {}, onLoadMore = {}, onRetry = {}, onAcceptTerms = {},
                        )
                        "closet-listing", "closet-listing-mine", "closet-offer" -> {
                            val mine = stage == "closet-listing-mine"
                            com.good4.campuscloset.CampusClosetListingPage(
                                state = com.good4.campuscloset.CampusClosetListingState(isLoading = false, detail = com.good4.campuscloset.MarketListingDetail(me = me, listing = listings[0].copy(isMine = mine, expiresAt = if (mine) iso(-5 * 86400) else null), sameCampus = true)),
                                onBack = {}, onToggleFavorite = {}, onReport = { _, _ -> }, onVerify = {}, onMessage = {}, onOffer = {}, onStatus = {}, onRenew = {},
                                onBeginPriceEdit = {}, onEditPrice = {}, onEditFree = {}, onDismissPriceEdit = {}, onSavePriceEdit = {},
                                initialSheet = if (stage == "closet-offer") "offer" else null,
                            )
                        }
                        "closet-new" -> {
                            var state by remember { mutableStateOf(com.good4.campuscloset.CampusClosetNewListingState(category = "books", condition = "good", title = "Calculus kitabı", priceText = "200")) }
                            com.good4.campuscloset.CampusClosetNewListingContent(
                                state = state, onBack = {}, onOpenMyListings = {}, onCategory = { state = state.copy(category = it) }, onCondition = { state = state.copy(condition = it) },
                                onTitle = { state = state.copy(title = it) }, onDescription = { state = state.copy(description = it) }, onPrice = { state = state.copy(priceText = it) },
                                onFree = { state = state.copy(isFree = it) }, onAddPhoto = {}, onRemovePhoto = {}, onError = {}, onSubmit = {},
                            )
                        }
                        "closet-chat" -> {
                            val conversation = com.good4.campuscloset.MarketConversation(id = "1_x", listingId = "1", listingTitle = "Kışlık mont, M beden", listingPrice = 450, role = "seller", otherName = "Mert Aydın", status = "open",
                                offer = com.good4.campuscloset.MarketOffer(15, 383, "pending"))
                            fun m(id: String, mine: Boolean, text: String, ago: Long, type: String = "text", pct: Int? = null, price: Int? = null) =
                                com.good4.campuscloset.MarketMessage(id, mine, type, text, pct, price, iso(ago))
                            com.good4.campuscloset.CampusClosetChatContent(
                                conversationId = "1_x",
                                state = com.good4.campuscloset.CampusClosetChatState(isLoading = false, conversation = conversation, messages = listOf(
                                    m("a", false, "Merhaba, mont hâlâ satılık mı?", 50 * 60),
                                    m("b", true, "Merhaba, evet duruyor.", 48 * 60),
                                    m("c", true, "Yarın öğlen kütüphane önünde buluşabiliriz.", 47 * 60),
                                    m("d", false, "Süper, bir de fiyatta biraz esneyebilir misin?", 20 * 60),
                                    m("e", false, "", 19 * 60, type = "offer", pct = 15, price = 383),
                                )),
                                onBack = {}, onOpenListing = {}, onDraftChange = {}, onMeetingPoint = {}, onSend = {}, onOffer = {}, onRespondOffer = {}, onReport = { _, _ -> }, onBlock = {},
                            )
                        }
                        "closet-inbox" -> com.good4.campuscloset.CampusClosetInboxContent(
                            com.good4.campuscloset.CampusClosetInboxState(isLoading = false, conversations = listOf(
                                com.good4.campuscloset.MarketConversation("1_x", "1", "Kışlık mont, M beden", "", 450, "seller", "Mert Aydın", "Süper, bir de fiyatta biraz esneyebilir misin?", iso(19 * 60), false, 2, offer = com.good4.campuscloset.MarketOffer(15, 383, "pending")),
                                com.good4.campuscloset.MarketConversation("2_y", "2", "Calculus kitabı (Thomas)", "", 200, "buyer", "Zeynep Kaya", "Tamam, yarın 12.00'de görüşürüz.", iso(5 * 3600), true, 0),
                                com.good4.campuscloset.MarketConversation("3_z", "3", "Masa lambası", "", 0, "seller", "Can Demir", "Hâlâ duruyor mu?", iso(2 * 86400), false, 0),
                            )),
                            onBack = {}, onOpenChat = {}, onRetry = {},
                        )
                        "closet-mine" -> com.good4.campuscloset.CampusClosetMyListingsContent(
                            com.good4.campuscloset.CampusClosetMyListingsState(isLoading = false, listings = listOf(
                                listings[0].copy(isMine = true, expiresAt = iso(-2 * 86400)),
                                listings[1].copy(isMine = true, status = "pending"),
                                listings[2].copy(isMine = true, status = "rejected", rejectReason = "Fotoğraf ürünü net göstermiyor."),
                            )),
                            onBack = {}, onOpenListing = {}, onRetry = {}, onUpdateStatus = { _, _ -> },
                        )
                    }
                }
                "discounts", "discounts-dark", "discounts-detail", "discounts-code", "discounts-empty" -> Good4Theme(darkTheme = stage.endsWith("dark")) {
                    val now = kotlinx.datetime.Clock.System.now().epochSeconds
                    fun d(id: String, biz: String, title: String, pct: Int, days: Int, cond: String) = com.good4.discounts.Discount(id, com.good4.discounts.BusinessDiscountDto(
                        businessName = biz, title = title, conditions = cond, discountValue = pct, startsAt = now - 5 * 86400, endsAt = now + days * 86400, mapsUrl = "https://maps.example.com"))
                    val list = if (stage == "discounts-empty") emptyList() else listOf(
                        d("1", "b'bowl", "Tüm bowl menülerde", 15, 12, "Öğrenci kimliği ile, menü ve içeceklerde geçerlidir. Başka kampanyalarla birleştirilemez."),
                        d("2", "Kampüs Kahve", "Sıcak kahvelerde", 20, 3, "Sıcak kahvelerde geçerlidir."),
                        d("3", "Kitap Durağı", "Ders kitapları ve kırtasiye", 10, 30, "Kırtasiye ve ders kitaplarında geçerlidir."),
                        d("4", "FitLife Spor Salonu", "Aylık üyelikte öğrenci indirimi", 25, 45, "Aylık üyelikte geçerlidir."),
                    )
                    val selected = if (stage == "discounts-detail" || stage == "discounts-code") list.first() else null
                    com.good4.discounts.DiscountsContent(
                        com.good4.discounts.DiscountState(discounts = list, selected = selected,
                            code = if (stage == "discounts-code") "4827" else null, seconds = if (stage == "discounts-code") 562 else 0),
                        {}, {}, {}, {}, {}, {},
                    )
                }
                "schedule", "schedule-dark", "schedule-empty", "calendar", "calendar-dark", "menu", "menu-dark" -> Good4Theme(darkTheme = stage.endsWith("dark")) {
                    val today = kotlinx.datetime.Clock.System.now().toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault()).date
                    when (stage.removeSuffix("-dark")) {
                        "schedule", "schedule-empty" -> {
                            fun e(day: com.good4.schedule.domain.ScheduleDay, s: String, en: String, code: String, name: String, room: String, who: String, type: String = "Teorik") =
                                com.good4.schedule.domain.ScheduleEntry(day, s, en, code, name, who, room, type)
                            val entries = if (stage == "schedule-empty") emptyList() else com.good4.schedule.domain.ScheduleDay.entries.take(5).flatMapIndexed { i, d ->
                                listOf(
                                    e(d, "08:30", "10:20", "BİL 30${i + 1}", listOf("Veritabanı Sistemleri", "İşletim Sistemleri", "Bilgisayar Ağları", "Yazılım Mühendisliği", "Algoritma Analizi")[i], "D-20${i + 1}", "Dr. Öğr. Üyesi Ayşe Demir"),
                                    e(d, "10:30", "12:20", "BİL 31${i + 1}", listOf("Mobil Programlama", "Makine Öğrenmesi", "Bilgisayar Grafiği", "Web Programlama", "Sayısal Analiz")[i], "Lab-${i + 1}", "Doç. Dr. Mehmet Kaya", "Uygulama"),
                                    e(d, "13:30", "16:20", "BİL 32${i + 1}", listOf("Gömülü Sistemler", "Veri Madenciliği", "Bilgi Güvenliği", "Proje Yönetimi", "Mesleki İngilizce")[i], "Amfi 2", "Prof. Dr. Ali Yılmaz"),
                                )
                            }
                            com.good4.schedule.presentation.ClassSchedulePage(
                                schedule = com.good4.schedule.domain.ClassSchedule("Mühendislik Fakültesi", "Bilgisayar Mühendisliği", "3. sınıf", "2026–2027", "Güz", "", 1, "https://example.com", entries),
                                isLoading = false, today = today, selectedDate = today, onSelectDate = {}, selectedSection = "Tümü", onSelectSection = {},
                                showProfileHint = false, showProfileButton = false, onOpenProfile = {}, onSelectProfile = {}, onOpenSource = {}, onBack = {},
                            )
                        }
                        "calendar" -> {
                            val m = "${today.year}-${today.monthNumber.toString().padStart(2, '0')}"
                            fun c(id: String, title: String, s: Int, e: Int, fac: String = "Genel", desc: String = "") =
                                com.good4.calendar.AcademicCalendarEvent(id, title, desc, "$m-${s.toString().padStart(2, '0')}", "$m-${e.toString().padStart(2, '0')}", fac, "Akademik", "2026-2027")
                            com.good4.calendar.AcademicCalendarPage(
                                com.good4.calendar.AcademicCalendarState(loading = false, events = listOf(
                                    c("1", "Ders ekleme-bırakma haftası", 1, 5),
                                    c("2", "Ara sınav notlarının ilanı", 7, 7, desc = "Notlar OBS üzerinden ilan edilir."),
                                    c("3", "Mazeret sınavı başvuruları", 9, 11, fac = "Mühendislik Fakültesi"),
                                    c("4", "Güz yarıyılı derslerinin sonu", 25, 25),
                                    c("5", "Yarıyıl sonu sınavları", 28, 31, desc = "Sınav programı bölüm sayfalarında yayımlanır."),
                                )),
                                today = today, onRetry = {}, onBack = {},
                            )
                        }
                        "menu" -> {
                            val d = today.toString()
                            com.good4.dining.presentation.DailyMenuScreen(
                                state = com.good4.dining.presentation.AkdenizDiningMenuState(
                                    loadedDate = d, isLoading = false,
                                    menu = com.good4.dining.domain.AkdenizDiningMenu("", d, d, listOf(com.good4.dining.domain.AkdenizDiningMenuDay(d, "", listOf("Mercimek çorbası", "Tavuk sote", "Bulgur pilavı", "Cacık"), 1120))),
                                    kykDay = com.good4.dining.domain.KykMenuDay(d, listOf("Haşlanmış yumurta", "Beyaz peynir, zeytin", "Domates, salatalık", "Çay"), listOf("Ezogelin çorbası", "Fırında köfte", "Pirinç pilavı", "Ayran")),
                                    ratings = mapOf(com.good4.dining.domain.DailyMeal.CAFETERIA to com.good4.dining.domain.MealRating(good = 64, okay = 22, bad = 9, myVote = com.good4.dining.domain.MealVote.GOOD)),
                                ),
                                initialMeal = com.good4.dining.domain.DailyMeal.KYK_BREAKFAST, onRefreshIfDayChanged = {}, onRate = { _, _ -> },
                                onDismissRatingError = {}, onRetryRatings = {}, onBackClick = {},
                            )
                        }
                    }
                }
                "social", "social-dark", "social-mine", "social-detail", "social-detail-dark", "social-detail-mine", "social-create-type", "social-create",
                "social-create-dark", "social-requests", "social-inbox", "social-chat", "social-chat-dark" -> Good4Theme(darkTheme = stage.endsWith("dark")) {
                    val now = kotlinx.datetime.Clock.System.now()
                    val at = { hours: Int -> (now + kotlin.time.Duration.parse("${hours}h")).toString() }
                    val ago = { minutes: Int -> (now - kotlin.time.Duration.parse("${minutes}m")).toString() }
                    val me = com.good4.social.SocialMe(enabled = true, eduVerified = true, termsAccepted = true, universityName = "Akdeniz Üniversitesi",
                        shownName = "Can K.", maskedName = "C.. K..", unreadCount = 2, pendingRequestCount = 2)
                    fun a(id: String, kind: String, type: String, title: String, inHours: Int, cap: Int, joined: Int, mine: Boolean = false, level: String? = null, game: String? = null) =
                        com.good4.social.SocialActivity(id = id, kind = kind, type = type, title = title, startsAt = at(inHours), capacity = cap, acceptedCount = joined,
                            spotsLeft = cap - joined, organizerName = "Elif Y.", universityName = "Akdeniz Üniversitesi", status = "open", isMine = mine, level = level, game = game,
                            note = "Kortu ayırttım, raketin yoksa bende yedek var. Maçtan sonra kafede oturabiliriz.", pendingCount = if (mine) 2 else 0)
                    val acts = listOf(
                        a("1", "sport", "tennis", "Cumartesi akşamı tenis", 30, 3, 1, level = "beginner"),
                        a("2", "social", "coffee", "Sınav sonrası kahve", 3, 4, 2),
                        a("3", "sport", "basketball", "3'e 3 basket", 6, 5, 4),
                        a("4", "social", "board-games", "Perşembe akşamı okey", 50, 3, 1, game = "okey"),
                        a("5", "sport", "running", "Sahilde sabah koşusu", 64, 6, 2),
                        a("6", "social", "cinema", "Pazar sineması", 80, 3, 0),
                    )
                    val conv = com.good4.social.SocialConversation(id = "c1", activityId = "1", activityTitle = "Cumartesi akşamı tenis", activityKind = "sport", activityType = "tennis",
                        otherName = "Elif Y.", lastMessageText = "Tamam, 18.45'te kortun önündeyim", lastMessageAt = ago(4), unread = 2)
                    when (stage.removeSuffix("-dark")) {
                        "social", "social-mine" -> com.good4.social.SocialContent(
                            state = com.good4.social.SocialHomeState(isLoading = false, me = me, activities = acts,
                                mine = com.good4.social.SocialMine(
                                    organized = listOf(acts[0].copy(isMine = true, pendingCount = 2)),
                                    joined = listOf(com.good4.social.SocialJoined(acts[1], "accepted", "c2"), com.good4.social.SocialJoined(acts[3], "pending")),
                                )),
                            tab = if (stage == "social-mine") 1 else 0, onTab = {}, onBack = {}, onOpenActivity = {}, onCreate = {}, onOpenInbox = {}, onOpenChat = {},
                            onSelectKind = {}, onLoadMore = {}, onRetry = {}, onRetryMine = {}, onAcceptTerms = { _, _ -> },
                            onUpdateProfile = { _, _, _ -> }, onProfilePhotoError = {},
                        )
                        "social-detail", "social-detail-mine" -> {
                            val mine = stage == "social-detail-mine"
                            com.good4.social.SocialActivityContent(
                                state = com.good4.social.SocialActivityState(isLoading = false, detail = com.good4.social.SocialActivityDetail(
                                    me = me, activity = acts[0].copy(isMine = mine, pendingCount = if (mine) 2 else 0), sameCampus = true)),
                                onBack = {}, onNote = {}, onJoin = {}, onWithdraw = {}, onOpenRequests = {}, onOpenChat = {}, onCancel = {}, onReport = { _, _ -> },
                            )
                        }
                        "social-create-type", "social-create" -> {
                            val start = (now + kotlin.time.Duration.parse("30h")).toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault())
                            val today = now.toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault()).date
                            com.good4.social.SocialCreateContent(
                                state = com.good4.social.SocialCreateState(kind = "sport", type = if (stage == "social-create-type") null else "tennis",
                                    date = start.date, hour = 18, minute = 30, level = "beginner", capacity = 3),
                                generatedTitle = com.good4.social.generatedTitle(start.date, 18, "tennis"),
                                quickDates = listOf(today, today.plus(kotlinx.datetime.DatePeriod(days = 1))),
                                onBack = {}, onClose = {}, onSelectKind = {}, onSelectType = {}, onTitle = {}, onNote = {}, onDate = {},
                                onTime = { _, _ -> }, onLevel = {}, onGame = {}, onCapacity = {}, onSubmit = {},
                            )
                        }
                        "social-requests" -> com.good4.social.SocialRequestsContent(
                            com.good4.social.SocialRequestsState(isLoading = false, list = com.good4.social.SocialRequestList(acts[0].copy(isMine = true), listOf(
                                com.good4.social.SocialJoinRequest("u1", "Mert A.", note = "Haftada iki oynuyorum, seviye olarak uyarım.", status = "pending", createdAt = ago(35)),
                                com.good4.social.SocialJoinRequest("u2", "Zeynep K.", status = "pending", createdAt = ago(180)),
                                com.good4.social.SocialJoinRequest("u3", "Elif Y.", status = "accepted", createdAt = ago(600), conversationId = "c1"),
                            ))),
                            onBack = {}, onOpenChat = {}, onRespond = { _, _ -> },
                        )
                        "social-inbox" -> com.good4.social.SocialInboxContent(
                            com.good4.social.SocialInboxState(isLoading = false, inbox = com.good4.social.SocialInbox(2, listOf(
                                conv,
                                conv.copy(id = "c2", activityTitle = "Sınav sonrası kahve", activityKind = "social", activityType = "coffee", otherName = "Mert A.",
                                    lastMessageText = "Kütüphane kafede görüşürüz", lastMessageAt = ago(180), unread = 0),
                                conv.copy(id = "c3", activityTitle = "Perşembe akşamı okey", activityKind = "social", activityType = "board-games", otherName = "Zeynep K.",
                                    lastMessageText = "Taşları ben getiririm", lastMessageAt = ago(1600), unread = 0),
                            ))),
                            onBack = {}, onOpenChat = {}, onRetry = {},
                        )
                        "social-chat" -> com.good4.social.SocialChatContent(
                            com.good4.social.SocialChatState(isLoading = false, conversation = conv, messages = listOf(
                                com.good4.social.SocialMessage("m0", type = "system", text = "İsteğin kabul edildi", createdAt = ago(90)),
                                com.good4.social.SocialMessage("m1", mine = false, text = "Selam! Cumartesi için kortu ayırttım 🎾", createdAt = ago(80)),
                                com.good4.social.SocialMessage("m2", mine = false, text = "Raketin var mı?", createdAt = ago(79)),
                                com.good4.social.SocialMessage("m3", mine = true, text = "Var, top da getiririm", createdAt = ago(40)),
                                com.good4.social.SocialMessage("m4", mine = true, text = "Kaçta buluşalım?", createdAt = ago(39)),
                                com.good4.social.SocialMessage("m5", mine = false, text = "Tamam, 18.45'te kortun önündeyim", createdAt = ago(4)),
                            ), draft = ""),
                            onBack = {}, onOpenActivity = {}, onDraftChange = {}, onSend = {}, onReport = { _, _ -> }, onBlock = {}, onUnblock = {},
                        )
                    }
                }
                "notifications", "notifications-dark", "notifications-empty", "notifications-detail", "notifications-prefs" -> Good4Theme(darkTheme = stage.endsWith("dark")) {
                    val now = kotlinx.datetime.Clock.System.now().epochSeconds
                    fun n(id: String, kind: String, title: String, body: String, ago: Long, read: Boolean) =
                        com.good4.notification.StudentNotification(id, com.good4.notification.NotificationDto(kind = kind, title = title, body = body, eventId = "e-$id", createdAt = now - ago, readAt = if (read) now else 0L))
                    val items = if (stage == "notifications-empty") emptyList() else listOf(
                        n("1", "eventReminder", "Yarın: Kariyer Sohbetleri", "Kayıtlı olduğun etkinlik yarın 19.00'da Mühendislik Amfi 2'de. Biletin uygulamada hazır.", 20 * 60, false),
                        n("2", "eventSeatOpened", "Yer açıldı", "Bekleme listesinde olduğun Satranç Turnuvası'nda sana yer ayrıldı. 2 saat içinde onayla.", 3 * 3600, false),
                        n("3", "event", "Yazılım Topluluğu yeni etkinlik paylaştı", "Kotlin Multiplatform atölyesi: 12 Aralık Cumartesi, 14.00.", 26 * 3600, true),
                        n("4", "eventCancelled", "Etkinlik iptal edildi", "Fotoğraf yürüyüşü hava koşulları nedeniyle iptal edildi.", 28 * 3600, true),
                        n("5", "announcement", "Good4 duyurusu", "Askıda yemek bu hafta 3 kampüste daha başladı.", 4 * 86400, true),
                        n("6", "coupon", "Yeni topluluk kuponu", "b'bowl'da topluluk üyelerine %15 indirim.", 5 * 86400, true),
                    )
                    var selected by remember { mutableStateOf(if (stage == "notifications-detail") items.firstOrNull() else null) }
                    var prefs by remember { mutableStateOf(stage == "notifications-prefs") }
                    var preferences by remember { mutableStateOf(com.good4.notification.NotificationPreferencesDto()) }
                    com.good4.notification.NotificationsPage(
                        supported = true, loading = false, permission = stage == "notifications-empty",
                        notifications = items, error = null, pageError = null, loadingMore = false, hasMore = false,
                        onBack = {}, onSelect = { selected = it }, onMarkAllRead = {}, onDeleteAll = {}, onPreferences = { prefs = true },
                        onSystemSettings = {}, onRetry = {}, onLoadMore = {},
                    )
                    com.good4.notification.NotificationPreferencesSheet(prefs, preferences, true, false, null, { preferences = it }, {}, { prefs = false })
                    com.good4.notification.NotificationDetailSheet(selected, {}, { selected = null }, { selected = null })
                }
                "login", "login-dark", "login-legal" -> Good4Theme(darkTheme = stage.endsWith("dark")) {
                    com.good4.auth.presentation.login.LoginScreen(
                        state = com.good4.auth.presentation.login.LoginState(
                            isLegalAcknowledgementRequired = stage == "login-legal", isUserAgreementAccepted = stage == "login-legal",
                        ),
                        onAction = {},
                    )
                }
                "verify", "verify-dark", "verify-code", "verify-code-dark", "verify-done" -> Good4Theme(darkTheme = stage.endsWith("dark")) {
                    var code by remember { mutableStateOf(if (stage.startsWith("verify-code")) "4827" else "") }
                    val state = com.good4.campuscloset.CampusEmailVerificationState(
                        email = if (stage.startsWith("verify-code") || stage == "verify-done") "20230812345@ogr.akdeniz.edu.tr" else "",
                        sentTo = if (stage.startsWith("verify-code")) "20230812345@ogr.akdeniz.edu.tr" else null,
                        verifiedEmail = if (stage == "verify-done") "20230812345@ogr.akdeniz.edu.tr" else null,
                        code = code, resendSeconds = if (stage.startsWith("verify-code")) 74 else 0,
                    )
                    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.4f))) {
                        Column(
                            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                                .background(com.good4.core.presentation.GatePalette.background, androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                                .padding(horizontal = 16.dp).padding(top = 28.dp, bottom = 40.dp).navigationBarsPadding()
                        ) {
                            com.good4.campuscloset.CampusEmailVerificationCard(state, {}, {}, {}, { code = it }, {})
                        }
                    }
                }
                "register", "register-dark" -> Good4Theme(darkTheme = stage.endsWith("dark")) {
                    com.good4.auth.presentation.register.student.StudentRegisterScreen(
                        state = com.good4.auth.presentation.register.student.StudentRegisterState(fullName = "Ahmet Can", email = "20230812345@ogr.akdeniz.edu.tr"),
                        universities = listOf("Akdeniz Üniversitesi"), educationLevels = listOf("Lisans"), onAction = {},
                    )
                }
                "email-verify", "email-verify-dark" -> Good4Theme(darkTheme = stage.endsWith("dark")) {
                    com.good4.auth.presentation.verify_email.EmailVerificationScreen(
                        state = com.good4.auth.presentation.verify_email.EmailVerificationState(), onAction = {},
                    )
                }
                "register-options" -> Good4Theme {
                    com.good4.auth.presentation.register.RegisterOptionsScreen(onBackClick = {}, onNavigateToStudentRegister = {}, onNavigateToBusinessRegister = {})
                }
                "academic-prompt", "academic-prompt-dark" -> Good4Theme(darkTheme = stage.endsWith("dark")) {
                    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.4f))) {
                        androidx.compose.foundation.layout.Column(
                            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                                .background(com.good4.core.presentation.GatePalette.background, androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                                .padding(top = 24.dp, bottom = 40.dp)
                        ) {
                            com.good4.schedule.presentation.AcademicSelectionPromptContent(
                                missingFields = listOf(com.good4.schedule.presentation.AcademicProfileField.CLASS_YEAR), onOpenSettings = {}, onDismiss = {},
                                modifier = Modifier.padding(horizontal = 24.dp),
                            )
                            Box(Modifier.padding(horizontal = 16.dp).padding(top = 28.dp)) {
                                com.good4.community.ProvideGateType { com.good4.notification.CampusPushPermissionRow(onEnable = {}) }
                            }
                        }
                    }
                }
                "map", "map-dark" -> Good4Theme(darkTheme = stage.endsWith("dark")) {
                    com.good4.campus.presentation.CampusMapScreen(onBackClick = {})
                }
                "edit-home", "edit-home-dark" -> Good4Theme(darkTheme = stage.endsWith("dark")) {
                    val all = listOf(
                        com.good4.student.home.HomeShortcut.COMMUNITIES, com.good4.student.home.HomeShortcut.CLASS_SCHEDULE,
                        com.good4.student.home.HomeShortcut.SOCIAL_ACTIVITIES, com.good4.student.home.HomeShortcut.CAMPUS_CLOSET,
                        com.good4.student.home.HomeShortcut.DISCOUNTS, com.good4.student.home.HomeShortcut.CAMPUS_MAP,
                        com.good4.student.home.HomeShortcut.ACADEMIC_CALENDAR,
                    )
                    var layout by remember { mutableStateOf(com.good4.student.home.HomeLayout(all.take(5).map { it.id }, all.drop(5).map { it.id })) }
                    com.good4.student.presentation.home.EditHomePage(
                        shortcuts = all, layout = layout, accountKey = "demo", communityManager = false,
                        currentLayout = { layout },
                        onMove = { id, toVisible, index -> layout.move(id, toVisible, index)?.also { layout = it } != null },
                        onReset = {}, onBack = {},
                    )
                }
                "home", "home-dark", "home-reservation", "home-quiet" -> Good4Theme(darkTheme = stage.endsWith("dark")) {
                    val quiet = stage == "home-quiet"
                    val meals = listOf(
                        com.good4.student.presentation.home.HomeMealUi(com.good4.dining.domain.DailyMeal.KYK_BREAKFAST, "Kahvaltı", "KYK Yurdu", androidx.compose.material.icons.Icons.Outlined.BakeryDining, listOf("Haşlanmış yumurta", "Beyaz peynir", "Zeytin", "Domates", "Çay"), "Menü yok"),
                        com.good4.student.presentation.home.HomeMealUi(com.good4.dining.domain.DailyMeal.CAFETERIA, "Öğle Yemeği", "Merkezi Yemekhane", androidx.compose.material.icons.Icons.Outlined.Restaurant, listOf("Mercimek çorbası", "Tavuk sote", "Pirinç pilavı", "Ayran"), "Menü yok"),
                        com.good4.student.presentation.home.HomeMealUi(com.good4.dining.domain.DailyMeal.KYK_DINNER, "Akşam Yemeği", "KYK Yurdu", androidx.compose.material.icons.Icons.Outlined.DinnerDining, listOf("Ezogelin çorbası", "Kuru fasulye", "Bulgur pilavı", "Cacık"), "Menü yok"),
                    )
                    val shortcuts = listOf(
                        com.good4.student.home.HomeShortcut.COMMUNITIES, com.good4.student.home.HomeShortcut.CLASS_SCHEDULE,
                        com.good4.student.home.HomeShortcut.SOCIAL_ACTIVITIES, com.good4.student.home.HomeShortcut.CAMPUS_CLOSET,
                        com.good4.student.home.HomeShortcut.DISCOUNTS, com.good4.student.home.HomeShortcut.CAMPUS_MAP,
                        com.good4.student.home.HomeShortcut.ACADEMIC_CALENDAR,
                    ).map { com.good4.student.presentation.home.HomeShortcutUi(it, badge = if (it == com.good4.student.home.HomeShortcut.CAMPUS_CLOSET && !quiet) 3 else 0) }
                    com.good4.student.presentation.home.StudentHomePage(
                        welcomeName = "Ahmet", hasUnseenNotifications = !quiet,
                        weather = com.good4.student.presentation.home.HomeWeatherUi("21°", "Güneşli"),
                        campusPhoto = com.good4.product.presentation.product_list.views.currentCampusPhoto(rainy = false),
                        meals = meals, initialMeal = com.good4.dining.domain.DailyMeal.CAFETERIA,
                        banners = if (quiet) emptyList() else listOf(
                            com.good4.config.domain.HomeBanner("http://127.0.0.1:8765/test3.jpg", "Kampüs Kafe", "", "", ""),
                            com.good4.config.domain.HomeBanner("http://127.0.0.1:8765/test2.jpg", "Kitapçı", "", "", ""),
                        ),
                        shortcuts = shortcuts, communityManager = false,
                        reservation = if (stage == "home-reservation") com.good4.student.presentation.home.HomeReservationUi("Tavuk dürüm menü", "4827", "12 dk 40 sn kaldı") else null,
                        onNotifications = {}, onProfile = {}, onMeal = {}, onBanner = {}, onShortcut = {}, onEditShortcuts = {}, onReservation = {},
                    )
                }
                "v2" -> {
                    // The page V2 community managers actually see (CommunityManagerFlow → ManagerEventPage).
                    val payload = eventTicketPayload(communityId, entry.id, ayse.ticketToken)
                    LaunchedEffect(Unit) {
                        delay(3000); scan(payload)
                        delay(4000); scan(payload)
                    }
                    ManagerEventPage(
                        entry = entry, now = eventNow(),
                        state = CommunityState(
                            registrationsByEntry = mapOf(entry.id to registrations),
                            attendanceByEntry = mapOf(entry.id to attendance),
                            admissionMessage = message, error = error,
                        ),
                        onBack = {}, onEdit = {}, onPublish = {}, onCancelEvent = {},
                        onScanned = ::scan, onError = { error = it }, onDismissMessage = { message = null; error = null },
                    )
                }
                else -> {
                    val payload = eventTicketPayload(communityId, entry.id, ayse.ticketToken)
                    LaunchedEffect(Unit) {
                        delay(3000); scan(payload)
                        delay(4000); scan(payload)
                    }
                    EventAdmissionScreen(
                        entry, registrations, attendance, busy = false, message = message, error = error,
                        onDismiss = {}, onScanned = ::scan, onError = { error = it }, onAdmit = { _, _ -> },
                    )
                }
            }
        }
    }
}
