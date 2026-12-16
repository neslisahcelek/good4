package com.good4.community

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Notes
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.good4.core.presentation.GatePalette
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Create / edit an event the way Luma does: the cover first, the name as a large borderless field,
 * then time, place and description as rows, and the rarer settings grouped under "Etkinlik seçenekleri".
 * Pure UI: every change goes back through [onDraftChange]; validation stays in the ViewModel.
 */
@Composable
internal fun EventEditorPage(
    isNew: Boolean,
    draft: CommunityEntryDto,
    cover: Any?,
    fieldErrors: Map<EventField, String>,
    saving: Boolean,
    canDraft: Boolean,
    customEnd: Boolean,
    onCustomEnd: (Boolean) -> Unit,
    onDraftChange: (CommunityEntryDto) -> Unit,
    onPickCover: () -> Unit,
    onPickDate: (ScheduleField) -> Unit,
    onPickTime: (ScheduleField) -> Unit,
    onClose: () -> Unit,
    onPreview: () -> Unit,
    onSaveDraft: () -> Unit,
    onPublish: () -> Unit,
    /** One line above the dock: the save error, the photo error or a field summary. */
    message: String? = null,
    /** True while a picked photo is being prepared; saving waits for it. */
    preparing: Boolean = false,
    /** Only for communities with stickers: the row that picks what attendees earn. */
    stickerRow: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (GatePalette.isDark) DarkPageSystemBars()
    val scroll = rememberScrollState()
    val coverModel = cover ?: draft.imageUrl.takeIf { it.isNotBlank() }
    ProvideGateType {
        Box(modifier.fillMaxSize().background(GatePalette.background)) {
            if (coverModel is String) Backdrop(coverModel)
            Column(
                Modifier.fillMaxSize().verticalScroll(scroll).statusBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 64.dp, bottom = 140.dp),
            ) {
                CoverSlot(coverModel, enabled = !saving, onPick = onPickCover)
                NameField(draft.title, fieldErrors[EventField.TITLE], !saving) { onDraftChange(draft.copy(title = it)) }
                CategoryChips(draft.categoryId, !saving, fieldErrors[EventField.CATEGORY]) { onDraftChange(draft.copy(categoryId = it)) }

                Spacer(Modifier.height(18.dp))
                TimeCard(draft, fieldErrors, !saving, customEnd, onCustomEnd, onDraftChange, onPickDate, onPickTime)

                Spacer(Modifier.height(10.dp))
                EditorCard {
                    InputRow(
                        Icons.Rounded.LocationOn, draft.location, stringResource(Res.string.event_editor_location_hint),
                        fieldErrors[EventField.LOCATION], !saving,
                    ) { onDraftChange(draft.copy(location = it)) }
                }
                Spacer(Modifier.height(10.dp))
                EditorCard {
                    InputRow(
                        Icons.Outlined.Notes, draft.description, stringResource(Res.string.event_editor_description_hint),
                        fieldErrors[EventField.DESCRIPTION], !saving, singleLine = false,
                    ) { onDraftChange(draft.copy(description = it)) }
                }

                Text(
                    stringResource(Res.string.event_editor_options), color = GatePalette.textPrimary, style = GateType.title.copy(fontSize = 17.sp, lineHeight = 22.sp),
                    modifier = Modifier.padding(top = 26.dp, bottom = 10.dp),
                )
                EditorCard {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.PeopleOutline, null, tint = GatePalette.textSecondary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(Res.string.community_kontenjan), color = GatePalette.textPrimary, style = GateType.body, modifier = Modifier.weight(1f))
                        SmallField(
                            value = draft.capacity.takeIf { it > 0 }?.toString().orEmpty(),
                            hint = stringResource(Res.string.event_editor_capacity_hint),
                            enabled = !saving, number = true,
                        ) { text -> onDraftChange(draft.copy(capacity = text.filter(Char::isDigit).take(5).toIntOrNull() ?: 0)) }
                    }
                }
                fieldErrors[EventField.CAPACITY]?.let { FieldNote(it) }
                stickerRow?.let {
                    Spacer(Modifier.height(10.dp))
                    it()
                    fieldErrors[EventField.STICKER]?.let { note -> FieldNote(note) }
                }
            }
            EditorTopBar(
                title = stringResource(if (isNew) Res.string.community_yeni_etkinlik else Res.string.community_etkinligi_duzenle),
                scrolled = scroll.value > 24, onClose = onClose, onPreview = onPreview,
            )
            EditorDock(canDraft, saving || preparing, isNew, message, onSaveDraft, onPublish, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** Luma's square frame. Empty, it invites the Instagram post; filled, the post is fitted in whole. */
@Composable
private fun CoverSlot(model: Any?, enabled: Boolean, onPick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).background(GatePalette.glass)
            .border(0.5.dp, GatePalette.stroke, shape).clickable(enabled = enabled, onClick = onPick),
        contentAlignment = Alignment.Center,
    ) {
        if (model != null) {
            FittedPoster(model, null, Modifier.fillMaxSize())
            Row(
                Modifier.align(Alignment.TopEnd).padding(12.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.AddPhotoAlternate, null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(Res.string.event_editor_cover_change), color = Color.White, style = GateType.label)
            }
        } else {
            Column(Modifier.padding(horizontal = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(GatePalette.glassStrong), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.AddPhotoAlternate, null, tint = GatePalette.textPrimary, modifier = Modifier.size(24.dp))
                }
                Text(stringResource(Res.string.event_editor_cover_add), color = GatePalette.textPrimary, style = GateType.body, modifier = Modifier.padding(top = 12.dp))
                Text(
                    stringResource(Res.string.event_editor_cover_hint), color = GatePalette.textSecondary, style = GateType.meta.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun NameField(value: String, error: String?, enabled: Boolean, onChange: (String) -> Unit) {
    val style = GateType.display.copy(fontSize = 28.sp, lineHeight = 33.sp)
    Box(Modifier.fillMaxWidth().padding(top = 20.dp)) {
        if (value.isEmpty()) Text(stringResource(Res.string.event_editor_name_hint), color = GatePalette.textSecondary.copy(alpha = 0.6f), style = style)
        BasicTextField(
            value, onChange, enabled = enabled, modifier = Modifier.fillMaxWidth(),
            textStyle = style.copy(color = GatePalette.textPrimary), cursorBrush = SolidColor(GatePalette.success),
        )
    }
    error?.let { FieldNote(it) }
}

@Composable
private fun CategoryChips(selectedId: String, enabled: Boolean, error: String?, onSelect: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 14.dp).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        EventCategory.entries.forEach { category ->
            val active = category.id == selectedId
            Row(
                Modifier.height(32.dp).clip(CircleShape)
                    .background(if (active) GatePalette.textPrimary else GatePalette.glass)
                    .border(0.5.dp, if (active) Color.Transparent else GatePalette.stroke, CircleShape)
                    .clickable(enabled = enabled) { onSelect(category.id) }.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(category.label, color = if (active) GatePalette.background else GatePalette.textPrimary, style = GateType.label)
            }
        }
    }
    error?.let { FieldNote(it) }
}

/** Start and end in one card, Luma-style, with the quick lengths underneath. */
@Composable
private fun TimeCard(
    draft: CommunityEntryDto,
    errors: Map<EventField, String>,
    enabled: Boolean,
    customEnd: Boolean,
    onCustomEnd: (Boolean) -> Unit,
    onDraftChange: (CommunityEntryDto) -> Unit,
    onPickDate: (ScheduleField) -> Unit,
    onPickTime: (ScheduleField) -> Unit,
) {
    EditorCard {
        TimeRow(stringResource(Res.string.community_baslangic), GatePalette.success, draft.date, draft.time, errors[EventField.START] != null, enabled,
            { onPickDate(ScheduleField.START) }, { onPickTime(ScheduleField.START) })
        Box(Modifier.padding(start = 36.dp).fillMaxWidth().height(0.5.dp).background(GatePalette.stroke))
        TimeRow(stringResource(Res.string.community_bitis), GatePalette.textSecondary, draft.endDate, draft.endTime, errors[EventField.END] != null,
            enabled && customEnd, { onPickDate(ScheduleField.END) }, { onPickTime(ScheduleField.END) })
    }
    (errors[EventField.START] ?: errors[EventField.END])?.let { FieldNote(it) }
    val matched = draft.matchingDuration()
    val ready = draft.date.isNotBlank() && draft.time.isNotBlank()
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        EventDuration.entries.forEach { option ->
            val active = if (option == EventDuration.CUSTOM) customEnd else !customEnd && matched == option
            Box(
                Modifier.weight(if (option == EventDuration.ALL_DAY) 1.3f else 1f).height(32.dp).clip(CircleShape)
                    .background(if (active) GatePalette.textPrimary else GatePalette.glass)
                    .border(0.5.dp, if (active) Color.Transparent else GatePalette.stroke, CircleShape)
                    .alpha(if (enabled && ready) 1f else 0.45f)
                    .clickable(enabled = enabled && ready) {
                        if (option == EventDuration.CUSTOM) onCustomEnd(true)
                        else { onCustomEnd(false); onDraftChange(draft.withDuration(option)) }
                    },
                contentAlignment = Alignment.Center,
            ) { Text(option.shortLabel, color = if (active) GatePalette.background else GatePalette.textPrimary, style = GateType.label, maxLines = 1) }
        }
    }
}

