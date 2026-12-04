package com.good4.core.presentation

import platform.Foundation.NSUserDefaults

private const val DARK_MODE_KEY = "dark_mode_enabled"
private const val THEME_MODE_KEY = "theme_mode"

actual fun loadDarkModePreference(): Boolean =
    NSUserDefaults.standardUserDefaults.boolForKey(DARK_MODE_KEY)

actual fun loadThemeModeKey(): String? =
    NSUserDefaults.standardUserDefaults.stringForKey(THEME_MODE_KEY)

actual fun saveThemeModeKey(key: String) {
    NSUserDefaults.standardUserDefaults.setObject(key, THEME_MODE_KEY)
}
