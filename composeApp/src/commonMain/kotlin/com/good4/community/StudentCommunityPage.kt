package com.good4.community

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.good4.core.presentation.GatePalette
import good4.composeapp.generated.resources.*
import kotlinx.datetime.LocalDateTime
import org.jetbrains.compose.resources.stringResource

private enum class CommunityPageTab { Upcoming, Past, Coupons }

private const val DescriptionPreviewChars = 140

/**
 * A community's own page for students, in the Discover page's language (after Luma's calendar page):
 * cover, the story-ring avatar, one follow button, then its events and coupons behind three quiet filters.
 * Pure UI: the caller passes what to show and gets the taps back.
 */
@Composable
internal fun StudentCommunityPage(
    now: LocalDateTime,
    community: Community,
    followed: Boolean,
    followLoading: Boolean,
    followerCount: Int?,
    upcoming: List<CommunityEntry>,
    past: List<CommunityEntry>,
    coupons: List<CommunityEntry>,
    registeredEventIds: Set<String>,
    loading: Boolean,
    error: String?,
    onBack: () -> Unit,
    onToggleFollow: () -> Unit,
    onOpenEvent: (CommunityEntry) -> Unit,
    onOpenCoupon: (CommunityEntry) -> Unit,
    onOpenInstagram: (String) -> Unit,
    onRetry: () -> Unit,
    /** The live quiz the community is running now, shown under the header. */
    liveQuiz: (@Composable () -> Unit)? = null,
    /** The student's run card, in communities that have one. */
    runCard: (@Composable () -> Unit)? = null,
    canLoadMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    onBlock: (() -> Unit)? = null,
) {
    if (GatePalette.isDark) DarkPageSystemBars()
    val listState = rememberLazyListState()
    var tab by rememberSaveable(community.id) { mutableStateOf(CommunityPageTab.Upcoming) }
    // The bar stays clear over the cover and only takes the name once the header has scrolled away.
    val pastHeader by remember { derivedStateOf { listState.firstVisibleItemIndex >= 2 } }
    val barScrim by animateFloatAsState(if (pastHeader) 1f else 0f)
    val sortedUpcoming = remember(upcoming) { upcoming.sortedBy { it.data.date + it.data.time } }
    val sortedPast = remember(past) { past.sortedByDescending { it.data.date + it.data.time } }

    ProvideGateType {
        Box(Modifier.fillMaxSize().background(GatePalette.background)) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
                item(key = "cover") { CoverWithAvatar(community, hasUpcoming = upcoming.isNotEmpty()) }
                item(key = "header") {
                    ProfileHeader(
                        community, followed, followLoading, followerCount, upcoming.size, onToggleFollow, onOpenInstagram,
                        Modifier.padding(horizontal = 20.dp),
                    )
                }
                liveQuiz?.let { quiz -> item(key = "live-quiz") { Box(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)) { quiz() } } }
                runCard?.let { card -> item(key = "run-card") { Box(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)) { card() } } }
                item(key = "tabs") {
                    Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 28.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterPill(stringResource(Res.string.community_yaklasan), tab == CommunityPageTab.Upcoming, count = upcoming.size.takeIf { it > 0 }) { tab = CommunityPageTab.Upcoming }
                        FilterPill(stringResource(Res.string.community_gecmis), tab == CommunityPageTab.Past) { tab = CommunityPageTab.Past }
                        FilterPill(stringResource(Res.string.community_coupon_tab), tab == CommunityPageTab.Coupons, count = coupons.size.takeIf { it > 0 }) { tab = CommunityPageTab.Coupons }
                    }
                }

                val pad = Modifier.padding(horizontal = 20.dp)
                when {
                    error != null && upcoming.isEmpty() && past.isEmpty() && coupons.isEmpty() ->
                        item(key = "error") { Box(pad) { ErrorLine(error, onRetry) } }
                    loading && upcoming.isEmpty() && past.isEmpty() && coupons.isEmpty() ->
                        item(key = "loading") { LoadingLine() }
                    tab == CommunityPageTab.Coupons -> {
                        if (coupons.isEmpty()) item(key = "coupons-empty") { Box(pad) { QuietNote(stringResource(Res.string.community_coupon_empty)) } }
                        else items(coupons, key = { "coupon-${it.id}" }) { coupon ->
                            DiscoverCouponCard(
                                CommunityFeaturedEvent(community, coupon), now,
                                pad.padding(top = 12.dp).fillMaxWidth(),
                            ) { onOpenCoupon(coupon) }
                        }
                    }
                    else -> {
                        val all = if (tab == CommunityPageTab.Upcoming) sortedUpcoming else sortedPast
                        // The next event leads as a poster card; the rest follow as rows.
                        val next = all.firstOrNull().takeIf { tab == CommunityPageTab.Upcoming }
                        if (next != null) item(key = "next-${next.id}") {
                            NextEventCard(next, next.id in registeredEventIds, now, pad.padding(top = 18.dp)) { onOpenEvent(next) }
                        }
                        val events = if (next != null) all.drop(1) else all
                        if (all.isEmpty()) item(key = "events-empty-$tab") {
                            Box(pad) {
                                QuietNote(
                                    stringResource(if (tab == CommunityPageTab.Upcoming) Res.string.community_yaklasan_etkinlik_yok else Res.string.community_gecmis_etkinlik_yok)
                                )
                            }
                        } else if (events.isNotEmpty()) events.groupBy { it.data.date }.forEach { (date, dayEvents) ->
                            item(key = "day-$tab-$date") { Box(pad) { DayLine(date, now) } }
                            itemsIndexed(dayEvents, key = { _, it -> "event-$tab-${it.id}" }) { index, entry ->
                                Box(pad) {
                                    DiscoverEventRow(
                                        CommunityFeaturedEvent(community, entry), entry.id in registeredEventIds, now,
                                        divider = index < dayEvents.lastIndex, showHost = false,
                                    ) { onOpenEvent(entry) }
                                }
                            }
                        }
                    }
                }
                if (canLoadMore && !loading) item(key = "load-more") {
                    Box(Modifier.padding(horizontal = 20.dp)) { ShowMoreLine(stringResource(Res.string.community_load_more), onLoadMore) }
                }
            }
            DiscoverTopBar(community.data.name, barScrim, onBack, titleAlpha = barScrim) {
                if (onBlock != null) {
                    var menuOpen by remember(community.id) { mutableStateOf(false) }
                    Box {
                        GlassCircle(Icons.Outlined.MoreVert, stringResource(Res.string.community_diger_islemler), { menuOpen = true }, size = 40.dp)
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, containerColor = GatePalette.dock) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.community_toplulugu_engelle), color = GatePalette.error, style = GateType.label) },
                                leadingIcon = { Icon(Icons.Outlined.Block, null, tint = GatePalette.error) },
                                onClick = { menuOpen = false; onBlock() },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Cover across the top, fading into the page; the avatar sits half over its lower edge. */
