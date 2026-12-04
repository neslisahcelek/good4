package com.good4.campuscloset

import com.good4.core.presentation.components.Good4LoadingState

import com.good4.analytics.*

import com.good4.core.presentation.*
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.StringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.ui.layout.layout
import com.good4.community.DarkPageSystemBars
import com.good4.community.ErrorLine
import com.good4.community.GateType
import com.good4.community.GlassCircle
import com.good4.community.LoadingLine
import com.good4.community.ProvideGateType
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bed
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import com.good4.core.presentation.components.dismissKeyboardOnTap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.good4.core.presentation.AppBackground
import com.good4.core.presentation.BorderMuted
import com.good4.core.presentation.ErrorRed
import com.good4.core.presentation.PrimaryGreen
import com.good4.core.presentation.SurfaceDefault
import com.good4.core.presentation.TextPrimary
import com.good4.core.presentation.TextSecondary
import com.good4.core.presentation.components.Good4Scaffold
import com.good4.core.presentation.components.Good4TopBar
import org.koin.compose.viewmodel.koinViewModel

/** Category icon and accent, taken from the home shortcut palette so the market feels part of Good4. */
internal data class CategoryStyle(val label: StringResource, val icon: ImageVector, val accent: Color)

internal val CATEGORY_STYLES: Map<String?, CategoryStyle> = mapOf(
    null to CategoryStyle(Res.string.campus_closet_all, Icons.Outlined.GridView, PrimaryGreen),
    "clothing" to CategoryStyle(Res.string.campus_closet_kiyafet, Icons.Outlined.Checkroom, ClosetClothingAccent),
    "accessories" to CategoryStyle(Res.string.campus_closet_aksesuar, Icons.Outlined.ShoppingBag, ClosetAccessoriesAccent),
    "electronics" to CategoryStyle(Res.string.campus_closet_elektronik, Icons.Outlined.Devices, ClosetElectronicsAccent),
    "sports" to CategoryStyle(Res.string.campus_closet_spor, Icons.Outlined.SportsSoccer, ClosetSportsAccent),
    "books" to CategoryStyle(Res.string.campus_closet_kitap, Icons.AutoMirrored.Outlined.MenuBook, ClosetBooksAccent),
    "dorm" to CategoryStyle(Res.string.campus_closet_yurt_ev, Icons.Outlined.Bed, ClosetDormAccent),
    "hobby" to CategoryStyle(Res.string.campus_closet_hobi, Icons.Outlined.MusicNote, ClosetHobbyAccent),
    "other" to CategoryStyle(Res.string.campus_closet_other, Icons.Outlined.Category, ClosetOtherAccent)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampusClosetScreen(
    onBack: () -> Unit,
    onOpenListing: (String) -> Unit,
    onNewListing: () -> Unit,
    onOpenInbox: () -> Unit,
    onOpenMyListings: () -> Unit,
    onOpenFavorites: () -> Unit = {},
    viewModel: CampusClosetFeedViewModel = koinViewModel(),
    eduViewModel: CampusEmailVerificationViewModel = koinViewModel()
) {
    val analytics: AnalyticsInteractionViewModel = koinViewModel()
    val openListing: (String) -> Unit = { id -> analytics.click(Interaction.CLOSET_OPEN_LISTING); onOpenListing(id) }
    val newListing: () -> Unit = { analytics.click(Interaction.CLOSET_NEW); onNewListing() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val eduState by eduViewModel.state.collectAsStateWithLifecycle()
    var showVerification by rememberSaveable { mutableStateOf(false) }

    // Coming back from a listing, the inbox or the form refreshes the feed and the unread badge.
    LifecycleResumeEffect(Unit) {
        viewModel.load()
        eduViewModel.onResume()
        onPauseOrDispose { eduViewModel.onPause() }
    }
    LaunchedEffect(eduState.verifiedEmail) {
        if (eduState.verifiedEmail != null) {
            showVerification = false
            viewModel.load()
        }
    }

    CampusClosetFeedPage(
        state = state,
        codeSentTo = eduState.sentTo,
        pushCard = { com.good4.notification.CampusPushPermissionCard() },
        onBack = onBack,
        onOpenFavorites = onOpenFavorites,
        onOpenMyListings = onOpenMyListings,
        onOpenInbox = onOpenInbox,
        onNewListing = newListing,
        onOpenListing = openListing,
        onVerify = { showVerification = true },
        onSelectCategory = viewModel::selectCategory,
        onQueryChange = viewModel::setQuery,
        onToggleFavorite = viewModel::toggleFavorite,
        onLoadMore = viewModel::loadMore,
        onRetry = viewModel::load,
        onAcceptTerms = { state.me?.let { viewModel.acceptTerms(it.termsVersion) } },
    )

    if (showVerification) {
        ModalBottomSheet(
            onDismissRequest = { showVerification = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = GatePalette.background
        ) {
            Column(
                Modifier.fillMaxWidth().dismissKeyboardOnTap().verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp).padding(bottom = 24.dp).navigationBarsPadding()
            ) {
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
 * Kampüs Dolabı's front page in the event pages' language: a solid bar with the person's own places
 * (saved, listings, messages), a big title, search, category pills, then a two-column grid of photos
 * with the price under each. Selling is one ink pill at the bottom. Pure UI.
 */
@Composable
internal fun CampusClosetFeedPage(
    state: CampusClosetFeedState,
    codeSentTo: String?,
    pushCard: @Composable () -> Unit,
    onBack: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenMyListings: () -> Unit,
    onOpenInbox: () -> Unit,
    onNewListing: () -> Unit,
    onOpenListing: (String) -> Unit,
    onVerify: () -> Unit,
    onSelectCategory: (String?) -> Unit,
    onQueryChange: (String) -> Unit,
    onToggleFavorite: (MarketListing) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onAcceptTerms: () -> Unit,
) {
    if (GatePalette.isDark) DarkPageSystemBars()
    val me = state.me
    val canUse = me != null && me.campusAccessAllowed && me.termsAccepted && me.suspendedUntil == null
    ProvideGateType {
        Box(Modifier.fillMaxSize().background(GatePalette.background)) {
            Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 56.dp)) {
                when {
                    me == null && state.isLoading -> LoadingLine()
                    me == null -> CenteredState(state.loadError?.asString() ?: stringResource(Res.string.campus_closet_yuklenemedi), stringResource(Res.string.campus_closet_retry), onRetry)
                    !me.enabled -> CenteredState(stringResource(Res.string.campus_closet_kampus_dolabi_su_an_bakimda_daha_sonra_tekrar_dene))
                    me.campusAccessAllowed && !me.termsAccepted -> CampusClosetTermsContent(
                        accepting = state.acceptingTerms,
                        error = state.termsError?.asString(),
                        onAccept = onAcceptTerms
                    )
                    else -> FeedGrid(
                        state = state, me = me, codeSentTo = codeSentTo, canSell = canUse, pushCard = pushCard,
                        onSelectCategory = onSelectCategory, onLoadMore = onLoadMore, onRetry = onRetry,
                        onOpenListing = onOpenListing, onNewListing = onNewListing, onVerify = onVerify,
                        onQueryChange = onQueryChange, onToggleFavorite = onToggleFavorite,
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().background(GatePalette.background).statusBarsPadding().height(56.dp).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.campus_closet_back), onBack, size = 40.dp)
                Spacer(Modifier.weight(1f))
                if (me != null) {
                    GlassCircle(Icons.Outlined.FavoriteBorder, stringResource(Res.string.campus_closet_kaydedilenler), onOpenFavorites, size = 40.dp)
                    if (canUse) {
                        Spacer(Modifier.width(8.dp))
                        GlassCircle(Icons.Outlined.Inventory2, stringResource(Res.string.campus_closet_ilanlarim), onOpenMyListings, size = 40.dp)
                        Spacer(Modifier.width(8.dp))
                        Box {
                            GlassCircle(Icons.Outlined.ChatBubbleOutline, stringResource(Res.string.campus_closet_mesajlar), onOpenInbox, size = 40.dp)
                            if (me.unreadCount > 0) Box(
                                Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-3).dp).heightIn(min = 18.dp).widthIn(min = 18.dp)
                                    .clip(CircleShape).background(GatePalette.success).padding(horizontal = 5.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(me.unreadCount.coerceAtMost(99).toString(), color = Color.White, style = GateType.caption.copy(fontSize = 10.5.sp, lineHeight = 12.sp))
                            }
                        }
                    }
                }
            }
            if (canUse) {
                Row(
                    Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp)
                        .clip(CircleShape).background(GatePalette.textPrimary).clickable(onClick = onNewListing)
                        .padding(horizontal = 22.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Add, null, tint = GatePalette.background, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.campus_closet_create_listing), color = GatePalette.background, style = GateType.body.copy(fontWeight = FontWeight.SemiBold))
                }
            }
        }
    }
}

@Composable
private fun FeedGrid(
    state: CampusClosetFeedState,
    me: MarketMe,
    codeSentTo: String?,
    canSell: Boolean,
    pushCard: @Composable () -> Unit,
    onSelectCategory: (String?) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onOpenListing: (String) -> Unit,
    onNewListing: () -> Unit,
    onVerify: () -> Unit,
    onQueryChange: (String) -> Unit,
    onToggleFavorite: (MarketListing) -> Unit
) {
    // Search runs on the server across every listing; the grid shows what it returns.
    val normalizedQuery = state.query.trim()
    val visibleListings = state.listings

    val gridState = rememberLazyGridState()
    val nearEnd by remember {
        derivedStateOf {
            val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= gridState.layoutInfo.totalItemsCount - 4
        }
    }
    LaunchedEffect(nearEnd, state.nextBefore) {
        if (nearEnd && state.nextBefore != null) onLoadMore()
    }
    val full = GridItemSpan(2)
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 110.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "title", span = { full }) {
            Column {
                Text(stringResource(Res.string.campus_closet_title), color = GatePalette.textPrimary, style = GateType.display)
                Text(
                    me.universityName?.takeIf { me.campusAccessAllowed && it.isNotBlank() } ?: stringResource(Res.string.campus_closet_subtitle),
                    color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        if (canSell) item(key = "push", span = { full }) { pushCard() }
        if (!me.campusAccessAllowed) item(key = "verify", span = { full }) { VerifyCard(codeSentTo = codeSentTo, onClick = onVerify) }
        state.message?.let { message -> item(key = "message", span = { full }) { MarketNotice(message, color = GatePalette.error) } }
        me.suspendedUntil?.let {
            item(key = "suspended", span = { full }) {
                MarketNotice(
                    stringResource(Res.string.campus_closet_yasak_urun_iceren_denemeler_nedeniyle_kampus_dolabi_erisimin_tarihine, formatMarketTime(it)) +
                        stringResource(Res.string.campus_closet_ilanlara_goz_atabilirsin),
                    color = GatePalette.error
                )
            }
        }
        item(key = "search", span = { full }) {
            com.good4.community.SearchPill(state.query, onQueryChange, hint = stringResource(Res.string.campus_closet_urun_ara))
        }
        item(key = "categories", span = { full }) {
            CategoryRow(selected = state.category, onSelect = onSelectCategory)
        }
        item(key = "heading", span = { full }) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.Bottom) {
                Text(
                    CATEGORY_STYLES[state.category]?.takeIf { state.category != null }?.label?.let { stringResource(it) } ?: stringResource(Res.string.campus_closet_yeni_eklenenler),
                    color = GatePalette.textPrimary, style = GateType.title, modifier = Modifier.weight(1f)
                )
                if (visibleListings.isNotEmpty()) {
                    Text(stringResource(Res.string.campus_closet_ilan_2, visibleListings.size), color = GatePalette.textSecondary, style = GateType.meta)
                }
            }
        }
        when {
            state.isLoading -> item(key = "loading", span = { full }) { LoadingLine() }
            state.loadError != null && state.listings.isEmpty() -> item(key = "error", span = { full }) {
                ErrorLine(state.loadError.asString(), onRetry)
            }
            visibleListings.isEmpty() -> item(key = "empty", span = { full }) {
                EmptyCloset(
                    searching = normalizedQuery.isNotEmpty(),
                    filtered = state.category != null,
                    canSell = canSell,
                    onPrimary = if (canSell) onNewListing else onVerify
                )
            }
            else -> {
                items(visibleListings, key = { it.id }) { listing ->
                    ListingGridCard(
                        listing,
                        showUniversity = !me.campusAccessAllowed,
                        onToggleFavorite = if (listing.isMine) null else ({ onToggleFavorite(listing) })
                    ) { onOpenListing(listing.id) }
                }
                if (state.isLoadingMore) item(key = "loading-more", span = { full }) { LoadingLine() }
            }
        }
    }
}

