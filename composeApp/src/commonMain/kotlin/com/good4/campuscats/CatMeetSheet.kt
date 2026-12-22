package com.good4.campuscats

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.good4.community.GateType
import com.good4.core.presentation.GatePalette
import com.good4.core.presentation.PistachioGreen
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Sample cats the campus guides registered, until the shared cat records exist. Three live around the
 * library so the album shows a zone in progress; the rest are spread over the campus map.
 */
object CampusCatsSample {
    private const val LIBRARY = "Merkez Kütüphane"
    val atlas = listOf(
        CampusCat("duman", "Duman", LIBRARY, CoatType.GRAY, 36, "Elif Y.", GrayCoat, 36.89622, 30.65874),
        CampusCat("frak", "Frak", LIBRARY, CoatType.TUXEDO, 21, "Zeynep K.", TuxedoCoat, 36.89588, 30.65931),
        CampusCat("gece", "Gece", LIBRARY, CoatType.BLACK, 12, "Mert A.", BlackCoat, 36.89641, 30.65952),
        CampusCat("pamuk", "Pamuk", "Merkezi Yemekhanesi", CoatType.WHITE, 44, "Ayşe D.", WhiteCoat, 36.89522, 30.65528),
        CampusCat("tarcin", "Tarçın", "Mühendislik Fakültesi", CoatType.GINGER, 18, "Can B.", GingerTabbyCoat, 36.89690, 30.64990),
        CampusCat("benekli", "Benekli", "Hukuk Fakültesi", CoatType.CALICO, 9, "Deniz T.", CalicoCoat, 36.89345, 30.65390)
    )
    val nearby = atlas.filter { it.zone == LIBRARY }
    const val zone = LIBRARY
}

private enum class MeetStep { MATCH, KNOWN, NEW, SAVED }

private val NameIdeaResources = listOf(
    Res.string.cat_name_idea_1,
    Res.string.cat_name_idea_2,
    Res.string.cat_name_idea_3,
    Res.string.cat_name_idea_4
)

private val DisallowedNameChars = setOf('<', '>', '{', '}', '[', ']', '\\')

private fun isValidCatName(raw: String): Boolean {
    val trimmed = raw.trim().replace(Regex("\\s+"), " ")
    return trimmed.length in 2..20 && trimmed.none { it in DisallowedNameChars }
}

