package com.good4.community

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Star
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import com.good4.core.presentation.SocialSportLine
import com.good4.core.presentation.CommunityAccent
import com.good4.core.presentation.SocialSportPoster
import org.jetbrains.compose.ui.tooling.preview.Preview
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.good4.core.presentation.GatePalette
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** The art a community picks for an event; the event's own name and date are written on its strip. */
enum class RunSticker(val id: String, val label: StringResource, val art: DrawableResource, val stripInk: Color) {
    COFFEE_NIGHT("coffee-night", Res.string.run_sticker_coffee_night, Res.drawable.run_sticker_coffee_night, Color.White),
    COFFEE_DAY("coffee-day", Res.string.run_sticker_coffee_day, Res.drawable.run_sticker_coffee_day, Color.White),
    VOLLEYBALL("volleyball", Res.string.run_sticker_volleyball, Res.drawable.run_sticker_volleyball, StickerInk),
    MEETUP("meetup", Res.string.run_sticker_meetup, Res.drawable.run_sticker_meetup, StickerInk),
    YEAR_END("year-end", Res.string.run_sticker_year_end, Res.drawable.run_sticker_year_end, Color.White),
    NIGHT("night", Res.string.run_sticker_night, Res.drawable.run_sticker_night, StickerInk),
    COAST("coast", Res.string.run_sticker_coast, Res.drawable.run_sticker_coast, Color.White),
    MORNING("morning", Res.string.run_sticker_morning, Res.drawable.run_sticker_morning, StickerInk),
    RAIN("rain", Res.string.run_sticker_rain, Res.drawable.run_sticker_rain, Color.White),
    RACE("race", Res.string.run_sticker_race, Res.drawable.run_sticker_race, StickerInk),
    CAMPUS("campus", Res.string.run_sticker_campus, Res.drawable.run_sticker_campus, StickerInk);

    companion object { fun fromId(id: String?) = entries.firstOrNull { it.id == id } }
}

/** Badges that come on top of the event's own sticker at these attendance counts. */
internal enum class RunMilestone(val count: Int, val art: DrawableResource) {
    FIRST(1, Res.drawable.run_sticker_one), FIFTH(5, Res.drawable.run_sticker_five),
    TENTH(10, Res.drawable.run_sticker_ten), TWENTY_FIFTH(25, Res.drawable.run_sticker_twentyfive);

    companion object {
        fun at(count: Int) = entries.firstOrNull { it.count == count }
        fun after(count: Int) = entries.firstOrNull { it.count > count }
    }
}

/** One attended event on the card. */
data class EarnedRun(val eventId: String, val sticker: RunSticker, val title: String, val date: String)

private val StickerInk = Color(0xFF1D1D1B)
internal val CardGreen = Color(0xFF07402D)
private val CardLane = Color(0xFF0B4F38)
private val CardHint = Color(0xFF8CCDB2)
private val Monochrome = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** "2026-12-16" as "16 Aralık". */
internal fun stickerDate(date: String): String = eventLongDay(date)

/** The sticker with the event's name and date on its blank strip (strip: 128,786 768x136 on a 1024 canvas). */
@Composable
internal fun RunStickerArt(sticker: RunSticker, title: String?, date: String?, modifier: Modifier = Modifier, locked: Boolean = false) {
    BoxWithConstraints(modifier.aspectRatio(1f).then(if (locked) Modifier.alpha(.69f) else Modifier)) {
        val side = maxWidth
        val density = LocalDensity.current
        fun text(share: Float) = with(density) { (side * share).toSp() }
        Image(painterResource(sticker.art), stringResource(sticker.label), Modifier.fillMaxSize(), colorFilter = if (locked) Monochrome else null)
        if (title != null) Column(
            // Android measures the lines slightly taller than the strip; without the free height it cuts the date in half.
            Modifier.offset(x = side * 0.125f, y = side * 0.768f).size(side * 0.75f, side * 0.133f)
                .wrapContentHeight(Alignment.CenterVertically, unbounded = true),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val slant = TextGeometricTransform(scaleX = 0.88f, skewX = -0.2f)
            // Long names step down instead of being cut first.
            val share = when { title.length <= 14 -> 0.078f; title.length <= 19 -> 0.064f; else -> 0.054f }
            Text(
                title, color = sticker.stripInk, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = GateType.title.copy(fontSize = text(share), lineHeight = text(share * 1.08f), textGeometricTransform = slant, letterSpacing = 0.sp),
            )
            if (date != null) Text(
                date, color = sticker.stripInk, maxLines = 1,
                style = GateType.title.copy(fontSize = text(0.042f), lineHeight = text(0.046f), textGeometricTransform = slant, letterSpacing = 0.sp),
            )
        }
    }
}

