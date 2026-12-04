package com.good4.core.presentation.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.good4.community.GateType
import com.good4.core.presentation.GatePalette

/*
 * Grouped settings rows in the event pages' language (iOS inset-grouped lists, Luma's quiet chrome):
 * a small grey section label, then one rounded group whose rows are split by hairlines.
 */

@Composable
internal fun SettingsSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, color = GatePalette.textSecondary, style = GateType.label, modifier = modifier.padding(start = 4.dp, top = 28.dp, bottom = 8.dp))
}

@Composable
internal fun SettingsGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(GatePalette.dock).border(0.5.dp, GatePalette.stroke, shape), content = content)
}

@Composable
internal fun SettingsHairline(inset: androidx.compose.ui.unit.Dp = 16.dp) {
    Box(Modifier.padding(start = inset).fillMaxWidth().height(0.5.dp).background(GatePalette.stroke))
}

/** A read-only label on the left, its value on the right. */
@Composable
internal fun SettingsFactRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(end = 16.dp))
        Text(
            value, color = GatePalette.textPrimary, style = GateType.meta.copy(fontWeight = FontWeight.Medium),
            textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
    }
}

/** A tappable row: optional icon, title (and a line under it), a chevron unless [chevron] is false. */
@Composable
internal fun SettingsLinkRow(
    title: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    subtitle: String? = null,
    tint: Color = GatePalette.textPrimary,
    chevron: Boolean = true,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).heightIn(min = 52.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val alpha = if (enabled) 1f else 0.45f
        if (icon != null) {
            Icon(icon, null, tint = tint.copy(alpha = alpha), modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = tint.copy(alpha = alpha), style = GateType.body)
            if (subtitle != null) Text(subtitle, color = GatePalette.textSecondary, style = GateType.caption.copy(fontSize = 12.5.sp, lineHeight = 16.sp), modifier = Modifier.padding(top = 2.dp))
        }
        trailing?.invoke()
        if (chevron) Icon(Icons.Rounded.ChevronRight, null, tint = GatePalette.textSecondary, modifier = Modifier.size(20.dp))
    }
}

/** A row with an on/off toggle drawn in the page's palette. */
@Composable
internal fun SettingsToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector? = null,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    SettingsLinkRow(
        title = title, onClick = { onCheckedChange(!checked) }, icon = icon, subtitle = subtitle, chevron = false, enabled = enabled,
        trailing = { Spacer(Modifier.width(12.dp)); GateToggle(checked) },
    )
}

@Composable
internal fun GateToggle(checked: Boolean) {
    val track by animateColorAsState(if (checked) GatePalette.success else GatePalette.glassStrong)
    val offset by animateDpAsState(if (checked) 20.dp else 0.dp)
    Box(Modifier.size(width = 51.dp, height = 31.dp).clip(CircleShape).background(track).padding(2.dp)) {
        Box(Modifier.offset(x = offset).size(27.dp).clip(CircleShape).background(Color.White))
    }
}

/** A title with a line under it, then a row of equal segments; the chosen one is a raised pill. */
@Composable
internal fun <T> SettingsSegmentedRow(
    title: String,
    subtitle: String?,
    icon: ImageVector?,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, null, tint = GatePalette.textPrimary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, color = GatePalette.textPrimary, style = GateType.body)
                if (subtitle != null) Text(subtitle, color = GatePalette.textSecondary, style = GateType.caption.copy(fontSize = 12.5.sp, lineHeight = 16.sp), modifier = Modifier.padding(top = 2.dp))
            }
        }
        Row(
            Modifier.padding(top = 12.dp).fillMaxWidth().height(38.dp).clip(CircleShape).background(GatePalette.glass).padding(3.dp),
        ) {
            options.forEach { (value, label) ->
                val on = value == selected
                val fill by animateColorAsState(if (on) GatePalette.background else Color.Transparent)
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(CircleShape).background(fill)
                        .then(if (on) Modifier.border(0.5.dp, GatePalette.stroke, CircleShape) else Modifier)
                        .clickable { onSelect(value) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label, color = if (on) GatePalette.textPrimary else GatePalette.textSecondary,
                        style = GateType.label.copy(fontSize = 13.5.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium),
                    )
                }
            }
        }
    }
}

/** An editable text value inside a group: the label sits small above what the user types. */
@Composable
internal fun SettingsFieldRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(label, color = GatePalette.textSecondary, style = GateType.caption)
        Box(Modifier.fillMaxWidth().padding(top = 3.dp)) {
            if (value.isEmpty() && placeholder.isNotEmpty()) Text(placeholder, color = GatePalette.textSecondary.copy(alpha = 0.6f), style = GateType.body.copy(fontWeight = FontWeight.Normal))
            BasicTextField(
                value = value, onValueChange = onValueChange, enabled = enabled, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                textStyle = GateType.body.copy(color = if (enabled) GatePalette.textPrimary else GatePalette.textSecondary, fontWeight = FontWeight.Normal),
                cursorBrush = SolidColor(GatePalette.textPrimary), modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** A value picked from a list: tapping opens a sheet with the options and a check on the current one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsChoiceRow(
    label: String,
    value: String,
    placeholder: String,
    options: List<String>,
    enabled: Boolean,
    onSelect: (String) -> Unit,
    emptyText: String? = null,
) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled) { open = true }.heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(end = 16.dp))
        Text(
            value.ifBlank { placeholder }, color = if (value.isBlank()) GatePalette.textSecondary.copy(alpha = 0.7f) else GatePalette.textPrimary,
            style = GateType.meta.copy(fontWeight = FontWeight.Medium), textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(6.dp))
        Icon(Icons.Rounded.UnfoldMore, null, tint = GatePalette.textSecondary, modifier = Modifier.size(18.dp))
    }
    if (open) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { open = false }, sheetState = sheetState, containerColor = GatePalette.background) {
            Text(label, color = GatePalette.textPrimary, style = GateType.title, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
            if (options.isEmpty()) {
                Text(emptyText ?: placeholder, color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(20.dp))
            } else LazyColumn(Modifier.fillMaxWidth().fillMaxHeight(0.8f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp)) {
                items(options, key = { it }) { option ->
                    val selected = option == value
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(if (selected) GatePalette.glass else Color.Transparent)
                            .clickable { onSelect(option); open = false }.padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(option, color = GatePalette.textPrimary, style = GateType.body.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal), modifier = Modifier.weight(1f))
                        if (selected) Icon(Icons.Rounded.Check, null, tint = GatePalette.success, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

/** The one strong action of a form: an ink pill, with a spinner while it runs. */
@Composable
internal fun SettingsPrimaryButton(text: String, enabled: Boolean, busy: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val active = enabled || busy
    Box(
        modifier.fillMaxWidth().height(52.dp).clip(CircleShape)
            .background(if (active) GatePalette.textPrimary else GatePalette.glassStrong)
            .clickable(enabled = enabled && !busy, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (busy) {
                androidx.compose.material3.CircularProgressIndicator(color = GatePalette.background, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, color = if (active) GatePalette.background else GatePalette.textSecondary, style = GateType.label.copy(fontSize = 15.sp))
        }
    }
}
