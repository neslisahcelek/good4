package com.good4.community

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.good4.core.presentation.ClosetElectronicsAccent
import com.good4.core.presentation.ClosetOfferAccent
import com.good4.core.presentation.CommunityAccent
import com.good4.core.presentation.CommunityAttendanceAccent
import com.good4.core.presentation.GatePalette
import com.good4.core.presentation.PrimaryGreen
import good4.composeapp.generated.resources.*
import kotlinx.coroutines.delay
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource

enum class AdmissionOutcome { ADMITTED, ALREADY_IN, UNDONE }

/** The last gate action, so the page can show who was just let in. */
data class AdmissionResult(val userId: String, val name: String, val outcome: AdmissionOutcome)

private enum class GateFilter { ALL, ARRIVED, WAITING }

// Fallback artwork when an event has no cover; also tints the page behind it.
internal val PosterFallback = listOf(Color(0xFF0B5A3A), PrimaryGreen, Color(0xFFC8EE2E))
private val AvatarTints = listOf(CommunityAccent, CommunityAttendanceAccent, ClosetElectronicsAccent, ClosetOfferAccent)

/**
 * Dark, cover-led check-in page for one event. The cover's colours wash the whole page,
 * the scan action floats under the thumb, and each scan answers in a card right above it.
 */
@Composable
fun EventGatePage(
    entry: CommunityEntry,
    hostName: String,
    now: LocalDateTime,
    registrations: List<CommunityEventRegistrationDto>,
    attendance: List<EventAttendanceDto>,
    result: AdmissionResult?,
    error: String?,
    scanEnabled: Boolean,
    scanning: Boolean,
    onBack: () -> Unit,
    /** Null for door helpers, who scan but don't edit. */
    onEdit: (() -> Unit)?,
    onMore: (() -> Unit)?,
    onScan: () -> Unit,
    onClearResult: () -> Unit,
    onGuestClick: (CommunityEventRegistrationDto) -> Unit = {},
    onUndo: (() -> Unit)? = null,
    onExport: (() -> Unit)? = null,
    /** A one-line confirmation such as "announcement sent"; shown in the answer card. */
    notice: String? = null,
) {
    if (GatePalette.isDark) DarkPageSystemBars()
    val ended = entry.data.hasEnded(now)
    val haptics = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    var filter by remember { mutableStateOf(GateFilter.ALL) }
    var search by remember { mutableStateOf("") }
    val arrivals = remember(attendance) { attendance.associateBy { it.userId } }
    val waiting = registrations.count { it.userId !in arrivals }
    val guests = registrations.filter {
        val arrived = it.userId in arrivals
        when (filter) {
            GateFilter.ALL -> true
            GateFilter.ARRIVED -> arrived
            GateFilter.WAITING -> !arrived
        } && it.displayName.contains(search.trim(), ignoreCase = true)
    }.sortedByDescending { arrivals[it.userId]?.checkedInAt ?: 0 }
    val pastTitle by remember { derivedStateOf {
        listState.firstVisibleItemIndex > 2 || (listState.firstVisibleItemIndex == 2 && listState.firstVisibleItemScrollOffset > 120)
    } }
    val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 24 } }
    val barScrim by animateFloatAsState(if (scrolled) 1f else 0f)
    val barTitle by animateFloatAsState(if (pastTitle) 1f else 0f)

    // Feel every answer without looking: one tap for in, a heavier buzz for anything that needs attention.
    LaunchedEffect(result, error) {
        when {
            error != null || result?.outcome == AdmissionOutcome.ALREADY_IN -> {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress); delay(120); haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            result != null -> haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
    // A clean admission clears itself (later when it can still be undone); warnings and errors wait for the gatekeeper.
    LaunchedEffect(result) {
        if (result?.outcome == AdmissionOutcome.ADMITTED) { delay(if (onUndo != null) 8000 else 3500); onClearResult() }
    }
    LaunchedEffect(notice) { if (notice != null && result == null && error == null) { delay(3500); onClearResult() } }

    ProvideGateType { Box(Modifier.fillMaxSize().background(GatePalette.background)) {
        Backdrop(entry.data.imageUrl)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 132.dp),
        ) {
            item(key = "top-space") { Spacer(Modifier.statusBarsPadding().height(TopBarHeight + 4.dp)) }
            item(key = "cover") { Cover(entry, hostName) }
            item(key = "title") { TitleBlock(entry, hostName, now) }
            item(key = "status") {
                Section(stringResource(if (ended) Res.string.event_gate_section_summary else Res.string.event_gate_section_status)) {
                    StatusBlock(arrived = attendance.size, total = registrations.size, waiting = waiting, ended = ended)
                    if (ended) SummaryLine(attendance)
                }
            }
            item(key = "guests") {
                Section(stringResource(Res.string.event_gate_section_guests)) {
                    GateTabs(filter, registrations.size, attendance.size, waiting, ended) { filter = it }
                    Spacer(Modifier.height(10.dp))
                    GateSearch(search) { search = it }
                    Spacer(Modifier.height(6.dp))
                }
            }
            if (guests.isEmpty()) item(key = "empty") {
                Text(
                    stringResource(
                        when {
                            search.isNotBlank() -> Res.string.event_admission_empty_search
                            filter == GateFilter.ARRIVED -> Res.string.event_admission_empty_arrived
                            filter == GateFilter.WAITING -> Res.string.event_admission_empty_waiting
                            else -> Res.string.event_admission_empty_all
                        }
                    ),
                    color = GatePalette.textSecondary, style = GateType.meta, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                )
            }
            items(guests, key = { it.userId }) { guest ->
                GuestLine(guest, arrivals[guest.userId], highlighted = result?.userId == guest.userId, onClick = if (ended) null else ({ onGuestClick(guest) }))
            }
        }
        TopBar(entry.data.imageUrl, entry.data.title, scrim = barScrim, titleAlpha = barTitle, onBack = onBack, onEdit = onEdit, onMore = onMore)
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            AnimatedVisibility(
                visible = result != null || error != null || notice != null,
                enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 },
            ) {
                ScanAnswer(result, error, notice, arrivals, onClearResult, onUndo.takeIf { result?.outcome == AdmissionOutcome.ADMITTED })
            }
            if (ended) {
                if (onExport != null) ExportDock(onExport) else Spacer(Modifier.navigationBarsPadding().height(16.dp))
            } else ScanDock(
                arrived = attendance.size, total = registrations.size,
                enabled = scanEnabled && !scanning,
                label = stringResource(if (scanning) Res.string.community_kamera_aciliyor else Res.string.event_gate_scan_cta),
                onScan = onScan,
            )
        }
    } }
}

