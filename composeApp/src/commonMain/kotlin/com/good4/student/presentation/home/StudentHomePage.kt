package com.good4.student.presentation.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Storefront
import com.good4.community.DarkPageSystemBars
import com.good4.community.GateType
import com.good4.community.ProvideGateType
import com.good4.config.domain.HomeBanner
import com.good4.core.presentation.GatePalette
import com.good4.dining.domain.DailyMeal
import com.good4.product.presentation.product_list.views.CampusPhoto
import com.good4.student.home.HomeShortcut
import good4.composeapp.generated.resources.*
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** One page of the meal stack, as the current widget shows it: title, place and every item. */
data class HomeMealUi(
    val meal: DailyMeal,
    val title: String,
    val place: String,
    val icon: ImageVector,
    val items: List<String>,
    val emptyText: String,
)

data class HomeWeatherUi(val temperature: String, val label: String)

/** The suspended-meal reservation still waiting to be used; the caller keeps the countdown text fresh. */
data class HomeReservationUi(val productName: String, val code: String, val remainingText: String, val place: String = "")

data class HomeShortcutUi(val shortcut: HomeShortcut, val badge: Int = 0)

/**
 * The student home redrawn in the event pages' language, with every block where it is today:
 * the fixed greeting bar, weather and meal cards side by side, the ad strip, the shortcut cards,
 * then an active reservation. Pure UI: the caller passes what to show and gets the taps back.
 */
@Composable
internal fun StudentHomePage(
    welcomeName: String,
    hasUnseenNotifications: Boolean,
    weather: HomeWeatherUi,
    campusPhoto: CampusPhoto,
    meals: List<HomeMealUi>,
    initialMeal: DailyMeal,
    banners: List<HomeBanner>,
    shortcuts: List<HomeShortcutUi>,
    communityManager: Boolean,
    reservation: HomeReservationUi?,
    /** Slots kept from the current home: the update notice on top, the permission hint after the cards. */
    updateBanner: (@Composable () -> Unit)? = null,
    permissionSuggestion: (@Composable () -> Unit)? = null,
    onNotifications: () -> Unit,
    onProfile: (() -> Unit)?,
    onMeal: (DailyMeal) -> Unit,
    onBanner: (HomeBanner) -> Unit,
    /** The "Reklam" tag: who placed the ad and how to report it. */
    onBannerInfo: (HomeBanner) -> Unit = {},
    onShortcut: (HomeShortcut) -> Unit,
    onEditShortcuts: () -> Unit,
    onReservation: () -> Unit,
    listState: LazyListState = rememberLazyListState(),
) {
    if (GatePalette.isDark) DarkPageSystemBars()
    ProvideGateType {
        Column(Modifier.fillMaxSize().background(GatePalette.background)) {
            // The greeting stays outside the list, as today, so iOS bounce never drags it under the status bar.
            GreetingBar(welcomeName, hasUnseenNotifications, onNotifications, onProfile)
            LazyColumn(Modifier.fillMaxWidth().weight(1f), state = listState, contentPadding = PaddingValues(bottom = 16.dp)) {
                updateBanner?.let { content -> item(key = "app_update") { Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { content() } } }
                item(key = "campus_summary") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        WeatherCard(weather, campusPhoto, Modifier.weight(1f).height(168.dp))
                        MealStack(meals, initialMeal, onMeal, Modifier.weight(1f).height(168.dp))
                    }
                }
                permissionSuggestion?.let { content -> item(key = "permission_suggestion") { content() } }
                if (banners.isNotEmpty()) item(key = "banners") { AdStrip(banners, onBanner, onBannerInfo) }
                item(key = "shortcuts") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        shortcuts.forEach { tile -> ShortcutCard(tile, communityManager) { onShortcut(tile.shortcut) } }
                        Row(
                            Modifier.align(Alignment.CenterHorizontally).clip(CircleShape).clickable(onClick = onEditShortcuts)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Edit, null, tint = GatePalette.textSecondary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(Res.string.home_edit_page), color = GatePalette.textSecondary, style = GateType.label.copy(fontSize = 13.sp))
                        }
                    }
                }
                reservation?.let { r ->
                    item(key = "reservation") { ReservationCard(r, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), onReservation) }
                }
            }
        }
    }
}

