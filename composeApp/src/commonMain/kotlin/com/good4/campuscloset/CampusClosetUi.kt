package com.good4.campuscloset

import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.good4.core.presentation.*


@Composable
internal fun ClosetCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(GatePalette.dock).border(0.5.dp, GatePalette.stroke, shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
    )
}

/** A section's name, a line under it when needed, and a small mark on the left. */
@Composable
internal fun ClosetSectionHeading(title: String, icon: ImageVector, subtitle: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(GatePalette.success.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = GatePalette.success, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = GatePalette.textPrimary, style = com.good4.community.GateType.headline.copy(fontWeight = FontWeight.SemiBold))
            subtitle?.let { Text(it, color = GatePalette.textSecondary, style = com.good4.community.GateType.caption.copy(fontWeight = FontWeight.Normal, fontSize = 12.5.sp, lineHeight = 16.sp)) }
        }
    }
}

/** Initials on the same name-based gradient the profile uses, so a person looks the same everywhere. */
@Composable
internal fun ClosetAvatar(name: String, modifier: Modifier = Modifier) {
    val initials = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.take(2)
        .joinToString("") { it.take(1).uppercase() }.ifBlank { stringResource(Res.string.campus_closet_o) }
    Box(
        modifier.size(46.dp).clip(CircleShape).background(Brush.linearGradient(com.good4.community.avatarGradient(name.ifBlank { "?" }))),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials, color = Color.White, style = com.good4.community.GateType.body.copy(fontWeight = FontWeight.SemiBold))
    }
}

@Composable
internal fun ClosetEmptyState(icon: ImageVector, title: String, description: String) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(GatePalette.glass), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = GatePalette.textSecondary, modifier = Modifier.size(30.dp))
        }
        Text(title, color = GatePalette.textPrimary, style = com.good4.community.GateType.headline.copy(fontWeight = FontWeight.SemiBold), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp))
        Text(description, color = GatePalette.textSecondary, style = com.good4.community.GateType.meta, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
    }
}

/** A centred card on a dimmed page, in the event pages' look; the caller fills it. */
@Composable
internal fun ClosetDialog(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        com.good4.community.ProvideGateType {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(GatePalette.background)
                    .border(0.5.dp, GatePalette.stroke, RoundedCornerShape(22.dp)).padding(20.dp),
                content = content,
            )
        }
    }
}

/** Cancel on the left, the action on the right; a destructive action is red. */
@Composable
internal fun ClosetDialogButtons(
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    enabled: Boolean = true,
) {
    Row(Modifier.padding(top = 20.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier.weight(1f).height(46.dp).clip(CircleShape).background(GatePalette.glassStrong).clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) { Text(stringResource(Res.string.campus_closet_cancel), color = GatePalette.textPrimary, style = com.good4.community.GateType.body.copy(fontWeight = FontWeight.SemiBold)) }
        val fill = when {
            !enabled -> GatePalette.glassStrong
            destructive -> GatePalette.error
            else -> GatePalette.textPrimary
        }
        Box(
            Modifier.weight(1f).height(46.dp).clip(CircleShape).background(fill).clickable(enabled = enabled, onClick = onConfirm),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                confirmLabel, style = com.good4.community.GateType.body.copy(fontWeight = FontWeight.SemiBold),
                color = when {
                    !enabled -> GatePalette.textSecondary
                    destructive -> Color.White
                    else -> GatePalette.background
                },
            )
        }
    }
}

@Composable
internal fun RemoveListingDialog(listingTitle: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    ClosetDialog(onDismiss) {
        Text(stringResource(Res.string.campus_closet_ilan_yayindan_kaldirilsin_mi), color = GatePalette.textPrimary, style = com.good4.community.GateType.headline.copy(fontWeight = FontWeight.SemiBold))
        Text(
            stringResource(Res.string.campus_closet_kampus_dolabindan_kaldirilir_ve_fotograflari_silinir_bu_islem_geri, listingTitle),
            color = GatePalette.textSecondary, style = com.good4.community.GateType.meta, modifier = Modifier.padding(top = 6.dp),
        )
        ClosetDialogButtons(stringResource(Res.string.campus_closet_yayindan_kaldir), onConfirm, onDismiss, destructive = true)
    }
}

/** Only the price of a posted listing can change; 0 means free. */
@Composable
internal fun PriceEditDialog(
    state: CampusClosetPriceEditState,
    onPriceChange: (String) -> Unit,
    onFreeChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    ClosetDialog(onDismiss) {
        Text(stringResource(Res.string.campus_closet_edit_price), color = GatePalette.textPrimary, style = com.good4.community.GateType.headline.copy(fontWeight = FontWeight.SemiBold))
        Text(
            stringResource(Res.string.campus_closet_yalnizca_fiyat_degisir_ilan_yeniden_incelemeye_gitmez),
            color = GatePalette.textSecondary, style = com.good4.community.GateType.meta, modifier = Modifier.padding(top = 6.dp, bottom = 14.dp),
        )
        com.good4.core.presentation.components.SettingsGroup {
            com.good4.core.presentation.components.SettingsFieldRow(
                stringResource(Res.string.campus_closet_yeni_fiyat), state.priceText, onPriceChange, enabled = !state.isFree,
                placeholder = "0", keyboardType = KeyboardType.Number,
            )
            com.good4.core.presentation.components.SettingsHairline()
            com.good4.core.presentation.components.SettingsToggleRow(stringResource(Res.string.campus_closet_ucretsiz_bagis), state.isFree, onFreeChange)
        }
        ClosetDialogButtons(stringResource(Res.string.campus_closet_save), onSave, onDismiss, enabled = state.canSave)
    }
}