@Composable
internal fun PosterArt(imageUrl: String, modifier: Modifier) {
    if (imageUrl.isNotBlank()) {
        AsyncImage(imageUrl, null, contentScale = ContentScale.Crop, modifier = modifier)
    } else {
        Box(modifier.background(Brush.linearGradient(PosterFallback)))
    }
}

/** The cover, blurred and darkened, fills the top of the page like stage light. */
@Composable
internal fun Backdrop(imageUrl: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(620.dp)) {
        PosterArt(imageUrl, Modifier.fillMaxSize().blur(90.dp).alpha(GatePalette.backdropAlpha))
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to GatePalette.background.copy(alpha = 0.35f),
                    0.55f to GatePalette.background.copy(alpha = 0.78f),
                    1f to GatePalette.background,
                )
            )
        )
    }
}

/**
 * Luma's square cover frame. Communities upload their Instagram post (usually 4:5) as it is: the image is
 * scaled down to fit, centred, and the strips it leaves are filled with a blurred copy of itself.
 */
@Composable
internal fun Cover(entry: CommunityEntry, hostName: String) {
    val shape = RoundedCornerShape(14.dp)
    val imageUrl = entry.data.imageUrl
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f)
                .shadow(24.dp, shape, ambientColor = Color.Black.copy(alpha = 0.4f), spotColor = Color.Black.copy(alpha = 0.4f))
                .clip(shape).background(GatePalette.glassStrong),
        ) {
            if (imageUrl.isNotBlank()) {
                FittedPoster(imageUrl, entry.data.title, Modifier.fillMaxSize())
            } else {
                FallbackPoster(entry, hostName)
            }
        }
    }
}

