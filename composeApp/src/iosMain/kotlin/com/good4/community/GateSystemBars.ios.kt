package com.good4.community

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import platform.UIKit.UIApplication
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIWindow

@Composable
actual fun DarkPageSystemBars() {
    DisposableEffect(Unit) {
        val window = UIApplication.sharedApplication.keyWindow as UIWindow?
        val previous = window?.overrideUserInterfaceStyle ?: UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified
        window?.overrideUserInterfaceStyle = UIUserInterfaceStyle.UIUserInterfaceStyleDark
        onDispose { window?.overrideUserInterfaceStyle = previous }
    }
}
