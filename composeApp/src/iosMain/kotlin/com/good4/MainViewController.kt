package com.good4

import androidx.compose.ui.window.ComposeUIViewController
import com.good4.core.presentation.Good4Theme
import com.good4.core.util.AppEnvironment
import com.good4.quiz.presentation.QuizUiPreview
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSUserDefaults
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
    // Debug-only: `-runStickerDemo <on|off>` opens the running club's sticker trial; remembered like the cats one below.
    val runStickerDemo = AppEnvironment.isDebug && NSUserDefaults.standardUserDefaults.let { defaults ->
        arguments.indexOf("-runStickerDemo").takeIf { it >= 0 }?.let { defaults.setObject(arguments.getOrNull(it + 1) ?: "on", "runStickerDemo") }
        defaults.stringForKey("runStickerDemo") == "on"
    }
    // Debug-only: `-campusCatsShowcase <live|home|ranking|bubble|bubble-dark|profile|profile-met|far|near|meet|off>` opens the cat prototype: `live` is the
    // cats home on the real camera (`home` the same with the drawn scene), `far`/`near` on a drawn scene. The choice is remembered so the phone build opens
    // straight into it from the home screen; `off` returns to the normal app.
    val campusCatsShowcase = if (AppEnvironment.isDebug) {
        val defaults = NSUserDefaults.standardUserDefaults
        arguments.indexOf("-campusCatsShowcase").takeIf { it >= 0 }?.let {
            defaults.setObject(arguments.getOrNull(it + 1) ?: "live", "campusCatsShowcase")
        }
        defaults.stringForKey("campusCatsShowcase")?.takeIf { it != "off" }
    } else {
        null
    }

    if (campusCatsShowcase != null) {
        // Only `live` talks to the server; the drawn-scene previews keep the guides' sample cats.
        com.good4.campuscats.CampusCatsCloud.enabled = campusCatsShowcase == "live"
    }

    val controller = ComposeUIViewController(
        configure = {
            enforceStrictPlistSanityCheck = false
        }
    ) {
        if (runStickerDemo) {
            com.good4.community.RunStickerDemo { platform.UIKit.UIAccessibilityIsReduceMotionEnabled() }
        } else if (campusCatsShowcase != null) {
            Good4Theme {
                when (campusCatsShowcase) {
                    "live" -> com.good4.campuscats.CampusCatsApp()
                    "home" -> com.good4.campuscats.CampusCatsApp(useCamera = false)
                    "bubble" -> com.good4.campuscats.CampusCatsBubbleShowcase()
                    "bubble-dark" -> com.good4.campuscats.CampusCatsBubbleShowcase(dark = true)
                    "ranking" -> com.good4.campuscats.CampusCatsApp(useCamera = false, startRanking = true)
                    "profile" -> com.good4.campuscats.CampusCatsApp(useCamera = false, startProfile = "duman")
                    "profile-met" -> com.good4.campuscats.CampusCatsApp(useCamera = false, startProfile = "duman", previewMet = true)
                    else -> com.good4.campuscats.CatCatchShowcase(campusCatsShowcase)
                }
            }
        } else if (quizPreviewStage != null) {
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