/** Shows a cover whole inside any frame; the gaps around it are filled with a blurred copy of the same image. */
@Composable
internal fun FittedPoster(imageUrl: Any, description: String?, modifier: Modifier, blur: Dp = 28.dp) {
    Box(modifier) {
        AsyncImage(imageUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().blur(blur))
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.2f)))
        AsyncImage(imageUrl, description, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
    }
}

/** No cover yet: a typographic poster in Good4 green, so the page never looks unfinished. */
@Composable
private fun FallbackPoster(entry: CommunityEntry, hostName: String) {
    // Everything sits at the bottom: the top corners carry the floating page buttons.
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(PosterFallback)).padding(22.dp)) {
        Column(Modifier.align(Alignment.BottomStart), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(hostName.uppercase(), color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp)
            Text(entry.data.title, color = Color.White, style = GateType.display.copy(fontSize = 32.sp, lineHeight = 35.sp), maxLines = 4, overflow = TextOverflow.Ellipsis)
            eventCalendarParts(entry.data.date)?.let { (month, day) ->
                Text("$day $month · ${entry.data.time}", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
            }
        }
    }
}

@Composable
internal fun TitleBlock(entry: CommunityEntry, hostName: String, now: LocalDateTime, statusLabel: String? = null) {
    val data = entry.data
    val live = data.isLive(now)
    val status = statusLabel ?: when {
        data.hasEnded(now) -> stringResource(Res.string.event_gate_ended)
        live -> stringResource(Res.string.event_gate_live)
        else -> stringResource(Res.string.event_gate_published)
    }
    Column(Modifier.fillMaxWidth().padding(top = 22.dp)) {
        StatusPill(status, live)
        Text(
            data.title, color = GatePalette.textPrimary, style = GateType.display,
            modifier = Modifier.padding(top = 10.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
            Box(
                Modifier.size(22.dp).clip(CircleShape).background(PrimaryGreen),
                contentAlignment = Alignment.Center,
            ) { Text(hostName.take(1).uppercase(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.width(8.dp))
            Text(hostName, color = GatePalette.textPrimary, style = GateType.body)
            Icon(Icons.Rounded.ChevronRight, null, tint = GatePalette.textSecondary, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.height(20.dp))
        eventCalendarParts(data.date)?.let { (month, day) ->
            DetailRow(leading = { CalendarTile(month, day) }, primary = formatEventDate(data.date), secondary = formatEventTimeRange(data))
        }
        if (data.location.isNotBlank()) {
            Spacer(Modifier.height(14.dp))
            DetailRow(
                leading = { IconTile(Icons.Rounded.LocationOn) },
                primary = data.location,
                secondary = data.capacity.takeIf { it > 0 }?.let { stringResource(Res.string.event_gate_capacity, it) }.orEmpty(),
            )
        }
    }
}

@Composable
internal fun StatusPill(label: String, live: Boolean) {
    val accent = if (live) GatePalette.success else GatePalette.textSecondary
    Row(
        Modifier.clip(CircleShape).background(if (live) accent.copy(alpha = 0.14f) else GatePalette.glass)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(accent))
        Text(label, color = accent, style = GateType.caption.copy(fontWeight = FontWeight.SemiBold))
    }
}

@Composable
private fun DetailRow(leading: @Composable () -> Unit, primary: String, secondary: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        leading()
        Spacer(Modifier.width(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(primary, color = GatePalette.textPrimary, style = GateType.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (secondary.isNotBlank()) Text(secondary, color = GatePalette.textSecondary, style = GateType.meta, maxLines = 1)
        }
    }
}

/** A small tear-off calendar: month on a tinted band, day underneath. */
@Composable
internal fun CalendarTile(month: String, day: String) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        Modifier.size(44.dp).clip(shape).background(GatePalette.glass).border(0.5.dp, GatePalette.stroke, shape),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(15.dp).background(GatePalette.glassStrong), contentAlignment = Alignment.Center) {
            Text(month, color = GatePalette.textSecondary, fontSize = 10.sp, lineHeight = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp)
        }
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Text(day, color = GatePalette.textPrimary, fontSize = 17.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun IconTile(icon: ImageVector) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier.size(44.dp).clip(shape).background(GatePalette.glass).border(0.5.dp, GatePalette.stroke, shape),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = GatePalette.textPrimary, modifier = Modifier.size(21.dp)) }
}

@Composable
internal fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 22.dp)) {
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(GatePalette.stroke))
        Text(title, color = GatePalette.textPrimary, style = GateType.title, modifier = Modifier.padding(top = 22.dp, bottom = 14.dp))
        content()
    }
}

