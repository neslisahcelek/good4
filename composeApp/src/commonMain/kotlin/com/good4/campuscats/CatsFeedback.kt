package com.good4.campuscats

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.good4.community.GateType
import com.good4.core.presentation.GatePalette
import good4.composeapp.generated.resources.*
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The server's error codes the player can act on; anything else is a generic "try again". */
private fun catErrorText(message: String): StringResource = when {
    "CAT_DAILY_LIMIT" in message -> Res.string.cats_error_daily_limit
    "NOT_ALLOWED" in message -> Res.string.cats_error_text
    "CAT_NOT_MET" in message -> Res.string.cats_error_not_met
    "CAT_UNDO_NOT_AVAILABLE" in message -> Res.string.cats_error_undo
    else -> Res.string.cats_error_generic
}

/** Short messages at the top of the cat pages: a failed request or a report sent. */
@Composable
internal fun BoxScope.CatsToasts() {
    val error by CampusCatsCloud.error.collectAsStateWithLifecycle()
    val notice by CampusCatsCloud.notice.collectAsStateWithLifecycle()
    val text = error?.let { stringResource(catErrorText(it.message)) }
        ?: if (notice?.notice == CatNotice.REPORTED) stringResource(Res.string.cats_reported) else null
    LaunchedEffect(error?.id, notice?.id) {
        if (error != null || notice != null) {
            delay(4000)
            CampusCatsCloud.clearError()
            CampusCatsCloud.clearNotice()
        }
    }
    var last by remember { mutableStateOf("") }
    if (text != null) last = text
    AnimatedVisibility(
        text != null,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = Modifier.align(Alignment.TopCenter)
    ) {
        val shape = RoundedCornerShape(18.dp)
        Text(
            last,
            color = GatePalette.textPrimary,
            style = GateType.label.copy(fontWeight = FontWeight.Medium),
            textAlign = TextAlign.Center,
            modifier = Modifier.statusBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth()
                .clip(shape).background(GatePalette.toast).border(0.5.dp, GatePalette.stroke, shape)
                .clickable { CampusCatsCloud.clearError(); CampusCatsCloud.clearNotice() }
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}

/** Why the player reports a photo or note; a wrong cat is only offered for photos. */
@Composable
internal fun BoxScope.ReportSheet(target: CatReportTarget?, onPick: (CatReportReason) -> Unit, onDismiss: () -> Unit) {
    AnimatedVisibility(target != null, enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.36f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
        )
    }
    var shown by remember { mutableStateOf(target) }
    if (target != null) shown = target
    AnimatedVisibility(
        target != null,
        enter = slideInVertically { it },
        exit = slideOutVertically { it },
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        val reasons = CatReportReason.entries.filter { it != CatReportReason.WRONG_CAT || shown == CatReportTarget.PHOTO }
        val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        Column(
            Modifier.fillMaxWidth().clip(shape).background(GatePalette.background)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .navigationBarsPadding().padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Text(stringResource(Res.string.cats_report_title), color = GatePalette.textPrimary, style = GateType.title)
            Spacer(Modifier.height(12.dp))
            reasons.forEach { reason ->
                val label = when (reason) {
                    CatReportReason.INAPPROPRIATE -> Res.string.cats_report_inappropriate
                    CatReportReason.NOT_A_CAT -> Res.string.cats_report_not_a_cat
                    CatReportReason.WRONG_CAT -> Res.string.cats_report_wrong_cat
                    CatReportReason.HARASSMENT -> Res.string.cats_report_harassment
                    CatReportReason.OTHER -> Res.string.cats_report_other
                }
                val rowShape = RoundedCornerShape(16.dp)
                Text(
                    stringResource(label),
                    color = GatePalette.textPrimary,
                    style = GateType.body,
                    modifier = Modifier.padding(bottom = 8.dp).fillMaxWidth().clip(rowShape).background(GatePalette.glass)
                        .border(0.5.dp, GatePalette.stroke, rowShape).clickable { onPick(reason) }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                )
            }
            Text(
                stringResource(Res.string.cats_report_cancel),
                color = GatePalette.textSecondary,
                style = GateType.label.copy(fontWeight = FontWeight.SemiBold),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onDismiss).padding(vertical = 12.dp)
            )
        }
    }
}
