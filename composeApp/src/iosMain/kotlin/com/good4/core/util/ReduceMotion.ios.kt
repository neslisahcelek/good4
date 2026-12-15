package com.good4.core.util

import platform.UIKit.UIAccessibilityIsReduceMotionEnabled

actual fun isReduceMotionEnabled(): Boolean = UIAccessibilityIsReduceMotionEnabled()
