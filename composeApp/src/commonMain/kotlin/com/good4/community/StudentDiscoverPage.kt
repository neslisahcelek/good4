package com.good4.community

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.good4.core.presentation.GatePalette
import good4.composeapp.generated.resources.*
import kotlinx.datetime.LocalDateTime
import org.jetbrains.compose.resources.stringResource

private val DiscoverThumb = 64.dp
private val DiscoverGap = 14.dp
private const val EventsPreview = 6

/** Letter avatars get one of these, so communities without a logo still tell apart. */
internal val AvatarGradients = listOf(
    listOf(Color(0xFF0B5A3A), Color(0xFF2FB36D)),
    listOf(Color(0xFF3B2A8C), Color(0xFF7B61FF)),
    listOf(Color(0xFF8C2A3B), Color(0xFFF0645A)),
    listOf(Color(0xFF9A5B00), Color(0xFFF2B233)),
    listOf(Color(0xFF0B4F6C), Color(0xFF2BB5D8)),
    listOf(Color(0xFF701A75), Color(0xFFD946EF)),
    listOf(Color(0xFF9A3412), Color(0xFFFB923C)),
    listOf(Color(0xFF1E3A8A), Color(0xFF3B82F6)),
    listOf(Color(0xFF115E59), Color(0xFF14B8A6)),
    listOf(Color(0xFF9D174D), Color(0xFFF43F5E)),
    listOf(Color(0xFF3F6212), Color(0xFF84CC16)),
    listOf(Color(0xFF334155), Color(0xFF64748B)),
)

internal fun avatarGradientIndex(name: String): Int =
    (name.trim().lowercase().hashCode() and Int.MAX_VALUE) % AvatarGradients.size

internal fun avatarGradient(name: String): List<Color> = AvatarGradients[avatarGradientIndex(name)]

/**
 * Assigns each community a stable gradient while avoiding collisions across the list.
 * Logo-less communities pick first so side-by-side letter avatars stay visually distinct.
 */
internal fun assignCommunityAvatarGradients(communities: List<Community>): Map<String, List<Color>> {
    if (communities.isEmpty()) return emptyMap()
    val result = LinkedHashMap<String, List<Color>>(communities.size)
    val used = BooleanArray(AvatarGradients.size)
    var usedCount = 0
    for (community in communities.sortedWith(compareBy<Community>({ it.data.logoUrl.isNotBlank() }, { it.id }))) {
        if (usedCount == AvatarGradients.size) {
            used.fill(false)
            usedCount = 0
        }
        var idx = avatarGradientIndex(community.data.name)
        while (used[idx]) {
            idx = (idx + 1) % AvatarGradients.size
        }
        used[idx] = true
        usedCount++
        result[community.id] = AvatarGradients[idx]
    }
    return result
}

internal val LocalCommunityAvatarGradients = staticCompositionLocalOf<Map<String, List<Color>>> { emptyMap() }

@Composable
internal fun communityAvatarGradient(community: Community): List<Color> =
    LocalCommunityAvatarGradients.current[community.id] ?: avatarGradient(community.data.name)

/**
 * The student's Topluluklar page in the event pages' language, after Luma's Discover:
 * a large title, one search pill, two quiet filters, then events by day, coupons, and the communities.
 * Pure UI: the caller passes what to show and gets the taps back.
 */
