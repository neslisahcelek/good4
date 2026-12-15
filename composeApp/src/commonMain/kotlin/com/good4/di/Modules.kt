package com.good4.di

import com.good4.admin.presentation.campaigns.AdminCampaignsViewModel
import com.good4.admin.presentation.dashboard.AdminDashboardViewModel
import com.good4.admin.presentation.editstudentcredit.EditStudentCreditViewModel
import com.good4.admin.presentation.products.AdminProductsViewModel
import com.good4.admin.presentation.profile.AdminProfileViewModel
import com.good4.auth.data.repository.AuthRepository
import com.good4.auth.presentation.login.LoginViewModel
import com.good4.auth.presentation.register.business.BusinessRegisterViewModel
import com.good4.auth.presentation.register.student.StudentRegisterViewModel
import com.good4.auth.presentation.verify_email.EmailVerificationViewModel
import com.good4.business.data.dto.FirestoreBusinessRepository
import com.good4.business.presentation.dashboard.BusinessDashboardViewModel
import com.good4.business.presentation.products.BusinessProductsViewModel
import com.good4.business.presentation.profile.BusinessProfileViewModel
import com.good4.business.presentation.verify.VerifyCodeViewModel
import com.good4.calendar.AcademicCalendarRepository
import com.good4.calendar.AcademicCalendarViewModel
import com.good4.campaign.data.repository.CampaignRepository
import com.good4.code.data.repository.CodeRepository
import com.good4.config.data.repository.AppConfigRepository
import com.good4.community.CommunityRepository
import com.good4.core.data.local.StartupSessionCache
import com.good4.core.data.repository.FirestoreRepository
import com.good4.core.data.repository.FirestoreRepositoryImpl
import com.good4.core.data.repository.ProductImageUploadRepository
import com.good4.core.presentation.sessionrestore.SessionRestoreViewModel
import com.good4.core.presentation.splash.SplashViewModel
import com.good4.dining.data.repository.AkdenizDiningMenuRepository
import com.good4.dining.data.repository.KykMenuRepository
import com.good4.dining.data.repository.MealRatingRepository
import com.good4.dining.presentation.AkdenizDiningMenuViewModel
import com.good4.feedback.FeedbackRepository
import com.good4.feedback.FeedbackViewModel
import com.good4.product.data.repository.FirestoreProductRepository
import com.good4.product.presentation.product_list.ProductListViewModel
import com.good4.schedule.presentation.ClassScheduleViewModel
import com.good4.student.presentation.profile.StudentProfileViewModel
import com.good4.student.presentation.reservations.StudentReservationsViewModel
import com.good4.user.data.repository.UserRepository
import com.good4.user.presentation.accountsettings.AccountSettingsViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

expect val platformModule: org.koin.core.module.Module

