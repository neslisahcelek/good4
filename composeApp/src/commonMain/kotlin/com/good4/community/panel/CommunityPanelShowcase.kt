package com.good4.community.panel

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.good4.community.Community
import com.good4.community.CommunityDto
import com.good4.community.CommunityEntry
import com.good4.community.CommunityEntryDto
import com.good4.community.CommunityEventsPage
import com.good4.community.EventCounts
import com.good4.community.EventsTab
import com.good4.community.eventNow
import com.good4.core.presentation.Good4Theme
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus

/**
 * Debug-only demo of the community panel with sample data (no sign-in, no network).
 * iOS debug builds open it with `-communityPanelShowcase <overview|events|quiz|coupons|community|invite>`,
 * with "-dark" appended for the dark theme. The dock switches tabs.
 */
@Composable
fun CommunityPanelShowcase(stage: String) {
    val dark = stage.endsWith("-dark")
    val start = when (stage.removeSuffix("-dark")) {
        "events" -> PanelTab.EVENTS
        "quiz" -> PanelTab.QUIZ
        "coupons" -> PanelTab.COUPONS
        "community", "invite" -> PanelTab.COMMUNITY
        else -> PanelTab.OVERVIEW
    }
    val base = stage.removeSuffix("-dark")
    if (base == "coupon-new" || base == "coupon-qr") {
        Good4Theme(darkTheme = dark) {
            CouponAtVenueFlow(
                communityName = "Akdeniz Yazılım ve Teknoloji",
                initialDraft = if (base == "coupon-qr") DealDraft(item = "Filtre kahve") else DealDraft(),
                startOnQr = base == "coupon-qr", simulatedSignUpMillis = 5000, onClose = {},
            )
        }
        return
    }
    Good4Theme(darkTheme = dark) {
        var tab by remember { mutableStateOf(start) }
        var eventsTab by remember { mutableStateOf(EventsTab.UPCOMING) }
        var inviting by remember { mutableStateOf(stage.startsWith("invite")) }
        var addingCoupon by remember { mutableStateOf(false) }
        val now = remember { eventNow() }
        val sample = remember { PanelSample.build(now) }
        Box(Modifier.fillMaxSize()) {
            CommunityPanelShell(tab, onTab = { tab = it }) {
                when (tab) {
                    PanelTab.OVERVIEW -> PanelOverviewPage(
                        state = sample.overview, now = now, onSwitchToStudent = {},
                        onOpenGate = {}, onOpenEvent = {}, onAnnounce = {},
                        onNewEvent = { tab = PanelTab.EVENTS }, onStartQuiz = { tab = PanelTab.QUIZ },
                        onNewCoupon = { addingCoupon = true }, onInvite = { tab = PanelTab.COMMUNITY; inviting = true },
                        onSeeAllEvents = { tab = PanelTab.EVENTS }, showSampleNote = true,
                    )
                    PanelTab.EVENTS -> CommunityEventsPage(
                        community = sample.community, followerCount = sample.overview.followers, monthlyArrivals = 214,
                        now = now, events = sample.events, counts = sample.overview.counts, tab = eventsTab,
                        canLoadMore = false, onTab = { eventsTab = it }, onBack = null, onPreviewStudent = null,
                        onOpenEvent = {}, onCreateEvent = {}, onLoadMore = {},
                    )
                    PanelTab.QUIZ -> PanelQuizPage(sample.community, sample.quizzes, {}, {}, {}, {}, showSampleNote = true)
                    PanelTab.COUPONS -> PanelCouponsPage(sample.community, sample.coupons, {}, { addingCoupon = true }, {}, showSampleNote = true)
                    PanelTab.COMMUNITY -> PanelCommunityPage(
                        community = sample.community, followers = sample.overview.followers, members = sample.members,
                        canManageTeam = true, onSwitchToStudent = {}, onEditProfile = {}, onInvite = { inviting = true },
                        onOpenMember = {}, onStudentPreview = {}, onWebPanel = {}, onAccountSettings = {}, onSignOut = {},
                        showSampleNote = true,
                    )
                }
            }
            PanelInviteSheet(visible = inviting, onCreate = { inviting = false }, onDismiss = { inviting = false })
            if (addingCoupon) CouponAtVenueFlow(sample.community.data.name, simulatedSignUpMillis = 5000, onClose = { addingCoupon = false })
        }
    }
}

