package com.good4.campuscloset

import com.good4.core.presentation.components.Good4LoadingState

import com.good4.core.presentation.components.StandardButtonLoadingIndicatorSize
import com.good4.core.presentation.*
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.good4.community.DarkPageSystemBars
import com.good4.community.GateType
import com.good4.community.GlassCircle
import com.good4.community.LoadingLine
import com.good4.community.ProvideGateType
import com.good4.core.presentation.components.SettingsGroup
import com.good4.core.presentation.components.SettingsHairline
import com.good4.core.presentation.components.SettingsSectionLabel
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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


@Composable
fun CampusClosetListingScreen(
    listingId: String,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit,
    viewModel: CampusClosetListingViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(listingId) { viewModel.load(listingId) }
    LaunchedEffect(state.removed) { if (state.removed) onBack() }
    LaunchedEffect(state.openConversationId) {
        state.openConversationId?.let {
            viewModel.consumeNavigation()
            onOpenChat(it)
        }
    }
    CampusClosetListingPage(
        state = state,
        onBack = onBack,
        onToggleFavorite = viewModel::toggleFavorite,
        onReport = viewModel::report,
        onVerify = onBack,
        onMessage = viewModel::openChat,
        onOffer = viewModel::sendOffer,
        onStatus = viewModel::updateStatus,
        onRenew = viewModel::renew,
        onBeginPriceEdit = viewModel::beginPriceEdit,
        onEditPrice = viewModel::setEditPrice,
        onEditFree = viewModel::setEditFree,
        onDismissPriceEdit = viewModel::dismissPriceEdit,
        onSavePriceEdit = viewModel::savePriceEdit,
    )
}

