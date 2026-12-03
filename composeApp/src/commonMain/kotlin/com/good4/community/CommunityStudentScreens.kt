package com.good4.community

import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource


import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.good4.campuscloset.ClosetCard
import com.good4.campuscloset.TiltedIcon
import com.good4.core.presentation.CommunityAccent
import com.good4.core.presentation.components.StandardButtonHeight
import com.good4.core.presentation.AppBackground
import com.good4.core.presentation.BorderMuted
import com.good4.core.presentation.ErrorRed
import com.good4.core.presentation.PrimaryGreen
import com.good4.core.presentation.PistachioGreen
import com.good4.core.presentation.TextPrimary
import com.good4.core.presentation.TextSecondary
import com.good4.core.presentation.SurfaceDefault
import com.good4.core.presentation.components.Good4ConfirmDialog
import com.good4.core.presentation.components.Good4NestedScaffold
import com.good4.core.presentation.components.Good4TopBar
import kotlinx.datetime.LocalDateTime

internal enum class StudentEventFilter(val labelResource: StringResource, val emptyTitleResource: StringResource, val emptySubtitleResource: StringResource) {
    UPCOMING(Res.string.community_yaklasan, Res.string.community_yaklasan_etkinlik_yok, Res.string.community_yeni_etkinlikler_yayinlandiginda_burada_gorunecek),
    REGISTERED(Res.string.community_kayitlarim, Res.string.community_henuz_bir_etkinlige_kayit_olmadin, Res.string.community_yaklasan_etkinlikleri_kesfedip_katilmak_istediklerine_kayit_olabi),
    PAST(Res.string.community_gecmis, Res.string.community_gecmis_etkinlik_yok, Res.string.community_tamamlanan_etkinlikler_burada_gorunecek) ;
    val label: String @Composable get() = stringResource(labelResource)
    val emptyTitle: String @Composable get() = stringResource(emptyTitleResource)
    val emptySubtitle: String @Composable get() = stringResource(emptySubtitleResource)
}

internal enum class StudentEventStatus(val labelResource: StringResource) {
    REGISTERED(Res.string.community_kayitlisin), ENDED(Res.string.reservation_status_completed), FULL(Res.string.community_kontenjan_doldu);
    val label: String @Composable get() = stringResource(labelResource)
}

internal fun studentEventStatus(data: CommunityEntryDto, registered: Boolean, now: LocalDateTime): StudentEventStatus? = when {
    registered -> StudentEventStatus.REGISTERED
    data.hasEnded(now) -> StudentEventStatus.ENDED
    data.capacity > 0 && data.registrationCount >= data.capacity -> StudentEventStatus.FULL
    else -> null
}

@Composable
private fun StudentEventStatusChip(data: CommunityEntryDto, registered: Boolean, now: LocalDateTime) {
    studentEventStatus(data, registered, now)?.let { status ->
        val color = when (status) {
            StudentEventStatus.REGISTERED -> MaterialTheme.colorScheme.primary
            StudentEventStatus.ENDED -> TextSecondary
            StudentEventStatus.FULL -> ErrorRed
        }
        StatusChip(status.label, color)
    }
}

@Composable
internal fun StudentEventRow(entry: CommunityEntry, registered: Boolean, now: LocalDateTime, onClick: () -> Unit) {
    ClosetCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            EventDateTile(entry.data, Modifier.width(60.dp).aspectRatio(CoverImageSpec.ASPECT_RATIO))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(entry.data.title, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(formatEventSchedule(entry.data), color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (entry.data.location.isNotBlank()) {
                    Text(entry.data.location, color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                StudentEventStatusChip(entry.data, registered, now)
            }
            Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = TextSecondary)
        }
    }
}

internal fun studentEventsFor(
    entries: List<CommunityEntry>, filter: StudentEventFilter, registeredEventIds: Set<String>, now: LocalDateTime
): List<CommunityEntry> = entries.filter { entry ->
    entry.data.kind == "event" && entry.data.status == "published" && when (filter) {
        StudentEventFilter.UPCOMING -> !entry.data.hasEnded(now)
        StudentEventFilter.REGISTERED -> entry.id in registeredEventIds
        StudentEventFilter.PAST -> entry.data.hasEnded(now)
    }
}.let { filtered ->
    if (filter == StudentEventFilter.PAST) filtered.sortedByDescending { it.data.date + it.data.time }
    else filtered.sortedBy { it.data.date + it.data.time }
}

@Composable
internal fun StudentEventFilters(
    entries: List<CommunityEntry>, registeredEventIds: Set<String>, now: LocalDateTime,
    selected: StudentEventFilter, onSelect: (StudentEventFilter) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StudentEventFilter.entries.forEach { filter ->
            val icon = when (filter) {
                StudentEventFilter.UPCOMING -> Icons.Outlined.Event
                StudentEventFilter.REGISTERED -> Icons.Outlined.ConfirmationNumber
                StudentEventFilter.PAST -> Icons.Outlined.History
            }
            val accent = when (filter) {
                StudentEventFilter.UPCOMING -> PrimaryGreen
                StudentEventFilter.REGISTERED -> CommunityAccent
                StudentEventFilter.PAST -> TextSecondary
            }
            FilterTile(
                label = filter.label, count = studentEventsFor(entries, filter, registeredEventIds, now).size,
                icon = icon, accent = accent, selected = selected == filter,
                modifier = Modifier.weight(1f), onClick = { onSelect(filter) }
            )
        }
    }
}
