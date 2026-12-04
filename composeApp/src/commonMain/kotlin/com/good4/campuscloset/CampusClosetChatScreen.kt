package com.good4.campuscloset

import com.good4.core.presentation.components.Good4LoadingState

import com.good4.core.presentation.components.StandardButtonLoadingIndicatorSize
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.good4.core.presentation.*
import com.good4.core.presentation.components.Good4Scaffold
import com.good4.core.presentation.components.Good4TopBar
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import com.good4.community.DarkPageSystemBars
import com.good4.community.GateActionSheet
import com.good4.community.GateConfirm
import com.good4.community.GateType
import com.good4.community.GlassCircle
import com.good4.community.LoadingLine
import com.good4.community.ProvideGateType
import com.good4.community.SheetAction
import com.good4.core.presentation.components.SettingsGroup
import com.good4.core.presentation.components.SettingsHairline
import org.koin.compose.viewmodel.koinViewModel

private val MEETING_POINTS = listOf(Res.string.campus_closet_merkez_kutuphane, Res.string.campus_closet_olbia_carsisi, Res.string.campus_closet_merkezi_yemekhane)

@Composable
fun CampusClosetChatScreen(
    conversationId: String,
    onBack: () -> Unit,
    onOpenListing: (String) -> Unit,
    viewModel: CampusClosetChatViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(conversationId) { viewModel.load(conversationId) }
    LifecycleResumeEffect(conversationId) {
        viewModel.startPolling()
        onPauseOrDispose { viewModel.stopPolling() }
    }
    CampusClosetChatContent(
        conversationId, state, onBack, onOpenListing,
        onDraftChange = viewModel::setDraft,
        onMeetingPoint = viewModel::appendMeetingPoint,
        onSend = viewModel::send,
        onOffer = viewModel::sendOffer,
        onRespondOffer = viewModel::respondOffer,
        onReport = viewModel::report,
        onBlock = viewModel::block,
        onUnblock = viewModel::unblock
    )
}