/**
 * One listing in the event pages' language: the photos edge to edge with round glass buttons on them,
 * then price, title and a quiet facts line, the seller, the description and the hand-over note. The one
 * or two actions that matter for this viewer sit in a bar at the bottom. Pure UI.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CampusClosetListingPage(
    state: CampusClosetListingState,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onReport: (reason: String, note: String) -> Unit,
    onVerify: () -> Unit,
    onMessage: () -> Unit,
    onOffer: (Int) -> Unit,
    onStatus: (String) -> Unit,
    onRenew: () -> Unit,
    onBeginPriceEdit: () -> Unit,
    onEditPrice: (String) -> Unit,
    onEditFree: (Boolean) -> Unit,
    onDismissPriceEdit: () -> Unit,
    onSavePriceEdit: () -> Unit,
    initialSheet: String? = null,
) {
    var reporting by remember { mutableStateOf(initialSheet == "report") }
    var offering by remember { mutableStateOf(initialSheet == "offer") }
    var confirmRemove by remember { mutableStateOf(false) }
    val detail = state.detail
    val listing = detail?.listing
    val now = kotlinx.datetime.Clock.System.now().toEpochMilliseconds()

    if (GatePalette.isDark) DarkPageSystemBars()
    ProvideGateType {
        Box(Modifier.fillMaxSize().background(GatePalette.background)) {
            when {
                state.isLoading -> LoadingLine()
                listing == null -> CenteredState(state.loadError?.asString() ?: stringResource(Res.string.campus_closet_ilan_bulunamadi), stringResource(Res.string.campus_closet_geri_don), onBack)
                else -> Column(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                        PhotoPager(listing)
                        Column(Modifier.padding(horizontal = 20.dp).padding(top = 18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    formatPrice(listing.price),
                                    color = if (listing.price == 0) GatePalette.success else GatePalette.textPrimary,
                                    style = GateType.figure(30.sp), modifier = Modifier.weight(1f)
                                )
                                if (listing.status != "published") ListingStatusChip(listing.status, Modifier.border(0.5.dp, GatePalette.stroke, CircleShape))
                            }
                            Text(listing.title, color = GatePalette.textPrimary, style = GateType.title, modifier = Modifier.padding(top = 6.dp))
                            FactsLine(listing)

                            state.message?.let { MarketNotice(it, Modifier.padding(top = 16.dp)) }
                            if (listing.isMine) SellerNotice(listing)?.let { (text, color) -> MarketNotice(text, Modifier.padding(top = 16.dp), color) }

                            val canRenew = listing.canRenew(now)
                            val canEditPrice = listing.isMine && listing.status in listOf("pending", "published", "reserved")
                            if (canRenew || canEditPrice) Row(Modifier.padding(top = 16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (canRenew) PillButton(
                                    if (canEditPrice) stringResource(Res.string.campus_closet_30_gun_uzat) else stringResource(Res.string.campus_closet_30_gun_daha_yayinda_tut_hak, listing.renewsLeft), Icons.Outlined.Schedule,
                                    primary = true, enabled = !state.busy, modifier = Modifier.weight(1f), onClick = onRenew,
                                )
                                if (canEditPrice) PillButton(
                                    stringResource(Res.string.campus_closet_edit_price), Icons.Outlined.Edit,
                                    primary = false, enabled = !state.busy, modifier = Modifier.weight(1f), onClick = onBeginPriceEdit,
                                )
                            }

                            SettingsSectionLabel(stringResource(Res.string.campus_closet_satici))
                            SettingsGroup { SellerRow(listing) }

                            listing.description?.takeIf { it.isNotBlank() }?.let {
                                SettingsSectionLabel(stringResource(Res.string.campus_closet_aciklama))
                                Text(it, color = GatePalette.textPrimary, style = GateType.body.copy(fontWeight = FontWeight.Normal, lineHeight = 23.sp), modifier = Modifier.padding(horizontal = 4.dp))
                            }

                            SafetyNote()
                            if (listing.isMine && listing.status in listOf("pending", "rejected")) {
                                Text(
                                    stringResource(Res.string.campus_closet_ilani_kaldir), color = GatePalette.error, style = GateType.label.copy(fontSize = 15.sp),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(top = 20.dp).fillMaxWidth().clip(CircleShape)
                                        .clickable(enabled = !state.busy) { confirmRemove = true }.padding(vertical = 12.dp),
                                )
                            }
                        }
                    }
                    if (detail != null) ActionBar(
                        detail = detail, busy = state.busy, onVerify = onVerify, onMessage = onMessage, onOffer = { offering = true },
                        onStatus = { action -> if (action == "remove") confirmRemove = true else onStatus(action) },
                    )
                }
            }
            // Round glass buttons over the photo, as on the event page.
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.campus_closet_back), onBack, size = 40.dp)
                Spacer(Modifier.weight(1f))
                if (listing != null && !listing.isMine) {
                    FavoriteButton(listing.isFavorite, onToggleFavorite, Modifier.border(0.5.dp, GatePalette.stroke, CircleShape), size = 40.dp)
                    Spacer(Modifier.width(8.dp))
                    GlassCircle(Icons.Outlined.Flag, stringResource(Res.string.campus_closet_report), { reporting = true }, size = 40.dp)
                }
            }
        }
    }

    if (reporting) {
        ReportDialog(
            title = stringResource(Res.string.campus_closet_ilani_sikayet_et),
            onDismiss = { reporting = false },
            onSubmit = { reason, note ->
                reporting = false
                onReport(reason, note)
            }
        )
    }
    if (offering && listing != null) {
        ModalBottomSheet(
            onDismissRequest = { offering = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = GatePalette.background,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            OfferSheet(price = listing.price) { percent ->
                offering = false
                onOffer(percent)
            }
        }
    }
    state.priceEdit?.let { draft ->
        PriceEditDialog(draft, onEditPrice, onEditFree, onDismissPriceEdit, onSavePriceEdit)
    }
    if (confirmRemove && listing != null) {
        RemoveListingDialog(
            listingTitle = listing.title,
            onDismiss = { confirmRemove = false },
            onConfirm = {
                confirmRemove = false
                onStatus("remove")
            },
        )
    }
}

@Composable
private fun PhotoPager(listing: MarketListing) {
    val photos = listing.photos
    if (photos.isEmpty()) {
        ListingPhoto(null, Modifier.fillMaxWidth().aspectRatio(1f), category = listing.category, iconSize = 64)
        return
    }
    val pagerState = rememberPagerState { photos.size }
    Box {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth().aspectRatio(1f)) { page ->
            ListingPhoto(photos[page].url, Modifier.fillMaxSize(), category = listing.category, iconSize = 64)
        }
        if (photos.size > 1) {
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                repeat(photos.size) { index ->
                    val on = index == pagerState.currentPage
                    Box(Modifier.size(if (on) 7.dp else 6.dp).clip(CircleShape).background(Color.White.copy(alpha = if (on) 1f else 0.5f)))
                }
            }
        }
    }
}

/** Category, condition and age on one quiet line under the title. */
@Composable
private fun FactsLine(listing: MarketListing) {
    val style = CATEGORY_STYLES[listing.category] ?: CATEGORY_STYLES[null]!!
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(style.icon, null, tint = style.accent, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            listOf(
                stringResource(style.label),
                conditionLabel(listing.condition),
                formatRelativeTime(listing.publishedAt ?: listing.createdAt),
            ).filter { it.isNotBlank() }.joinToString("  ·  "),
            color = GatePalette.textSecondary, style = GateType.meta,
        )
    }
}

