package com.good4.community.panel

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.good4.community.Community
import com.good4.community.CommunityEntry
import com.good4.community.DarkPageSystemBars
import com.good4.community.EventCounts
import com.good4.community.GateType
import com.good4.community.ManageFrame
import com.good4.community.PrimaryPill
import com.good4.community.ProvideGateType
import com.good4.community.SheetHeading
import com.good4.community.formatEventTimeRange
import com.good4.community.isLive
import com.good4.community.relativeEventDay
import com.good4.core.presentation.GatePalette
import com.good4.core.presentation.PrimaryGreen
import good4.composeapp.generated.resources.*
import kotlinx.datetime.LocalDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The app home for a community account: managers (and the people they add as managers) land here
 * instead of the student home. Pure UI: every page takes state in and sends taps out.
 */
internal enum class PanelTab(val label: StringResource, val icon: ImageVector) {
    OVERVIEW(Res.string.community_panel_tab_overview, Icons.Rounded.Dashboard),
    EVENTS(Res.string.community_panel_tab_events, Icons.Rounded.Event),
    QUIZ(Res.string.community_panel_tab_quiz, Icons.Rounded.Quiz),
    COUPONS(Res.string.community_panel_tab_coupons, Icons.Rounded.LocalOffer),
    COMMUNITY(Res.string.community_panel_tab_community, Icons.Rounded.Groups),
}

internal enum class PanelRole { MANAGER, STAFF }

internal data class PanelMember(val userId: String, val name: String, val role: PanelRole, val isYou: Boolean = false)

internal enum class PanelCouponStatus { LIVE, PENDING, ENDED }

internal data class PanelCoupon(
    val id: String,
    val business: String,
    val title: String,
    val status: PanelCouponStatus,
    val used: Int,
    val totalLimit: Int,
    val dailyLimit: Int,
    val period: String,
)

internal data class PanelQuiz(
    val id: String,
    val title: String,
    val questionCount: Int,
    val ready: Boolean,
    val lastPlayed: String?,
    val lastPlayers: Int,
)

internal data class PanelOverview(
    val community: Community,
    val userFirstName: String,
    val followers: Int,
    val upcomingCount: Int,
    val attendance: Int,
    val activeCoupons: Int,
    val spotlight: CommunityEntry?,
    val spotlightCounts: EventCounts?,
    val upcoming: List<CommunityEntry>,
    val counts: Map<String, EventCounts>,
)

// ---------------------------------------------------------------- Shell

