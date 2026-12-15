package com.good4.campuscats

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.good4.community.GateType
import com.good4.core.presentation.AccentYellow
import com.good4.core.presentation.DeepGreen
import com.good4.core.presentation.GatePalette
import com.good4.core.presentation.PistachioGreen
import com.good4.core.presentation.PrimaryGreen
import good4.composeapp.generated.resources.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

// Good4 greens on the light page: lime for a good throw, deep green for the perfect spot.
private val GoodArc = DeepGreen
private val PerfectArc = PrimaryGreen
private val Burst = listOf(Color(0xFF3DDC97), DeepGreen, AccentYellow)

private const val LAP_MS = 1700f
private const val PERFECT_HALF_DEG = 10f
private const val GOOD_HALF_DEG = 36f
private const val NICE_HALF_DEG = 48f

private enum class GameState { AIM, FLYING, WRAPPING, DONE }

private sealed interface GameMessage {
    data class Hit(val quality: ThrowQuality) : GameMessage
    data object Early : GameMessage
    data object Late : GameMessage
    data object Escaped : GameMessage
}

/**
 * The catch itself, after the camera has found a real cat about a metre away: the cat sits at the
 * top as a sticker and a little yarn ball runs round a ring. Tap when it is on the green part
 * (the deep green spot is a perfect throw) and the yarn flies to the cat. Tries never run out.
 */