/** Registered / arrived / waiting side by side, with one bar for the share already in. The dock keeps the live count. */
@Composable
private fun StatusBlock(arrived: Int, total: Int, waiting: Int, ended: Boolean = false) {
    val fraction = if (total == 0) 0f else (arrived.toFloat() / total).coerceIn(0f, 1f)
    val animated by animateFloatAsState(fraction)
    Row(Modifier.fillMaxWidth()) {
        StatFigure(total, stringResource(Res.string.event_gate_registered), GatePalette.textPrimary, Modifier.weight(1f))
        StatFigure(arrived, stringResource(Res.string.event_admission_status_arrived), GatePalette.success, Modifier.weight(1f))
        StatFigure(waiting, stringResource(if (ended) Res.string.event_gate_no_show else Res.string.event_admission_status_waiting), GatePalette.textPrimary, Modifier.weight(1f))
    }
    Spacer(Modifier.height(14.dp))
    Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(GatePalette.glassStrong)) {
        Box(Modifier.fillMaxWidth(animated).fillMaxHeight().clip(CircleShape).background(GatePalette.success))
    }
}

@Composable
private fun StatFigure(value: Int, label: String, color: Color, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("$value", color = color, style = GateType.figure(30.sp))
        Text(label, color = GatePalette.textSecondary, style = GateType.meta)
    }
}

@Composable
private fun GateTabs(selected: GateFilter, all: Int, arrived: Int, waiting: Int, ended: Boolean, onSelect: (GateFilter) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(GatePalette.glass).padding(3.dp)) {
        listOf(
            Triple(GateFilter.ALL, Res.string.event_admission_tab_all, all),
            Triple(GateFilter.ARRIVED, Res.string.event_admission_tab_arrived, arrived),
            Triple(GateFilter.WAITING, if (ended) Res.string.event_gate_tab_no_show else Res.string.event_admission_tab_waiting, waiting),
        ).forEach { (tab, label, count) ->
            val active = tab == selected
            val color = if (active) GatePalette.background else GatePalette.textSecondary
            Box(
                Modifier.weight(1f).height(34.dp).clip(CircleShape)
                    .background(if (active) GatePalette.textPrimary else Color.Transparent).clickable { onSelect(tab) },
                contentAlignment = Alignment.Center,
            ) {
                Text("${stringResource(label)} $count", color = color, style = GateType.label, maxLines = 1)
            }
        }
    }
}

@Composable
private fun GateSearch(value: String, onChange: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(12.dp)).background(GatePalette.glass).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = GatePalette.textSecondary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(stringResource(Res.string.event_admission_search), color = GatePalette.textSecondary, style = GateType.meta.copy(fontSize = 16.sp))
            BasicTextField(value, onChange, singleLine = true, modifier = Modifier.fillMaxWidth(),
                textStyle = GateType.meta.copy(fontSize = 16.sp, color = GatePalette.textPrimary), cursorBrush = SolidColor(GatePalette.success))
        }
    }
}

