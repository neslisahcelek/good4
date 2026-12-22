package com.good4.campuscats

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import kotlin.math.sin

/**
 * Debug-only preview of the cat catch screen. The simulator has no camera, so a drawn campus scene
 * stands in for it and the "Yaklaş / Uzaklaş" pills play the part of walking towards the cat.
 * Opened on iOS with `-campusCatsShowcase <far|near|meet>` (`meet` starts on the after-catch sheet); nothing here reads Firebase.
 */
private val SimulatedPlace = GeoPoint(36.89610, 30.65890)

// Where the drawn cat sits in the frame: feet a little below the middle.
private const val CAT_FEET_Y = 0.70f
// Drawn cat is ~0.95 of its height wide including the tail.
private const val CAT_WIDTH_TO_HEIGHT = 0.95f

@Composable
fun CatCatchShowcase(
    scenario: String,
    onBack: () -> Unit = {},
    onOpenAlbum: () -> Unit = {},
    keepInJournal: Boolean = false
) {
    val catch = rememberJournalCatch()
    var targetMeters by remember { mutableFloatStateOf(if (scenario == "near" || scenario == "meet") 1.0f else 3.0f) }
    val meters by animateFloatAsState(targetMeters, tween(700))

    val sway = rememberInfiniteTransition(label = "sway")
    val handShake by sway.animateFloat(0f, 6.283f, infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart), label = "hand")
    val tail by sway.animateFloat(-1f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "tail")

    // The detector sees the cat a little off-centre as the phone moves in the hand.
    val widthFraction = CatDistance.widthFractionAt(meters)
    val centerX = 0.5f + 0.025f * sin(handShake)
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val aspect = if (maxHeight > 0.dp) maxWidth / maxHeight else 0.56f
    val heightFraction = widthFraction / CAT_WIDTH_TO_HEIGHT * aspect
    val detection = CatDetection(
        centerX = centerX + widthFraction * 0.08f,
        centerY = CAT_FEET_Y - heightFraction / 2f,
        widthFraction = widthFraction,
        heightFraction = heightFraction
    )

    var torchOn by remember { mutableStateOf(false) }
    CatCatchScreen(
        detection = detection,
        onBack = onBack,
        onOpenAlbum = onOpenAlbum,
        startCaught = scenario == "meet",
        // Without a camera the catch is placed at the library, so the journal and map can be tried out.
        captureCatPhoto = { if (keepInJournal) catch.finish(catch.begin(SimulatedPlace), null); null },
        candidates = if (keepInJournal) catch.candidates else CampusCatsSample.nearby,
        zone = if (keepInJournal) catch.zone else CampusCatsSample.zone,
        nearestTag = !keepInJournal || catch.nearestTag,
        onMet = { if (keepInJournal) catch.met(it) },
        onUnmet = { if (keepInJournal) catch.unmet(it) },
        onDiscovered = { name, coat -> if (keepInJournal) catch.discovered(name, coat) },
        cameraLayer = { wrapped ->
            Canvas(Modifier.fillMaxSize()) {
                drawCampusScene(meters)
                if (!wrapped) {
                    val catHeight = widthFraction * size.width / CAT_WIDTH_TO_HEIGHT
                    drawSittingCat(Offset(centerX * size.width, CAT_FEET_Y * size.height), catHeight, GingerTabbyCoat, tail)
                }
            }
        },
        catPortrait = { CatPortraitArt(GingerTabbyCoat, it) },
        // No torch in the simulator: the button is shown so its look can be checked.
        torchAvailable = true,
        torchOn = torchOn,
        onToggleTorch = { torchOn = !torchOn },
        simulatorControls = {
            Row(
                Modifier.fillMaxWidth().padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(Res.string.cat_catch_sim_label), color = Color(0xFFB9B8B3), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                SimPill(stringResource(Res.string.cat_catch_sim_away)) { targetMeters = (targetMeters + 0.5f).coerceAtMost(4f) }
                SimPill(stringResource(Res.string.cat_catch_sim_closer)) { targetMeters = (targetMeters - 0.5f).coerceAtLeast(0.6f) }
            }
        }
    )
    }
}

@Composable
private fun SimPill(text: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(Color(0xD9161716)).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(text, color = Color(0xFFF7F6F2), fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

/** A soft campus backdrop: sky, faculty building, trees, lawn and a path. Zooms a little as you walk. */
private fun DrawScope.drawCampusScene(meters: Float) {
    val w = size.width
    val h = size.height
    val zoom = 1f + (3.2f - meters).coerceAtLeast(0f) * 0.07f
    val horizon = h * (0.46f - (zoom - 1f) * 0.15f)

    drawRect(Color(0xFFC9DCE8), size = Size(w, horizon))
    drawRect(Color(0xFFE3ECF1), topLeft = Offset(0f, horizon * 0.55f), size = Size(w, horizon * 0.45f))

    // Faculty building.
    val bw = w * 0.9f * zoom
    val bh = h * 0.17f * zoom
    val bl = w / 2f - bw / 2f
    val bt = horizon - bh
    drawRect(Color(0xFFE0D3BE), Offset(bl, bt), Size(bw, bh))
    drawRect(Color(0xFFC7B79E), Offset(bl, bt), Size(bw, bh * 0.08f))
    val cols = 9
    for (r in 0..2) for (c in 0 until cols) {
        drawRect(
            Color(0xFF8EA3AE),
            Offset(bl + bw * (0.05f + c * 0.105f), bt + bh * (0.18f + r * 0.27f)),
            Size(bw * 0.06f, bh * 0.15f)
        )
    }

    // Trees.
    for ((x, s) in listOf(0.08f to 1.1f, 0.3f to 0.8f, 0.74f to 0.9f, 0.95f to 1.2f)) {
        val tx = w / 2f + (x * w - w / 2f) * zoom
        val r = w * 0.09f * s * zoom
        drawRect(Color(0xFF7A5C42), Offset(tx - r * 0.12f, horizon - r * 0.9f), Size(r * 0.24f, r * 0.95f))
        drawCircle(Color(0xFF6E9B57), r, Offset(tx, horizon - r * 1.4f))
        drawCircle(Color(0xFF82AE68), r * 0.7f, Offset(tx - r * 0.35f, horizon - r * 1.7f))
    }

    // Lawn and path.
    drawRect(Color(0xFF93B874), Offset(0f, horizon), Size(w, h - horizon))
    val path = Path().apply {
        moveTo(w * 0.47f, horizon)
        lineTo(w * 0.53f, horizon)
        lineTo(w * 0.9f, h)
        lineTo(w * 0.1f, h)
        close()
    }
    drawPath(path, Color(0xFFD5CCBD))
    for (i in 0..6) {
        val t = i / 7f
        val y = horizon + (h - horizon) * t * t
        drawLine(Color(0xFFC4BAA9), Offset(w * (0.47f - 0.37f * t * t), y), Offset(w * (0.53f + 0.37f * t * t), y), 2f)
    }
    // Light vignette so the white overlays stay readable, as on a real camera image.
    drawRect(Color.Black.copy(alpha = 0.12f))
}
