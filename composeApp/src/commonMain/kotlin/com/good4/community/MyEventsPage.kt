package com.good4.community

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.good4.core.presentation.GatePalette
import good4.composeapp.generated.resources.*
import io.github.alexzhirkevich.qrose.rememberQrCodePainter
import kotlinx.datetime.LocalDateTime
import org.jetbrains.compose.resources.stringResource

/** One event the student signed up for (or is waiting on). */
data class MyEvent(
    val communityId: String,
    val hostName: String,
    val entry: CommunityEntry,
    val status: EventSeatStatus,
    val ticketToken: String?,
    val waitlistPosition: Int? = null,
)

/**
 * "Etkinliklerim": the next ticket sits on top, ready to show at the door; everything else is a
 * compact list split into upcoming and past.
 */
@Composable
fun MyEventsPage(now: LocalDateTime, events: List<MyEvent>, onBack: () -> Unit, onOpen: (MyEvent) -> Unit, onShowTicket: (MyEvent) -> Unit, onBrowse: () -> Unit) {
    if (GatePalette.isDark) DarkPageSystemBars()
    val (past, upcoming) = events.partition { it.entry.data.hasEnded(now) || it.status == EventSeatStatus.CANCELLED }
    val sortedUpcoming = upcoming.sortedBy { it.entry.data.date + it.entry.data.time }
    val next = sortedUpcoming.firstOrNull { it.status == EventSeatStatus.REGISTERED && it.ticketToken != null }
    ProvideGateType { Box(Modifier.fillMaxSize().background(GatePalette.background)) {
        Backdrop(next?.entry?.data?.imageUrl.orEmpty())
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp)) {
            item(key = "top") {
                Column(Modifier.statusBarsPadding()) {
                    Box(Modifier.height(TopBarHeight), contentAlignment = Alignment.CenterStart) {
                        GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.event_gate_back), onBack)
                    }
                    Text(stringResource(Res.string.my_events_title), color = GatePalette.textPrimary, style = GateType.display.copy(fontSize = 28.sp), modifier = Modifier.padding(top = 4.dp))
                }
            }
            if (next != null) item(key = "next") { NextTicket(next, now) { onShowTicket(next) } }
            if (events.isEmpty()) item(key = "empty") { EmptyMine(onBrowse) }
            val rest = sortedUpcoming.filter { it !== next }
            if (rest.isNotEmpty()) {
                item(key = "up-h") { ListHeading(stringResource(Res.string.my_events_upcoming)) }
                items(rest, key = { "u-" + it.entry.id }) { MineRow(it, now) { onOpen(it) } }
            }
            if (past.isNotEmpty()) {
                item(key = "past-h") { ListHeading(stringResource(Res.string.my_events_past)) }
                items(past.sortedByDescending { it.entry.data.date }, key = { "p-" + it.entry.id }) { MineRow(it, now) { onOpen(it) } }
            }
        }
    } }
}

@Composable
private fun ListHeading(text: String) {
    Text(text, color = GatePalette.textPrimary, style = GateType.headline, modifier = Modifier.padding(top = 26.dp, bottom = 6.dp))
}

/** The next ticket, big enough to scan straight from this page. */
@Composable
private fun NextTicket(item: MyEvent, now: LocalDateTime, onOpen: () -> Unit) {
    val data = item.entry.data
    Column(
        Modifier.padding(top = 18.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(GatePalette.dock)
            .border(0.5.dp, GatePalette.stroke, RoundedCornerShape(22.dp)).clickable(onClick = onOpen),
    ) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Thumb(data.imageUrl, data.title, 52)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (data.isLive(now)) stringResource(Res.string.my_events_now) else eventDayHeading(data.date, now.date)?.let { (lead, weekday) -> "$lead · $weekday" } ?: data.date,
                    color = if (data.isLive(now)) GatePalette.success else GatePalette.textSecondary, style = GateType.caption.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(data.title, color = GatePalette.textPrimary, style = GateType.headline, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${formatEventTimeRange(data)} · ${data.location}", color = GatePalette.textSecondary, style = GateType.meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        // Perforation between the stub and the code.
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(40) { Box(Modifier.weight(1f).height(1.dp).background(GatePalette.stroke)) }
        }
        Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(196.dp).clip(RoundedCornerShape(16.dp)).background(Color.White).padding(12.dp)) {
                Image(rememberQrCodePainter(eventTicketPayload(item.communityId, item.entry.id, item.ticketToken.orEmpty())), null, Modifier.fillMaxSize())
            }
            Text(
                stringResource(Res.string.my_events_ticket_hint), color = GatePalette.textSecondary, style = GateType.meta,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

@Composable
private fun Thumb(imageUrl: String, title: String, size: Int) {
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(10.dp)).background(GatePalette.glassStrong)) {
        if (imageUrl.isNotBlank()) FittedPoster(imageUrl, title, Modifier.fillMaxSize(), blur = 12.dp)
        else Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.linearGradient(PosterFallback)))
    }
}

@Composable
private fun MineRow(item: MyEvent, now: LocalDateTime, onClick: () -> Unit) {
    val data = item.entry.data
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Thumb(data.imageUrl, data.title, 56)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            val heading = eventDayHeading(data.date, now.date)?.let { (lead, weekday) -> "$lead · $weekday" } ?: data.date
            Text(heading, color = GatePalette.textSecondary, style = GateType.caption)
            Text(data.title, color = GatePalette.textPrimary, style = GateType.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                Text(item.hostName, color = GatePalette.textSecondary, style = GateType.meta, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
            }
        }
        Spacer(Modifier.width(8.dp))
        MineTag(item, now)
    }
}

@Composable
private fun MineTag(item: MyEvent, now: LocalDateTime) {
    val ended = item.entry.data.hasEnded(now)
    val (label, accent) = when {
        item.status == EventSeatStatus.CANCELLED -> stringResource(Res.string.student_event_status_cancelled) to GatePalette.error
        ended -> stringResource(Res.string.event_gate_ended) to GatePalette.textSecondary
        item.status == EventSeatStatus.WAITLISTED -> stringResource(Res.string.my_events_waitlist_tag, item.waitlistPosition ?: 0) to GatePalette.warning
        else -> stringResource(Res.string.my_events_ticket_tag) to GatePalette.success
    }
    Row(
        Modifier.clip(CircleShape).background(accent.copy(alpha = 0.13f)).padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (item.status == EventSeatStatus.WAITLISTED) Icons.Rounded.Schedule else Icons.Rounded.ConfirmationNumber, null, tint = accent, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, color = accent, style = GateType.caption.copy(fontWeight = FontWeight.SemiBold))
    }
}

@Composable
private fun EmptyMine(onBrowse: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        IconTile(Icons.Rounded.ConfirmationNumber)
        Text(stringResource(Res.string.my_events_empty_title), color = GatePalette.textPrimary, style = GateType.headline, modifier = Modifier.padding(top = 14.dp))
        Text(stringResource(Res.string.my_events_empty_body), color = GatePalette.textSecondary, style = GateType.meta, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp, bottom = 18.dp))
        Box(Modifier.clip(CircleShape).background(GatePalette.textPrimary).clickable(onClick = onBrowse).padding(horizontal = 22.dp, vertical = 13.dp)) {
            Text(stringResource(Res.string.my_events_browse), color = GatePalette.background, style = GateType.body.copy(fontWeight = FontWeight.SemiBold))
        }
    }
}
