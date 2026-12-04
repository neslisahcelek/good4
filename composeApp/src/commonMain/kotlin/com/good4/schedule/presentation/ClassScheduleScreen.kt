package com.good4.schedule.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.good4.community.DarkPageSystemBars
import com.good4.community.FilterPill
import com.good4.community.GateType
import com.good4.community.GlassCircle
import com.good4.community.LoadingLine
import com.good4.community.ProvideGateType
import com.good4.core.presentation.GatePalette
import com.good4.core.presentation.components.SettingsGroup
import com.good4.core.presentation.components.SettingsHairline
import com.good4.core.presentation.components.SettingsLinkRow
import com.good4.core.presentation.components.SettingsPrimaryButton
import com.good4.schedule.domain.ClassSchedule
import com.good4.schedule.domain.ScheduleDay
import com.good4.schedule.domain.ScheduleEntry
import good4.composeapp.generated.resources.*
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

private const val ALL_SECTIONS = "Tümü"

@Composable
fun ClassScheduleScreen(
    onBackClick: () -> Unit,
    onSelectAcademicProfile: () -> Unit,
    viewModel: ClassScheduleViewModel = koinViewModel(),
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val today = rememberSaveable { Clock.System.todayIn(TimeZone.currentSystemDefault()).toString() }
    var selectedDateValue by rememberSaveable { mutableStateOf(today) }
    val uriHandler = LocalUriHandler.current
    val listState = rememberLazyListState()
    val schedule = state.schedule
    com.good4.review.ReviewFeaturePrompt(
        feature = com.good4.review.ReviewFeature.CLASS_SCHEDULE,
        contentReady = !state.isLoading && state.errorMessage == null && !schedule?.entries.isNullOrEmpty(),
        isScrolling = listState.isScrollInProgress,
        canPrompt = !state.isAcademicSelectionSheetVisible
    )
    var selectedSection by rememberSaveable { mutableStateOf(ALL_SECTIONS) }
    var awaitingProfileUpdate by rememberSaveable { mutableStateOf(false) }
    val openAcademicProfile = {
        viewModel.dismissAcademicSelectionSheet()
        awaitingProfileUpdate = true
        onSelectAcademicProfile()
    }

    // Reloads only after the student visited the academic selection; returning from the source PDF,
    // the app switcher or the lock screen keeps the schedule without another Firestore read.
    LifecycleResumeEffect(Unit) {
        if (awaitingProfileUpdate) {
            awaitingProfileUpdate = false
            viewModel.refresh()
        }
        onPauseOrDispose { }
    }

    if (state.isAcademicSelectionSheetVisible) {
        AcademicSelectionBottomSheet(
            missingFields = state.missingAcademicFields,
            onOpenSettings = openAcademicProfile,
            onDismiss = viewModel::dismissAcademicSelectionSheet
        )
    }

    ClassSchedulePage(
        schedule = schedule,
        isLoading = state.isLoading,
        today = LocalDate.parse(today),
        selectedDate = LocalDate.parse(selectedDateValue),
        onSelectDate = { selectedDateValue = it.toString() },
        selectedSection = selectedSection,
        onSelectSection = { selectedSection = it },
        showProfileHint = !state.isLoading && !state.isProfileSelectionComplete && !state.isAcademicProfileMissing,
        showProfileButton = !state.isLoading && state.isAcademicProfileMissing,
        onOpenProfile = openAcademicProfile,
        onSelectProfile = viewModel::showAcademicSelectionSheet,
        onOpenSource = { schedule?.let { uriHandler.openUri(it.sourceUrl) } },
        onBack = onBackClick,
        listState = listState,
        modifier = modifier,
    )
}

/**
 * The week's classes in the event pages' language: who the schedule is for as a plain title, a week
 * strip with a dot on days that have classes, then the chosen day as one timeline with the class that
 * is on right now marked. Pure UI.
 */
