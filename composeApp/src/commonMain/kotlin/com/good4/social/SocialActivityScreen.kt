package com.good4.social

import com.good4.core.presentation.components.Good4LoadingState

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.good4.campuscloset.CampusEmailVerificationCard
import com.good4.campuscloset.CampusEmailVerificationViewModel
import com.good4.campuscloset.CenteredState
import com.good4.campuscloset.MarketNotice
import com.good4.campuscloset.ReportDialog
import com.good4.core.presentation.AppBackground
import com.good4.core.presentation.BorderMuted
import com.good4.core.presentation.ClosetOfferAccent
import com.good4.core.presentation.ErrorRed
import com.good4.core.presentation.SurfaceDefault
import com.good4.core.presentation.TextPrimary
import com.good4.core.presentation.TextSecondary
import com.good4.core.presentation.components.Good4Scaffold
import com.good4.core.presentation.components.dismissKeyboardOnTap
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import com.good4.community.DarkPageSystemBars
import com.good4.community.GateActionSheet
import com.good4.community.GateConfirm
import com.good4.community.GateType
import com.good4.community.GlassCircle
import com.good4.community.LoadingLine
import com.good4.community.ProvideGateType
import com.good4.community.SheetAction
import com.good4.core.presentation.GatePalette
import com.good4.core.presentation.components.SettingsGroup
import com.good4.core.presentation.components.SettingsHairline
import com.good4.core.presentation.components.SettingsSectionLabel
import androidx.compose.foundation.layout.*
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SocialActivityScreen(
    activityId: String,
    onBack: () -> Unit,
    onOpenRequests: (String) -> Unit,
    onOpenChat: (String) -> Unit,
    viewModel: SocialActivityViewModel = koinViewModel(),
    eduViewModel: CampusEmailVerificationViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val eduState by eduViewModel.state.collectAsStateWithLifecycle()
    var showVerification by rememberSaveable { mutableStateOf(false) }
    var showTerms by rememberSaveable { mutableStateOf(false) }
    // Set when the student pressed "Katılmak istiyorum" before verifying; the request goes out once they can.
    var joinAfterVerification by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(activityId) { viewModel.load(activityId) }
    LifecycleResumeEffect(activityId) {
        eduViewModel.onResume()
        onPauseOrDispose { eduViewModel.onPause() }
    }
    LaunchedEffect(eduState.verifiedEmail, showVerification) {
        if (eduState.verifiedEmail != null && showVerification) {
            showVerification = false
            viewModel.load(activityId)
        }
    }
    val me = state.detail?.me
    LaunchedEffect(me?.campusAccessAllowed, me?.termsAccepted, joinAfterVerification) {
        if (!joinAfterVerification || me == null || !me.campusAccessAllowed) return@LaunchedEffect
        joinAfterVerification = false
        if (me.termsAccepted) viewModel.requestToJoin() else showTerms = true
    }

    SocialActivityContent(
        state = state,
        onBack = onBack,
        onNote = viewModel::setRequestNote,
        onJoin = {
            viewModel.beginJoin()
            val current = state.detail?.me
            when {
                current == null -> Unit
                !current.campusAccessAllowed -> { joinAfterVerification = true; showVerification = true }
                !current.termsAccepted -> showTerms = true
                else -> viewModel.requestToJoin()
            }
        },
        onWithdraw = viewModel::withdraw,
        onOpenRequests = { onOpenRequests(activityId) },
        onOpenChat = onOpenChat,
        onCancel = viewModel::cancelActivity,
        onReport = viewModel::report
    )

    if (showVerification) {
        ModalBottomSheet(
            onDismissRequest = { showVerification = false; joinAfterVerification = false; viewModel.dismissJoin() },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = GatePalette.background
        ) {
            // Sheets sit above the app root, so they need their own tap-to-dismiss.
            Column(Modifier.fillMaxWidth().dismissKeyboardOnTap().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
                CampusEmailVerificationCard(
                    state = eduState,
                    onEmailChange = eduViewModel::setEmail,
                    onSendCode = eduViewModel::sendCode,
                    onChangeEmail = eduViewModel::changeEmail,
                    onCodeChange = eduViewModel::setCode,
                    onConfirmCode = eduViewModel::confirmCode
                )
            }
        }
    }
    if (showTerms && me != null) {
        ModalBottomSheet(
            onDismissRequest = { showTerms = false; viewModel.dismissJoin() },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = GatePalette.background
        ) {
            SocialTermsContent(
                accepting = state.busy, error = state.error?.asString(),
                shownName = me.shownName, maskedName = me.maskedName,
                onAccept = { showName -> viewModel.acceptTermsAndJoin(me.termsVersion, showName); showTerms = false },
                modifier = Modifier.navigationBarsPadding()
            )
        }
    }
}

/**
 * One activity in the event pages' language: the approved poster at the top with glass buttons on it,
 * then the title, the facts in one grouped list, who opened it, and the note. The one action that fits
 * where the student stands sits in the bottom bar. Pure UI.
 */
