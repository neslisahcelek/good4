package com.good4

import androidx.compose.ui.window.ComposeUIViewController
import com.good4.core.presentation.Good4Theme
import com.good4.core.util.AppEnvironment
import com.good4.quiz.presentation.QuizUiPreview
import platform.Foundation.NSProcessInfo
import com.good4.di.commonModule
import com.good4.di.platformModule
import org.koin.core.context.startKoin
import platform.UIKit.UIRectEdgeAll
import platform.UIKit.UIViewController

private var koinInitialized = false

fun MainViewController(): UIViewController {
    if (!koinInitialized) {
        startKoin {
            modules(commonModule, platformModule)
        }
        koinInitialized = true
    }

    // Debug-only design preview: `-quizPreview <stage>` shows the live quiz with sample data.
    val arguments = NSProcessInfo.processInfo.arguments.map { it.toString() }
    val quizPreviewStage = arguments.indexOf("-quizPreview")
        .takeIf { it >= 0 && AppEnvironment.isDebug }
        ?.let { arguments.getOrNull(it + 1) ?: "question4" }
    // Debug-only: `-communitiesShowcase <scenario>` shows the community discovery redesign with sample data.
    val communitiesShowcase = arguments.indexOf("-communitiesShowcase")
        .takeIf { it >= 0 && AppEnvironment.isDebug }
        ?.let { arguments.getOrNull(it + 1) ?: "full" }
    // Debug-only: `-campusEventsShowcase <full|empty>` shows the events box with sample data.
    val campusEventsShowcase = arguments.indexOf("-campusEventsShowcase")
        .takeIf { it >= 0 && AppEnvironment.isDebug }
        ?.let { arguments.getOrNull(it + 1) ?: "full" }
    // Debug-only: `-eventAdmissionShowcase <stage>` shows the event gate and community pages with sample data.
    val eventAdmissionShowcase = arguments.indexOf("-eventAdmissionShowcase")
        .takeIf { it >= 0 && AppEnvironment.isDebug }
        ?.let { arguments.getOrNull(it + 1) ?: "admission" }

    // Debug-only: `-communityPanelShowcase <tab>[-dark]` shows the community panel with sample data.
    val communityPanelShowcase = arguments.indexOf("-communityPanelShowcase")
        .takeIf { it >= 0 && AppEnvironment.isDebug }
        ?.let { arguments.getOrNull(it + 1) ?: "overview" }

    val controller = ComposeUIViewController(
        configure = {
            enforceStrictPlistSanityCheck = false
        }
    ) {
        if (quizPreviewStage != null) {
            Good4Theme { QuizUiPreview(quizPreviewStage) }
        } else if (campusEventsShowcase != null) {
            Good4Theme { com.good4.campusevents.CampusEventsShowcase(campusEventsShowcase) }
        } else if (communitiesShowcase != null) {
            Good4Theme { com.good4.community.discover.CommunityDiscoverShowcase(communitiesShowcase) }
        } else if (communityPanelShowcase != null) {
            com.good4.community.panel.CommunityPanelShowcase(communityPanelShowcase)
        } else if (eventAdmissionShowcase != null) {
            Good4Theme { com.good4.community.EventAdmissionShowcase(eventAdmissionShowcase) }
        } else {
            App()
        }
    }

    controller.edgesForExtendedLayout = UIRectEdgeAll
    controller.extendedLayoutIncludesOpaqueBars = true

    return controller
}