private class PanelSample(
    val community: Community,
    val events: List<CommunityEntry>,
    val overview: PanelOverview,
    val quizzes: List<PanelQuiz>,
    val coupons: List<PanelCoupon>,
    val members: List<PanelMember>,
) {
    companion object {
        fun build(now: kotlinx.datetime.LocalDateTime): PanelSample {
            val today = now.date
            fun day(offset: Int) = today.plus(offset, DateTimeUnit.DAY).toString()
            val hour = now.hour
            val community = Community(
                "demo-community",
                CommunityDto(
                    name = "Akdeniz Yazılım ve Teknoloji", university = "Akdeniz Üniversitesi",
                    description = "Kampüste yazılım, yapay zekâ ve girişimcilik üzerine söyleşiler, atölyeler ve hackathonlar düzenliyoruz.",
                ),
            )
            // The live event started an hour ago, so the overview shows the door card.
            val live = CommunityEntry(
                "e-live",
                CommunityEntryDto(
                    title = "Yapay Zekâ Söyleşisi", date = day(0), time = "${(hour - 1).coerceAtLeast(0).toString().padStart(2, '0')}:00",
                    endDate = day(0), endTime = "${(hour + 2).coerceAtMost(23).toString().padStart(2, '0')}:00", location = "Merkez Amfi",
                    capacity = 120, status = "published",
                ),
            )
            val upcoming = listOf(
                CommunityEntry("e-1", CommunityEntryDto(title = "Git ve GitHub Atölyesi", date = day(2), time = "14:00", endDate = day(2), endTime = "16:00", location = "Mühendislik B-204", capacity = 40, status = "published")),
                CommunityEntry("e-2", CommunityEntryDto(title = "Kampüs Hackathonu 2026", date = day(6), time = "10:00", endDate = day(7), endTime = "18:00", location = "Kütüphane Salonu", capacity = 150, status = "published")),
                CommunityEntry("e-3", CommunityEntryDto(title = "Kariyer Sohbetleri: Mobil Geliştirme", date = day(9), time = "18:30", endDate = day(9), endTime = "20:00", location = "Merkez Amfi", capacity = 0, status = "published")),
            )
            val drafts = listOf(
                CommunityEntry("e-d", CommunityEntryDto(title = "Yılsonu Buluşması", date = day(20), time = "19:00", endDate = day(20), endTime = "22:00", location = "", status = "draft")),
            )
            val counts = mapOf(
                "e-live" to EventCounts(registered = 86, arrived = 42),
                "e-1" to EventCounts(registered = 31, arrived = 0),
                "e-2" to EventCounts(registered = 112, arrived = 0),
                "e-3" to EventCounts(registered = 18, arrived = 0),
            )
            val overview = PanelOverview(
                community = community, userFirstName = "Deniz", followers = 312, upcomingCount = 4,
                attendance = 1284, activeCoupons = 2, spotlight = live, spotlightCounts = counts["e-live"],
                upcoming = upcoming, counts = counts,
            )
            val quizzes = listOf(
                PanelQuiz("q1", "Yapay Zekâ Kültürü", 12, ready = true, lastPlayed = "28 Kasım", lastPlayers = 54),
                PanelQuiz("q2", "Bilgisayar Tarihi", 10, ready = true, lastPlayed = null, lastPlayers = 0),
                PanelQuiz("q3", "Hackathon Isınma Turu", 4, ready = false, lastPlayed = null, lastPlayers = 0),
            )
            val coupons = listOf(
                PanelCoupon("c1", "Kampüs Kahvecisi", "Filtre kahvede %20 indirim", PanelCouponStatus.LIVE, used = 128, totalLimit = 300, dailyLimit = 40, period = "31 Aralık’a kadar"),
                PanelCoupon("c2", "Kitap Durağı", "Kırtasiyede 50 TL indirim", PanelCouponStatus.LIVE, used = 37, totalLimit = 0, dailyLimit = 0, period = "15 Ocak’a kadar"),
                PanelCoupon("c3", "Lezzet Dürüm", "Dürüm menüde ayran hediye", PanelCouponStatus.PENDING, used = 0, totalLimit = 200, dailyLimit = 25, period = "Ocak ayı boyunca"),
                PanelCoupon("c4", "Kampüs Kahvecisi", "Final haftası 1+1 kurabiye", PanelCouponStatus.ENDED, used = 200, totalLimit = 200, dailyLimit = 0, period = "Haziran 2026"),
            )
            val members = listOf(
                PanelMember("u1", "Deniz Arslan", PanelRole.MANAGER, isYou = true),
                PanelMember("u2", "Selin Aksoy", PanelRole.MANAGER),
                PanelMember("u3", "Can Öztürk", PanelRole.STAFF),
                PanelMember("u4", "Elif Koç", PanelRole.STAFF),
            )
            return PanelSample(community, listOf(live) + upcoming + drafts, overview, quizzes, coupons, members)
        }
    }
}