@Composable
internal fun SocialActivityContent(
    state: SocialActivityState,
    onBack: () -> Unit,
    onNote: (String) -> Unit,
    onJoin: () -> Unit,
    onWithdraw: () -> Unit,
    onOpenRequests: () -> Unit,
    onOpenChat: (String) -> Unit,
    onCancel: () -> Unit,
    onReport: (String, String) -> Unit
) {
    val detail = state.detail
    var menuOpen by remember { mutableStateOf(false) }
    var confirmCancel by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    if (GatePalette.isDark) DarkPageSystemBars()
    ProvideGateType {
        Box(Modifier.fillMaxSize().background(GatePalette.background)) {
            Column(Modifier.fillMaxSize().imePadding()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        state.isLoading -> LoadingLine()
                        detail == null -> CenteredState(state.loadError?.asString() ?: stringResource(Res.string.social_yuklenemedi),
                            stringResource(Res.string.social_geri_don), onBack)
                        else -> DetailBody(detail)
                    }
                }
                if (detail != null) SocialBottomBar {
                    state.info?.let { MarketNotice(it) }
                    state.error?.let { Text(it.asString(), color = GatePalette.error, style = GateType.caption) }
                    ActionBar(detail, state.requestNote, state.busy, onNote, onJoin, onWithdraw, onOpenRequests, onOpenChat)
                }
            }
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
                GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.social_back), onBack, size = 40.dp)
                Spacer(Modifier.weight(1f))
                if (detail != null && (!detail.activity.isMine || detail.activity.isUpcoming)) {
                    GlassCircle(Icons.Outlined.MoreHoriz, stringResource(Res.string.social_other), { menuOpen = true }, size = 40.dp)
                }
            }
            GateActionSheet(
                visible = menuOpen && detail != null,
                title = detail?.activity?.title.orEmpty(),
                actions = if (detail?.activity?.isMine == true) listOf(
                    SheetAction(Icons.Outlined.EventBusy, stringResource(Res.string.social_cancel_activity), destructive = true) { confirmCancel = true }
                ) else listOf(
                    SheetAction(Icons.Outlined.Flag, stringResource(Res.string.social_report)) { reporting = true }
                ),
                cancelLabel = stringResource(Res.string.social_keep),
                onDismiss = { menuOpen = false },
            )
            GateConfirm(
                visible = confirmCancel,
                title = stringResource(Res.string.social_cancel_confirm_title),
                message = stringResource(Res.string.social_cancel_confirm_text),
                confirmLabel = stringResource(Res.string.social_cancel_activity),
                cancelLabel = stringResource(Res.string.social_keep),
                destructive = true, onConfirm = onCancel, onDismiss = { confirmCancel = false },
            )
        }
    }
    if (reporting) {
        ReportDialog(stringResource(Res.string.social_report_activity), onDismiss = { reporting = false },
            onSubmit = { reason, note -> reporting = false; onReport(reason, note) }, reasons = SOCIAL_REPORT_REASONS)
    }
}

@Composable
private fun DetailBody(detail: SocialActivityDetail) {
    val activity = detail.activity
    val instant = activity.startsAtInstant
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SocialActivityPoster(
            activity.type, activity.kind, Modifier.fillMaxWidth().height(260.dp + statusBar),
            dayLabel = instant?.let { fullWhenLabel(it).substringBefore(" · ") }, timeLabel = instant?.let(::clockLabel),
            timeSize = 34.sp, textPadding = 18.dp, alignEnd = true,
            // Status bar plus the back / more button row (40dp + 8dp margins), so the drawing never sits under them.
            artTopInset = statusBar + 60.dp, game = activity.game
        )
        Column(Modifier.padding(horizontal = 20.dp).padding(top = 18.dp, bottom = 24.dp)) {
            Text(activity.title, color = GatePalette.textPrimary, style = GateType.display.copy(fontSize = 26.sp, lineHeight = 31.sp))
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(kindAccent(activity.kind)))
                Spacer(Modifier.width(7.dp))
                Text(
                    listOfNotNull(
                        stringResource(if (activity.isSport) Res.string.social_kind_sport else Res.string.social_kind_social),
                        typeLabel(activity.type), gameLabel(activity.game)
                    ).joinToString(" · "),
                    color = GatePalette.textSecondary, style = GateType.meta,
                )
            }

            SettingsGroup(Modifier.padding(top = 20.dp)) {
                instant?.let { InfoRow(Icons.Outlined.Schedule, fullWhenLabel(it)); SettingsHairline(inset = 48.dp) }
                InfoRow(Icons.Outlined.Group, if (activity.isMine) stringResource(Res.string.social_joined_count, activity.acceptedCount, activity.capacity)
                    else stringResource(Res.string.social_looking_for, activity.spotsLeft))
                levelLabel(activity.level)?.takeIf { activity.isSport }?.let {
                    SettingsHairline(inset = 48.dp)
                    InfoRow(Icons.Outlined.BarChart, stringResource(Res.string.social_level_value, it))
                }
                if (!activity.isUpcoming || activity.status == "full") {
                    SettingsHairline(inset = 48.dp)
                    InfoRow(Icons.Outlined.EventBusy, if (activity.status == "full") stringResource(Res.string.social_full) else activityStatus(activity.status), GatePalette.warning)
                }
            }

            activity.note?.takeIf { it.isNotBlank() }?.let {
                Text(it, color = GatePalette.textPrimary, style = GateType.body.copy(fontWeight = FontWeight.Normal, lineHeight = 23.sp), modifier = Modifier.padding(top = 20.dp, start = 4.dp, end = 4.dp))
            }
            if (!activity.isMine) {
                SettingsSectionLabel(stringResource(Res.string.social_organizer))
                SettingsGroup {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        SocialAvatar(activity.organizerName, activity.organizerPhotoUrl, size = 42.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(activity.organizerName, color = GatePalette.textPrimary, style = GateType.body)
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                                Icon(Icons.Outlined.Verified, null, tint = GatePalette.success, modifier = Modifier.size(14.dp))
                                Text(" ${stringResource(Res.string.social_verified_student, activity.universityName)}", color = GatePalette.textSecondary, style = GateType.caption.copy(fontWeight = FontWeight.Normal))
                            }
                        }
                    }
                }
            }
            Row(
                Modifier.padding(top = 20.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(GatePalette.glass).padding(14.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(Icons.Outlined.Shield, null, tint = GatePalette.success, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(Res.string.social_safety_note), color = GatePalette.textSecondary, style = GateType.caption.copy(fontWeight = FontWeight.Normal, fontSize = 12.5.sp, lineHeight = 17.sp))
            }
        }
    }
}

