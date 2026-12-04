package com.good4.social

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.good4.campuscloset.ClosetAvatar
import com.good4.campuscloset.MarketNotice
import com.good4.core.presentation.BorderMuted
import com.good4.core.presentation.ClosetBooksAccent
import com.good4.core.presentation.ClosetSportsAccent
import com.good4.core.presentation.ErrorRed
import com.good4.core.presentation.SurfaceDefault
import com.good4.core.presentation.SurfaceMuted
import com.good4.core.presentation.TextPrimary
import com.good4.core.presentation.TextSecondary
import com.good4.core.presentation.components.StandardButtonHeight
import com.good4.core.presentation.components.StandardButtonLoadingIndicatorSize
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.rounded.Check
import com.good4.campuscloset.MarketNotice
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** Tile accent for a kind: mint for sport, warm orange for social. */
internal fun kindAccent(kind: String): Color = if (kind == "sport") ClosetSportsAccent else Color(0xFFF2A66F)

/** Two or three equal segments on a glass track; the chosen one is a raised pill. */
@Composable
internal fun SocialSegmented(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().height(40.dp).clip(CircleShape).background(com.good4.core.presentation.GatePalette.glass).padding(3.dp)) {
        labels.forEachIndexed { index, label ->
            val isSelected = index == selected
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                    .background(if (isSelected) com.good4.core.presentation.GatePalette.background else Color.Transparent)
                    .then(if (isSelected) Modifier.border(0.5.dp, com.good4.core.presentation.GatePalette.stroke, CircleShape) else Modifier)
                    .clickable { onSelect(index) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label, color = if (isSelected) com.good4.core.presentation.GatePalette.textPrimary else com.good4.core.presentation.GatePalette.textSecondary,
                    style = com.good4.community.GateType.label.copy(fontSize = 14.sp, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium)
                )
            }
        }
    }
}