/** Page content above a floating dock, Luma style: no Material bar, the dock sits over the page. */
@Composable
internal fun CommunityPanelShell(
    tab: PanelTab,
    onTab: (PanelTab) -> Unit,
    content: @Composable () -> Unit,
) {
    if (GatePalette.isDark) DarkPageSystemBars()
    ProvideGateType {
        Box(Modifier.fillMaxSize().background(GatePalette.background)) {
            content()
            // Keeps scrolled content from running under the status bar.
            Box(Modifier.fillMaxWidth().background(GatePalette.background).statusBarsPadding())
            PanelDock(tab, onTab, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** Space a page leaves at its end so the last row clears the dock. */
internal val DockClearance = 112.dp

@Composable
private fun PanelDock(selected: PanelTab, onTab: (PanelTab) -> Unit, modifier: Modifier) {
    Box(
        modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, GatePalette.background.copy(alpha = 0.92f), GatePalette.background)))
            .navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().height(62.dp).clip(RoundedCornerShape(31.dp)).background(GatePalette.dock)
                .border(0.5.dp, GatePalette.stroke, RoundedCornerShape(31.dp)).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PanelTab.entries.forEach { tab ->
                val active = tab == selected
                val tint by animateFloatAsState(if (active) 1f else 0f)
                Column(
                    Modifier.weight(1f).fillMaxHeight().padding(vertical = 6.dp).clip(RoundedCornerShape(24.dp))
                        .background(GatePalette.glass.copy(alpha = GatePalette.glass.alpha * tint)).clickable { onTab(tab) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    val color = if (active) GatePalette.textPrimary else GatePalette.textSecondary
                    Icon(tab.icon, null, tint = color, modifier = Modifier.size(21.dp))
                    Text(
                        stringResource(tab.label), color = color, maxLines = 1,
                        style = GateType.caption.copy(fontSize = 10.5.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium),
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

/** Community mark and name on the left, the student switch on the right. Shared by every tab. */
@Composable
private fun PanelTopLine(community: Community, onSwitchToStudent: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        CommunityMark(community, 26.dp)
        Spacer(Modifier.width(9.dp))
        Text(
            community.data.name, color = GatePalette.textSecondary, style = GateType.label,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        Row(
            Modifier.height(34.dp).clip(CircleShape).background(GatePalette.dock).border(0.5.dp, GatePalette.stroke, CircleShape)
                .clickable(onClick = onSwitchToStudent).padding(start = 10.dp, end = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.SwapHoriz, null, tint = GatePalette.textPrimary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(5.dp))
            Text(stringResource(Res.string.community_panel_student_switch), color = GatePalette.textPrimary, style = GateType.caption.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold))
        }
    }
}

@Composable
private fun CommunityMark(community: Community, size: androidx.compose.ui.unit.Dp) {
    val shape = RoundedCornerShape(size * 0.28f)
    if (community.data.logoUrl.isNotBlank()) {
        coil3.compose.AsyncImage(community.data.logoUrl, null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.size(size).clip(shape))
    } else {
        Box(Modifier.size(size).clip(shape).background(PrimaryGreen), contentAlignment = Alignment.Center) {
            Text(community.data.name.take(1).uppercase(), color = Color.White, fontSize = (size.value * 0.5f).sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun PageTitle(title: String, body: String? = null, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            Text(title, color = GatePalette.textPrimary, style = GateType.display.copy(fontSize = 30.sp, lineHeight = 35.sp, letterSpacing = (-0.7).sp))
            if (body != null) Text(body, color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 4.dp))
        }
        if (action != null) { Spacer(Modifier.width(12.dp)); action() }
    }
}

@Composable
private fun CapsuleButton(label: String, icon: ImageVector?, filled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.height(38.dp).clip(CircleShape)
            .background(if (filled) GatePalette.textPrimary else GatePalette.glass)
            .clickable(onClick = onClick).padding(start = if (icon != null) 11.dp else 15.dp, end = 15.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        val color = if (filled) GatePalette.background else GatePalette.textPrimary
        icon?.let { Icon(it, null, tint = color, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(5.dp)) }
        Text(label, color = color, style = GateType.label.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
    }
}

@Composable
private fun SectionHeading(title: String, trailing: String? = null, onTrailing: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = GatePalette.textPrimary, style = GateType.headline.copy(fontSize = 18.sp), modifier = Modifier.weight(1f))
        if (trailing != null) Text(
            trailing, color = GatePalette.textSecondary, style = GateType.label,
            modifier = Modifier.clip(CircleShape).clickable(onClick = onTrailing).padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun Tag(label: String, color: Color, dot: Boolean = false) {
    Row(
        Modifier.clip(CircleShape).background(color.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot) { Box(Modifier.size(6.dp).clip(CircleShape).background(color)); Spacer(Modifier.width(5.dp)) }
        Text(label, color = color, style = GateType.caption.copy(fontWeight = FontWeight.SemiBold))
    }
}

@Composable
private fun SampleNote() {
    Text(
        stringResource(Res.string.community_panel_sample_data), color = GatePalette.textSecondary.copy(alpha = 0.7f),
        style = GateType.caption, modifier = Modifier.fillMaxWidth().padding(top = 28.dp),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
    )
}

// ---------------------------------------------------------------- Overview

@Composable
internal fun PanelOverviewPage(
    state: PanelOverview,
    now: LocalDateTime,
    onSwitchToStudent: () -> Unit,
    onOpenGate: (CommunityEntry) -> Unit,
    onOpenEvent: (CommunityEntry) -> Unit,
    onAnnounce: (CommunityEntry) -> Unit,
    onNewEvent: () -> Unit,
    onStartQuiz: () -> Unit,
    onNewCoupon: () -> Unit,
    onInvite: () -> Unit,
    onSeeAllEvents: () -> Unit,
    showSampleNote: Boolean = false,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = DockClearance),
    ) {
        item(key = "top") {
            Column(Modifier.statusBarsPadding().padding(top = 12.dp)) {
                PanelTopLine(state.community, onSwitchToStudent)
                PageTitle(stringResource(Res.string.community_panel_greeting, state.userFirstName))
            }
        }
        state.spotlight?.let { event ->
            item(key = "spotlight") {
                Spotlight(event, state.spotlightCounts, now, onOpenGate = { onOpenGate(event) }, onOpen = { onOpenEvent(event) }, onAnnounce = { onAnnounce(event) })
            }
        }
        item(key = "stats") {
            Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Stat(stringResource(Res.string.community_panel_stat_followers), state.followers, Icons.Rounded.Groups, Modifier.weight(1f))
                    Stat(stringResource(Res.string.community_panel_stat_upcoming), state.upcomingCount, Icons.Rounded.Event, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Stat(stringResource(Res.string.community_panel_stat_attendance), state.attendance, Icons.Rounded.ConfirmationNumber, Modifier.weight(1f))
                    Stat(stringResource(Res.string.community_panel_stat_coupons), state.activeCoupons, Icons.Rounded.LocalOffer, Modifier.weight(1f))
                }
            }
        }
        item(key = "actions-title") { SectionHeading(stringResource(Res.string.community_panel_quick_actions)) }
        item(key = "actions") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickAction(stringResource(Res.string.community_panel_action_new_event), Icons.Rounded.Add, onNewEvent, Modifier.weight(1f))
                QuickAction(stringResource(Res.string.community_panel_action_start_quiz), Icons.Rounded.PlayArrow, onStartQuiz, Modifier.weight(1f))
                QuickAction(stringResource(Res.string.community_panel_action_new_coupon), Icons.Rounded.LocalOffer, onNewCoupon, Modifier.weight(1f))
                QuickAction(stringResource(Res.string.community_panel_action_invite), Icons.Rounded.PersonAdd, onInvite, Modifier.weight(1f))
            }
        }
        if (state.upcoming.isNotEmpty()) {
            item(key = "upcoming-title") {
                SectionHeading(stringResource(Res.string.community_panel_upcoming_title), stringResource(Res.string.community_panel_see_all), onSeeAllEvents)
            }
            item(key = "upcoming") {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(GatePalette.glass)) {
                    state.upcoming.forEachIndexed { index, entry ->
                        if (index > 0) Box(Modifier.padding(start = 76.dp).fillMaxWidth().height(0.5.dp).background(GatePalette.stroke))
                        UpcomingRow(entry, state.counts[entry.id], now) { onOpenEvent(entry) }
                    }
                }
            }
        }
        if (showSampleNote) item(key = "sample") { SampleNote() }
    }
}

/** The event that matters right now: the live one with the door button, or the next one coming up. */
@Composable
private fun Spotlight(
    event: CommunityEntry,
    counts: EventCounts?,
    now: LocalDateTime,
    onOpenGate: () -> Unit,
    onOpen: () -> Unit,
    onAnnounce: () -> Unit,
) {
    val data = event.data
    val live = data.isLive(now)
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth().padding(top = 18.dp).clip(shape).background(GatePalette.dock)
            .border(0.5.dp, GatePalette.stroke, shape).clickable(onClick = onOpen).padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (live) Tag(stringResource(Res.string.community_panel_live_now), GatePalette.success, dot = true)
            else Tag(stringResource(Res.string.community_panel_next_up), GatePalette.textSecondary)
            Spacer(Modifier.weight(1f))
            val today = now.date
            val day = relativeEventDay(data.date, today)
            Text(
                if (live) formatEventTimeRange(data) else listOfNotNull(day, data.time.ifBlank { null }).joinToString(" · "),
                color = GatePalette.textSecondary, style = GateType.caption.copy(fontSize = 13.sp),
            )
        }
        Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            com.good4.community.Thumbnail(event, size = 58.dp, corner = 12.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(data.title, color = GatePalette.textPrimary, style = GateType.title.copy(fontSize = 20.sp, lineHeight = 24.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (data.location.isNotBlank()) Text(data.location, color = GatePalette.textSecondary, style = GateType.meta, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            }
        }
        if (counts != null) {
            Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.Bottom) {
                val main = if (live) counts.arrived else counts.registered
                Text("$main", color = GatePalette.textPrimary, style = GateType.display.copy(fontSize = 34.sp, lineHeight = 36.sp, letterSpacing = (-0.8).sp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (live) "/ ${counts.registered} " + stringResource(Res.string.community_panel_inside_count)
                    else (if (data.capacity > 0) "/ ${data.capacity} " else "") + stringResource(Res.string.community_panel_registered_count),
                    color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(bottom = 5.dp),
                )
            }
            val total = if (live) counts.registered else data.capacity
            if (total > 0) {
                val fraction = ((if (live) counts.arrived else counts.registered).toFloat() / total).coerceIn(0f, 1f)
                Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(GatePalette.glassStrong)) {
                    Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(CircleShape).background(if (live) GatePalette.success else GatePalette.textPrimary))
                }
            }
        }
        Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (live) {
                CapsuleButton(stringResource(Res.string.community_panel_open_gate), Icons.Rounded.QrCodeScanner, filled = true, onClick = onOpenGate, modifier = Modifier.weight(1f).height(46.dp))
            } else {
                CapsuleButton(stringResource(Res.string.community_panel_manage_event), null, filled = true, onClick = onOpen, modifier = Modifier.weight(1f).height(46.dp))
            }
            CapsuleButton(stringResource(Res.string.community_panel_announce), Icons.Rounded.Campaign, filled = false, onClick = onAnnounce, modifier = Modifier.height(46.dp))
        }
    }
}

