package com.good4.campuscloset

import com.good4.core.presentation.components.Good4LoadingState

import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import org.koin.compose.viewmodel.koinViewModel

/** The closet's list pages: solid bar with back, the page name and optional actions; content under it. */
@Composable
private fun ListScaffold(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable BoxScope.() -> Unit
) {
    if (GatePalette.isDark) com.good4.community.DarkPageSystemBars()
    com.good4.community.ProvideGateType {
        Box(Modifier.fillMaxSize().background(GatePalette.background)) {
            Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 56.dp)) { content() }
            Row(
                Modifier.fillMaxWidth().background(GatePalette.background).statusBarsPadding().height(56.dp).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                com.good4.community.GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.campus_closet_back), onBack, size = 40.dp)
                Spacer(Modifier.width(14.dp))
                Text(title, color = GatePalette.textPrimary, style = com.good4.community.GateType.title.copy(fontSize = 22.sp, lineHeight = 26.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                actions()
            }
        }
    }
}

@Composable
fun CampusClosetMyListingsScreen(
    onBack: () -> Unit,
    onOpenListing: (String) -> Unit,
    viewModel: CampusClosetMyListingsViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) { viewModel.load(); onPauseOrDispose { } }
    CampusClosetMyListingsContent(state, onBack, onOpenListing, viewModel::load, viewModel::updateStatus,
        onRenew = viewModel::renew, onEditPrice = viewModel::beginPriceEdit, onPriceChange = viewModel::setEditPrice,
        onFreeChange = viewModel::setEditFree, onDismissPrice = viewModel::dismissPriceEdit, onSavePrice = viewModel::savePriceEdit)
}

