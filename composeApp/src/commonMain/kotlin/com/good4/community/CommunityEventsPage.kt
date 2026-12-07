package com.good4.community

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.good4.core.presentation.GatePalette
import com.good4.core.presentation.PrimaryGreen
import good4.composeapp.generated.resources.*
import kotlinx.datetime.LocalDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal enum class EventsTab(val label: StringResource, val emptyTitle: StringResource, val emptyBody: StringResource, val icon: ImageVector) {
    UPCOMING(Res.string.community_yaklasan, Res.string.community_yaklasan_etkinlik_yok, Res.string.community_bir_etkinlik_olustur_takipcilerin_ve_kampusteki_ogrenciler_toplul, Icons.Rounded.Event),
    DRAFT(Res.string.community_taslak, Res.string.community_taslak_yok, Res.string.community_hazirlamaya_ara_verdigin_etkinlikleri_taslak_olarak_kaydedersen_b, Icons.Rounded.EditNote),
    PAST(Res.string.community_gecmis, Res.string.community_gecmis_etkinlik_yok, Res.string.community_tamamlanan_ve_iptal_edilen_etkinlikler_burada_listelenir, Icons.Rounded.History),
}

internal fun CommunityEntry.inTab(tab: EventsTab, now: LocalDateTime) = when (tab) {
    EventsTab.UPCOMING -> data.status == "published" && !data.hasEnded(now)
    EventsTab.DRAFT -> data.status == "draft"
    EventsTab.PAST -> data.status == "cancelled" || (data.status == "published" && data.hasEnded(now))
}

/** Counts the manager needs per event; arrivals only matter once doors open. */
data class EventCounts(val registered: Int, val arrived: Int)

private val ThumbWidth = 64.dp
private val ThumbGap = 14.dp

/**
 * The community's events, listed the way Luma lists them: a day heading ("Yarın / Perşembe"),
 * then one row per event with the cover on the left and time and place underneath the title.
 */
@Composable
internal fun CommunityEventsPage(
    community: Community,
    followerCount: Int?,
    monthlyArrivals: Int,
    now: LocalDateTime,
    events: List<CommunityEntry>,
    counts: Map<String, EventCounts>,
    tab: EventsTab,
    canLoadMore: Boolean,
    onTab: (EventsTab) -> Unit,
    /** Null inside the community panel, where the page is a tab and has nowhere to go back to. */
    onBack: (() -> Unit)?,
    /** Null inside the community panel, which offers the student view from its own tab. */
    onPreviewStudent: (() -> Unit)?,
    onOpenEvent: (CommunityEntry) -> Unit,
    /** Null for door helpers, who can't create events. */
    onCreateEvent: (() -> Unit)?,
    onLoadMore: () -> Unit,
    loading: Boolean = false,
    error: String? = null,
    onRetry: () -> Unit = {},
    /** Null for door helpers, who can't change the community's profile. */
    onEditProfile: (() -> Unit)? = null,
    /** Opens the community web panel; null hides the action. */
    onOpenWebPanel: (() -> Unit)? = null,
    /** The live quiz card, shown under the header for managers. */
    quizSection: (@Composable () -> Unit)? = null,
) {
    if (GatePalette.isDark) DarkPageSystemBars()
    val listState = rememberLazyListState()
    val tabCounts = EventsTab.entries.associateWith { t -> events.count { it.inTab(t, now) } }
    val shown = events.filter { it.inTab(tab, now) }.let { list ->
        if (tab == EventsTab.PAST) list.sortedByDescending { it.data.date + it.data.time } else list.sortedBy { it.data.date + it.data.time }
    }
    val days = shown.groupBy { it.data.date }.toList()
    val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 24 } }
    val pastTitle by remember { derivedStateOf { listState.firstVisibleItemIndex > 1 || (listState.firstVisibleItemIndex == 1 && listState.firstVisibleItemScrollOffset > 60) } }
    val barScrim by animateFloatAsState(if (scrolled) 1f else 0f)
    val barTitle by animateFloatAsState(if (pastTitle) 1f else 0f)

    ProvideGateType {
        Box(Modifier.fillMaxSize().background(GatePalette.background)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 40.dp),
            ) {
                item(key = "top-space") { Spacer(Modifier.statusBarsPadding().height(60.dp)) }
                item(key = "header") { Header(community, followerCount, monthlyArrivals) }
                quizSection?.let { section -> item(key = "live-quiz") { Box(Modifier.padding(top = 16.dp)) { section() } } }
                item(key = "tabs") { Box(Modifier.padding(top = 18.dp)) { EventsTabs(tab, tabCounts, onTab) } }
                if (error != null) item(key = "error") {
                    Text(
                        error, color = GatePalette.error, style = GateType.meta, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 18.dp).clip(RoundedCornerShape(14.dp))
                            .background(GatePalette.glass).clickable(onClick = onRetry).padding(14.dp),
                    )
                }
                if (loading && events.isEmpty()) item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = GatePalette.textSecondary, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                    }
                } else if (days.isEmpty()) item(key = "empty") { EmptyTab(tab) }
                days.forEach { (date, dayEvents) ->
                    item(key = "day-$date") { DayHeading(date, now) }
                    itemsIndexed(dayEvents, key = { _, it -> it.id }) { index, entry ->
                        EventRow(entry, counts[entry.id], now, divider = index < dayEvents.lastIndex) { onOpenEvent(entry) }
                    }
                }
                if (canLoadMore && !loading) item(key = "load-more") {
                    Text(
                        stringResource(Res.string.community_load_more), color = GatePalette.textSecondary, style = GateType.label,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp).clip(CircleShape).clickable(onClick = onLoadMore).padding(12.dp),
                    )
                }
            }
            ListTopBar(stringResource(Res.string.event_list_title), barScrim, barTitle, onBack, onPreviewStudent, onCreateEvent, onEditProfile, onOpenWebPanel)
        }
    }
}

