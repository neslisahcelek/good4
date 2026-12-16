package com.good4.core.util

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController

actual fun shareText(text: String) = presentShareSheet(listOf(text))

@OptIn(ExperimentalForeignApi::class)
internal fun presentShareSheet(items: List<Any>) {
    val activeScene = UIApplication.sharedApplication.connectedScenes
        .filterIsInstance<UIWindowScene>()
        .firstOrNull { it.activationState == UISceneActivationStateForegroundActive }
        ?: UIApplication.sharedApplication.connectedScenes.filterIsInstance<UIWindowScene>().firstOrNull()
    val keyWindow = activeScene?.windows?.filterIsInstance<UIWindow>()?.firstOrNull { it.isKeyWindow() }
        ?: activeScene?.windows?.filterIsInstance<UIWindow>()?.firstOrNull()
        ?: UIApplication.sharedApplication.keyWindow
    var top = keyWindow?.rootViewController ?: return
    while (true) {
        val presented = top.presentedViewController ?: break
        if (presented.isBeingDismissed()) break
        top = presented
    }
    val sheet = UIActivityViewController(activityItems = items, applicationActivities = null)
    // iPad shows the sheet as a popover and crashes without an anchor.
    sheet.popoverPresentationController?.let { popover ->
        popover.sourceView = top.view
        val (width, height) = top.view.bounds.useContents { size.width to size.height }
        popover.sourceRect = CGRectMake(width / 2, height / 2, 1.0, 1.0)
        popover.permittedArrowDirections = 0uL
    }
    top.presentViewController(sheet, animated = true, completion = null)
}