@Composable
private fun Stat(label: String, value: Int, icon: ImageVector, modifier: Modifier) {
    Row(modifier.clip(RoundedCornerShape(18.dp)).background(GatePalette.glass).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text("$value", color = GatePalette.textPrimary, style = GateType.title.copy(fontSize = 22.sp, lineHeight = 26.sp))
            Text(label, color = GatePalette.textSecondary, style = GateType.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(icon, null, tint = GatePalette.textSecondary, modifier = Modifier.size(17.dp))
    }
}

@Composable
private fun QuickAction(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(GatePalette.glass).clickable(onClick = onClick).padding(vertical = 14.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(GatePalette.dock).border(0.5.dp, GatePalette.stroke, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = GatePalette.textPrimary, modifier = Modifier.size(20.dp))
        }
        Text(
            label, color = GatePalette.textPrimary, minLines = 2, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            style = GateType.caption.copy(fontSize = 12.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium), modifier = Modifier.padding(top = 9.dp),
        )
    }
}

@Composable
private fun UpcomingRow(entry: CommunityEntry, counts: EventCounts?, now: LocalDateTime, onClick: () -> Unit) {
    val data = entry.data
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        com.good4.community.Thumbnail(entry, size = 48.dp, corner = 10.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(data.title, color = GatePalette.textPrimary, style = GateType.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            val day = relativeEventDay(data.date, now.date)
            val meta = listOfNotNull(day, data.time.ifBlank { null }, data.location.ifBlank { null }).joinToString(" · ")
            Text(meta, color = GatePalette.textSecondary, style = GateType.caption.copy(fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (counts != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                if (data.capacity > 0) stringResource(Res.string.community_panel_registered_of, counts.registered, data.capacity)
                else stringResource(Res.string.community_panel_registered_plain, counts.registered),
                color = GatePalette.textSecondary, style = GateType.caption,
            )
        }
    }
}

// ---------------------------------------------------------------- Quiz

@Composable
internal fun PanelQuizPage(
    community: Community,
    quizzes: List<PanelQuiz>,
    onSwitchToStudent: () -> Unit,
    onNewQuiz: () -> Unit,
    onStart: (PanelQuiz) -> Unit,
    onEdit: (PanelQuiz) -> Unit,
    showSampleNote: Boolean = false,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = DockClearance)) {
        item(key = "top") {
            Column(Modifier.statusBarsPadding().padding(top = 12.dp)) {
                PanelTopLine(community, onSwitchToStudent)
                PageTitle(
                    stringResource(Res.string.community_panel_quiz_title), stringResource(Res.string.community_panel_quiz_body),
                ) { CapsuleButton(stringResource(Res.string.community_panel_quiz_new), Icons.Rounded.Add, filled = true, onClick = onNewQuiz) }
            }
        }
        item(key = "space") { Spacer(Modifier.height(16.dp)) }
        items(quizzes, key = { it.id }) { quiz -> QuizCard(quiz, { onStart(quiz) }, { onEdit(quiz) }) }
        if (showSampleNote) item(key = "sample") { SampleNote() }
    }
}

