package com.good4.campuscats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.good4.core.presentation.QuizBronze
import com.good4.core.presentation.QuizGold
import com.good4.core.presentation.QuizSilver
import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.good4.community.GateType
import com.good4.core.presentation.GatePalette
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Medal colours: bronze, silver, gold (light and deep stop of each). */
private val MedalColors = listOf(
    QuizBronze to Color(0xFFA8643A),
    QuizSilver to Color(0xFF9AA4AE),
    QuizGold to Color(0xFFC9931C)
)

private val MonthNames = listOf(
    Res.string.cats_month_1, Res.string.cats_month_2, Res.string.cats_month_3, Res.string.cats_month_4,
    Res.string.cats_month_5, Res.string.cats_month_6, Res.string.cats_month_7, Res.string.cats_month_8,
    Res.string.cats_month_9, Res.string.cats_month_10, Res.string.cats_month_11, Res.string.cats_month_12
)

private fun monthName(month: String): StringResource? =
    month.substringAfter('-', "").toIntOrNull()?.let { MonthNames.getOrNull(it - 1) }

/** The "Sıralama" tab: the player's three badges, a podium for the top three, then 4–10 and their own place. */
@Composable
internal fun CatsLeaderboard(viewModel: CampusCatsViewModel? = null) {
    val board by CampusCatsCloud.leaderboard.collectAsStateWithLifecycle()
    val loading by CampusCatsCloud.leaderboardLoading.collectAsStateWithLifecycle()
    val failed by CampusCatsCloud.leaderboardError.collectAsStateWithLifecycle()
    val refresh = { if (viewModel != null) viewModel.refreshLeaderboard() else CampusCatsCloud.refreshLeaderboard() }
    LaunchedEffect(Unit) { refresh() }
    val data = board
    if (data == null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            if (loading) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(color = GatePalette.textPrimary, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                    Text(stringResource(Res.string.cats_loading), color = GatePalette.textSecondary, style = GateType.meta)
                }
            } else if (failed) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(Res.string.cats_load_error), color = GatePalette.textSecondary, style = GateType.meta, textAlign = TextAlign.Center)
                    PillButton(stringResource(Res.string.cats_retry), primary = true, onClick = refresh, modifier = Modifier.width(160.dp))
                }
            }
        }
        return
    }
    val meInTop = data.top.any { it.isMe }
    val podium = data.top.take(3)
    val rest = data.top.drop(3)
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 120.dp)
    ) {
        item(key = "badges") {
            SectionTitle(stringResource(Res.string.cats_badges_title))
            BadgeRow(data.badges)
        }
        item(key = "ranking-title") {
            val month = monthName(data.month)?.let { stringResource(it) } ?: data.month
            Spacer(Modifier.height(26.dp))
            SectionTitle(stringResource(Res.string.cats_ranking_title, month))
            Text(stringResource(Res.string.cats_ranking_rule), color = GatePalette.textSecondary, style = GateType.caption)
            Spacer(Modifier.height(14.dp))
        }
        if (data.top.isEmpty()) {
            item(key = "empty") { Notice(stringResource(Res.string.cats_ranking_empty)) }
        } else {
            item(key = "podium") { Podium(podium) }
        }
        if (rest.isNotEmpty()) {
            item(key = "rest") {
                val shape = RoundedCornerShape(22.dp)
                Column(
                    Modifier.padding(top = 14.dp).fillMaxWidth().clip(shape).background(GatePalette.glass)
                        .border(0.5.dp, GatePalette.stroke, shape).padding(vertical = 4.dp)
                ) {
                    rest.forEachIndexed { index, row ->
                        if (index > 0) Box(Modifier.padding(start = 58.dp, end = 14.dp).fillMaxWidth().height(0.5.dp).background(GatePalette.stroke))
                        RankRow(row.rank, row.name, row.points, row.isMe)
                    }
                }
            }
        }
        val me = data.me
        if (!meInTop && me != null) {
            item(key = "me") {
                val shape = RoundedCornerShape(22.dp)
                Box(
                    Modifier.padding(top = 12.dp).fillMaxWidth().clip(shape)
                        .background(GatePalette.success.copy(alpha = 0.14f))
                        .border(1.dp, GatePalette.success.copy(alpha = 0.6f), shape).padding(vertical = 4.dp)
                ) { RankRow(me.rank, stringResource(Res.string.cats_ranking_you), me.points, isMe = true) }
            }
        } else if (me == null && data.canPlay && data.top.isNotEmpty()) {
            item(key = "not-ranked") { Notice(stringResource(Res.string.cats_ranking_not_ranked)) }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = GatePalette.textPrimary, style = GateType.title, modifier = Modifier.padding(bottom = 4.dp))
}

private fun initials(name: String): String =
    name.split(' ').mapNotNull { part -> part.firstOrNull { it.isLetter() }?.toString() }.take(2).joinToString("")

