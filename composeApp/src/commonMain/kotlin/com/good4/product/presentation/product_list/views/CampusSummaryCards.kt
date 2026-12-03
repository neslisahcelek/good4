package com.good4.product.presentation.product_list.views

import androidx.compose.runtime.*
import com.good4.weather.CampusWeatherRepository
import org.koin.compose.koinInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.TimeZone
import kotlin.math.roundToInt
import good4.composeapp.generated.resources.Res
import good4.composeapp.generated.resources.akdeniz_campus_weather
import good4.composeapp.generated.resources.akdeniz_campus_weather_day_courts
import good4.composeapp.generated.resources.akdeniz_campus_weather_night
import good4.composeapp.generated.resources.akdeniz_campus_weather_night_palms
import good4.composeapp.generated.resources.akdeniz_campus_weather_rain
import good4.composeapp.generated.resources.akdeniz_campus_weather_sunset
import org.jetbrains.compose.resources.DrawableResource

private data class CampusWeather(val temperature: String, val label: String, val rainy: Boolean = false)

// Process-wide so returning to the home tab reuses the last reading instead of
// hitting Firestore and showing "Yükleniyor…" on every visit.
private object CampusWeatherCache {
    private const val MAX_AGE_MILLIS = 15 * 60 * 1000L
    // The server refreshes every 30 minutes; anything older means the job is failing.
    private const val STALE_AFTER_MILLIS = 3 * 60 * 60 * 1000L
    private val mutex = Mutex()
    private var fetchedAtMillis = 0L
    var latest: CampusWeather? = null
        private set

    /** Returns a fresh reading, or the last good one when the refresh fails. */
    suspend fun load(repository: CampusWeatherRepository): CampusWeather? = mutex.withLock {
        val now = Clock.System.now().toEpochMilliseconds()
        if (latest != null && now - fetchedAtMillis < MAX_AGE_MILLIS) return@withLock latest
        fetch(repository, now)?.let {
            latest = it
            fetchedAtMillis = now
        }
        latest
    }

    private suspend fun fetch(repository: CampusWeatherRepository, now: Long): CampusWeather? = try {
        repository.current()
            ?.takeIf { it.temperature != null && now - (it.updatedAtMillis ?: 0L) < STALE_AFTER_MILLIS }
            ?.let { CampusWeather("${it.temperature!!.roundToInt()}°", it.label ?: "Hava durumu", isRainy(it.symbolCode)) }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }
}

// Approximate Antalya sunrise and sunset per month (Turkey stays on UTC+3 all year), in minutes.
private val AntalyaSunriseMinutes = intArrayOf(445, 430, 400, 365, 335, 325, 335, 355, 380, 400, 425, 445)
private val AntalyaSunsetMinutes = intArrayOf(1055, 1085, 1110, 1135, 1160, 1180, 1180, 1155, 1120, 1085, 1055, 1045)

/** MET Norway symbol codes with falling water ("lightrain", "rainshowers_day", "heavyrainandthunder"…). */
internal fun isRainy(symbolCode: String?): Boolean {
    val base = symbolCode?.substringBefore('_')?.lowercase() ?: return false
    return "rain" in base || "sleet" in base || "thunder" in base
}

/** A campus photo and where to crop it in the short card. */
internal data class CampusPhoto(val image: DrawableResource, val verticalBias: Float)

private val DayPhotos = listOf(
    CampusPhoto(Res.drawable.akdeniz_campus_weather, 0f),
    CampusPhoto(Res.drawable.akdeniz_campus_weather_day_courts, 0.25f)
)
private val EveningPhotos = listOf(
    // The evening photos are tall; crop towards the bottom so the road and palms stay in view.
    CampusPhoto(Res.drawable.akdeniz_campus_weather_night, 0.8f),
    CampusPhoto(Res.drawable.akdeniz_campus_weather_sunset, 0.45f),
    CampusPhoto(Res.drawable.akdeniz_campus_weather_night_palms, 0.35f)
)
private val RainPhoto = CampusPhoto(Res.drawable.akdeniz_campus_weather_rain, 0.35f)

/** Rain wins; otherwise day or evening by Antalya sunrise and sunset, one photo per day so it doesn't flicker. */
internal fun campusPhotoFor(rainy: Boolean, minutesOfDay: Int, month: Int, dayOfYear: Int): CampusPhoto {
    if (rainy) return RainPhoto
    val night = minutesOfDay < AntalyaSunriseMinutes[month - 1] || minutesOfDay >= AntalyaSunsetMinutes[month - 1]
    val pool = if (night) EveningPhotos else DayPhotos
    return pool[dayOfYear % pool.size]
}

internal fun currentCampusPhoto(rainy: Boolean): CampusPhoto {
    val now = Clock.System.now().toLocalDateTime(TimeZone.of("Europe/Istanbul"))
    return campusPhotoFor(rainy, now.hour * 60 + now.minute, now.monthNumber, now.dayOfYear)
}

/** The campus weather the home card shows, from the shared cache; label says when it cannot be read. */
internal data class CampusWeatherUi(val temperature: String, val label: String, val rainy: Boolean)

@Composable
internal fun rememberCampusWeather(): CampusWeatherUi {
    val weatherRepository: CampusWeatherRepository = koinInject()
    val cached = CampusWeatherCache.latest
    var weather by remember {
        mutableStateOf(CampusWeatherUi(cached?.temperature ?: "—", cached?.label ?: "Yükleniyor…", cached?.rainy ?: false))
    }
    LaunchedEffect(Unit) {
        weather = CampusWeatherCache.load(weatherRepository)
            ?.let { CampusWeatherUi(it.temperature, it.label, it.rainy) }
            ?: weather.copy(label = "Şu an alınamıyor")
    }
    return weather
}