@Composable
internal fun CampusClosetMyListingsContent(
    state: CampusClosetMyListingsState,
    onBack: () -> Unit,
    onOpenListing: (String) -> Unit,
    onRetry: () -> Unit,
    onUpdateStatus: (String, String) -> Unit,
    onRenew: (String) -> Unit = {},
    onEditPrice: (MarketListing) -> Unit = {},
    onPriceChange: (String) -> Unit = {},
    onFreeChange: (Boolean) -> Unit = {},
    onDismissPrice: () -> Unit = {},
    onSavePrice: () -> Unit = {}
) {
    var listingToRemove by remember { mutableStateOf<MarketListing?>(null) }
    ListScaffold(stringResource(Res.string.campus_closet_ilanlarim), onBack) {
        when {
            state.isLoading -> com.good4.community.LoadingLine()
            state.loadError != null -> CenteredState(state.loadError, stringResource(Res.string.campus_closet_retry), onRetry)
            state.listings.isEmpty() -> ClosetEmptyState(Icons.Outlined.Inventory2, stringResource(Res.string.campus_closet_dolabin_henuz_bos), stringResource(Res.string.campus_closet_ilk_ilanini_paylas_artik_kullanmadigin_urunler_kampuste_yeni_birine))
            else -> LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item(key = "header") {
                    Text(stringResource(Res.string.campus_closet_ilanlarinin_durumunu_buradan_takip_et), color = GatePalette.textSecondary, style = com.good4.community.GateType.meta, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
                }
                state.message?.let { message -> item(key = "message") { MarketNotice(message, color = GatePalette.error) } }
                items(state.listings, key = { it.id }) { listing ->
                    MyListingCard(listing, state.busyId == listing.id, { onOpenListing(listing.id) }) { action ->
                        when (action) {
                            "remove" -> listingToRemove = listing
                            "editPrice" -> onEditPrice(listing)
                            "renew" -> onRenew(listing.id)
                            else -> onUpdateStatus(listing.id, action)
                        }
                    }
                }
            }
        }
    }
    state.priceEdit?.let { draft ->
        PriceEditDialog(draft, onPriceChange, onFreeChange, onDismissPrice, onSavePrice)
    }
    listingToRemove?.let { listing ->
        RemoveListingDialog(
            listingTitle = listing.title,
            onDismiss = { listingToRemove = null },
            onConfirm = {
                listingToRemove = null
                onUpdateStatus(listing.id, "remove")
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MyListingCard(listing: MarketListing, busy: Boolean, onOpen: () -> Unit, onAction: (String) -> Unit) {
    val now = kotlinx.datetime.Clock.System.now().toEpochMilliseconds()
    com.good4.core.presentation.components.SettingsGroup {
        Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            ListingPhoto(listing.photos.firstOrNull()?.thumbUrl, Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)), listing.category, iconSize = 28)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(listing.title, color = GatePalette.textPrimary, style = com.good4.community.GateType.body.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(formatPrice(listing.price), color = if (listing.price == 0) GatePalette.success else GatePalette.textPrimary, style = com.good4.community.GateType.meta.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.padding(top = 2.dp))
                ListingStatusChip(listing.status, Modifier.padding(top = 6.dp).border(0.5.dp, GatePalette.stroke, CircleShape))
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = GatePalette.textSecondary, modifier = Modifier.size(20.dp))
        }
        val note: Pair<String, androidx.compose.ui.graphics.Color>? = when (listing.status) {
            "published", "reserved" -> listing.daysLeft(now)?.let { days ->
                (if (days == 0) stringResource(Res.string.campus_closet_bugun_yayindan_kalkacak) else stringResource(Res.string.campus_closet_gun_sonra_yayindan_kalkacak, days)) to
                    (if (days <= 3) GatePalette.error else GatePalette.textSecondary)
            }
            "expired" -> (if (listing.renewsLeft > 0) stringResource(Res.string.campus_closet_suresi_doldu_30_gun_daha_yayinda_tutabilirsin) else stringResource(Res.string.campus_closet_suresi_doldu_yeni_ilan_verebilirsin)) to GatePalette.error
            "inactive" -> stringResource(Res.string.campus_closet_inactive_notice) to GatePalette.textSecondary
            "pending" -> stringResource(Res.string.campus_closet_inceleniyor_yaklasik_30_dakika_icinde_yayina_alinir) to GatePalette.textSecondary
            "rejected" -> (listing.rejectReason ?: stringResource(Res.string.campus_closet_ilanin_yayinlanmadi_ayrintilar_icin_ilanini_acabilirsin)) to GatePalette.error
            else -> null
        }
        note?.let { (text, color) ->
            Text(text, color = color, style = com.good4.community.GateType.caption.copy(fontWeight = FontWeight.Normal, fontSize = 12.5.sp, lineHeight = 17.sp), modifier = Modifier.padding(horizontal = 14.dp).padding(bottom = 10.dp))
        }
        com.good4.core.presentation.components.SettingsHairline(inset = 0.dp)
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (listing.canRenew(now)) ListingAction(stringResource(Res.string.campus_closet_30_gun_uzat), !busy) { onAction("renew") }
            if (listing.status in listOf("pending", "published", "reserved")) {
                ListingAction(stringResource(Res.string.campus_closet_edit_price), !busy) { onAction("editPrice") }
            }
            when (listing.status) {
                "published", "reserved" -> {
                    ListingAction(stringResource(Res.string.campus_closet_satildi), !busy) { onAction("markSold") }
                    ListingAction(stringResource(Res.string.campus_closet_yayindan_kaldir), !busy, destructive = true) { onAction("remove") }
                }
                "sold", "expired" -> ListingAction(stringResource(Res.string.campus_closet_yayindan_kaldir), !busy, destructive = true) { onAction("remove") }
                "pending", "rejected" -> ListingAction(stringResource(Res.string.campus_closet_ilani_kaldir), !busy, destructive = true) { onAction("remove") }
            }
            if (busy) CircularProgressIndicator(Modifier.padding(8.dp).size(16.dp), color = GatePalette.textSecondary, strokeWidth = 2.dp)
        }
    }
}

@Composable
private fun ListingAction(label: String, enabled: Boolean, destructive: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.height(32.dp).clip(CircleShape).background(if (destructive) GatePalette.error.copy(alpha = 0.1f) else GatePalette.glassStrong)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = (if (destructive) GatePalette.error else GatePalette.textPrimary).copy(alpha = if (enabled) 1f else 0.45f), style = com.good4.community.GateType.label)
    }
}

