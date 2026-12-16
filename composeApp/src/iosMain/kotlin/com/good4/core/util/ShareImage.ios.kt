package com.good4.core.util

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import platform.Foundation.NSData
import platform.Foundation.create
import platform.Photos.PHAssetChangeRequest
import platform.Photos.PHPhotoLibrary
import platform.UIKit.UIImage
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

@OptIn(ExperimentalForeignApi::class)
private fun ImageBitmap.toUIImage(): UIImage? {
    val bytes = Image.makeFromBitmap(asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)?.bytes ?: return null
    val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
    return UIImage.imageWithData(data)
}

actual fun shareImage(image: ImageBitmap, name: String) {
    image.toUIImage()?.let { presentShareSheet(listOf(it)) }
}

actual fun saveImageToPhotos(image: ImageBitmap, name: String, onDone: (Boolean) -> Unit) {
    val picture = image.toUIImage() ?: return onDone(false)
    // Asks for add-only photo access the first time.
    PHPhotoLibrary.sharedPhotoLibrary().performChanges(
        { PHAssetChangeRequest.creationRequestForAssetFromImage(picture) },
        completionHandler = { saved, _ -> dispatch_async(dispatch_get_main_queue()) { onDone(saved) } },
    )
}