/** Same bar as today: logo and welcome on the left, notifications and profile in one capsule on the right. */
@Composable
private fun GreetingBar(welcomeName: String, unseen: Boolean, onNotifications: () -> Unit, onProfile: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().background(GatePalette.background).statusBarsPadding().height(68.dp)
            .padding(start = 18.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Image(
                painterResource(Res.drawable.good4_logo_transparent), "Good4", contentScale = ContentScale.Fit,
                modifier = Modifier.size(width = 42.dp, height = 44.dp),
            )
            Text(
                if (welcomeName.isBlank()) stringResource(Res.string.home_welcome_generic) else stringResource(Res.string.home_welcome_title, welcomeName),
                color = GatePalette.textSecondary, style = GateType.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
        }
        Row(
            Modifier.clip(CircleShape).background(GatePalette.dock).border(0.5.dp, GatePalette.stroke, CircleShape).padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Box(Modifier.size(42.dp).clip(CircleShape).clickable(onClick = onNotifications), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Notifications, stringResource(Res.string.home_notifications), tint = GatePalette.textPrimary, modifier = Modifier.size(20.dp))
                if (unseen) Box(Modifier.align(Alignment.TopEnd).offset(x = (-9).dp, y = 9.dp).size(7.dp).clip(CircleShape).background(GatePalette.warning))
            }
            if (onProfile != null) Box(
                Modifier.size(42.dp).clip(CircleShape).background(GatePalette.glass).clickable(onClick = onProfile),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.AccountCircle, stringResource(Res.string.home_profile), tint = GatePalette.textPrimary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** The campus photo card, as today, with the MET Norway credit its data licence requires. */
@Composable
private fun WeatherCard(weather: HomeWeatherUi, photo: CampusPhoto, modifier: Modifier) {
    val uriHandler = LocalUriHandler.current
    val shape = RoundedCornerShape(18.dp)
    Box(modifier.clip(shape).border(0.5.dp, GatePalette.stroke, shape)) {
        Image(
            painterResource(photo.image), null, contentScale = ContentScale.Crop,
            alignment = BiasAlignment(0f, photo.verticalBias), modifier = Modifier.matchParentSize(),
        )
        // Darker only where text sits (top and bottom), so the campus photo stays bright in the middle.
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.45f), 0.38f to Color.Black.copy(alpha = 0.08f), 0.55f to Color.Black.copy(alpha = 0.12f), 1f to Color.Black.copy(alpha = 0.62f)),
            ),
        )
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            Text("Akdeniz Üniversitesi", color = Color.White, style = GateType.label.copy(fontSize = 13.sp, lineHeight = 16.sp), maxLines = 1)
            Text("Antalya · Kampüs", color = Color.White.copy(alpha = 0.86f), style = GateType.caption.copy(fontSize = 11.sp, lineHeight = 14.sp))
            Spacer(Modifier.weight(1f))
            Text(weather.temperature, color = Color.White, style = GateType.figure(34.sp))
            Text(weather.label, color = Color.White, style = GateType.caption.copy(fontSize = 12.sp, lineHeight = 14.sp))
            Text(
                "Veri: MET Norway", color = Color.White.copy(alpha = 0.75f), style = GateType.caption.copy(fontSize = 9.sp, lineHeight = 11.sp),
                modifier = Modifier.clickable { uriHandler.openUri("https://www.met.no/en/free-meteorological-data/Licensing-and-crediting") },
            )
        }
    }
}