@Composable
private fun QuizCard(quiz: PanelQuiz, onStart: () -> Unit, onEdit: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(18.dp)).background(GatePalette.glass).clickable(onClick = onEdit).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(13.dp)).background(com.good4.core.presentation.QuizStage), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Quiz, null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(quiz.title, color = GatePalette.textPrimary, style = GateType.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                if (quiz.ready) Tag(stringResource(Res.string.community_panel_quiz_ready), GatePalette.success)
                else Tag(stringResource(Res.string.community_panel_quiz_draft), GatePalette.warning)
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(Res.string.community_panel_quiz_questions, quiz.questionCount) + " · " +
                        (quiz.lastPlayed?.let { stringResource(Res.string.community_panel_quiz_last_played, it, quiz.lastPlayers) } ?: stringResource(Res.string.community_panel_quiz_never_played)),
                    color = GatePalette.textSecondary, style = GateType.caption.copy(fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        val label = stringResource(if (quiz.ready) Res.string.community_panel_quiz_start else Res.string.community_panel_quiz_edit)
        Box(
            Modifier.size(42.dp).clip(CircleShape).background(if (quiz.ready) GatePalette.textPrimary else GatePalette.glassStrong)
                .clickable(onClickLabel = label, onClick = if (quiz.ready) onStart else onEdit),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (quiz.ready) Icons.Rounded.PlayArrow else Icons.Rounded.Edit, label,
                tint = if (quiz.ready) GatePalette.background else GatePalette.textPrimary, modifier = Modifier.size(21.dp),
            )
        }
    }
}

