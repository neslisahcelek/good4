package com.good4.campus.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Feedback
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocalAtm
import androidx.compose.material.icons.outlined.LocalLibrary
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.good4.community.DarkPageSystemBars
import com.good4.community.GateType
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.good4.community.GlassCircle
import com.good4.community.ProvideGateType
import com.good4.core.presentation.GatePalette
import com.good4.core.presentation.components.SettingsHairline
import good4.composeapp.generated.resources.back
import good4.composeapp.generated.resources.campus_map_all
import good4.composeapp.generated.resources.campus_map_clear_search
import good4.composeapp.generated.resources.campus_map_close
import good4.composeapp.generated.resources.campus_map_directions
import good4.composeapp.generated.resources.campus_map_feedback
import good4.composeapp.generated.resources.campus_map_no_results
import good4.composeapp.generated.resources.campus_map_points_here
import good4.composeapp.generated.resources.campus_map_search_hint
import org.jetbrains.compose.resources.stringResource
import com.good4.campus.domain.CampusPoint
import com.good4.campus.domain.CampusPointCategory
import com.good4.campus.domain.CampusPoints
import com.good4.campus.domain.search
import com.good4.core.presentation.PrimaryGreen
import com.good4.core.presentation.LocalThemeController
import com.good4.core.util.openWalkingDirections
import good4.composeapp.generated.resources.Res
import good4.composeapp.generated.resources.campus_academic_pin
import good4.composeapp.generated.resources.campus_atm_pin
import good4.composeapp.generated.resources.campus_bank_pin
import good4.composeapp.generated.resources.campus_dormitory_pin
import good4.composeapp.generated.resources.campus_dining_pin
import good4.composeapp.generated.resources.campus_faculty_pin
import good4.composeapp.generated.resources.campus_library_pin
import good4.composeapp.generated.resources.campus_mosque_pin
import good4.composeapp.generated.resources.campus_shopping_pin
import good4.composeapp.generated.resources.campus_sports_pin
import good4.composeapp.generated.resources.campus_services_pin
import org.jetbrains.compose.resources.painterResource
import dev.sargunv.maplibrecompose.compose.ClickResult
import dev.sargunv.maplibrecompose.compose.MaplibreMap
import dev.sargunv.maplibrecompose.compose.layer.CircleLayer
import dev.sargunv.maplibrecompose.compose.layer.SymbolLayer
import dev.sargunv.maplibrecompose.compose.rememberCameraState
import dev.sargunv.maplibrecompose.compose.rememberStyleState
import dev.sargunv.maplibrecompose.compose.source.rememberGeoJsonSource
import dev.sargunv.maplibrecompose.core.CameraPosition
import dev.sargunv.maplibrecompose.core.MapOptions
import dev.sargunv.maplibrecompose.core.OrnamentOptions
import dev.sargunv.maplibrecompose.core.source.GeoJsonData
import dev.sargunv.maplibrecompose.core.source.GeoJsonOptions
import dev.sargunv.maplibrecompose.expressions.dsl.all
import dev.sargunv.maplibrecompose.expressions.dsl.asBoolean
import dev.sargunv.maplibrecompose.expressions.dsl.asNumber
import dev.sargunv.maplibrecompose.expressions.dsl.asString
import dev.sargunv.maplibrecompose.expressions.dsl.case
import dev.sargunv.maplibrecompose.expressions.dsl.condition
import dev.sargunv.maplibrecompose.expressions.dsl.const
import dev.sargunv.maplibrecompose.expressions.dsl.eq
import dev.sargunv.maplibrecompose.expressions.dsl.feature
import dev.sargunv.maplibrecompose.expressions.dsl.format
import dev.sargunv.maplibrecompose.expressions.dsl.image
import dev.sargunv.maplibrecompose.expressions.dsl.not
import dev.sargunv.maplibrecompose.expressions.dsl.offset
import dev.sargunv.maplibrecompose.expressions.dsl.span
import dev.sargunv.maplibrecompose.expressions.dsl.step
import dev.sargunv.maplibrecompose.expressions.dsl.switch
import dev.sargunv.maplibrecompose.expressions.value.SymbolAnchor
import io.github.dellisd.spatialk.geojson.Point
import io.github.dellisd.spatialk.geojson.Position
import kotlinx.coroutines.launch

