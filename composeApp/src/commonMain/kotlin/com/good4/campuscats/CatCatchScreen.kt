package com.good4.campuscats

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.good4.community.GateType
import com.good4.community.ProvideGateType
import com.good4.core.presentation.GatePalette
import com.good4.core.presentation.SecondaryContainer
import good4.composeapp.generated.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import kotlin.math.roundToInt
import kotlin.random.Random

// The catch screen sits on a live camera image, so its controls keep the dark event-page tokens in
// both themes (like the gate scanner): dark glass, hairline strokes, no shadows, Good4 green for go.
private val CameraGlass = Color(0x73000000)
private val CameraStroke = Color(0x24FFFFFF)
private val OnCamera = Color(0xFFF7F6F2)
private val OnCameraMuted = Color(0xCCF7F6F2)
private val Go = Color(0xFF3DDC97)
private val GoInk = Color(0xFF0D0E0D)
private val Stop = Color(0xFFFF6B5E)
private val TextOnCamera = Shadow(Color(0x80000000), Offset(0f, 1f), 8f)

private enum class CatchPhase { AIMING, GAME, CAUGHT }

private enum class AimState { SEARCHING, CHECKING, PICTURE, FAR, TOO_CLOSE, READY }

/**
 * Catch screen. The camera image and the cat's place in it come from outside: [cameraLayer] draws
 * the picture (a live camera on a phone, a drawn scene in the showcase) and [detection] says where
 * the cat is. Only a real cat about a metre away can be caught: "Yakala" takes its photo and opens
 * the timing game ([CatCatchGame]). There are no limits or purchases: tries never run out.
 */
