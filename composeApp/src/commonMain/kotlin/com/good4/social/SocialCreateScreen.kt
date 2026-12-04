package com.good4.social

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.good4.campuscloset.ChoicePill
import com.good4.campuscloset.FormField
import com.good4.campuscloset.TiltedIcon
import com.good4.community.DarkPageSystemBars
import com.good4.community.GateDateSheet
import com.good4.community.GateTimeSheet
import com.good4.community.GateType
import com.good4.community.GlassCircle
import com.good4.community.ProvideGateType
import com.good4.core.presentation.GatePalette
import com.good4.core.presentation.components.SettingsGroup
import com.good4.core.presentation.components.SettingsHairline
import com.good4.core.presentation.components.SettingsSectionLabel
import good4.composeapp.generated.resources.*
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SocialCreateScreen(
    onBack: () -> Unit,
    onCreated: (String) -> Unit,
    viewModel: SocialCreateViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.createdActivityId) { state.createdActivityId?.let(onCreated) }
    val generatedTitle = generatedTitle(state.date, state.hour, state.type, state.game)
    SocialCreateContent(
        state = state,
        generatedTitle = generatedTitle,
        quickDates = remember { viewModel.quickDates() },
        onBack = { if (state.type != null) viewModel.changeType() else onBack() },
        onClose = onBack,
        onSelectKind = viewModel::selectKind,
        onSelectType = viewModel::selectType,
        onTitle = viewModel::setTitle,
        onNote = viewModel::setNote,
        onDate = viewModel::setDate,
        onTime = viewModel::setTime,
        onLevel = viewModel::setLevel,
        onGame = viewModel::setGame,
        onCapacity = viewModel::setCapacity,
        onSubmit = { viewModel.submit(generatedTitle) }
    )
}