@Composable
internal fun ClassSchedulePage(
    schedule: ClassSchedule?,
    isLoading: Boolean,
    today: LocalDate,
    selectedDate: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
    selectedSection: String,
    onSelectSection: (String) -> Unit,
    showProfileHint: Boolean,
    showProfileButton: Boolean,
    onOpenProfile: () -> Unit,
    onSelectProfile: () -> Unit,
    onOpenSource: () -> Unit,
    onBack: () -> Unit,
    listState: LazyListState = rememberLazyListState(),
    modifier: Modifier = Modifier,
) {
    val sections = schedule?.entries.orEmpty().mapNotNull { it.section }.distinct()
    val inSection = { entry: ScheduleEntry -> selectedSection == ALL_SECTIONS || entry.section == null || entry.section == selectedSection }
    val classDays = schedule?.entries.orEmpty().filter(inSection).map { it.day }.toSet()
    val entries = selectedDate.toScheduleDay()?.let { day ->
        schedule?.entries.orEmpty().filter { it.day == day && inSection(it) }.sortedBy { it.startTime }
    }.orEmpty()
    val nowTime = remember(selectedDate) {
        Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).time.toString().take(5)
    }
    val isToday = selectedDate == today
    val nowIndex = if (isToday) entries.indexOfFirst { nowTime >= it.startTime && nowTime < it.endTime } else -1
    val nextIndex = if (isToday && nowIndex < 0) entries.indexOfFirst { it.startTime > nowTime } else -1

    if (GatePalette.isDark) DarkPageSystemBars()
    ProvideGateType {
        Box(modifier.fillMaxSize().background(GatePalette.background)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().statusBarsPadding().padding(top = 56.dp),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
            ) {
                item(key = "header") {
                    if (schedule != null) {
                        Text(schedule.department, color = GatePalette.textPrimary, style = GateType.display.copy(fontSize = 28.sp, lineHeight = 33.sp))
                        Text(
                            "${schedule.classYear} · ${schedule.academicYear} ${schedule.term}", color = GatePalette.textSecondary, style = GateType.meta,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        Text(schedule.faculty, color = GatePalette.textSecondary, style = GateType.caption.copy(fontWeight = FontWeight.Normal), modifier = Modifier.padding(top = 2.dp))
                    } else if (!isLoading) {
                        Text(stringResource(Res.string.schedule_title), color = GatePalette.textPrimary, style = GateType.display.copy(fontSize = 28.sp, lineHeight = 33.sp))
                    }
                }
                val warning = schedule?.sourceWarning
                    ?: schedule?.takeIf { !isLoading && it.entries.isEmpty() }?.let { "__empty__" }
                if (warning != null) item(key = "warning") {
                    Note(if (warning == "__empty__") stringResource(Res.string.schedule_empty_year, schedule?.classYear.orEmpty()) else warning, GatePalette.warning)
                }
                if (showProfileHint) item(key = "profile-hint") {
                    Column(
                        Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(GatePalette.warning.copy(alpha = 0.12f))
                            .clickable(onClick = onOpenProfile).padding(14.dp),
                    ) {
                        Text(stringResource(Res.string.schedule_unavailable_fallback), color = GatePalette.textPrimary, style = GateType.meta)
                        Text(stringResource(Res.string.schedule_select_profile), color = GatePalette.textPrimary, style = GateType.label, modifier = Modifier.padding(top = 6.dp))
                    }
                }
                item(key = "week") { WeekStrip(selectedDate, today, classDays, onSelectDate) }
                if (sections.isNotEmpty()) item(key = "sections") {
                    Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (listOf(ALL_SECTIONS) + sections).forEach { section ->
                            FilterPill(if (section == ALL_SECTIONS) stringResource(Res.string.schedule_all_sections) else section, section == selectedSection) { onSelectSection(section) }
                        }
                    }
                }
                item(key = "day") {
                    Row(Modifier.padding(top = 24.dp, bottom = 10.dp, start = 4.dp, end = 4.dp), verticalAlignment = Alignment.Bottom) {
                        Text(
                            "${selectedDate.dayOfWeek.turkishLabel()}, ${selectedDate.formatForSchedule()}", color = GatePalette.textPrimary,
                            style = GateType.title, modifier = Modifier.weight(1f),
                        )
                        if (!isLoading && entries.isNotEmpty()) Text(
                            stringResource(Res.string.schedule_lesson_count, entries.size), color = GatePalette.textSecondary, style = GateType.meta,
                        )
                    }
                }
                when {
                    isLoading -> item(key = "loading") { LoadingLine() }
                    entries.isEmpty() -> item(key = "empty") {
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(GatePalette.glass).padding(vertical = 28.dp, horizontal = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(if (selectedDate.toScheduleDay() == null) Icons.Outlined.WbSunny else Icons.Outlined.School, null, tint = GatePalette.textSecondary, modifier = Modifier.size(26.dp))
                            Text(
                                stringResource(if (selectedDate.toScheduleDay() == null) Res.string.schedule_weekend else Res.string.schedule_empty_day),
                                color = GatePalette.textSecondary, style = GateType.meta, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                    else -> item(key = "entries") {
                        SettingsGroup {
                            entries.forEachIndexed { index, entry ->
                                EntryRow(entry, now = index == nowIndex, next = index == nextIndex)
                                if (index < entries.lastIndex) SettingsHairline(inset = 92.dp)
                            }
                        }
                    }
                }
                if (schedule != null) item(key = "source") {
                    SettingsGroup(Modifier.padding(top = 20.dp)) {
                        SettingsLinkRow(
                            stringResource(Res.string.schedule_open_source), onOpenSource, Icons.Outlined.School, chevron = false,
                            trailing = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = GatePalette.textSecondary, modifier = Modifier.size(18.dp)) },
                        )
                    }
                }
                if (showProfileButton) item(key = "select-profile") {
                    SettingsPrimaryButton(stringResource(Res.string.schedule_select_action), enabled = true, busy = false, onClick = onSelectProfile, modifier = Modifier.padding(top = 16.dp))
                }
            }
            Box(Modifier.fillMaxWidth().background(GatePalette.background).statusBarsPadding().height(56.dp).padding(horizontal = 20.dp)) {
                GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.back), onBack, Modifier.align(Alignment.CenterStart), size = 40.dp)
                Text(stringResource(Res.string.schedule_title), color = GatePalette.textPrimary, style = GateType.headline, modifier = Modifier.align(Alignment.Center))
            }
        }
    }
}