@Composable
private fun InfoRow(icon: ImageVector, text: String, tint: Color = GatePalette.textSecondary) {
    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, color = GatePalette.textPrimary, style = GateType.meta.copy(fontWeight = FontWeight.Medium))
    }
}

/** One action at a time, chosen by where the student stands with this activity. */
@Composable
private fun ActionBar(
    detail: SocialActivityDetail,
    note: String,
    busy: Boolean,
    onNote: (String) -> Unit,
    onJoin: () -> Unit,
    onWithdraw: () -> Unit,
    onOpenRequests: () -> Unit,
    onOpenChat: (String) -> Unit
) {
    val activity = detail.activity
    val request = detail.myRequest
    when {
        activity.isMine && activity.isUpcoming -> SocialPrimaryButton(
            if (activity.pendingCount > 0) stringResource(Res.string.social_see_requests_count, activity.pendingCount)
            else stringResource(Res.string.social_see_requests), onOpenRequests
        )
        activity.isMine -> StatusLine(activityStatus(activity.status))
        request?.status == "accepted" -> {
            request.conversationId?.let { SocialPrimaryButton(stringResource(Res.string.social_write_message), { onOpenChat(it) }) }
            if (activity.isUpcoming) QuietButton(stringResource(Res.string.social_leave), !busy, onWithdraw)
        }
        request?.status == "pending" -> Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(GatePalette.warning))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.social_waiting_answer), color = GatePalette.textPrimary, style = GateType.body.copy(fontSize = 15.sp), modifier = Modifier.weight(1f))
            Text(
                stringResource(Res.string.social_withdraw_request), color = GatePalette.textPrimary, style = GateType.label,
                modifier = Modifier.clip(CircleShape).background(GatePalette.glassStrong).clickable(enabled = !busy, onClick = onWithdraw).padding(horizontal = 14.dp, vertical = 9.dp),
            )
        }
        request?.status == "closed" || activity.status == "full" -> StatusLine(stringResource(Res.string.social_no_spot))
        !activity.isUpcoming -> StatusLine(activityStatus(activity.status))
        detail.me.suspendedUntil != null -> StatusLine(stringResource(Res.string.social_error_suspended))
        else -> {
            Box(
                Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(RoundedCornerShape(16.dp)).background(GatePalette.glass)
                    .border(0.5.dp, GatePalette.stroke, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (note.isEmpty()) Text(stringResource(Res.string.social_request_note_hint), color = GatePalette.textSecondary, style = GateType.meta)
                BasicTextField(
                    value = note, onValueChange = onNote, maxLines = 3,
                    textStyle = GateType.meta.copy(color = GatePalette.textPrimary),
                    cursorBrush = SolidColor(GatePalette.textPrimary), modifier = Modifier.fillMaxWidth(),
                )
            }
            SocialPrimaryButton(stringResource(Res.string.social_join), onJoin, loading = busy)
        }
    }
}

@Composable
private fun QuietButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Text(
        text, color = GatePalette.textSecondary, style = GateType.label.copy(fontSize = 14.sp), textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().clip(CircleShape).clickable(enabled = enabled, onClick = onClick).padding(vertical = 10.dp),
    )
}

@Composable
private fun StatusLine(text: String) {
    Text(text, color = GatePalette.textSecondary, style = GateType.meta, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp))
}
