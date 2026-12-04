package com.good4.campuscloset

import com.good4.core.presentation.components.StandardButtonLoadingIndicatorSize
import com.good4.core.presentation.components.StandardButtonHeight
import com.good4.core.presentation.*
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.good4.core.presentation.UiText
import com.good4.core.presentation.BorderMuted
import com.good4.core.presentation.ErrorRed
import com.good4.core.presentation.SurfaceDefault
import com.good4.core.presentation.SurfaceMuted
import com.good4.core.presentation.TextPrimary
import com.good4.core.presentation.TextSecondary
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

private val TURKISH_MONTHS = listOf(Res.string.campus_closet_oca, Res.string.campus_closet_sub, Res.string.campus_closet_mar, Res.string.campus_closet_nis, Res.string.campus_closet_may, Res.string.campus_closet_haz, Res.string.campus_closet_tem, Res.string.campus_closet_agu, Res.string.campus_closet_eyl, Res.string.campus_closet_eki, Res.string.campus_closet_kas, Res.string.campus_closet_ara)

@Composable
internal fun formatMarketTime(iso: String?): String {
    val instant = iso?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return ""
    val zone = TimeZone.currentSystemDefault()
    val time = instant.toLocalDateTime(zone)
    val today = Clock.System.now().toLocalDateTime(zone).date
    val clock = "${time.hour.toString().padStart(2, '0')}:${time.minute.toString().padStart(2, '0')}"
    return if (time.date == today) clock else "${time.dayOfMonth} ${stringResource(TURKISH_MONTHS[time.monthNumber - 1])} $clock"
}

@Composable
internal fun ListingStatusChip(status: String, modifier: Modifier = Modifier) {
    val color = when (status) {
        "published" -> GatePalette.success
        "pending", "reserved" -> GatePalette.warning
        "rejected", "expired" -> GatePalette.error
        else -> GatePalette.textSecondary
    }
    Row(
        modifier.clip(CircleShape).background(GatePalette.background.copy(alpha = 0.92f)).padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(5.dp))
        Text(statusLabel(status), color = GatePalette.textPrimary, style = com.good4.community.GateType.caption)
    }
}

