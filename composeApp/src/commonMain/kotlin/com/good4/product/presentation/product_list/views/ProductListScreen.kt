package com.good4.product.presentation.product_list.views

import com.good4.core.presentation.components.Good4LoadingState

import com.good4.analytics.*

import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.good4.config.domain.HomeBanner
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.good4.core.presentation.AppBackground
import com.good4.core.presentation.GatePalette
import com.good4.dining.presentation.mealForNow
import com.good4.dining.presentation.meals
import com.good4.student.presentation.home.HomeMealUi
import com.good4.student.presentation.home.HomeReservationUi
import com.good4.student.presentation.home.HomeShortcutUi
import com.good4.student.presentation.home.HomeWeatherUi
import com.good4.student.presentation.home.StudentHomePage
import com.good4.core.presentation.BorderMuted
import com.good4.core.presentation.ErrorSnackbar
import com.good4.core.presentation.PistachioGreen
import com.good4.core.presentation.PrimaryGreen
import com.good4.core.presentation.SurfaceDefault
import com.good4.core.presentation.SurfaceCanvasWarm
import com.good4.core.presentation.SurfaceMuted
import com.good4.core.presentation.TextPrimary
import com.good4.core.presentation.TextSecondary
import com.good4.core.presentation.components.Good4NestedScaffold
import com.good4.core.presentation.components.toDisplayAddressOrNull
import com.good4.core.util.ReservationTimeCalculator
import com.good4.core.util.openMaps
import com.good4.dining.domain.DailyMeal
import com.good4.dining.presentation.AkdenizDiningMenuState
import com.good4.dining.presentation.AkdenizDiningMenuViewModel
import com.good4.feedback.FeedbackViewModel
import com.good4.notification.NotificationInbox
import com.good4.student.home.HomeShortcut
import com.good4.student.presentation.home.appearance
import com.good4.product.Product
import com.good4.product.presentation.product_list.ProductListAction
import com.good4.product.presentation.product_list.ProductListState
import com.good4.product.presentation.product_list.ProductListViewModel
import good4.composeapp.generated.resources.Res
import good4.composeapp.generated.resources.home_delivery_time
import good4.composeapp.generated.resources.home_welcome_generic
import good4.composeapp.generated.resources.home_welcome_title
import good4.composeapp.generated.resources.good4_logo_transparent
import good4.composeapp.generated.resources.product_list_active_reservation_title
import good4.composeapp.generated.resources.product_list_countdown_prefix
import good4.composeapp.generated.resources.product_list_credit_label
import good4.composeapp.generated.resources.product_list_greeting_prefix
import good4.composeapp.generated.resources.product_list_greeting_suffix
import good4.composeapp.generated.resources.product_list_order_code_label
import good4.composeapp.generated.resources.reservation_status_pending
import good4.composeapp.generated.resources.student_reservations
import good4.composeapp.generated.resources.time_minute_suffix
import good4.composeapp.generated.resources.time_second_suffix
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.Instant
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import com.good4.campuscloset.CampusClosetBadge
import com.good4.social.SocialBadge
import com.good4.social.SocialRepository
import com.good4.campuscloset.CampusClosetRepository
import kotlinx.coroutines.CancellationException
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.Badge
import kotlin.time.Duration.Companion.seconds

private fun defaultHomeShortcuts(): List<HomeShortcut> = HomeShortcut.entries.filter {
    it.defaultVisible
        && (it != HomeShortcut.SUSPENDED_MEALS || config.ReleaseFeatures.suspendedMeals)
        && (it != HomeShortcut.DISCOUNTS || com.good4.core.util.AppEnvironment.firebaseBackend == com.good4.core.util.FirebaseBackend.V2)
        && (it != HomeShortcut.CAMPUS_CLOSET || config.ReleaseFeatures.campusCloset)
        && (it != HomeShortcut.SOCIAL_ACTIVITIES || config.ReleaseFeatures.socialActivities)
        && (it != HomeShortcut.CAMPUS_EVENTS || config.ReleaseFeatures.campusEvents)
}

