package com.good4.community.panel

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.good4.community.DarkPageSystemBars
import com.good4.community.GateType
import com.good4.community.GlassCircle
import com.good4.community.PrimaryPill
import com.good4.community.ProvideGateType
import com.good4.core.presentation.GatePalette
import good4.composeapp.generated.resources.*
import io.github.alexzhirkevich.qrose.rememberQrCodePainter
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * A community sets up a coupon while standing in the venue: pick the deal in a few taps, then hand
 * the phone's QR to the owner, who signs up from it. Pure UI for now: the QR points at the venue page
 * and the "venue signed up" moment is simulated by the showcase.
 */
internal enum class DealKind(val label: StringResource) {
    PERCENT(Res.string.community_coupon_kind_percent),
    AMOUNT(Res.string.community_coupon_kind_amount),
    GIFT(Res.string.community_coupon_kind_gift),
}

internal enum class DealLength(val label: StringResource) {
    WEEK(Res.string.community_coupon_length_week),
    MONTH(Res.string.community_coupon_length_month),
    TERM(Res.string.community_coupon_length_term),
}

internal data class DealDraft(
    val kind: DealKind = DealKind.PERCENT,
    val value: String = "20",
    val item: String = "",
    val length: DealLength = DealLength.MONTH,
    val dailyLimit: Int? = 40,
) {
    val ready: Boolean get() = item.isNotBlank() && (kind == DealKind.GIFT || value.toIntOrNull()?.let { it > 0 } == true)
}

@Composable
private fun DealDraft.headline(): String {
    val amount = if (kind == DealKind.PERCENT) "%$value" else "$value TL"
    return when {
        kind == DealKind.GIFT -> stringResource(Res.string.community_coupon_headline_gift, item.ifBlank { "…" })
        item.isBlank() -> stringResource(Res.string.community_coupon_headline_any, amount)
        kind == DealKind.PERCENT -> stringResource(Res.string.community_coupon_headline_percent, item, amount)
        else -> stringResource(Res.string.community_coupon_headline_amount, item, value)
    }
}