/** Poster with the day and time, then the title and one quiet line under it. */
@Composable
internal fun SocialPosterCard(activity: SocialActivity, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val instant = activity.startsAtInstant
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)) {
        SocialActivityPoster(
            type = activity.type, kind = activity.kind,
            modifier = Modifier.fillMaxWidth().aspectRatio(4f / 5f).clip(RoundedCornerShape(16.dp)),
            dayLabel = instant?.let { dayHeading(localDateOf(it)) },
            timeLabel = instant?.let(::clockLabel), game = activity.game
        )
        Column(Modifier.padding(start = 2.dp, end = 2.dp, top = 8.dp, bottom = 4.dp)) {
            Text(activity.title, color = com.good4.core.presentation.GatePalette.textPrimary, style = com.good4.community.GateType.body.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(kindAccent(activity.kind)))
                Spacer(Modifier.width(6.dp))
                Text("${spotsLabel(activity)} · ${typeLabel(activity.type)}", color = com.good4.core.presentation.GatePalette.textSecondary,
                    style = com.good4.community.GateType.caption.copy(fontWeight = FontWeight.Normal, fontSize = 12.5.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A list row for "Etkinliklerim": small poster, title, when, and one status line. */
@Composable
internal fun SocialActivityRow(
    activity: SocialActivity,
    status: String?,
    statusColor: Color,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit = {}
) {
    val instant = activity.startsAtInstant
    val muted = !activity.isUpcoming
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SocialActivityPoster(activity.type, activity.kind, Modifier.width(44.dp).height(55.dp).clip(RoundedCornerShape(10.dp)), game = activity.game)
        Column(Modifier.weight(1f)) {
            Text(activity.title, color = if (muted) com.good4.core.presentation.GatePalette.textSecondary else com.good4.core.presentation.GatePalette.textPrimary, style = com.good4.community.GateType.body.copy(fontSize = 15.sp),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            instant?.let { Text("${dayLabel(localDateOf(it))} ${clockLabel(it)}", color = com.good4.core.presentation.GatePalette.textSecondary, style = com.good4.community.GateType.caption.copy(fontWeight = FontWeight.Normal)) }
            status?.let { Text(it, color = statusColor, style = com.good4.community.GateType.caption, modifier = Modifier.padding(top = 2.dp)) }
        }
        trailing()
    }
}

/** The student's photo, or their initials until they add one. */
@OptIn(ExperimentalEncodingApi::class)
@Composable
internal fun SocialAvatar(name: String, photoUrl: String?, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val photo = remember(photoUrl) {
        photoUrl?.takeIf { it.startsWith("data:image/jpeg;base64,") && it.length <= 90_000 }
            ?.substringAfter(',')?.let { runCatching { Base64.decode(it) }.getOrNull() }
    }
    Box(modifier.size(size).clip(CircleShape)) {
        ClosetAvatar(name, Modifier.fillMaxSize())
        if (photo != null) {
            AsyncImage(model = photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

private val SAFETY_RULES = listOf(
    Res.string.social_rule_public_places,
    Res.string.social_rule_personal_info,
    Res.string.social_rule_respect,
    Res.string.social_rule_report
)

/** Shown once before a verified student opens an activity or asks to join one. */
@Composable
internal fun SocialTermsContent(
    accepting: Boolean,
    error: String?,
    shownName: String,
    maskedName: String,
    onAccept: (showName: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var checked by remember { mutableStateOf(false) }
    // Names stay hidden unless the student chooses otherwise.
    var showName by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text(stringResource(Res.string.social_rules_title), color = com.good4.core.presentation.GatePalette.textPrimary, style = com.good4.community.GateType.display)
        Text(stringResource(Res.string.social_rules_intro), color = com.good4.core.presentation.GatePalette.textSecondary, style = com.good4.community.GateType.meta, modifier = Modifier.padding(top = 6.dp))
        com.good4.core.presentation.components.SettingsGroup(Modifier.padding(top = 20.dp)) {
            SAFETY_RULES.forEachIndexed { index, rule ->
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.Top) {
                    Text("${index + 1}", color = com.good4.core.presentation.GatePalette.success, style = com.good4.community.GateType.label, modifier = Modifier.width(22.dp))
                    Text(stringResource(rule), color = com.good4.core.presentation.GatePalette.textPrimary, style = com.good4.community.GateType.meta)
                }
                if (index < SAFETY_RULES.lastIndex) com.good4.core.presentation.components.SettingsHairline(inset = 38.dp)
            }
        }
        MarketNotice(stringResource(Res.string.social_rules_moderation), Modifier.padding(top = 12.dp), color = com.good4.core.presentation.GatePalette.textSecondary)
        Row(
            Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(role = Role.Checkbox) { checked = !checked }.padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(22.dp).clip(RoundedCornerShape(7.dp))
                    .background(if (checked) com.good4.core.presentation.GatePalette.textPrimary else Color.Transparent)
                    .border(1.5.dp, if (checked) com.good4.core.presentation.GatePalette.textPrimary else com.good4.core.presentation.GatePalette.stroke, RoundedCornerShape(7.dp)),
                contentAlignment = Alignment.Center,
            ) { if (checked) Icon(Icons.Rounded.Check, null, tint = com.good4.core.presentation.GatePalette.background, modifier = Modifier.size(16.dp)) }
            Spacer(Modifier.width(12.dp))
            Text(stringResource(Res.string.social_rules_checkbox), color = com.good4.core.presentation.GatePalette.textPrimary, style = com.good4.community.GateType.meta)
        }
        Spacer(Modifier.height(12.dp))
        SocialNameChoice(showName, shownName, maskedName, onChange = { showName = it })
        error?.let { Text(it, color = com.good4.core.presentation.GatePalette.error, style = com.good4.community.GateType.caption, modifier = Modifier.padding(top = 10.dp)) }
        SocialPrimaryButton(
            stringResource(Res.string.social_kabul_ediyorum_devam_et), onClick = { onAccept(showName) },
            enabled = checked, loading = accepting, modifier = Modifier.padding(top = 20.dp, bottom = 24.dp)
        )
    }
}

/** Sticky bottom bar for stand-alone screens; it keeps clear of the home indicator and rounded corners. */
@Composable
internal fun SocialBottomBar(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(com.good4.core.presentation.GatePalette.background)) {
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(com.good4.core.presentation.GatePalette.stroke))
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content
        )
    }
}

/** The "Adımı göster" switch, with what other students will see for the current choice. */
@Composable
internal fun SocialNameChoice(showName: Boolean, shownName: String, maskedName: String, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    com.good4.core.presentation.components.SettingsGroup {
        com.good4.core.presentation.components.SettingsToggleRow(
            title = stringResource(Res.string.social_show_name), checked = showName, onCheckedChange = onChange,
            icon = Icons.Outlined.Badge,
            subtitle = stringResource(if (showName) Res.string.social_name_preview_shown else Res.string.social_name_preview_masked,
                if (showName) shownName.ifBlank { "Ayşe Y." } else maskedName.ifBlank { "A.. Y.." }),
            enabled = enabled,
        )
    }
}

/** The one strong action of a social screen: an ink pill, with a spinner while it runs. */
@Composable
internal fun SocialPrimaryButton(text: String, onClick: () -> Unit, enabled: Boolean = true, loading: Boolean = false, modifier: Modifier = Modifier) {
    com.good4.core.presentation.components.SettingsPrimaryButton(text, enabled = enabled && !loading, busy = loading, onClick = onClick, modifier = modifier)
}