@Composable
internal fun StudentDiscoverPage(
    now: LocalDateTime,
    query: String,
    onQuery: (String) -> Unit,
    followedOnly: Boolean,
    onFollowedOnly: (Boolean) -> Unit,
    events: List<CommunityFeaturedEvent>,
    registeredEventIds: Set<String>,
    eventsLoading: Boolean,
    eventsError: String?,
    coupons: List<CommunityFeaturedEvent>,
    communities: List<Community>,
    followedCommunityIds: Set<String>,
    upcomingByCommunity: Map<String, Int>,
    communitiesLoading: Boolean,
    showApply: Boolean,
    onBack: () -> Unit,
    onOpenEvent: (CommunityFeaturedEvent) -> Unit,
    onOpenCoupon: (CommunityFeaturedEvent) -> Unit,
    onOpenCommunity: (Community) -> Unit,
    onToggleFollow: (Community) -> Unit,
    onRetryEvents: () -> Unit,
    onApply: () -> Unit,
    communitiesError: String? = null,
    onRetryCommunities: () -> Unit = {},
    couponsError: String? = null,
    blockedCount: Int = 0,
    onUnblockAll: () -> Unit = {},
) {
    if (GatePalette.isDark) DarkPageSystemBars()
    val listState = rememberLazyListState()
    // Coupons get their own box next to the filters, so the main view stays communities + events.
    var couponsTab by rememberSaveable { mutableStateOf(false) }
    val searching = query.isNotBlank()
    val trimmedQuery = remember(query) { query.trim() }
    val shownEvents = remember(events, followedOnly, followedCommunityIds, searching, trimmedQuery) {
        events
            .filter { !followedOnly || it.community.id in followedCommunityIds }
            .filter {
                !searching ||
                    it.entry.data.title.contains(trimmedQuery, ignoreCase = true) ||
                    it.community.data.name.contains(trimmedQuery, ignoreCase = true) ||
                    it.entry.data.location.contains(trimmedQuery, ignoreCase = true)
            }
            .sortedBy { it.entry.data.date + it.entry.data.time }
    }
    val shownCoupons = remember(coupons, searching, trimmedQuery) {
        coupons.filter {
            !searching ||
                it.entry.data.title.contains(trimmedQuery, ignoreCase = true) ||
                it.community.data.name.contains(trimmedQuery, ignoreCase = true)
        }
    }
    val shownCommunities = remember(communities, followedOnly, followedCommunityIds, searching, trimmedQuery) {
        communities
            .filter { !followedOnly || it.id in followedCommunityIds }
            .filter {
                !searching ||
                    it.data.name.contains(trimmedQuery, ignoreCase = true) ||
                    it.data.description.contains(trimmedQuery, ignoreCase = true)
            }
    }
    // The next few events lead; the rest open on request so the page doesn't turn into one long list.
    var allEvents by remember { mutableStateOf(false) }
    val visibleEvents = remember(shownEvents, allEvents, searching) {
        if (allEvents || searching) shownEvents else shownEvents.take(EventsPreview)
    }
    val days = remember(visibleEvents) { visibleEvents.groupBy { it.entry.data.date }.toList() }
    val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 } }
    val barScrim by animateFloatAsState(if (scrolled) 1f else 0f)

    val existingGradients = LocalCommunityAvatarGradients.current
    val avatarGradients = remember(communities, existingGradients) {
        if (existingGradients.isNotEmpty()) existingGradients else assignCommunityAvatarGradients(communities)
    }

    CompositionLocalProvider(LocalCommunityAvatarGradients provides avatarGradients) {
    ProvideGateType {
        Box(Modifier.fillMaxSize().background(GatePalette.background)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 40.dp),
            ) {
                item(key = "top-space") { Spacer(Modifier.statusBarsPadding().height(60.dp)) }
                item(key = "search") { SearchPill(query, onQuery) }
                item(key = "filters") {
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterPill(stringResource(Res.string.campus_closet_all), !couponsTab && !followedOnly) { couponsTab = false; onFollowedOnly(false) }
                        FilterPill(stringResource(Res.string.community_takip_ettiklerim), !couponsTab && followedOnly) { couponsTab = false; onFollowedOnly(true) }
                        FilterPill(stringResource(Res.string.community_coupon_tab), couponsTab, count = coupons.size.takeIf { it > 0 }) { couponsTab = true }
                    }
                }

                if (couponsTab) {
                    when {
                        couponsError != null && shownCoupons.isEmpty() -> item(key = "coupons-error") { ErrorLine(couponsError, onRetryCommunities) }
                        shownCoupons.isEmpty() -> item(key = "coupons-empty") {
                            QuietNote(stringResource(if (searching) Res.string.discover_no_results else Res.string.community_coupon_empty))
                        }
                        else -> items(shownCoupons, key = { "coupon-${it.entry.id}" }) { coupon ->
                            DiscoverCouponCard(coupon, now, Modifier.padding(top = 12.dp).fillMaxWidth()) { onOpenCoupon(coupon) }
                        }
                    }
                } else {
                // Communities first, on one shelf: the page is theirs, so they shouldn't wait at the bottom.
                // A failed load or follow shows above the shelf, so it is never lost behind the cards.
                if (communitiesError != null) item(key = "communities-error") {
                    Box(Modifier.padding(top = 12.dp)) { ErrorLine(communitiesError, onRetryCommunities) }
                }
                when {
                    communitiesError != null && shownCommunities.isEmpty() -> Unit
                    communitiesLoading && shownCommunities.isEmpty() -> item(key = "communities-loading") { LoadingLine() }
                    shownCommunities.isEmpty() -> if (!searching) item(key = "communities-empty") {
                        QuietNote(stringResource(Res.string.community_henuz_bir_toplulugu_takip_etmiyorsun))
                    }
                    else -> item(key = "communities") {
                        EdgeToEdgeRow(Modifier.padding(top = 16.dp), gap = 8.dp) {
                            items(shownCommunities, key = { "community-${it.id}" }) { community ->
                                CommunityStory(
                                    community, followed = community.id in followedCommunityIds, upcoming = upcomingByCommunity[community.id] ?: 0,
                                    onOpen = { onOpenCommunity(community) }, onToggleFollow = { onToggleFollow(community) },
                                )
                            }
                        }
                    }
                }

                // Events, by day.
                item(key = "events-heading") { SectionHeading(stringResource(Res.string.community_yaklasan_etkinlikler)) }
                when {
                    eventsError != null && shownEvents.isEmpty() -> item(key = "events-error") { ErrorLine(eventsError, onRetryEvents) }
                    eventsLoading && shownEvents.isEmpty() -> item(key = "events-loading") { LoadingLine() }
                    shownEvents.isEmpty() -> item(key = "events-empty") {
                        QuietNote(
                            when {
                                searching -> stringResource(Res.string.discover_no_results)
                                followedOnly -> stringResource(Res.string.discover_events_empty_followed)
                                else -> stringResource(Res.string.community_yaklasan_etkinlik_yok)
                            }
                        )
                    }
                    else -> {
                        days.forEach { (date, dayEvents) ->
                            item(key = "day-$date") { DayLine(date, now) }
                            itemsIndexed(dayEvents, key = { _, it -> "event-${it.entry.id}" }) { index, event ->
                                DiscoverEventRow(event, event.entry.id in registeredEventIds, now, divider = index < dayEvents.lastIndex) { onOpenEvent(event) }
                            }
                        }
                        if (!searching && shownEvents.size > EventsPreview) item(key = "events-more") {
                            ShowMoreLine(
                                if (allEvents) stringResource(Res.string.discover_fewer_events)
                                else stringResource(Res.string.discover_all_events, shownEvents.size),
                            ) { allEvents = !allEvents }
                        }
                    }
                }

                }

                if (showApply && !searching && !couponsTab) item(key = "apply") {
                    CommunityApplyCard(pending = false, onApply = onApply, modifier = Modifier.padding(top = 28.dp))
                }
                if (blockedCount > 0 && !searching) item(key = "unblock") {
                    ShowMoreLine(stringResource(Res.string.community_unblock_count, blockedCount), onUnblockAll)
                }
            }
            DiscoverTopBar(stringResource(Res.string.discover_communities), barScrim, onBack)
        }
    }
    }
}