/**
 * Opening an activity in two short steps, in the event pages' language: first what to do (one grouped
 * list per kind), then the poster with its title and the few facts it needs, each in a grouped list.
 * Date and time open the same bottom sheets as the event editor. Pure UI.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SocialCreateContent(
    state: SocialCreateState,
    generatedTitle: String,
    quickDates: List<LocalDate>,
    onBack: () -> Unit,
    onClose: () -> Unit,
    onSelectKind: (String) -> Unit,
    onSelectType: (SocialType) -> Unit,
    onTitle: (String) -> Unit,
    onNote: (String) -> Unit,
    onDate: (LocalDate) -> Unit,
    onTime: (Int, Int) -> Unit,
    onLevel: (String) -> Unit,
    onGame: (String) -> Unit,
    onCapacity: (Int) -> Unit,
    onSubmit: () -> Unit
) {
    val type = state.type
    var pickingDate by remember { mutableStateOf(false) }
    var pickingTime by remember { mutableStateOf(false) }
    if (GatePalette.isDark) DarkPageSystemBars()
    ProvideGateType {
        Box(Modifier.fillMaxSize().background(GatePalette.background)) {
            Column(Modifier.fillMaxSize().imePadding()) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                        .statusBarsPadding().padding(top = 56.dp, bottom = 28.dp).padding(horizontal = 20.dp),
                ) {
                    if (type == null) TypeList(state.kind, onSelectKind, onSelectType)
                    else Details(state, type, generatedTitle, quickDates, onBack, onTitle, onNote, onDate, onLevel, onGame, onCapacity,
                        onPickDate = { pickingDate = true }, onPickTime = { pickingTime = true })
                }
                if (type != null) SocialBottomBar {
                    state.error?.let { Text(it.asString(), color = GatePalette.error, style = GateType.caption) }
                    SocialPrimaryButton(stringResource(Res.string.social_publish), onSubmit, loading = state.submitting)
                }
            }
            Box(Modifier.fillMaxWidth().background(GatePalette.background).statusBarsPadding().height(56.dp).padding(horizontal = 20.dp)) {
                GlassCircle(
                    if (type == null) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.social_back),
                    if (type == null) onClose else onBack, Modifier.align(Alignment.CenterStart), size = 40.dp,
                )
                Text(
                    stringResource(if (type == null) Res.string.social_create else Res.string.social_details),
                    color = GatePalette.textPrimary, style = GateType.headline, modifier = Modifier.align(Alignment.Center),
                )
                Text(
                    stringResource(Res.string.social_step, if (type == null) 1 else 2), color = GatePalette.textSecondary, style = GateType.label,
                    modifier = Modifier.align(Alignment.CenterEnd).clip(CircleShape).background(GatePalette.glass).padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
            val first = quickDates.firstOrNull() ?: state.date
            GateDateSheet(
                visible = pickingDate, title = stringResource(Res.string.social_pick_date), selected = state.date,
                minDate = first, maxDate = first.plus(DatePeriod(days = SocialLimits.MAX_LEAD_DAYS)),
                onPick = { onDate(it); pickingDate = false }, onDismiss = { pickingDate = false },
            )
            GateTimeSheet(
                visible = pickingTime, title = stringResource(Res.string.social_pick_time),
                selected = "${state.hour.toString().padStart(2, '0')}:${state.minute.toString().padStart(2, '0')}",
                onPick = { slot ->
                    val (h, m) = slot.split(":").map { it.toInt() }
                    onTime(h, m); pickingTime = false
                },
                onDismiss = { pickingTime = false },
            )
        }
    }
}

@Composable
private fun TypeList(kind: String, onSelectKind: (String) -> Unit, onSelectType: (SocialType) -> Unit) {
    val types = SOCIAL_TYPES.filter { it.kind == kind }
    Text(stringResource(Res.string.social_what_to_do), color = GatePalette.textPrimary, style = GateType.display.copy(fontSize = 28.sp, lineHeight = 33.sp),
        modifier = Modifier.padding(top = 8.dp, bottom = 16.dp))
    SocialSegmented(
        listOf(stringResource(Res.string.social_kind_social), stringResource(Res.string.social_kind_sport)),
        if (kind == "social") 0 else 1, { onSelectKind(if (it == 0) "social" else "sport") },
    )
    SettingsGroup(Modifier.padding(top = 16.dp)) {
        types.forEachIndexed { index, type ->
            Row(
                Modifier.fillMaxWidth().clickable { onSelectType(type) }.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TiltedIcon(type.icon, kindAccent(type.kind), size = 38, iconSize = 20)
                Spacer(Modifier.width(14.dp))
                Text(stringResource(type.label), color = GatePalette.textPrimary, style = GateType.body, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = GatePalette.textSecondary, modifier = Modifier.size(20.dp))
            }
            if (index < types.lastIndex) SettingsHairline(inset = 66.dp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Details(
    state: SocialCreateState,
    type: String,
    generatedTitle: String,
    quickDates: List<LocalDate>,
    onChangeType: () -> Unit,
    onTitle: (String) -> Unit,
    onNote: (String) -> Unit,
    onDate: (LocalDate) -> Unit,
    onLevel: (String) -> Unit,
    onGame: (String) -> Unit,
    onCapacity: (Int) -> Unit,
    onPickDate: () -> Unit,
    onPickTime: () -> Unit,
) {
    val startsAt = state.startsAt
    // The poster as it will look in the feed, beside the type it was made from.
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        SocialActivityPoster(
            type, state.kind, Modifier.width(96.dp).height(120.dp).clip(RoundedCornerShape(14.dp)),
            dayLabel = dayLabel(localDateOf(startsAt)), timeLabel = clockLabel(startsAt), timeSize = 17.sp,
            textPadding = 8.dp, game = state.game
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(typeLabel(type), color = GatePalette.textPrimary, style = GateType.title)
            Text(
                stringResource(Res.string.social_change_type), color = GatePalette.textPrimary, style = GateType.label,
                modifier = Modifier.padding(top = 10.dp).clip(CircleShape).background(GatePalette.glassStrong)
                    .clickable(onClick = onChangeType).padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }

    val title = state.customTitle ?: generatedTitle
    SettingsGroup(Modifier.padding(top = 20.dp)) {
        FormField(
            label = stringResource(Res.string.social_activity_title), counter = "${title.length}/${SocialLimits.MAX_TITLE}",
            value = title, onValueChange = onTitle, enabled = true, placeholder = generatedTitle, error = false, singleLine = true,
        )
    }
    Hint(stringResource(Res.string.social_title_edit_hint))

    if (type == "board-games" || type == "video-games") {
        SettingsSectionLabel(stringResource(Res.string.social_which_game))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val games = if (type == "board-games") SOCIAL_BOARD_GAMES else SOCIAL_VIDEO_GAMES
            games.forEach { (id, label) ->
                ChoicePill(stringResource(label), state.game == id, enabled = true,
                    icon = if (id == "okey") Icons.Outlined.Casino else null, accent = GatePalette.success) { onGame(id) }
            }
        }
    }

    SettingsSectionLabel(stringResource(Res.string.social_when))
    SettingsGroup {
        ValueRow(Icons.Outlined.CalendarMonth, stringResource(Res.string.social_date), fullWhenLabel(startsAt).substringBefore(" · "), onPickDate)
        SettingsHairline(inset = 48.dp)
        ValueRow(Icons.Outlined.Schedule, stringResource(Res.string.social_time), clockLabel(startsAt), onPickTime)
    }
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        quickDates.take(2).forEach { date -> ChoicePill(dayLabel(date), state.date == date, enabled = true) { onDate(date) } }
    }

    if (state.isSport) {
        SettingsSectionLabel(stringResource(Res.string.social_level))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SOCIAL_LEVELS.forEach { (id, label) -> ChoicePill(stringResource(label), state.level == id, enabled = true) { onLevel(id) } }
        }
    }

    SettingsSectionLabel(stringResource(Res.string.social_capacity))
    SettingsGroup {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Group, null, tint = GatePalette.textSecondary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(stringResource(Res.string.social_looking_for, state.capacity), color = GatePalette.textPrimary, style = GateType.body, modifier = Modifier.weight(1f))
            StepButton(Icons.Rounded.Remove, enabled = state.capacity > 1) { onCapacity(state.capacity - 1) }
            Text(state.capacity.toString(), color = GatePalette.textPrimary, style = GateType.figure(18.sp), modifier = Modifier.widthIn(min = 36.dp).padding(horizontal = 6.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            StepButton(Icons.Rounded.Add, enabled = state.capacity < SocialLimits.MAX_CAPACITY) { onCapacity(state.capacity + 1) }
        }
    }

    SettingsSectionLabel(stringResource(Res.string.social_note_optional))
    SettingsGroup {
        FormField(
            label = stringResource(Res.string.social_no_phone).replaceFirstChar { it.uppercase() }, counter = "${state.note.length}/${SocialLimits.MAX_NOTE}",
            value = state.note, onValueChange = onNote, enabled = true, placeholder = stringResource(Res.string.social_note_hint),
            error = false, singleLine = false,
        )
    }
    Hint(stringResource(Res.string.social_place_in_chat))
    Hint(stringResource(Res.string.social_auto_close))
}

@Composable
private fun Hint(text: String) {
    Text(text, color = GatePalette.textSecondary, style = GateType.caption.copy(fontWeight = FontWeight.Normal, lineHeight = 17.sp),
        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp))
}

@Composable
private fun ValueRow(icon: ImageVector, label: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).semantics { contentDescription = "$label: $value" }
            .heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = GatePalette.textSecondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.weight(1f))
        Text(value, color = GatePalette.textPrimary, style = GateType.body)
        Spacer(Modifier.width(4.dp))
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = GatePalette.textSecondary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun StepButton(icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(CircleShape).background(GatePalette.glassStrong).border(0.5.dp, GatePalette.stroke, CircleShape)
            .clickable(enabled = enabled, onClick = onClick).alpha(if (enabled) 1f else 0.35f),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = GatePalette.textPrimary, modifier = Modifier.size(18.dp)) }
}

private fun turkishLower(text: String): String = text.replace('I', 'ı').replace('İ', 'i').lowercase()

/**
 * "Cumartesi akşamı tenis", "Pazar sabahı koşu". The title is stored, so it
 * names the weekday (or the date) instead of words like "yarın" that go stale.
 */
