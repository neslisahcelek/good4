package com.good4.core.presentation

import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** How the app picks light or dark: by the device clock (default), or fixed by the user. */
enum class ThemeMode(val key: String) {
    AUTO("auto"), LIGHT("light"), DARK("dark");

    companion object {
        fun fromKey(key: String?): ThemeMode? = entries.firstOrNull { it.key == key }
    }
}

/** Dark from 19:00 until 07:00 on the device's own clock and time zone. */
const val AUTO_DARK_FROM_HOUR = 19
const val AUTO_DARK_UNTIL_HOUR = 7

fun isAutoDarkNow(): Boolean {
    val hour = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).hour
    return hour >= AUTO_DARK_FROM_HOUR || hour < AUTO_DARK_UNTIL_HOUR
}

fun ThemeMode.resolveDark(): Boolean = when (this) {
    ThemeMode.AUTO -> isAutoDarkNow()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/**
 * The saved mode. Before the mode existed only an on/off switch was stored, which defaulted to off,
 * so only an explicit "on" is carried over; everyone else starts on the clock.
 */
fun loadThemeMode(): ThemeMode =
    ThemeMode.fromKey(loadThemeModeKey()) ?: if (loadDarkModePreference()) ThemeMode.DARK else ThemeMode.AUTO

fun saveThemeMode(mode: ThemeMode) = saveThemeModeKey(mode.key)

expect fun loadDarkModePreference(): Boolean

expect fun loadThemeModeKey(): String?

expect fun saveThemeModeKey(key: String)
