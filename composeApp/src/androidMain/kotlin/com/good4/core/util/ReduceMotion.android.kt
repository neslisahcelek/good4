package com.good4.core.util

import android.content.Context
import android.provider.Settings
import org.koin.core.context.GlobalContext

actual fun isReduceMotionEnabled(): Boolean = runCatching {
    Settings.Global.getFloat(GlobalContext.get().get<Context>().contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}.getOrDefault(false)