/** Listing photo, or the category's own colour and icon while a photo is missing or loading. */
@Composable
internal fun ListingPhoto(url: String?, modifier: Modifier = Modifier, category: String? = null, iconSize: Int = 36) {
    val style = CATEGORY_STYLES[category] ?: CATEGORY_STYLES[null]!!
    Box(modifier.background(style.accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Icon(style.icon, contentDescription = null, tint = style.accent, modifier = Modifier.size(iconSize.dp))
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/** "şimdi", "12 dk önce", "3 sa önce", "dün", "4 gün önce", then the date. */
@Composable
internal fun formatRelativeTime(iso: String?): String {
    val instant = iso?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return ""
    val minutes = (Clock.System.now() - instant).inWholeMinutes
    return when {
        minutes < 1 -> stringResource(Res.string.campus_closet_simdi)
        minutes < 60 -> stringResource(Res.string.campus_closet_dk_once, minutes)
        minutes < 24 * 60 -> stringResource(Res.string.campus_closet_sa_once, minutes / 60)
        minutes < 48 * 60 -> stringResource(Res.string.campus_closet_dun)
        minutes < 7 * 24 * 60 -> stringResource(Res.string.campus_closet_gun_once, minutes / (24 * 60))
        else -> formatMarketTime(iso).substringBeforeLast(' ')
    }
}

/** Round heart used on cards and the listing detail to save a listing. */
@Composable
internal fun FavoriteButton(saved: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 32.dp) {
    Box(
        modifier.size(size).clip(CircleShape).background(GatePalette.background.copy(alpha = 0.9f)).clickable(onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (saved) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
            contentDescription = if (saved) stringResource(Res.string.campus_closet_kaydedilenlerden_cikar) else stringResource(Res.string.campus_closet_save),
            tint = if (saved) GatePalette.error else GatePalette.textPrimary,
            modifier = Modifier.size(size * 0.53f)
        )
    }
}

/** A listing in the grid: square photo with the heart on it, then price, title and a quiet line. No card around it. */
@Composable
internal fun ListingGridCard(
    listing: MarketListing,
    showUniversity: Boolean,
    onToggleFavorite: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)) {
        Box {
            ListingPhoto(
                listing.photos.firstOrNull()?.thumbUrl,
                Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp))
                    .border(0.5.dp, GatePalette.stroke, RoundedCornerShape(16.dp)),
                category = listing.category
            )
            if (listing.status != "published") {
                ListingStatusChip(listing.status, Modifier.align(Alignment.TopStart).padding(8.dp))
            }
            if (onToggleFavorite != null) {
                FavoriteButton(listing.isFavorite, onToggleFavorite, Modifier.align(Alignment.TopEnd).padding(8.dp))
            }
        }
        Column(Modifier.padding(start = 2.dp, end = 2.dp, top = 8.dp, bottom = 4.dp)) {
            Text(
                formatPrice(listing.price),
                color = if (listing.price == 0) GatePalette.success else GatePalette.textPrimary,
                style = com.good4.community.GateType.body.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(
                listing.title, color = GatePalette.textPrimary, style = com.good4.community.GateType.meta,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp),
            )
            Text(
                listOf(
                    if (showUniversity) listing.universityName else conditionLabel(listing.condition),
                    formatRelativeTime(listing.publishedAt ?: listing.createdAt)
                ).filter { it.isNotBlank() }.joinToString(" · "),
                color = GatePalette.textSecondary, style = com.good4.community.GateType.caption.copy(fontWeight = FontWeight.Normal),
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
internal fun MarketNotice(text: UiText, modifier: Modifier = Modifier, color: Color = GatePalette.success) =
    MarketNotice(text.asString(), modifier, color)

@Composable
internal fun CenteredState(message: UiText, actionLabel: String? = null, onAction: () -> Unit = {}) =
    CenteredState(message.asString(), actionLabel, onAction)

/** A quiet tinted note; the colour says what kind (error, warning, info). */
@Composable
internal fun MarketNotice(text: String, modifier: Modifier = Modifier, color: Color = GatePalette.success) {
    val shape = RoundedCornerShape(14.dp)
    Text(
        text, color = GatePalette.textPrimary, style = com.good4.community.GateType.meta,
        modifier = modifier.fillMaxWidth().clip(shape).background(color.copy(alpha = 0.10f))
            .border(0.5.dp, color.copy(alpha = 0.3f), shape).padding(12.dp),
    )
}

@Composable
internal fun CenteredState(message: String, actionLabel: String? = null, onAction: () -> Unit = {}) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(message, color = GatePalette.textSecondary, style = com.good4.community.GateType.meta, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (actionLabel != null) {
            Box(
                Modifier.padding(top = 14.dp).clip(CircleShape).background(GatePalette.glassStrong).clickable(onClick = onAction)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            ) { Text(actionLabel, color = GatePalette.textPrimary, style = com.good4.community.GateType.label) }
        }
    }
}

@Composable
internal fun ReportDialog(
    title: String,
    onDismiss: () -> Unit,
    onSubmit: (reason: String, note: String) -> Unit,
    reasons: List<Pair<String, StringResource>> = MARKET_REPORT_REASONS
) {
    var reason by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf("") }
    ClosetDialog(onDismiss) {
        Text(title, color = GatePalette.textPrimary, style = com.good4.community.GateType.headline.copy(fontWeight = FontWeight.SemiBold))
        Column(Modifier.padding(top = 14.dp).heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            com.good4.core.presentation.components.SettingsGroup {
                reasons.forEachIndexed { index, (id, label) ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = reason == id, role = Role.RadioButton) { reason = id }
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(label), color = GatePalette.textPrimary, style = com.good4.community.GateType.meta, modifier = Modifier.weight(1f))
                        Box(
                            Modifier.size(20.dp).clip(CircleShape)
                                .background(if (reason == id) GatePalette.textPrimary else Color.Transparent)
                                .border(1.5.dp, if (reason == id) GatePalette.textPrimary else GatePalette.stroke, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { if (reason == id) Box(Modifier.size(7.dp).clip(CircleShape).background(GatePalette.background)) }
                    }
                    if (index < reasons.lastIndex) com.good4.core.presentation.components.SettingsHairline(inset = 14.dp)
                }
            }
            com.good4.core.presentation.components.SettingsGroup(Modifier.padding(top = 10.dp)) {
                com.good4.core.presentation.components.SettingsFieldRow(
                    stringResource(Res.string.campus_closet_aciklama_istege_bagli), note, { note = it.take(500) }, enabled = true,
                )
            }
        }
        ClosetDialogButtons(stringResource(Res.string.campus_closet_report), { reason?.let { onSubmit(it, note) } }, onDismiss, destructive = true, enabled = reason != null)
    }
}

