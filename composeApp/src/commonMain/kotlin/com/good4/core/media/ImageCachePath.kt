package com.good4.core.media

import coil3.PlatformContext
import okio.Path

expect fun platformImageCacheDir(context: PlatformContext): Path?
