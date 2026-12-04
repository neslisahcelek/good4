package com.good4.social

import com.good4.core.presentation.components.Good4LoadingState

import com.good4.analytics.*

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import com.good4.campuscloset.CampusEmailVerificationCard
import com.good4.campuscloset.CampusEmailVerificationViewModel
import com.good4.core.presentation.components.dismissKeyboardOnTap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.good4.campuscloset.CenteredState
import com.good4.campuscloset.ClosetEmptyState
import com.good4.community.SmallToggle
import com.good4.core.presentation.AppBackground
import com.good4.core.presentation.BorderMuted
import com.good4.core.presentation.ClosetOfferAccent
import com.good4.core.presentation.SurfaceDefault
import com.good4.core.presentation.TextPrimary
import com.good4.core.presentation.TextSecondary
import com.good4.core.presentation.UiText
import com.good4.core.presentation.components.Good4Scaffold
import com.good4.core.presentation.components.Good4TopBar
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.ui.draw.clip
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
import com.good4.core.presentation.components.SettingsSectionLabel
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SocialScreen(
    onBack: () -> Unit,
    onOpenActivity: (String) -> Unit,
    onCreate: () -> Unit,
    onOpenInbox: () -> Unit,
    onOpenChat: (String) -> Unit,
    viewModel: SocialHomeViewModel = koinViewModel(),
    eduViewModel: CampusEmailVerificationViewModel = koinViewModel()
) {
    val analytics: AnalyticsInteractionViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val eduState by eduViewModel.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(0) }
    var showVerification by rememberSaveable { mutableStateOf(false) }
    // Set when the student pressed "Etkinlik oluştur" before verifying; the form opens once they can.
    var createAfterVerification by rememberSaveable { mutableStateOf(false) }
    // Coming back from a detail, the form or a chat refreshes both lists and the badges.
    LifecycleResumeEffect(Unit) {
        viewModel.onResume(showMine = tab == 1)
        eduViewModel.onResume()
        onPauseOrDispose { eduViewModel.onPause() }
    }
    LaunchedEffect(eduState.verifiedEmail, showVerification) {
        if (eduState.verifiedEmail != null && showVerification) {
            showVerification = false
            viewModel.refreshAfterVerification()
        }
    }
    val me = state.me
    LaunchedEffect(me?.campusAccessAllowed, me?.termsAccepted, createAfterVerification) {
        if (!createAfterVerification || me == null || !me.campusAccessAllowed) return@LaunchedEffect
        createAfterVerification = false
        // Without accepted rules the screen itself shows them first; the student taps create again after.
        if (me.termsAccepted) onCreate()
    }
    SocialContent(
        state = state, tab = tab, onTab = {
            tab = it
            if (it == 1) viewModel.loadMine(forceRefresh = false)
        }, onBack = onBack, onOpenActivity = { analytics.click(Interaction.SOCIAL_OPEN_ACTIVITY); onOpenActivity(it) },
        onCreate = {
            analytics.click(Interaction.SOCIAL_NEW)
            if (me?.campusAccessAllowed == true) onCreate()
            else { createAfterVerification = true; showVerification = true }
        },
        onOpenInbox = { analytics.click(Interaction.SOCIAL_INBOX); onOpenInbox() }, onOpenChat = onOpenChat, onSelectKind = viewModel::selectKind, onLoadMore = viewModel::loadMore,
        onRetry = { viewModel.load() }, onRetryMine = { viewModel.loadMine() }, onAcceptTerms = viewModel::acceptTerms,
        onUpdateProfile = viewModel::updateProfile, onProfilePhotoError = viewModel::profilePhotoError
    )

    if (showVerification) {
        ModalBottomSheet(
            onDismissRequest = { showVerification = false; createAfterVerification = false },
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
}

/**
 * Sosyal in the event pages' language: a solid bar with your profile and messages, a big title, the
 * Keşfet / Etkinliklerim switch, then posters in two columns or your activities in grouped lists.
 * Opening one is a single ink pill at the bottom. Pure UI.
 */
@Composable
internal fun SocialContent(
    state: SocialHomeState,
    tab: Int,
    onTab: (Int) -> Unit,
    onBack: () -> Unit,
    onOpenActivity: (String) -> Unit,
    onCreate: () -> Unit,
    onOpenInbox: () -> Unit,
    onOpenChat: (String) -> Unit,
    onSelectKind: (String?) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onRetryMine: () -> Unit,
    onAcceptTerms: (Int, Boolean) -> Unit,
    onUpdateProfile: (showName: Boolean?, photo: ByteArray?, removePhoto: Boolean) -> Unit,
    onProfilePhotoError: (String) -> Unit
) {
    val me = state.me
    var showProfile by rememberSaveable { mutableStateOf(false) }
    // Browsing is open to every student; creating needs the school address and the rules.
    val needsTerms = me != null && me.enabled && me.campusAccessAllowed && !me.termsAccepted
    val canCreate = me != null && me.enabled && !needsTerms && me.suspendedUntil == null
    if (GatePalette.isDark) DarkPageSystemBars()
    ProvideGateType {
        Box(Modifier.fillMaxSize().background(GatePalette.background)) {
            Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 56.dp)) {
                when {
                    me == null && state.isLoading -> LoadingLine()
                    me == null -> CenteredState(state.loadError?.asString() ?: stringResource(Res.string.social_yuklenemedi),
                        stringResource(Res.string.social_retry), onRetry)
                    !me.enabled -> CenteredState(stringResource(Res.string.social_error_disabled))
                    needsTerms -> SocialTermsContent(
                        state.acceptingTerms, state.termsError?.asString(), me.shownName, me.maskedName,
                        onAccept = { showName -> onAcceptTerms(me.termsVersion, showName) }
                    )
                    else -> Column(Modifier.fillMaxSize()) {
                        Column(Modifier.padding(horizontal = 20.dp)) {
                            Text(stringResource(Res.string.social_title), color = GatePalette.textPrimary, style = GateType.display)
                            SocialSegmented(
                                listOf(stringResource(Res.string.social_tab_discover), stringResource(Res.string.social_tab_mine)),
                                tab, onTab, Modifier.padding(top = 16.dp, bottom = 12.dp)
                            )
                        }
                        if (tab == 0) FeedGrid(state, onOpenActivity, onSelectKind, onLoadMore, onRetry)
                        else Column(Modifier.fillMaxSize()) {
                            if (state.mineRefreshing) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = GatePalette.textSecondary, trackColor = GatePalette.glass)
                            if (state.mineError != null && state.mine != null) SocialLoadError(state.mineError, onRetryMine)
                            MineList(state, onOpenActivity, onOpenChat, onRetryMine)
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().background(GatePalette.background).statusBarsPadding().height(56.dp).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.social_back), onBack, size = 40.dp)
                Spacer(Modifier.weight(1f))
                if (me?.campusAccessAllowed == true && me.termsAccepted) {
                    GlassCircle(Icons.Outlined.AccountCircle, stringResource(Res.string.social_profile_open), { showProfile = true }, size = 40.dp)
                    Spacer(Modifier.width(8.dp))
                }
                if (me?.campusAccessAllowed == true) Box {
                    GlassCircle(Icons.Outlined.ChatBubbleOutline, stringResource(Res.string.social_mesajlar), onOpenInbox, size = 40.dp)
                    if (me.unreadCount > 0) Box(
                        Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-3).dp).heightIn(min = 18.dp).widthIn(min = 18.dp)
                            .clip(CircleShape).background(GatePalette.success).padding(horizontal = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(me.unreadCount.coerceAtMost(99).toString(), color = Color.White, style = GateType.caption.copy(fontSize = 10.5.sp, lineHeight = 12.sp)) }
                }
            }
            if (canCreate) Row(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp)
                    .clip(CircleShape).background(GatePalette.textPrimary).clickable(onClick = onCreate)
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Add, null, tint = GatePalette.background, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.social_create), color = GatePalette.background, style = GateType.body.copy(fontWeight = FontWeight.SemiBold))
            }
        }
    }
    if (showProfile && me != null) {
        SocialProfileSheet(
            me = me, saving = state.profileSaving, error = state.profileError,
            onShowName = { onUpdateProfile(it, null, false) },
            onPhoto = { onUpdateProfile(null, it, false) },
            onRemovePhoto = { onUpdateProfile(null, null, true) },
            onPhotoError = onProfilePhotoError,
            onDismiss = { showProfile = false }
        )
    }
}

