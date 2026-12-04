package com.good4.dining.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.BakeryDining
import androidx.compose.material.icons.outlined.DinnerDining
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.good4.community.DarkPageSystemBars
import com.good4.community.GateType
import com.good4.community.GlassCircle
import com.good4.community.LoadingLine
import com.good4.community.ProvideGateType
import com.good4.core.presentation.ClosetAccessoriesAccent
import com.good4.core.presentation.ClosetBooksAccent
import com.good4.core.presentation.GatePalette
import com.good4.core.presentation.PrimaryGreen
import com.good4.core.presentation.components.SettingsGroup
import com.good4.core.presentation.components.SettingsHairline
import com.good4.core.presentation.components.SettingsLinkRow
import com.good4.dining.domain.DailyMeal
import com.good4.dining.domain.MEAL_RATING_MIN_VOTES
import com.good4.dining.domain.MealRating
import com.good4.dining.domain.MealVote
import com.good4.dining.domain.ratingOpensAt
import good4.composeapp.generated.resources.*
import kotlinx.coroutines.delay
import kotlinx.datetime.Clock
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview

private val IstanbulZone = TimeZone.of("Europe/Istanbul")

/** What one meal slot shows: title, place, and the items served (empty when not published). */
internal data class MealContent(
    val meal: DailyMeal,
    val title: String,
    val place: String,
    val icon: ImageVector,
    val items: List<String>,
    val emptyText: String,
    val calories: Int? = null,
    /** False when the items belong to another day (the KYK fallback), so they cannot be rated today. */
    val isToday: Boolean = true
)

@Composable
internal fun AkdenizDiningMenuState.meals(): List<MealContent> {
    val weekend = runCatching { LocalDate.parse(loadedDate).dayOfWeek }.getOrNull()
        ?.let { it == DayOfWeek.SATURDAY || it == DayOfWeek.SUNDAY } ?: false
    val notPublished = if (isLoading) stringResource(Res.string.loading) else stringResource(Res.string.daily_menu_not_published)
    // When today's KYK list is missing, the next published day is shown and labelled, never passed off as today.
    val kykPlace = kykDayLabel?.let { "KYK · $it" } ?: "KYK"
    return listOf(
        MealContent(
            DailyMeal.KYK_BREAKFAST, stringResource(Res.string.daily_menu_breakfast), kykPlace, Icons.Outlined.BakeryDining,
            kykDay?.breakfast.orEmpty(), notPublished, isToday = kykDayLabel == null
        ),
        MealContent(
            DailyMeal.CAFETERIA, stringResource(Res.string.daily_menu_cafeteria), stringResource(Res.string.campus_closet_merkezi_yemekhane), Icons.Outlined.Restaurant,
            cafeteriaToday?.meals.orEmpty(),
            if (weekend && !isLoading) stringResource(Res.string.daily_menu_weekend_closed) else notPublished,
            cafeteriaToday?.calories
        ),
        MealContent(
            DailyMeal.KYK_DINNER, stringResource(Res.string.daily_menu_dinner), kykPlace, Icons.Outlined.DinnerDining,
            kykDay?.dinner.orEmpty(), notPublished, isToday = kykDayLabel == null
        )
    )
}

/** Morning shows breakfast, midday the cafeteria, afternoon onwards the KYK dinner. */
internal fun mealForNow(): DailyMeal {
    val hour = Clock.System.now().toLocalDateTime(IstanbulZone).hour
    return when {
        hour < 10 -> DailyMeal.KYK_BREAKFAST
        hour < 15 -> DailyMeal.CAFETERIA
        else -> DailyMeal.KYK_DINNER
    }
}

