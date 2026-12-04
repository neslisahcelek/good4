package com.good4.campus.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.good4.campus.domain.CampusPoint
import com.good4.campuscloset.ChoicePill
import com.good4.campuscloset.ClosetDialog
import com.good4.campuscloset.ClosetDialogButtons
import com.good4.campuscloset.FormField
import com.good4.community.GateType
import com.good4.core.presentation.GatePalette
import com.good4.core.presentation.components.SettingsGroup
import com.good4.core.presentation.components.SettingsPrimaryButton
import com.good4.feedback.FeedbackViewModel
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Sent to the admin panel as part of the subject, so these stay in Turkish as data. */
private val campusMapFeedbackTopics = listOf("Yanlış konum", "Eksik yer", "Öneri")

/**
 * Short map-specific feedback that lands in the admin panel's feedback list.
 * The selected place is attached only while the student keeps its pill.
 */
@Composable
internal fun CampusMapFeedbackDialog(
    selectedPoint: CampusPoint?,
    onDismiss: () -> Unit,
    feedbackViewModel: FeedbackViewModel = koinViewModel()
) {
    val state by feedbackViewModel.state.collectAsStateWithLifecycle()
    var topic by remember { mutableStateOf(campusMapFeedbackTopics.first()) }
    var details by remember { mutableStateOf("") }
    var attachedPoint by remember { mutableStateOf(selectedPoint) }

    LaunchedEffect(Unit) { feedbackViewModel.startNew() }

    val trimmed = details.trim()
    val canSend = trimmed.length >= 10 && !state.isSubmitting

    ClosetDialog(onDismiss = { if (!state.isSubmitting) onDismiss() }) {
        if (state.isSubmitted) {
            Text(stringResource(Res.string.campus_map_feedback_thanks), color = GatePalette.textPrimary, style = GateType.title)
            Text(stringResource(Res.string.campus_map_feedback_sent), color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 8.dp))
            SettingsPrimaryButton(stringResource(Res.string.campus_map_close), enabled = true, busy = false, onClick = onDismiss, modifier = Modifier.padding(top = 20.dp))
            return@ClosetDialog
        }
        Text(stringResource(Res.string.campus_map_feedback_title), color = GatePalette.textPrimary, style = GateType.title)
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            campusMapFeedbackTopics.forEach { option -> ChoicePill(option, topic == option, enabled = true) { topic = option } }
        }
        attachedPoint?.let { point ->
            Row(
                Modifier.padding(top = 10.dp).clip(CircleShape).background(GatePalette.glass).padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Place, null, tint = GatePalette.success, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(point.name, color = GatePalette.textPrimary, style = GateType.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Box(
                    Modifier.padding(start = 4.dp).size(28.dp).clip(CircleShape).clickable { attachedPoint = null },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Close, stringResource(Res.string.campus_map_feedback_remove_place), tint = GatePalette.textSecondary, modifier = Modifier.size(15.dp)) }
            }
        }
        SettingsGroup(Modifier.padding(top = 12.dp)) {
            FormField(
                label = stringResource(Res.string.campus_map_feedback_min), counter = "${details.length}/1000",
                value = details, onValueChange = { if (it.length <= 1000) details = it }, enabled = !state.isSubmitting,
                placeholder = stringResource(Res.string.campus_map_feedback_hint), error = state.errorMessage != null, singleLine = false,
            )
        }
        state.errorMessage?.let { Text(it, color = GatePalette.error, style = GateType.caption.copy(fontWeight = FontWeight.Normal, fontSize = 12.sp), modifier = Modifier.padding(top = 6.dp, start = 4.dp)) }
        ClosetDialogButtons(
            confirmLabel = stringResource(if (state.isSubmitting) Res.string.campus_map_feedback_sending else Res.string.campus_map_feedback_send),
            onConfirm = {
                feedbackViewModel.onSubjectChange("Kampüs haritası: $topic")
                feedbackViewModel.onMessageChange(
                    buildString {
                        attachedPoint?.let { append("İlgili yer: ${it.name} (${it.latitude}, ${it.longitude})\n") }
                        append(trimmed)
                    }
                )
                feedbackViewModel.submit()
            },
            onDismiss = onDismiss,
            enabled = canSend,
        )
    }
}