/** Tilted icon tile from the home quick actions. */
@Composable
internal fun TiltedIcon(icon: ImageVector, accent: Color, size: Int = 36, iconSize: Int = 20) {
    val tint = if (accent == PrimaryGreen) MaterialTheme.colorScheme.primary else accent
    Box(Modifier.size(size.dp)) {
        Box(
            Modifier.align(Alignment.Center).offset(x = 2.dp, y = 2.dp).size(size.dp)
                .graphicsLayer(rotationZ = -5f)
                .background(TextPrimary.copy(alpha = 0.16f), RoundedCornerShape((size * 0.3).dp))
        )
        Surface(
            modifier = Modifier.align(Alignment.Center).size(size.dp).graphicsLayer(rotationZ = -5f),
            shape = RoundedCornerShape((size * 0.3).dp),
            color = tint.copy(alpha = 0.24f),
            border = BorderStroke(1.dp, tint.copy(alpha = 0.88f))
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize.dp))
            }
        }
    }
}

@Composable
private fun VerifyCard(codeSentTo: String?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(GatePalette.success.copy(alpha = 0.10f))
            .border(0.5.dp, GatePalette.success.copy(alpha = 0.3f), shape).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(GatePalette.success.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.School, null, tint = GatePalette.success, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (codeSentTo != null) stringResource(Res.string.campus_email_code_delivery_title) else stringResource(Res.string.campus_closet_okul_e_postani_dogrula),
                color = GatePalette.textPrimary, style = GateType.body.copy(fontSize = 15.sp)
            )
            Text(
                if (codeSentTo != null) stringResource(Res.string.campus_closet_outlook_u_ve_gereksiz_e_posta_spam_klasorunu_kontrol)
                else stringResource(Res.string.campus_closet_ilan_vermek_mesaj_ve_teklif_gondermek_icin_ogr_akdeniz),
                color = GatePalette.textSecondary, style = GateType.caption.copy(fontWeight = FontWeight.Normal, fontSize = 12.5.sp, lineHeight = 16.sp),
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Rounded.ChevronRight, null, tint = GatePalette.textSecondary, modifier = Modifier.size(20.dp))
    }
}