@Composable
private fun GuestLine(guest: CommunityEventRegistrationDto, arrival: EventAttendanceDto?, highlighted: Boolean, onClick: (() -> Unit)?) {
    val name = guest.displayName.ifBlank { stringResource(Res.string.community_good4_ogrencisi) }
    val tint = AvatarTints[(guest.userId.hashCode() and Int.MAX_VALUE) % AvatarTints.size]
    val initials = name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(enabled = onClick != null) { onClick?.invoke() }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(tint.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
            Text(initials, color = if (GatePalette.isDark) tint else GatePalette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(name, color = if (highlighted) GatePalette.success else GatePalette.textPrimary, style = GateType.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (arrival != null) stringResource(
                    Res.string.event_admission_checked_in_at, gateClock(arrival.checkedInAt),
                    stringResource(if (arrival.method == "qr") Res.string.event_admission_method_qr else Res.string.event_admission_method_manual),
                ) else stringResource(Res.string.event_admission_registered_at, gateClock(guest.registeredAt)),
                color = GatePalette.textSecondary, style = GateType.meta, maxLines = 1,
            )
        }
        if (arrival != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(GatePalette.success))
                Text(stringResource(Res.string.event_admission_status_arrived), color = GatePalette.success, style = GateType.label)
            }
        } else {
            Text(stringResource(if (onClick == null) Res.string.event_gate_no_show else Res.string.event_admission_status_waiting), color = GatePalette.textSecondary, style = GateType.label)
        }
    }
}

/**
 * Pinned controls. Once the page scrolls the bar gains a backing cut from the same stage-light backdrop
 * that sits behind it, so it blends into the page instead of drawing a flat band, plus the event title.
 */
@Composable
private fun TopBar(imageUrl: String, title: String, scrim: Float, titleAlpha: Float, onBack: () -> Unit, onEdit: (() -> Unit)?, onMore: (() -> Unit)?) {
    PageTopBar(imageUrl, title, scrim, titleAlpha, onBack) {
        if (onEdit != null) GlassCircle(Icons.Rounded.Edit, stringResource(Res.string.event_gate_edit), onEdit)
        if (onMore != null) GlassCircle(Icons.Rounded.MoreHoriz, stringResource(Res.string.event_gate_more), onMore)
    }
}

/** Event page bar: floating buttons over the page; once scrolled, a slice of the backdrop slides in behind them. */
@Composable
internal fun PageTopBar(imageUrl: String, title: String, scrim: Float, titleAlpha: Float, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        if (scrim > 0f) {
            Box(Modifier.matchParentSize().alpha(scrim).clipToBounds().background(GatePalette.background)) {
                Backdrop(imageUrl, Modifier.wrapContentHeight(Alignment.Top, unbounded = true))
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(0.5.dp).background(GatePalette.stroke))
            }
        }
        // The buttons keep their own row above the cover, as on Luma, so they never sit on the artwork.
        Box(Modifier.fillMaxWidth().statusBarsPadding().height(TopBarHeight).padding(horizontal = 16.dp)) {
            GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.event_gate_back), onBack, Modifier.align(Alignment.CenterStart))
            Text(
                title, color = GatePalette.textPrimary, style = GateType.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 96.dp).alpha(titleAlpha),
            )
            Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(8.dp), content = actions)
        }
    }
}

internal val TopBarHeight = 60.dp

@Composable
internal fun GlassCircle(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 42.dp) {
    Box(
        modifier.size(size).clip(CircleShape).background(GatePalette.glassStrong).border(0.5.dp, GatePalette.stroke, CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, tint = GatePalette.textPrimary, modifier = Modifier.size(20.dp)) }
}