@Composable
internal fun SearchPill(query: String, onQuery: (String) -> Unit, hint: String? = null) {
    Row(
        Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(14.dp)).background(GatePalette.glass)
            .border(0.5.dp, GatePalette.stroke, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = GatePalette.textSecondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) Text(hint ?: stringResource(Res.string.discover_search_hint), color = GatePalette.textSecondary, style = GateType.body.copy(fontWeight = FontWeight.Normal))
            BasicTextField(
                value = query, onValueChange = onQuery, singleLine = true,
                textStyle = GateType.body.copy(color = GatePalette.textPrimary, fontWeight = FontWeight.Normal),
                cursorBrush = SolidColor(GatePalette.textPrimary), modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            Icon(
                Icons.Rounded.Close, stringResource(Res.string.notification_close), tint = GatePalette.textSecondary,
                modifier = Modifier.size(28.dp).clip(CircleShape).clickable { onQuery("") }.padding(5.dp),
            )
        }
    }
}

@Composable
internal fun FilterPill(label: String, selected: Boolean, count: Int? = null, onClick: () -> Unit) {
    Box(
        Modifier.height(34.dp).clip(CircleShape)
            .background(if (selected) GatePalette.textPrimary else GatePalette.glass)
            .border(0.5.dp, if (selected) Color.Transparent else GatePalette.stroke, CircleShape)
            .clickable(onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = if (selected) GatePalette.background else GatePalette.textPrimary, style = GateType.label)
            if (count != null) Text(
                count.toString(), color = if (selected) GatePalette.background.copy(alpha = 0.6f) else GatePalette.textSecondary,
                style = GateType.label, modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
}

@Composable
internal fun SectionHeading(text: String) {
    Text(text, color = GatePalette.textPrimary, style = GateType.title, modifier = Modifier.padding(top = 32.dp))
}

@Composable
internal fun DayLine(date: String, now: LocalDateTime) {
    val (lead, weekday) = eventDayHeading(date, now.date) ?: (date to "")
    Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 2.dp)) {
        Text(lead, color = GatePalette.textPrimary, style = GateType.headline.copy(fontWeight = FontWeight.SemiBold))
        if (weekday.isNotBlank()) Text(" / $weekday", color = GatePalette.textSecondary, style = GateType.headline)
    }
}

