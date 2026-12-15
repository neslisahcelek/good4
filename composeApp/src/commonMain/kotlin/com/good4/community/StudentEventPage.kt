package com.good4.community

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.good4.core.presentation.GatePalette
import good4.composeapp.generated.resources.*
import io.github.alexzhirkevich.qrose.rememberQrCodePainter
import kotlinx.datetime.LocalDateTime
import org.jetbrains.compose.resources.stringResource

/** Where the student stands with this event; the server decides, the page only shows it. */
enum class EventSeatStatus { OPEN, REGISTERED, FULL, WAITLISTED, ENDED, CANCELLED }

data class EventAnnouncement(val text: String, val sentAt: Long)

/**
 * The student's view of an event, in the same language as the community's own page:
 * square cover, title block, then what to do next pinned at the bottom.
 */
@Composable
fun StudentEventPage(
    communityId: String,
    entry: CommunityEntry,
    hostName: String,
    now: LocalDateTime,
    status: EventSeatStatus,
    goingCount: Int,
    spotsLeft: Int?,
    waitlistPosition: Int?,
    ticketToken: String?,
    announcements: List<EventAnnouncement>,
    busy: Boolean,
    onBack: () -> Unit,
    /** Opens the page's menu (cancel my spot, report). */
    onMore: () -> Unit,
    onOpenHost: () -> Unit,
    onRegister: () -> Unit,
    onShowTicket: () -> Unit,
    onJoinWaitlist: () -> Unit,
    onLeaveWaitlist: () -> Unit,
    /** A line above the dock: an error, or a confirmation such as "you're registered". */
    message: String? = null,
    messageIsError: Boolean = false,
    onDismissMessage: () -> Unit = {},
    /** Shares the event's public link; null when the event has no public page. */
    onShare: (() -> Unit)? = null,
    /** What attendees earn, for communities with stickers. */
    reward: (@Composable () -> Unit)? = null,
) {
    if (GatePalette.isDark) DarkPageSystemBars()
    val listState = rememberLazyListState()
    val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 24 } }
    val pastTitle by remember { derivedStateOf { listState.firstVisibleItemIndex > 2 || (listState.firstVisibleItemIndex == 2 && listState.firstVisibleItemScrollOffset > 120) } }
    val barScrim by animateFloatAsState(if (scrolled) 1f else 0f)
    val barTitle by animateFloatAsState(if (pastTitle) 1f else 0f)
    ProvideGateType { Box(Modifier.fillMaxSize().background(GatePalette.background)) {
        Backdrop(entry.data.imageUrl)
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 140.dp)) {
            item(key = "top-space") { Spacer(Modifier.statusBarsPadding().height(TopBarHeight + 4.dp)) }
            item(key = "cover") { Cover(entry, hostName) }
            item(key = "title") {
                TitleBlock(
                    entry, hostName, now,
                    statusLabel = when (status) {
                        EventSeatStatus.REGISTERED -> stringResource(Res.string.student_event_status_registered)
                        EventSeatStatus.WAITLISTED -> stringResource(Res.string.student_event_status_waitlisted)
                        EventSeatStatus.CANCELLED -> stringResource(Res.string.student_event_status_cancelled)
                        else -> null
                    },
                )
            }
            if (reward != null) item(key = "reward") { Box(Modifier.padding(top = 18.dp)) { reward() } }
            if (status == EventSeatStatus.REGISTERED && ticketToken != null) item(key = "ticket") {
                Section(stringResource(Res.string.student_event_section_ticket)) { TicketCard(communityId, entry, ticketToken, onShowTicket) }
            }
            if (announcements.isNotEmpty()) item(key = "news") {
                Section(stringResource(Res.string.student_event_section_news)) {
                    announcements.forEach { AnnouncementLine(hostName, it, now) }
                }
            }
            if (entry.data.description.isNotBlank()) item(key = "about") {
                Section(stringResource(Res.string.student_event_section_about)) {
                    Text(entry.data.description, color = GatePalette.textPrimary, style = GateType.body.copy(fontWeight = FontWeight.Normal))
                }
            }
            if (goingCount > 0) item(key = "going") {
                Section(stringResource(Res.string.student_event_section_going)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconTile(Icons.Rounded.Groups)
                        Spacer(Modifier.width(14.dp))
                        Text(stringResource(Res.string.student_event_going, goingCount), color = GatePalette.textPrimary, style = GateType.body)
                    }
                }
            }
        }
        PageTopBar(entry.data.imageUrl, entry.data.title, barScrim, barTitle, onBack) {
            if (onShare != null) GlassCircle(Icons.Rounded.IosShare, stringResource(Res.string.student_event_share), onShare)
            GlassCircle(Icons.Rounded.MoreHoriz, stringResource(Res.string.event_gate_more), onMore)
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            if (message != null) PageMessage(message, messageIsError, onDismissMessage)
            StudentDock(status, spotsLeft, waitlistPosition, busy, onRegister, onShowTicket, onJoinWaitlist, onLeaveWaitlist, Modifier)
        }
    } }
}