@Composable
private fun TimeRow(label: String, dot: Color, date: String, time: String, error: Boolean, enabled: Boolean, onDate: () -> Unit, onTime: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(14.dp))
        Text(label, color = GatePalette.textPrimary, style = GateType.body, modifier = Modifier.weight(1f))
        ValuePill(eventShortDate(date) ?: stringResource(Res.string.community_tarih_sec), date.isBlank(), error, enabled, onDate)
        Spacer(Modifier.width(6.dp))
        ValuePill(time.ifBlank { stringResource(Res.string.community_sec) }, time.isBlank(), error, enabled, onTime)
    }
}

@Composable
private fun ValuePill(text: String, placeholder: Boolean, error: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier.height(34.dp).clip(shape).background(GatePalette.glassStrong)
            .border(if (error) 1.dp else 0.dp, if (error) GatePalette.error else Color.Transparent, shape)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, color = if (placeholder) GatePalette.textSecondary else GatePalette.textPrimary,
            style = GateType.label.copy(fontSize = 14.sp), modifier = Modifier.alpha(if (enabled) 1f else 0.5f),
        )
    }
}

@Composable
internal fun InputRow(icon: ImageVector, value: String, hint: String, error: String?, enabled: Boolean, singleLine: Boolean = true, onChange: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top) {
        Icon(icon, null, tint = GatePalette.textSecondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(hint, color = GatePalette.textSecondary, style = GateType.body.copy(fontWeight = FontWeight.Normal))
            BasicTextField(
                value, onChange, enabled = enabled, singleLine = singleLine, modifier = Modifier.fillMaxWidth().heightIn(min = if (singleLine) 0.dp else 72.dp),
                textStyle = GateType.body.copy(fontWeight = FontWeight.Normal, color = GatePalette.textPrimary), cursorBrush = SolidColor(GatePalette.success),
            )
        }
    }
    error?.let { Box(Modifier.padding(start = 46.dp, bottom = 10.dp)) { FieldNote(it) } }
}

