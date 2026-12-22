package com.good4.campuscats

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.good4.analytics.AnalyticsScreen
import com.good4.analytics.AnalyticsTracker
import com.good4.analytics.Interaction
import com.good4.analytics.NoOpAnalyticsTracker
import com.good4.core.presentation.DeepGreen
import com.good4.core.presentation.LightGood4Colors
import com.good4.core.presentation.TertiaryOlive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.good4.campus.domain.CampusPoints
import com.good4.community.GateType
import com.good4.community.ProvideGateType
import com.good4.core.presentation.GatePalette
import com.good4.core.presentation.PistachioGreen
import dev.sargunv.maplibrecompose.compose.ClickResult
import dev.sargunv.maplibrecompose.compose.MaplibreMap
import dev.sargunv.maplibrecompose.compose.layer.CircleLayer
import dev.sargunv.maplibrecompose.compose.layer.SymbolLayer
import dev.sargunv.maplibrecompose.compose.rememberCameraState
import dev.sargunv.maplibrecompose.compose.source.rememberGeoJsonSource
import dev.sargunv.maplibrecompose.core.CameraPosition
import dev.sargunv.maplibrecompose.core.MapOptions
import dev.sargunv.maplibrecompose.core.OrnamentOptions
import dev.sargunv.maplibrecompose.core.source.GeoJsonData
import dev.sargunv.maplibrecompose.expressions.dsl.asBoolean
import dev.sargunv.maplibrecompose.expressions.dsl.asString
import dev.sargunv.maplibrecompose.expressions.dsl.case
import dev.sargunv.maplibrecompose.expressions.dsl.const
import dev.sargunv.maplibrecompose.expressions.dsl.feature
import dev.sargunv.maplibrecompose.expressions.dsl.format
import dev.sargunv.maplibrecompose.expressions.dsl.offset
import dev.sargunv.maplibrecompose.expressions.dsl.span
import dev.sargunv.maplibrecompose.expressions.dsl.switch
import dev.sargunv.maplibrecompose.expressions.value.SymbolAnchor
import good4.composeapp.generated.resources.*
import io.github.dellisd.spatialk.geojson.Position
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.stringResource

private enum class CatsScreen { HOME, CAMERA }
private enum class CatsTab { MAP, ALBUM, ATLAS, RANKING }

private const val MAP_STYLE = "https://tiles.openfreemap.org/styles/liberty"
private val MetPin = TertiaryOlive
private val UnmetPin = Color(0xFF9EA3A8)
private val MinePin = DeepGreen

/**
 * Campus cats on their own: a home with the map of where cats are seen, the player's album and the
 * shared atlas, and a "Kedi ara" button that opens the camera.
 */
@Composable
fun CampusCatsApp(
    useCamera: Boolean = true,
    startProfile: String? = null,
    previewMet: Boolean = false,
    startRanking: Boolean = false,
    viewModel: CampusCatsViewModel? = null,
    onClose: (() -> Unit)? = null
) = ProvideGateType {
    val analytics: AnalyticsTracker = viewModel?.analytics ?: NoOpAnalyticsTracker
    var screen by rememberSaveable { mutableStateOf(CatsScreen.HOME) }
    var tab by rememberSaveable { mutableStateOf(if (startRanking) CatsTab.RANKING else CatsTab.MAP) }
    val toHome = { screen = CatsScreen.HOME }
    val toAlbum = { tab = CatsTab.ALBUM; screen = CatsScreen.HOME }
    LaunchedEffect(screen, tab) {
        val current = if (screen == CatsScreen.CAMERA) AnalyticsScreen.CAMPUS_CATS_CAMERA else when (tab) {
            CatsTab.MAP -> AnalyticsScreen.CAMPUS_CATS_MAP
            CatsTab.ALBUM -> AnalyticsScreen.CAMPUS_CATS_ALBUM
            CatsTab.ATLAS -> AnalyticsScreen.CAMPUS_CATS_ATLAS
            CatsTab.RANKING -> AnalyticsScreen.CAMPUS_CATS_RANKING
        }
        analytics.screenView(current)
    }
    // Android back: the camera goes back to the cats home, the cats home back to the app.
    if (screen != CatsScreen.HOME) com.good4.community.CommunityBackHandler(onBack = toHome)
    else if (onClose != null) com.good4.community.CommunityBackHandler(onBack = onClose)
    // Drawn over the home screen: taking touches here keeps taps on empty areas from reaching it.
    Box(Modifier.fillMaxSize().pointerInput(Unit) {}) {
        when (screen) {
            CatsScreen.HOME -> CatsHome(
                tab = tab,
                onTab = { tab = it },
                onFind = {
                    analytics.click(Interaction.CATS_CAMERA_OPEN)
                    screen = CatsScreen.CAMERA
                },
                startProfile = startProfile,
                previewMet = previewMet,
                viewModel = viewModel,
                analytics = analytics,
                onClose = onClose
            )
            CatsScreen.CAMERA ->
                if (useCamera) CatCatchLive(onBack = toHome, onOpenAlbum = toAlbum, analytics = analytics)
                else CatCatchShowcase("far", onBack = toHome, onOpenAlbum = toAlbum, keepInJournal = true)
        }
        CatsToasts()
    }
}

