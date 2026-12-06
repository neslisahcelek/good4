package com.good4.community

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import platform.UIKit.UIApplication
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIWindow

private var activeDarkPages = 0
private var savedInterfaceStyle: UIUserInterfaceStyle? = null

@Composable
actual fun DarkPageSystemBars() {
    DisposableEffect(Unit) {
        val window = UIApplication.sharedApplication.keyWindow as UIWindow?
        if (activeDarkPages == 0) {
            savedInterfaceStyle = window?.overrideUserInterfaceStyle ?: UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified
        }
        activeDarkPages += 1
        window?.overrideUserInterfaceStyle = UIUserInterfaceStyle.UIUserInterfaceStyleDark
        onDispose {
            activeDarkPages = (activeDarkPages - 1).coerceAtLeast(0)
            if (activeDarkPages == 0) {
                val previous = savedInterfaceStyle ?: UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified
                savedInterfaceStyle = null
                window?.overrideUserInterfaceStyle = previous
            }
        }
    }
}