@Composable
private fun Note(text: String, tint: Color) {
    Text(
        text, color = GatePalette.textPrimary, style = GateType.meta,
        modifier = Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(tint.copy(alpha = 0.12f)).padding(14.dp),
    )
}

/** Monday–Friday of the chosen week; ink for the chosen day, a ring for today, a dot where there are classes. */
@Composable
private fun WeekStrip(selectedDate: LocalDate, today: LocalDate, classDays: Set<ScheduleDay>, onSelectDate: (LocalDate) -> Unit) {
    val weekStart = selectedDate.startOfWeek()
    val weekEnd = weekStart.plus(DatePeriod(days = 4))
    Column(Modifier.padding(top = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${weekStart.formatForSchedule()} – ${weekEnd.formatForSchedule()}", color = GatePalette.textPrimary,
                style = GateType.body.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            if (today.startOfWeek() != weekStart) Text(
                stringResource(Res.string.schedule_today), color = GatePalette.textPrimary, style = GateType.label,
                modifier = Modifier.padding(end = 8.dp).clip(CircleShape).background(GatePalette.glassStrong).clickable { onSelectDate(today) }.padding(horizontal = 12.dp, vertical = 7.dp),
            )
            GlassCircle(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(Res.string.schedule_prev_week), { onSelectDate(selectedDate.plus(DatePeriod(days = -7))) }, size = 34.dp)
            Spacer(Modifier.width(6.dp))
            GlassCircle(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(Res.string.schedule_next_week), { onSelectDate(selectedDate.plus(DatePeriod(days = 7))) }, size = 34.dp)
        }
        Row(Modifier.padding(top = 12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(5) { offset ->
                val date = weekStart.plus(DatePeriod(days = offset))
                val selected = date == selectedDate
                val shape = RoundedCornerShape(16.dp)
                Column(
                    Modifier.weight(1f).clip(shape).background(if (selected) GatePalette.textPrimary else GatePalette.glass)
                        .then(if (date == today && !selected) Modifier.border(1.dp, GatePalette.textPrimary.copy(alpha = 0.5f), shape) else Modifier)
                        .clickable { onSelectDate(date) }.padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(date.dayOfWeek.shortLabel(), color = if (selected) GatePalette.background.copy(alpha = 0.75f) else GatePalette.textSecondary, style = GateType.caption)
                    Text(date.dayOfMonth.toString(), color = if (selected) GatePalette.background else GatePalette.textPrimary, style = GateType.figure(19.sp), modifier = Modifier.padding(top = 2.dp))
                    Box(
                        Modifier.padding(top = 5.dp).size(5.dp).clip(CircleShape)
                            .background(if (date.toScheduleDay() in classDays) (if (selected) GatePalette.background else GatePalette.success) else Color.Transparent),
                    )
                }
            }
        }
    }
}

/** Time on the left, the class on the right; the class on now gets a green bar and a "Şimdi" pill. */
@Composable
private fun EntryRow(entry: ScheduleEntry, now: Boolean, next: Boolean) {
    val periods = entry.periods()
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(if (now) GatePalette.success.copy(alpha = 0.08f) else Color.Transparent)) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(if (now) GatePalette.success else Color.Transparent))
        Column(Modifier.width(72.dp).padding(start = 13.dp, top = 14.dp, bottom = 14.dp)) {
            Text(entry.startTime, color = GatePalette.textPrimary, style = GateType.figure(16.sp))
            Text(entry.endTime, color = GatePalette.textSecondary, style = GateType.caption.copy(fontWeight = FontWeight.Normal))
            if (periods != null && periods.size > 1) Text(
                stringResource(Res.string.schedule_period_count, periods.size), color = GatePalette.textSecondary,
                style = GateType.caption.copy(fontWeight = FontWeight.Normal, fontSize = 11.sp), modifier = Modifier.padding(top = 4.dp),
            )
        }
        Column(Modifier.weight(1f).padding(start = 4.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    listOfNotNull(entry.courseCode.takeIf { it.isNotBlank() }, entry.courseType.takeIf { it.isNotBlank() }, entry.section).joinToString(" · "),
                    color = GatePalette.textSecondary, style = GateType.caption, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                if (now || next) Text(
                    stringResource(if (now) Res.string.schedule_now else Res.string.schedule_next),
                    color = if (now) Color.White else GatePalette.textPrimary, style = GateType.caption,
                    modifier = Modifier.padding(start = 8.dp).clip(CircleShape).background(if (now) GatePalette.success else GatePalette.glassStrong)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            Text(entry.courseName, color = GatePalette.textPrimary, style = GateType.body, modifier = Modifier.padding(top = 3.dp))
            val place = listOfNotNull(entry.classroom.takeIf { it.isNotBlank() }, entry.instructor.takeIf { it.isNotBlank() }).joinToString(" · ")
            if (place.isNotBlank()) Text(place, color = GatePalette.textSecondary, style = GateType.meta.copy(fontSize = 13.sp), modifier = Modifier.padding(top = 4.dp))
            entry.note?.let { Text(it, color = GatePalette.warning, style = GateType.caption, modifier = Modifier.padding(top = 4.dp)) }
        }
    }
}

