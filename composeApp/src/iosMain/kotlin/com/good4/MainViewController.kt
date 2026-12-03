package com.good4

import androidx.compose.ui.window.ComposeUIViewController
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

    // Debug-only: `-eventAdmissionShowcase <ticket|admission>` shows QR event entry with sample data.
    val arguments = platform.Foundation.NSProcessInfo.processInfo.arguments.map { it.toString() }
    val eventAdmissionShowcase = arguments.indexOf("-eventAdmissionShowcase")
        .takeIf { it >= 0 && com.good4.core.util.AppEnvironment.isDebug }
        ?.let { arguments.getOrNull(it + 1) ?: "admission" }

    val controller = ComposeUIViewController(
        configure = {
            enforceStrictPlistSanityCheck = false
        }
    ) {
        if (eventAdmissionShowcase != null) {
            com.good4.core.presentation.Good4Theme { com.good4.community.EventAdmissionShowcase(eventAdmissionShowcase) }
        } else {
            App()
        }
    }

    controller.edgesForExtendedLayout = UIRectEdgeAll
    controller.extendedLayoutIncludesOpaqueBars = true

    return controller
}