@Composable
fun ProductListScreenRoot(
    communityManager: Boolean = false,
    permissionSuggestion: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: ProductListViewModel = koinViewModel(),
    onProfileClick: (() -> Unit)? = null,
    onReservationCardClick: () -> Unit = {},
    onCommunitiesClick: () -> Unit = {},
    onNotificationsClick: () -> Unit = {},
    onCalendarClick: () -> Unit = {},
    onCampusMapClick: () -> Unit = {},
    onClassScheduleClick: () -> Unit = {},
    onDiscountsClick: () -> Unit = {},
    onCampusClosetClick: () -> Unit = {},
    onSocialClick: () -> Unit = {},
    onCampusEventsClick: () -> Unit = {},
    onDailyMenuClick: (DailyMeal) -> Unit = {},
    homeShortcuts: List<HomeShortcut> = defaultHomeShortcuts(),
    onMenuShortcutClick: (HomeShortcut) -> Unit = {},
    onEditHomeClick: () -> Unit = {}
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val closetBadge: CampusClosetBadge = koinInject()
    val closetRepository: CampusClosetRepository = koinInject()
    val closetUnread by closetBadge.unread.collectAsStateWithLifecycle()
    val showsCloset = HomeShortcut.CAMPUS_CLOSET in homeShortcuts
    val socialBadge: SocialBadge = koinInject()
    val socialRepository: SocialRepository = koinInject()
    val socialCount by socialBadge.count.collectAsStateWithLifecycle()
    val showsSocial = HomeShortcut.SOCIAL_ACTIVITIES in homeShortcuts
    LifecycleResumeEffect(showsSocial) {
        if (showsSocial) {
            scope.launch {
                try {
                    socialRepository.refreshFromHome()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // The badge is a hint; the social screens show load errors.
                }
            }
        }
        onPauseOrDispose { }
    }
    LifecycleResumeEffect(showsCloset) {
        if (showsCloset && closetBadge.shouldRefresh()) {
            scope.launch {
                try {
                    closetRepository.refreshFromHome()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // The badge is a hint; Kampüs Dolabı itself shows load errors.
                }
            }
        }
        onPauseOrDispose { }
    }
    val diningMenuViewModel: AkdenizDiningMenuViewModel = koinViewModel()
    val diningMenuState by diningMenuViewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        diningMenuViewModel.loadMenu(force = false)
    }
    // Returning to the app on a new day must not keep yesterday's menu on the widget.
    LifecycleResumeEffect(Unit) {
        diningMenuViewModel.refreshIfDayChanged()
        onPauseOrDispose { }
    }

    ProductListScreen(
        communityManager = communityManager,
        permissionSuggestion = permissionSuggestion,
        modifier = modifier,
        state = state,
        diningMenuState = diningMenuState,
        onCommunitiesClick = onCommunitiesClick,
        onProfileClick = onProfileClick,
        onNotificationsClick = onNotificationsClick,
        onReservationCardClick = onReservationCardClick,
        onCalendarClick = onCalendarClick,
        onCampusMapClick = onCampusMapClick,
        onClassScheduleClick = onClassScheduleClick,
        onDiscountsClick = onDiscountsClick,
        onCampusClosetClick = onCampusClosetClick,
        campusClosetUnread = closetUnread,
        onSocialClick = onSocialClick,
        onCampusEventsClick = onCampusEventsClick,
        socialCount = socialCount,
        onDailyMenuClick = onDailyMenuClick,
        homeShortcuts = homeShortcuts,
        onMenuShortcutClick = onMenuShortcutClick,
        onEditHomeClick = onEditHomeClick,
        onAction = { action ->
            viewModel.onAction(action)
        }
    )
}