val commonModule = module {
    single { com.good4.notification.HomePermissionPromptStore() }
    viewModel { com.good4.notification.HomePermissionSuggestionsViewModel(get(), get(), get<com.good4.notification.NotificationRepository>()) }
    viewModel { com.good4.analytics.AnalyticsConsentViewModel(get()) }
    viewModel { com.good4.analytics.AnalyticsInteractionViewModel(get()) }
    viewModel { com.good4.update.AppUpdateViewModel(get<AppConfigRepository>()) }
    viewModel { com.good4.update.ForceUpdateViewModel(get<AppConfigRepository>()) }
    single { com.good4.notification.NotificationRepository(get(), get()) }
    viewModel { com.good4.notification.NotificationsViewModel(get<com.good4.notification.NotificationRepository>()) }
    single { com.good4.review.StoreReviewCoordinator(com.good4.review.DeviceReviewStorage()) }
    viewModel { com.good4.review.StoreReviewViewModel(get(), analytics = get()) }
    single { com.good4.student.home.HomeLayoutStore(com.good4.student.home.DeviceHomeLayoutStorage()) }
    viewModel { com.good4.student.home.HomeLayoutViewModel(get(), get()) }
    single { com.good4.community.CommunityRepository(get(), get(), get()) }
    viewModel { com.good4.community.CommunityViewModel(get(), analytics = get()) }
    viewModel { com.good4.community.MyEventsViewModel(get()) }
    viewModel { com.good4.community.StaffCodeViewModel(get()) }
    single<FirestoreRepository> { FirestoreRepositoryImpl() }

    single { AppConfigRepository(get<FirestoreRepository>()) }

    single { FirestoreBusinessRepository(get<FirestoreRepository>()) }
    single { UserRepository(get<FirestoreRepository>(), get<AppConfigRepository>()) }
    single { FirestoreProductRepository(get<FirestoreRepository>(), get<FirestoreBusinessRepository>()) }
    single { CampaignRepository(get<FirestoreRepository>()) }
    single { CodeRepository(get<FirestoreRepository>(), get<FirestoreBusinessRepository>(), get<FirestoreProductRepository>(), get<AppConfigRepository>()) }
    single { AkdenizDiningMenuRepository(get<FirestoreRepository>()) }
    single { KykMenuRepository(get<FirestoreRepository>()) }
    single { MealRatingRepository(get<FirestoreRepository>(), get()) }
    single { com.good4.suspendedmeal.SuspendedMealRepository(get<FirestoreRepository>()) }
    single { com.good4.weather.CampusWeatherRepository(get<FirestoreRepository>()) }
    single { AcademicCalendarRepository(get<FirestoreRepository>()) }
    single { FeedbackRepository(get<FirestoreRepository>(), get<AuthRepository>()) }
    single { com.good4.eduverification.EduVerificationRepository(get<FirestoreRepository>(), get<AuthRepository>()) }
    single<com.good4.discounts.DiscountDataSource> { com.good4.discounts.DiscountRepository(get(), get()) }
    viewModel { com.good4.discounts.DiscountViewModel(get()) }
    single { com.good4.campuscloset.CampusClosetBadge() }
    single { com.good4.campuscloset.CampusEmailVerificationRepository(get<AuthRepository>()) }
    single { com.good4.campuscloset.CampusClosetRepository(get<AuthRepository>(), get()) }
    single { com.good4.social.SocialBadge() }
    single { com.good4.social.SocialRepository(get<AuthRepository>(), get()) }
    single<com.good4.campusevents.CampusEventsDataSource> { com.good4.campusevents.CampusEventsRepository(get()) }
    single<com.good4.campuscloset.CampusClosetFeedDataSource> { get<com.good4.campuscloset.CampusClosetRepository>() }
    single { com.good4.quiz.data.QuizRepository() }

    viewModel { LoginViewModel(get<AuthRepository>(), get<UserRepository>(), get<StartupSessionCache>()) }
    viewModel {
        StudentRegisterViewModel(
            get<AuthRepository>(),
            get<UserRepository>(),
            get<AppConfigRepository>(),
            get<StartupSessionCache>()
        )
    }
    viewModel {
        BusinessRegisterViewModel(
            get<AuthRepository>(),
            get<UserRepository>(),
            get<FirestoreBusinessRepository>(),
            get<StartupSessionCache>()
        )
    }
    viewModel {
        EmailVerificationViewModel(
            get<AuthRepository>(),
            get<UserRepository>(),
            get<StartupSessionCache>()
        )
    }
    viewModel { ProductListViewModel(get<FirestoreProductRepository>(), get<CodeRepository>(), get<AuthRepository>(), get<AppConfigRepository>(), get<UserRepository>()) }
    viewModel {
        StudentProfileViewModel(
            get<AuthRepository>(),
            get<UserRepository>(),
            get<CommunityRepository>()
        )
    }
    viewModel {
        StudentReservationsViewModel(
            get<AuthRepository>(),
            get<CodeRepository>(),
            get<UserRepository>(),
            get<FirestoreProductRepository>(),
            get<AppConfigRepository>()
        )
    }
    viewModel { BusinessProfileViewModel(get<AuthRepository>(), get<UserRepository>(), get<FirestoreBusinessRepository>()) }
    viewModel {
        BusinessDashboardViewModel(
            get<AuthRepository>(),
            get<FirestoreBusinessRepository>(),
            get<CodeRepository>(),
            get<FirestoreProductRepository>()
        )
    }
    viewModel { VerifyCodeViewModel(get<AuthRepository>(), get<FirestoreBusinessRepository>(), get<CodeRepository>(), get<FirestoreProductRepository>(), get()) }
    viewModel {
        BusinessProductsViewModel(
            get<AuthRepository>(),
            get<FirestoreBusinessRepository>(),
            get<FirestoreProductRepository>(),
            get<ProductImageUploadRepository>()
        )
    }
    viewModel {
        AdminDashboardViewModel(
            get<FirestoreProductRepository>(),
            get<FirestoreBusinessRepository>(),
            get<CampaignRepository>(),
            get<UserRepository>()
        )
    }
    viewModel { AdminCampaignsViewModel(get<CampaignRepository>()) }
    viewModel {
        AdminProductsViewModel(
            get<FirestoreProductRepository>(),
            get<FirestoreBusinessRepository>(),
            get<ProductImageUploadRepository>()
        )
    }
    viewModel { EditStudentCreditViewModel(get<UserRepository>()) }
    viewModel { AdminProfileViewModel(get<AuthRepository>(), get<UserRepository>()) }
    viewModel {
        SplashViewModel(
            get<AuthRepository>(),
            get<UserRepository>(),
            get<AppConfigRepository>(),
            get<StartupSessionCache>()
        )
    }
    viewModel { SessionRestoreViewModel(get<AuthRepository>(), get<UserRepository>(), get<StartupSessionCache>()) }
    viewModel { AkdenizDiningMenuViewModel(get<AkdenizDiningMenuRepository>(), get<KykMenuRepository>(), get<MealRatingRepository>(), analytics = get()) }
    viewModel { AcademicCalendarViewModel(get<AcademicCalendarRepository>()) }
    viewModel { ClassScheduleViewModel(get<AuthRepository>(), get<UserRepository>()) }
    viewModel { FeedbackViewModel(get<FeedbackRepository>(), analytics = get()) }
    viewModel { com.good4.eduverification.EduVerificationViewModel(get<com.good4.eduverification.EduVerificationRepository>(), analytics = get()) }
    viewModel { com.good4.suspendedmeal.SuspendedMealsViewModel(get(), analytics = get()) }
    viewModel { com.good4.campuscloset.CampusClosetFeedViewModel(get(), analytics = get()) }
    viewModel { com.good4.campuscloset.CampusEmailVerificationViewModel(get<com.good4.campuscloset.CampusEmailVerificationRepository>()) }
    viewModel { com.good4.campuscloset.CampusClosetListingViewModel(get(), analytics = get()) }
    viewModel { com.good4.campuscloset.CampusClosetNewListingViewModel(get(), analytics = get()) }
    viewModel { com.good4.campuscloset.CampusClosetMyListingsViewModel(get()) }
    viewModel { com.good4.campuscloset.CampusClosetInboxViewModel(get()) }
    viewModel { com.good4.campuscloset.CampusClosetChatViewModel(get(), analytics = get()) }
    viewModel { com.good4.campuscloset.CampusClosetFavoritesViewModel(get()) }
    viewModel { com.good4.campuscloset.CampusClosetBlockedViewModel(get()) }
    viewModel { com.good4.social.SocialHomeViewModel(get<com.good4.social.SocialRepository>(), analytics = get()) }
    viewModel { com.good4.campusevents.CampusEventsViewModel(get()) }
    viewModel { com.good4.campuscats.CampusCatsViewModel(get<AuthRepository>(), analytics = get()) }
    viewModel { com.good4.social.SocialCreateViewModel(get(), analytics = get()) }
    viewModel { com.good4.social.SocialActivityViewModel(get(), analytics = get()) }
    viewModel { com.good4.social.SocialRequestsViewModel(get(), analytics = get()) }
    viewModel { com.good4.social.SocialInboxViewModel(get()) }
    viewModel { com.good4.social.SocialChatViewModel(get(), analytics = get()) }
    viewModel { params ->
        com.good4.quiz.presentation.play.QuizPlayerViewModel(
            sessionId = params.get(),
            repository = get(),
            authRepository = get(),
            activeQuizStore = get(),
            analytics = get()
        )
    }
    viewModel { params ->
        com.good4.quiz.presentation.host.QuizHostViewModel(
            sessionId = params.get(),
            repository = get(),
            activeQuizStore = get(),
            analytics = get()
        )
    }
    viewModel { params ->
        com.good4.quiz.presentation.host.QuizReportViewModel(
            sessionId = params.get(),
            repository = get()
        )
    }
    viewModel {
        AccountSettingsViewModel(
            get<AuthRepository>(),
            get<UserRepository>(),
            get<FirestoreBusinessRepository>(),
            get<AppConfigRepository>(),
            get<CommunityRepository>()
        )
    }
}