// ---------------------------------------------------------------- Coupons

@Composable
internal fun PanelCouponsPage(
    community: Community,
    coupons: List<PanelCoupon>,
    onSwitchToStudent: () -> Unit,
    onNewCoupon: () -> Unit,
    onOpen: (PanelCoupon) -> Unit,
    showSampleNote: Boolean = false,
) {
    var filter by remember { mutableStateOf(PanelCouponStatus.LIVE) }
    val shown = coupons.filter { it.status == filter }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = DockClearance)) {
        item(key = "top") {
            Column(Modifier.statusBarsPadding().padding(top = 12.dp)) {
                PanelTopLine(community, onSwitchToStudent)
                PageTitle(
                    stringResource(Res.string.community_panel_coupons_title), stringResource(Res.string.community_panel_coupons_body),
                ) { CapsuleButton(stringResource(Res.string.community_panel_coupon_new), Icons.Rounded.Add, filled = true, onClick = onNewCoupon) }
            }
        }
        item(key = "filter") {
            Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 14.dp).clip(CircleShape).background(GatePalette.glass).padding(3.dp)) {
                PanelCouponStatus.entries.forEach { status ->
                    val active = status == filter
                    Row(
                        Modifier.weight(1f).height(32.dp).clip(CircleShape).background(if (active) GatePalette.textPrimary else Color.Transparent).clickable { filter = status },
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(status.label), color = if (active) GatePalette.background else GatePalette.textPrimary, style = GateType.caption.copy(fontSize = 13.sp))
                        Spacer(Modifier.width(5.dp))
                        Text("${coupons.count { it.status == status }}", color = if (active) GatePalette.background.copy(alpha = 0.55f) else GatePalette.textSecondary, style = GateType.caption.copy(fontSize = 13.sp))
                    }
                }
            }
        }
        items(shown, key = { it.id }) { coupon -> CouponCard(coupon) { onOpen(coupon) } }
        if (showSampleNote) item(key = "sample") { SampleNote() }
    }
}