private const val OPEN_FREE_MAP_STYLE = "https://tiles.openfreemap.org/styles/liberty"
private const val LABEL_MIN_ZOOM = 15f
private const val POINT_FOCUS_ZOOM = 16.5
private val LibraryGreen = Color(0xFF008556)
private val FacultyBlue = Color(0xFF3159A5)
private val AcademicPurple = Color(0xFF7048A8)
private val BankGold = Color(0xFFB77900)
private val AtmRed = Color(0xFFD64A3A)
private val ShoppingOrange = Color(0xFFE06B20)
private val MosqueTeal = Color(0xFF168A86)
private val SportsGreen = Color(0xFF2B8A4A)
private val DormitoryPink = Color(0xFFC33C78)
private val DiningBrown = Color(0xFF9C542C)

/** Chip, card and pin presentation of each category; colors match the pin drawables. */
private data class CategoryStyle(val chipLabel: String, val icon: ImageVector, val color: Color)

private fun CampusPointCategory.style(): CategoryStyle = when (this) {
    CampusPointCategory.LIBRARY -> CategoryStyle("Kütüphane", Icons.Outlined.LocalLibrary, LibraryGreen)
    CampusPointCategory.FACULTY -> CategoryStyle("Fakülteler", Icons.Outlined.School, FacultyBlue)
    CampusPointCategory.ACADEMIC_UNIT -> CategoryStyle("Akademik Birimler", Icons.Outlined.School, AcademicPurple)
    CampusPointCategory.SERVICE_BUILDING -> CategoryStyle("Hizmet Binaları", Icons.Outlined.AccountBalance, MosqueTeal)
    CampusPointCategory.DINING_HALL -> CategoryStyle("Yemekhaneler", Icons.Outlined.Restaurant, DiningBrown)
    CampusPointCategory.BANK -> CategoryStyle("Bankalar", Icons.Outlined.AccountBalance, BankGold)
    CampusPointCategory.ATM -> CategoryStyle("ATM'ler", Icons.Outlined.LocalAtm, AtmRed)
    CampusPointCategory.SHOPPING -> CategoryStyle("Çarşılar", Icons.Outlined.Storefront, ShoppingOrange)
    CampusPointCategory.MOSQUE -> CategoryStyle("Cami", Icons.Outlined.Mosque, MosqueTeal)
    CampusPointCategory.SPORTS -> CategoryStyle("Spor Alanları", Icons.Outlined.SportsSoccer, SportsGreen)
    CampusPointCategory.DORMITORY -> CategoryStyle("KYK Yurtları", Icons.Outlined.Home, DormitoryPink)
}

/** Categories whose names are drawn on the map once the user zooms in. */
private val LabelledCategories = setOf(
    CampusPointCategory.FACULTY,
    CampusPointCategory.ACADEMIC_UNIT,
    CampusPointCategory.SERVICE_BUILDING,
    CampusPointCategory.DINING_HALL
)