/**
 * The cat whose page is open, by shared or album id. Cats the player has not met have no album id,
 * so a null [id] (no page open) must not be compared with it: it would match the first of them.
 */
internal fun profileCatFor(cats: List<CampusCat>, id: String?): CampusCat? =
    if (id == null) null else cats.firstOrNull { it.id == id || it.localId == id }

@Composable
private fun CatsHome(
    tab: CatsTab,
    onTab: (CatsTab) -> Unit,
    onFind: () -> Unit,
    startProfile: String? = null,
    previewMet: Boolean = false,
    viewModel: CampusCatsViewModel? = null,
    analytics: AnalyticsTracker = NoOpAnalyticsTracker,
    onClose: (() -> Unit)? = null
) {
    val entries by CatJournal.entries.collectAsStateWithLifecycle()
    val cloud by CampusCatsCloud.atlas.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        if (viewModel != null) viewModel.syncAndRefreshAtlas() else CampusCatsCloud.refreshAtlas()
    }
    val cats = remember(entries, cloud) { atlasCats(entries, cloud) }
    val canPlay = !CampusCatsCloud.enabled || cloud == null || cloud?.canPlay == true
    var profileId by rememberSaveable { mutableStateOf(startProfile) }
    val openProfile: (CampusCat) -> Unit = { profileId = it.id }
    Box(Modifier.fillMaxSize().background(GatePalette.background)) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxWidth().background(GatePalette.background).statusBarsPadding().padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(10.dp))
                if (onClose != null) {
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(GatePalette.glass)
                            .border(1.dp, GatePalette.stroke, CircleShape).clickable(onClick = onClose),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.cats_home_back), tint = GatePalette.textPrimary, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                }
                Text(stringResource(Res.string.cats_home_title), color = GatePalette.textPrimary, style = GateType.display)
                Spacer(Modifier.height(14.dp))
                Tabs(tab, onTab)
                Spacer(Modifier.height(12.dp))
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (tab) {
                    CatsTab.MAP -> CatsMap(cats, entries, openProfile)
                    CatsTab.ALBUM -> CatsAlbum(cats, openProfile)
                    CatsTab.ATLAS -> CatsAtlas(cats, openProfile)
                    CatsTab.RANKING -> CatsLeaderboard(viewModel = viewModel)
                }
            }
        }
        if (canPlay) {
            Row(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp)
                    .height(56.dp).clip(CircleShape).background(GatePalette.textPrimary).clickable(onClick = onFind)
                    .padding(horizontal = 26.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.CameraAlt, null, tint = GatePalette.background, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(Res.string.cats_find_button), color = GatePalette.background, style = GateType.body.copy(fontWeight = FontWeight.SemiBold))
            }
        }
        val profileCat = profileCatFor(cats, profileId)
        LaunchedEffect(profileCat?.id) {
            val resolved = profileCat ?: return@LaunchedEffect
            if (profileId != resolved.id) profileId = resolved.id
            analytics.screenView(AnalyticsScreen.CAMPUS_CATS_PROFILE)
        }
        AnimatedVisibility(
            visible = profileCat != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut()
        ) {
            // Keep showing the last cat while the page slides away.
            var shown by remember { mutableStateOf(profileCat) }
            if (profileCat != null) shown = profileCat
            shown?.let {
                CatProfileScreen(
                    cat = it,
                    onClose = { profileId = null },
                    previewMet = previewMet,
                    analytics = analytics,
                    active = profileCat != null
                )
            }
        }
    }
}