private val PanelCouponStatus.label: StringResource get() = when (this) {
    PanelCouponStatus.LIVE -> Res.string.community_panel_coupon_live
    PanelCouponStatus.PENDING -> Res.string.community_panel_coupon_pending
    PanelCouponStatus.ENDED -> Res.string.community_panel_coupon_ended
}

/** A ticket-shaped card: business and offer on the left, the stub with usage on the right. */
@Composable
private fun CouponCard(coupon: PanelCoupon, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(shape).background(GatePalette.dock).border(0.5.dp, GatePalette.stroke, shape)
            .clickable(onClick = onClick).alpha(if (coupon.status == PanelCouponStatus.ENDED) 0.6f else 1f),
    ) {
        Column(Modifier.weight(1f).padding(16.dp)) {
            Text(coupon.business.uppercase(), color = GatePalette.textSecondary, style = GateType.caption.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp), maxLines = 1)
            Text(coupon.title, color = GatePalette.textPrimary, style = GateType.title.copy(fontSize = 19.sp, lineHeight = 23.sp), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            Text(coupon.period, color = GatePalette.textSecondary, style = GateType.caption.copy(fontSize = 13.sp), modifier = Modifier.padding(top = 6.dp))
        }
        // Perforation between the offer and the stub.
        Column(Modifier.fillMaxHeight().padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(9) { Box(Modifier.size(1.5.dp, 5.dp).background(GatePalette.stroke)) }
        }
        Column(Modifier.width(112.dp).padding(14.dp), horizontalAlignment = Alignment.End) {
            when (coupon.status) {
                PanelCouponStatus.LIVE -> Tag(stringResource(Res.string.community_panel_coupon_live), GatePalette.success, dot = true)
                PanelCouponStatus.PENDING -> Tag(stringResource(Res.string.community_panel_coupon_pending), GatePalette.warning)
                PanelCouponStatus.ENDED -> Tag(stringResource(Res.string.community_panel_coupon_ended), GatePalette.textSecondary)
            }
            Spacer(Modifier.height(12.dp))
            if (coupon.status == PanelCouponStatus.PENDING) {
                Text(stringResource(Res.string.community_panel_coupon_pending_note), color = GatePalette.textSecondary, style = GateType.caption, textAlign = androidx.compose.ui.text.style.TextAlign.End)
            } else {
                Text("${coupon.used}", color = GatePalette.textPrimary, style = GateType.title.copy(fontSize = 22.sp, lineHeight = 24.sp))
                Text(
                    if (coupon.totalLimit > 0) stringResource(Res.string.community_panel_coupon_used_of, coupon.totalLimit)
                    else stringResource(Res.string.community_panel_coupon_used),
                    color = GatePalette.textSecondary, style = GateType.caption, textAlign = androidx.compose.ui.text.style.TextAlign.End,
                )
                if (coupon.dailyLimit > 0) Text(stringResource(Res.string.community_panel_coupon_daily, coupon.dailyLimit), color = GatePalette.textSecondary, style = GateType.caption, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

// ---------------------------------------------------------------- Community

@Composable
internal fun PanelCommunityPage(
    community: Community,
    followers: Int,
    members: List<PanelMember>,
    canManageTeam: Boolean,
    onSwitchToStudent: () -> Unit,
    onEditProfile: () -> Unit,
    onInvite: () -> Unit,
    onOpenMember: (PanelMember) -> Unit,
    onStudentPreview: () -> Unit,
    onWebPanel: () -> Unit,
    onAccountSettings: () -> Unit,
    onSignOut: () -> Unit,
    showSampleNote: Boolean = false,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = DockClearance)) {
        item(key = "top") {
            Column(Modifier.statusBarsPadding().padding(top = 12.dp)) {
                PanelTopLine(community, onSwitchToStudent)
            }
        }
        item(key = "profile") { ProfileCard(community, followers, onEditProfile) }
        item(key = "team-title") { SectionHeading(stringResource(Res.string.community_panel_team_title)) }
        item(key = "team-body") {
            Text(stringResource(Res.string.community_panel_team_body), color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(bottom = 12.dp))
        }
        item(key = "team") {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(GatePalette.glass)) {
                members.forEachIndexed { index, member ->
                    if (index > 0) Divider()
                    MemberRow(member, canManageTeam) { onOpenMember(member) }
                }
                if (canManageTeam) {
                    Divider()
                    SettingsRow(Icons.Rounded.PersonAdd, stringResource(Res.string.community_panel_team_invite), null, emphasis = true, onClick = onInvite)
                }
            }
        }
        item(key = "account-title") { SectionHeading(stringResource(Res.string.community_panel_settings_title)) }
        item(key = "account") {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(GatePalette.glass)) {
                SettingsRow(Icons.Rounded.School, stringResource(Res.string.community_panel_use_as_student), stringResource(Res.string.community_panel_use_as_student_body), onClick = onSwitchToStudent)
                Divider()
                SettingsRow(Icons.Rounded.Visibility, stringResource(Res.string.community_panel_student_preview), null, onClick = onStudentPreview)
                Divider()
                SettingsRow(Icons.Rounded.OpenInBrowser, stringResource(Res.string.community_panel_web_panel), null, onClick = onWebPanel)
                Divider()
                SettingsRow(Icons.Rounded.Settings, stringResource(Res.string.community_panel_account_settings), null, onClick = onAccountSettings)
            }
        }
        item(key = "sign-out") {
            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(18.dp)).background(GatePalette.glass).clickable(onClick = onSignOut).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, null, tint = GatePalette.error, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text(stringResource(Res.string.community_panel_sign_out), color = GatePalette.error, style = GateType.body.copy(fontWeight = FontWeight.Medium))
            }
        }
        if (showSampleNote) item(key = "sample") { SampleNote() }
    }
}