@Composable
fun CampusMapScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val allCategoryNames = remember { CampusPointCategory.entries.map { it.name } }
    var visibleCategoryNames by rememberSaveable { mutableStateOf(allCategoryNames) }
    val visibleCategories = visibleCategoryNames.map(CampusPointCategory::valueOf).toSet()
    val allVisible = visibleCategories.size == CampusPointCategory.entries.size
    var query by rememberSaveable { mutableStateOf("") }
    var selectedPoints by remember { mutableStateOf(listOf(CampusPoints.library)) }
    var bottomCardHeight by remember { mutableStateOf(0) }
    var showFeedback by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val markers: Map<CampusPointCategory, Painter> = mapOf(
        CampusPointCategory.LIBRARY to painterResource(Res.drawable.campus_library_pin),
        CampusPointCategory.FACULTY to painterResource(Res.drawable.campus_faculty_pin),
        CampusPointCategory.ACADEMIC_UNIT to painterResource(Res.drawable.campus_academic_pin),
        CampusPointCategory.SERVICE_BUILDING to painterResource(Res.drawable.campus_services_pin),
        CampusPointCategory.DINING_HALL to painterResource(Res.drawable.campus_dining_pin),
        CampusPointCategory.BANK to painterResource(Res.drawable.campus_bank_pin),
        CampusPointCategory.ATM to painterResource(Res.drawable.campus_atm_pin),
        CampusPointCategory.SHOPPING to painterResource(Res.drawable.campus_shopping_pin),
        CampusPointCategory.MOSQUE to painterResource(Res.drawable.campus_mosque_pin),
        CampusPointCategory.SPORTS to painterResource(Res.drawable.campus_sports_pin),
        CampusPointCategory.DORMITORY to painterResource(Res.drawable.campus_dormitory_pin)
    )
    val visibleGeoJson = remember(visibleCategories) {
        CampusPoints.all.filter { it.category in visibleCategories }.toGeoJson()
    }
    val searchResults = remember(query) { CampusPoints.search(query) }

    val cameraState = rememberCameraState(
        firstPosition = CameraPosition(
            target = Position(latitude = 36.8965, longitude = 30.6585),
            zoom = 13.4
        )
    )
    val styleState = rememberStyleState()

    fun focusOn(point: CampusPoint) {
        if (point.category !in visibleCategories) {
            visibleCategoryNames = visibleCategoryNames + point.category.name
        }
        selectedPoints = listOf(point)
        query = ""
        focusManager.clearFocus()
        scope.launch {
            cameraState.animateTo(
                CameraPosition(
                    target = Position(latitude = point.latitude, longitude = point.longitude),
                    zoom = maxOf(cameraState.position.zoom, POINT_FOCUS_ZOOM)
                )
            )
        }
    }

    fun setVisibleCategories(categories: Set<CampusPointCategory>) {
        visibleCategoryNames = CampusPointCategory.entries.filter { it in categories }.map { it.name }
        selectedPoints = selectedPoints.filter { it.category in categories }
    }

    if (GatePalette.isDark) DarkPageSystemBars()
    ProvideGateType {
        Box(modifier.fillMaxSize().background(GatePalette.background)) {
            val cardHeight = if (selectedPoints.isEmpty()) 0.dp else with(density) { bottomCardHeight.toDp() }
            val ornamentBottom = cardHeight + 20.dp
            MaplibreMap(
                styleUri = OPEN_FREE_MAP_STYLE,
                cameraState = cameraState,
                styleState = styleState,
                options = MapOptions(
                    ornamentOptions = OrnamentOptions(
                        padding = PaddingValues(start = 8.dp, top = 170.dp, end = 8.dp, bottom = ornamentBottom),
                        isScaleBarEnabled = false
                    )
                ),
                onMapClick = { _, _ ->
                    selectedPoints = emptyList()
                    focusManager.clearFocus()
                    ClickResult.Pass
                },
                modifier = Modifier.fillMaxSize()
            ) {
                val pointsSource = rememberGeoJsonSource(
                    id = "campus-points",
                    data = GeoJsonData.JsonString(visibleGeoJson),
                    options = GeoJsonOptions(
                        cluster = true,
                        clusterRadius = 36,
                        clusterMaxZoom = 15
                    )
                )
                val isCluster = feature.has("point_count")
                CircleLayer(
                    id = "campus-clusters",
                    source = pointsSource,
                    filter = isCluster,
                    color = const(PrimaryGreen),
                    radius = step(
                        feature.get("point_count").asNumber(),
                        const(17.dp),
                        10 to const(21.dp)
                    ),
                    strokeColor = const(Color.White),
                    strokeWidth = const(2.5.dp),
                    onClick = { features ->
                        val center = (features.firstOrNull()?.geometry as? Point)?.coordinates
                        if (center != null) {
                            scope.launch {
                                cameraState.animateTo(
                                    CameraPosition(
                                        target = center,
                                        zoom = minOf(cameraState.position.zoom + 2, 17.0)
                                    )
                                )
                            }
                        }
                        ClickResult.Consume
                    }
                )
                SymbolLayer(
                    id = "campus-cluster-counts",
                    source = pointsSource,
                    filter = isCluster,
                    textField = format(span(feature.get("point_count_abbreviated").asString())),
                    textFont = const(listOf("Noto Sans Regular")),
                    textSize = const(13.sp),
                    textColor = const(Color.White),
                    textAllowOverlap = const(true),
                    textIgnorePlacement = const(true)
                )
                val selectedName = selectedPoints.singleOrNull()?.name.orEmpty()
                SymbolLayer(
                    id = "campus-pins",
                    source = pointsSource,
                    filter = !isCluster,
                    iconImage = switch(
                        feature.get("category").asString(),
                        *CampusPointCategory.entries.map { category ->
                            case(category.name.lowercase(), image(markers.getValue(category)))
                        }.toTypedArray(),
                        fallback = image(markers.getValue(CampusPointCategory.FACULTY))
                    ),
                    iconSize = switch(
                        condition(feature.get("name").asString() eq const(selectedName), const(1.25f)),
                        fallback = const(1f)
                    ),
                    iconAnchor = const(SymbolAnchor.Bottom),
                    iconAllowOverlap = const(true),
                    onClick = { features ->
                        selectedPoints = features.selectedCampusPoints()
                        focusManager.clearFocus()
                        ClickResult.Consume
                    }
                )
                SymbolLayer(
                    id = "campus-labels",
                    source = pointsSource,
                    minZoom = LABEL_MIN_ZOOM,
                    filter = all(!isCluster, feature.get("labelled").asBoolean()),
                    textField = format(span(feature.get("name").asString())),
                    textFont = const(listOf("Noto Sans Regular")),
                    textSize = const(11.sp),
                    textColor = switch(
                        feature.get("category").asString(),
                        case("academic_unit", const(Color(0xFF35204F))),
                        case("service_building", const(Color(0xFF0D5D5A))),
                        case("dining_hall", const(Color(0xFF65351C))),
                        fallback = const(Color(0xFF17324D))
                    ),
                    textHaloColor = const(Color.White),
                    textHaloWidth = const(1.5.dp),
                    textAnchor = const(SymbolAnchor.Top),
                    textOffset = offset(0.em, 0.45.em),
                    textMaxWidth = const(13.em)
                )
            }

            Column(Modifier.align(Alignment.TopStart).fillMaxWidth().statusBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    MapCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.back), onBackClick)
                    Spacer(Modifier.width(8.dp))
                    CampusSearchField(query = query, onQueryChange = { query = it }, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    MapCircle(Icons.Outlined.Feedback, stringResource(Res.string.campus_map_feedback)) { showFeedback = true }
                }
                if (query.isBlank()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        CampusFilterChip(
                            selected = allVisible,
                            onClick = { setVisibleCategories(CampusPointCategory.entries.toSet()) },
                            label = stringResource(Res.string.campus_map_all),
                            color = GatePalette.success
                        )
                        CampusPointCategory.entries.forEach { category ->
                            val style = category.style()
                            CampusFilterChip(
                                selected = !allVisible && category in visibleCategories,
                                onClick = {
                                    val next = when {
                                        // From "Tümü", the first tap shows only that category.
                                        allVisible -> setOf(category)
                                        category in visibleCategories -> visibleCategories - category
                                        else -> visibleCategories + category
                                    }
                                    setVisibleCategories(next.ifEmpty { CampusPointCategory.entries.toSet() })
                                },
                                label = style.chipLabel,
                                count = CampusPoints.all.count { it.category == category },
                                color = style.color
                            )
                        }
                    }
                } else {
                    CampusSearchResults(
                        results = searchResults,
                        onPointClick = ::focusOn,
                        modifier = Modifier.padding(start = 16.dp, top = 10.dp, end = 16.dp)
                    )
                }
            }

            if (selectedPoints.isNotEmpty()) {
                CampusPointInfoCard(
                    points = selectedPoints,
                    onPointClick = ::focusOn,
                    onClose = { selectedPoints = emptyList() },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(16.dp)
                        .onSizeChanged { bottomCardHeight = it.height + with(density) { 16.dp.roundToPx() } }
                )
            }
        }
    }
    if (showFeedback) {
        CampusMapFeedbackDialog(
            selectedPoint = selectedPoints.singleOrNull(),
            onDismiss = { showFeedback = false }
        )
    }
}