@Composable
internal fun CatCatchGame(
    photo: ImageBitmap?,
    catPortrait: @Composable (Modifier) -> Unit,
    onBack: () -> Unit,
    onCaught: (ThrowQuality) -> Unit,
    rollCatch: () -> Float = { Random.nextFloat() },
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var throwJob by remember { mutableStateOf<Job?>(null) }
    var state by remember { mutableStateOf(GameState.AIM) }
    var message by remember { mutableStateOf<GameMessage?>(null) }
    var angle by remember { mutableFloatStateOf(-90f) }
    var zone by remember { mutableFloatStateOf(randomZone(-90f)) }
    var stickerCenter by remember { mutableStateOf(Offset.Zero) }
    var ballCenter by remember { mutableStateOf(Offset.Zero) }
    val flight = remember { Animatable(0f) }
    val wobble = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }
    val burst = remember { Animatable(0f) }

    val loop = rememberInfiniteTransition(label = "game")
    val bob by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bob")

    // The marker runs round the ring while the player aims.
    LaunchedEffect(state) {
        if (state != GameState.AIM) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (true) {
            val now = withFrameMillis { it }
            angle = (angle + (now - last) / LAP_MS * 360f) % 360f
            last = now
        }
    }
    LaunchedEffect(message) {
        if (message != null) {
            delay(1600)
            message = null
        }
    }

    fun throwYarn() {
        if (state != GameState.AIM) return
        val off = angularDistance(angle, zone)
        val quality = when {
            abs(off) <= PERFECT_HALF_DEG -> ThrowQuality.PERFECT
            abs(off) <= GOOD_HALF_DEG -> ThrowQuality.GREAT
            abs(off) <= NICE_HALF_DEG -> ThrowQuality.NICE
            else -> null
        }
        if (quality == null) {
            message = if (off < 0) GameMessage.Early else GameMessage.Late
            return
        }
        state = GameState.FLYING
        message = GameMessage.Hit(quality)
        throwJob?.cancel()
        throwJob = scope.launch {
            flight.snapTo(0f)
            fade.snapTo(1f)
            flight.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
            state = GameState.WRAPPING
            val caught = CatCatchRules.isCaught(quality, rollCatch())
            repeat(if (caught) 3 else Random.nextInt(1, 3)) {
                delay(260)
                wobble.animateTo(16f, tween(110))
                wobble.animateTo(-16f, tween(170))
                wobble.animateTo(0f, tween(110))
            }
            delay(250)
            if (caught) {
                burst.snapTo(0f)
                burst.animateTo(1f, tween(600))
                if (isActive) {
                    state = GameState.DONE
                    onCaught(quality)
                }
            } else {
                fade.animateTo(0f, tween(300))
                message = GameMessage.Escaped
                flight.snapTo(0f)
                fade.snapTo(1f)
                zone = randomZone(angle)
                state = GameState.AIM
            }
        }
    }

    Box(modifier.fillMaxSize().background(GatePalette.background)) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(GatePalette.glass)
                        .border(0.5.dp, GatePalette.stroke, CircleShape).clickable {
                            throwJob?.cancel()
                            onBack()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Close, stringResource(Res.string.back), tint = GatePalette.textPrimary, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.weight(0.6f))
            // The cat, lifted out of its photo, waiting on a pistachio circle.
            Box(
                Modifier.size(220.dp)
                    .graphicsLayer { translationY = -bob * 6.dp.toPx() }
                    .onGloballyPositioned { stickerCenter = it.boundsInRoot().center },
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.size(196.dp).clip(CircleShape).background(PistachioGreen))
                if (photo != null) {
                    Image(photo, null, Modifier.size(220.dp), contentScale = ContentScale.Fit)
                } else {
                    Box(Modifier.size(176.dp).clip(CircleShape)) { catPortrait(Modifier.fillMaxSize()) }
                }
            }
            Spacer(Modifier.weight(1f))
            // The timing ring. Tap anywhere on it.
            Box(
                Modifier.size(280.dp)
                    .onGloballyPositioned { ballCenter = it.boundsInRoot().center }
                    .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = stringResource(Res.string.cat_game_tap),
                    onClick = ::throwYarn
                ),
                contentAlignment = Alignment.Center
            ) {
                val trackColor = GatePalette.glassStrong
                val halo = GatePalette.background
                Canvas(Modifier.fillMaxSize()) {
                    val track = 22.dp.toPx()
                    val r = size.minDimension / 2f - track
                    val topLeft = Offset(center.x - r, center.y - r)
                    val arcSize = Size(r * 2, r * 2)
                    drawCircle(trackColor, r, center, style = Stroke(track))
                    drawArc(GoodArc, zone - GOOD_HALF_DEG, GOOD_HALF_DEG * 2, false, topLeft, arcSize, style = Stroke(track, cap = StrokeCap.Round))
                    drawArc(PerfectArc, zone - PERFECT_HALF_DEG, PERFECT_HALF_DEG * 2, false, topLeft, arcSize, style = Stroke(track, cap = StrokeCap.Round))
                    if (state == GameState.AIM) {
                        val a = angle * PI.toFloat() / 180f
                        val at = Offset(center.x + cos(a) * r, center.y + sin(a) * r)
                        // A light halo keeps the marker readable on top of the green arcs.
                        drawCircle(halo, track * 1.05f, at)
                        drawYarnBall(Offset(center.x + cos(a) * r, center.y + sin(a) * r), track * 0.85f, angle * 2f)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(Res.string.cat_game_hint),
                color = GatePalette.textSecondary,
                style = GateType.meta,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp)
            )
            Spacer(Modifier.height(24.dp))
        }

        // The big yarn ball in the middle of the ring flies up to the cat and wraps it.
        val from = ballCenter
        val to = stickerCenter
        val t = flight.value
        val ballPx = with(LocalDensity.current) { 64.dp.toPx() }
        if (from != Offset.Zero) {
            val arcLift = -sin(t * PI.toFloat()) * 120f
            val x = from.x + (to.x - from.x) * t
            val y = from.y + (to.y - from.y) * t + arcLift
            Canvas(
                Modifier.offset { IntOffset((x - ballPx).roundToInt(), (y - ballPx).roundToInt()) }
                    .size(with(LocalDensity.current) { (ballPx * 2).toDp() })
                    .graphicsLayer {
                        val s = 1f - 0.35f * t
                        scaleX = s; scaleY = s
                        rotationZ = wobble.value
                        alpha = fade.value
                    }
            ) {
                drawYarnBall(center, size.minDimension * 0.42f, t * 540f)
            }
            if (burst.value > 0f && burst.value < 1f) {
                Canvas(Modifier.fillMaxSize()) {
                    val b = burst.value
                    for (i in 0 until 16) {
                        val a = i / 16f * 2f * PI.toFloat()
                        val r = ballPx * (0.6f + 2.6f * b)
                        drawCircle(Burst[i % 3], 5.dp.toPx() * (1f - b * 0.5f), to + Offset(cos(a) * r, sin(a) * r), alpha = 1f - b)
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = message != null,
            enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            val m = message
            val good = m is GameMessage.Hit
            Text(
                when (m) {
                    is GameMessage.Hit -> stringResource(
                        when (m.quality) {
                            ThrowQuality.PERFECT -> Res.string.cat_catch_quality_perfect
                            ThrowQuality.GREAT -> Res.string.cat_catch_quality_great
                            ThrowQuality.NICE -> Res.string.cat_catch_quality_nice
                        }
                    )
                    GameMessage.Early -> stringResource(Res.string.cat_game_early)
                    GameMessage.Late -> stringResource(Res.string.cat_game_late)
                    GameMessage.Escaped -> stringResource(Res.string.cat_catch_escaped)
                    null -> ""
                },
                color = if (good) Color.White else GatePalette.textPrimary,
                style = GateType.title,
                modifier = Modifier.clip(CircleShape)
                    .background(if (good) PerfectArc else GatePalette.dock)
                    .border(0.5.dp, GatePalette.stroke, CircleShape)
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            )
        }
    }
}

/** Signed distance from [a] to [b] in degrees, -180..180; negative means [a] is before [b]. */
private fun angularDistance(a: Float, b: Float): Float {
    var d = (a - b) % 360f
    if (d > 180f) d -= 360f
    if (d < -180f) d += 360f
    return d
}

/** A new green spot, never right where the marker is now. */
private fun randomZone(marker: Float): Float = (marker + 110f + Random.nextFloat() * 140f) % 360f
