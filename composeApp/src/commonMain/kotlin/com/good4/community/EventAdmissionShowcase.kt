package com.good4.community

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
                        com.good4.student.home.HomeShortcut.ACADEMIC_CALENDAR, com.good4.student.home.HomeShortcut.SUSPENDED_MEALS,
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
