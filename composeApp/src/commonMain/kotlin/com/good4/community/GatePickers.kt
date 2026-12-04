package com.good4.community

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.good4.core.presentation.GatePalette
import good4.composeapp.generated.resources.*
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.stringResource

/** Bottom panel shared by the editor's pickers: dimmed page, rounded sheet, title row. */
@Composable
private fun PickerFrame(visible: Boolean, title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ProvideGateType {
        Box(Modifier.fillMaxSize()) {
            AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)).clickable(remember { MutableInteractionSource() }, null, onClick = onDismiss))
            }
            AnimatedVisibility(
                visible, modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
            ) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(GatePalette.toast)
                        .clickable(remember { MutableInteractionSource() }, null) {}
                        .navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
                ) {
                    Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 4.dp).clip(CircleShape).background(GatePalette.stroke))
                    Text(title, color = GatePalette.textPrimary, style = GateType.headline, modifier = Modifier.padding(top = 14.dp, bottom = 12.dp))
                    content()
                }
            }
        }
    }
}

/** Month calendar; days before [minDate] are dimmed and can't be picked. */
@Composable
internal fun GateDateSheet(visible: Boolean, title: String, selected: LocalDate?, minDate: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit, maxDate: LocalDate? = null) {
    var month by remember(visible) { mutableStateOf(LocalDate((selected ?: minDate).year, (selected ?: minDate).monthNumber, 1)) }
    PickerFrame(visible, title, onDismiss) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(eventMonthTitle(month.year, month.monthNumber), color = GatePalette.textPrimary, style = GateType.body.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
            val canGoBack = month > LocalDate(minDate.year, minDate.monthNumber, 1)
            MonthArrow(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, canGoBack) { month = month.minus(1, DateTimeUnit.MONTH) }
            Spacer(Modifier.width(6.dp))
            MonthArrow(Icons.AutoMirrored.Rounded.KeyboardArrowRight, maxDate == null || month < LocalDate(maxDate.year, maxDate.monthNumber, 1)) { month = month.plus(1, DateTimeUnit.MONTH) }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf(
                Res.string.calendar_mon, Res.string.calendar_tue, Res.string.calendar_wed, Res.string.calendar_thu,
                Res.string.calendar_fri, Res.string.calendar_sat, Res.string.calendar_sun,
            ).forEach {
                Text(stringResource(it), color = GatePalette.textSecondary, style = GateType.caption, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).padding(vertical = 6.dp))
            }
        }
        val lead = month.dayOfWeek.ordinal // Monday = 0
        val days = month.plus(DatePeriod(months = 1)).minus(DatePeriod(days = 1)).dayOfMonth
        val cells = List(lead) { null } + (1..days).map { LocalDate(month.year, month.monthNumber, it) }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    Box(Modifier.weight(1f).aspectRatio(1.15f), contentAlignment = Alignment.Center) {
                        if (day != null) {
                            val enabled = day >= minDate && (maxDate == null || day <= maxDate)
                            val isSelected = day == selected
                            Box(
                                Modifier.size(40.dp).clip(CircleShape)
                                    .background(if (isSelected) GatePalette.textPrimary else Color.Transparent)
                                    .clickable(enabled = enabled) { onPick(day) }
                                    .alpha(if (enabled) 1f else 0.3f),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    day.dayOfMonth.toString(),
                                    color = if (isSelected) GatePalette.background else GatePalette.textPrimary,
                                    style = GateType.body.copy(fontWeight = if (day == minDate || isSelected) FontWeight.SemiBold else FontWeight.Normal),
                                )
                            }
                        }
                    }
                }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun MonthArrow(icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(CircleShape).background(GatePalette.glassStrong).clickable(enabled = enabled, onClick = onClick).alpha(if (enabled) 1f else 0.35f),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = GatePalette.textPrimary, modifier = Modifier.size(20.dp)) }
}

private val TimeSlots = (0 until 48).map { val h = it / 2; val m = if (it % 2 == 0) "00" else "30"; "${h.toString().padStart(2, '0')}:$m" }

/** Half-hour slots in a grid, scrolled to the current choice (or the evening). */
@Composable
internal fun GateTimeSheet(visible: Boolean, title: String, selected: String?, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val anchor = TimeSlots.indexOf(selected).takeIf { it >= 0 } ?: TimeSlots.indexOf("18:00")
    val grid = rememberLazyGridState(initialFirstVisibleItemIndex = (anchor / 4 - 1).coerceAtLeast(0) * 4)
    PickerFrame(visible, title, onDismiss) {
        LazyVerticalGrid(
            GridCells.Fixed(4), state = grid, modifier = Modifier.fillMaxWidth().height(292.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(TimeSlots, key = { it }) { slot ->
                val isSelected = slot == selected
                Box(
                    Modifier.height(44.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) GatePalette.textPrimary else GatePalette.glass)
                        .clickable { onPick(slot) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(slot, color = if (isSelected) GatePalette.background else GatePalette.textPrimary, style = GateType.figure(16.sp))
                }
            }
        }
    }
}

/** Drop-in replacement for the Material schedule dialogs: same draft rules, event-page look. */
@Composable
internal fun EventSchedulePickers(
    draft: CommunityEntryDto,
    dateTarget: ScheduleField?,
    timeTarget: ScheduleField?,
    today: LocalDate,
    onChange: (CommunityEntryDto) -> Unit,
    onCloseDate: () -> Unit,
    onCloseTime: () -> Unit,
) {
    // Keep the last target while the sheet animates out.
    var lastDate by remember { mutableStateOf(ScheduleField.START) }
    var lastTime by remember { mutableStateOf(ScheduleField.START) }
    dateTarget?.let { lastDate = it }
    timeTarget?.let { lastTime = it }
    val dateIsEnd = lastDate == ScheduleField.END
    val startDate = runCatching { LocalDate.parse(draft.date) }.getOrNull()
    GateDateSheet(
        visible = dateTarget != null,
        title = stringResource(if (dateIsEnd) Res.string.event_picker_end_date else Res.string.event_picker_start_date),
        selected = runCatching { LocalDate.parse(if (dateIsEnd) draft.endDate else draft.date) }.getOrNull(),
        minDate = if (dateIsEnd) maxOf(today, startDate ?: today) else today,
        onPick = { picked ->
            onChange(if (dateIsEnd) draft.copy(endDate = picked.toString()) else draft.withStart(picked.toString(), draft.time))
            onCloseDate()
        },
        onDismiss = onCloseDate,
    )
    val timeIsEnd = lastTime == ScheduleField.END
    GateTimeSheet(
        visible = timeTarget != null,
        title = stringResource(if (timeIsEnd) Res.string.event_picker_end_time else Res.string.event_picker_start_time),
        selected = (if (timeIsEnd) draft.endTime else draft.time).takeIf { it.isNotBlank() },
        onPick = { picked ->
            onChange(if (timeIsEnd) draft.copy(endTime = picked) else draft.withStart(draft.date, picked))
            onCloseTime()
        },
        onDismiss = onCloseTime,
    )
}