@Composable
private fun PillButton(label: String, icon: ImageVector?, primary: Boolean, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(46.dp).clip(CircleShape)
            .background(if (primary) GatePalette.textPrimary else GatePalette.glass)
            .then(if (primary) Modifier else Modifier.border(0.5.dp, GatePalette.stroke, CircleShape))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        val color = if (primary) GatePalette.background else GatePalette.textPrimary
        if (icon != null) {
            Icon(icon, null, tint = color, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(label, color = color, style = GateType.label.copy(fontSize = 14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SellerRow(listing: MarketListing) {
    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        ClosetAvatar(if (listing.isMine) stringResource(Res.string.campus_closet_senin_ilanin) else listing.sellerName, Modifier.size(42.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (listing.isMine) stringResource(Res.string.campus_closet_senin_ilanin) else listing.sellerName,
                color = GatePalette.textPrimary, style = GateType.body, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(listing.universityName, color = GatePalette.textSecondary, style = GateType.caption.copy(fontWeight = FontWeight.Normal), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(
            Modifier.clip(CircleShape).background(GatePalette.success.copy(alpha = 0.12f)).padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Verified, null, tint = GatePalette.success, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(Res.string.campus_closet_dogrulanmis_ogrenci), color = GatePalette.success, style = GateType.caption)
        }
    }
}

@Composable
private fun SafetyNote() {
    Row(
        Modifier.padding(top = 24.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(GatePalette.glass).padding(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(Icons.Outlined.Shield, null, tint = GatePalette.success, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(stringResource(Res.string.campus_closet_elden_teslim), color = GatePalette.textPrimary, style = GateType.body.copy(fontSize = 15.sp))
            Text(
                stringResource(Res.string.campus_closet_kampuste_kalabalik_bir_yerde_bulus_urunu_gormeden_odeme_ya),
                color = GatePalette.textSecondary, style = GateType.caption.copy(fontWeight = FontWeight.Normal, fontSize = 12.5.sp, lineHeight = 17.sp),
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/** The seller's state note and its colour, or null when there is nothing to say. */
@Composable
private fun SellerNotice(listing: MarketListing): Pair<String, Color>? = when (listing.status) {
    "pending" -> stringResource(Res.string.campus_closet_ilanin_inceleniyor_yaklasik_30_dakika_icinde_yayina_alinir) to GatePalette.warning
    "rejected" -> (stringResource(Res.string.campus_closet_ilanin_yayinlanmadi) + (listing.rejectReason?.let { stringResource(Res.string.campus_closet_gerekce, it) } ?: "")) to GatePalette.error
    "reserved" -> stringResource(Res.string.campus_closet_ilan_rezerve_olarak_gorunuyor_yeni_teklif_alinmiyor) to GatePalette.warning
    "inactive" -> stringResource(Res.string.campus_closet_inactive_notice) to GatePalette.textSecondary
    "sold" -> stringResource(Res.string.campus_closet_ilan_satildi_olarak_isaretlendi) to GatePalette.textSecondary
    "expired" -> (if (listing.renewsLeft > 0) stringResource(Res.string.campus_closet_ilanin_suresi_doldu_ve_yayindan_kalkti_30_gun_daha)
        else stringResource(Res.string.campus_closet_ilanin_suresi_doldu_ve_yayindan_kalkti_hala_satiliksa_yeni)) to GatePalette.error
    "published" -> listing.daysLeft(kotlinx.datetime.Clock.System.now().toEpochMilliseconds())?.let { days ->
        (if (days == 0) stringResource(Res.string.campus_closet_ilanin_bugun_yayindan_kalkacak) else stringResource(Res.string.campus_closet_ilanin_gun_sonra_yayindan_kalkacak, days)) to
            (if (days <= 3) GatePalette.warning else GatePalette.textSecondary)
    }
    else -> null
}

/** Sticky bottom bar: the one or two actions that matter for this viewer. */
@Composable
private fun ActionBar(
    detail: MarketListingDetail,
    busy: Boolean,
    onVerify: () -> Unit,
    onMessage: () -> Unit,
    onOffer: () -> Unit,
    onStatus: (String) -> Unit
) {
    val listing = detail.listing
    val me = detail.me
    val content: (@Composable () -> Unit)? = when {
        listing.isMine -> when (listing.status) {
            "published", "reserved" -> { { BarButtons(stringResource(Res.string.campus_closet_yayindan_kaldir), { onStatus("remove") }, stringResource(Res.string.campus_closet_satildi), { onStatus("markSold") }, busy) } }
            "sold" -> { { BarButtons(stringResource(Res.string.campus_closet_yayindan_kaldir), { onStatus("remove") }, stringResource(Res.string.campus_closet_tekrar_yayina_al), { onStatus("markAvailable") }, busy) } }
            else -> null
        }
        !me.campusAccessAllowed -> { { BarButtons(null, {}, stringResource(Res.string.campus_closet_dogrula_mesaj_gonder), onVerify, busy) } }
        me.suspendedUntil != null -> { { BarText(stringResource(Res.string.campus_closet_kampus_dolabi_erisimin_gecici_olarak_kapali)) } }
        !detail.sameCampus && detail.conversationId == null -> { { BarText(stringResource(Res.string.campus_closet_bu_ilan_baska_bir_kampuste_yalnizca_kendi_kampusundeki_ilanlara)) } }
        else -> {
            {
                val canOffer = listing.status == "published" && listing.price > 0
                BarButtons(
                    if (canOffer) stringResource(Res.string.campus_closet_teklif_ver) else null, onOffer,
                    if (detail.conversationId != null) stringResource(Res.string.campus_closet_mesajlara_git) else stringResource(Res.string.campus_closet_mesaj_gonder), onMessage,
                    busy,
                    secondaryIcon = Icons.Outlined.LocalOffer,
                    primaryIcon = Icons.Outlined.ChatBubbleOutline
                )
            }
        }
    }
    if (content == null) return
    Column(Modifier.fillMaxWidth().background(GatePalette.background)) {
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(GatePalette.stroke))
        Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) { content() }
    }
}

@Composable
private fun BarText(text: String) {
    Text(text, color = GatePalette.textSecondary, style = GateType.meta)
}

@Composable
private fun BarButtons(
    secondaryLabel: String?,
    onSecondary: () -> Unit,
    primaryLabel: String,
    onPrimary: () -> Unit,
    busy: Boolean,
    secondaryIcon: ImageVector? = null,
    primaryIcon: ImageVector? = null
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        if (secondaryLabel != null) {
            PillButton(secondaryLabel, secondaryIcon, primary = false, enabled = !busy, modifier = Modifier.weight(1f).height(52.dp), onClick = onSecondary)
        }
        Box(
            Modifier.weight(if (secondaryLabel != null) 1.3f else 1f).height(52.dp).clip(CircleShape)
                .background(GatePalette.textPrimary).clickable(enabled = !busy, onClick = onPrimary),
            contentAlignment = Alignment.Center,
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = GatePalette.background)
            else Row(verticalAlignment = Alignment.CenterVertically) {
                primaryIcon?.let {
                    Icon(it, null, tint = GatePalette.background, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(primaryLabel, color = GatePalette.background, style = GateType.body.copy(fontWeight = FontWeight.SemiBold))
            }
        }
    }
}

@Composable
private fun OfferSheet(price: Int, onOffer: (Int) -> Unit) {
    ProvideGateType {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text(stringResource(Res.string.campus_closet_teklif_ver), color = GatePalette.textPrimary, style = GateType.title, modifier = Modifier.padding(horizontal = 4.dp))
            Text(
                stringResource(Res.string.campus_closet_ilan_fiyati_teklifin_saticiya_mesaj_olarak_gider_satici_kabul, formatPrice(price)),
                color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 16.dp),
            )
            SettingsGroup {
                CampusClosetLimits.OFFER_PERCENTS.forEachIndexed { index, percent ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onOffer(percent) }.padding(horizontal = 16.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(Res.string.campus_closet_indirim, percent), color = GatePalette.textPrimary, style = GateType.body, modifier = Modifier.weight(1f))
                        Text(formatPrice(offerPrice(price, percent)), color = GatePalette.textPrimary, style = GateType.body.copy(fontWeight = FontWeight.SemiBold))
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Rounded.ChevronRight, null, tint = GatePalette.textSecondary, modifier = Modifier.size(18.dp))
                    }
                    if (index < CampusClosetLimits.OFFER_PERCENTS.lastIndex) SettingsHairline()
                }
            }
        }
    }
}