@Composable
internal fun RunMilestoneArt(milestone: RunMilestone, modifier: Modifier = Modifier, locked: Boolean = false) {
    Image(painterResource(milestone.art), stringResource(Res.string.run_badge_name, milestone.count), modifier.aspectRatio(1f),
        alpha = if (locked) .69f else 1f, colorFilter = if (locked) Monochrome else null)
}

/** The editor row that shows the picked sticker, or invites picking one. */
@Composable
internal fun RunStickerRow(sticker: RunSticker?, enabled: Boolean, onClick: () -> Unit) {
    EditorCard {
        Row(
            Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (sticker != null) Image(painterResource(sticker.art), null, Modifier.size(56.dp))
            else Canvas(Modifier.size(56.dp).padding(4.dp)) {
                drawCircle(CardHint, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.run_sticker_row_title), color = GatePalette.textPrimary, style = GateType.body)
                Text(
                    stringResource(sticker?.label ?: Res.string.run_sticker_row_hint), color = GatePalette.textSecondary, style = GateType.meta,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = GatePalette.textSecondary, modifier = Modifier.size(22.dp))
        }
    }
}

/** On the event page: what the student gets for coming. */
@Composable
internal fun RunStickerReward(sticker: RunSticker, event: CommunityEntryDto, earned: Boolean = false) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(GatePalette.toast)
            .border(1.dp, GatePalette.success.copy(alpha = .3f), shape).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(88.dp).clip(RoundedCornerShape(14.dp)).background(GatePalette.glass), contentAlignment = Alignment.Center) {
            RunStickerArt(sticker, event.title, stickerDate(event.date), Modifier.size(78.dp).rotate(-6f), locked = !earned)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(if (earned) Res.string.run_sticker_received else Res.string.run_sticker_reward_title),
                color = GatePalette.success, style = GateType.body.copy(fontWeight = FontWeight.SemiBold))
            Text(stringResource(if (earned) Res.string.run_sticker_received_hint else Res.string.run_sticker_reward_body),
                color = GatePalette.textPrimary, style = GateType.meta, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** All stickers on a bottom panel; a tap picks and closes. */
@Composable
internal fun RunStickerPicker(visible: Boolean, selected: RunSticker?, title: String, date: String?, onPick: (RunSticker) -> Unit, onDismiss: () -> Unit) = ProvideGateType {
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).clickable(remember { MutableInteractionSource() }, null, onClick = onDismiss))
        }
        AnimatedVisibility(
            visible, modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
        ) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(GatePalette.toast)
                    .pointerInput(Unit) {}.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 18.dp),
            ) {
                Text(stringResource(Res.string.run_sticker_picker_title), color = GatePalette.textPrimary, style = GateType.title)
                Text(stringResource(Res.string.run_sticker_picker_body), color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
                LazyVerticalGrid(
                    GridCells.Fixed(2), Modifier.fillMaxWidth().heightIn(max = 470.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(RunSticker.entries, key = { it.id }) { option ->
                        val active = option == selected
                        Column(
                            Modifier.clip(RoundedCornerShape(20.dp)).background(GatePalette.glass)
                                .border(if (active) 2.dp else 0.5.dp, if (active) GatePalette.success else GatePalette.stroke, RoundedCornerShape(20.dp))
                                .clickable { onPick(option) }.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            RunStickerArt(option, title.ifBlank { stringResource(option.label) }, date, Modifier.fillMaxWidth())
                            Text(stringResource(option.label), color = GatePalette.textPrimary, style = GateType.label, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CapsuleButton(text: String, fill: Color, ink: Color, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().height(54.dp).clip(CircleShape).background(fill).clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, tint = ink, modifier = Modifier.size(19.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, color = ink, style = GateType.headline.copy(fontWeight = FontWeight.SemiBold))
    }
}

@Composable
internal fun DarkCircle(icon: ImageVector, description: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.size(44.dp).clip(CircleShape).background(Color(0xFF242523)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, description, tint = Color(0xFFF7F6F2), modifier = Modifier.size(20.dp))
    }
}

private val RunSticker.instruction: StringResource
    get() = when (this) {
        RunSticker.COFFEE_NIGHT -> Res.string.run_unlock_coffee_night
        RunSticker.COFFEE_DAY -> Res.string.run_unlock_coffee_day
        RunSticker.VOLLEYBALL -> Res.string.run_unlock_volleyball
        RunSticker.MEETUP -> Res.string.run_unlock_meetup
        RunSticker.YEAR_END -> Res.string.run_unlock_year_end
        RunSticker.NIGHT -> Res.string.run_unlock_night
        RunSticker.COAST -> Res.string.run_unlock_coast
        RunSticker.MORNING -> Res.string.run_unlock_morning
        RunSticker.RAIN -> Res.string.run_unlock_rain
        RunSticker.RACE -> Res.string.run_unlock_race
        RunSticker.CAMPUS -> Res.string.run_unlock_campus
    }

/** Repeated visits are separate keepsakes. Only the catalogue is deduplicated. */
private sealed interface Collectible {
    data class Visit(val run: EarnedRun, val ordinal: Int) : Collectible
    data class Locked(val sticker: RunSticker) : Collectible
    data class Badge(val milestone: RunMilestone, val earned: Boolean) : Collectible
}

@Composable
private fun Collectible.hint(): String = when (this) {
    is Collectible.Visit -> stickerDate(run.date)
    is Collectible.Locked -> stringResource(sticker.instruction)
    is Collectible.Badge -> stringResource(if (earned) Res.string.run_sticker_earned_count else Res.string.run_unlock_count, milestone.count)
}

@Composable
private fun Art(item: Collectible, modifier: Modifier) {
    when (item) {
        is Collectible.Visit -> RunStickerArt(item.run.sticker, item.run.title, stickerDate(item.run.date), modifier)
        is Collectible.Locked -> RunStickerArt(item.sticker, stringResource(item.sticker.label), null, modifier, locked = true)
        is Collectible.Badge -> RunMilestoneArt(item.milestone, modifier, locked = !item.earned)
    }
}

@Composable
private fun CardDetail(item: Collectible, onClose: () -> Unit, onShare: (RunStory) -> Unit) {
    CommunityBackHandler(onClose)
    val story = when (item) {
        is Collectible.Visit -> RunStory.Sticker(item.run, item.ordinal)
        is Collectible.Badge -> if (item.earned) RunStory.Badge(item.milestone) else null
        is Collectible.Locked -> null
    }
    val name = when (item) {
        is Collectible.Visit -> item.run.title
        is Collectible.Badge -> stringResource(Res.string.run_badge_name, item.milestone.count)
        is Collectible.Locked -> stringResource(item.sticker.label)
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = .52f))
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClose))
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                .background(GatePalette.toast).pointerInput(Unit) {}.navigationBarsPadding()
                .verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (story == null) {
                    Icon(Icons.Rounded.Lock, null, Modifier.size(18.dp), tint = GatePalette.textSecondary)
                    Spacer(Modifier.width(7.dp))
                }
                Text(stringResource(if (story == null) Res.string.run_locked_label else Res.string.run_earned_section),
                    style = GateType.headline, color = GatePalette.textPrimary, modifier = Modifier.weight(1f))
                GlassCircle(Icons.Rounded.Close, stringResource(Res.string.notification_close), onClose, size = 44.dp)
            }
            Art(item, Modifier.padding(vertical = 14.dp).widthIn(max = 252.dp).fillMaxWidth().rotate(if (story == null) 0f else -5f))
            Text(name, style = GateType.title, color = GatePalette.textPrimary, textAlign = TextAlign.Center)
            Text(if (item is Collectible.Locked) stringResource(Res.string.run_detail_hint, item.hint()) else item.hint(), style = GateType.body, color = GatePalette.textSecondary, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 5.dp, bottom = 24.dp))
            CapsuleButton(
                stringResource(if (story != null) Res.string.student_event_share else Res.string.run_finish),
                GatePalette.textPrimary, GatePalette.background, icon = if (story != null) Icons.Rounded.IosShare else null,
            ) {
                onClose()
                if (story != null) onShare(story)
            }
        }
    }
}