@Composable
private fun CoverWithAvatar(community: Community, hasUpcoming: Boolean) {
    val coverHeight = 190.dp
    val avatar = 104.dp
    Box(Modifier.fillMaxWidth().height(coverHeight + avatar / 2)) {
        Box(Modifier.fillMaxWidth().height(coverHeight)) {
            if (community.data.coverUrl.isNotBlank()) {
                AsyncImage(community.data.coverUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize().background(GatePalette.glassStrong))
            } else {
                Box(Modifier.matchParentSize().background(Brush.linearGradient(communityAvatarGradient(community))))
            }
            // A soft shade at the top keeps the status bar and back button readable on bright covers.
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.28f), 0.35f to Color.Transparent, 0.55f to Color.Transparent, 1f to GatePalette.background)
                )
            )
        }
        val ring = if (hasUpcoming) Modifier.border(3.dp, Brush.linearGradient(StoryRing), CircleShape)
        else Modifier.border(1.dp, GatePalette.stroke, CircleShape)
        Box(
            Modifier.align(Alignment.BottomStart).padding(start = 20.dp).size(avatar)
                .clip(CircleShape).background(GatePalette.background).then(ring).padding(6.dp),
        ) {
            CommunityAvatar(community, avatar - 12.dp, (avatar - 12.dp) / 2)
        }
    }
}