@Composable
private fun Header(community: Community, followerCount: Int?, monthlyArrivals: Int) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val shape = RoundedCornerShape(6.dp)
            if (community.data.logoUrl.isNotBlank()) {
                AsyncImage(community.data.logoUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.size(22.dp).clip(shape))
            } else {
                Box(Modifier.size(22.dp).clip(shape).background(PrimaryGreen), contentAlignment = Alignment.Center) {
                    Text(community.data.name.take(1).uppercase(), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(community.data.name, color = GatePalette.textSecondary, style = GateType.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            stringResource(Res.string.event_list_title), color = GatePalette.textPrimary,
            style = GateType.display.copy(fontSize = 28.sp, lineHeight = 33.sp, letterSpacing = (-0.6).sp),
            modifier = Modifier.padding(top = 10.dp),
        )
        val summary = listOfNotNull(
            followerCount?.let { stringResource(Res.string.event_list_followers, it) },
            stringResource(Res.string.event_list_month_arrivals, monthlyArrivals),
        ).joinToString(" · ")
        Text(summary, color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun EventsTabs(selected: EventsTab, counts: Map<EventsTab, Int>, onSelect: (EventsTab) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(GatePalette.glass).padding(3.dp)) {
        EventsTab.entries.forEach { tab ->
            val active = tab == selected
            Row(
                Modifier.weight(1f).height(32.dp).clip(CircleShape)
                    .background(if (active) GatePalette.textPrimary else Color.Transparent).clickable { onSelect(tab) },
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(tab.label), color = if (active) GatePalette.background else GatePalette.textPrimary, style = GateType.caption.copy(fontSize = 13.sp))
                Spacer(Modifier.width(5.dp))
                Text("${counts[tab] ?: 0}", color = if (active) GatePalette.background.copy(alpha = 0.55f) else GatePalette.textSecondary, style = GateType.caption.copy(fontSize = 13.sp))
            }
        }
    }
}

/** "Yarın / Perşembe": the day leads, the weekday follows in grey. */
@Composable
private fun DayHeading(date: String, now: LocalDateTime) {
    val (lead, weekday) = eventDayHeading(date, now.date) ?: (date to "")
    Row(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 4.dp)) {
        Text(lead, color = GatePalette.textPrimary, style = GateType.title.copy(fontSize = 17.sp, lineHeight = 22.sp))
        if (weekday.isNotBlank()) Text(" / $weekday", color = GatePalette.textSecondary, style = GateType.title.copy(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium))
    }
}

@Composable
private fun EventRow(entry: CommunityEntry, counts: EventCounts?, now: LocalDateTime, divider: Boolean, onClick: () -> Unit) {
    val data = entry.data
    val live = data.status == "published" && data.isLive(now)
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 11.dp).alpha(if (data.status == "cancelled") 0.55f else 1f),
            verticalAlignment = Alignment.Top,
        ) {
            Thumbnail(entry)
            Spacer(Modifier.width(ThumbGap))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                TopLine(data, counts, live, now)
                Text(data.title, color = GatePalette.textPrimary, style = GateType.headline.copy(fontSize = 16.sp, lineHeight = 20.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Meta(Icons.Outlined.Schedule, data.time.ifBlank { "--:--" })
                    if (data.location.isNotBlank()) {
                        Spacer(Modifier.width(12.dp))
                        Meta(Icons.Outlined.LocationOn, data.location, Modifier.weight(1f, fill = false))
                    }
                }
                if (live && counts != null) Progress(if (counts.registered == 0) 0f else counts.arrived.toFloat() / counts.registered)
            }
        }
        if (divider) Box(Modifier.padding(start = ThumbWidth + ThumbGap).fillMaxWidth().height(0.5.dp).background(GatePalette.stroke))
    }
}

