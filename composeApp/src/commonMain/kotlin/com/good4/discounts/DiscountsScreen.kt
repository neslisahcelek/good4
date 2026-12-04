package com.good4.discounts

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.good4.community.DarkPageSystemBars
import com.good4.community.ErrorLine
import com.good4.community.GateType
import com.good4.community.GlassCircle
import com.good4.community.LoadingLine
import com.good4.community.ProvideGateType
import com.good4.community.ShowMoreLine
import com.good4.core.presentation.GatePalette
import com.good4.core.presentation.Good4Theme
import com.good4.core.presentation.components.SettingsFactRow
import com.good4.core.presentation.components.SettingsGroup
import com.good4.core.presentation.components.SettingsHairline
import com.good4.core.presentation.components.SettingsLinkRow
import com.good4.core.presentation.components.SettingsPrimaryButton
import good4.composeapp.generated.resources.*
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun DiscountsScreen(onBack: () -> Unit, viewModel: DiscountViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    DiscountsContent(state, onBack, viewModel::refresh, viewModel::loadMore, viewModel::select, viewModel::issue, viewModel::locationOpenResult)
}

/**
 * Partner discounts in the event pages' language: one ticket per deal with the amount as the headline,
 * and the deal itself in a bottom sheet with its terms, place and the checkout code. Pure UI.
 */
@Composable
internal fun DiscountsContent(state: DiscountState, onBack: () -> Unit, onRefresh: () -> Unit, onMore: () -> Unit, onSelect: (Discount?) -> Unit, onIssue: () -> Unit, onLocationResult: (Boolean) -> Unit) {
    if (GatePalette.isDark) DarkPageSystemBars()
    ProvideGateType {
        Box(Modifier.fillMaxSize().background(GatePalette.background)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().statusBarsPadding().padding(top = 56.dp),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "title") {
                    Column(Modifier.padding(bottom = 6.dp)) {
                        Text(stringResource(Res.string.discount_title), color = GatePalette.textPrimary, style = GateType.display.copy(fontSize = 30.sp, lineHeight = 35.sp))
                        Text(stringResource(Res.string.discount_hint), color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                state.error?.let { error -> item(key = "error") { ErrorLine(error.asString(), onRefresh) } }
                if (state.loading && state.discounts.isEmpty()) item(key = "loading") { LoadingLine() }
                if (!state.loading && state.error == null && state.discounts.isEmpty()) item(key = "empty") {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(GatePalette.glass).padding(vertical = 32.dp, horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(Icons.Outlined.LocalOffer, null, tint = GatePalette.textSecondary, modifier = Modifier.size(26.dp))
                        Text(stringResource(Res.string.discount_empty), color = GatePalette.textSecondary, style = GateType.meta, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                    }
                }
                items(state.discounts, key = Discount::id) { discount -> DiscountTicket(discount) { onSelect(discount) } }
                if (state.nextCursor != null) item(key = "more") {
                    if (state.loading) LoadingLine() else ShowMoreLine(stringResource(Res.string.discount_more), onMore)
                }
            }
            Box(Modifier.fillMaxWidth().background(GatePalette.background).statusBarsPadding().height(56.dp).padding(horizontal = 20.dp)) {
                GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.discount_back), onBack, Modifier.align(Alignment.CenterStart), size = 40.dp)
                Text(stringResource(Res.string.discount_title), color = GatePalette.textPrimary, style = GateType.headline, modifier = Modifier.align(Alignment.Center))
                if (!state.loading) GlassCircle(Icons.Rounded.Refresh, stringResource(Res.string.discount_refresh), onRefresh, Modifier.align(Alignment.CenterEnd), size = 40.dp)
            }
            DiscountSheet(state, onClose = { onSelect(null) }, onIssue = onIssue, onLocationResult = onLocationResult)
        }
    }
}