@Composable
fun CatCatchScreen(
    detection: CatDetection?,
    onBack: () -> Unit,
    onOpenAlbum: () -> Unit,
    cameraLayer: @Composable (catWrapped: Boolean) -> Unit,
    catPortrait: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
    rollCatch: () -> Float = { Random.nextFloat() },
    captureCatPhoto: suspend () -> ImageBitmap? = { null },
    showMeasurements: Boolean = false,
    candidates: List<CampusCat> = CampusCatsSample.nearby,
    zone: String? = CampusCatsSample.zone,
    nearestTag: Boolean = true,
    onMet: (CampusCat) -> Unit = {},
    onUnmet: (CampusCat) -> Unit = {},
    onDiscovered: (String, CoatType?) -> Unit = { _, _ -> },
    torchAvailable: Boolean = false,
    torchOn: Boolean = false,
    onToggleTorch: () -> Unit = {},
    startCaught: Boolean = false,
    simulatorControls: (@Composable () -> Unit)? = null
) = ProvideGateType {
    val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf(if (startCaught) CatchPhase.CAUGHT else CatchPhase.AIMING) }
    var capturing by remember { mutableStateOf(false) }
    var lastQuality by remember { mutableStateOf<ThrowQuality?>(null) }
    var lastMeters by remember { mutableStateOf<Float?>(null) }
    var caughtPhoto by remember { mutableStateOf<ImageBitmap?>(null) }
    var photoJob by remember { mutableStateOf<Job?>(null) }
    var catches by remember { mutableStateOf(0) }
    val photoPending = photoJob?.isActive == true
    // While the photo is still being made, a soft placeholder instead of a drawn cat that is not this one.
    val portrait: @Composable (Modifier) -> Unit = { m ->
        if (photoPending) PhotoPlaceholder(m) else catPortrait(m)
    }

    if (phase != CatchPhase.AIMING) {
        com.good4.community.CommunityBackHandler(onBack = { phase = CatchPhase.AIMING })
    }

    val meters = detection?.meters
    val aim = when {
        detection == null || meters == null -> AimState.SEARCHING
        detection.looksLikeScreen -> AimState.PICTURE
        meters < CatDistance.TOO_CLOSE_M -> AimState.TOO_CLOSE
        CatDistance.isInRange(meters) && !detection.screenChecked -> AimState.CHECKING
        CatDistance.isInRange(meters) -> AimState.READY
        else -> AimState.FAR
    }
    val canCatch = aim == AimState.READY && phase == CatchPhase.AIMING && !capturing

    val loop = rememberInfiniteTransition(label = "loop")
    val bob by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bob")
    val frameColor by animateColorAsState(
        when (aim) {
            AimState.READY -> Go
            AimState.PICTURE -> Stop
            else -> OnCamera
        },
        tween(250)
    )
    val catchAlpha by animateFloatAsState(if (canCatch) 1f else 0.45f, tween(200))

    // The torch only helps while looking for the cat; switch it off for the game and the sheet.
    LaunchedEffect(phase) {
        if (phase != CatchPhase.AIMING && torchOn) onToggleTorch()
    }

    BoxWithConstraints(modifier.fillMaxSize().background(Color.Black)) {
        val density = LocalDensity.current
        val w = with(density) { maxWidth.toPx() }
        val h = with(density) { maxHeight.toPx() }

        // Keep the live camera & ML detector running only while aiming, never behind the opaque game or meet sheet.
        if (phase == CatchPhase.AIMING) {
            cameraLayer(false)
        }

        // Focus frame around the cat (or an idle viewfinder while searching).
        if (phase == CatchPhase.AIMING) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 2.5.dp.toPx()
                val d = detection
                val (left, top, boxW, boxH) = if (d != null) {
                    listOf(d.centerX * w - d.widthFraction * w / 2f, d.centerY * h - d.heightFraction * h / 2f, d.widthFraction * w, d.heightFraction * h)
                } else {
                    val side = w * 0.62f
                    listOf((w - side) / 2f, h * 0.42f - side / 2f, side, side)
                }
                val corner = minOf(boxW, boxH) * 0.16f
                val c = if (d == null) OnCamera.copy(alpha = 0.7f) else frameColor
                fun l(a: Offset, b: Offset) = drawLine(c, a, b, stroke, StrokeCap.Round)
                l(Offset(left, top), Offset(left + corner, top)); l(Offset(left, top), Offset(left, top + corner))
                l(Offset(left + boxW, top), Offset(left + boxW - corner, top)); l(Offset(left + boxW, top), Offset(left + boxW, top + corner))
                l(Offset(left, top + boxH), Offset(left + corner, top + boxH)); l(Offset(left, top + boxH), Offset(left, top + boxH - corner))
                l(Offset(left + boxW, top + boxH), Offset(left + boxW - corner, top + boxH)); l(Offset(left + boxW, top + boxH), Offset(left + boxW, top + boxH - corner))
            }

            // The catch button: a yarn ball that wakes up when the cat is about a metre away.
            Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    Modifier.size(96.dp)
                        .graphicsLayer {
                            translationY = if (canCatch) -bob * 5.dp.toPx() else 0f
                            alpha = catchAlpha
                        }
                        .clip(CircleShape)
                        .clickable(enabled = canCatch) {
                            val d = detection ?: return@clickable
                            capturing = true
                            lastMeters = d.meters
                            caughtPhoto = null
                            val catchNumber = ++catches
                            // UNDISPATCHED: the camera hands over its last frame right now, before it is
                            // closed for the game. Cropping and encoding the photo (seconds on some phones)
                            // then go on in the background, so the game opens at once instead of waiting.
                            // NonCancellable: leaving the screen must not drop the photo of a cat the player
                            // already chose; it is saved once ready. Only the latest catch shows its photo.
                            val job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                val photo = withContext(NonCancellable) {
                                    // A failed photo must not end the catch: the game goes on without it.
                                    try {
                                        captureCatPhoto()
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        null
                                    }
                                }
                                if (catchNumber == catches) caughtPhoto = photo
                            }
                            photoJob = job
                            job.invokeOnCompletion { if (photoJob === job) photoJob = null }
                            phase = CatchPhase.GAME
                            capturing = false
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(Modifier.fillMaxSize()) { drawYarnBall(center, size.minDimension * 0.42f, 0f) }
                }
                Text(
                    stringResource(if (canCatch) Res.string.cat_catch_go else Res.string.cat_catch_kind_hint),
                    color = if (canCatch) OnCamera else OnCameraMuted,
                    style = (if (canCatch) GateType.headline else GateType.label).copy(shadow = TextOnCamera),
                    textAlign = TextAlign.Center
                )
            }

            // Top: close, status line and the torch.
            Column(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(Modifier.fillMaxWidth()) {
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(CameraGlass).border(0.5.dp, CameraStroke, CircleShape).clickable(onClick = onBack),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Close, stringResource(Res.string.back), tint = OnCamera, modifier = Modifier.size(20.dp))
                    }
                    if (torchAvailable) {
                        TorchButton(torchOn, onToggleTorch, Modifier.align(Alignment.CenterEnd))
                    }
                }
                StatusPill(aim, meters)
                if (showMeasurements && detection != null) {
                    Text(
                        stringResource(
                            Res.string.cat_catch_measurements,
                            CatDistance.format(detection.meters),
                            if (detection.measured) stringResource(Res.string.cat_catch_measure_depth) else stringResource(Res.string.cat_catch_measure_size),
                            detection.screenScore?.let { (it * 100).roundToInt().toString() } ?: "—"
                        ),
                        color = OnCameraMuted,
                        style = GateType.caption.copy(shadow = TextOnCamera)
                    )
                }
                simulatorControls?.invoke()
            }
        }

        // The game stays behind the meet sheet, so the space above the sheet is not left black.
        AnimatedVisibility(
            visible = phase != CatchPhase.AIMING,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(220))
        ) {
            CatCatchGame(
                photo = caughtPhoto,
                catPortrait = portrait,
                onBack = { phase = CatchPhase.AIMING },
                onCaught = { quality ->
                    lastQuality = quality
                    phase = CatchPhase.CAUGHT
                },
                rollCatch = rollCatch
            )
        }

        AnimatedVisibility(
            visible = phase == CatchPhase.CAUGHT,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(220))
        ) {
            // A dim layer that also keeps taps from reaching the finished game underneath.
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = GatePalette.backdropAlpha))
                    .pointerInput(Unit) { detectTapGestures { } }
            )
        }

        AnimatedVisibility(
            visible = phase == CatchPhase.CAUGHT,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            val quality = lastQuality
            val caughtMeters = lastMeters
            CatMeetSheet(
                photo = caughtPhoto,
                catPortrait = portrait,
                candidates = candidates,
                zone = zone,
                throwLine = if (quality != null && caughtMeters != null) {
                    stringResource(Res.string.cat_found_throw, qualityLabel(quality), CatDistance.format(caughtMeters))
                } else null,
                onOpenAlbum = onOpenAlbum,
                nearestTag = nearestTag,
                onMet = onMet,
                onUnmet = onUnmet,
                onDiscovered = onDiscovered,
                onSearchAgain = { phase = CatchPhase.AIMING }
            )
        }
    }
}

