package com.good4.campuscats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIView
import platform.posix.memcpy
import kotlin.coroutines.resume

/** Swift reports detections through this; values are fractions (0..1) except [fovDeg]. */
interface NativeCatCameraListener {
    /** [depthMeters] is -1 when the phone cannot measure depth; [screenScore] is -1 while still checking. */
    fun onCat(
        centerX: Double, centerY: Double, width: Double, height: Double,
        imageWidth: Double, fovDeg: Double, depthMeters: Double, screenScore: Double, looksLikeScreen: Boolean
    )
    fun onNoCat()
    fun onUnavailable()
}

/** Callback for asynchronous photo capture off the main thread. */
interface NativeCatPhotoCallback {
    fun onPhoto(data: NSData?)
}

/** Implemented in Swift (CatCamera.swift): AVFoundation camera + Vision animal detector. */
interface NativeCatCamera {
    fun start(listener: NativeCatCameraListener): UIView
    fun stop(view: UIView)
    fun captureCatPhotoPng(view: UIView, callback: NativeCatPhotoCallback)
    fun hasTorch(view: UIView): Boolean
    fun setTorch(view: UIView, on: Boolean)
    /** Last known position; NaN when location is off or not known yet. */
    fun latitude(): Double
    fun longitude(): Double
}

object CatCameraBridge {
    var camera: NativeCatCamera? = null
}

internal actual fun openCameraAppSettings() {
    val url = NSURL.URLWithString(UIApplicationOpenSettingsURLString) ?: return
    UIApplication.sharedApplication.openURL(url, options = emptyMap<Any?, Any>(), completionHandler = null)
}

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun CatCameraView(
    controller: CatCameraController,
    onDetection: (CatDetection?) -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier
) {
    val camera = CatCameraBridge.camera
    val detection by rememberUpdatedState(onDetection)
    val unavailable by rememberUpdatedState(onUnavailable)
    if (camera == null) {
        LaunchedEffect(Unit) { unavailable() }
        return
    }
    val listener = remember {
        object : NativeCatCameraListener {
            override fun onCat(
                centerX: Double, centerY: Double, width: Double, height: Double,
                imageWidth: Double, fovDeg: Double, depthMeters: Double, screenScore: Double, looksLikeScreen: Boolean
            ) {
                detection(
                    CatDetection(
                        centerX = centerX.toFloat(),
                        centerY = centerY.toFloat(),
                        widthFraction = width.toFloat(),
                        heightFraction = height.toFloat(),
                        imageWidthFraction = imageWidth.toFloat(),
                        fovDeg = fovDeg.toFloat(),
                        depthMeters = depthMeters.takeIf { it > 0 }?.toFloat(),
                        screenScore = screenScore.takeIf { it >= 0 }?.toFloat(),
                        looksLikeScreen = looksLikeScreen
                    )
                )
            }
            override fun onNoCat() = detection(null)
            override fun onUnavailable() = unavailable()
        }
    }
    val viewHolder = remember { arrayOfNulls<UIView>(1) }
    DisposableEffect(controller) {
        controller.photoProvider = {
            val view = viewHolder[0]
            if (view == null) null
            else suspendCancellableCoroutine { cont ->
                camera.captureCatPhotoPng(view, object : NativeCatPhotoCallback {
                    override fun onPhoto(data: NSData?) {
                        if (!cont.isActive) return
                        val bytes = data?.let { nsData ->
                            val result = ByteArray(nsData.length.toInt())
                            if (result.isNotEmpty()) result.usePinned { memcpy(it.addressOf(0), nsData.bytes, nsData.length) }
                            result.takeIf { it.isNotEmpty() }
                        }
                        cont.resume(bytes)
                    }
                })
            }
        }
        controller.torchSetter = { on -> viewHolder[0]?.let { camera.setTorch(it, on) } }
        controller.torchAvailable = { viewHolder[0]?.let { camera.hasTorch(it) } ?: false }
        controller.locationProvider = {
            val lat = camera.latitude()
            val lon = camera.longitude()
            if (lat.isNaN() || lon.isNaN()) null else GeoPoint(lat, lon)
        }
        onDispose {
            controller.photoProvider = { null }
            controller.locationProvider = { null }
            controller.torchSetter = {}
            controller.torchAvailable = { false }
        }
    }
    UIKitView(
        factory = { camera.start(listener).also { viewHolder[0] = it } },
        modifier = modifier,
        onRelease = {
            viewHolder[0] = null
            camera.stop(it)
        },
        properties = UIKitInteropProperties(isInteractive = false, isNativeAccessibilityEnabled = false)
    )
}