/** Controls float over the map: opaque dock surface, hairline and a soft shadow so they read on any tile. */
/** Solid round control over the map: the translucent glass circle vanishes on map tiles. */
@Composable
private fun MapCircle(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).floating(CircleShape).clip(CircleShape).background(GatePalette.dock)
            .border(0.5.dp, GatePalette.stroke, CircleShape).clickable(onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = GatePalette.textPrimary, modifier = Modifier.size(20.dp)) }
}

private fun Modifier.floating(shape: androidx.compose.ui.graphics.Shape): Modifier =
    shadow(10.dp, shape, ambientColor = Color.Black.copy(alpha = 0.12f), spotColor = Color.Black.copy(alpha = 0.18f))

@Composable
private fun CampusSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier.height(44.dp).floating(CircleShape).clip(CircleShape).background(GatePalette.dock)
            .border(0.5.dp, GatePalette.stroke, CircleShape).padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Search, contentDescription = null, tint = GatePalette.textSecondary, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) Text(stringResource(Res.string.campus_map_search_hint), color = GatePalette.textSecondary, style = GateType.meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                value = query, onValueChange = onQueryChange, singleLine = true,
                textStyle = GateType.meta.copy(color = GatePalette.textPrimary),
                cursorBrush = SolidColor(GatePalette.textPrimary), modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) Box(
            Modifier.size(32.dp).clip(CircleShape).background(GatePalette.glassStrong).clickable { onQueryChange("") },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Close, stringResource(Res.string.campus_map_clear_search), tint = GatePalette.textSecondary, modifier = Modifier.size(16.dp)) }
    }
}