@Composable
internal fun TrackLines(modifier: Modifier, color: Color = CardLane) {
    // The lanes run past their box; without the clip they show under the bottom bar.
    Canvas(modifier.clipToBounds()) {
        val w = size.width
        val h = size.height
        rotate(-22f, pivot = center) {
            repeat(5) { i ->
                val r = w * (.24f + i * .061f)
                drawRoundRect(color, Offset(w * .83f - r, h * .52f - r), Size(r * 2, h * 2 + r * 2),
                    CornerRadius(r), style = Stroke(width = w * .013f))
            }
        }
    }
}

@Composable
private fun Goal(count: Int) {
    val next = RunMilestone.after(count)
    val goal = next?.count ?: RunMilestone.entries.last().count
    Text(if (next == null) stringResource(Res.string.run_badges_done) else stringResource(Res.string.run_goal, goal, goal - count),
        style = GateType.meta, color = Color.White)
    Box(Modifier.padding(top = 9.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(Color.White.copy(alpha = .19f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth((count.toFloat() / goal).coerceIn(0f, 1f)).clip(CircleShape).background(SocialSportLine))
    }
}

@Composable
internal fun RunCardEntry(runs: List<EarnedRun>, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
        .background(Brush.linearGradient(listOf(CardGreen, SocialSportPoster))).clickable(onClick = onOpen)) {
        TrackLines(Modifier.matchParentSize(), CommunityAccent.copy(alpha = .14f))
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.run_card_title), style = GateType.title, color = Color.White, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null,
                    Modifier.size(30.dp).clip(CircleShape).background(Color.White.copy(alpha = .16f)).padding(3.dp), tint = Color.White)
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(runs.size.toString(), style = GateType.figure(56.sp), color = SocialSportLine, modifier = Modifier.alignByBaseline())
                Text(stringResource(Res.string.run_card_unit), style = GateType.title, color = SocialSportLine,
                    modifier = Modifier.padding(start = 6.dp).alignByBaseline())
                Spacer(Modifier.width(10.dp))
                BoxWithConstraints(Modifier.weight(1f).height(104.dp), contentAlignment = Alignment.CenterEnd) {
                    val recent = runs.takeLast(3)
                    val side = minOf(102.dp, maxWidth / (1f + .49f * (recent.size - 1).coerceAtLeast(0)))
                    if (recent.isEmpty()) {
                        RunMilestoneArt(RunMilestone.FIRST, Modifier.size(side).rotate(7f), locked = true)
                    } else recent.forEachIndexed { i, run ->
                        val index = recent.lastIndex - i
                        RunStickerArt(run.sticker, run.title, stickerDate(run.date),
                            Modifier.size(side).offset(x = side * (-.49f * index), y = if (index == 1) (-7).dp else 1.dp)
                                .rotate(9f - 10f * index))
                    }
                }
            }
            Goal(runs.size)
        }
    }
}