@Composable
fun CampusClosetInboxScreen(
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit,
    onOpenBlocked: () -> Unit = {},
    viewModel: CampusClosetInboxViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) { viewModel.load(); onPauseOrDispose { } }
    CampusClosetInboxContent(state, onBack, onOpenChat, viewModel::load, onOpenBlocked)
}

@Composable
internal fun CampusClosetInboxContent(
    state: CampusClosetInboxState,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit,
    onRetry: () -> Unit,
    onOpenBlocked: () -> Unit = {}
) {
    ListScaffold(stringResource(Res.string.campus_closet_mesajlar), onBack, actions = {
        com.good4.community.GlassCircle(Icons.Outlined.Block, stringResource(Res.string.campus_closet_engellediklerin), onOpenBlocked, size = 40.dp)
    }) {
        when {
            state.isLoading -> com.good4.community.LoadingLine()
            state.loadError != null -> CenteredState(state.loadError, stringResource(Res.string.campus_closet_retry), onRetry)
            state.conversations.isEmpty() -> ClosetEmptyState(Icons.AutoMirrored.Outlined.Chat, stringResource(Res.string.campus_closet_konusma_burada_baslar), stringResource(Res.string.campus_closet_begendigin_bir_ilanin_saticisina_yaz_urun_ve_bulusma_ayrintilarini))
            else -> LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp)) {
                item(key = "header") {
                    Text(stringResource(Res.string.campus_closet_kampusteki_konusmalarin), color = GatePalette.textSecondary, style = com.good4.community.GateType.meta, modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))
                }
                item(key = "group") {
                    com.good4.core.presentation.components.SettingsGroup {
                        state.conversations.forEachIndexed { index, conversation ->
                            ConversationCard(conversation) { onOpenChat(conversation.id) }
                            if (index < state.conversations.lastIndex) com.good4.core.presentation.components.SettingsHairline(inset = 72.dp)
                        }
                    }
                }
            }
        }
    }
}

/** One conversation as a list row: who, when, the last line, and which listing it is about. */
@Composable
private fun ConversationCard(conversation: MarketConversation, onClick: () -> Unit) {
    val unread = conversation.unread > 0
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Box {
            ClosetAvatar(conversation.otherName)
            ListingPhoto(
                conversation.listingThumbUrl,
                Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 4.dp).size(22.dp).clip(RoundedCornerShape(6.dp))
                    .border(1.5.dp, GatePalette.dock, RoundedCornerShape(6.dp)),
                iconSize = 12,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    conversation.otherName.ifBlank { stringResource(Res.string.campus_closet_student) }, color = GatePalette.textPrimary,
                    style = com.good4.community.GateType.body.copy(fontSize = 15.sp, fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Medium),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    "  ·  " + stringResource(if (conversation.isSeller) Res.string.campus_closet_alici else Res.string.campus_closet_satici),
                    color = GatePalette.textSecondary, style = com.good4.community.GateType.caption.copy(fontWeight = FontWeight.Normal), maxLines = 1,
                )
                Spacer(Modifier.weight(1f))
                Text(formatMarketTime(conversation.lastMessageAt), color = GatePalette.textSecondary, style = com.good4.community.GateType.caption.copy(fontWeight = FontWeight.Normal))
            }
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    (if (conversation.lastMessageMine) stringResource(Res.string.campus_closet_sen) else "") + conversation.lastMessageText,
                    color = if (unread) GatePalette.textPrimary else GatePalette.textSecondary,
                    style = com.good4.community.GateType.meta.copy(fontWeight = if (unread) FontWeight.Medium else FontWeight.Normal),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                if (unread) Box(
                    Modifier.padding(start = 8.dp).heightIn(min = 18.dp).widthIn(min = 18.dp).clip(CircleShape).background(GatePalette.success).padding(horizontal = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (conversation.unread > 99) stringResource(Res.string.campus_closet_99) else conversation.unread.toString(), color = androidx.compose.ui.graphics.Color.White, style = com.good4.community.GateType.caption.copy(fontSize = 10.5.sp, lineHeight = 12.sp))
                }
            }
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(conversation.listingTitle, color = GatePalette.textSecondary, style = com.good4.community.GateType.caption.copy(fontWeight = FontWeight.Normal), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (conversation.offer?.status == "pending") {
                    Spacer(Modifier.width(8.dp))
                    Row(
                        Modifier.clip(CircleShape).background(GatePalette.warning.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.LocalOffer, null, tint = GatePalette.warning, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(Res.string.campus_closet_teklif_bekliyor), color = GatePalette.warning, style = com.good4.community.GateType.caption.copy(fontSize = 11.sp))
                    }
                }
            }
        }
    }
}