/** Shown where the cat's photo goes while it is still being made. */
@Composable
private fun PhotoPlaceholder(modifier: Modifier) {
    val pulse by rememberInfiniteTransition(label = "photo").animateFloat(
        0.35f, 0.7f, infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse"
    )
    Box(modifier.background(SecondaryContainer).graphicsLayer { alpha = pulse })
}

/** Torch toggle for night: a drawn bolt on dark glass, lit up in Good4 green while on. */
@Composable
private fun TorchButton(on: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(if (on) Res.string.cat_catch_torch_off else Res.string.cat_catch_torch_on)
    Box(
        modifier.size(40.dp).clip(CircleShape)
            .background(if (on) Go else CameraGlass)
            .border(0.5.dp, CameraStroke, CircleShape)
            .clickable(onClickLabel = label, onClick = onToggle)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(20.dp)) {
            val s = size.minDimension
            val bolt = Path().apply {
                moveTo(s * 0.58f, s * 0.04f)
                lineTo(s * 0.18f, s * 0.56f)
                lineTo(s * 0.46f, s * 0.56f)
                lineTo(s * 0.38f, s * 0.96f)
                lineTo(s * 0.82f, s * 0.40f)
                lineTo(s * 0.54f, s * 0.40f)
                close()
            }
            drawPath(bolt, if (on) GoInk else OnCamera)
        }
    }
}

@Composable
private fun qualityLabel(q: ThrowQuality) = stringResource(
    when (q) {
        ThrowQuality.PERFECT -> Res.string.cat_catch_quality_perfect
        ThrowQuality.GREAT -> Res.string.cat_catch_quality_great
        ThrowQuality.NICE -> Res.string.cat_catch_quality_nice
    }
)

/** One short line under the close button that always says what to do next. */
@Composable
private fun StatusPill(aim: AimState, meters: Float?) {
    val background by animateColorAsState(
        when (aim) {
            AimState.READY -> Go
            AimState.PICTURE -> Stop
            else -> CameraGlass
        },
        tween(250)
    )
    val text = when (aim) {
        AimState.SEARCHING -> stringResource(Res.string.cat_catch_searching)
        AimState.CHECKING -> stringResource(Res.string.cat_catch_checking)
        AimState.PICTURE -> stringResource(Res.string.cat_catch_picture)
        AimState.TOO_CLOSE -> stringResource(Res.string.cat_catch_too_close)
        AimState.READY -> stringResource(Res.string.cat_catch_ready_tap)
        AimState.FAR -> stringResource(Res.string.cat_catch_distance, CatDistance.format(meters ?: 0f))
    }
    Row(
        Modifier.clip(CircleShape).background(background).border(0.5.dp, CameraStroke, CircleShape)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (aim == AimState.FAR && meters != null) {
            DistanceDots(meters)
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text,
            color = if (aim == AimState.READY) GoInk else OnCamera,
            style = GateType.body.copy(fontWeight = FontWeight.SemiBold)
        )
    }
}

/** Four dots that fill as the player walks from ~3 m to the throwing range. */
@Composable
private fun DistanceDots(meters: Float) {
    val progress = ((3.2f - meters) / (3.2f - CatDistance.CATCH_RANGE_M)).coerceIn(0f, 1f)
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (i in 0 until 4) {
            val filled = progress >= (i + 1) / 4f - 0.001f
            Box(Modifier.size(7.dp).clip(CircleShape).background(if (filled) Go else CameraStroke))
        }
    }
}

/** Square portrait used when there is no photo (the showcase); draws the cat on a soft tile. */
@Composable
fun CatPortraitArt(coat: CatCoat, modifier: Modifier = Modifier) {
    Canvas(modifier.aspectRatio(1f).background(SecondaryContainer)) {
        drawSittingCat(Offset(size.width * 0.45f, size.height * 0.95f), size.height * 0.82f, coat)
    }
}

@Preview
@Composable
private fun CatCatchScreenPreview() {
    com.good4.core.presentation.Good4Theme {
        CatCatchScreen(
            detection = CatDetection(0.5f, 0.55f, 0.4f, 0.35f, depthMeters = 1.0f),
            onBack = {},
            onOpenAlbum = {},
            cameraLayer = { Box(Modifier.fillMaxSize().background(Color(0xFF1F2B1D))) },
            catPortrait = { CatPortraitArt(GingerTabbyCoat, it) }
        )
    }
}