@Composable
private fun Divider() = Box(Modifier.padding(start = 62.dp).fillMaxWidth().height(0.5.dp).background(GatePalette.stroke))

@Composable
private fun ProfileCard(community: Community, followers: Int, onEdit: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxWidth().padding(top = 18.dp).clip(shape).background(GatePalette.dock).border(0.5.dp, GatePalette.stroke, shape)) {
        Box(Modifier.fillMaxWidth().height(96.dp).background(Brush.linearGradient(listOf(PrimaryGreen, PrimaryGreen.copy(alpha = 0.55f)))))
        Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp)) {
            Box(Modifier.pullUp(32.dp).size(64.dp).clip(RoundedCornerShape(18.dp)).background(GatePalette.dock).padding(3.dp)) {
                CommunityMark(community, 58.dp)
            }
            Text(community.data.name, color = GatePalette.textPrimary, style = GateType.title.copy(fontSize = 21.sp, lineHeight = 25.sp), modifier = Modifier.padding(top = 2.dp))
            Text(
                listOfNotNull(community.data.university.ifBlank { null }, stringResource(Res.string.event_list_followers, followers)).joinToString(" · "),
                color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 2.dp),
            )
            if (community.data.description.isNotBlank()) Text(
                community.data.description, color = GatePalette.textPrimary.copy(alpha = 0.85f), style = GateType.meta,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp),
            )
            CapsuleButton(stringResource(Res.string.community_panel_profile_edit), null, filled = false, onClick = onEdit, modifier = Modifier.padding(top = 14.dp).fillMaxWidth())
        }
    }
}

