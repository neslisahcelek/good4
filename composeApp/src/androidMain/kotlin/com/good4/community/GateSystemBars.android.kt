package com.good4.community

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private var activeDarkPages = 0
private var savedLightStatusBars: Boolean? = null

@Composable
actual fun DarkPageSystemBars() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (activeDarkPages == 0) {
            savedLightStatusBars = controller?.isAppearanceLightStatusBars
        }
        activeDarkPages += 1
        controller?.isAppearanceLightStatusBars = false
        onDispose {
            activeDarkPages = (activeDarkPages - 1).coerceAtLeast(0)
            if (activeDarkPages == 0) {
                val previous = savedLightStatusBars
                savedLightStatusBars = null
                if (previous != null) controller?.isAppearanceLightStatusBars = previous
            }
        }
    }
}
