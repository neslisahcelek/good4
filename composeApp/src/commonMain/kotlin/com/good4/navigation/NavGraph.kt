package com.good4.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.good4.analytics.AnalyticsInteractionViewModel
import com.good4.analytics.AnalyticsScreen
import com.good4.notification.NotificationsViewModel
import com.good4.notification.PushSignals
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.good4.auth.data.repository.AuthRepository
import com.good4.campuscloset.CampusEmailVerificationLinks
import com.good4.quiz.presentation.join.QuizJoinLinks
import org.koin.compose.koinInject
import com.good4.admin.presentation.home.AdminHomeScreenRoot
import com.good4.admin.presentation.profile.AdminProfileScreen
import com.good4.auth.presentation.login.LoginScreenRoot
import com.good4.auth.presentation.login.LoginViewModel
import com.good4.auth.presentation.register.RegisterOptionsScreen
import com.good4.auth.presentation.register.business.BusinessRegisterScreenRoot
import com.good4.auth.presentation.register.business.BusinessRegisterViewModel
import com.good4.auth.presentation.register.student.StudentRegisterScreenRoot
import com.good4.auth.presentation.register.student.StudentRegisterViewModel
import com.good4.auth.presentation.verify_email.EmailVerificationScreenRoot
import com.good4.auth.presentation.verify_email.EmailVerificationViewModel
import com.good4.business.presentation.home.BusinessHomeScreenRoot
import com.good4.business.presentation.profile.BusinessProfileScreen
import com.good4.calendar.AcademicCalendarScreen
import com.good4.core.presentation.sessionrestore.SessionRestoreScreenRoot
import com.good4.core.presentation.sessionrestore.SessionRestoreViewModel
import com.good4.core.presentation.splash.SplashScreenRoot
import com.good4.core.presentation.splash.SplashViewModel
import com.good4.core.util.AppEnvironment
import com.good4.core.util.FirebaseBackend
import com.good4.student.presentation.home.StudentHomeScreenRoot
import com.good4.student.presentation.home.EditHomeScreen
import com.good4.notification.NotificationsScreen
import com.good4.campuscloset.CampusClosetChatScreen
import com.good4.campuscloset.CampusClosetInboxScreen
import com.good4.campuscloset.CampusClosetBlockedScreen
import com.good4.campuscloset.CampusClosetFavoritesScreen
import com.good4.campuscloset.CampusClosetListingScreen
import com.good4.campuscloset.CampusClosetMyListingsScreen
import com.good4.campuscloset.CampusClosetNewListingScreen
import com.good4.campuscloset.CampusClosetScreen
import com.good4.student.presentation.profile.StudentProfileScreen
import com.good4.schedule.presentation.ClassScheduleScreen
import com.good4.user.domain.UserRole
import com.good4.user.presentation.accountsettings.AccountSettingsMode
import com.good4.user.presentation.accountsettings.AccountSettingsScreen
import com.good4.core.data.local.cacheStartupSession
import com.good4.core.data.local.shouldCheckEmailVerificationFor
import com.good4.config.data.repository.AppConfigRepository
import com.good4.core.util.getAppVersionInfo
import com.good4.update.ForceUpdateScreenRoot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun Good4NavGraph(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    startDestination: Route = Route.Login,
    onSplashReady: (() -> Unit)? = null
) {
    val primaryAuth: AuthRepository = koinInject()
    val primaryUser by primaryAuth.authStateFlow.collectAsStateWithLifecycle(initialValue = primaryAuth.currentUser)
    val campusLink by CampusEmailVerificationLinks.pending.collectAsStateWithLifecycle()
    val quizJoinSessionId by QuizJoinLinks.pending.collectAsStateWithLifecycle()
    val eventLinkId by com.good4.community.EventLinks.pending.collectAsStateWithLifecycle()
    val communityRepository: com.good4.community.CommunityRepository = koinInject()
    val currentEntry by navController.currentBackStackEntryAsState()
    val pushManager = androidx.compose.runtime.remember(primaryAuth) { com.good4.notification.PushRegistrationManager(primaryAuth) }
    val pushDestination by com.good4.notification.CampusPushNotifications.pending.collectAsStateWithLifecycle()
    val configRepo: AppConfigRepository = koinInject()
    val userRepository: com.good4.user.data.repository.UserRepository = koinInject()
    val startupSessionCache: com.good4.core.data.local.StartupSessionCache = koinInject()
    val analytics: AnalyticsInteractionViewModel = koinViewModel()
    val resumeScope = androidx.compose.runtime.rememberCoroutineScope()

    LaunchedEffect(primaryUser?.uid) {
        if (primaryUser == null) {
            userRepository.invalidateUserCache()
        }
    }

    LaunchedEffect(currentEntry?.destination) {
        val dest = currentEntry?.destination ?: return@LaunchedEffect
        val screen = when {
            dest.hasRoute<Route.Splash>() -> AnalyticsScreen.SPLASH
            dest.hasRoute<Route.ForceUpdate>() -> AnalyticsScreen.FORCE_UPDATE
            dest.hasRoute<Route.Login>() -> AnalyticsScreen.LOGIN
            dest.hasRoute<Route.StudentRegister>() -> AnalyticsScreen.STUDENT_REGISTER
            dest.hasRoute<Route.BusinessRegister>() -> AnalyticsScreen.BUSINESS_REGISTER
            dest.hasRoute<Route.EmailVerification>() -> AnalyticsScreen.EMAIL_VERIFICATION
            dest.hasRoute<Route.SessionRestore>() -> AnalyticsScreen.SESSION_RESTORE
            dest.hasRoute<Route.StudentHome>() -> AnalyticsScreen.STUDENT_HOME
            dest.hasRoute<Route.EditHome>() -> AnalyticsScreen.EDIT_HOME
            dest.hasRoute<Route.AcademicCalendar>() -> AnalyticsScreen.ACADEMIC_CALENDAR
            dest.hasRoute<Route.ClassSchedule>() -> AnalyticsScreen.CLASS_SCHEDULE
            dest.hasRoute<Route.StudentProfile>() -> AnalyticsScreen.STUDENT_PROFILE
            dest.hasRoute<Route.StudentAccountSettings>() -> AnalyticsScreen.ACCOUNT_SETTINGS
            dest.hasRoute<Route.Notifications>() -> AnalyticsScreen.NOTIFICATIONS
            dest.hasRoute<Route.Discounts>() -> AnalyticsScreen.DISCOUNTS
            dest.hasRoute<Route.CampusCloset>() -> AnalyticsScreen.CAMPUS_CLOSET
            dest.hasRoute<Route.CampusClosetListing>() -> AnalyticsScreen.CAMPUS_CLOSET_LISTING
            dest.hasRoute<Route.CampusClosetNewListing>() -> AnalyticsScreen.CAMPUS_CLOSET_NEW_LISTING
            dest.hasRoute<Route.CampusClosetMyListings>() -> AnalyticsScreen.CAMPUS_CLOSET_MY_LISTINGS
            dest.hasRoute<Route.CampusClosetInbox>() -> AnalyticsScreen.CAMPUS_CLOSET_INBOX
            dest.hasRoute<Route.CampusClosetFavorites>() -> AnalyticsScreen.CAMPUS_CLOSET_FAVORITES
            dest.hasRoute<Route.CampusClosetBlocked>() -> AnalyticsScreen.CAMPUS_CLOSET_BLOCKED
            dest.hasRoute<Route.CampusClosetChat>() -> AnalyticsScreen.CAMPUS_CLOSET_CHAT
            dest.hasRoute<Route.Social>() -> AnalyticsScreen.SOCIAL
            dest.hasRoute<Route.CampusEvents>() -> AnalyticsScreen.CAMPUS_EVENTS
            dest.hasRoute<Route.SocialCreate>() -> AnalyticsScreen.SOCIAL_CREATE
            dest.hasRoute<Route.SocialActivity>() -> AnalyticsScreen.SOCIAL_ACTIVITY
            dest.hasRoute<Route.SocialRequests>() -> AnalyticsScreen.SOCIAL_REQUESTS
            dest.hasRoute<Route.SocialInbox>() -> AnalyticsScreen.SOCIAL_INBOX
            dest.hasRoute<Route.SocialChat>() -> AnalyticsScreen.SOCIAL_CHAT
            dest.hasRoute<Route.BusinessHome>() -> AnalyticsScreen.BUSINESS_HOME
            dest.hasRoute<Route.BusinessProfile>() -> AnalyticsScreen.BUSINESS_PROFILE
            dest.hasRoute<Route.BusinessAccountSettings>() -> AnalyticsScreen.BUSINESS_ACCOUNT_SETTINGS
            dest.hasRoute<Route.AdminHome>() -> AnalyticsScreen.ADMIN_HOME
            dest.hasRoute<Route.AdminProfile>() -> AnalyticsScreen.ADMIN_PROFILE
            dest.hasRoute<Route.AdminAccountSettings>() -> AnalyticsScreen.ADMIN_ACCOUNT_SETTINGS
            dest.hasRoute<Route.QuizPlay>() -> AnalyticsScreen.QUIZ_PLAY
            dest.hasRoute<Route.QuizHost>() -> AnalyticsScreen.QUIZ_HOST
            dest.hasRoute<Route.QuizReport>() -> AnalyticsScreen.QUIZ_REPORT
            dest.hasRoute<Route.MyEvents>() -> AnalyticsScreen.MY_EVENTS
            dest.hasRoute<Route.StaffCode>() -> AnalyticsScreen.STAFF_CODE
            else -> null
        }
        screen?.let { analytics.screenView(it) }
    }

    LifecycleResumeEffect(currentEntry?.destination) {
        val dest = currentEntry?.destination
        if (dest != null && !dest.hasRoute<Route.Splash>() && !dest.hasRoute<Route.ForceUpdate>()) {
            val checkJob = resumeScope.launch {
                val notice = runCatching { configRepo.getUpdateNotice() }.getOrNull()
                coroutineContext.ensureActive()
                if (notice?.isForceUpdateRequired(getAppVersionInfo()) == true) {
                    navController.navigate(Route.ForceUpdate) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            }
            onPauseOrDispose { checkJob.cancel() }
        } else {
            onPauseOrDispose { }
        }
    }
    if (AppEnvironment.firebaseBackend == FirebaseBackend.V2) {
        LaunchedEffect(pushManager) { pushManager.observe() }
        androidx.lifecycle.compose.LifecycleResumeEffect(primaryUser?.uid) {
            com.good4.notification.CampusPushNotifications.refresh()
            onPauseOrDispose { }
        }
        LaunchedEffect(pushDestination, primaryUser?.uid, currentEntry?.destination) {
            val notification = pushDestination ?: return@LaunchedEffect
            val uid = primaryUser?.uid ?: return@LaunchedEffect
            val destination = currentEntry?.destination ?: return@LaunchedEffect
            if (destination.hasRoute<Route.ForceUpdate>() || destination.hasRoute<Route.Splash>() || destination.hasRoute<Route.SessionRestore>()
                || destination.hasRoute<Route.Login>() || destination.hasRoute<Route.EmailVerification>()) return@LaunchedEffect
            com.good4.notification.CampusPushNotifications.consume(notification)
            if (notification.recipientUid != uid) return@LaunchedEffect
            when (notification.type) {
                "market_message" -> if (config.ReleaseFeatures.campusCloset) navController.navigate(Route.CampusClosetChat(notification.targetId)) { launchSingleTop = true }
                "market_listing" -> if (config.ReleaseFeatures.campusCloset) navController.navigate(Route.CampusClosetMyListings) { launchSingleTop = true }
                "social_request", "social_activity" -> if (config.ReleaseFeatures.socialActivities) navController.navigate(Route.SocialRequests(notification.targetId)) { launchSingleTop = true }
                "social_conversation", "social_message" -> if (config.ReleaseFeatures.socialActivities) navController.navigate(Route.SocialChat(notification.targetId)) { launchSingleTop = true }
            }
        }
    }
    LaunchedEffect(campusLink, primaryUser?.uid, currentEntry?.destination) {
        val destination = currentEntry?.destination
        if (config.ReleaseFeatures.campusCloset && campusLink != null && primaryUser != null && destination != null
            && !destination.hasRoute<Route.ForceUpdate>()
            && !destination.hasRoute<Route.Splash>() && !destination.hasRoute<Route.SessionRestore>()
            && !destination.hasRoute<Route.Login>() && !destination.hasRoute<Route.EmailVerification>()
            && !destination.hasRoute<Route.CampusCloset>()
            // A student verifying from a social activity stays there; that screen finishes the link.
            && !destination.hasRoute<Route.SocialActivity>()) {
            navController.navigate(Route.CampusCloset) { launchSingleTop = true }
        }
    }
    // Live quiz join link (web join page / host QR). Waits until the user is signed in and past
    // startup and auth screens, so a link opened before login still lands on the quiz afterwards.
    LaunchedEffect(quizJoinSessionId, primaryUser?.uid, currentEntry?.destination) {
        val sessionId = quizJoinSessionId ?: return@LaunchedEffect
        if (primaryUser == null) return@LaunchedEffect
        val destination = currentEntry?.destination ?: return@LaunchedEffect
        if (destination.hasRoute<Route.ForceUpdate>() || destination.hasRoute<Route.Splash>()
            || destination.hasRoute<Route.SessionRestore>() || destination.hasRoute<Route.Login>()
            || destination.hasRoute<Route.RegisterOptions>() || destination.hasRoute<Route.StudentRegister>()
            || destination.hasRoute<Route.BusinessRegister>() || destination.hasRoute<Route.EmailVerification>()) return@LaunchedEffect
        QuizJoinLinks.consume(sessionId)
        navController.navigate(Route.QuizPlay(sessionId)) { launchSingleTop = true }
    }
    // Event share link (good4tr.com/e/<id>). Same wait as the quiz link; the link has no community id,
    // so it is read from the event. An unknown or unpublished event opens with the "unavailable" notice.
    LaunchedEffect(eventLinkId, primaryUser?.uid, currentEntry?.destination) {
        val eventId = eventLinkId ?: return@LaunchedEffect
        if (primaryUser == null) return@LaunchedEffect
        val destination = currentEntry?.destination ?: return@LaunchedEffect
        if (destination.hasRoute<Route.ForceUpdate>() || destination.hasRoute<Route.Splash>()
            || destination.hasRoute<Route.SessionRestore>() || destination.hasRoute<Route.Login>()
            || destination.hasRoute<Route.RegisterOptions>() || destination.hasRoute<Route.StudentRegister>()
            || destination.hasRoute<Route.BusinessRegister>() || destination.hasRoute<Route.EmailVerification>()) return@LaunchedEffect
        // Read before consuming: if this effect restarts mid-read, the link is still pending and retried.
        val organizationId = communityRepository.publishedEventOrganizationId(eventId).orEmpty()
        com.good4.community.EventLinks.consume(eventId)
        navController.navigate(Route.NotificationEvent(organizationId, eventId)) { launchSingleTop = true }
    }
    val notificationsViewModel: NotificationsViewModel = koinViewModel()
    val entry by navController.currentBackStackEntryAsState()
    val pendingOpen by PushSignals.pendingOpen.collectAsStateWithLifecycle()
    val destination = entry?.destination
    val ready = destination != null && !destination.hasRoute<Route.Splash>() &&
        !destination.hasRoute<Route.ForceUpdate>() &&
        !destination.hasRoute<Route.Login>() && !destination.hasRoute<Route.SessionRestore>() &&
        !destination.hasRoute<Route.EmailVerification>() && !destination.hasRoute<Route.RegisterOptions>() &&
        !destination.hasRoute<Route.StudentRegister>() && !destination.hasRoute<Route.BusinessRegister>()
    LifecycleResumeEffect(notificationsViewModel, ready) {
        if (ready) notificationsViewModel.setForeground(true)
        onPauseOrDispose { notificationsViewModel.setForeground(false) }
    }
    LaunchedEffect(primaryUser?.uid, ready) {
        val uid = primaryUser?.uid ?: return@LaunchedEffect
        if (!ready) return@LaunchedEffect
        try {
            configRepo.loadConfig()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Non-fatal: ForceUpdate/config checks also run via LifecycleResumeEffect.
        }
        val userResult = try {
            userRepository.getUser(uid, forceRefresh = true)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        when (userResult) {
            is com.good4.core.domain.Result.Success -> {
                val user = userResult.data
                val needsVerification = shouldCheckEmailVerificationFor(user.role)
                val authVerified = if (needsVerification) {
                    val reloaded = try {
                        primaryAuth.reloadCurrentUser()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    when (reloaded) {
                        is com.good4.core.domain.Result.Success -> reloaded.data.isEmailVerified
                        else -> primaryUser?.isEmailVerified ?: false
                    }
                } else true
                startupSessionCache.cacheStartupSession(
                    uid = uid,
                    role = user.role,
                    isUserVerified = user.verified,
                    isAuthEmailVerified = authVerified
                )
                if (needsVerification && (!authVerified || !user.verified)) {
                    navController.navigate(Route.EmailVerification) {
                        popUpTo(0) { inclusive = true }
                    }
                    return@LaunchedEffect
                }
                val activeDest = navController.currentDestination
                val roleMismatch = activeDest != null && (
                    (activeDest.hasRoute<Route.StudentHome>() && user.role != UserRole.STUDENT) ||
                        (activeDest.hasRoute<Route.BusinessHome>() && user.role != UserRole.BUSINESS) ||
                        (activeDest.hasRoute<Route.AdminHome>() && user.role != UserRole.ADMIN)
                    )
                if (roleMismatch) {
                    navController.navigate(user.role.toHomeRoute()) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            }
            is com.good4.core.domain.Result.Error -> {
                val msg = userResult.error.message.lowercase()
                if ("not found" in msg || "permission" in msg || "denied" in msg) {
                    startupSessionCache.clear(uid)
                    navController.navigate(Route.SessionRestore) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            }
            null -> Unit
        }
    }
    LaunchedEffect(pendingOpen, ready) {
        val intent = pendingOpen
        if (ready && intent != null) notificationsViewModel.openPending(intent) { notification ->
            if (navController.currentDestination?.hasRoute<Route.ForceUpdate>() == true) return@openPending
            navController.navigate(Route.Notifications) { launchSingleTop = true }
            if (notification.data.eventId.isNotBlank() && notification.data.kind != "eventCancelled") {
                navController.navigate(Route.NotificationEvent(notification.data.organizationId, notification.data.eventId,
                    notification.data.kind == "eventReminder")) { launchSingleTop = true }
            }
        }
    }
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier
    ) {
        // Splash
        composable<Route.Splash> {
            val viewModel: SplashViewModel = koinViewModel()
            SplashScreenRoot(
                viewModel = viewModel,
                onNavigateToLogin = {
                    onSplashReady?.invoke()
                    navController.navigateToLogin()
                },
                onNavigateToHome = { userRole ->
                    onSplashReady?.invoke()
                    navController.navigateToHomeFromSplash(userRole)
                },
                onNavigateToEmailVerification = {
                    onSplashReady?.invoke()
                    navController.navigate(Route.EmailVerification) {
                        popUpTo(Route.Splash) { inclusive = true }
                    }
                },
                onNavigateToSessionRestore = {
                    onSplashReady?.invoke()
                    navController.navigate(Route.SessionRestore) {
                        popUpTo(Route.Splash) { inclusive = true }
                    }
                },
                onNavigateToForceUpdate = {
                    onSplashReady?.invoke()
                    navController.navigate(Route.ForceUpdate) {
                        popUpTo(Route.Splash) { inclusive = true }
                    }
                }
            )
        }

        composable<Route.ForceUpdate> {
            ForceUpdateScreenRoot(
                onUpdateNoLongerRequired = {
                    navController.navigate(Route.Splash) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }

        composable<Route.SessionRestore> {
            val viewModel: SessionRestoreViewModel = koinViewModel()
            SessionRestoreScreenRoot(
                viewModel = viewModel,
                onNavigateToLogin = {
                    navController.navigateToLogin()
                },
                onNavigateToHome = { role ->
                    navController.navigate(role.toHomeRoute()) {
                        popUpTo(Route.SessionRestore) { inclusive = true }
                    }
                },
                onNavigateToEmailVerification = {
                    navController.navigate(Route.EmailVerification) {
                        popUpTo(Route.SessionRestore) { inclusive = true }
                    }
                }
            )
        }

        // Auth
        composable<Route.Login> {
            val viewModel: LoginViewModel = koinViewModel()
            LoginScreenRoot(
                viewModel = viewModel,
                onLoginSuccess = { userRole ->
                    navController.navigateToHome(userRole)
                },
                onNavigateToRegisterOptions = {
                    if (AppEnvironment.firebaseBackend == FirebaseBackend.V2) {
                        navController.navigate(Route.StudentRegister)
                    } else {
                        navController.navigate(Route.RegisterOptions)
                    }
                },
                onNavigateToEmailVerification = {
                    navController.navigate(Route.EmailVerification)
                }
            )
        }

        composable<Route.RegisterOptions> {
            RegisterOptionsScreen(
                onBackClick = { navController.popBackStack() },
                onNavigateToStudentRegister = {
                    navController.navigate(Route.StudentRegister)
                },
                onNavigateToBusinessRegister = {
                    navController.navigate(Route.BusinessRegister)
                }
            )
        }

        composable<Route.StudentRegister> {
            val viewModel: StudentRegisterViewModel = koinViewModel()
            StudentRegisterScreenRoot(
                viewModel = viewModel,
                onRegisterSuccess = {
                    navController.navigate(Route.EmailVerification)
                },
                onBackClick = {
                    navController.popBackStack()
                }
            )
        }

        composable<Route.BusinessRegister> {
            val viewModel: BusinessRegisterViewModel = koinViewModel()
            BusinessRegisterScreenRoot(
                viewModel = viewModel,
                onRegisterSuccess = {
                    navController.navigateToHome(UserRole.BUSINESS)
                },
                onBackClick = {
                    navController.popBackStack()
                }
            )
        }

        composable<Route.EmailVerification> {
            val viewModel: EmailVerificationViewModel = koinViewModel()
            EmailVerificationScreenRoot(
                viewModel = viewModel,
                onVerified = { userRole ->
                    navController.navigateToHome(userRole)
                },
                onLogout = {
                    navController.navigateToLogin()
                }
            )
        }

        // Student Routes
        composable<Route.StudentHome> {
            StudentHomeScreenRoot(
                onNavigateToProfile = {
                    navController.navigate(Route.StudentProfile)
                },
                onNavigateToNotifications = {
                    navController.navigate(Route.Notifications)
                },
                onNavigateToCalendar = {
                    navController.navigate(Route.AcademicCalendar)
                },
                onNavigateToDiscounts = { navController.navigate(Route.Discounts) },
                onNavigateToCampusCloset = {
                    navController.navigate(Route.CampusCloset)
                },
                onNavigateToSocial = {
                    navController.navigate(Route.Social)
                },
                onNavigateToCampusEvents = {
                    navController.navigate(Route.CampusEvents)
                },
                onNavigateToClassSchedule = {
                    navController.navigate(Route.ClassSchedule)
                },
                onNavigateToEditHome = { communityManager ->
                    navController.navigate(Route.EditHome(communityManager))
                },
                onNavigateToQuizHost = { sessionId ->
                    navController.navigate(Route.QuizHost(sessionId))
                },
                onNavigateToQuizPlay = { sessionId ->
                    navController.navigate(Route.QuizPlay(sessionId))
                }
            )
        }

        composable<Route.EditHome> { backStackEntry ->
            val route = backStackEntry.toRoute<Route.EditHome>()
            EditHomeScreen(
                onBack = { navController.popBackStack() },
                communityManager = route.communityManager
            )
        }

        composable<Route.AcademicCalendar> {
            AcademicCalendarScreen(onBack = { navController.popBackStack() })
        }

        composable<Route.ClassSchedule> {
            ClassScheduleScreen(
                onBackClick = { navController.popBackStack() },
                onSelectAcademicProfile = {
                    navController.navigate(Route.StudentAccountSettings(academicSelectionPrompt = true))
                }
            )
        }

        composable<Route.Discounts> {
            com.good4.discounts.DiscountsScreen(onBack = { navController.popBackStack() })
        }

        composable<Route.CampusCloset> {
            CampusClosetScreen(
                onBack = { navController.popBackStack() },
                onOpenListing = { navController.navigate(Route.CampusClosetListing(it)) },
                onNewListing = { navController.navigate(Route.CampusClosetNewListing) },
                onOpenInbox = { navController.navigate(Route.CampusClosetInbox) },
                onOpenMyListings = { navController.navigate(Route.CampusClosetMyListings) },
                onOpenFavorites = { navController.navigate(Route.CampusClosetFavorites) }
            )
        }

        composable<Route.CampusClosetListing> { backStackEntry ->
            val route = backStackEntry.toRoute<Route.CampusClosetListing>()
            CampusClosetListingScreen(
                listingId = route.listingId,
                onBack = { navController.popBackStack() },
                onOpenChat = { navController.navigate(Route.CampusClosetChat(it)) }
            )
        }

        composable<Route.CampusClosetNewListing> {
            CampusClosetNewListingScreen(
                onBack = { navController.popBackStack() },
                onOpenMyListings = {
                    navController.navigate(Route.CampusClosetMyListings) {
                        popUpTo<Route.CampusClosetNewListing> { inclusive = true }
                    }
                }
            )
        }

        composable<Route.CampusClosetMyListings> {
            CampusClosetMyListingsScreen(
                onBack = { navController.popBackStack() },
                onOpenListing = { navController.navigate(Route.CampusClosetListing(it)) }
            )
        }

        composable<Route.CampusClosetInbox> {
            CampusClosetInboxScreen(
                onBack = { navController.popBackStack() },
                onOpenChat = { navController.navigate(Route.CampusClosetChat(it)) },
                onOpenBlocked = { navController.navigate(Route.CampusClosetBlocked) }
            )
        }

        composable<Route.CampusClosetFavorites> {
            CampusClosetFavoritesScreen(
                onBack = { navController.popBackStack() },
                onOpenListing = { navController.navigate(Route.CampusClosetListing(it)) }
            )
        }

        composable<Route.CampusClosetBlocked> {
            CampusClosetBlockedScreen(onBack = { navController.popBackStack() })
        }

        composable<Route.CampusClosetChat> { backStackEntry ->
            val route = backStackEntry.toRoute<Route.CampusClosetChat>()
            CampusClosetChatScreen(
                conversationId = route.conversationId,
                onBack = { navController.popBackStack() },
                onOpenListing = { navController.navigate(Route.CampusClosetListing(it)) }
            )
        }

        composable<Route.CampusEvents> {
            com.good4.campusevents.CampusEventsRoute(
                viewModel = koinViewModel(),
                onBack = { navController.popBackStack() }
            )
        }

        composable<Route.Social> {
            com.good4.social.SocialScreen(
                onBack = { navController.popBackStack() },
                onOpenActivity = { navController.navigate(Route.SocialActivity(it)) },
                onCreate = { navController.navigate(Route.SocialCreate) },
                onOpenInbox = { navController.navigate(Route.SocialInbox) },
                onOpenChat = { navController.navigate(Route.SocialChat(it)) }
            )
        }

        composable<Route.SocialCreate> {
            com.good4.social.SocialCreateScreen(
                onBack = { navController.popBackStack() },
                onCreated = { activityId ->
                    navController.navigate(Route.SocialActivity(activityId)) {
                        popUpTo<Route.SocialCreate> { inclusive = true }
                    }
                }
            )
        }

        composable<Route.SocialActivity> { backStackEntry ->
            val route = backStackEntry.toRoute<Route.SocialActivity>()
            com.good4.social.SocialActivityScreen(
                activityId = route.activityId,
                onBack = { navController.popBackStack() },
                onOpenRequests = { navController.navigate(Route.SocialRequests(it)) },
                onOpenChat = { navController.navigate(Route.SocialChat(it)) }
            )
        }

        composable<Route.SocialRequests> { backStackEntry ->
            val route = backStackEntry.toRoute<Route.SocialRequests>()
            com.good4.social.SocialRequestsScreen(
                activityId = route.activityId,
                onBack = { navController.popBackStack() },
                onOpenChat = { navController.navigate(Route.SocialChat(it)) }
            )
        }

        composable<Route.SocialInbox> {
            com.good4.social.SocialInboxScreen(
                onBack = { navController.popBackStack() },
                onOpenChat = { navController.navigate(Route.SocialChat(it)) }
            )
        }

        composable<Route.SocialChat> { backStackEntry ->
            val route = backStackEntry.toRoute<Route.SocialChat>()
            com.good4.social.SocialChatScreen(
                conversationId = route.conversationId,
                onBack = { navController.popBackStack() },
                onOpenActivity = { navController.navigate(Route.SocialActivity(it)) { launchSingleTop = true } }
            )
        }

        composable<Route.NotificationEvent> { backStackEntry ->
            val target = backStackEntry.toRoute<Route.NotificationEvent>()
            com.good4.community.CommunitiesScreen(
                onBack = { navController.popBackStack() },
                initialOrganizationId = target.organizationId,
                initialEventId = target.eventId,
                initialShowTicket = target.showTicket,
                onNavigateToQuizHost = { sessionId ->
                    navController.navigate(Route.QuizHost(sessionId))
                },
                onNavigateToQuizPlay = { sessionId ->
                    navController.navigate(Route.QuizPlay(sessionId))
                }
            )
        }

        composable<Route.Notifications> {
            NotificationsScreen(onBack = { navController.popBackStack() }, viewModel = notificationsViewModel,
                onOpenEvent = { notification ->
                    navController.navigate(Route.NotificationEvent(notification.data.organizationId, notification.data.eventId,
                        notification.data.kind == "eventReminder"))
                })
        }

        // Business Routes
        composable<Route.BusinessHome> {
            BusinessHomeScreenRoot(
                onLogout = {
                    navController.navigateToLogin()
                },
                onNavigateToProfile = {
                    navController.navigate(Route.BusinessProfile)
                }
            )
        }

        composable<Route.WebPanelNotice> {
            com.good4.auth.presentation.webpanel.WebPanelNoticeScreen(
                onSignedOut = { navController.navigateToLogin() },
                onCampusTestAvailable = {
                    navController.navigate(Route.StudentHome) {
                        popUpTo(Route.WebPanelNotice) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            )
        }

        // Admin Routes
        composable<Route.AdminHome> {
            AdminHomeScreenRoot(
                onNavigateToProfile = {
                    navController.navigate(Route.AdminProfile)
                }
            )
        }

        composable<Route.StudentProfile> {
            StudentProfileScreen(
                onBackClick = { navController.popBackStack() },
                onLogout = { navController.navigateToLogin() },
                onOpenAccountSettings = {
                    navController.navigate(Route.StudentAccountSettings())
                },
                onOpenMyEvents = { navController.navigate(Route.MyEvents) { launchSingleTop = true } },
                onOpenStaffCode = { navController.navigate(Route.StaffCode) { launchSingleTop = true } }
            )
        }

        composable<Route.MyEvents> {
            com.good4.community.MyEventsScreen(
                onBack = { navController.popBackStack() },
                onOpenEvent = { communityId, eventId, showTicket ->
                    navController.navigate(Route.NotificationEvent(communityId, eventId, showTicket))
                },
                onBrowse = {
                    navController.navigate(Route.CampusEvents) {
                        popUpTo<Route.MyEvents> { inclusive = true }
                        launchSingleTop = true
                    }
                }
            )
        }

        composable<Route.StaffCode> {
            com.good4.community.StaffCodeScreen(onBack = { navController.popBackStack() })
        }

        composable<Route.StudentAccountSettings> { backStackEntry ->
            val route = backStackEntry.toRoute<Route.StudentAccountSettings>()
            AccountSettingsScreen(
                mode = AccountSettingsMode.STUDENT,
                academicSelectionPrompt = route.academicSelectionPrompt,
                onAcademicSelectionSaved = { navController.popBackStack() },
                onBackClick = { navController.popBackStack() },
                onLogout = { navController.navigateToLogin() }
            )
        }

        composable<Route.BusinessProfile> {
            BusinessProfileScreen(
                onBackClick = { navController.popBackStack() },
                onLogout = { navController.navigateToLogin() },
                onOpenAccountSettings = {
                    navController.navigate(Route.BusinessAccountSettings)
                }
            )
        }

        composable<Route.BusinessAccountSettings> {
            AccountSettingsScreen(
                mode = AccountSettingsMode.BUSINESS,
                onBackClick = { navController.popBackStack() },
                onLogout = { navController.navigateToLogin() }
            )
        }

        composable<Route.AdminProfile> {
            AdminProfileScreen(
                onBackClick = { navController.popBackStack() },
                onLogout = { navController.navigateToLogin() },
                onOpenAccountSettings = {
                    navController.navigate(Route.AdminAccountSettings)
                }
            )
        }

        composable<Route.AdminAccountSettings> {
            AccountSettingsScreen(
                mode = AccountSettingsMode.ADMIN,
                onBackClick = { navController.popBackStack() },
                onLogout = { navController.navigateToLogin() }
            )
        }

        composable<Route.QuizPlay> { backStackEntry ->
            val route = backStackEntry.toRoute<Route.QuizPlay>()
            val viewModel: com.good4.quiz.presentation.play.QuizPlayerViewModel =
                koinViewModel(parameters = { org.koin.core.parameter.parametersOf(route.sessionId) })
            com.good4.quiz.presentation.play.QuizPlayerScreen(
                viewModel = viewModel,
                onBackClick = { navController.popBackStack() }
            )
        }

        composable<Route.QuizHost> { backStackEntry ->
            val route = backStackEntry.toRoute<Route.QuizHost>()
            val viewModel: com.good4.quiz.presentation.host.QuizHostViewModel =
                koinViewModel(parameters = { org.koin.core.parameter.parametersOf(route.sessionId) })
            com.good4.quiz.presentation.host.QuizHostScreen(
                viewModel = viewModel,
                onBackClick = { navController.popBackStack() },
                onViewReport = { sessionId -> navController.navigate(Route.QuizReport(sessionId)) }
            )
        }

        composable<Route.QuizReport> { backStackEntry ->
            val route = backStackEntry.toRoute<Route.QuizReport>()
            val viewModel: com.good4.quiz.presentation.host.QuizReportViewModel =
                koinViewModel(parameters = { org.koin.core.parameter.parametersOf(route.sessionId) })
            com.good4.quiz.presentation.host.QuizReportScreen(
                viewModel = viewModel,
                onBackClick = { navController.popBackStack() }
            )
        }

    }
}

fun NavHostController.navigateToHome(userRole: UserRole) {
    val destination = userRole.toHomeRoute()
    navigate(destination) {
        popUpTo(Route.Login) { inclusive = true }
    }
}

fun NavHostController.navigateToHomeFromSplash(userRole: UserRole) {
    val destination = userRole.toHomeRoute()
    navigate(destination) {
        popUpTo(Route.Splash) { inclusive = true }
    }
}

fun NavHostController.navigateToLogin() {
    navigate(Route.Login) {
        popUpTo(0) { inclusive = true }
    }
}
