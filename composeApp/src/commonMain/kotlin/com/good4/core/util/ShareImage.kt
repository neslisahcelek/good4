package com.good4.core.util

import androidx.compose.ui.graphics.ImageBitmap

/** Opens the phone's share sheet with [image] as a picture (Instagram offers its story there). */
expect fun shareImage(image: ImageBitmap, name: String)

/** Saves [image] to the phone's photos; [onDone] gets false when the phone refused. */
expect fun saveImageToPhotos(image: ImageBitmap, name: String, onDone: (Boolean) -> Unit)
