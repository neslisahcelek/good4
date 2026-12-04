package com.good4.campuscloset

import com.good4.core.presentation.components.StandardButtonLoadingIndicatorSize
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.good4.core.presentation.*
import com.good4.core.presentation.components.Good4Scaffold
import com.good4.core.presentation.components.Good4TopBar
import com.good4.core.presentation.components.ProductImagePicker
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import com.good4.community.DarkPageSystemBars
import com.good4.community.GateType
import com.good4.community.GlassCircle
import com.good4.community.ProvideGateType
import com.good4.core.presentation.components.SettingsGroup
import com.good4.core.presentation.components.SettingsHairline
import com.good4.core.presentation.components.SettingsPrimaryButton
import com.good4.core.presentation.components.SettingsSectionLabel
import com.good4.core.presentation.components.SettingsToggleRow
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun CampusClosetNewListingScreen(
    onBack: () -> Unit,
    onOpenMyListings: () -> Unit,
    viewModel: CampusClosetNewListingViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    CampusClosetNewListingContent(
        state = state, onBack = onBack, onOpenMyListings = onOpenMyListings,
        onCategory = viewModel::setCategory, onCondition = viewModel::setCondition,
        onTitle = viewModel::setTitle, onDescription = viewModel::setDescription,
        onPrice = viewModel::setPrice, onFree = viewModel::setFree,
        onAddPhoto = viewModel::addPhoto, onRemovePhoto = viewModel::removePhoto,
        onError = viewModel::showError, onSubmit = viewModel::submit
    )
}