@Composable
private fun FeedGrid(
    state: SocialHomeState,
    onOpenActivity: (String) -> Unit,
    onSelectKind: (String?) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 110.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "filters", span = { GridItemSpan(maxLineSpan) }) {
            FeedFilters(state, onSelectKind, onRetry)
        }
        when {
            state.isLoading -> item(key = "loading", span = { GridItemSpan(maxLineSpan) }) { LoadingLine() }
            state.loadError != null && state.activities.isEmpty() -> item(key = "error", span = { GridItemSpan(maxLineSpan) }) {
                ErrorLine(state.loadError.asString(), onRetry)
            }
            state.activities.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().height(360.dp)) {
                    ClosetEmptyState(Icons.Outlined.EventAvailable, stringResource(Res.string.social_empty_title), stringResource(Res.string.social_empty_text))
                }
            }
            else -> items(state.activities, key = { it.id }) { activity ->
                SocialPosterCard(activity, onClick = { onOpenActivity(activity.id) })
            }
        }
        if (state.loadMoreError != null) {
            item(key = "more-error", span = { GridItemSpan(maxLineSpan) }) { SocialLoadError(state.loadMoreError, onLoadMore) }
        }
        if (state.nextAfter != null && !state.isLoading && state.loadMoreError == null) {
            item(key = "more", span = { GridItemSpan(maxLineSpan) }) {
                if (state.isLoadingMore) LoadingLine()
                else com.good4.community.ShowMoreLine(stringResource(Res.string.social_load_more)) { if (!state.isRefreshing) onLoadMore() }
            }
        }
    }
}