/** Luma's row: square cover on the left; time, title, host and place stacked beside it. */
@Composable
internal fun DiscoverEventRow(event: CommunityFeaturedEvent, registered: Boolean, now: LocalDateTime, divider: Boolean, showHost: Boolean = true, onClick: () -> Unit) {
    val data = event.entry.data
    val live = data.isLive(now)
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.Top) {
            EventThumb(event.entry)
            Spacer(Modifier.width(DiscoverGap))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (live) {
                        Pill(stringResource(Res.string.event_gate_live), GatePalette.success, dot = true)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(data.time.ifBlank { "--:--" }, color = GatePalette.textSecondary, style = GateType.label)
                    if (registered) {
                        Spacer(Modifier.width(8.dp))
                        Pill(stringResource(Res.string.community_kayitlisin), GatePalette.success)
                    }
                }
                Text(data.title, color = GatePalette.textPrimary, style = GateType.headline.copy(fontSize = 16.sp, lineHeight = 20.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (showHost) Row(verticalAlignment = Alignment.CenterVertically) {
                    CommunityAvatar(event.community, 16.dp, 4.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(event.community.data.name, color = GatePalette.textSecondary, style = GateType.meta.copy(fontSize = 13.sp, lineHeight = 17.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (data.location.isNotBlank()) MetaLine(Icons.Outlined.LocationOn, data.location)
            }
        }
        if (divider) Box(Modifier.padding(start = DiscoverThumb + DiscoverGap).fillMaxWidth().height(0.5.dp).background(GatePalette.stroke))
    }
}

@Composable
private fun EventThumb(entry: CommunityEntry) {
    val shape = RoundedCornerShape(8.dp)
    val modifier = Modifier.size(DiscoverThumb).clip(shape)
    if (entry.data.imageUrl.isNotBlank()) {
        FittedPoster(entry.data.imageUrl, null, modifier.background(GatePalette.glassStrong).border(0.5.dp, GatePalette.stroke, shape), blur = 12.dp)
    } else {
        Box(modifier.background(Brush.linearGradient(PosterFallback)))
    }
}

/** A ticket-like card: the amount is the headline, the deal and the community underneath. */
@Composable
internal fun DiscoverCouponCard(coupon: CommunityFeaturedEvent, now: LocalDateTime, modifier: Modifier = Modifier.width(232.dp), onClick: () -> Unit) {
    val data = coupon.entry.data
    val freeItem = data.discountType == "freeItem"
    val deadline = couponDeadline(data.date, now.date)
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.clip(shape).background(GatePalette.dock).border(1.dp, GatePalette.stroke, shape)
            .clickable(onClick = onClick).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (freeItem) stringResource(Res.string.community_coupon_stub_free)
                else stringResource(if (data.discountType == "fixed") Res.string.community_coupon_stub_fixed else Res.string.community_coupon_stub_percentage, data.discountValue),
                color = GatePalette.textPrimary, style = GateType.figure(26.sp), modifier = Modifier.weight(1f),
            )
            if (deadline != null) Pill(couponDeadlineText(deadline), if (deadline == CouponDeadline.Today || deadline == CouponDeadline.Tomorrow) GatePalette.warning else GatePalette.textSecondary)
        }
        Text(
            if (freeItem && data.freeItem.isNotBlank()) data.freeItem else data.title,
            color = GatePalette.textPrimary, style = GateType.body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp),
        )
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            CommunityAvatar(coupon.community, 16.dp, 4.dp)
            Spacer(Modifier.width(6.dp))
            Text(coupon.community.data.name, color = GatePalette.textSecondary, style = GateType.meta.copy(fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

internal val StoryRing = listOf(Color(0xFFC8EE2E), Color(0xFF2FB36D), Color(0xFF75D9BE))

/**
 * Instagram-story style circle: a coloured ring means the community has something coming up,
 * the small badge follows or unfollows in one tap.
 */
@Composable
private fun CommunityStory(community: Community, followed: Boolean, upcoming: Int, onOpen: () -> Unit, onToggleFollow: () -> Unit) {
    Column(
        Modifier.width(78.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onOpen).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(74.dp)) {
            val ring = if (upcoming > 0) Modifier.border(2.5.dp, Brush.linearGradient(StoryRing), CircleShape)
            else Modifier.border(1.dp, GatePalette.stroke, CircleShape)
            Box(Modifier.matchParentSize().then(ring).padding(5.dp)) {
                CommunityAvatar(community, 64.dp, 32.dp)
            }
            Box(
                Modifier.align(Alignment.BottomEnd).size(24.dp).clip(CircleShape)
                    .background(GatePalette.background).padding(2.dp).clip(CircleShape)
                    .background(if (followed) GatePalette.glassStrong else GatePalette.textPrimary)
                    .clickable(onClick = onToggleFollow),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (followed) Icons.Rounded.Check else Icons.Rounded.Add,
                    contentDescription = stringResource(if (followed) Res.string.discover_following else Res.string.discover_follow),
                    tint = if (followed) GatePalette.textPrimary else GatePalette.background,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        Text(
            community.data.name, color = GatePalette.textPrimary,
            style = GateType.caption.copy(fontSize = 12.sp, lineHeight = 15.sp),
            maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** A horizontal shelf that runs to the screen edges while the page keeps its 20 dp margins. */
@Composable
private fun EdgeToEdgeRow(modifier: Modifier, gap: androidx.compose.ui.unit.Dp = 10.dp, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(gap),
        contentPadding = PaddingValues(horizontal = 20.dp),
        modifier = modifier.layout { measurable, constraints ->
            val extra = 40.dp.roundToPx()
            val placeable = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + extra))
            layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
        },
        content = content,
    )
}

@Composable
internal fun ShowMoreLine(text: String, onClick: () -> Unit) {
    Text(
        text, color = GatePalette.textPrimary, style = GateType.label, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp).clip(CircleShape).background(GatePalette.glass)
            .border(0.5.dp, GatePalette.stroke, CircleShape).clickable(onClick = onClick).padding(12.dp),
    )
}

@Composable
internal fun CommunityAvatar(community: Community, size: androidx.compose.ui.unit.Dp, corner: androidx.compose.ui.unit.Dp) {
    val shape = RoundedCornerShape(corner)
    val modifier = Modifier.size(size).clip(shape)
    if (community.data.logoUrl.isNotBlank()) {
        AsyncImage(community.data.logoUrl, null, contentScale = ContentScale.Crop, modifier = modifier.background(GatePalette.glassStrong))
    } else {
        Box(modifier.background(Brush.linearGradient(communityAvatarGradient(community))), contentAlignment = Alignment.Center) {
            Text(
                community.data.name.trim().take(1).uppercase(), color = Color.White,
                style = GateType.label.copy(fontSize = (size.value * 0.42f).sp, lineHeight = (size.value * 0.42f).sp, fontWeight = FontWeight.SemiBold),
            )
        }
    }
}

@Composable
private fun MetaLine(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = GatePalette.textSecondary, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, color = GatePalette.textSecondary, style = GateType.meta.copy(fontSize = 13.sp, lineHeight = 17.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Pill(label: String, color: Color, dot: Boolean = false) {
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

@Composable
internal fun QuietNote(text: String) {
    Text(text, color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 10.dp))
}

@Composable
internal fun LoadingLine() {
    Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = GatePalette.textSecondary, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
    }
}

@Composable
internal fun ErrorLine(text: String, onRetry: () -> Unit) {
    Text(
        text, color = GatePalette.error, style = GateType.meta, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(14.dp))
            .background(GatePalette.glass).clickable(onClick = onRetry).padding(14.dp),
    )
}

/** Back and the page name on one line; a backdrop fades in once the list scrolls under it. */
@Composable
internal fun DiscoverTopBar(
    title: String, scrim: Float, onBack: () -> Unit, titleAlpha: Float = 1f,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize().alpha(scrim).background(GatePalette.background)) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(0.5.dp).background(GatePalette.stroke))
        }
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.event_gate_back), onBack, size = 40.dp)
            Spacer(Modifier.width(14.dp))
            Text(title, color = GatePalette.textPrimary, style = GateType.title.copy(fontSize = 22.sp, lineHeight = 26.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).alpha(titleAlpha))
            actions()
        }
    }
}
