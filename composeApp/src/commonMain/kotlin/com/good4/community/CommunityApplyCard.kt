package com.good4.community

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.good4.core.presentation.GatePalette
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Bottom of the communities list: a student who runs a club finds the way in from the app,
 * instead of having to know the web form exists. [pending] shows an application under review.
 */
@Composable
fun CommunityApplyCard(pending: Boolean, onApply: () -> Unit, modifier: Modifier = Modifier) {
    ProvideGateType {
        Row(
            modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(GatePalette.glass)
                .border(0.5.dp, GatePalette.stroke, RoundedCornerShape(18.dp)).clickable(enabled = !pending, onClick = onApply).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconTile(Icons.Rounded.Groups)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(if (pending) Res.string.community_apply_pending_title else Res.string.community_apply_title),
                    color = GatePalette.textPrimary, style = GateType.body.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                    stringResource(if (pending) Res.string.community_apply_pending_body else Res.string.community_apply_body),
                    color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 2.dp),
                )
            }
            if (!pending) {
                Spacer(Modifier.width(10.dp))
                Box(Modifier.size(34.dp).clip(CircleShape).background(GatePalette.textPrimary), contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = GatePalette.background, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