private val tilts = listOf(-6f, 5f, -3f, 4f, -4f, 6f)

@Composable
private fun EarnedBoard(items: List<Collectible>, count: Int, onOpen: (Collectible) -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardGreen)) {
        TrackLines(Modifier.matchParentSize(), SocialSportPoster)
        Column(Modifier.padding(16.dp)) {
            if (items.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(Res.string.run_empty_title), color = SocialSportLine, style = GateType.title)
                        Text(stringResource(Res.string.run_empty_hint), style = GateType.meta, color = Color.White, modifier = Modifier.padding(top = 7.dp))
                    }
                    val first = Collectible.Badge(RunMilestone.FIRST, false)
                    Art(first, Modifier.padding(start = 10.dp).width(80.dp).clickable { onOpen(first) })
                }
            } else {
                val columns = when (items.size) { 2, 4 -> 2; 3, 5, 6 -> 3; else -> 4 }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val side = (maxWidth - 6.dp * (columns - 1)) / columns
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items.chunked(columns).forEachIndexed { row, line ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                                line.forEachIndexed { column, item ->
                                    val tilt = tilts[(row * columns + column) % tilts.size]
                                    Art(item, Modifier.size(side).rotate(tilt).clickable { onOpen(item) })
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Goal(count)
            }
        }
    }
}

