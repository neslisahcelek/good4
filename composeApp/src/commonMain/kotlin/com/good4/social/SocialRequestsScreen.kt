package com.good4.social

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.good4.campuscloset.CenteredState
import com.good4.campuscloset.formatRelativeTime
import com.good4.community.DarkPageSystemBars
import com.good4.community.GateType
import com.good4.community.GlassCircle
import com.good4.community.LoadingLine
import com.good4.community.ProvideGateType
import com.good4.core.presentation.GatePalette
import com.good4.core.presentation.components.SettingsGroup
import com.good4.core.presentation.components.SettingsHairline
import com.good4.core.presentation.components.SettingsSectionLabel
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SocialRequestsScreen(
    activityId: String,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit,
    viewModel: SocialRequestsViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(activityId) { viewModel.load(activityId) }
    SocialRequestsContent(state, onBack, onOpenChat, viewModel::respond)
}

/**
 * Who asked to join, in the event pages' language: the activity and how full it is on top, the waiting
 * requests as one grouped list with quiet decline / ink accept buttons, then who is already in. Pure UI.
 */
@Composable
internal fun SocialRequestsContent(
    state: SocialRequestsState,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit,
    onRespond: (String, Boolean) -> Unit
) {
    val list = state.list
    if (GatePalette.isDark) DarkPageSystemBars()
    ProvideGateType {
        Box(Modifier.fillMaxSize().background(GatePalette.background)) {
            when {
                state.isLoading -> Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 56.dp)) { LoadingLine() }
                list == null -> CenteredState(state.loadError?.asString() ?: stringResource(Res.string.social_yuklenemedi),
                    stringResource(Res.string.social_geri_don), onBack)
                else -> {
                    val activity = list.activity
                    val waiting = list.requests.filter { it.status == "pending" }
                    val accepted = list.requests.filter { it.status == "accepted" }
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                            .statusBarsPadding().padding(top = 56.dp, bottom = 32.dp).padding(horizontal = 20.dp),
                    ) {
                        Text(activity.title, color = GatePalette.textPrimary, style = GateType.display.copy(fontSize = 26.sp, lineHeight = 31.sp),
                            modifier = Modifier.padding(top = 8.dp))
                        Fill(activity.acceptedCount, activity.capacity)
                        state.error?.let { Text(it.asString(), color = GatePalette.error, style = GateType.caption, modifier = Modifier.padding(top = 10.dp)) }

                        SettingsSectionLabel(stringResource(Res.string.social_requests_waiting, waiting.size))
                        SettingsGroup {
                            if (waiting.isEmpty()) {
                                Text(stringResource(Res.string.social_requests_none), color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(16.dp))
                            }
                            waiting.forEachIndexed { index, request ->
                                RequestRow(request, busy = state.busyUid == request.requesterUid, anyBusy = state.busyUid != null) { accept ->
                                    onRespond(request.requesterUid, accept)
                                }
                                if (index < waiting.lastIndex) SettingsHairline(inset = 70.dp)
                            }
                        }

                        if (accepted.isNotEmpty()) {
                            SettingsSectionLabel(stringResource(Res.string.social_requests_accepted))
                            SettingsGroup {
                                accepted.forEachIndexed { index, request ->
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        SocialAvatar(request.name, request.photoUrl, size = 42.dp)
                                        Spacer(Modifier.width(14.dp))
                                        Text(request.name, color = GatePalette.textPrimary, style = GateType.body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        request.conversationId?.let { id ->
                                            GlassCircle(Icons.Outlined.ChatBubbleOutline, stringResource(Res.string.social_write_message), { onOpenChat(id) }, size = 36.dp)
                                        }
                                    }
                                    if (index < accepted.lastIndex) SettingsHairline(inset = 70.dp)
                                }
                            }
                        }
                        Text(stringResource(Res.string.social_requests_hint), color = GatePalette.textSecondary,
                            style = GateType.caption.copy(fontWeight = FontWeight.Normal, lineHeight = 17.sp), modifier = Modifier.padding(top = 14.dp, start = 4.dp, end = 4.dp))
                    }
                }
            }
            Box(Modifier.fillMaxWidth().background(GatePalette.background).statusBarsPadding().height(56.dp).padding(horizontal = 20.dp)) {
                GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.social_back), onBack, Modifier.align(Alignment.CenterStart), size = 40.dp)
                Text(stringResource(Res.string.social_requests_title), color = GatePalette.textPrimary, style = GateType.headline, modifier = Modifier.align(Alignment.Center))
            }
        }
    }
}

/** "3/6 kişi katıldı" with a thin bar, so the organizer sees at a glance how many spots are left. */
@Composable
private fun Fill(joined: Int, capacity: Int) {
    Column(Modifier.padding(top = 10.dp)) {
        Text(stringResource(Res.string.social_joined_count, joined, capacity), color = GatePalette.textSecondary, style = GateType.meta)
        Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(GatePalette.glassStrong)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth((joined.toFloat() / capacity.coerceAtLeast(1)).coerceIn(0f, 1f)).clip(CircleShape).background(GatePalette.success))
        }
    }
}

@Composable
private fun RequestRow(request: SocialJoinRequest, busy: Boolean, anyBusy: Boolean, onRespond: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.Top) {
        SocialAvatar(request.name, request.photoUrl, size = 42.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(request.name, color = GatePalette.textPrimary, style = GateType.body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text("  ${formatRelativeTime(request.createdAt)}", color = GatePalette.textSecondary, style = GateType.caption.copy(fontWeight = FontWeight.Normal))
            }
            if (request.note.isNotBlank()) Text(request.note, color = GatePalette.textPrimary, style = GateType.meta.copy(lineHeight = 19.sp), modifier = Modifier.padding(top = 3.dp))
            else Text(stringResource(Res.string.social_no_note), color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 3.dp))
        }
        Spacer(Modifier.width(10.dp))
        if (busy) {
            CircularProgressIndicator(color = GatePalette.textSecondary, strokeWidth = 2.dp, modifier = Modifier.padding(top = 6.dp).size(22.dp))
        } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AnswerButton(Icons.Rounded.Close, stringResource(Res.string.social_reddet), GatePalette.glassStrong, GatePalette.textPrimary, !anyBusy) { onRespond(false) }
            AnswerButton(Icons.Rounded.Check, stringResource(Res.string.social_kabul_et), GatePalette.textPrimary, GatePalette.background, !anyBusy) { onRespond(true) }
        }
    }
}

@Composable
private fun AnswerButton(icon: ImageVector, description: String, fill: Color, tint: Color, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(fill).clickable(enabled = enabled, onClick = onClick).alpha(if (enabled) 1f else 0.4f),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, tint = tint, modifier = Modifier.size(18.dp)) }
}
