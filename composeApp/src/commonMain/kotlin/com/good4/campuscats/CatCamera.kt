package com.good4.campuscats

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Lets the catch screen ask the live camera for a photo of the cat it is looking at. */
class CatCameraController {
    internal var photoProvider: suspend () -> ByteArray? = { null }
    internal var locationProvider: () -> GeoPoint? = { null }
    internal var torchSetter: (Boolean) -> Unit = {}
    internal var torchAvailable: () -> Boolean = { false }

    /** Turns the phone's back light on or off; does nothing on phones without one. */
    internal fun setTorch(on: Boolean) = torchSetter(on)

    internal fun hasTorch(): Boolean = torchAvailable()

    /** The latest camera frame cropped around the cat as PNG bytes, off the main thread. */
    internal suspend fun takeCatPhotoPng(): ByteArray? = photoProvider()

    /** Where the phone is, when the player allowed location. */
    internal fun currentLocation(): GeoPoint? = locationProvider()
}

/** Opens the system app settings page so the user can re-enable camera permission. */
internal expect fun openCameraAppSettings()

/**
 * The phone's back camera with an animal detector. Reports where a cat is in the view ([onDetection]
 * with null when none is visible) and calls [onUnavailable] when there is no camera or no permission.
 */
@Composable
expect fun CatCameraView(
    controller: CatCameraController,
    onDetection: (CatDetection?) -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier = Modifier
)