@Composable
private fun CampusSearchResults(
    results: List<CampusPoint>,
    onPointClick: (CampusPoint) -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    Box(modifier.fillMaxWidth().floating(shape).clip(shape).background(GatePalette.dock).border(0.5.dp, GatePalette.stroke, shape)) {
        if (results.isEmpty()) {
            Text(stringResource(Res.string.campus_map_no_results), style = GateType.meta, color = GatePalette.textSecondary, modifier = Modifier.padding(16.dp))
        } else {
            LazyColumn(modifier = Modifier.heightIn(max = 340.dp)) {
                items(results, key = { it.name }) { point ->
                    CampusPointRow(point = point, onClick = { onPointClick(point) })
                    if (point != results.last()) SettingsHairline(inset = 62.dp)
                }
            }
        }
    }
}

/** Lift category colors on dark UI surfaces without changing their map pins. */
@Composable
private fun Color.onMapSurface(): Color =
    if (LocalThemeController.current.isDark) lerp(this, Color.White, 0.4f) else this

@Composable
private fun CategoryTile(category: CampusPointCategory, size: Int = 34) {
    val style = category.style()
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape((size * 0.3f).dp)).background(style.color.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) { Icon(style.icon, contentDescription = null, tint = style.color.onMapSurface(), modifier = Modifier.size((size * 0.55f).dp)) }
}