/** Pulls the logo up so it overlaps the cover's lower edge, and gives the space back to the column. */
private fun Modifier.pullUp(by: androidx.compose.ui.unit.Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val shift = by.roundToPx()
    layout(placeable.width, (placeable.height - shift).coerceAtLeast(0)) { placeable.place(0, -shift) }
}

@Composable
private fun MemberRow(member: PanelMember, canManage: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = canManage && !member.isYou, onClick = onClick).padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(GatePalette.glassStrong), contentAlignment = Alignment.Center) {
            Text(member.name.take(1), color = GatePalette.textPrimary, style = GateType.label.copy(fontWeight = FontWeight.SemiBold))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(member.name, color = GatePalette.textPrimary, style = GateType.body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (member.isYou) {
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(Res.string.community_panel_team_you), color = GatePalette.textSecondary, style = GateType.caption)
                }
            }
            Text(
                stringResource(if (member.role == PanelRole.MANAGER) Res.string.community_panel_role_manager else Res.string.community_panel_role_staff),
                color = GatePalette.textSecondary, style = GateType.caption,
            )
        }
        if (canManage && !member.isYou) {
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Rounded.ChevronRight, null, tint = GatePalette.textSecondary, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun SettingsRow(icon: ImageVector, title: String, body: String?, emphasis: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(if (emphasis) GatePalette.textPrimary else GatePalette.glassStrong), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (emphasis) GatePalette.background else GatePalette.textPrimary, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = GatePalette.textPrimary, style = GateType.body.copy(fontWeight = if (emphasis) FontWeight.SemiBold else FontWeight.Normal))
            if (body != null) Text(body, color = GatePalette.textSecondary, style = GateType.caption)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = GatePalette.textSecondary, modifier = Modifier.size(20.dp))
    }
}

// ---------------------------------------------------------------- Invite

/** Pick the role first, then get the link: a manager sees everything, door staff only scan. */
@Composable
internal fun PanelInviteSheet(
    visible: Boolean,
    onCreate: (PanelRole) -> Unit,
    onDismiss: () -> Unit,
) {
    var role by remember { mutableStateOf(PanelRole.MANAGER) }
    ManageFrame(visible, onDismiss) {
        SheetHeading(stringResource(Res.string.community_panel_invite_title), stringResource(Res.string.community_panel_invite_body))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            RoleOption(
                Icons.Rounded.Dashboard, stringResource(Res.string.community_panel_role_manager), stringResource(Res.string.community_panel_invite_manager_body),
                selected = role == PanelRole.MANAGER,
            ) { role = PanelRole.MANAGER }
            RoleOption(
                Icons.Rounded.QrCodeScanner, stringResource(Res.string.community_panel_role_staff), stringResource(Res.string.community_panel_invite_staff_body),
                selected = role == PanelRole.STAFF,
            ) { role = PanelRole.STAFF }
        }
        Spacer(Modifier.height(18.dp))
        PrimaryPill(stringResource(Res.string.community_panel_invite_create), Icons.Rounded.PersonAdd) { onCreate(role) }
    }
}

@Composable
private fun RoleOption(icon: ImageVector, title: String, body: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(if (selected) GatePalette.glassStrong else GatePalette.glass)
            .border(if (selected) 1.5.dp else 0.5.dp, if (selected) GatePalette.textPrimary else GatePalette.stroke, shape)
            .clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(GatePalette.dock), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = GatePalette.textPrimary, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = GatePalette.textPrimary, style = GateType.body.copy(fontWeight = FontWeight.SemiBold))
            Text(body, color = GatePalette.textSecondary, style = GateType.caption.copy(fontSize = 13.sp, lineHeight = 17.sp), modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier.size(22.dp).clip(CircleShape).border(1.5.dp, if (selected) GatePalette.textPrimary else GatePalette.stroke, CircleShape),
            contentAlignment = Alignment.Center,
        ) { if (selected) Box(Modifier.size(12.dp).clip(CircleShape).background(GatePalette.textPrimary)) }
    }
}