@Composable
fun ProductListScreen(
    communityManager: Boolean = false,
    permissionSuggestion: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    state: ProductListState,
    diningMenuState: AkdenizDiningMenuState = AkdenizDiningMenuState(),
    onProfileClick: (() -> Unit)? = null,
    onNotificationsClick: () -> Unit = {},
    onReservationCardClick: () -> Unit = {},
    onCommunitiesClick: () -> Unit = {},
    onCalendarClick: () -> Unit = {},
    onCampusMapClick: () -> Unit = {},
    onClassScheduleClick: () -> Unit = {},
    onDiscountsClick: () -> Unit = {},
    onCampusClosetClick: () -> Unit = {},
    campusClosetUnread: Int = 0,
    onSocialClick: () -> Unit = {},
    onCampusEventsClick: () -> Unit = {},
    socialCount: Int = 0,
    onDailyMenuClick: (DailyMeal) -> Unit = {},
    homeShortcuts: List<HomeShortcut> = defaultHomeShortcuts(),
    onMenuShortcutClick: (HomeShortcut) -> Unit = {},
    onEditHomeClick: () -> Unit = {},
    onAction: (ProductListAction) -> Unit
) {
    val updateBanner = com.good4.update.LocalAppUpdateBanner.current
    val listState = rememberLazyListState()
    LaunchedEffect(state.activeReservation) {
        if (state.activeReservation != null) {
            listState.animateScrollToItem(0)
        }
    }
    val uriHandler = LocalUriHandler.current
    val analytics: AnalyticsInteractionViewModel = koinViewModel()
    val hasUnseenNotifications by NotificationInbox.hasUnseen.collectAsStateWithLifecycle()
    val weather = rememberCampusWeather()
    var adInfoFor by remember { mutableStateOf<HomeBanner?>(null) }

    Good4NestedScaffold(
        modifier = modifier
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(GatePalette.background)
                .padding(paddingValues)
        ) {
            if (state.isLoading) {
                Good4LoadingState()
            } else {
                val reservation = state.activeReservation?.let { active ->
                    val remaining = rememberReservationCountdown(active.expiryTime, active.codeId) { codeId ->
                        onAction(ProductListAction.OnReservationExpired(codeId))
                    }
                    HomeReservationUi(
                        productName = active.product.name,
                        code = active.code,
                        remainingText = if (remaining.isBlank()) "" else stringResource(Res.string.product_list_countdown_prefix) + remaining,
                        place = active.product.storeName
                    )
                }
                val rawMeals = diningMenuState.meals()
                val meals = remember(rawMeals) {
                    rawMeals.map {
                        HomeMealUi(it.meal, it.title, it.place, it.icon, it.items, it.emptyText)
                    }
                }
                val shortcuts = remember(homeShortcuts, campusClosetUnread) {
                    homeShortcuts.map { shortcut ->
                        HomeShortcutUi(shortcut, if (shortcut == HomeShortcut.CAMPUS_CLOSET) campusClosetUnread else 0)
                    }
                }
                StudentHomePage(
                    welcomeName = state.userName.orEmpty(),
                    hasUnseenNotifications = hasUnseenNotifications,
                    weather = HomeWeatherUi(weather.temperature, weather.label),
                    campusPhoto = currentCampusPhoto(weather.rainy),
                    meals = meals,
                    initialMeal = remember { mealForNow() },
                    banners = state.homeBanners,
                    shortcuts = shortcuts,
                    communityManager = communityManager,
                    reservation = reservation,
                    updateBanner = updateBanner,
                    permissionSuggestion = permissionSuggestion,
                    onNotifications = onNotificationsClick,
                    onProfile = onProfileClick,
                    onMeal = onDailyMenuClick,
                    onBanner = { banner ->
                        analytics.click(Interaction.BANNER_OPEN)
                        uriHandler.openUri(banner.targetUrl)
                    },
                    onBannerInfo = { adInfoFor = it },
                    onShortcut = { shortcut ->
                        when (shortcut) {
                            HomeShortcut.COMMUNITIES -> onCommunitiesClick()
                            HomeShortcut.CLASS_SCHEDULE -> onClassScheduleClick()
                            HomeShortcut.CAMPUS_MAP -> onCampusMapClick()
                            HomeShortcut.ACADEMIC_CALENDAR -> onCalendarClick()
                            HomeShortcut.SUSPENDED_MEALS -> onReservationCardClick()
                            HomeShortcut.DISCOUNTS -> onDiscountsClick()
                            HomeShortcut.CAMPUS_CLOSET -> onCampusClosetClick()
                            HomeShortcut.SOCIAL_ACTIVITIES -> onSocialClick()
                            HomeShortcut.CAMPUS_EVENTS -> onCampusEventsClick()
                            else -> onMenuShortcutClick(shortcut)
                        }
                    },
                    onEditShortcuts = onEditHomeClick,
                    onReservation = onReservationCardClick,
                    listState = listState
                )
            }

            ErrorSnackbar(
                modifier = Modifier.align(Alignment.TopCenter),
                errorMessage = state.errorMessage,
                onDismiss = { onAction(ProductListAction.OnDismissError) }
            )
        }
    }

    adInfoFor?.let { banner ->
        HomeAdInfoDialogs(banner, onDismiss = { adInfoFor = null })
    }
}

