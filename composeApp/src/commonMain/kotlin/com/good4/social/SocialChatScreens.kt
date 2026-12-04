package com.good4.social

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.good4.campuscloset.CenteredState
import com.good4.campuscloset.ClosetEmptyState
import com.good4.campuscloset.MarketNotice
import com.good4.campuscloset.ReportDialog
import com.good4.campuscloset.formatMarketTime
import com.good4.campuscloset.formatRelativeTime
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
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SocialInboxScreen(
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit,
    viewModel: SocialInboxViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.load()
        onPauseOrDispose { }
    }
    SocialInboxContent(state, onBack, onOpenChat, viewModel::load)
}

/** Conversations in one grouped list: poster thumb, who, which activity, the last line and an unread count. Pure UI. */
@Composable
internal fun SocialInboxContent(state: SocialInboxState, onBack: () -> Unit, onOpenChat: (String) -> Unit, onRetry: () -> Unit) {
    if (GatePalette.isDark) DarkPageSystemBars()
    ProvideGateType {
        Box(Modifier.fillMaxSize().background(GatePalette.background)) {
            val inbox = state.inbox
            Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 56.dp)) {
                when {
                    state.isLoading -> LoadingLine()
                    inbox == null -> CenteredState(state.loadError?.asString() ?: stringResource(Res.string.social_yuklenemedi),
                        stringResource(Res.string.social_retry), onRetry)
                    inbox.conversations.isEmpty() -> ClosetEmptyState(Icons.Outlined.ChatBubbleOutline,
                        stringResource(Res.string.social_inbox_empty_title), stringResource(Res.string.social_inbox_empty_text))
                    else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 32.dp)) {
                        SettingsGroup {
                            inbox.conversations.forEachIndexed { index, conversation ->
                                InboxRow(conversation) { onOpenChat(conversation.id) }
                                if (index < inbox.conversations.lastIndex) SettingsHairline(inset = 72.dp)
                            }
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().background(GatePalette.background).statusBarsPadding().height(56.dp).padding(horizontal = 20.dp)) {
                GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.social_back), onBack, Modifier.align(Alignment.CenterStart), size = 40.dp)
                Text(stringResource(Res.string.social_mesajlar), color = GatePalette.textPrimary, style = GateType.headline, modifier = Modifier.align(Alignment.Center))
            }
        }
    }
}