@Composable
private fun ProfileHeader(
    community: Community,
    followed: Boolean,
    followLoading: Boolean,
    followerCount: Int?,
    upcomingCount: Int,
    onToggleFollow: () -> Unit,
    onOpenInstagram: (String) -> Unit,
    modifier: Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        Text(
            community.data.name, color = GatePalette.textPrimary,
            style = GateType.title.copy(fontSize = 28.sp, lineHeight = 33.sp),
            modifier = Modifier.padding(top = 14.dp),
        )
        if (community.data.university.isNotBlank()) {
            Text(community.data.university, color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 4.dp))
        }
        val stats = listOfNotNull(
            followerCount?.let { stringResource(Res.string.community_profile_followers, it) },
            if (upcomingCount > 0) stringResource(Res.string.discover_upcoming_count, upcomingCount) else null,
        )
        if (stats.isNotEmpty()) {
            Text(
                stats.joinToString("  ·  "), color = GatePalette.textPrimary, style = GateType.label,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
        val instagram = community.data.instagram
        if (instagram.isNotBlank()) {
            Row(
                Modifier.padding(top = 12.dp).clip(CircleShape).background(GatePalette.glass).border(0.5.dp, GatePalette.stroke, CircleShape)
                    .clickable { onOpenInstagram(InstagramHandle.profileUrl(instagram)) }.padding(start = 10.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(InstagramGlyph, null, tint = GatePalette.textPrimary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(7.dp))
                Text("@$instagram", color = GatePalette.textPrimary, style = GateType.label, maxLines = 1)
            }
        }
        val description = community.data.description.trim()
        if (description.isNotEmpty()) {
            var expanded by rememberSaveable(community.id) { mutableStateOf(false) }
            val long = description.length > DescriptionPreviewChars
            Text(
                description, color = GatePalette.textSecondary, style = GateType.body,
                maxLines = if (expanded || !long) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 12.dp),
            )
            if (long) Text(
                stringResource(if (expanded) Res.string.community_daha_az_goster else Res.string.community_devamini_gor),
                color = GatePalette.textPrimary, style = GateType.label,
                modifier = Modifier.padding(top = 4.dp).clip(CircleShape).clickable { expanded = !expanded }.padding(vertical = 4.dp),
            )
        }
        Box(
            Modifier.padding(top = 18.dp).fillMaxWidth().height(46.dp).clip(CircleShape)
                .background(if (followed) GatePalette.glassStrong else GatePalette.textPrimary)
                .clickable(enabled = !followLoading, onClick = onToggleFollow),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(if (followed) Res.string.discover_following else Res.string.discover_follow),
                color = if (followed) GatePalette.textPrimary else GatePalette.background, style = GateType.label.copy(fontSize = 15.sp),
            )
        }
    }
}

/** The next event as a poster: the one thing on this page a student is most likely here for. */
@Composable
private fun NextEventCard(entry: CommunityEntry, registered: Boolean, now: LocalDateTime, modifier: Modifier, onClick: () -> Unit) {
    val data = entry.data
    val shape = RoundedCornerShape(18.dp)
    Column(modifier.fillMaxWidth()) {
        Text(
            stringResource(Res.string.community_profile_next_event), color = GatePalette.textSecondary, style = GateType.label,
            modifier = Modifier.padding(bottom = 10.dp),
        )
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(shape).border(0.5.dp, GatePalette.stroke, shape).clickable(onClick = onClick),
        ) {
            if (data.imageUrl.isNotBlank()) FittedPoster(data.imageUrl, null, Modifier.matchParentSize(), blur = 20.dp)
            else Box(Modifier.matchParentSize().background(Brush.linearGradient(PosterFallback)))
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.78f))))
            Row(Modifier.align(Alignment.TopStart).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (data.isLive(now)) PosterBadge(stringResource(Res.string.event_gate_live), dot = true)
                if (registered) PosterBadge(stringResource(Res.string.community_kayitlisin))
            }
            Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                val (lead, weekday) = eventDayHeading(data.date, now.date) ?: (data.date to "")
                Text(
                    listOf(lead, weekday, data.time).filter { it.isNotBlank() }.joinToString(" · "),
                    color = Color.White.copy(alpha = 0.8f), style = GateType.label,
                )
                Text(
                    data.title, color = Color.White, style = GateType.title.copy(fontSize = 22.sp, lineHeight = 26.sp),
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp),
                )
                if (data.location.isNotBlank()) Text(
                    data.location, color = Color.White.copy(alpha = 0.8f), style = GateType.meta,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun PosterBadge(label: String, dot: Boolean = false) {
    Row(
        Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFF3DDC97)))
            Spacer(Modifier.width(5.dp))
        }
        Text(label, color = Color.White, style = GateType.caption.copy(fontSize = 12.sp, lineHeight = 15.sp))
    }
}
