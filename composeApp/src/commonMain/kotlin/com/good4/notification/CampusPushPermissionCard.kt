package com.good4.notification

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.good4.community.GateType
import com.good4.core.presentation.GatePalette
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** Asks once for push permission so offers and messages reach the student; hides itself otherwise. */
@Composable
fun CampusPushPermissionCard() {
    val device by CampusPushNotifications.device.collectAsStateWithLifecycle()
    if (device.permission == "granted" || device.permission == "unknown" || device.permission == "unavailable") return
    CampusPushPermissionRow(onEnable = CampusPushNotifications::requestPermission)
}

@Composable
internal fun CampusPushPermissionRow(onEnable: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(GatePalette.dock).border(0.5.dp, GatePalette.stroke, shape)
            .padding(start = 12.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(GatePalette.success.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.NotificationsActive, null, tint = GatePalette.success, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.width(12.dp))
        Text(
            stringResource(Res.string.campus_closet_yeni_mesaj_ve_teklifleri_kacirma),
            color = GatePalette.textPrimary, style = GateType.meta, modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier.height(34.dp).clip(CircleShape).background(GatePalette.textPrimary).clickable(onClick = onEnable)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) { Text(stringResource(Res.string.campus_closet_bildirimleri_ac), color = GatePalette.background, style = GateType.label) }
    }
}