/** Counts down to the reservation's expiry, once a second, and reports it once when it runs out. */
@Composable
private fun rememberReservationCountdown(expiryTime: Instant?, codeId: String, onExpired: (String) -> Unit): String {
    var remainingTime by remember(codeId) { mutableStateOf("") }
    val minuteSuffix = stringResource(Res.string.time_minute_suffix)
    val secondSuffix = stringResource(Res.string.time_second_suffix)
    LaunchedEffect(expiryTime, codeId) {
        while (expiryTime != null) {
            val remainingSeconds = ReservationTimeCalculator.remainingSecondsUntilExpiry(
                expiresAtEpochSeconds = expiryTime.epochSeconds
            ) ?: break
            if (remainingSeconds <= 0) {
                onExpired(codeId)
                break
            }
            remainingTime = ReservationTimeCalculator.formatRemainingTimeFromExpiry(
                expiresAtEpochSeconds = expiryTime.epochSeconds,
                minuteSuffix = minuteSuffix,
                secondSuffix = secondSuffix,
                expiredLabel = ""
            ).orEmpty()
            delay(1.seconds)
        }
    }
    return remainingTime
}

/** Who placed the ad, and a report form that reaches the Good4 admin panel. */
@Composable
private fun HomeAdInfoDialogs(
    banner: HomeBanner,
    onDismiss: () -> Unit,
    feedbackViewModel: FeedbackViewModel = koinViewModel()
) {
    val feedbackState by feedbackViewModel.state.collectAsStateWithLifecycle()
    var showAdInfo by remember(banner) { mutableStateOf(true) }
    var showAdReport by remember(banner) { mutableStateOf(false) }
    com.good4.review.ReviewModalBlocker(showAdInfo || showAdReport)
    var reportReason by remember(banner) { mutableStateOf("") }
    LaunchedEffect(showAdInfo, showAdReport) {
        if (!showAdInfo && !showAdReport) onDismiss()
    }

    if (showAdInfo) {
        AlertDialog(
            onDismissRequest = { showAdInfo = false },
            title = { Text("Reklam hakkında") },
            text = {
                Text(
                    "Reklamveren: ${banner.advertiserName}\n\n" +
                        "Bu reklam Good4 yöneticisi tarafından incelenip ana sayfadaki genel reklam alanında yayımlanır."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    feedbackViewModel.startNew()
                    reportReason = ""
                    showAdInfo = false
                    showAdReport = true
                }) { Text("Reklamı bildir") }
            },
            dismissButton = {
                TextButton(onClick = { showAdInfo = false }) { Text("Kapat") }
            }
        )
    }

    if (showAdReport) {
        AlertDialog(
            onDismissRequest = {
                if (!feedbackState.isSubmitting) showAdReport = false
            },
            title = { Text(if (feedbackState.isSubmitted) "Bildirim gönderildi" else "Reklamı bildir") },
            text = {
                if (feedbackState.isSubmitted) {
                    Text("Bildirimin Good4 yönetim paneline ulaştı. Teşekkürler.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("${banner.advertiserName} reklamında uygunsuz veya yaşa uygun olmayan bir içerik gördüysen bize bildir.")
                        OutlinedTextField(
                            value = reportReason,
                            onValueChange = { if (it.length <= 1000) reportReason = it },
                            label = { Text("Sorunu açıkla") },
                            supportingText = { Text("En az 10 karakter yazmalısın.") },
                            minLines = 3,
                            maxLines = 5,
                            enabled = !feedbackState.isSubmitting,
                            modifier = Modifier.fillMaxWidth()
                        )
                        feedbackState.errorMessage?.let { error ->
                            Text(error, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
            confirmButton = {
                if (feedbackState.isSubmitted) {
                    TextButton(onClick = { showAdReport = false }) { Text("Tamam") }
                } else {
                    TextButton(
                        enabled = reportReason.trim().length >= 10 && !feedbackState.isSubmitting,
                        onClick = {
                            val reason = reportReason.trim()
                            if (reason.length < 10) return@TextButton
                            feedbackViewModel.onSubjectChange(
                                "Reklam bildirimi: ${banner.advertiserName.take(90)}"
                            )
                            feedbackViewModel.onMessageChange(
                                "Reklamveren: ${banner.advertiserName}\n" +
                                    "Yayın: ${banner.startsOn}–${banner.endsOn}\n" +
                                    "Bildirim: $reason"
                            )
                            feedbackViewModel.submit()
                        }
                    ) {
                        Text(if (feedbackState.isSubmitting) "Gönderiliyor…" else "Gönder")
                    }
                }
            },
            dismissButton = {
                if (!feedbackState.isSubmitted) {
                    TextButton(
                        enabled = !feedbackState.isSubmitting,
                        onClick = { showAdReport = false }
                    ) { Text("Vazgeç") }
                }
            }
        )
    }
}

@Preview
@Composable
fun ProductListScreenPreview() {
    MaterialTheme {
        ProductListScreen(
            state = ProductListState(),
            onAction = {}
        )
    }
}
