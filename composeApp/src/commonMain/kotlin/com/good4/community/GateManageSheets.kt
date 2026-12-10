package com.good4.community

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.good4.core.presentation.GatePalette
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

data class GateMember(val userId: String, val name: String, val isManager: Boolean)

/** Bottom panel with grab handle, used for the manage sheets below. */
@Composable
internal fun ManageFrame(visible: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ProvideGateType {
        Box(Modifier.fillMaxSize()) {
            AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)).clickable(remember { MutableInteractionSource() }, null, onClick = onDismiss))
            }
            AnimatedVisibility(
                visible, modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
            ) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(GatePalette.toast)
                        .clickable(remember { MutableInteractionSource() }, null) {}
                        .imePadding().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
                ) {
                    Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 4.dp).clip(CircleShape).background(GatePalette.stroke))
                    content()
                }
            }
        }
    }
}

@Composable
internal fun SheetHeading(title: String, body: String) {
    Text(title, color = GatePalette.textPrimary, style = GateType.title, modifier = Modifier.padding(top = 16.dp))
    Text(body, color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
}

@Composable
internal fun PrimaryPill(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector?, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(50.dp).clip(CircleShape).background(GatePalette.textPrimary).alpha(if (enabled) 1f else 0.35f)
            .clickable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, null, tint = GatePalette.background, modifier = Modifier.size(19.dp)); Spacer(Modifier.width(8.dp)) }
        Text(label, color = GatePalette.background, style = GateType.body.copy(fontWeight = FontWeight.SemiBold))
    }
}

/**
 * Who can scan at the door. Managers invite helpers with a short-lived link; a helper only
 * gets the scanner for this community's events, nothing else.
 */
@Composable
internal fun GateStaffSheet(
    visible: Boolean,
    members: List<GateMember>,
    inviteLink: String?,
    onCreateInvite: () -> Unit,
    onCopyInvite: () -> Unit,
    onShareInvite: (() -> Unit)?,
    onRemove: (GateMember) -> Unit,
    busy: Boolean = false,
    onDismiss: () -> Unit,
) {
    ManageFrame(visible, onDismiss) {
        SheetHeading(stringResource(Res.string.event_staff_title), stringResource(Res.string.event_staff_body))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(GatePalette.glass)) {
            members.forEachIndexed { index, member ->
                if (index > 0) Box(Modifier.padding(start = 62.dp).fillMaxWidth().height(0.5.dp).background(GatePalette.stroke))
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(GatePalette.glassStrong), contentAlignment = Alignment.Center) {
                        Text(member.name.take(1), color = GatePalette.textPrimary, style = GateType.label.copy(fontWeight = FontWeight.SemiBold))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(member.name, color = GatePalette.textPrimary, style = GateType.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            stringResource(if (member.isManager) Res.string.event_staff_role_manager else Res.string.event_staff_role_staff),
                            color = GatePalette.textSecondary, style = GateType.caption,
                        )
                    }
                    if (!member.isManager) {
                        Text(
                            stringResource(Res.string.event_staff_remove), color = GatePalette.error, style = GateType.label,
                            modifier = Modifier.clip(CircleShape).clickable(enabled = !busy) { onRemove(member) }.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        if (inviteLink == null) {
            PrimaryPill(stringResource(Res.string.event_staff_invite), Icons.Rounded.Link, enabled = !busy, onClick = onCreateInvite)
        } else {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(0.5.dp, GatePalette.stroke, RoundedCornerShape(14.dp))
                    .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(inviteLink, color = GatePalette.textPrimary, style = GateType.meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(Res.string.event_staff_invite_expiry), color = GatePalette.textSecondary, style = GateType.caption)
                }
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(GatePalette.glassStrong).clickable(onClick = onCopyInvite),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.ContentCopy, null, tint = GatePalette.textPrimary, modifier = Modifier.size(18.dp)) }
            }
            if (onShareInvite != null) {
                Spacer(Modifier.height(10.dp))
                PrimaryPill(stringResource(Res.string.event_staff_share), Icons.Rounded.IosShare, onClick = onShareInvite)
            }
        }
    }
}

/** Message to everyone registered for this event; goes out as a push and stays on the event page. */
@Composable
internal fun AnnouncementSheet(
    visible: Boolean,
    registeredCount: Int,
    text: String,
    sending: Boolean,
    onText: (String) -> Unit,
    onSend: () -> Unit,
    onDismiss: () -> Unit,
) {
    ManageFrame(visible, onDismiss) {
        SheetHeading(stringResource(Res.string.event_announce_title), stringResource(Res.string.event_announce_body, registeredCount))
        Box(
            Modifier.fillMaxWidth().heightIn(min = 128.dp).clip(RoundedCornerShape(16.dp)).background(GatePalette.glass).padding(14.dp),
        ) {
            if (text.isEmpty()) Text(stringResource(Res.string.event_announce_hint), color = GatePalette.textSecondary, style = GateType.body)
            BasicTextField(
                value = text, onValueChange = { if (it.length <= AnnouncementLimit) onText(it) },
                textStyle = GateType.body.copy(color = GatePalette.textPrimary), cursorBrush = SolidColor(GatePalette.textPrimary),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Text(
            "${text.length}/$AnnouncementLimit", color = GatePalette.textSecondary, style = GateType.caption,
            modifier = Modifier.align(Alignment.End).padding(top = 6.dp, bottom = 12.dp),
        )
        PrimaryPill(
            stringResource(Res.string.event_announce_send, registeredCount), Icons.Rounded.NotificationsActive,
            enabled = text.isNotBlank() && !sending, onClick = onSend,
        )
    }
}

internal const val AnnouncementLimit = 280