/**
 * The sell form in the event pages' language: three photo squares, category and condition as pills,
 * the words in one grouped list, the price with a free switch, and one ink button at the bottom that
 * says what is still missing until it can send. Pure UI.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun CampusClosetNewListingContent(
    state: CampusClosetNewListingState,
    onBack: () -> Unit,
    onOpenMyListings: () -> Unit,
    onCategory: (String) -> Unit,
    onCondition: (String) -> Unit,
    onTitle: (String) -> Unit,
    onDescription: (String) -> Unit,
    onPrice: (String) -> Unit,
    onFree: (Boolean) -> Unit,
    onAddPhoto: (ByteArray) -> Unit,
    onRemovePhoto: (Int) -> Unit,
    onError: (String) -> Unit,
    onSubmit: () -> Unit
) {
    var pickingPhoto by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val dismissKeyboard = {
        focusManager.clearFocus()
        keyboardController?.hide()
        Unit
    }
    if (GatePalette.isDark) DarkPageSystemBars()
    ProvideGateType {
        Box(
            Modifier.fillMaxSize().background(GatePalette.background)
                .pointerInput(focusManager, keyboardController) { detectTapGestures(onTap = { dismissKeyboard() }) }
        ) {
            if (state.submitted) {
                SubmittedState(onOpenMyListings, onBack)
            } else Column(Modifier.fillMaxSize().imePadding()) {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).statusBarsPadding()
                        .padding(top = 56.dp, bottom = 24.dp).padding(horizontal = 20.dp)
                ) {
                    Text(stringResource(Res.string.campus_closet_create_listing), color = GatePalette.textPrimary, style = GateType.display)
                    Text(stringResource(Res.string.campus_closet_dolabinda_yer_ac_kampuste_paylas), color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 4.dp))

                    SettingsSectionLabel(stringResource(Res.string.campus_closet_fotograflar))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        repeat(CampusClosetLimits.MAX_PHOTOS) { index ->
                            PhotoSlot(
                                bytes = state.photos.getOrNull(index), index = index,
                                enabled = !state.submitting && index <= state.photos.size,
                                modifier = Modifier.weight(1f),
                                onAdd = { dismissKeyboard(); pickingPhoto = true }, onRemove = { onRemovePhoto(index) }
                            )
                        }
                    }
                    Text(
                        stringResource(Res.string.campus_closet_ilk_fotograf_ilanin_kapak_gorseli_olur_urunu_farkli_acilardan),
                        color = GatePalette.textSecondary, style = GateType.caption.copy(fontWeight = FontWeight.Normal, fontSize = 12.5.sp, lineHeight = 17.sp),
                        modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                    )

                    SettingsSectionLabel(stringResource(Res.string.campus_closet_kategori))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        MARKET_CATEGORIES.forEach { (id, label) ->
                            val style = CATEGORY_STYLES.getValue(id)
                            ChoicePill(stringResource(label), state.category == id, !state.submitting, style.icon, style.accent) { onCategory(id) }
                        }
                    }

                    SettingsSectionLabel(stringResource(Res.string.campus_closet_urunun_durumu))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        MARKET_CONDITIONS.forEach { (id, label) ->
                            ChoicePill(stringResource(label), state.condition == id, !state.submitting) { onCondition(id) }
                        }
                    }

                    SettingsSectionLabel(stringResource(Res.string.campus_closet_urun_bilgisi))
                    SettingsGroup {
                        FormField(
                            label = stringResource(Res.string.campus_closet_baslik),
                            counter = "${state.title.trim().length}/${CampusClosetLimits.MAX_TITLE}",
                            value = state.title, onValueChange = onTitle, enabled = !state.submitting,
                            placeholder = stringResource(Res.string.campus_closet_orn_kislik_mont_m_beden),
                            error = state.title.isNotEmpty() && state.title.trim().length < 3,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                        )
                        SettingsHairline()
                        FormField(
                            label = stringResource(Res.string.campus_closet_aciklama),
                            counter = "${state.description.trim().length}/${CampusClosetLimits.MAX_DESCRIPTION}",
                            value = state.description, onValueChange = onDescription, enabled = !state.submitting,
                            placeholder = stringResource(Res.string.campus_closet_durumu_bedeni_ve_kullanim_suresi),
                            error = state.description.isNotEmpty() && state.description.trim().length < 10,
                            singleLine = false,
                        )
                    }
                    Text(
                        stringResource(Res.string.campus_closet_no_phone_hint),
                        color = GatePalette.textSecondary, style = GateType.caption.copy(fontWeight = FontWeight.Normal, fontSize = 12.5.sp),
                        modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                    )

                    SettingsSectionLabel(stringResource(Res.string.campus_closet_fiyat))
                    SettingsGroup {
                        SettingsToggleRow(
                            stringResource(Res.string.campus_closet_ucretsiz_bagis), state.isFree, onFree,
                            icon = Icons.Outlined.VolunteerActivism,
                            subtitle = stringResource(if (state.isFree) Res.string.campus_closet_ilaninda_fiyat_yerine_ucretsiz_yazacak else Res.string.campus_closet_bir_arkadasina_hediye_et),
                            enabled = !state.submitting,
                        )
                        if (!state.isFree) {
                            SettingsHairline()
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(Res.string.campus_closet_fiyat), color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.weight(1f))
                                Box(contentAlignment = Alignment.CenterEnd) {
                                    if (state.priceText.isEmpty()) Text("0", color = GatePalette.textSecondary.copy(alpha = 0.5f), style = GateType.figure(24.sp))
                                    BasicTextField(
                                        value = state.priceText, onValueChange = onPrice, enabled = !state.submitting, singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                                        keyboardActions = KeyboardActions(onDone = { dismissKeyboard() }),
                                        textStyle = GateType.figure(24.sp).copy(color = GatePalette.textPrimary, textAlign = TextAlign.End),
                                        cursorBrush = SolidColor(GatePalette.textPrimary),
                                        modifier = Modifier.width(140.dp),
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(Res.string.campus_closet_currency), color = GatePalette.textSecondary, style = GateType.figure(24.sp))
                            }
                        }
                    }

                    MarketNotice(
                        stringResource(Res.string.campus_closet_ilanlar_yayinlanmadan_once_incelenir_sigara_alkol_ilac_silah_kacak),
                        Modifier.padding(top = 24.dp), color = GatePalette.textSecondary
                    )
                    state.error?.let { MarketNotice(it, Modifier.padding(top = 10.dp), color = GatePalette.error) }
                }

                Column(Modifier.fillMaxWidth().background(GatePalette.background)) {
                    Box(Modifier.fillMaxWidth().height(0.5.dp).background(GatePalette.stroke))
                    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
                        val missing = state.validationMessage
                        Text(
                            missing?.asString() ?: stringResource(Res.string.campus_closet_ilanin_yaklasik_30_dakika_icinde_incelenir),
                            color = if (missing != null) GatePalette.textSecondary else GatePalette.success, style = GateType.caption,
                            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                        )
                        SettingsPrimaryButton(
                            stringResource(if (state.submitting) Res.string.campus_closet_gonderiliyor else Res.string.campus_closet_incelemeye_gonder),
                            enabled = state.canSubmit, busy = state.submitting, onClick = { dismissKeyboard(); onSubmit() },
                        )
                    }
                }
            }

            Box(Modifier.fillMaxWidth().background(GatePalette.background).statusBarsPadding().height(56.dp).padding(horizontal = 20.dp)) {
                GlassCircle(Icons.Rounded.Close, stringResource(Res.string.campus_closet_back), onBack, Modifier.align(Alignment.CenterStart), size = 40.dp)
                if (keyboardVisible && !state.submitted) Text(
                    stringResource(Res.string.campus_closet_bitti), color = GatePalette.textPrimary, style = GateType.label.copy(fontSize = 15.sp),
                    modifier = Modifier.align(Alignment.CenterEnd).clip(CircleShape).clickable(onClick = dismissKeyboard).padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
    if (pickingPhoto && state.photos.size < CampusClosetLimits.MAX_PHOTOS) {
        ModalBottomSheet(
            onDismissRequest = { pickingPhoto = false }, containerColor = GatePalette.background,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                ClosetSectionHeading(stringResource(Res.string.campus_closet_fotograf_ekle), Icons.Outlined.AddPhotoAlternate, stringResource(Res.string.campus_closet_urunun_net_gorundugu_bir_fotograf_sec))
                ProductImagePicker(
                    currentRemoteImageUrl = "", pendingImageBytes = null, isUploading = false,
                    onPendingImageChange = { bytes -> bytes?.let { onAddPhoto(it); pickingPhoto = false } },
                    onError = { onError(it); pickingPhoto = false }
                )
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

/** A choice pill: ink when chosen; an optional icon in the category's colour. */
@Composable
internal fun ChoicePill(label: String, selected: Boolean, enabled: Boolean, icon: ImageVector? = null, accent: Color = GatePalette.textSecondary, onClick: () -> Unit) {
    Row(
        Modifier.height(38.dp).clip(CircleShape)
            .background(if (selected) GatePalette.textPrimary else GatePalette.glass)
            .border(0.5.dp, if (selected) Color.Transparent else GatePalette.stroke, CircleShape)
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (selected) GatePalette.background else accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(label, color = if (selected) GatePalette.background else GatePalette.textPrimary, style = GateType.label)
    }
}