/** The meal stack, as today: one meal per page, swiped up and down, dots on the side. */
@Composable
private fun MealStack(meals: List<HomeMealUi>, initialMeal: DailyMeal, onMeal: (DailyMeal) -> Unit, modifier: Modifier) {
    if (meals.isEmpty()) return
    val pager = rememberPagerState(initialPage = meals.indexOfFirst { it.meal == initialMeal }.coerceAtLeast(0)) { meals.size }
    val shape = RoundedCornerShape(18.dp)
    // The tap lives on the card, not inside the pager: on iOS a clickable within a page lost the first tap.
    Box(
        modifier.clip(shape).background(GatePalette.dock).border(0.5.dp, GatePalette.stroke, shape)
            .clickable { onMeal(meals[pager.currentPage].meal) },
    ) {
        VerticalPager(pager, Modifier.fillMaxSize()) { page ->
            val content = meals[page]
            Box(
                Modifier.fillMaxSize().background(
                    Brush.radialGradient(listOf(GatePalette.success.copy(alpha = if (GatePalette.isDark) 0.16f else 0.10f), Color.Transparent)),
                ),
            ) {
                Icon(
                    content.icon, null, tint = GatePalette.success.copy(alpha = 0.12f),
                    modifier = Modifier.align(Alignment.BottomEnd).offset(x = 12.dp, y = 12.dp).size(76.dp),
                )
                if (content.meal == initialMeal) Text(
                    stringResource(Res.string.daily_menu_now), color = GatePalette.background,
                    style = GateType.caption.copy(fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.align(Alignment.BottomStart).padding(12.dp).clip(CircleShape).background(GatePalette.success)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
                Column(Modifier.padding(start = 12.dp, top = 12.dp, end = 20.dp, bottom = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(content.icon, null, tint = GatePalette.success, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            content.title, color = GatePalette.textPrimary, style = GateType.label.copy(fontSize = 14.sp, lineHeight = 17.sp),
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    Text(content.place, color = GatePalette.success, style = GateType.caption.copy(fontSize = 10.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(3.dp))
                    if (content.items.isEmpty()) {
                        Text(content.emptyText, color = GatePalette.textSecondary, style = GateType.caption.copy(fontSize = 11.sp, lineHeight = 14.sp), maxLines = 2)
                    } else content.items.forEach { item ->
                        Text(item, color = GatePalette.textPrimary, style = GateType.caption.copy(fontSize = 10.5.sp, lineHeight = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Column(Modifier.align(Alignment.CenterEnd).padding(end = 7.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(meals.size) { index ->
                val active = index == pager.currentPage
                Box(Modifier.width(5.dp).height(if (active) 14.dp else 5.dp).clip(CircleShape).background(if (active) GatePalette.success else GatePalette.stroke))
            }
        }
    }
}

/** The ad strip, as today: three-quarter-width cards with the next one peeking, turning every five seconds. */
@Composable
private fun AdStrip(banners: List<HomeBanner>, onBanner: (HomeBanner) -> Unit, onInfo: (HomeBanner) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        if (banners.size == 1) {
            // A lone banner keeps the strip's card size so the page looks the same with one ad or four.
            AdCard(banners.single(), Modifier.padding(start = 12.dp).width(maxWidth * 0.75f - 12.dp), { onInfo(banners.single()) }) { onBanner(banners.single()) }
            return@BoxWithConstraints
        }
        val pager = rememberPagerState { banners.size }
        val dragged by pager.interactionSource.collectIsDraggedAsState()
        LaunchedEffect(pager.settledPage, dragged) {
            if (dragged) return@LaunchedEffect
            delay(5_000)
            pager.animateScrollToPage((pager.settledPage + 1) % banners.size)
        }
        HorizontalPager(pager, contentPadding = PaddingValues(start = 12.dp, end = maxWidth * 0.25f), pageSpacing = 10.dp) { page ->
            AdCard(banners[page], Modifier, { onInfo(banners[page]) }) { onBanner(banners[page]) }
        }
    }
}

@Composable
private fun AdCard(banner: HomeBanner, modifier: Modifier, onInfo: () -> Unit, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    // An uploaded image is always shown; the "Reklam alanı" card only fills in without one and opens nothing.
    val placeholder = banner.imageUrl.isBlank()
    Box(
        modifier.fillMaxWidth().aspectRatio(2.5f).clip(shape).background(GatePalette.dock).border(0.5.dp, GatePalette.stroke, shape)
            .then(if (!placeholder && banner.targetUrl.isNotBlank()) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        if (placeholder) {
            Row(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(Icons.Outlined.Storefront, null, tint = GatePalette.success, modifier = Modifier.size(28.dp))
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(stringResource(Res.string.home_ad_placeholder_title), color = GatePalette.textPrimary, style = GateType.label.copy(fontSize = 15.sp))
                    Text(stringResource(Res.string.home_ad_placeholder_body), color = GatePalette.textSecondary, style = GateType.caption.copy(fontSize = 12.sp))
                }
            }
            return@Box
        }
        AsyncImage(
            banner.imageUrl, banner.advertiserName.ifBlank { stringResource(Res.string.home_ad_sponsored) },
            contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize().background(GatePalette.glassStrong),
        )
        val infoLabel = stringResource(Res.string.home_ad_info_label)
        Row(
            Modifier.align(Alignment.TopStart).padding(6.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
                .clickable(onClickLabel = infoLabel, onClick = onInfo).padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(stringResource(Res.string.home_ad_label), color = Color.White, style = GateType.caption.copy(fontSize = 10.sp, lineHeight = 12.sp))
            Icon(Icons.Outlined.Info, null, tint = Color.White, modifier = Modifier.size(11.dp))
        }
    }
}

/** The shortcut card, as today: title on the left, the tag in the top corner, the tilted icon on the right. */
@Composable
private fun ShortcutCard(tile: HomeShortcutUi, communityManager: Boolean, onClick: () -> Unit) {
    val appearance = tile.shortcut.appearance(communityManager)
    val accent = appearance.accent
    val shape = RoundedCornerShape(18.dp)
    // The map card also leads to the campus cats, so they stay reachable when the floating bubble is hidden.
    val openCats = if (tile.shortcut == com.good4.student.home.HomeShortcut.CAMPUS_MAP) com.good4.campuscats.LocalOpenCampusCats.current else null
    Box(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(shape).background(GatePalette.dock)
            .border(0.5.dp, GatePalette.stroke, shape).clickable(onClick = onClick),
    ) {
        // Each card carries its colour from the icon side, so the stack reads as different places at a glance.
        Box(
            Modifier.matchParentSize().background(
                Brush.horizontalGradient(0.45f to Color.Transparent, 1f to accent.copy(alpha = if (GatePalette.isDark) 0.16f else 0.11f)),
            ),
        )
        Row(
            Modifier.align(Alignment.CenterStart).fillMaxWidth().padding(start = 16.dp, end = 58.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    appearance.title, color = GatePalette.textPrimary, style = GateType.label.copy(fontSize = 15.sp, lineHeight = 18.sp),
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                if (tile.badge > 0) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.heightIn(min = 18.dp).widthIn(min = 18.dp).clip(CircleShape).background(GatePalette.textPrimary).padding(horizontal = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(tile.badge.coerceAtMost(99).toString(), color = GatePalette.background, style = GateType.caption.copy(fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold))
                    }
                }
            }
            openCats?.let { com.good4.campuscats.CampusCatsCardEntry(it) }
        }
        appearance.tag?.let { tag ->
            Text(
                tag, color = GatePalette.textSecondary, style = GateType.caption.copy(fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold),
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 5.dp, end = 54.dp).clip(RoundedCornerShape(6.dp))
                    .background(accent.copy(alpha = 0.18f)).padding(horizontal = 6.dp, vertical = 1.dp),
            )
        }
        // The tilted tile sits on a straight offset "shadow" tile, as on the current cards.
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).size(38.dp)) {
            Box(
                Modifier.align(Alignment.BottomEnd).size(34.dp).clip(RoundedCornerShape(11.dp))
                    .background(accent.copy(alpha = if (GatePalette.isDark) 0.38f else 0.30f)),
            )
            Box(
                Modifier.align(Alignment.TopStart).size(34.dp).graphicsLayer(rotationZ = -6f)
                    .clip(RoundedCornerShape(11.dp)).background(GatePalette.dock)
                    .background(accent.copy(alpha = 0.16f)).border(1.dp, accent.copy(alpha = 0.75f), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(appearance.icon, null, tint = accent, modifier = Modifier.size(19.dp))
            }
        }
    }
}

/** A pass-like dark card in both themes, so it reads as "something to show at the counter". */
@Composable
private fun ReservationCard(reservation: HomeReservationUi, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).background(Color(0xFF151615)).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.QrCode2, null, tint = Color.White, modifier = Modifier.size(26.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(stringResource(Res.string.home_reservation_label), color = Color(0xFFC8EE2E), style = GateType.caption.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold))
            Text(
                reservation.productName, color = Color.White, style = GateType.headline.copy(fontSize = 16.sp, lineHeight = 20.sp),
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp),
            )
            Text(listOf(reservation.place, reservation.remainingText).filter { it.isNotBlank() }.joinToString(" · "), color = Color.White.copy(alpha = 0.65f), style = GateType.meta.copy(fontSize = 13.sp), maxLines = 1, modifier = Modifier.padding(top = 2.dp))
        }
        Text(
            reservation.code, color = Color(0xFF151615), style = GateType.figure(18.sp),
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFFC8EE2E)).padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}