private data class StandardPeriod(
    val number: Int,
    val start: String,
    val end: String
)

private val engineeringPeriods = listOf(
    StandardPeriod(1, "08:30", "09:20"),
    StandardPeriod(2, "09:30", "10:20"),
    StandardPeriod(3, "10:30", "11:20"),
    StandardPeriod(4, "11:30", "12:20"),
    // Mimarlık ve İç Mimarlık çizelgelerinde 12:30–13:20 satırı da kullanılıyor.
    StandardPeriod(5, "12:30", "13:20"),
    StandardPeriod(6, "13:30", "14:20"),
    StandardPeriod(7, "14:30", "15:20"),
    StandardPeriod(8, "15:30", "16:20"),
    StandardPeriod(9, "16:30", "17:20"),
    StandardPeriod(10, "17:30", "18:20"),
    StandardPeriod(11, "18:30", "19:20")
)

private val architecturePeriods = listOf(
    StandardPeriod(1, "08:30", "09:20"),
    StandardPeriod(2, "09:30", "10:20"),
    StandardPeriod(3, "10:30", "11:20"),
    StandardPeriod(4, "11:30", "12:20"),
    StandardPeriod(5, "12:30", "13:20"),
    StandardPeriod(6, "13:30", "14:20"),
    StandardPeriod(7, "14:30", "15:20"),
    StandardPeriod(8, "15:30", "16:20"),
    StandardPeriod(9, "16:30", "17:20"),
    StandardPeriod(10, "17:30", "18:20"),
    // Mimarlık Fakültesi çizelgesindeki son blok 18:25–19:15 olarak veriliyor.
    StandardPeriod(11, "18:25", "19:15")
)

