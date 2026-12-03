package com.good4.community

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.good4.core.presentation.GatePalette
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.PhonelinkErase
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

internal data class SheetAction(val icon: ImageVector, val label: String, val destructive: Boolean = false, val onClick: () -> Unit)

/** Bottom action sheet in the event pages' look: grouped rows on a rounded panel, dimmed page behind. */
@Composable
internal fun GateActionSheet(visible: Boolean, title: String, actions: List<SheetAction>, cancelLabel: String, onDismiss: () -> Unit) {
    ProvideGateType {
        Box(Modifier.fillMaxSize()) {
            AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)).clickable(remember { MutableInteractionSource() }, null, onClick = onDismiss))
            }
            AnimatedVisibility(
                visible, modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
            ) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 10.dp, vertical = 8.dp)) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(GatePalette.toast)) {
                        Text(
                            title, color = GatePalette.textSecondary, style = GateType.label, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        )
                        actions.forEach { action ->
                            Box(Modifier.fillMaxWidth().height(0.5.dp).background(GatePalette.stroke))
                            Row(
                                Modifier.fillMaxWidth().clickable { onDismiss(); action.onClick() }.padding(horizontal = 18.dp, vertical = 15.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val color = if (action.destructive) GatePalette.error else GatePalette.textPrimary
                                Icon(action.icon, null, tint = color, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(14.dp))
                                Text(action.label, color = color, style = GateType.body)
                            }
                        }
                    }
                    Box(
                        Modifier.padding(top = 8.dp).fillMaxWidth().height(54.dp).clip(RoundedCornerShape(16.dp)).background(GatePalette.toast).clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) { Text(cancelLabel, color = GatePalette.textPrimary, style = GateType.body.copy(fontWeight = FontWeight.SemiBold)) }
                }
            }
        }
    }
}

/** Centered confirmation card; destructive confirms are red. */
@Composable
internal fun GateConfirm(
    visible: Boolean, title: String, message: String, confirmLabel: String, cancelLabel: String,
    destructive: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit,
) {
    ProvideGateType {
        AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).clickable(remember { MutableInteractionSource() }, null, onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier.padding(horizontal = 32.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(GatePalette.toast)
                        .clickable(remember { MutableInteractionSource() }, null) {}.padding(20.dp),
                ) {
                    Text(title, color = GatePalette.textPrimary, style = GateType.headline.copy(fontWeight = FontWeight.SemiBold))
                    Text(message, color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 6.dp))
                    Row(Modifier.padding(top = 20.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            Modifier.weight(1f).height(46.dp).clip(CircleShape).background(GatePalette.glassStrong).clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center,
                        ) { Text(cancelLabel, color = GatePalette.textPrimary, style = GateType.body.copy(fontWeight = FontWeight.SemiBold)) }
                        Box(
                            Modifier.weight(1f).height(46.dp).clip(CircleShape)
                                .background(if (destructive) GatePalette.error else GatePalette.textPrimary).clickable { onDismiss(); onConfirm() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(confirmLabel, color = if (destructive) Color.White else GatePalette.background, style = GateType.body.copy(fontWeight = FontWeight.SemiBold))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Manual entry for a registered guest whose ticket can't be scanned. The gatekeeper picks why,
 * so the attendance record says how the person got in.
 */
@Composable
internal fun ManualAdmitSheet(guestName: String?, onAdmit: (reason: String) -> Unit, onDismiss: () -> Unit) {
    GateActionSheet(
        visible = guestName != null,
        title = stringResource(Res.string.event_manual_title, guestName.orEmpty()),
        actions = listOf(
            SheetAction(Icons.Rounded.PhonelinkErase, stringResource(Res.string.event_manual_reason_phone)) { onAdmit("phone") },
            SheetAction(Icons.Rounded.Badge, stringResource(Res.string.event_manual_reason_id)) { onAdmit("student_id") },
            SheetAction(Icons.Rounded.Checklist, stringResource(Res.string.event_manual_reason_list)) { onAdmit("list") },
        ),
        cancelLabel = stringResource(Res.string.event_manual_cancel),
        onDismiss = onDismiss,
    )
}