/** A ticket: the amount on the left stub, the business and the deal beside it, the last day under them. */
@Composable
private fun DiscountTicket(discount: Discount, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(shape).background(GatePalette.dock).border(0.5.dp, GatePalette.stroke, shape).clickable(onClick = onClick),
    ) {
        Column(
            Modifier.width(92.dp).fillMaxHeight().background(GatePalette.success.copy(alpha = 0.12f)).padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Text(stringResource(Res.string.discount_percent_short, discount.data.discountValue), color = GatePalette.success, style = GateType.figure(28.sp))
            Text(stringResource(Res.string.community_coupon_stub_discount), color = GatePalette.success, style = GateType.caption)
        }
        // The perforation between the stub and the deal.
        Box(Modifier.fillMaxHeight().width(0.5.dp).background(GatePalette.stroke))
        Column(Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(discount.data.businessName, color = GatePalette.textPrimary, style = GateType.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(discount.data.title, color = GatePalette.textSecondary, style = GateType.meta.copy(fontSize = 13.sp), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(Res.string.discount_until, discountDate(discount.data.endsAt)), color = GatePalette.textSecondary,
                    style = GateType.caption.copy(fontWeight = FontWeight.Normal), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(Res.string.community_coupon_get_code), color = GatePalette.background, style = GateType.caption,
                    modifier = Modifier.padding(start = 8.dp).clip(CircleShape).background(GatePalette.textPrimary).padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }
}

/** The selected deal as a bottom sheet: amount, terms, dates, place, then the code or the button that makes it. */
@Composable
private fun DiscountSheet(state: DiscountState, onClose: () -> Unit, onIssue: () -> Unit, onLocationResult: (Boolean) -> Unit) {
    val discount = state.selected
    val uriHandler = LocalUriHandler.current
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(discount != null, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)).clickable(remember { MutableInteractionSource() }, null, onClick = onClose))
        }
        AnimatedVisibility(
            discount != null, modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
        ) {
            val item = discount ?: return@AnimatedVisibility
            Column(
                Modifier.fillMaxWidth().heightIn(max = 680.dp).clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(GatePalette.background)
                    .clickable(remember { MutableInteractionSource() }, null) {}
                    .verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 4.dp).clip(CircleShape).background(GatePalette.stroke))
                Text(item.data.businessName, color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 16.dp))
                Text(stringResource(Res.string.discount_percentage, item.data.discountValue), color = GatePalette.textPrimary, style = GateType.figure(34.sp), modifier = Modifier.padding(top = 2.dp))
                Text(item.data.title, color = GatePalette.textPrimary, style = GateType.body, modifier = Modifier.padding(top = 4.dp))

                if (state.code != null && state.seconds > 0) {
                    CheckoutCode(state.code, state.seconds, stringResource(Res.string.discount_tell))
                }

                if (item.data.conditions.isNotBlank()) {
                    Text(stringResource(Res.string.discount_conditions), color = GatePalette.textSecondary, style = GateType.caption, modifier = Modifier.padding(top = 20.dp, start = 4.dp, bottom = 6.dp))
                    Text(
                        item.data.conditions, color = GatePalette.textPrimary, style = GateType.meta.copy(lineHeight = 20.sp),
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(GatePalette.glass).padding(14.dp),
                    )
                }
                SettingsGroup(Modifier.padding(top = 14.dp)) {
                    SettingsFactRow(stringResource(Res.string.discount_start_label), discountDate(item.data.startsAt))
                    SettingsHairline()
                    SettingsFactRow(stringResource(Res.string.discount_end_label), discountDate(item.data.endsAt))
                    if (item.data.mapsUrl.isNotBlank()) {
                        SettingsHairline()
                        SettingsLinkRow(
                            stringResource(Res.string.discount_maps), { onLocationResult(runCatching { uriHandler.openUri(item.data.mapsUrl) }.isSuccess) },
                            Icons.Outlined.LocationOn, chevron = false,
                            trailing = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = GatePalette.textSecondary, modifier = Modifier.size(16.dp)) },
                        )
                    }
                }
                state.locationError?.let { Text(it.asString(), color = GatePalette.error, style = GateType.caption, modifier = Modifier.padding(top = 8.dp, start = 4.dp)) }
                Text(stringResource(Res.string.discount_daily), color = GatePalette.textSecondary, style = GateType.caption.copy(fontWeight = FontWeight.Normal, lineHeight = 17.sp), modifier = Modifier.padding(top = 12.dp, start = 4.dp, end = 4.dp))
                state.codeMessage?.let { Text(it.asString(), color = GatePalette.error, style = GateType.meta, modifier = Modifier.padding(top = 10.dp, start = 4.dp)) }
                if (state.code == null || state.seconds <= 0) {
                    SettingsPrimaryButton(
                        stringResource(if (state.issuing) Res.string.discount_generating else Res.string.discount_checkout),
                        enabled = !state.issuing, busy = state.issuing, onClick = onIssue, modifier = Modifier.padding(top = 16.dp),
                    )
                }
                Text(
                    stringResource(Res.string.discount_close), color = GatePalette.textSecondary, style = GateType.label, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp).fillMaxWidth().clip(CircleShape).clickable(onClick = onClose).padding(vertical = 12.dp),
                )
            }
        }
    }
}

/** The code the cashier reads: big digits on an ink card, with the time it stays valid. */
@Composable
private fun CheckoutCode(code: String, seconds: Int, hint: String) {
    Column(
        Modifier.padding(top = 18.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(GatePalette.textPrimary).padding(vertical = 22.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(code, color = GatePalette.background, style = GateType.figure(48.sp).copy(letterSpacing = 8.sp))
        Text(
            stringResource(Res.string.discount_remaining, "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"),
            color = GatePalette.background, style = GateType.label,
            modifier = Modifier.padding(top = 10.dp).clip(CircleShape).background(GatePalette.background.copy(alpha = 0.14f)).padding(horizontal = 12.dp, vertical = 6.dp),
        )
        Text(hint, color = GatePalette.background.copy(alpha = 0.7f), style = GateType.caption.copy(fontWeight = FontWeight.Normal), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
    }
}

@Composable
private fun discountDate(seconds: Long): String {
    val date = Instant.fromEpochSeconds(seconds).toLocalDateTime(TimeZone.of("Europe/Istanbul"))
    return stringResource(Res.string.discount_date, date.dayOfMonth, date.monthNumber, date.year, "${date.hour.toString().padStart(2, '0')}:${date.minute.toString().padStart(2, '0')}")
}

@Preview
@Composable
private fun DiscountsPreview() {
    Good4Theme {
        DiscountsContent(DiscountState(discounts = listOf(Discount("coffee", BusinessDiscountDto(businessName = "Kampüs Kahve", title = "Kahvelerde indirim", conditions = "Sıcak kahvelerde geçerlidir.", discountValue = 20, startsAt = 1791705600, endsAt = 1792569600)))), {}, {}, {}, {}, {}, {})
    }
}