@Composable
internal fun CouponAtVenueFlow(
    communityName: String,
    initialDraft: DealDraft = DealDraft(),
    startOnQr: Boolean = false,
    /** Showcase only: pretend the venue finishes signing up this long after the QR appears. */
    simulatedSignUpMillis: Long? = null,
    onClose: () -> Unit,
) {
    var draft by remember { mutableStateOf(initialDraft) }
    var showingQr by remember { mutableStateOf(startOnQr) }
    var venueName by remember { mutableStateOf<String?>(null) }
    if (showingQr && simulatedSignUpMillis != null) LaunchedEffect(Unit) {
        delay(simulatedSignUpMillis)
        venueName = "Kampüs Kahvecisi"
    }
    if (GatePalette.isDark) DarkPageSystemBars()
    ProvideGateType {
        Box(Modifier.fillMaxSize().background(GatePalette.background)) {
            AnimatedContent(showingQr, modifier = Modifier.fillMaxSize(), label = "coupon-step") { qr ->
                if (!qr) DealForm(draft, onChange = { draft = it }, onBack = onClose, onNext = { showingQr = true })
                else VenueQr(draft, communityName, venueName, onBack = { showingQr = false; venueName = null }, onDone = onClose)
            }
            // Keeps the scrolled form from running under the status bar.
            Box(Modifier.fillMaxWidth().background(GatePalette.background).statusBarsPadding())
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DealForm(draft: DealDraft, onChange: (DealDraft) -> Unit, onBack: () -> Unit, onNext: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.event_gate_back), onBack, size = 40.dp)
            }
            Text(
                stringResource(Res.string.community_coupon_new_title), color = GatePalette.textPrimary,
                style = GateType.display.copy(fontSize = 28.sp, lineHeight = 33.sp, letterSpacing = (-0.6).sp), modifier = Modifier.padding(top = 4.dp),
            )
            Text(stringResource(Res.string.community_coupon_new_body), color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 4.dp))

            // Live preview of what students will see.
            Column(
                Modifier.fillMaxWidth().padding(top = 20.dp).clip(RoundedCornerShape(20.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF0B5A3A), Color(0xFF008556), Color(0xFFC8EE2E)))).padding(18.dp),
            ) {
                Text(stringResource(Res.string.community_coupon_preview_label).uppercase(), color = Color.White.copy(alpha = 0.8f), style = GateType.caption.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp))
                Text(draft.headline(), color = Color.White, style = GateType.title.copy(fontSize = 21.sp, lineHeight = 25.sp), modifier = Modifier.padding(top = 4.dp))
                Text(
                    listOfNotNull(
                        stringResource(draft.length.label),
                        draft.dailyLimit?.let { stringResource(Res.string.community_panel_coupon_daily, it) },
                    ).joinToString(" · "),
                    color = Color.White.copy(alpha = 0.88f), style = GateType.caption.copy(fontSize = 13.sp), modifier = Modifier.padding(top = 4.dp),
                )
            }

            Label(Res.string.community_coupon_field_kind)
            Segmented(DealKind.entries, draft.kind, { stringResource(it.label) }) { onChange(draft.copy(kind = it, value = if (it == DealKind.AMOUNT) "50" else if (it == DealKind.PERCENT) "20" else "")) }

            if (draft.kind != DealKind.GIFT) {
                Label(if (draft.kind == DealKind.PERCENT) Res.string.community_coupon_field_percent else Res.string.community_coupon_field_amount)
                val presets = if (draft.kind == DealKind.PERCENT) listOf("10", "15", "20", "25", "50") else listOf("25", "50", "100")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { preset ->
                        Chip(if (draft.kind == DealKind.PERCENT) "%$preset" else "$preset TL", draft.value == preset) { onChange(draft.copy(value = preset)) }
                    }
                }
            }

            Label(if (draft.kind == DealKind.GIFT) Res.string.community_coupon_field_gift else Res.string.community_coupon_field_item)
            InputBox(draft.item, stringResource(if (draft.kind == DealKind.GIFT) Res.string.community_coupon_item_hint_gift else Res.string.community_coupon_item_hint)) { onChange(draft.copy(item = it.take(60))) }

            Label(Res.string.community_coupon_field_length)
            Segmented(DealLength.entries, draft.length, { stringResource(it.label) }) { onChange(draft.copy(length = it)) }

            Label(Res.string.community_coupon_field_daily)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf<Int?>(null, 20, 40, 100).forEach { limit ->
                    Chip(limit?.toString() ?: stringResource(Res.string.community_coupon_daily_unlimited), draft.dailyLimit == limit) { onChange(draft.copy(dailyLimit = limit)) }
                }
            }
            Text(stringResource(Res.string.community_coupon_once_a_day), color = GatePalette.textSecondary, style = GateType.caption, modifier = Modifier.padding(top = 10.dp, bottom = 24.dp))
        }
        Box(Modifier.fillMaxWidth().background(GatePalette.background).imePadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
            PrimaryPill(stringResource(Res.string.community_coupon_show_qr), Icons.Rounded.QrCode2, enabled = draft.ready, onClick = onNext)
        }
    }
}

@Composable
private fun Label(text: StringResource) {
    Text(stringResource(text), color = GatePalette.textPrimary, style = GateType.label.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.padding(top = 22.dp, bottom = 9.dp))
}

@Composable
private fun <T> Segmented(options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(GatePalette.glass).padding(3.dp)) {
        options.forEach { option ->
            val active = option == selected
            Box(
                Modifier.weight(1f).height(36.dp).clip(CircleShape).background(if (active) GatePalette.textPrimary else Color.Transparent).clickable { onSelect(option) },
                contentAlignment = Alignment.Center,
            ) { Text(label(option), color = if (active) GatePalette.background else GatePalette.textPrimary, style = GateType.caption.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Medium)) }
        }
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(40.dp).clip(CircleShape)
            .background(if (selected) GatePalette.textPrimary else GatePalette.glass)
            .clickable(onClick = onClick).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (selected) GatePalette.background else GatePalette.textPrimary, style = GateType.label.copy(fontWeight = FontWeight.SemiBold)) }
}