/** Second, first and third side by side; the winner stands tallest. */
@Composable
private fun Podium(rows: List<CloudRankRow>) {
    val order = listOfNotNull(rows.getOrNull(1), rows.getOrNull(0), rows.getOrNull(2))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
        order.forEach { row ->
            val (light, deep) = MedalColors.getOrNull(3 - row.rank) ?: MedalColors.first()
            val first = row.rank == 1
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(if (first) 64.dp else 52.dp).clip(CircleShape)
                        .background(Brush.linearGradient(listOf(light, deep)))
                        .border(if (row.isMe) 3.dp else 2.dp, if (row.isMe) GatePalette.success else Color.White.copy(alpha = 0.6f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(initials(row.name), color = Color.White, style = (if (first) GateType.title else GateType.headline).copy(fontWeight = FontWeight.Bold))
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    if (row.isMe) stringResource(Res.string.cats_ranking_you) else row.name,
                    color = GatePalette.textPrimary, style = GateType.label.copy(fontWeight = FontWeight.SemiBold), maxLines = 1
                )
                Text(stringResource(Res.string.cats_ranking_points, row.points), color = GatePalette.textSecondary, style = GateType.caption)
                Spacer(Modifier.height(8.dp))
                val shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                Box(
                    Modifier.fillMaxWidth().height(if (first) 78.dp else if (row.rank == 2) 56.dp else 40.dp).clip(shape)
                        .background(Brush.verticalGradient(listOf(light.copy(alpha = 0.7f), light.copy(alpha = 0.25f)))),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Text(row.rank.toString(), color = deep, style = GateType.title.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
}

@Composable
private fun BadgeRow(badges: CloudBadges) {
    val next = badges.friendTiers.getOrNull(badges.friendTier)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Badge(
            icon = Icons.Rounded.Pets,
            title = stringResource(Res.string.cats_badge_friend),
            detail = if (next != null) stringResource(Res.string.cats_badge_friend_progress, badges.friendCount, next)
            else stringResource(Res.string.cats_badge_friend_done, badges.friendCount),
            tier = badges.friendTier,
            modifier = Modifier.weight(1f)
        )
        Badge(
            icon = Icons.Rounded.Explore,
            title = stringResource(Res.string.cats_badge_explorer),
            detail = if (badges.discoveries > 0) stringResource(Res.string.cats_badge_explorer_count, badges.discoveries)
            else stringResource(Res.string.cats_badge_explorer_locked),
            tier = if (badges.discoveries > 0) 3 else 0,
            modifier = Modifier.weight(1f)
        )
        Badge(
            icon = Icons.Rounded.EmojiEvents,
            title = stringResource(Res.string.cats_badge_month),
            detail = if (badges.monthAwards.isNotEmpty()) stringResource(Res.string.cats_badge_month_count, badges.monthAwards.size)
            else stringResource(Res.string.cats_badge_month_locked),
            tier = if (badges.monthAwards.isNotEmpty()) 3 else 0,
            modifier = Modifier.weight(1f)
        )
    }
}

/** A round medal: grey until earned, then bronze, silver or gold ([tier] 1–3). */
@Composable
private fun Badge(icon: ImageVector, title: String, detail: String, tier: Int, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(22.dp)
    val earned = tier > 0
    Column(
        modifier.clip(shape).background(GatePalette.glass).border(0.5.dp, GatePalette.stroke, shape)
            .padding(horizontal = 6.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val (light, deep) = MedalColors.getOrNull(tier - 1) ?: (GatePalette.glassStrong to GatePalette.glassStrong)
        Box(
            Modifier.size(50.dp).clip(CircleShape)
                .background(Brush.linearGradient(listOf(light, deep)))
                .border(2.dp, Color.White.copy(alpha = if (earned) 0.55f else 0.15f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon, null,
                tint = if (earned) Color.White else GatePalette.textSecondary.copy(alpha = 0.6f),
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(title, color = GatePalette.textPrimary, style = GateType.caption.copy(fontWeight = FontWeight.SemiBold),
            textAlign = TextAlign.Center, maxLines = 1)
        Text(detail, color = GatePalette.textSecondary, style = GateType.caption, textAlign = TextAlign.Center, maxLines = 2)
    }
}

@Composable
private fun RankRow(rank: Int, name: String, points: Int, isMe: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            rank.toString(), color = GatePalette.textSecondary,
            style = GateType.label.copy(fontWeight = FontWeight.SemiBold),
            textAlign = TextAlign.Center, modifier = Modifier.width(30.dp)
        )
        Spacer(Modifier.width(14.dp))
        Text(
            name, color = GatePalette.textPrimary,
            style = GateType.body.copy(fontWeight = if (isMe) FontWeight.SemiBold else FontWeight.Medium),
            modifier = Modifier.weight(1f)
        )
        Text(stringResource(Res.string.cats_ranking_points, points), color = GatePalette.textSecondary, style = GateType.label)
    }
}

@Composable
private fun Notice(text: String) {
    Text(
        text, color = GatePalette.textSecondary, style = GateType.meta, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
    )
}

@Preview
@Composable
private fun CatsLeaderboardPreview() {
    com.good4.core.presentation.Good4Theme {
        com.good4.community.ProvideGateType {
            Podium(SampleLeaderboard.top.take(3))
        }
    }
}