private val BANNED_ITEMS = listOf(
    Res.string.campus_closet_sigara_tutun_nargile_ve_elektronik_sigara_urunleri,
    Res.string.campus_closet_alkollu_ickiler,
    Res.string.campus_closet_uyusturucu_ve_uyarici_maddeler_receteli_ilaclar,
    Res.string.campus_closet_silah_mermi_kurusiki_ve_sustali_bicak,
    Res.string.campus_closet_kacak_bandrolsuz_calinti_veya_sahte_replika_urunler,
    Res.string.campus_closet_sahte_belge_kimlik_ve_ogrenci_karti_sinav_sorulari,
    Res.string.campus_closet_canli_hayvan
)

/** Shown once before a verified student starts using Kampüs Dolabı. */
@Composable
internal fun CampusClosetTermsContent(
    accepting: Boolean,
    error: String?,
    onAccept: () -> Unit,
    modifier: Modifier = Modifier
) {
    var checked by remember { mutableStateOf(false) }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(Res.string.campus_closet_kampus_dolabi_kurallari), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
        Text(
            stringResource(Res.string.campus_closet_kampus_dolabi_edu_tr_adresini_dogrulayan_ogrenciler_arasinda_elden),
            fontSize = 14.sp, lineHeight = 20.sp, color = TextPrimary
        )
        MarketNotice(
            stringResource(Res.string.campus_closet_asagidaki_urunlerin_satisi_yasaktir_bu_urunlerin_satilmasi_veya_satisina),
            color = ErrorRed
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            BANNED_ITEMS.forEach { item ->
                Text("•  ${stringResource(item)}", fontSize = 14.sp, lineHeight = 20.sp, color = TextPrimary)
            }
        }
        Text(
            stringResource(Res.string.campus_closet_yasak_icerik_iceren_ilanlar_ve_mesajlar_otomatik_olarak_engellenir),
            fontSize = 13.sp, lineHeight = 19.sp, color = TextSecondary
        )
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Checkbox) { checked = !checked },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = null,
                colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                stringResource(Res.string.campus_closet_kurallari_okudum_yasak_urunlerin_satisinin_suc_oldugunu_biliyorum_ve),
                fontSize = 14.sp, lineHeight = 19.sp, color = TextPrimary
            )
        }
        error?.let { Text(it, color = ErrorRed, fontSize = 13.sp) }
        Button(
            onClick = onAccept,
            enabled = checked && !accepting,
            modifier = Modifier.fillMaxWidth().height(StandardButtonHeight),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            if (accepting) CircularProgressIndicator(Modifier.size(StandardButtonLoadingIndicatorSize), strokeWidth = 2.dp)
            else Text(stringResource(Res.string.campus_closet_kabul_ediyorum_devam_et), fontWeight = FontWeight.SemiBold)
        }
    }
}