@Composable
private fun SmallField(value: String, hint: String, enabled: Boolean, number: Boolean, onChange: (String) -> Unit) {
    val style: TextStyle = GateType.body.copy(fontWeight = FontWeight.Normal, textAlign = TextAlign.End)
    Box(Modifier.width(110.dp), contentAlignment = Alignment.CenterEnd) {
        if (value.isEmpty()) Text(hint, color = GatePalette.textSecondary, style = style)
        BasicTextField(
            value, onChange, enabled = enabled, singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
            textStyle = style.copy(color = GatePalette.textPrimary), cursorBrush = SolidColor(GatePalette.success),
        )
    }
}

@Composable
internal fun EditorCard(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(GatePalette.glass).border(0.5.dp, GatePalette.stroke, shape), content = content)
}

@Composable
internal fun FieldNote(text: String) {
    Text(text, color = GatePalette.error, style = GateType.meta.copy(fontSize = 13.sp), modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun EditorTopBar(title: String, scrolled: Boolean, onClose: () -> Unit, onPreview: () -> Unit) {
    Box(Modifier.fillMaxWidth().background(if (scrolled) GatePalette.background else Color.Transparent)) {
        if (scrolled) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(0.5.dp).background(GatePalette.stroke))
        Box(Modifier.fillMaxWidth().statusBarsPadding().height(60.dp).padding(horizontal = 16.dp)) {
            GlassCircle(Icons.Rounded.Close, stringResource(Res.string.notification_close), onClose, Modifier.align(Alignment.CenterStart))
            Text(title, color = GatePalette.textPrimary, style = GateType.body.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.align(Alignment.Center))
            GlassCircle(Icons.Rounded.Visibility, stringResource(Res.string.community_onizle), onPreview, Modifier.align(Alignment.CenterEnd))
        }
    }
}

/** Same floating capsule as the event page: the quiet choice on the left, the main one on the right. */
@Composable
private fun EditorDock(canDraft: Boolean, saving: Boolean, isNew: Boolean, message: String?, onSaveDraft: () -> Unit, onPublish: () -> Unit, modifier: Modifier) {
    Column(
        modifier.fillMaxWidth()
            .background(Brush.verticalGradient(0f to Color.Transparent, 0.3f to GatePalette.background.copy(alpha = 0.94f), 0.5f to GatePalette.background))
            .navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 30.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (message != null) Text(
            message, color = GatePalette.error, style = GateType.meta.copy(fontSize = 13.sp), textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
        )
        Row(
            Modifier.fillMaxWidth().clip(CircleShape).background(GatePalette.dock).border(0.5.dp, GatePalette.stroke, CircleShape).padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (canDraft) {
                Box(
                    Modifier.weight(1f).height(50.dp).clip(CircleShape).background(GatePalette.glassStrong).clickable(enabled = !saving, onClick = onSaveDraft),
                    contentAlignment = Alignment.Center,
                ) { Text(stringResource(Res.string.community_taslak_kaydet), color = GatePalette.textPrimary, style = GateType.body.copy(fontWeight = FontWeight.SemiBold)) }
            }
            Box(
                Modifier.weight(1f).height(50.dp).clip(CircleShape).background(GatePalette.textPrimary).alpha(if (saving) 0.5f else 1f)
                    .clickable(enabled = !saving, onClick = onPublish),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(if (isNew || canDraft) Res.string.community_yayinla else Res.string.campus_closet_save),
                    color = GatePalette.background, style = GateType.body.copy(fontWeight = FontWeight.SemiBold),
                )
            }
        }
    }
}