@Composable
private fun CampusPointRow(point: CampusPoint, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryTile(point.category)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(point.name, style = GateType.body, color = GatePalette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(point.category.label, style = GateType.caption.copy(fontWeight = FontWeight.Normal), color = GatePalette.textSecondary)
        }
    }
}

/** Category pill over the map: dock surface, a dot in the pin's colour, ink when chosen. */
@Composable
private fun CampusFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    color: Color,
    count: Int? = null,
) {
    Row(
        Modifier.height(36.dp).floating(CircleShape).clip(CircleShape)
            .background(if (selected) GatePalette.textPrimary else GatePalette.dock)
            .border(0.5.dp, if (selected) Color.Transparent else GatePalette.stroke, CircleShape)
            .clickable(onClick = onClick).padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color.onMapSurface()))
        Spacer(Modifier.width(7.dp))
        Text(label, color = if (selected) GatePalette.background else GatePalette.textPrimary, style = GateType.label)
        if (count != null) Text(
            " $count", color = if (selected) GatePalette.background.copy(alpha = 0.6f) else GatePalette.textSecondary,
            style = GateType.label.copy(fontWeight = FontWeight.Normal),
        )
    }
}

private fun List<CampusPoint>.toGeoJson(): String {
    val features = joinToString(separator = ",") { point ->
        """
            {
              "type": "Feature",
              "geometry": {
                "type": "Point",
                "coordinates": [${point.longitude}, ${point.latitude}]
              },
              "properties": {
                "name": "${point.name}",
                "category": "${point.category.name.lowercase()}",
                "labelled": ${point.category in LabelledCategories}
              }
            }
        """.trimIndent()
    }
    return """{"type":"FeatureCollection","features":[$features]}"""
}

private fun List<io.github.dellisd.spatialk.geojson.Feature>.selectedCampusPoints(): List<CampusPoint> {
    val selectedNames = mapNotNull { feature -> feature.getStringProperty("name") }.distinct()
    return selectedNames.mapNotNull { name -> CampusPoints.all.firstOrNull { point -> point.name == name } }
}

@Composable
private fun CampusPointInfoCard(
    points: List<CampusPoint>,
    onPointClick: (CampusPoint) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(24.dp)
    Column(modifier.fillMaxWidth().floating(shape).clip(shape).background(GatePalette.dock).border(0.5.dp, GatePalette.stroke, shape)) {
        if (points.size == 1) {
            val point = points.single()
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CategoryTile(point.category, size = 44)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(point.name, style = GateType.title.copy(fontSize = 18.sp, lineHeight = 23.sp), color = GatePalette.textPrimary)
                        Text(point.category.label, style = GateType.meta, color = GatePalette.textSecondary, modifier = Modifier.padding(top = 2.dp))
                    }
                    GlassCircle(Icons.Rounded.Close, stringResource(Res.string.campus_map_close), onClose, size = 34.dp)
                }
                Row(
                    Modifier.padding(top = 14.dp).fillMaxWidth().height(48.dp).clip(CircleShape).background(GatePalette.textPrimary)
                        .clickable { openWalkingDirections(point.latitude, point.longitude) },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.AutoMirrored.Outlined.DirectionsWalk, contentDescription = null, tint = GatePalette.background, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.campus_map_directions), color = GatePalette.background, style = GateType.label.copy(fontSize = 15.sp))
                }
            }
        } else {
            // Overlapping pins: let the user pick one instead of listing names without actions.
            Row(Modifier.padding(start = 16.dp, top = 12.dp, end = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.campus_map_points_here, points.size), style = GateType.body, color = GatePalette.textPrimary, modifier = Modifier.weight(1f))
                GlassCircle(Icons.Rounded.Close, stringResource(Res.string.campus_map_close), onClose, size = 34.dp)
            }
            points.forEachIndexed { index, point ->
                if (index > 0) SettingsHairline(inset = 62.dp)
                CampusPointRow(point = point, onClick = { onPointClick(point) })
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}