/** Category pills with their icon; the chosen one is ink. Runs edge to edge under the search. */
@Composable
private fun CategoryRow(selected: String?, onSelect: (String?) -> Unit) {
    LazyRow(
        modifier = Modifier.layout { measurable, constraints ->
            // Bleed past the grid's side padding so pills scroll in from the screen edge.
            val extra = 40.dp.roundToPx()
            val placeable = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + extra))
            layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
        },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 20.dp)
    ) {
        items(CATEGORY_STYLES.entries.toList(), key = { it.key ?: "all" }) { (id, style) ->
            val isSelected = selected == id
            Row(
                Modifier.height(36.dp).clip(CircleShape)
                    .background(if (isSelected) GatePalette.textPrimary else GatePalette.glass)
                    .border(0.5.dp, if (isSelected) Color.Transparent else GatePalette.stroke, CircleShape)
                    .clickable { onSelect(id) }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (id != null) {
                    Icon(style.icon, null, tint = if (isSelected) GatePalette.background else style.accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(stringResource(style.label), color = if (isSelected) GatePalette.background else GatePalette.textPrimary, style = GateType.label)
            }
        }
    }
}

@Composable
private fun EmptyCloset(searching: Boolean, filtered: Boolean, canSell: Boolean, onPrimary: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 40.dp, start = 12.dp, end = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(GatePalette.glass), contentAlignment = Alignment.Center) {
            Icon(if (searching) Icons.Outlined.Search else Icons.Outlined.Checkroom, null, tint = GatePalette.textSecondary, modifier = Modifier.size(30.dp))
        }
        Text(
            when {
                searching -> stringResource(Res.string.campus_closet_aradigin_urun_yok)
                filtered -> stringResource(Res.string.campus_closet_bu_kategori_henuz_bos)
                else -> stringResource(Res.string.campus_closet_dolap_henuz_bos)
            },
            color = GatePalette.textPrimary, style = GateType.headline.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.padding(top = 16.dp)
        )
        Text(
            if (searching) stringResource(Res.string.campus_closet_baska_bir_kelime_dene_ya_da_kategorilere_goz_at)
            else stringResource(Res.string.campus_closet_kullanmadigin_kiyafetler_kitaplar_ve_esyalar_baska_bir_ogrencinin_isine),
            color = GatePalette.textSecondary, style = GateType.meta, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp)
        )
        if (!searching && !canSell) {
            Box(
                Modifier.padding(top = 16.dp).clip(CircleShape).background(GatePalette.textPrimary).clickable(onClick = onPrimary)
                    .padding(horizontal = 18.dp, vertical = 11.dp),
            ) {
                Text(stringResource(Res.string.campus_closet_dogrula_satmaya_basla), color = GatePalette.background, style = GateType.label.copy(fontSize = 14.sp))
            }
        }
    }
}
