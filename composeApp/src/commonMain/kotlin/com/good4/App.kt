package com.good4

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.good4.review.StoreReviewCoordinator
import org.koin.compose.koinInject
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.good4.core.presentation.AppBackground
import com.good4.core.presentation.Good4Theme
import com.good4.core.presentation.LocalThemeController
import com.good4.core.presentation.ThemeController
import com.good4.core.presentation.components.dismissKeyboardOnTap
import com.good4.core.presentation.ThemeMode
import com.good4.core.presentation.loadThemeMode
import com.good4.core.presentation.resolveDark
import com.good4.core.presentation.saveThemeMode
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.request.crossfade
import com.good4.core.media.platformImageCacheDir
import com.good4.navigation.Good4NavGraph
import com.good4.navigation.Route

@Composable
fun App(
    startDestination: Route = Route.Splash,
    onSplashReady: (() -> Unit)? = null
) {
    setSingletonImageLoaderFactory { context ->
        ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25)
                    .build()
            }
            .diskCache {
                platformImageCacheDir(context)?.let { dir ->
                    DiskCache.Builder()
                        .directory(dir)
                        .maxSizeBytes(80L * 1024 * 1024)
                        .build()
                }
            }
            .crossfade(true)
            .build()
    }
    val reviewCoordinator: StoreReviewCoordinator = koinInject()
    val permissionPrompts: com.good4.notification.HomePermissionPromptStore = koinInject()
    LifecycleResumeEffect(reviewCoordinator) {
        permissionPrompts.onForeground()
        reviewCoordinator.onForeground()
        onPauseOrDispose { reviewCoordinator.onBackground(); permissionPrompts.onBackground() }
    }
    var themeMode by remember { mutableStateOf(loadThemeMode()) }
    var isDarkMode by remember { mutableStateOf(themeMode.resolveDark()) }
    // On the clock setting, look again every minute so the theme turns at 19:00 and 07:00
    // while the app is open; coming back from the background re-checks right away.
    LaunchedEffect(themeMode) {
        isDarkMode = themeMode.resolveDark()
        while (themeMode == ThemeMode.AUTO) {
            delay(60_000)
            isDarkMode = themeMode.resolveDark()
        }
    }
    LifecycleResumeEffect(themeMode) {
        isDarkMode = themeMode.resolveDark()
        onPauseOrDispose { }
    }
    Good4Theme(darkTheme = isDarkMode) {
        CompositionLocalProvider(
            LocalThemeController provides ThemeController(
                isDark = isDarkMode,
                mode = themeMode,
                setMode = { mode ->
                    themeMode = mode
                    isDarkMode = mode.resolveDark()
                    saveThemeMode(mode)
                }
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AppBackground)
                    .dismissKeyboardOnTap()
            ) {
                Good4NavGraph(
                    startDestination = startDestination,
                    onSplashReady = onSplashReady
                )
            }
        }
    }
}