@Composable
private fun FeedFilters(
    state: SocialHomeState,
    onSelectKind: (String?) -> Unit,
    onRetry: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterPill(stringResource(Res.string.social_all), state.kind == null) { onSelectKind(null) }
            FilterPill(stringResource(Res.string.social_kind_social), state.kind == "social") { onSelectKind("social") }
            FilterPill(stringResource(Res.string.social_kind_sport), state.kind == "sport") { onSelectKind("sport") }
        }
        if (state.isRefreshing) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = GatePalette.textSecondary, trackColor = GatePalette.glass)
        if (state.loadError != null && state.activities.isNotEmpty()) SocialLoadError(state.loadError, onRetry)
    }
}

@Composable
private fun MineList(
    state: SocialHomeState,
    onOpenActivity: (String) -> Unit,
    onOpenChat: (String) -> Unit,
    onRetry: () -> Unit
) {
    val mine = state.mine
    when {
        mine == null && state.mineLoading -> LoadingLine()
        mine == null -> CenteredState(state.mineError?.asString() ?: stringResource(Res.string.social_yuklenemedi),
            stringResource(Res.string.social_retry), onRetry)
        mine.organized.isEmpty() && mine.joined.isEmpty() -> ClosetEmptyState(
            Icons.Outlined.EventAvailable, stringResource(Res.string.social_mine_empty_title), stringResource(Res.string.social_mine_empty_text)
        )
        else -> {
            val opened = mine.organized.filter { it.isUpcoming }.sortedBy { it.startsAt }
            val going = mine.joined.filter { it.activity.isUpcoming && it.status == "accepted" }.sortedBy { it.activity.startsAt }
            val asked = mine.joined.filter { it.activity.isUpcoming && it.status != "accepted" }.sortedBy { it.activity.startsAt }
            val past = mine.organized.filterNot { it.isUpcoming }.map { it to null } +
                mine.joined.filterNot { it.activity.isUpcoming }.map { it.activity to it }
            var showPast by rememberSaveable { mutableStateOf(false) }
            LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 110.dp), modifier = Modifier.fillMaxSize()) {
                if (opened.isNotEmpty()) {
                    item(key = "h-opened") { SettingsSectionLabel(stringResource(Res.string.social_mine_opened), Modifier.padding(top = 0.dp)) }
                    item(key = "g-opened") {
                        SettingsGroup {
                            opened.forEachIndexed { index, activity ->
                                SocialActivityRow(
                                    activity,
                                    status = if (activity.pendingCount > 0) stringResource(Res.string.social_new_requests, activity.pendingCount)
                                    else stringResource(Res.string.social_joined_count, activity.acceptedCount, activity.capacity),
                                    statusColor = if (activity.pendingCount > 0) GatePalette.warning else GatePalette.success,
                                    onClick = { onOpenActivity(activity.id) }
                                ) { Icon(Icons.Rounded.ChevronRight, null, tint = GatePalette.textSecondary, modifier = Modifier.size(20.dp)) }
                                if (index < opened.lastIndex) SettingsHairline(inset = 68.dp)
                            }
                        }
                    }
                }
                if (going.isNotEmpty()) {
                    item(key = "h-going") { SettingsSectionLabel(stringResource(Res.string.social_mine_going)) }
                    item(key = "g-going") {
                        SettingsGroup {
                            going.forEachIndexed { index, joined ->
                                SocialActivityRow(joined.activity, status = null, statusColor = GatePalette.textSecondary, onClick = { onOpenActivity(joined.activity.id) }) {
                                    joined.conversationId?.let { id ->
                                        GlassCircle(Icons.Outlined.ChatBubbleOutline, stringResource(Res.string.social_write_message), { onOpenChat(id) }, size = 36.dp)
                                    }
                                }
                                if (index < going.lastIndex) SettingsHairline(inset = 68.dp)
                            }
                        }
                    }
                }
                if (asked.isNotEmpty()) {
                    item(key = "h-asked") { SettingsSectionLabel(stringResource(Res.string.social_mine_requests)) }
                    item(key = "g-asked") {
                        SettingsGroup {
                            asked.forEachIndexed { index, joined ->
                                val (label, color) = requestStatus(joined.status)
                                SocialActivityRow(joined.activity, label, color, onClick = { onOpenActivity(joined.activity.id) })
                                if (index < asked.lastIndex) SettingsHairline(inset = 68.dp)
                            }
                        }
                    }
                }
                if (past.isNotEmpty()) {
                    item(key = "past") {
                        com.good4.community.ShowMoreLine(stringResource(if (showPast) Res.string.social_hide_past else Res.string.social_show_past)) { showPast = !showPast }
                    }
                    if (showPast) item(key = "g-past") {
                        SettingsGroup {
                            past.forEachIndexed { index, (activity, _) ->
                                SocialActivityRow(activity, activityStatus(activity.status), GatePalette.textSecondary, onClick = { onOpenActivity(activity.id) })
                                if (index < past.lastIndex) SettingsHairline(inset = 68.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SocialLoadError(error: UiText, onRetry: () -> Unit) {
    Box(Modifier.padding(horizontal = 20.dp)) { ErrorLine(error.asString(), onRetry) }
}

@Composable
internal fun requestStatus(status: String): Pair<String, Color> = when (status) {
    "pending" -> stringResource(Res.string.social_waiting_answer) to GatePalette.warning
    "accepted" -> stringResource(Res.string.social_accepted) to GatePalette.success
    "withdrawn" -> stringResource(Res.string.social_withdrawn) to GatePalette.textSecondary
    else -> stringResource(Res.string.social_no_spot) to GatePalette.textSecondary
}

@Composable
internal fun activityStatus(status: String): String = when (status) {
    "cancelled" -> stringResource(Res.string.social_status_cancelled)
    "removed" -> stringResource(Res.string.social_status_removed)
    else -> stringResource(Res.string.social_status_ended)
}
