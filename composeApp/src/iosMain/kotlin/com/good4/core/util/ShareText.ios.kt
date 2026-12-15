package com.good4.core.util

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.popoverPresentationController

@OptIn(ExperimentalForeignApi::class)
actual fun shareText(text: String) {
    var top = UIApplication.sharedApplication.keyWindow?.rootViewController ?: return
    while (true) top = top.presentedViewController ?: break
    val sheet = UIActivityViewController(activityItems = listOf(text), applicationActivities = null)
    // iPad shows the sheet as a popover and crashes without an anchor.
    sheet.popoverPresentationController?.let { popover ->
        popover.sourceView = top.view
        val (width, height) = top.view.bounds.useContents { size.width to size.height }
        popover.sourceRect = CGRectMake(width / 2, height / 2, 1.0, 1.0)
    }
    top.presentViewController(sheet, animated = true, completion = null)
}