/**
 * What happens after a catch: the player says which campus cat this is ("Bu hangisi?"). A known cat
 * shows its shared name and how many students met it; an unknown one is a discovery, and only then
 * does the player name it. Same panel, type and pill buttons as the event pages' sheets.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CatMeetSheet(
    photo: ImageBitmap?,
    catPortrait: @Composable (Modifier) -> Unit,
    candidates: List<CampusCat>,
    zone: String?,
    throwLine: String?,
    onOpenAlbum: () -> Unit,
    onSearchAgain: () -> Unit,
    nearestTag: Boolean = true,
    onMet: (CampusCat) -> Unit = {},
    onUnmet: (CampusCat) -> Unit = {},
    onDiscovered: (String, CoatType?) -> Unit = { _, _ -> }
) {
    var step by remember { mutableStateOf(MeetStep.MATCH) }
    var chosen by remember { mutableStateOf<CampusCat?>(null) }
    var name by remember { mutableStateOf("") }
    var coat by remember { mutableStateOf<CoatType?>(null) }

    Column(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 12.dp)
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(GatePalette.toast)
            .imePadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 22.dp)
    ) {
        AnimatedContent(step, transitionSpec = { fadeIn(tween(220, delayMillis = 140)) togetherWith fadeOut(tween(140)) }, label = "meet") { current ->
            when (current) {
                MeetStep.MATCH -> MatchStep(
                    photo = photo,
                    catPortrait = catPortrait,
                    candidates = candidates,
                    zone = zone,
                    nearestTag = nearestTag,
                    onPick = {
                        if (step != MeetStep.MATCH) return@MatchStep
                        chosen = it
                        onMet(it)
                        step = MeetStep.KNOWN
                    },
                    onNew = { if (step == MeetStep.MATCH) step = MeetStep.NEW },
                    onCancel = onSearchAgain
                )

                MeetStep.KNOWN -> {
                    val cat = chosen ?: return@AnimatedContent
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Sticker(photo, catPortrait, 160.dp)
                        Spacer(Modifier.height(14.dp))
                        if (cat.mySightings > 0) {
                            Title(stringResource(Res.string.cat_meet_again_title, cat.name))
                            Spacer(Modifier.height(6.dp))
                            Body(stringResource(Res.string.cat_meet_again_body, cat.mySightings + 1))
                        } else {
                            Title(stringResource(Res.string.cat_meet_known_title, cat.name))
                            Spacer(Modifier.height(6.dp))
                            Body(stringResource(Res.string.cat_meet_known_body, cat.metCount + 1))
                        }
                        Spacer(Modifier.height(4.dp))
                        val zoneLabel = cat.zone.ifBlank { stringResource(Res.string.cats_zone_off_campus) }
                        Caption(
                            if (cat.discoveredByMe) stringResource(Res.string.cat_meet_mine_meta, zoneLabel)
                            else stringResource(Res.string.cat_meet_known_meta, cat.firstFinder, zoneLabel)
                        )
                        if (throwLine != null) {
                            Spacer(Modifier.height(2.dp))
                            Caption(throwLine)
                        }
                        Spacer(Modifier.height(20.dp))
                        Actions(onSearchAgain, onOpenAlbum)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            stringResource(Res.string.cat_meet_wrong_cat),
                            color = GatePalette.textSecondary,
                            style = GateType.label,
                            modifier = Modifier.clip(CircleShape).clickable {
                                if (step != MeetStep.KNOWN) return@clickable
                                chosen?.let(onUnmet)
                                step = MeetStep.MATCH
                            }.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                MeetStep.NEW -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Sticker(photo, catPortrait, 104.dp)
                    Spacer(Modifier.height(14.dp))
                    Title(stringResource(Res.string.cat_meet_new_title))
                    Spacer(Modifier.height(6.dp))
                    Body(stringResource(Res.string.cat_meet_new_body))
                    Spacer(Modifier.height(18.dp))
                    NameField(name) { name = it.take(20) }
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        NameIdeaResources.forEach { ideaRes ->
                            val idea = stringResource(ideaRes)
                            Chip(idea, selected = name == idea) { name = idea }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Text(stringResource(Res.string.cat_meet_coat_prompt), color = GatePalette.textPrimary, style = GateType.label)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        CoatType.entries.forEach { type ->
                            Chip(stringResource(coatLabel(type)), selected = coat == type) { coat = if (coat == type) null else type }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    PillButton(
                        stringResource(Res.string.cat_meet_save),
                        primary = true,
                        enabled = isValidCatName(name),
                        onClick = {
                            if (step != MeetStep.NEW || !isValidCatName(name)) return@PillButton
                            onDiscovered(name.trim(), coat)
                            step = MeetStep.SAVED
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(Res.string.cat_meet_back_to_list),
                        color = GatePalette.textSecondary,
                        style = GateType.label,
                        modifier = Modifier.clip(CircleShape).clickable { step = MeetStep.MATCH }.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                MeetStep.SAVED -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Sticker(photo, catPortrait, 160.dp)
                    Spacer(Modifier.height(14.dp))
                    Title(stringResource(Res.string.cat_meet_saved_title, name.trim()))
                    Spacer(Modifier.height(6.dp))
                    Body(stringResource(Res.string.cat_meet_saved_body))
                    Spacer(Modifier.height(20.dp))
                    Actions(onSearchAgain, onOpenAlbum)
                }
            }
        }
    }
}

@Composable
private fun MatchStep(
    photo: ImageBitmap?,
    catPortrait: @Composable (Modifier) -> Unit,
    candidates: List<CampusCat>,
    zone: String?,
    nearestTag: Boolean,
    onPick: (CampusCat) -> Unit,
    onNew: () -> Unit,
    onCancel: () -> Unit
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Sticker(photo, catPortrait, 72.dp, animate = false)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.cat_meet_match_title), color = GatePalette.textPrimary, style = GateType.title)
                Spacer(Modifier.height(2.dp))
                Text(
                    if (zone.isNullOrBlank()) stringResource(Res.string.cat_meet_match_body_campus)
                    else stringResource(Res.string.cat_meet_match_body, zone),
                    color = GatePalette.textSecondary, style = GateType.meta)
            }
        }
        Spacer(Modifier.height(16.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(GatePalette.glass).border(0.5.dp, GatePalette.stroke, RoundedCornerShape(20.dp))
        ) {
            candidates.forEachIndexed { index, cat ->
                if (index > 0) Box(Modifier.fillMaxWidth().padding(start = 82.dp).height(0.5.dp).background(GatePalette.stroke))
                Row(
                    Modifier.fillMaxWidth().clickable { onPick(cat) }.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CatAvatar(cat, 54.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(cat.name, color = GatePalette.textPrimary, style = GateType.headline.copy(fontWeight = FontWeight.SemiBold))
                            if (index == 0 && nearestTag) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    stringResource(Res.string.cat_meet_most_alike),
                                    color = GatePalette.success,
                                    style = GateType.caption,
                                    modifier = Modifier.clip(CircleShape).background(PistachioGreen).padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        val coatType = cat.coatType
                        Text(
                            when {
                                cat.discoveredByMe && coatType != null -> stringResource(Res.string.cat_meet_row_mine, stringResource(coatLabel(coatType)))
                                cat.discoveredByMe -> stringResource(Res.string.cat_meet_mine_short)
                                coatType != null -> stringResource(Res.string.cat_meet_row_meta, stringResource(coatLabel(coatType)), cat.metCount)
                                else -> stringResource(Res.string.cats_atlas_met_count, cat.metCount)
                            },
                            color = GatePalette.textSecondary,
                            style = GateType.meta
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = GatePalette.textSecondary, modifier = Modifier.size(20.dp))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).border(0.5.dp, GatePalette.stroke, RoundedCornerShape(20.dp))
                .clickable(onClick = onNew).padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(54.dp).clip(CircleShape).background(PistachioGreen), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Add, null, tint = GatePalette.success, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.cat_meet_none_title), color = GatePalette.textPrimary, style = GateType.headline.copy(fontWeight = FontWeight.SemiBold))
                Text(stringResource(Res.string.cat_meet_none_body), color = GatePalette.textSecondary, style = GateType.meta)
            }
        }
        // Not a cat, or a bad shot: leave without saving anything.
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(Res.string.cat_meet_cancel),
            color = GatePalette.textSecondary,
            style = GateType.label,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().clip(CircleShape).clickable(onClick = onCancel).padding(vertical = 8.dp)
        )
    }
}

@Composable
private fun Sticker(photo: ImageBitmap?, catPortrait: @Composable (Modifier) -> Unit, size: Dp, animate: Boolean = true) {
    val pop = remember { Animatable(if (animate) 0.6f else 1f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)) }
    Box(Modifier.size(size).graphicsLayer { scaleX = pop.value; scaleY = pop.value }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(size * 0.94f).clip(CircleShape).background(PistachioGreen))
        if (photo != null) {
            // A lifted-out cat (transparent PNG) sits on the circle like a sticker.
            Image(photo, null, Modifier.size(size), contentScale = ContentScale.Fit)
        } else {
            Box(Modifier.size(size * 0.82f).clip(CircleShape)) { catPortrait(Modifier.fillMaxSize()) }
        }
    }
}

@Composable
private fun NameField(value: String, onChange: (String) -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(52.dp).clip(CircleShape).background(GatePalette.glass)
            .border(0.5.dp, GatePalette.stroke, CircleShape).padding(horizontal = 20.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            Text(stringResource(Res.string.cat_meet_name_hint), color = GatePalette.textSecondary, style = GateType.body)
        }
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = GateType.body.copy(color = GatePalette.textPrimary),
            cursorBrush = SolidColor(GatePalette.textPrimary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        color = if (selected) GatePalette.background else GatePalette.textPrimary,
        style = GateType.label,
        modifier = Modifier.clip(CircleShape)
            .background(if (selected) GatePalette.textPrimary else GatePalette.glass)
            .border(0.5.dp, GatePalette.stroke, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    )
}

@Composable
private fun Title(text: String) =
    Text(text, color = GatePalette.textPrimary, style = GateType.display, textAlign = TextAlign.Center)

@Composable
private fun Body(text: String) =
    Text(text, color = GatePalette.textSecondary, style = GateType.meta, textAlign = TextAlign.Center)

@Composable
private fun Caption(text: String) =
    Text(text, color = GatePalette.textSecondary, style = GateType.caption, textAlign = TextAlign.Center)

@Composable
private fun Actions(onSearchAgain: () -> Unit, onOpenAlbum: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PillButton(stringResource(Res.string.cat_found_search_again), primary = false, onClick = onSearchAgain, modifier = Modifier.weight(1f))
        PillButton(stringResource(Res.string.cat_found_open_album), primary = true, onClick = onOpenAlbum, modifier = Modifier.weight(1f))
    }
}

@Composable
internal fun PillButton(text: String, primary: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(
        modifier
            .height(50.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .clip(CircleShape)
            .background(if (primary) GatePalette.textPrimary else GatePalette.glassStrong)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (primary) GatePalette.background else GatePalette.textPrimary,
            style = GateType.body.copy(fontWeight = FontWeight.SemiBold)
        )
    }
}

internal fun coatLabel(type: CoatType): StringResource = when (type) {
    CoatType.TABBY -> Res.string.cat_coat_tabby
    CoatType.GINGER -> Res.string.cat_coat_ginger
    CoatType.BLACK -> Res.string.cat_coat_black
    CoatType.WHITE -> Res.string.cat_coat_white
    CoatType.GRAY -> Res.string.cat_coat_gray
    CoatType.TUXEDO -> Res.string.cat_coat_tuxedo
    CoatType.CALICO -> Res.string.cat_coat_calico
}