private val interiorArchitecturePeriods = listOf(
    StandardPeriod(1, "08:30", "09:20"),
    StandardPeriod(2, "09:30", "10:20"),
    StandardPeriod(3, "10:30", "11:20"),
    StandardPeriod(4, "11:30", "12:20"),
    StandardPeriod(5, "12:30", "13:20"),
    StandardPeriod(6, "13:30", "14:20"),
    StandardPeriod(7, "14:30", "15:20"),
    StandardPeriod(8, "15:30", "16:20"),
    StandardPeriod(9, "16:30", "17:20"),
    StandardPeriod(10, "17:20", "18:30")
)

private val foodPeriods = listOf(
    StandardPeriod(1, "08:30", "09:15"),
    StandardPeriod(2, "09:30", "10:15"),
    StandardPeriod(3, "10:30", "11:15"),
    StandardPeriod(4, "11:30", "12:15"),
    StandardPeriod(5, "13:30", "14:15"),
    StandardPeriod(6, "14:30", "15:15"),
    StandardPeriod(7, "15:30", "16:15"),
    StandardPeriod(8, "16:30", "17:15")
)

private fun ScheduleEntry.periods(): List<StandardPeriod>? {
    fun findPeriods(periods: List<StandardPeriod>): List<StandardPeriod>? {
        val first = periods.indexOfFirst { it.start == startTime }
        val last = periods.indexOfLast { it.end == endTime }
        if (first < 0 || last < first) return null
        return periods.subList(first, last + 1)
    }

    return findPeriods(interiorArchitecturePeriods)
        ?: findPeriods(architecturePeriods)
        ?: findPeriods(engineeringPeriods)
        ?: findPeriods(foodPeriods)
}

private fun LocalDate.startOfWeek(): LocalDate = plus(DatePeriod(days = -dayOfWeek.ordinal))

private fun LocalDate.toScheduleDay(): ScheduleDay? = when (dayOfWeek) {
    DayOfWeek.MONDAY -> ScheduleDay.MONDAY
    DayOfWeek.TUESDAY -> ScheduleDay.TUESDAY
    DayOfWeek.WEDNESDAY -> ScheduleDay.WEDNESDAY
    DayOfWeek.THURSDAY -> ScheduleDay.THURSDAY
    DayOfWeek.FRIDAY -> ScheduleDay.FRIDAY
    else -> null
}

private fun DayOfWeek.shortLabel(): String = when (this) {
    DayOfWeek.MONDAY -> "Pzt"
    DayOfWeek.TUESDAY -> "Sal"
    DayOfWeek.WEDNESDAY -> "Çar"
    DayOfWeek.THURSDAY -> "Per"
    DayOfWeek.FRIDAY -> "Cum"
    DayOfWeek.SATURDAY -> "Cmt"
    DayOfWeek.SUNDAY -> "Paz"
}

private fun DayOfWeek.turkishLabel(): String = when (this) {
    DayOfWeek.MONDAY -> "Pazartesi"
    DayOfWeek.TUESDAY -> "Salı"
    DayOfWeek.WEDNESDAY -> "Çarşamba"
    DayOfWeek.THURSDAY -> "Perşembe"
    DayOfWeek.FRIDAY -> "Cuma"
    DayOfWeek.SATURDAY -> "Cumartesi"
    DayOfWeek.SUNDAY -> "Pazar"
}

private fun LocalDate.formatForSchedule(): String =
    "$dayOfMonth ${scheduleMonthNames[monthNumber - 1]}"

private val scheduleMonthNames = listOf(
    "Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran",
    "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık"
)