/** The answer to the last scan, right above the scan button where the gatekeeper is looking. */
@Composable
private fun ScanAnswer(result: AdmissionResult?, error: String?, notice: String?, arrivals: Map<String, EventAttendanceDto>, onClear: () -> Unit, onUndo: (() -> Unit)?) {
    val (accent, icon) = when {
        error != null -> GatePalette.error to Icons.Rounded.ErrorOutline
        result == null && notice != null -> GatePalette.success to Icons.Rounded.CheckCircle
        result?.outcome == AdmissionOutcome.ADMITTED -> GatePalette.success to Icons.Rounded.CheckCircle
        result?.outcome == AdmissionOutcome.ALREADY_IN -> GatePalette.warning to Icons.Rounded.History
        else -> GatePalette.textSecondary to Icons.Rounded.History
    }
    val time = result?.let { arrivals[it.userId]?.checkedInAt }?.let(::gateClock).orEmpty()
    val title = when {
        error != null -> stringResource(Res.string.event_admission_result_failed)
        result == null -> notice.orEmpty()
        else -> result.name
    }
    val subtitle = when {
        error != null -> error
        result == null -> ""
        result?.outcome == AdmissionOutcome.ADMITTED -> stringResource(Res.string.event_admission_result_admitted, time)
        result?.outcome == AdmissionOutcome.ALREADY_IN -> stringResource(Res.string.event_admission_result_already, time)
        else -> stringResource(Res.string.event_admission_result_undone)
    }
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth()
            .clip(RoundedCornerShape(20.dp)).background(GatePalette.toast)
            .border(0.5.dp, GatePalette.stroke, RoundedCornerShape(20.dp)).clickable(onClick = onClear)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(accent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = GatePalette.textPrimary, style = GateType.headline.copy(fontWeight = FontWeight.SemiBold), maxLines = if (result == null && error == null) 2 else 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotEmpty()) Text(subtitle, color = accent, style = GateType.meta, maxLines = 2)
        }
        if (onUndo != null) {
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.height(34.dp).clip(CircleShape).background(GatePalette.glassStrong).clickable(onClick = onUndo).padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(Res.string.event_gate_undo), color = GatePalette.textPrimary, style = GateType.label) }
        }
    }
}

/** After the event: how people came in, for the community's report. */
@Composable
private fun SummaryLine(attendance: List<EventAttendanceDto>) {
    val qr = attendance.count { it.method == "qr" }
    Text(
        stringResource(Res.string.event_gate_summary_methods, qr, attendance.size - qr),
        color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 12.dp),
    )
}

@Composable
private fun ExportDock(onExport: () -> Unit) {
    Box(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(0f to Color.Transparent, 0.3f to GatePalette.background.copy(alpha = 0.94f), 0.5f to GatePalette.background))
            .navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 30.dp, bottom = 10.dp),
    ) {
        Box(Modifier.fillMaxWidth().clip(CircleShape).background(GatePalette.dock).border(0.5.dp, GatePalette.stroke, CircleShape).padding(6.dp)) {
            Row(
                Modifier.fillMaxWidth().height(50.dp).clip(CircleShape).background(GatePalette.textPrimary).clickable(onClick = onExport),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.IosShare, null, tint = GatePalette.background, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.event_gate_export), color = GatePalette.background, style = GateType.body.copy(fontWeight = FontWeight.SemiBold))
            }
        }
    }
}

/** Floating dock like a tab bar: the live head count on the left, the one action that matters at the door on the right. */
@Composable
private fun ScanDock(arrived: Int, total: Int, enabled: Boolean, label: String, onScan: () -> Unit) {
    Box(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(0f to Color.Transparent, 0.3f to GatePalette.background.copy(alpha = 0.94f), 0.5f to GatePalette.background))
            .navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 30.dp, bottom = 10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().clip(CircleShape).background(GatePalette.dock).border(0.5.dp, GatePalette.stroke, CircleShape).padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.padding(start = 14.dp, end = 14.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("$arrived", color = GatePalette.textPrimary, style = GateType.figure(19.sp))
                    Text("/$total", color = GatePalette.textSecondary, style = GateType.label)
                }
                Text(stringResource(Res.string.event_gate_inside), color = GatePalette.textSecondary, style = GateType.caption.copy(fontWeight = FontWeight.Normal), modifier = Modifier.padding(top = 2.dp))
            }
            Row(
                Modifier.weight(1f).height(50.dp).clip(CircleShape).background(GatePalette.textPrimary)
                    .alpha(if (enabled) 1f else 0.5f).clickable(enabled = enabled, onClick = onScan),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.QrCodeScanner, null, tint = GatePalette.background, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(label, color = GatePalette.background, style = GateType.body.copy(fontWeight = FontWeight.SemiBold))
            }
        }
    }
}

private fun gateClock(epochSeconds: Long): String {
    if (epochSeconds <= 0) return "--:--"
    val t = Instant.fromEpochSeconds(epochSeconds).toLocalDateTime(TimeZone.currentSystemDefault())
    return "${t.hour.toString().padStart(2, '0')}:${t.minute.toString().padStart(2, '0')}"
}
