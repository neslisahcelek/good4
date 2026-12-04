package com.good4.core.presentation

import android.content.Context
import org.koin.core.context.GlobalContext

private const val PREFERENCES_NAME = "good4_preferences"
private const val DARK_MODE_KEY = "dark_mode_enabled"
private const val THEME_MODE_KEY = "theme_mode"

private fun preferences() = GlobalContext.get().get<Context>()
    .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

actual fun loadDarkModePreference(): Boolean =
    runCatching { preferences().getBoolean(DARK_MODE_KEY, false) }.getOrDefault(false)

actual fun loadThemeModeKey(): String? =
    runCatching { preferences().getString(THEME_MODE_KEY, null) }.getOrNull()

actual fun saveThemeModeKey(key: String) {
    runCatching { preferences().edit().putString(THEME_MODE_KEY, key).apply() }
}