@Composable
fun CampusClosetFavoritesScreen(
    onBack: () -> Unit,
    onOpenListing: (String) -> Unit,
    viewModel: CampusClosetFavoritesViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) { viewModel.load(); onPauseOrDispose { } }
    ListScaffold(stringResource(Res.string.campus_closet_kaydedilenler), onBack) {
        when {
            state.isLoading -> com.good4.community.LoadingLine()
            state.loadError != null -> CenteredState(state.loadError!!, stringResource(Res.string.campus_closet_retry), viewModel::load)
            state.listings.isEmpty() -> ClosetEmptyState(
                Icons.Outlined.FavoriteBorder, stringResource(Res.string.campus_closet_kaydettigin_ilan_yok),
                stringResource(Res.string.campus_closet_begendigin_ilanlardaki_kalbe_dokun_burada_toplanirlar_satilan_ya_da)
            )
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                state.message?.let { message -> item(span = { GridItemSpan(2) }) { MarketNotice(message, color = GatePalette.error) } }
                items(state.listings, key = { it.id }) { listing ->
                    ListingGridCard(listing, showUniversity = false, onToggleFavorite = { viewModel.remove(listing) }) {
                        onOpenListing(listing.id)
                    }
                }
            }
        }
    }
}

@Composable
fun CampusClosetBlockedScreen(
    onBack: () -> Unit,
    viewModel: CampusClosetBlockedViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) { viewModel.load(); onPauseOrDispose { } }
    ListScaffold(stringResource(Res.string.campus_closet_engellediklerin), onBack) {
        when {
            state.isLoading -> com.good4.community.LoadingLine()
            state.loadError != null -> CenteredState(state.loadError!!, stringResource(Res.string.campus_closet_retry), viewModel::load)
            state.blocked.isEmpty() -> ClosetEmptyState(Icons.Outlined.Block, stringResource(Res.string.campus_closet_engelledigin_kimse_yok), stringResource(Res.string.campus_closet_bir_konusmada_kullaniciyi_engellersen_burada_gorunur_ve_engeli_buradan))
            else -> LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.message?.let { message -> item { MarketNotice(message, color = GatePalette.error) } }
                items(state.blocked, key = { it.conversationId }) { entry ->
                    com.good4.core.presentation.components.SettingsGroup {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ClosetAvatar(entry.otherName, Modifier.size(42.dp))
                            Column(Modifier.weight(1f)) {
                                Text(entry.otherName.ifBlank { stringResource(Res.string.campus_closet_student) }, color = GatePalette.textPrimary, style = com.good4.community.GateType.body.copy(fontSize = 15.sp))
                                Text(entry.listingTitle, color = GatePalette.textSecondary, style = com.good4.community.GateType.caption.copy(fontWeight = FontWeight.Normal), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            val busy = state.busyId == entry.conversationId
                            ListingAction(if (busy) stringResource(Res.string.campus_closet_kaldiriliyor) else stringResource(Res.string.campus_closet_engeli_kaldir), enabled = state.busyId == null) {
                                viewModel.unblock(entry.conversationId)
                            }
                        }
                    }
                }
            }
        }
    }
}