@Composable
internal fun generatedTitle(date: LocalDate, hour: Int, typeId: String?, gameId: String? = null): String {
    val type = typeId?.let(::socialType)
    // A chosen board game names the activity ("okey") instead of the generic "masa oyunları".
    val game = gameId?.takeIf { it != "other" }?.let { id -> (SOCIAL_BOARD_GAMES + SOCIAL_VIDEO_GAMES).firstOrNull { it.first == id } }
    // "Yürüyüş/Doğa" reads as "yürüyüş" in a sentence.
    val label = (game?.second ?: type?.label)?.let { stringResource(it) }.orEmpty().substringBefore('/')
    val noun = when {
        type == null || type.id.startsWith("other") -> stringResource(Res.string.social_title_noun_other)
        label.take(2).all { it.isUpperCase() } -> label
        else -> turkishLower(label)
    }
    val part = when (hour) {
        in 5..10 -> Res.string.social_part_morning_of
        in 11..13 -> Res.string.social_part_noon
        in 14..17 -> Res.string.social_part_afternoon
        in 18..21 -> Res.string.social_part_evening_of
        else -> Res.string.social_part_night_of
    }
    val day = if (date < today().plus(DatePeriod(days = 7))) stringResource(weekdayResource(date)) else dayLabel(date)
    return stringResource(Res.string.social_title_day, day, stringResource(part), noun).take(SocialLimits.MAX_TITLE)
}