/**
 * A buyer–seller chat in the event pages' language: a quiet bar with the other person, the listing as a
 * thin strip under it, ink bubbles for you and glass ones for them, offers as their own small cards,
 * and a composer with meeting-place pills. Pure UI.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CampusClosetChatContent(
    conversationId: String,
    state: CampusClosetChatState,
    onBack: () -> Unit,
    onOpenListing: (String) -> Unit,
    onDraftChange: (String) -> Unit,
    onMeetingPoint: (String) -> Unit,
    onSend: () -> Unit,
    onOffer: (Int) -> Unit,
    onRespondOffer: (Boolean) -> Unit,
    onReport: (String, String) -> Unit,
    onBlock: () -> Unit,
    onUnblock: () -> Unit = {}
) {
    val conversation = state.conversation
    var menuOpen by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    var offering by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val listingId = conversationId.substringBefore('_')
    LaunchedEffect(state.messages.size, state.isNew) {
        if (state.messages.isNotEmpty()) {
            // The safety note and optional introduction precede the messages.
            listState.animateScrollToItem(state.messages.size + if (state.isNew) 1 else 0)
        }
    }
    if (GatePalette.isDark) DarkPageSystemBars()
    ProvideGateType {
        Box(Modifier.fillMaxSize().background(GatePalette.background)) {
            Column(Modifier.fillMaxSize().imePadding()) {
                // Bar: back, who you are talking to, more.
                Box(Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 16.dp)) {
                    GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.campus_closet_back), onBack, Modifier.align(Alignment.CenterStart), size = 40.dp)
                    Row(Modifier.align(Alignment.Center).padding(horizontal = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                        conversation?.let { ClosetAvatar(it.otherName, Modifier.size(32.dp)) }
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(conversation?.otherName ?: stringResource(Res.string.campus_closet_sohbet), color = GatePalette.textPrimary, style = GateType.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            conversation?.let {
                                Text(stringResource(if (it.isSeller) Res.string.campus_closet_alici else Res.string.campus_closet_satici), color = GatePalette.textSecondary, style = GateType.caption.copy(fontWeight = FontWeight.Normal))
                            }
                        }
                    }
                    GlassCircle(Icons.Rounded.MoreHoriz, stringResource(Res.string.campus_closet_other), { menuOpen = true }, Modifier.align(Alignment.CenterEnd), size = 40.dp)
                }
                if (!state.isLoading && state.loadError == null) ChatListingSummary(conversation, onOpen = { onOpenListing(listingId) })
                Box(Modifier.fillMaxWidth().height(0.5.dp).background(GatePalette.stroke))

                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        state.isLoading -> LoadingLine()
                        state.loadError != null -> CenteredState(state.loadError, stringResource(Res.string.campus_closet_geri_don), onBack)
                        else -> LazyColumn(
                            state = listState, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()
                        ) {
                            item(key = "safety") {
                                Row(
                                    Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(14.dp)).background(GatePalette.glass).padding(12.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Icon(Icons.Outlined.Shield, null, tint = GatePalette.success, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Text(stringResource(Res.string.campus_closet_kampuste_kalabalik_bir_yerde_bulusun_urunu_gormeden_odeme_yapmayin), color = GatePalette.textSecondary, style = GateType.caption.copy(fontWeight = FontWeight.Normal, fontSize = 12.5.sp, lineHeight = 17.sp))
                                }
                            }
                            if (state.isNew) item(key = "intro") {
                                Text(
                                    stringResource(Res.string.campus_closet_saticiya_ilk_mesajini_yaz_urunun_durumu_bulusma_yeri_ve),
                                    color = GatePalette.textSecondary, style = GateType.meta, textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                                )
                            }
                            itemsIndexed(state.messages, key = { _, it -> it.id }) { index, message ->
                                val next = state.messages.getOrNull(index + 1)
                                MessageBubble(
                                    message,
                                    // Time once under each run of messages from the same side.
                                    showTime = next == null || next.mine != message.mine || next.type != message.type,
                                    canRespond = conversation?.isSeller == true && conversation.status == "open" && message.type == "offer" && conversation.offer?.status == "pending" && message.id == state.messages.lastOrNull { it.type == "offer" }?.id,
                                    busy = state.sending, onRespond = onRespondOffer
                                )
                            }
                        }
                    }
                }

                state.info?.let { MarketNotice(it, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
                state.error?.let { Text(it.asString(), color = GatePalette.error, style = GateType.caption, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) }
                if (!state.isLoading && state.loadError == null) {
                    Composer(
                        state,
                        canOffer = conversation?.isSeller != true && conversation?.offer?.status != "pending" && (conversation?.listingPrice ?: 1) > 0,
                        onDraftChange, onMeetingPoint, onSend, onOffer = { offering = true },
                        onUnblock = onUnblock
                    )
                }
            }

            GateActionSheet(
                visible = menuOpen,
                title = conversation?.otherName ?: stringResource(Res.string.campus_closet_sohbet),
                actions = buildList {
                    add(SheetAction(Icons.Outlined.Sell, stringResource(Res.string.campus_closet_ilani_goruntule)) { onOpenListing(listingId) })
                    if (conversation != null) {
                        add(SheetAction(Icons.Outlined.Flag, stringResource(Res.string.campus_closet_report)) { reporting = true })
                        if (conversation.blockedByMe) add(SheetAction(Icons.Outlined.Block, stringResource(Res.string.campus_closet_engeli_kaldir), onClick = onUnblock))
                        else if (conversation.status != "blocked") add(SheetAction(Icons.Outlined.Block, stringResource(Res.string.campus_closet_kullaniciyi_engelle), destructive = true) { confirmBlock = true })
                    }
                },
                cancelLabel = stringResource(Res.string.campus_closet_cancel),
                onDismiss = { menuOpen = false },
            )
            GateConfirm(
                visible = confirmBlock,
                title = stringResource(Res.string.campus_closet_kullanici_engellensin_mi),
                message = stringResource(Res.string.campus_closet_bu_kisi_sana_artik_mesaj_gonderemez_ve_ilanlari_sana),
                confirmLabel = stringResource(Res.string.campus_closet_engelle),
                cancelLabel = stringResource(Res.string.campus_closet_cancel),
                destructive = true, onConfirm = onBlock, onDismiss = { confirmBlock = false },
            )
        }
    }
    if (reporting) {
        ReportDialog(stringResource(Res.string.campus_closet_konusmayi_sikayet_et), onDismiss = { reporting = false }, onSubmit = { reason, note -> reporting = false; onReport(reason, note) })
    }
    if (offering) {
        ModalBottomSheet(
            onDismissRequest = { offering = false }, containerColor = GatePalette.background,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            ProvideGateType {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                    Text(stringResource(Res.string.campus_closet_teklif_ver), color = GatePalette.textPrimary, style = GateType.title, modifier = Modifier.padding(horizontal = 4.dp))
                    Text(stringResource(Res.string.campus_closet_ilan_fiyati_uzerinden_indirim_sec), color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 16.dp))
                    SettingsGroup {
                        CampusClosetLimits.OFFER_PERCENTS.forEachIndexed { index, percent ->
                            Row(
                                Modifier.fillMaxWidth().clickable { offering = false; onOffer(percent) }.padding(horizontal = 16.dp, vertical = 15.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(stringResource(Res.string.campus_closet_indirim, percent), color = GatePalette.textPrimary, style = GateType.body, modifier = Modifier.weight(1f))
                                conversation?.let { Text(formatPrice(offerPrice(it.listingPrice, percent)), color = GatePalette.textPrimary, style = GateType.body.copy(fontWeight = FontWeight.SemiBold)) }
                            }
                            if (index < CampusClosetLimits.OFFER_PERCENTS.lastIndex) SettingsHairline()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatListingSummary(conversation: MarketConversation?, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ListingPhoto(conversation?.listingThumbUrl, Modifier.size(44.dp).clip(RoundedCornerShape(11.dp)), iconSize = 20)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                conversation?.listingTitle?.ifBlank { stringResource(Res.string.campus_closet_kampus_ilani) } ?: stringResource(Res.string.campus_closet_kampus_ilani),
                color = GatePalette.textPrimary, style = GateType.meta.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(conversation?.let { formatPrice(it.listingPrice) } ?: stringResource(Res.string.campus_closet_fiyati_ilanda_gor), color = GatePalette.textSecondary, style = GateType.caption)
        }
        Text(stringResource(Res.string.campus_closet_ilana_git), color = GatePalette.textSecondary, style = GateType.caption)
        Icon(Icons.Rounded.ChevronRight, null, tint = GatePalette.textSecondary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun MessageBubble(message: MarketMessage, showTime: Boolean, canRespond: Boolean, busy: Boolean, onRespond: (Boolean) -> Unit) {
    if (message.type == "offerResponse") {
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            Text(
                message.text, color = GatePalette.textSecondary, style = GateType.caption, textAlign = TextAlign.Center,
                modifier = Modifier.clip(CircleShape).background(GatePalette.glass).padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        return
    }
    val isOffer = message.type == "offer"
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (message.mine) Alignment.End else Alignment.Start) {
        if (isOffer) {
            val shape = RoundedCornerShape(18.dp)
            Column(
                Modifier.widthIn(max = 280.dp).clip(shape).background(GatePalette.dock).border(1.dp, GatePalette.warning.copy(alpha = 0.45f), shape).padding(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.LocalOffer, null, tint = GatePalette.warning, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(Res.string.campus_closet_teklif, message.offerPercent?.let { stringResource(Res.string.campus_closet_offer_discount_detail, it) } ?: ""),
                        color = GatePalette.warning, style = GateType.label,
                    )
                }
                message.offerPrice?.let { Text(formatPrice(it), color = GatePalette.textPrimary, style = GateType.figure(26.sp), modifier = Modifier.padding(top = 8.dp)) }
                if (message.text.isNotBlank()) Text(message.text, color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 4.dp))
                if (canRespond) {
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            Modifier.weight(1f).height(40.dp).clip(CircleShape).background(GatePalette.glassStrong).clickable(enabled = !busy) { onRespond(false) },
                            contentAlignment = Alignment.Center,
                        ) { Text(stringResource(Res.string.campus_closet_reddet), color = GatePalette.textPrimary, style = GateType.label.copy(fontSize = 14.sp)) }
                        Box(
                            Modifier.weight(1f).height(40.dp).clip(CircleShape).background(GatePalette.textPrimary).clickable(enabled = !busy) { onRespond(true) },
                            contentAlignment = Alignment.Center,
                        ) { Text(stringResource(Res.string.campus_closet_kabul_et), color = GatePalette.background, style = GateType.label.copy(fontSize = 14.sp)) }
                    }
                }
            }
        } else {
            Text(
                message.text,
                color = if (message.mine) GatePalette.background else GatePalette.textPrimary,
                style = GateType.body.copy(fontWeight = FontWeight.Normal, lineHeight = 21.sp),
                modifier = Modifier.widthIn(max = 290.dp)
                    .clip(RoundedCornerShape(20.dp, 20.dp, if (message.mine) 6.dp else 20.dp, if (message.mine) 20.dp else 6.dp))
                    .background(if (message.mine) GatePalette.textPrimary else GatePalette.glassStrong)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
        if (showTime) Text(
            formatMarketTime(message.createdAt), color = GatePalette.textSecondary, style = GateType.caption.copy(fontSize = 11.sp, fontWeight = FontWeight.Normal),
            modifier = Modifier.padding(top = 4.dp, bottom = 6.dp, start = 6.dp, end = 6.dp),
        )
    }
}

@Composable
private fun Composer(
    state: CampusClosetChatState,
    canOffer: Boolean,
    onDraftChange: (String) -> Unit,
    onMeetingPoint: (String) -> Unit,
    onSend: () -> Unit,
    onOffer: () -> Unit,
    onUnblock: () -> Unit = {}
) {
    val conversation = state.conversation
    val blocked = conversation?.status == "blocked"
    Column(Modifier.fillMaxWidth().background(GatePalette.background)) {
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(GatePalette.stroke))
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 10.dp)) {
            when {
                blocked && conversation?.blockedByMe == true -> Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(Res.string.campus_closet_bu_kullaniciyi_engelledin), color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.weight(1f))
                    Text(
                        stringResource(Res.string.campus_closet_engeli_kaldir), color = GatePalette.textPrimary, style = GateType.label,
                        modifier = Modifier.clip(CircleShape).background(GatePalette.glassStrong).clickable(enabled = !state.sending, onClick = onUnblock).padding(horizontal = 14.dp, vertical = 9.dp),
                    )
                }
                blocked -> Text(stringResource(Res.string.campus_closet_bu_konusmaya_mesaj_gonderilemiyor), color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                else -> {
                    if (state.draft.isBlank()) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MEETING_POINTS.forEach { pointResource ->
                                val point = stringResource(pointResource)
                                Row(
                                    Modifier.height(32.dp).clip(CircleShape).background(GatePalette.glass).border(0.5.dp, GatePalette.stroke, CircleShape)
                                        .clickable { onMeetingPoint(point) }.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Outlined.LocationOn, null, tint = GatePalette.textSecondary, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(point, color = GatePalette.textPrimary, style = GateType.caption)
                                }
                            }
                        }
                    }
                    Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (canOffer) GlassCircle(Icons.Outlined.LocalOffer, stringResource(Res.string.campus_closet_teklif_ver), { if (!state.sending) onOffer() }, size = 42.dp)
                        Box(
                            Modifier.weight(1f).heightIn(min = 42.dp).clip(RoundedCornerShape(21.dp)).background(GatePalette.glass)
                                .border(0.5.dp, GatePalette.stroke, RoundedCornerShape(21.dp)).padding(horizontal = 16.dp, vertical = 10.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (state.draft.isEmpty()) Text(stringResource(Res.string.campus_closet_mesaj_yaz), color = GatePalette.textSecondary, style = GateType.body.copy(fontWeight = FontWeight.Normal))
                            BasicTextField(
                                value = state.draft, onValueChange = onDraftChange, maxLines = 4,
                                textStyle = GateType.body.copy(color = GatePalette.textPrimary, fontWeight = FontWeight.Normal),
                                cursorBrush = SolidColor(GatePalette.textPrimary), modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        val canSend = state.draft.isNotBlank() && !state.sending
                        Box(
                            Modifier.size(42.dp).clip(CircleShape).background(if (canSend) GatePalette.textPrimary else GatePalette.glassStrong)
                                .clickable(enabled = canSend, onClick = onSend),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (state.sending) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = GatePalette.textSecondary)
                            else Icon(Icons.Rounded.ArrowUpward, stringResource(Res.string.campus_closet_gonder), tint = if (canSend) GatePalette.background else GatePalette.textSecondary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}