/** The line above the title, like Luma's host line: what is true about this event right now, plus one tag. */
@Composable
private fun TopLine(data: CommunityEntryDto, counts: EventCounts?, live: Boolean, now: LocalDateTime) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        when {
            data.status == "draft" -> Tag(stringResource(Res.string.community_taslak), GatePalette.warning)
            data.status == "cancelled" -> Tag(stringResource(Res.string.community_iptal_edildi), GatePalette.error)
            live -> {
                Tag(stringResource(Res.string.event_gate_live), GatePalette.success, dot = true)
                if (counts != null) {
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.event_list_inside, counts.arrived, counts.registered), color = GatePalette.success, style = GateType.caption)
                }
            }
            counts == null -> Unit
            data.hasEnded(now) -> Meta(Icons.Outlined.Person, stringResource(Res.string.event_list_arrived, counts.arrived))
            else -> {
                Meta(
                    Icons.Outlined.Person,
                    if (data.capacity > 0) stringResource(Res.string.community_registration_capacity, counts.registered, data.capacity)
                    else stringResource(Res.string.community_registration_count, counts.registered),
                )
                if (data.capacity > 0 && counts.registered >= data.capacity) {
                    Spacer(Modifier.width(8.dp))
                    Tag(stringResource(Res.string.event_list_full), GatePalette.warning)
                }
            }
        }
    }
}

@Composable
private fun Meta(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = GatePalette.textSecondary, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, color = GatePalette.textSecondary, style = GateType.meta.copy(fontSize = 13.sp, lineHeight = 17.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Progress(fraction: Float) {
    val animated by animateFloatAsState(fraction.coerceIn(0f, 1f))
    Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(3.dp).clip(CircleShape).background(GatePalette.glassStrong)) {
        Box(Modifier.fillMaxWidth(animated).fillMaxHeight().clip(CircleShape).background(GatePalette.success))
    }
}

@Composable
private fun Tag(label: String, color: Color, dot: Boolean = false) {
    Row(
        Modifier.clip(RoundedCornerShape(5.dp)).background(color.copy(alpha = 0.14f)).padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot) {
            Box(Modifier.size(5.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(4.dp))
        }
        Text(label, color = color, style = GateType.caption.copy(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold))
    }
}

/** Square like Luma's; the cover is fitted inside whole. Events without one get their date on the Good4 gradient. */
@Composable
internal fun Thumbnail(entry: CommunityEntry, size: androidx.compose.ui.unit.Dp = ThumbWidth, corner: androidx.compose.ui.unit.Dp = 8.dp) {
    val shape = RoundedCornerShape(corner)
    val modifier = Modifier.size(size).clip(shape)
    if (entry.data.imageUrl.isNotBlank()) {
        FittedPoster(entry.data.imageUrl, null, modifier.background(GatePalette.glassStrong).border(0.5.dp, GatePalette.stroke, shape), blur = 12.dp)
    } else {
        Column(
            modifier.background(Brush.linearGradient(PosterFallback)),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            eventCalendarParts(entry.data.date)?.let { (month, day) ->
                Text(day, color = Color.White, style = GateType.figure(21.sp))
                Text(month, color = Color.White.copy(alpha = 0.85f), style = GateType.caption.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp), modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
}

@Composable
private fun EmptyTab(tab: EventsTab) {
    Column(
        Modifier.fillMaxWidth().padding(top = 56.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(GatePalette.glass), contentAlignment = Alignment.Center) {
            Icon(tab.icon, null, tint = GatePalette.textSecondary, modifier = Modifier.size(26.dp))
        }
        Text(stringResource(tab.emptyTitle), color = GatePalette.textPrimary, style = GateType.headline, modifier = Modifier.padding(top = 16.dp))
        Text(
            stringResource(tab.emptyBody), color = GatePalette.textSecondary, style = GateType.meta, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** Back on the left; on the right Luma's capsule with the page's two actions. */
@Composable
private fun ListTopBar(title: String, scrim: Float, titleAlpha: Float, onBack: (() -> Unit)?, onPreviewStudent: (() -> Unit)?, onCreate: (() -> Unit)?, onEditProfile: (() -> Unit)?, onOpenWebPanel: (() -> Unit)?) {
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize().alpha(scrim).background(GatePalette.background)) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(0.5.dp).background(GatePalette.stroke))
        }
        Box(Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 20.dp)) {
            if (onBack != null) GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.event_gate_back), onBack, Modifier.align(Alignment.CenterStart), size = 40.dp)
            Text(
                title, color = GatePalette.textPrimary, style = GateType.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1,
                modifier = Modifier.align(Alignment.Center).alpha(titleAlpha),
            )
            Row(
                Modifier.align(Alignment.CenterEnd).height(40.dp).clip(CircleShape).background(GatePalette.dock).border(0.5.dp, GatePalette.stroke, CircleShape),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onCreate != null) CapsuleAction(Icons.Rounded.Add, stringResource(Res.string.community_etkinlik_olustur), onCreate)
                if (onEditProfile != null) CapsuleAction(Icons.Rounded.Edit, stringResource(Res.string.community_profile_edit_title), onEditProfile)
                if (onOpenWebPanel != null) CapsuleAction(Icons.Rounded.OpenInBrowser, stringResource(Res.string.community_manager_web_panel_action), onOpenWebPanel)
                if (onPreviewStudent != null) CapsuleAction(Icons.Rounded.Visibility, stringResource(Res.string.community_ogrencilerin_gordugu_hali), onPreviewStudent)
            }
        }
    }
}

@Composable
private fun CapsuleAction(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(Modifier.width(48.dp).fillMaxHeight().clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, description, tint = GatePalette.textPrimary, modifier = Modifier.size(22.dp))
    }
}
