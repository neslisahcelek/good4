package com.good4.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.EventNote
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.good4.community.DarkPageSystemBars
import com.good4.community.ErrorLine
import com.good4.community.FilterPill
import com.good4.community.GateType
import com.good4.community.GlassCircle
import com.good4.community.LoadingLine
import com.good4.community.ProvideGateType
import com.good4.core.presentation.GatePalette
import com.good4.core.presentation.components.SettingsGroup
import com.good4.core.presentation.components.SettingsHairline
import good4.composeapp.generated.resources.*
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

private val monthNames = listOf("Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık")
private val dayNames = listOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar")
private const val ALL_FACULTIES = "Tümü"
private const val GENERAL = "Genel"

@Composable
fun AcademicCalendarScreen(
    onBack: () -> Unit,
    viewModel: AcademicCalendarViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    AcademicCalendarPage(state, today = remember { Clock.System.todayIn(TimeZone.currentSystemDefault()) }, onRetry = viewModel::refresh, onBack = onBack)
}

/**
 * The academic calendar in the event pages' language: a month grid with a dot on days that have
 * entries, and under it the whole month as one list, so nothing needs a tap to be found. Tapping a
 * day narrows the list to that day; tapping it again shows the month. Pure UI.
 */
@Composable
internal fun AcademicCalendarPage(state: AcademicCalendarState, today: LocalDate, onRetry: () -> Unit, onBack: () -> Unit) {
    var month by rememberSaveable { mutableStateOf(LocalDate(today.year, today.monthNumber, 1).toString()) }
    var selectedDate by rememberSaveable { mutableStateOf<String?>(null) }
    var faculty by rememberSaveable { mutableStateOf(ALL_FACULTIES) }
    val first = LocalDate.parse(month)
    val faculties = remember(state.events) {
        val available = state.events.map { it.faculty }.distinct()
        listOf(ALL_FACULTIES) + listOf(GENERAL).filter { it in available } + available.filter { it != GENERAL }.sorted()
    }
    val visible = remember(state.events, faculty) {
        if (faculty == ALL_FACULTIES) state.events else state.events.filter { it.faculty == GENERAL || it.faculty == faculty }
    }
    val monthStart = first.toString()
    val monthEnd = LocalDate(first.year, first.monthNumber, daysInMonth(first.year, first.monthNumber)).toString()
    val listed = selectedDate?.let { day -> visible.filter { day in it.startDate..it.endDate } }
        ?: visible.filter { it.startDate <= monthEnd && it.endDate >= monthStart }
    val year = state.events.firstOrNull()?.academicYear?.replace('-', '–') ?: "${if (today.monthNumber >= 9) today.year else today.year - 1}–${if (today.monthNumber >= 9) today.year + 1 else today.year}"

    if (GatePalette.isDark) DarkPageSystemBars()
    ProvideGateType {
        Box(Modifier.fillMaxSize().background(GatePalette.background)) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .statusBarsPadding().padding(top = 56.dp, bottom = 32.dp),
            ) {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Text(year, color = GatePalette.textPrimary, style = GateType.display.copy(fontSize = 30.sp, lineHeight = 35.sp), modifier = Modifier.padding(top = 8.dp))
                    Text(stringResource(Res.string.academic_calendar_subtitle), color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 4.dp))
                }
                if (faculties.size > 1) Row(
                    Modifier.padding(top = 16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    faculties.forEach { item ->
                        FilterPill(if (item == ALL_FACULTIES) stringResource(Res.string.schedule_all_sections) else item, faculty == item) { faculty = item; selectedDate = null }
                    }
                }
                Column(Modifier.padding(horizontal = 20.dp)) {
                    MonthGrid(
                        first, today, selectedDate, visible,
                        onMonth = { months -> month = first.plus(DatePeriod(months = months)).toString(); selectedDate = null },
                        onDay = { day -> selectedDate = if (selectedDate == day) null else day },
                    )
                    Row(Modifier.padding(top = 24.dp, bottom = 10.dp, start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            selectedDate?.let(::longDate) ?: stringResource(Res.string.academic_calendar_in_month, monthNames[first.monthNumber - 1]),
                            color = GatePalette.textPrimary, style = GateType.title, modifier = Modifier.weight(1f),
                        )
                        if (selectedDate != null) Text(
                            stringResource(Res.string.academic_calendar_whole_month), color = GatePalette.textPrimary, style = GateType.label,
                            modifier = Modifier.clip(CircleShape).background(GatePalette.glassStrong).clickable { selectedDate = null }.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                    when {
                        state.loading -> LoadingLine()
                        state.failed -> ErrorLine(stringResource(Res.string.academic_calendar_failed), onRetry)
                        listed.isEmpty() -> Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(GatePalette.glass).padding(vertical = 28.dp, horizontal = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(Icons.Outlined.EventNote, null, tint = GatePalette.textSecondary, modifier = Modifier.size(26.dp))
                            Text(
                                stringResource(if (selectedDate != null) Res.string.academic_calendar_empty_day else Res.string.academic_calendar_empty_month),
                                color = GatePalette.textSecondary, style = GateType.meta, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                        else -> SettingsGroup {
                            listed.forEachIndexed { index, item ->
                                EventRow(item, today.toString())
                                if (index < listed.lastIndex) SettingsHairline(inset = 76.dp)
                            }
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().background(GatePalette.background).statusBarsPadding().height(56.dp).padding(horizontal = 20.dp)) {
                GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.back), onBack, Modifier.align(Alignment.CenterStart), size = 40.dp)
                Text(stringResource(Res.string.academic_calendar_title), color = GatePalette.textPrimary, style = GateType.headline, modifier = Modifier.align(Alignment.Center))
            }
        }
    }
}

@Composable
private fun MonthGrid(
    first: LocalDate,
    today: LocalDate,
    selectedDate: String?,
    events: List<AcademicCalendarEvent>,
    onMonth: (Int) -> Unit,
    onDay: (String) -> Unit,
) {
    SettingsGroup(Modifier.padding(top = 16.dp)) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${monthNames[first.monthNumber - 1]} ${first.year}", color = GatePalette.textPrimary, style = GateType.body.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
                GlassCircle(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(Res.string.academic_calendar_prev_month), { onMonth(-1) }, size = 34.dp)
                Spacer(Modifier.width(6.dp))
                GlassCircle(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(Res.string.academic_calendar_next_month), { onMonth(1) }, size = 34.dp)
            }
            Row(Modifier.fillMaxWidth()) {
                listOf(
                    Res.string.calendar_mon, Res.string.calendar_tue, Res.string.calendar_wed, Res.string.calendar_thu,
                    Res.string.calendar_fri, Res.string.calendar_sat, Res.string.calendar_sun,
                ).forEach {
                    Text(stringResource(it), color = GatePalette.textSecondary, style = GateType.caption, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).padding(vertical = 4.dp))
                }
            }
            val leading = first.dayOfWeek.ordinal
            val days = daysInMonth(first.year, first.monthNumber)
            val rows = (leading + days + 6) / 7
            repeat(rows) { row ->
                Row(Modifier.fillMaxWidth()) {
                    repeat(7) { column ->
                        val day = row * 7 + column - leading + 1
                        if (day !in 1..days) Spacer(Modifier.weight(1f).height(46.dp)) else {
                            val date = LocalDate(first.year, first.monthNumber, day).toString()
                            val selected = date == selectedDate
                            val isToday = date == today.toString()
                            val hasEvents = events.any { date in it.startDate..it.endDate }
                            Column(Modifier.weight(1f).height(46.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Box(
                                    Modifier.size(34.dp).clip(CircleShape)
                                        .background(if (selected) GatePalette.textPrimary else Color.Transparent)
                                        .then(if (isToday && !selected) Modifier.border(1.dp, GatePalette.textPrimary.copy(alpha = 0.5f), CircleShape) else Modifier)
                                        .clickable { onDay(date) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        day.toString(), color = if (selected) GatePalette.background else GatePalette.textPrimary,
                                        style = GateType.body.copy(fontWeight = if (selected || isToday) FontWeight.SemiBold else FontWeight.Normal, fontSize = 15.sp),
                                    )
                                }
                                Box(Modifier.padding(top = 2.dp).size(4.dp).clip(CircleShape).background(if (hasEvents) GatePalette.success else Color.Transparent))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A date tile, then the entry: title, who it is for and the range when it spans days. Past entries fade. */
@Composable
private fun EventRow(item: AcademicCalendarEvent, today: String) {
    val start = runCatching { LocalDate.parse(item.startDate) }.getOrNull()
    val past = item.endDate < today
    val ongoing = today in item.startDate..item.endDate
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.Top) {
        Column(
            Modifier.size(width = 46.dp, height = 50.dp).clip(RoundedCornerShape(12.dp))
                .background(if (ongoing) GatePalette.success.copy(alpha = 0.14f) else GatePalette.glassStrong),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Text(start?.dayOfMonth?.toString() ?: "–", color = if (ongoing) GatePalette.success else GatePalette.textPrimary, style = GateType.figure(18.sp))
            Text(start?.let { monthNames[it.monthNumber - 1].take(3) }.orEmpty(), color = GatePalette.textSecondary, style = GateType.caption.copy(fontSize = 11.sp))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f).then(if (past) Modifier.padding(0.dp) else Modifier)) {
            Text(
                item.title, color = if (past) GatePalette.textSecondary else GatePalette.textPrimary, style = GateType.body,
                maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(item.faculty, if (item.startDate != item.endDate) "${shortDate(item.startDate)} – ${shortDate(item.endDate)}" else null).joinToString(" · ")
            Text(meta, color = GatePalette.textSecondary, style = GateType.caption.copy(fontWeight = FontWeight.Normal), modifier = Modifier.padding(top = 3.dp))
            if (item.description.isNotBlank()) Text(
                item.description, color = GatePalette.textSecondary, style = GateType.meta.copy(fontSize = 13.sp, lineHeight = 18.sp), modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

private fun daysInMonth(year: Int, month: Int): Int = when (month) { 2 -> if (year % 400 == 0 || (year % 4 == 0 && year % 100 != 0)) 29 else 28; 4, 6, 9, 11 -> 30; else -> 31 }
private fun shortDate(value: String): String = runCatching { val date = LocalDate.parse(value); "${date.dayOfMonth} ${monthNames[date.monthNumber - 1]}" }.getOrDefault(value)
private fun longDate(value: String): String = runCatching { val date = LocalDate.parse(value); "${date.dayOfMonth} ${monthNames[date.monthNumber - 1]}, ${dayNames[date.dayOfWeek.ordinal]}" }.getOrDefault(value)