/** Full page with only today's menus; reloads by itself when the day changes. */
@Composable
fun DailyMenuScreen(
    state: AkdenizDiningMenuState,
    initialMeal: DailyMeal,
    onRefreshIfDayChanged: () -> Unit,
    onRate: (DailyMeal, MealVote) -> Unit,
    onDismissRatingError: () -> Unit,
    onRetryRatings: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var now by remember { mutableStateOf(Clock.System.now().toLocalDateTime(IstanbulZone)) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = Clock.System.now().toLocalDateTime(IstanbulZone)
        }
    }
    val hour = now.hour
    val uriHandler = LocalUriHandler.current
    val meals = state.meals()
    val current = when {
        hour < 10 -> DailyMeal.KYK_BREAKFAST
        hour < 15 -> DailyMeal.CAFETERIA
        else -> DailyMeal.KYK_DINNER
    }
    // The date header is item 0 and meal N is item N + 1; breakfast keeps the date in view.
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = if (initialMeal == DailyMeal.KYK_BREAKFAST) 0 else initialMeal.ordinal + 1
    )
    com.good4.review.ReviewFeaturePrompt(
        feature = com.good4.review.ReviewFeature.DINING_MENU,
        contentReady = !state.isLoading && (state.cafeteriaToday != null || state.kykDay != null),
        isScrolling = listState.isScrollInProgress
    )
    LifecycleResumeEffect(Unit) {
        onRefreshIfDayChanged()
        onPauseOrDispose { }
    }
    LaunchedEffect(state.loadedDate) {
        // Wake up just after midnight while the page stays open.
        val now = Clock.System.now().toLocalDateTime(IstanbulZone)
        val secondsLeft = (24 * 3600) - (now.hour * 3600 + now.minute * 60 + now.second) + 5
        delay(secondsLeft * 1000L)
        onRefreshIfDayChanged()
    }

    if (GatePalette.isDark) DarkPageSystemBars()
    ProvideGateType {
        Box(modifier.fillMaxSize().background(GatePalette.background)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().statusBarsPadding().padding(top = 56.dp),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                item { DayHeader(state.loadedDate) }
                state.ratingError?.let { message ->
                    item(key = "rating-error") {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(GatePalette.error.copy(alpha = 0.1f)).padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(message.asString(), color = GatePalette.textPrimary, style = GateType.meta, modifier = Modifier.weight(1f))
                            Text(
                                if (state.ratingLoadFailed) stringResource(Res.string.campus_closet_retry) else stringResource(Res.string.daily_menu_dismiss),
                                color = GatePalette.textPrimary, style = GateType.label,
                                modifier = Modifier.padding(start = 10.dp).clip(CircleShape).background(GatePalette.glassStrong)
                                    .clickable(onClick = if (state.ratingLoadFailed) onRetryRatings else onDismissRatingError).padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
                meals.forEach { content ->
                    item(key = content.meal.name) {
                        MealSection(
                            content = content,
                            isNow = content.meal == current && content.items.isNotEmpty(),
                            isLoading = state.isLoading,
                            rating = state.ratings[content.meal],
                            ratingOpen = !state.isLoading && state.loadedDate == now.date.toString() && content.isToday && content.meal.ratingOpensAt(hour),
                            ratingInFlight = content.meal in state.ratingInFlight,
                            onRate = { vote -> onRate(content.meal, vote) },
                            onBalanceClick = if (content.meal == DailyMeal.CAFETERIA) {
                                { uriHandler.openUri(AKDENIZ_BALANCE_URL) }
                            } else null
                        )
                    }
                }
            }
            Box(Modifier.fillMaxWidth().background(GatePalette.background).statusBarsPadding().height(56.dp).padding(horizontal = 20.dp)) {
                GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.back), onBackClick, Modifier.align(Alignment.CenterStart), size = 40.dp)
                Text(stringResource(Res.string.product_list_section_today_menu), color = GatePalette.textPrimary, style = GateType.headline, modifier = Modifier.align(Alignment.Center))
            }
        }
    }
}

/** Each meal keeps one accent everywhere it appears, like the closet categories. */
private val DailyMeal.accent: Color
    get() = when (this) {
        DailyMeal.KYK_BREAKFAST -> ClosetAccessoriesAccent
        DailyMeal.CAFETERIA -> PrimaryGreen
        DailyMeal.KYK_DINNER -> ClosetBooksAccent
    }