@Composable
private fun LockedBadges(badges: List<Collectible.Badge>, onOpen: (Collectible) -> Unit) {
    if (badges.size >= 3) {
        LockedRow(badges, badges.size, onOpen)
        return
    }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        badges.forEach { badge ->
            Row(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(GatePalette.glass)
                .clickable { onOpen(badge) }.padding(9.dp), verticalAlignment = Alignment.CenterVertically) {
                Art(badge, Modifier.size(60.dp))
                Text(badge.hint(), style = GateType.label, color = GatePalette.textPrimary, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun LockedRow(row: List<Collectible>, columns: Int, onOpen: (Collectible) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(columns) { column ->
            val item = row.getOrNull(column)
            if (item == null) Spacer(Modifier.weight(1f))
            else Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable { onOpen(item) },
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(GatePalette.glass)) {
                    Art(item, Modifier.align(Alignment.Center).fillMaxWidth(.86f))
                }
                Text(item.hint(), color = GatePalette.textPrimary, style = GateType.caption, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 7.dp))
            }
        }
    }
}

@Composable
internal fun RunCardPage(hostName: String, runs: List<EarnedRun>, onBack: () -> Unit, onShare: (RunStory) -> Unit) = ProvideGateType {
    var opened by remember(runs) { mutableStateOf<Collectible?>(null) }
    val earned = remember(runs) {
        buildList {
            runs.forEachIndexed { i, run ->
                add(Collectible.Visit(run, i + 1))
                RunMilestone.at(i + 1)?.let { add(Collectible.Badge(it, true)) }
            }
        }.asReversed()
    }
    val badges = RunMilestone.entries.filter { it.count > runs.size }.map { Collectible.Badge(it, false) }
    val missing = remember(runs) {
        val owned = runs.map { it.sticker }.toSet()
        RunSticker.entries.filterNot { it in owned }.map { Collectible.Locked(it) }
    }
    val open: (Collectible) -> Unit = { opened = it }
    CommunityBackHandler(onBack)
    Box(Modifier.fillMaxSize().background(GatePalette.background).pointerInput(Unit) {}.statusBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.back), onBack, size = 44.dp)
                Text(stringResource(Res.string.run_card_title), style = GateType.title, color = GatePalette.textPrimary,
                    modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                if (runs.isEmpty()) Spacer(Modifier.width(44.dp)) else
                    GlassCircle(Icons.Rounded.IosShare, stringResource(Res.string.run_share_card), { onShare(RunStory.Card(runs)) }, size = 44.dp)
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f).navigationBarsPadding(),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 28.dp)) {
                item("earned") {
                    Text(hostName, style = GateType.meta, color = GatePalette.textSecondary)
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(Res.string.run_earned_section), style = GateType.title, color = GatePalette.textPrimary, modifier = Modifier.weight(1f))
                        Text(stringResource(Res.string.run_total, runs.size), style = GateType.body, color = GatePalette.success)
                    }
                    EarnedBoard(earned, runs.size, open)
                }
                item("catalogue") {
                    Row(Modifier.padding(top = 24.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        val done = badges.isEmpty() && missing.isEmpty()
                        Icon(if (done) Icons.Rounded.Star else Icons.Rounded.Lock, null, tint = GatePalette.textSecondary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(7.dp))
                        Text(stringResource(if (done) Res.string.run_all_done else Res.string.run_locked_section),
                            style = GateType.title, color = GatePalette.textPrimary)
                    }
                }
                if (badges.isNotEmpty()) item("badges") {
                    CatalogueHeading(Res.string.run_badges)
                    LockedBadges(badges, open)
                }
                if (missing.isNotEmpty()) item("stickers") { CatalogueHeading(Res.string.run_stickers) }
                itemsIndexed(missing.chunked(3), key = { _, row -> row.first().sticker.id }) { _, row -> LockedRow(row, 3, open) }
            }
        }
        opened?.let { CardDetail(it, { opened = null }, onShare) }
    }
}

@Composable
private fun CatalogueHeading(label: StringResource) {
    Text(stringResource(label), style = GateType.meta.copy(fontWeight = FontWeight.Medium), color = GatePalette.textSecondary,
        modifier = Modifier.padding(top = 13.dp))
}

