package com.good4.core.media

import coil3.PlatformContext
import okio.Path
import okio.Path.Companion.toOkioPath

actual fun platformImageCacheDir(context: PlatformContext): Path? =
    context.cacheDir.resolve("coil_image_cache").toOkioPath()