/** A text field inside a group: label and a counter on top, the words under it; red label on error. */
@Composable
internal fun FormField(
    label: String,
    counter: String,
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    placeholder: String,
    error: Boolean,
    singleLine: Boolean,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row {
            Text(label, color = if (error) GatePalette.error else GatePalette.textSecondary, style = GateType.caption, modifier = Modifier.weight(1f))
            Text(counter, color = GatePalette.textSecondary.copy(alpha = 0.7f), style = GateType.caption.copy(fontWeight = FontWeight.Normal))
        }
        Box(Modifier.fillMaxWidth().padding(top = 4.dp).then(if (singleLine) Modifier else Modifier.heightIn(min = 96.dp))) {
            if (value.isEmpty()) Text(placeholder, color = GatePalette.textSecondary.copy(alpha = 0.6f), style = GateType.body.copy(fontWeight = FontWeight.Normal))
            BasicTextField(
                value = value, onValueChange = onValueChange, enabled = enabled, singleLine = singleLine,
                keyboardOptions = keyboardOptions, keyboardActions = keyboardActions,
                textStyle = GateType.body.copy(color = GatePalette.textPrimary, fontWeight = FontWeight.Normal, lineHeight = 22.sp),
                cursorBrush = SolidColor(GatePalette.textPrimary), modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PhotoSlot(bytes: ByteArray?, index: Int, enabled: Boolean, modifier: Modifier, onAdd: () -> Unit, onRemove: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier.aspectRatio(1f).clip(shape).background(GatePalette.glass)
            .border(if (bytes == null && enabled) 1.dp else 0.5.dp, if (bytes == null && enabled) GatePalette.textSecondary.copy(alpha = 0.35f) else GatePalette.stroke, shape)
            .clickable(enabled = enabled && bytes == null, onClick = onAdd),
        contentAlignment = Alignment.Center
    ) {
        if (bytes != null) {
            AsyncImage(model = bytes, contentDescription = stringResource(Res.string.campus_closet_fotograf, index + 1), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                    .clickable(enabled = enabled, onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Close, stringResource(Res.string.campus_closet_fotograf_kaldir, index + 1), tint = Color.White, modifier = Modifier.size(15.dp)) }
            if (index == 0) Text(
                stringResource(Res.string.campus_closet_kapak), color = GatePalette.textPrimary, style = GateType.caption,
                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).clip(CircleShape).background(GatePalette.background.copy(alpha = 0.9f)).padding(horizontal = 8.dp, vertical = 3.dp),
            )
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    if (index == 0) Icons.Outlined.AddPhotoAlternate else Icons.Rounded.Add, stringResource(Res.string.campus_closet_fotograf_ekle_2, index + 1),
                    tint = if (enabled) GatePalette.textPrimary else GatePalette.textSecondary.copy(alpha = 0.5f), modifier = Modifier.size(24.dp),
                )
                Text(
                    if (index == 0) stringResource(Res.string.campus_closet_kapak) else stringResource(Res.string.campus_closet_fotograf, index + 1),
                    color = GatePalette.textSecondary, style = GateType.caption, modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun SubmittedState(onOpenMyListings: () -> Unit, onBack: () -> Unit) {
    Column(
        Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(GatePalette.success.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Check, null, tint = GatePalette.success, modifier = Modifier.size(36.dp))
        }
        Text(stringResource(Res.string.campus_closet_ilanin_inceleniyor), color = GatePalette.textPrimary, style = GateType.title, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 20.dp))
        Text(
            stringResource(Res.string.campus_closet_yaklasik_30_dakika_icinde_yayina_alinir_durumunu_ilanlarim_sayfasindan),
            color = GatePalette.textSecondary, style = GateType.meta, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp),
        )
        SettingsPrimaryButton(stringResource(Res.string.campus_closet_ilanlarima_git), enabled = true, busy = false, onClick = onOpenMyListings, modifier = Modifier.padding(top = 28.dp))
        Text(
            stringResource(Res.string.campus_closet_kampus_dolabi_na_don), color = GatePalette.textSecondary, style = GateType.label.copy(fontSize = 15.sp),
            modifier = Modifier.padding(top = 8.dp).clip(CircleShape).clickable(onClick = onBack).padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}