@Composable
private fun Celebration(progress: Float) {
    val colors = listOf(SocialSportLine, CommunityAccent, Color.White, CardHint)
    Canvas(Modifier.fillMaxSize()) {
        repeat(24) { i ->
            val angle = i * (2 * kotlin.math.PI / 24)
            val distance = (.17f + .30f * progress) * (1f - (i % 3) * .054f)
            val at = Offset(center.x + cos(angle).toFloat() * distance * size.width,
                center.y + sin(angle).toFloat() * distance * size.height)
            val color = colors[i % colors.size]
            if (i % 3 == 0) drawCircle(color, 3.dp.toPx(), at)
            else rotate(i * 37f + progress * 75f, at) {
                drawRoundRect(color, at, Size(4.dp.toPx(), 11.dp.toPx()), CornerRadius(2.dp.toPx()))
            }
        }
    }
}

@Composable
internal fun StickerEarnedPage(
    run: EarnedRun, count: Int, onStick: () -> Unit, onShare: (RunStory) -> Unit, reduceMotion: () -> Boolean,
) = ProvideGateType {
    DarkPageSystemBars()
    val milestone = RunMilestone.at(count)
    var showBadge by remember(run.eventId) { mutableStateOf(false) }
    val badge = milestone.takeIf { showBadge }
    val waiting = milestone != null && !showBadge
    // Android reports "animations off" through the composition's own scale; without it the first frame would show the small sticker.
    val animationsOff = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
    val motion = remember(run.eventId, showBadge) { !animationsOff && !reduceMotion() }
    val pop = remember(run.eventId, showBadge) { Animatable(if (motion) .64f else 1f) }
    val burst = remember(run.eventId, showBadge) { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(run.eventId, showBadge) {
        if (motion) {
            launch { pop.animateTo(1f, spring(dampingRatio = .68f, stiffness = Spring.StiffnessMediumLow)) }
            burst.animateTo(1f, tween(650))
        }
    }
    Box(Modifier.fillMaxSize().background(CardGreen).pointerInput(Unit) {}) {
        Box(Modifier.matchParentSize().background(Brush.radialGradient(listOf(SocialSportPoster, Color.Transparent))))
        TrackLines(Modifier.matchParentSize(), CommunityAccent.copy(alpha = .10f))
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (badge == null) run.title else stringResource(Res.string.run_new_badge),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = SocialSportLine, style = GateType.body, modifier = Modifier.padding(top = 12.dp))
            Text(if (badge != null) stringResource(Res.string.run_badge_earned_title, badge.count) else stringResource(Res.string.run_sticker_earned_title),
                color = Color.White, style = GateType.display, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Celebration(burst.value)
                val art = Modifier.size(minOf(maxWidth * .83f, maxHeight * .87f, 340.dp)).graphicsLayer {
                    scaleX = pop.value
                    scaleY = pop.value
                    rotationZ = if (badge != null) 5f else -6f
                }
                if (badge != null) RunMilestoneArt(badge, art) else RunStickerArt(run.sticker, run.title, stickerDate(run.date), art)
            }
            val next = RunMilestone.after(count)
            Text(when {
                waiting -> stringResource(Res.string.run_sticker_earned_more)
                next != null -> stringResource(Res.string.run_sticker_earned_next, next.count - count)
                badge != null -> stringResource(Res.string.run_badges_done)
                else -> stringResource(Res.string.run_sticker_earned_count, count)
            }, color = Color.White, style = GateType.body, textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 22.dp))
            CapsuleButton(stringResource(if (waiting) Res.string.run_sticker_continue else Res.string.run_sticker_stick), SocialSportLine, CardGreen) {
                if (waiting) showBadge = true else onStick()
            }
            Spacer(Modifier.height(10.dp))
            CapsuleButton(stringResource(Res.string.student_event_share), SocialSportPoster, Color.White, icon = Icons.Rounded.IosShare) {
                onShare(if (badge != null) RunStory.Badge(badge) else RunStory.Sticker(run, count))
            }
        }
    }
}

@Preview
@Composable
private fun EmptyRunCardPreview() {
    RunCardPage(stringResource(Res.string.run_club_heading), emptyList(), {}, {})
}