/** Today as a plain page title: the weekday big, the date and "kampüste bugün" under it. */
@Composable
private fun DayHeader(date: String) {
    val parsed = runCatching { LocalDate.parse(date) }.getOrNull()
    Column(Modifier.padding(top = 8.dp)) {
        Text(parsed?.let { TurkishDays[it.dayOfWeek.ordinal] }.orEmpty(), color = GatePalette.textPrimary, style = GateType.display.copy(fontSize = 30.sp, lineHeight = 35.sp))
        Text(
            listOfNotNull(parsed?.let { "${it.dayOfMonth} ${TurkishMonths[it.monthNumber - 1]}" }, stringResource(Res.string.daily_menu_campus_today)).joinToString(" · "),
            color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** A heading with the meal's icon and place, then one grouped list: dishes, calories, rating, balance. */
@Composable
private fun MealSection(
    content: MealContent,
    isNow: Boolean,
    isLoading: Boolean,
    rating: MealRating?,
    ratingOpen: Boolean,
    ratingInFlight: Boolean,
    onRate: (MealVote) -> Unit,
    onBalanceClick: (() -> Unit)?
) {
    val accent = if (content.items.isEmpty()) GatePalette.textSecondary else content.meal.accent
    Column {
        Row(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(accent.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Icon(content.icon, null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(content.title, color = GatePalette.textPrimary, style = GateType.title.copy(fontSize = 18.sp))
                Text(content.place, color = GatePalette.textSecondary, style = GateType.caption.copy(fontWeight = FontWeight.Normal))
            }
            if (isNow) Row(
                Modifier.clip(CircleShape).background(GatePalette.success.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(GatePalette.success))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(Res.string.daily_menu_now), color = GatePalette.success, style = GateType.caption)
            }
        }
        SettingsGroup(if (isNow) Modifier.border(1.dp, GatePalette.success.copy(alpha = 0.6f), RoundedCornerShape(20.dp)) else Modifier) {
            when {
                content.items.isNotEmpty() -> {
                    content.items.forEachIndexed { index, item ->
                        if (index > 0) SettingsHairline(inset = 34.dp)
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(accent))
                            Spacer(Modifier.width(12.dp))
                            Text(item, color = GatePalette.textPrimary, style = GateType.body.copy(fontWeight = FontWeight.Normal, fontSize = 15.sp))
                        }
                    }
                    content.calories?.let {
                        SettingsHairline()
                        Text(
                            stringResource(Res.string.daily_menu_calories, it), color = GatePalette.textSecondary, style = GateType.caption,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                    if (content.isToday) {
                        SettingsHairline()
                        MealRatingRow(rating, ratingOpen, ratingInFlight, onRate)
                    }
                }
                isLoading -> LoadingLine()
                else -> Text(content.emptyText, color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(16.dp))
            }
            if (onBalanceClick != null) {
                SettingsHairline()
                SettingsLinkRow(
                    stringResource(Res.string.daily_menu_balance), onBalanceClick, Icons.Outlined.AccountBalanceWallet, chevron = false,
                    trailing = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = GatePalette.textSecondary, modifier = Modifier.size(16.dp)) },
                )
            }
        }
    }
}

/** "Nasıldı? 😋 😐 😕" — one tap, changeable the same day; results appear after voting. */
@Composable
private fun MealRatingRow(rating: MealRating?, open: Boolean, inFlight: Boolean, onRate: (MealVote) -> Unit) {
    val myVote = rating?.myVote
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (open) stringResource(Res.string.meal_rating_question) else stringResource(Res.string.meal_rating_opens_later),
                color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.weight(1f)
            )
            if (open) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MealVote.entries.forEach { vote ->
                    val selected = vote == myVote
                    val label = vote.label
                    Box(
                        Modifier.size(42.dp).clip(CircleShape)
                            .background(if (selected) GatePalette.success.copy(alpha = 0.16f) else GatePalette.glassStrong)
                            .then(if (selected) Modifier.border(1.5.dp, GatePalette.success, CircleShape) else Modifier)
                            .clickable(enabled = !inFlight) { onRate(vote) }
                            .semantics { contentDescription = label },
                        contentAlignment = Alignment.Center,
                    ) { Text(vote.emoji, fontSize = if (selected) 22.sp else 20.sp) }
                }
            }
        }
        if (myVote != null && !inFlight) {
            val percentages = rating.percentages()
            Text(
                if (percentages == null) stringResource(Res.string.meal_rating_thanks, MEAL_RATING_MIN_VOTES, rating.total)
                else MealVote.entries.joinToString("  ·  ") { "${it.emoji} %${percentages.getValue(it)}" } + stringResource(Res.string.meal_rating_vote_count, rating.total),
                color = GatePalette.textSecondary, style = GateType.caption.copy(fontWeight = FontWeight.Normal), modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

private val MealVote.label: String
    @Composable get() = when (this) {
        MealVote.GOOD -> stringResource(Res.string.meal_rating_good)
        MealVote.OKAY -> stringResource(Res.string.meal_rating_okay)
        MealVote.BAD -> stringResource(Res.string.meal_rating_bad)
    }

private val TurkishMonths = listOf(
    "Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran",
    "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık"
)
private val TurkishDays = listOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar")

private fun String.toTurkishLongDate(): String = runCatching {
    val date = LocalDate.parse(this)
    "${date.dayOfMonth} ${TurkishMonths[date.monthNumber - 1]}, ${TurkishDays[date.dayOfWeek.ordinal]}"
}.getOrDefault("")


@Preview
@Composable
private fun DailyMenuScreenPreview() {
    DailyMenuScreen(
        state = AkdenizDiningMenuState(loadedDate = todayInIstanbul(), isLoading = false),
        initialMeal = DailyMeal.KYK_BREAKFAST,
        onRefreshIfDayChanged = {},
        onRate = { _, _ -> },
        onDismissRatingError = {},
        onRetryRatings = {},
        onBackClick = {}
    )
}