@Composable
private fun Tabs(selected: CatsTab, onTab: (CatsTab) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(GatePalette.glass).padding(4.dp)) {
        CatsTab.entries.forEach { tab ->
            val label = when (tab) {
                CatsTab.MAP -> Res.string.cats_tab_map
                CatsTab.ALBUM -> Res.string.cats_tab_album
                CatsTab.ATLAS -> Res.string.cats_tab_atlas
                CatsTab.RANKING -> Res.string.cats_tab_ranking
            }
            val active = tab == selected
            Box(
                Modifier.weight(1f).height(38.dp).clip(CircleShape)
                    .background(if (active) GatePalette.textPrimary else Color.Transparent)
                    .clickable { onTab(tab) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    stringResource(label),
                    color = if (active) GatePalette.background else GatePalette.textPrimary,
                    style = GateType.label.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }
    }
}

// MARK: Map

@Composable
private fun CatsMap(cats: List<CampusCat>, entries: List<JournalEntry>, onOpen: (CampusCat) -> Unit) {
    var selectedId by remember { mutableStateOf<String?>(null) }
    val latestMine = entries.filter { it.latitude != null }.maxByOrNull { it.lastSeenAtMs }
    val cameraState = rememberCameraState(
        firstPosition = CameraPosition(
            target = Position(
                latitude = latestMine?.latitude ?: CampusPoints.library.latitude,
                longitude = latestMine?.longitude ?: CampusPoints.library.longitude
            ),
            zoom = 16.2
        )
    )
    val mapped = remember(cats) { cats.filter { it.latitude != null && it.longitude != null } }
    val geoJson = remember(mapped) { mapped.toGeoJson() }
    Box(Modifier.fillMaxSize()) {
        MaplibreMap(
            styleUri = MAP_STYLE,
            cameraState = cameraState,
            options = MapOptions(
                ornamentOptions = OrnamentOptions(padding = PaddingValues(8.dp), isScaleBarEnabled = false)
            ),
            onMapClick = { _, _ -> selectedId = null; ClickResult.Pass },
            modifier = Modifier.fillMaxSize()
        ) {
            val source = rememberGeoJsonSource(id = "campus-cats", data = GeoJsonData.JsonString(geoJson))
            CircleLayer(
                id = "campus-cat-pins",
                source = source,
                color = switch(
                    feature.get("kind").asString(),
                    case("mine", const(MinePin)),
                    case("met", const(MetPin)),
                    fallback = const(UnmetPin)
                ),
                radius = const(11.dp),
                strokeColor = const(Color.White),
                strokeWidth = const(3.dp),
                onClick = { features ->
                    selectedId = features.firstOrNull()?.getStringProperty("id")
                    ClickResult.Consume
                }
            )
            SymbolLayer(
                id = "campus-cat-names",
                source = source,
                textField = format(span(feature.get("name").asString())),
                textFont = const(listOf("Noto Sans Regular")),
                textSize = const(13.sp),
                textColor = const(LightGood4Colors.textPrimary),
                textHaloColor = const(Color.White),
                textHaloWidth = const(1.5.dp),
                textAnchor = const(SymbolAnchor.Top),
                textOffset = offset(0.em, 1.1.em),
                textAllowOverlap = const(true)
            )
        }
        val selected = mapped.firstOrNull { it.id == selectedId }
        if (selected != null) {
            MapCatCard(selected, onOpen = { onOpen(selected) }, onClose = { selectedId = null }, modifier = Modifier.align(Alignment.BottomCenter))
        } else {
            Text(
                stringResource(Res.string.cats_map_hint),
                color = GatePalette.textPrimary,
                style = GateType.label,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp)
                    .clip(CircleShape).background(GatePalette.dock).border(0.5.dp, GatePalette.stroke, CircleShape)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun MapCatCard(cat: CampusCat, onOpen: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 88.dp).fillMaxWidth()
            .clip(shape).background(GatePalette.dock).border(0.5.dp, GatePalette.stroke, shape)
            .clickable(onClickLabel = stringResource(Res.string.cat_profile_open), onClick = onOpen).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CatAvatar(cat, 60.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(cat.name, color = GatePalette.textPrimary, style = GateType.title)
            val zoneLabel = cat.zone.ifBlank { stringResource(Res.string.cats_zone_off_campus) }
            Text(stringResource(Res.string.cats_map_card_seen, zoneLabel), color = GatePalette.textSecondary, style = GateType.meta)
            Text(
                if (cat.mySightings > 0) stringResource(Res.string.cats_map_card_met, cat.mySightings)
                else stringResource(Res.string.cats_map_card_not_met),
                color = if (cat.mySightings > 0) GatePalette.success else GatePalette.textSecondary,
                style = GateType.caption
            )
            Text(
                stringResource(Res.string.cat_profile_open) + " ›",
                color = GatePalette.textPrimary,
                style = GateType.label.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(GatePalette.glass).clickable(onClick = onClose),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Rounded.Close, null, tint = GatePalette.textSecondary, modifier = Modifier.size(18.dp)) }
    }
}

private fun List<CampusCat>.toGeoJson(): String = buildJsonObject {
    put("type", "FeatureCollection")
    putJsonArray("features") {
        forEach { cat ->
            val lat = cat.latitude ?: return@forEach
            val lon = cat.longitude ?: return@forEach
            val kind = when {
                cat.discoveredByMe -> "mine"
                cat.mySightings > 0 -> "met"
                else -> "unmet"
            }
            add(buildJsonObject {
                put("type", "Feature")
                put("geometry", buildJsonObject {
                    put("type", "Point")
                    putJsonArray("coordinates") {
                        add(kotlinx.serialization.json.JsonPrimitive(lon))
                        add(kotlinx.serialization.json.JsonPrimitive(lat))
                    }
                })
                put("properties", buildJsonObject {
                    put("id", cat.id)
                    put("name", cat.name)
                    put("kind", kind)
                })
            })
        }
    }
}.toString()

// MARK: Album

private data class AlbumSection(val title: String?, val zone: String?, val cats: List<CampusCat>)

@Composable
private fun CatsAlbum(cats: List<CampusCat>, onOpen: (CampusCat) -> Unit) {
    val metCount = cats.count { it.mySightings > 0 }
    val sections = remember(cats) {
        val guides = cats.filterNot { it.discoveredByMe }.groupBy { it.zone }.map { (zone, list) -> AlbumSection(null, zone, list) }
        val mine = cats.filter { it.discoveredByMe }
        listOfNotNull(mine.takeIf { it.isNotEmpty() }?.let { AlbumSection("mine", null, it) }) + guides
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 120.dp)
    ) {
        item(key = "summary") {
            Text(
                if (metCount == 0) stringResource(Res.string.cats_album_empty)
                else stringResource(Res.string.cats_album_summary, metCount),
                color = GatePalette.textSecondary,
                style = GateType.meta
            )
            Spacer(Modifier.height(18.dp))
        }
        sections.forEach { section ->
            item(key = "head-${section.zone ?: section.title}") {
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    val displayZone = section.zone?.ifBlank { stringResource(Res.string.cats_zone_off_campus) }
                    Text(
                        if (displayZone != null) stringResource(Res.string.cats_album_zone, displayZone)
                        else stringResource(Res.string.cats_album_mine_zone),
                        color = GatePalette.textPrimary,
                        style = GateType.headline.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.weight(1f)
                    )
                    if (section.zone != null) {
                        Text(
                            stringResource(Res.string.cats_album_zone_progress, section.cats.count { it.mySightings > 0 }, section.cats.size),
                            color = GatePalette.textSecondary,
                            style = GateType.label
                        )
                    }
                }
            }
            section.cats.chunked(3).forEachIndexed { row, chunk ->
                item(key = "row-${section.zone ?: section.title}-$row") {
                    Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        chunk.forEach { cat -> AlbumCell(cat, Modifier.weight(1f), onOpen) }
                        repeat(3 - chunk.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            item(key = "gap-${section.zone ?: section.title}") { Spacer(Modifier.height(10.dp)) }
        }
    }
}

@Composable
private fun AlbumCell(cat: CampusCat, modifier: Modifier, onOpen: (CampusCat) -> Unit) {
    val met = cat.mySightings > 0
    // A cat the player has not met stays a mystery: its card opens only after meeting it.
    Column(modifier.clip(RoundedCornerShape(16.dp)).clickable(enabled = met) { onOpen(cat) }, horizontalAlignment = Alignment.CenterHorizontally) {
        if (met) CatAvatar(cat, 96.dp) else CatSilhouette(Modifier.size(96.dp))
        Spacer(Modifier.height(6.dp))
        Text(
            if (met) cat.name else stringResource(Res.string.cats_album_unknown),
            color = if (met) GatePalette.textPrimary else GatePalette.textSecondary,
            style = GateType.label.copy(fontWeight = FontWeight.SemiBold),
            textAlign = TextAlign.Center
        )
        if (met) {
            Text(stringResource(Res.string.cats_map_card_met, cat.mySightings), color = GatePalette.textSecondary, style = GateType.caption, textAlign = TextAlign.Center)
        }
    }
}

// MARK: Atlas

@Composable
private fun CatsAtlas(cats: List<CampusCat>, onOpen: (CampusCat) -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "summary") {
            Text(stringResource(Res.string.cats_atlas_summary, cats.size), color = GatePalette.textSecondary, style = GateType.meta)
            Spacer(Modifier.height(6.dp))
        }
        items(cats, key = { it.id }) { cat -> AtlasRow(cat, onOpen) }
    }
}

@Composable
private fun AtlasRow(cat: CampusCat, onOpen: (CampusCat) -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(GatePalette.glass).border(0.5.dp, GatePalette.stroke, shape)
            .clickable { onOpen(cat) }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CatAvatar(cat, 58.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(cat.name, color = GatePalette.textPrimary, style = GateType.headline.copy(fontWeight = FontWeight.SemiBold))
                if (cat.mySightings > 0) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(Res.string.cats_atlas_met_badge),
                        color = GatePalette.success,
                        style = GateType.caption,
                        modifier = Modifier.clip(CircleShape).background(PistachioGreen).padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            val zoneLabel = cat.zone.ifBlank { stringResource(Res.string.cats_zone_off_campus) }
            Text(
                cat.coatType?.let { stringResource(Res.string.cats_atlas_meta, stringResource(coatLabel(it)), zoneLabel) } ?: zoneLabel,
                color = GatePalette.textSecondary,
                style = GateType.meta
            )
            Text(
                if (cat.discoveredByMe && !cat.confirmed) stringResource(Res.string.cats_atlas_pending)
                else stringResource(Res.string.cats_atlas_found_by, cat.firstFinder) + " · " +
                    stringResource(Res.string.cats_atlas_met_count, cat.metCount),
                color = GatePalette.textSecondary,
                style = GateType.caption
            )
        }
    }
}