/** One line above the dock, dismissed with a tap. */
@Composable
private fun PageMessage(text: String, error: Boolean, onDismiss: () -> Unit) {
    val accent = if (error) GatePalette.error else GatePalette.success
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(GatePalette.toast)
            .border(0.5.dp, GatePalette.stroke, RoundedCornerShape(18.dp)).clickable(onClick = onDismiss).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (error) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle, null, tint = accent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, color = GatePalette.textPrimary, style = GateType.meta, modifier = Modifier.weight(1f))
    }
}

/** The ticket right on the page, so nobody digs through menus at the door. */
@Composable
private fun TicketCard(communityId: String, entry: CommunityEntry, token: String, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(GatePalette.glass).border(0.5.dp, GatePalette.stroke, RoundedCornerShape(18.dp))
            .clickable(onClick = onOpen).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(84.dp).clip(RoundedCornerShape(12.dp)).background(Color.White).padding(7.dp)) {
            Image(rememberQrCodePainter(eventTicketPayload(communityId, entry.id, token)), null, Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.student_event_ticket_title), color = GatePalette.textPrimary, style = GateType.headline)
            Text(stringResource(Res.string.student_event_ticket_body), color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 3.dp))
        }
    }
}

@Composable
private fun AnnouncementLine(hostName: String, item: EventAnnouncement, now: LocalDateTime) {
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(GatePalette.glassStrong), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Campaign, null, tint = GatePalette.textPrimary, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(hostName, color = GatePalette.textSecondary, style = GateType.caption.copy(fontWeight = FontWeight.SemiBold))
            Text(item.text, color = GatePalette.textPrimary, style = GateType.body.copy(fontWeight = FontWeight.Normal), modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun StudentDock(
    status: EventSeatStatus, spotsLeft: Int?, waitlistPosition: Int?, busy: Boolean,
    onRegister: () -> Unit, onShowTicket: () -> Unit, onJoinWaitlist: () -> Unit, onLeaveWaitlist: () -> Unit,
    modifier: Modifier,
) {
    val (lead, sub) = when (status) {
        EventSeatStatus.OPEN -> stringResource(Res.string.student_event_dock_free) to
            (spotsLeft?.let { stringResource(Res.string.student_event_spots_left, it) } ?: "")
        EventSeatStatus.REGISTERED -> stringResource(Res.string.student_event_dock_registered) to stringResource(Res.string.student_event_dock_registered_sub)
        EventSeatStatus.FULL -> stringResource(Res.string.student_event_dock_full) to stringResource(Res.string.student_event_dock_full_sub)
        EventSeatStatus.WAITLISTED -> stringResource(Res.string.student_event_dock_waitlist) to
            (waitlistPosition?.let { stringResource(Res.string.student_event_waitlist_position, it) } ?: "")
        EventSeatStatus.ENDED -> stringResource(Res.string.student_event_dock_ended) to ""
        EventSeatStatus.CANCELLED -> stringResource(Res.string.student_event_dock_cancelled) to ""
    }
    data class Cta(val label: String, val icon: ImageVector?, val primary: Boolean, val onClick: () -> Unit)
    val cta = when (status) {
        EventSeatStatus.OPEN -> Cta(stringResource(Res.string.student_event_register), null, true, onRegister)
        EventSeatStatus.REGISTERED -> Cta(stringResource(Res.string.student_event_show_ticket), Icons.Rounded.QrCode2, true, onShowTicket)
        EventSeatStatus.FULL -> Cta(stringResource(Res.string.student_event_notify), Icons.Rounded.NotificationsActive, true, onJoinWaitlist)
        EventSeatStatus.WAITLISTED -> Cta(stringResource(Res.string.student_event_leave_waitlist), null, false, onLeaveWaitlist)
        else -> null
    }
    Box(
        modifier.fillMaxWidth()
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Transparent, 0.3f to GatePalette.background.copy(alpha = 0.94f), 0.5f to GatePalette.background))
            .navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 30.dp, bottom = 10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().clip(CircleShape).background(GatePalette.dock).border(0.5.dp, GatePalette.stroke, CircleShape).padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (status == EventSeatStatus.REGISTERED) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = GatePalette.success, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(5.dp))
                    }
                    Text(lead, color = GatePalette.textPrimary, style = GateType.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
                }
                if (sub.isNotBlank()) Text(sub, color = GatePalette.textSecondary, style = GateType.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (cta != null) {
                Row(
                    Modifier.height(50.dp).clip(CircleShape).background(if (cta.primary) GatePalette.textPrimary else GatePalette.glassStrong)
                        .clickable(enabled = !busy, onClick = cta.onClick).padding(horizontal = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val fg = if (cta.primary) GatePalette.background else GatePalette.textPrimary
                    cta.icon?.let { Icon(it, null, tint = fg, modifier = Modifier.size(19.dp)); Spacer(Modifier.width(8.dp)) }
                    Text(cta.label, color = fg, style = GateType.body.copy(fontWeight = FontWeight.SemiBold))
                }
            } else Spacer(Modifier.height(50.dp))
        }
    }
}