@Composable
private fun InboxRow(conversation: SocialConversation, onClick: () -> Unit) {
    val unread = conversation.unread > 0
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SocialActivityPoster(conversation.activityType, conversation.activityKind, Modifier.width(44.dp).height(55.dp).clip(RoundedCornerShape(10.dp)))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(conversation.otherName, color = GatePalette.textPrimary, style = GateType.body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(formatRelativeTime(conversation.lastMessageAt), color = GatePalette.textSecondary, style = GateType.caption.copy(fontWeight = FontWeight.Normal))
            }
            Text(conversation.activityTitle, color = GatePalette.textSecondary, style = GateType.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    conversation.lastMessageText, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    color = if (unread) GatePalette.textPrimary else GatePalette.textSecondary,
                    style = GateType.meta.copy(fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal),
                )
                if (unread) Text(
                    conversation.unread.coerceAtMost(99).toString(), color = GatePalette.background, style = GateType.caption,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(start = 8.dp).clip(CircleShape).background(GatePalette.textPrimary).widthIn(min = 20.dp).padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
fun SocialChatScreen(
    conversationId: String,
    onBack: () -> Unit,
    onOpenActivity: (String) -> Unit,
    viewModel: SocialChatViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(conversationId) { viewModel.load(conversationId) }
    LifecycleResumeEffect(conversationId) {
        viewModel.startPolling()
        onPauseOrDispose { viewModel.stopPolling() }
    }
    SocialChatContent(state, onBack, onOpenActivity, viewModel::setDraft, viewModel::send, viewModel::report, viewModel::block, viewModel::unblock)
}

/**
 * One conversation in the closet chat's language: who and which activity in the bar (the activity opens on
 * tap), ink bubbles for mine, glass for theirs, the time once per run, and a glass composer. Pure UI.
 */
@Composable
internal fun SocialChatContent(
    state: SocialChatState,
    onBack: () -> Unit,
    onOpenActivity: (String) -> Unit,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onReport: (String, String) -> Unit,
    onBlock: () -> Unit,
    onUnblock: () -> Unit
) {
    val conversation = state.conversation
    var menuOpen by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) listState.animateScrollToItem(state.messages.lastIndex)
    }
    if (GatePalette.isDark) DarkPageSystemBars()
    ProvideGateType {
        Box(Modifier.fillMaxSize().background(GatePalette.background)) {
            Column(Modifier.fillMaxSize().imePadding()) {
                ChatBar(conversation, onBack, onOpenActivity, onMenu = { menuOpen = true })
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        state.isLoading -> LoadingLine()
                        state.loadError != null -> CenteredState(state.loadError.asString(), stringResource(Res.string.social_geri_don), onBack)
                        else -> LazyColumn(
                            state = listState, modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        ) {
                            itemsIndexed(state.messages, key = { _, it -> it.id }) { index, message ->
                                val next = state.messages.getOrNull(index + 1)
                                val previous = state.messages.getOrNull(index - 1)
                                // A run is consecutive messages from the same side; the time shows once, under its last bubble.
                                val endsRun = next == null || next.mine != message.mine || next.type == "system"
                                val startsRun = previous == null || previous.mine != message.mine || previous.type == "system"
                                Bubble(message, showTime = endsRun, Modifier.padding(top = if (startsRun && index > 0) 12.dp else 3.dp))
                            }
                        }
                    }
                }
                state.info?.let { MarketNotice(it, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
                state.error?.let { Text(it.asString(), color = GatePalette.error, style = GateType.caption, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) }
                if (conversation != null) Composer(state, conversation, onDraftChange, onSend, onUnblock)
            }
            if (conversation != null) {
                GateActionSheet(
                    visible = menuOpen,
                    title = conversation.otherName,
                    actions = buildList {
                        add(SheetAction(Icons.Outlined.Event, stringResource(Res.string.social_see_activity)) { onOpenActivity(conversation.activityId) })
                        add(SheetAction(Icons.Outlined.Flag, stringResource(Res.string.social_report)) { reporting = true })
                        if (conversation.blockedByMe) add(SheetAction(Icons.Outlined.LockOpen, stringResource(Res.string.social_engeli_kaldir)) { onUnblock() })
                        else if (conversation.status != "blocked") add(SheetAction(Icons.Outlined.Block, stringResource(Res.string.social_kullaniciyi_engelle), destructive = true) { confirmBlock = true })
                    },
                    cancelLabel = stringResource(Res.string.social_cancel),
                    onDismiss = { menuOpen = false },
                )
            }
            GateConfirm(
                visible = confirmBlock,
                title = stringResource(Res.string.social_kullanici_engellensin_mi),
                message = stringResource(Res.string.social_block_text),
                confirmLabel = stringResource(Res.string.social_engelle),
                cancelLabel = stringResource(Res.string.social_cancel),
                destructive = true, onConfirm = { confirmBlock = false; onBlock() }, onDismiss = { confirmBlock = false },
            )
        }
    }
    if (reporting) {
        ReportDialog(stringResource(Res.string.social_konusmayi_sikayet_et), onDismiss = { reporting = false },
            onSubmit = { reason, note -> reporting = false; onReport(reason, note) }, reasons = SOCIAL_REPORT_REASONS)
    }
}