// MARK: Shared pieces

/** The player's own photo of the cat when there is one, decoded off the main thread, otherwise its drawing. */
@Composable
internal fun CatAvatar(cat: CampusCat, size: Dp) {
    var photo by remember(cat.id) { mutableStateOf(if (cat.mySightings > 0) CatPhotoCache.peek(cat.id) else null) }
    LaunchedEffect(cat.id, cat.mySightings) {
        photo = if (cat.mySightings > 0) {
            CatPhotoCache.peek(cat.id) ?: withContext(Dispatchers.Default) { CatPhotoCache.load(cat.id) }
        } else null
    }
    Box(Modifier.size(size).clip(CircleShape).background(PistachioGreen), contentAlignment = Alignment.Center) {
        val loaded = photo
        val cover = cat.coverThumbUrl
        when {
            loaded != null -> Image(loaded, cat.name, Modifier.fillMaxSize().padding(size * 0.04f), contentScale = ContentScale.Fit)
            // Not met on this phone (or met elsewhere): the shared cover photo, with the drawing until it loads.
            cover != null -> Box(Modifier.fillMaxSize()) {
                CatPortraitArt(cat.coat, Modifier.fillMaxSize())
                AsyncImage(cover, cat.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            else -> CatPortraitArt(cat.coat, Modifier.fillMaxSize())
        }
    }
}

/** A grey cat shape with a question mark: a cat in the album the player has not met yet. */
@Composable
private fun CatSilhouette(modifier: Modifier) {
    Box(modifier.clip(CircleShape).background(GatePalette.glass), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().aspectRatio(1f).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            drawSittingCat(Offset(size.width * 0.45f, size.height * 0.92f), size.height * 0.78f, GrayCoat)
            drawRect(Color(0xFFC4C7BF), blendMode = BlendMode.SrcIn)
        }
        Text(stringResource(Res.string.cats_album_unknown), color = Color.White, style = GateType.title)
    }
}

internal object CatPhotoCache {
    private const val MAX_ENTRIES = 24
    private val cache = LinkedHashMap<String, ImageBitmap>()

    fun peek(catId: String): ImageBitmap? = cache[catId]

    fun load(catId: String): ImageBitmap? {
        cache[catId]?.let { return it }
        val decoded = CatJournal.photo(catId)?.let { runCatching { it.decodeToImageBitmap() }.getOrNull() } ?: return null
        if (cache.size >= MAX_ENTRIES) {
            cache.keys.firstOrNull()?.let(cache::remove)
        }
        cache[catId] = decoded
        return decoded
    }

    fun invalidate(catId: String) {
        cache.remove(catId)
    }

    fun clear() {
        cache.clear()
    }
}

@Preview
@Composable
private fun CampusCatsAtlasPreview() {
    com.good4.core.presentation.Good4Theme {
        ProvideGateType {
            CatsAtlas(CampusCatsSample.atlas, onOpen = {})
        }
    }
}