@Composable
private fun InputBox(value: String, placeholder: String, onValue: (String) -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier.fillMaxWidth().height(52.dp).clip(shape).background(GatePalette.dock).border(0.5.dp, GatePalette.stroke, shape).padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) Text(placeholder, color = GatePalette.textSecondary, style = GateType.body)
        BasicTextField(
            value, onValue, singleLine = true, textStyle = GateType.body.copy(color = GatePalette.textPrimary),
            cursorBrush = SolidColor(GatePalette.textPrimary), modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** The owner scans this with the phone camera; the page waits here until the venue has signed up. */
@Composable
private fun VenueQr(draft: DealDraft, communityName: String, venueName: String?, onBack: () -> Unit, onDone: () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.event_gate_back), onBack, size = 40.dp)
        }
        Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (venueName == null) {
                Text(stringResource(Res.string.community_coupon_qr_title), color = GatePalette.textPrimary, style = GateType.title.copy(fontSize = 24.sp, lineHeight = 29.sp), textAlign = TextAlign.Center)
                Text(stringResource(Res.string.community_coupon_qr_body), color = GatePalette.textSecondary, style = GateType.meta, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp, start = 12.dp, end = 12.dp))
                Box(
                    Modifier.padding(top = 24.dp).fillMaxWidth(0.78f).aspectRatio(1f).clip(RoundedCornerShape(24.dp)).background(Color.White)
                        .border(0.5.dp, GatePalette.stroke, RoundedCornerShape(24.dp)).padding(20.dp),
                ) {
                    Image(rememberQrCodePainter("https://good4tr.com/mekan/kayit?davet=ornek"), null, Modifier.fillMaxSize())
                }
                Text(draft.headline(), color = GatePalette.textPrimary, style = GateType.body.copy(fontWeight = FontWeight.SemiBold), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 18.dp))
                Text(communityName, color = GatePalette.textSecondary, style = GateType.caption.copy(fontSize = 13.sp))
                Row(
                    Modifier.padding(top = 22.dp).clip(CircleShape).background(GatePalette.glass).padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(color = GatePalette.textSecondary, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(9.dp))
                    Text(stringResource(Res.string.community_coupon_qr_waiting), color = GatePalette.textSecondary, style = GateType.caption.copy(fontSize = 13.sp))
                }
            } else {
                Box(Modifier.size(84.dp).clip(CircleShape).background(GatePalette.success), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(44.dp))
                }
                Text(stringResource(Res.string.community_coupon_live_title), color = GatePalette.textPrimary, style = GateType.title.copy(fontSize = 26.sp, lineHeight = 31.sp), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 20.dp))
                Text(stringResource(Res.string.community_coupon_live_body, venueName), color = GatePalette.textSecondary, style = GateType.meta, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp, start = 16.dp, end = 16.dp))
                Column(
                    Modifier.padding(top = 24.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(GatePalette.glass).padding(16.dp),
                ) {
                    Text(venueName.uppercase(), color = GatePalette.textSecondary, style = GateType.caption.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp))
                    Text(draft.headline(), color = GatePalette.textPrimary, style = GateType.title.copy(fontSize = 19.sp, lineHeight = 23.sp), modifier = Modifier.padding(top = 3.dp))
                    Text(
                        listOfNotNull(stringResource(draft.length.label), draft.dailyLimit?.let { stringResource(Res.string.community_panel_coupon_daily, it) }).joinToString(" · "),
                        color = GatePalette.textSecondary, style = GateType.caption.copy(fontSize = 13.sp), modifier = Modifier.padding(top = 3.dp),
                    )
                }
            }
        }
        if (venueName != null) Box(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            PrimaryPill(stringResource(Res.string.community_coupon_done), null, onClick = onDone)
        }
    }
}