@Composable
private fun ChatBar(conversation: SocialConversation?, onBack: () -> Unit, onOpenActivity: (String) -> Unit, onMenu: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(GatePalette.background).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.social_back), onBack, size = 40.dp)
            Spacer(Modifier.width(12.dp))
            conversation?.let { SocialAvatar(it.otherName, it.otherPhotoUrl, size = 38.dp); Spacer(Modifier.width(10.dp)) }
            Column(Modifier.weight(1f)) {
                Text(conversation?.otherName ?: stringResource(Res.string.social_sohbet), color = GatePalette.textPrimary, style = GateType.body,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                conversation?.let {
                    Text(it.activityTitle, color = GatePalette.textSecondary, style = GateType.caption.copy(fontWeight = FontWeight.Normal),
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.clickable { onOpenActivity(it.activityId) })
                }
            }
            if (conversation != null) GlassCircle(Icons.Outlined.MoreHoriz, stringResource(Res.string.social_other), onMenu, size = 40.dp)
        }
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(GatePalette.stroke))
    }
}

@Composable
private fun Bubble(message: SocialMessage, showTime: Boolean, modifier: Modifier) {
    if (message.type == "system") {
        Box(modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
            Text(
                message.text, color = GatePalette.textSecondary, style = GateType.caption, textAlign = TextAlign.Center,
                modifier = Modifier.clip(CircleShape).background(GatePalette.glass).padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        return
    }
    val mine = message.mine
    Column(modifier.fillMaxWidth(), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
        Text(
            message.text, color = if (mine) GatePalette.background else GatePalette.textPrimary,
            style = GateType.body.copy(fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 21.sp),
            modifier = Modifier.widthIn(max = 290.dp).clip(RoundedCornerShape(20.dp))
                .background(if (mine) GatePalette.textPrimary else GatePalette.glassStrong).padding(horizontal = 14.dp, vertical = 10.dp),
        )
        if (showTime) Text(
            formatMarketTime(message.createdAt), color = GatePalette.textSecondary, style = GateType.caption.copy(fontWeight = FontWeight.Normal, fontSize = 11.sp),
            modifier = Modifier.padding(top = 4.dp, start = 6.dp, end = 6.dp),
        )
    }
}

@Composable
private fun Composer(state: SocialChatState, conversation: SocialConversation, onDraftChange: (String) -> Unit, onSend: () -> Unit, onUnblock: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(GatePalette.background)) {
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(GatePalette.stroke))
        Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
            when {
                conversation.blockedByMe -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(Res.string.social_bu_kullaniciyi_engelledin), color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.weight(1f))
                    Text(
                        stringResource(Res.string.social_engeli_kaldir), color = GatePalette.textPrimary, style = GateType.label,
                        modifier = Modifier.clip(CircleShape).background(GatePalette.glassStrong).clickable(enabled = !state.sending, onClick = onUnblock)
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    )
                }
                conversation.readOnly -> Text(stringResource(Res.string.social_chat_closed), color = GatePalette.textSecondary, style = GateType.meta,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                else -> Row(verticalAlignment = Alignment.Bottom) {
                    Box(
                        Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).background(GatePalette.glass)
                            .border(0.5.dp, GatePalette.stroke, RoundedCornerShape(22.dp)).padding(horizontal = 16.dp, vertical = 11.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (state.draft.isEmpty()) Text(stringResource(Res.string.social_mesaj_yaz), color = GatePalette.textSecondary, style = GateType.meta.copy(fontSize = 15.sp))
                        BasicTextField(
                            value = state.draft, onValueChange = onDraftChange, maxLines = 4,
                            textStyle = GateType.meta.copy(color = GatePalette.textPrimary, fontSize = 15.sp, lineHeight = 20.sp),
                            cursorBrush = SolidColor(GatePalette.textPrimary), modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    val canSend = state.draft.isNotBlank() && !state.sending
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(if (canSend || state.sending) GatePalette.textPrimary else GatePalette.glassStrong)
                            .clickable(enabled = canSend, onClick = onSend),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (state.sending) CircularProgressIndicator(color = GatePalette.background, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        else Icon(
                            Icons.AutoMirrored.Rounded.Send, stringResource(Res.string.social_gonder), modifier = Modifier.size(19.dp).alpha(if (canSend) 1f else 0.5f),
                            tint = if (canSend) GatePalette.background else GatePalette.textSecondary,
                        )
                    }
                }
            }
        }
    }
}

