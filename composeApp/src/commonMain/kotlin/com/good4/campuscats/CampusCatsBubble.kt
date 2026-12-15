package com.good4.campuscats

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.delay
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.good4.community.GateType
import com.good4.community.ProvideGateType
import com.good4.core.presentation.GatePalette
import com.good4.core.presentation.PrimaryGreen
import good4.composeapp.generated.resources.Res
import good4.composeapp.generated.resources.cats_bubble_hide
import good4.composeapp.generated.resources.cats_bubble_hidden
import good4.composeapp.generated.resources.cats_bubble_undo
import good4.composeapp.generated.resources.cats_map_entry
import good4.composeapp.generated.resources.cats_bubble_open
import good4.composeapp.generated.resources.cats_bubble_slogan
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

// A round button with the mascot inside, ears peeking over the rim, and a slogan tag beside it.
private val ButtonSize = 60.dp
private val MascotSize = 54.dp
private val EdgeGap = 12.dp

/**
 * The floating entry to Kampüs Kedileri on the home page: a round green button resting in the bottom-right
 * corner, just above the tab bar. It can be dragged and settles on the nearest side, opens the feature on tap
 * and hides with its small ×. The slogan shows beside it for a few seconds, then fades. The mascot blinks,
 * waves its tail and hops now and then; the motion is read in the draw phase, so only the mascot redraws.
 */
@Composable
fun CampusCatsBubble(
    onOpen: () -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
    /** Space kept free above the system navigation bar: the home's tab bar plus a small gap. */
    bottomInset: Dp = 74.dp,
) = ProvideGateType {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val bars = WindowInsets.systemBars.asPaddingValues()
        val sizePx = with(density) { ButtonSize.toPx() }
        val gapPx = with(density) { EdgeGap.toPx() }
        val minX = gapPx
        val maxX = maxOf(minX, constraints.maxWidth - sizePx - gapPx)
        val minY = with(density) { bars.calculateTopPadding().toPx() } + gapPx * 2
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val maxY = maxOf(minY, constraints.maxHeight - sizePx - with(density) { (navBottom + bottomInset).toPx() })
        val scope = rememberCoroutineScope()
        val pos = remember { Animatable(Offset(maxX, maxY), Offset.VectorConverter) }
        LaunchedEffect(minX, maxX, minY, maxY) {
            val clamped = Offset(pos.value.x.coerceIn(minX, maxX), pos.value.y.coerceIn(minY, maxY))
            if (clamped != pos.value) pos.snapTo(clamped)
        }
        val openLabel = stringResource(Res.string.cats_bubble_open)
        var showSlogan by remember { mutableStateOf(true) }
        LaunchedEffect(Unit) {
            delay(5000)
            showSlogan = false
        }
        val onRight = pos.targetValue.x + sizePx / 2 >= constraints.maxWidth / 2f

        val motion = rememberInfiniteTransition()
        val tail = motion.animateFloat(-1f, 1f, infiniteRepeatable(tween(1200), RepeatMode.Reverse))
        val blink = motion.animateFloat(1f, 1f, infiniteRepeatable(keyframes {
            durationMillis = 4600
            1f at 4200; 0.08f at 4290; 1f at 4400
        }))
        val hop = motion.animateFloat(0f, 0f, infiniteRepeatable(keyframes {
            durationMillis = 5200
            0f at 3800; 1f at 3980; 0f at 4160; 0.35f at 4280; 0f at 4400
        }))

        Box(
            Modifier
                .offset { IntOffset(pos.value.x.roundToInt(), pos.value.y.roundToInt()) }
                .size(ButtonSize)
                .pointerInput(maxX, maxY) {
                    detectDragGestures(
                        onDragStart = { showSlogan = false },
                        onDragEnd = {
                            // Settle on whichever side is nearer.
                            val target = Offset(
                                if (pos.value.x + sizePx / 2 < constraints.maxWidth / 2f) minX else maxX,
                                pos.value.y.coerceIn(minY, maxY),
                            )
                            scope.launch { pos.animateTo(target, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessLow)) }
                        },
                    ) { change, drag ->
                        change.consume()
                        scope.launch {
                            pos.snapTo(Offset((pos.value.x + drag.x).coerceIn(minX, maxX), (pos.value.y + drag.y).coerceIn(minY, maxY)))
                        }
                    }
                }
        ) {
            // Slogan tag, on the inner side of the button; in the theme's inverse colours so it reads on any page.
            AnimatedVisibility(
                visible = showSlogan,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center).sloganBeside(onRight, 8.dp),
            ) {
                Text(
                    stringResource(Res.string.cats_bubble_slogan),
                    color = GatePalette.background,
                    style = GateType.label.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    modifier = Modifier
                        .shadow(8.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.12f), spotColor = Color.Black.copy(alpha = 0.2f))
                        .clip(CircleShape)
                        .background(GatePalette.textPrimary)
                        .clickable(role = Role.Button, onClick = onOpen)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
            // The button: solid Good4 green with a soft shadow and a light inner rim, so it stands out on light
            // and dark pages alike.
            Box(
                Modifier
                    .fillMaxSize()
                    .shadow(14.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.18f), spotColor = Color.Black.copy(alpha = 0.30f))
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(ButtonLight, PrimaryGreen), center = Offset.Unspecified))
                    .border(2.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                    .clickable(role = Role.Button, onClick = onOpen)
                    .semantics { contentDescription = openLabel }
            )
            // The mascot, drawn over the button so its ears and tail can leave the circle.
            Canvas(
                Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-7).dp)
                    .size(MascotSize, MascotSize * 0.9f)
                    .graphicsLayer { translationY = -hop.value * 3.dp.toPx() }
            ) { drawMascot(blink = blink.value, tailSway = tail.value, onGreen = true) }
            // Close: small and quiet, on the outer top corner.
            Box(
                Modifier
                    .align(if (onRight) Alignment.TopEnd else Alignment.TopStart)
                    .offset(x = if (onRight) 8.dp else (-8).dp, y = (-8).dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onHide),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(16.dp).clip(CircleShape).background(GatePalette.dock).border(1.dp, GatePalette.stroke, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, stringResource(Res.string.cats_bubble_hide), tint = GatePalette.textSecondary, modifier = Modifier.size(10.dp))
                }
            }
        }
    }
}

private val ButtonLight = Color(0xFF1FA472)

/** Places the slogan outside the button: to its left when the button sits on the right edge, else to its right. */
private fun Modifier.sloganBeside(onRight: Boolean, gap: Dp) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
    layout(0, 0) {
        // Laid out at the button's centre: step out by half the button plus the gap.
        val half = (ButtonSize / 2).roundToPx()
        val x = if (onRight) -half - gap.roundToPx() - placeable.width else half + gap.roundToPx()
        placeable.place(x, -placeable.height / 2)
    }
}

// Mascot palette: a ginger kitten with a cream muzzle. Volume comes from gradients, not outlines.
private val FurLight = Color(0xFFFFCF94)
private val Fur = Color(0xFFF3A04E)
private val FurDeep = Color(0xFFD27A2C)
private val Stripe = Color(0xFFC46A22)
private val Cream = Color(0xFFFFF5E8)
private val CreamShade = Color(0xFFF3DEC4)
private val EarPink = Color(0xFFF7A9B0)
private val Eye = Color(0xFF2A2430)
private val NoseLight = Color(0xFFF79AA6)
private val NosePink = Color(0xFFEE7C8B)
private val Mouth = Color(0xFF6B4330)

/**
 * The mascot in a 100 × 90 unit box: a round, softly shaded kitten head with paws over the card edge and a
 * tail curling up behind. [blink] 1 is open, near 0 closed; [tailSway] -1..1.
 */
private fun DrawScope.drawMascot(blink: Float, tailSway: Float, onGreen: Boolean = false) {
    val u = size.width / 100f
    fun o(x: Float, y: Float) = Offset(x * u, y * u)

    // Tail, behind everything, curling up on the right.
    rotate(tailSway * 14f, pivot = o(76f, 76f)) {
        val tail = Path().apply {
            moveTo(76f * u, 76f * u)
            cubicTo(92f * u, 72f * u, 98f * u, 56f * u, 92f * u, 44f * u)
        }
        drawPath(tail, Brush.linearGradient(listOf(Fur, FurDeep), o(76f, 76f), o(92f, 44f)), style = Stroke(9f * u, cap = StrokeCap.Round))
        drawCircle(FurLight, 4.2f * u, o(92f, 44f))
    }

    // Ears with soft pink insides.
    for (side in listOf(-1f, 1f)) {
        fun ex(x: Float) = (50f + side * x) * u
        val ear = Path().apply {
            moveTo(ex(32f), 40f * u)
            lineTo(ex(27f), 13f * u)
            quadraticTo(ex(25f), 6f * u, ex(19f), 10f * u)
            lineTo(ex(6f), 26f * u)
            close()
        }
        drawPath(ear, Brush.verticalGradient(listOf(FurLight, Fur), 6f * u, 36f * u))
        val inner = Path().apply {
            moveTo(ex(27f), 32f * u)
            lineTo(ex(24.5f), 16f * u)
            quadraticTo(ex(23.5f), 12.5f * u, ex(20.5f), 15f * u)
            lineTo(ex(12f), 27f * u)
            close()
        }
        drawPath(inner, EarPink.copy(alpha = 0.85f))
    }

    // Head: lit from the upper left, darker toward the rim for volume.
    drawOval(
        Brush.radialGradient(listOf(FurLight, Fur, FurDeep), center = o(40f, 38f), radius = 46f * u),
        topLeft = o(15f, 20f), size = Size(70f * u, 60f * u),
    )
    drawArc(Color.White.copy(alpha = 0.35f), 200f, 70f, false, o(20f, 23f), Size(60f * u, 50f * u), style = Stroke(2.2f * u, cap = StrokeCap.Round))
    for ((x0, x1) in listOf(43f to 44.5f, 50f to 50f, 57f to 55.5f)) {
        drawLine(Stripe.copy(alpha = 0.55f), o(x0, 24f), o(x1, 32f), 3.2f * u, StrokeCap.Round)
    }

    // Blush and muzzle.
    drawOval(EarPink.copy(alpha = 0.40f), o(22f, 57f), Size(11f * u, 6f * u))
    drawOval(EarPink.copy(alpha = 0.40f), o(67f, 57f), Size(11f * u, 6f * u))
    val muzzle = Brush.verticalGradient(listOf(Cream, CreamShade), 56f * u, 72f * u)
    drawOval(muzzle, o(35f, 55f), Size(16f * u, 14f * u))
    drawOval(muzzle, o(49f, 55f), Size(16f * u, 14f * u))

    // Eyes: big and glossy; blinking squashes them.
    for (cx in listOf(36.5f, 63.5f)) {
        val ry = 7.6f * blink.coerceIn(0.08f, 1f)
        drawOval(Eye, Offset((cx - 6.4f) * u, (47f - ry) * u), Size(12.8f * u, 2 * ry * u))
        if (blink > 0.5f) {
            drawCircle(Color.White, 2.5f * u, o(cx + 2f, 44f))
            drawCircle(Color.White.copy(alpha = 0.8f), 1.2f * u, o(cx - 2.2f, 50.5f))
        }
    }

    // Nose and mouth.
    drawOval(Brush.verticalGradient(listOf(NoseLight, NosePink), 54f * u, 59f * u), o(46.6f, 54.5f), Size(6.8f * u, 4.6f * u))
    drawCircle(Color.White.copy(alpha = 0.7f), 0.9f * u, o(48.6f, 55.6f))
    val mouth = Path().apply {
        moveTo(50f * u, 59f * u)
        lineTo(50f * u, 61f * u)
        quadraticTo(47.5f * u, 64.5f * u, 44.5f * u, 62f * u)
        moveTo(50f * u, 61f * u)
        quadraticTo(52.5f * u, 64.5f * u, 55.5f * u, 62f * u)
    }
    drawPath(mouth, Mouth, style = Stroke(1.4f * u, cap = StrokeCap.Round))

    // Whiskers, light so they read on the fur.
    for (side in listOf(-1f, 1f)) {
        drawLine(Cream.copy(alpha = 0.9f), o(50f + side * 13f, 61f), o(50f + side * 30f, 58f), 0.9f * u, StrokeCap.Round)
        drawLine(Cream.copy(alpha = 0.9f), o(50f + side * 13f, 63.5f), o(50f + side * 29f, 65.5f), 0.9f * u, StrokeCap.Round)
    }

    // Contact shadow, then the paws resting in front.
    drawOval(Color.Black.copy(alpha = if (onGreen) 0.18f else 0.10f), o(26f, 83f), Size(48f * u, 6f * u))
    for (cx in listOf(38f, 62f)) {
        drawOval(Brush.verticalGradient(listOf(Cream, CreamShade), 76f * u, 88f * u), o(cx - 8.5f, 76f), Size(17f * u, 11f * u))
        drawLine(CreamShade, o(cx - 2.6f, 82.5f), o(cx - 2.6f, 86f), 0.9f * u, StrokeCap.Round)
        drawLine(CreamShade, o(cx + 2.6f, 82.5f), o(cx + 2.6f, 86f), 0.9f * u, StrokeCap.Round)
    }
}

/** Opens Kampüs Kedileri from inside the home page (the "Kampüs Haritası" card); null where the feature is not offered. */
val LocalOpenCampusCats = staticCompositionLocalOf<(() -> Unit)?> { null }

/**
 * The home's cats bubble plus its safety net: hiding it shows a short "Geri al" notice that brings it right back.
 * Hidden lasts until the app is opened again (saved only with the screen state).
 */
@Composable
fun CampusCatsHomeEntry(
    showBubble: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 74.dp,
) {
    var hidden by rememberSaveable { mutableStateOf(false) }
    var undoShown by remember { mutableStateOf(false) }
    LaunchedEffect(undoShown) {
        if (undoShown) {
            delay(6000)
            undoShown = false
        }
    }
    Box(modifier.fillMaxSize()) {
        if (showBubble && !hidden) {
            CampusCatsBubble(onOpen = onOpen, onHide = { hidden = true; undoShown = true }, bottomInset = bottomInset)
        }
        AnimatedVisibility(
            visible = showBubble && undoShown,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = bottomInset + 4.dp),
        ) {
            ProvideGateType {
                val shape = RoundedCornerShape(18.dp)
                Row(
                    Modifier.padding(horizontal = 24.dp).clip(shape).background(GatePalette.toast)
                        .border(0.5.dp, GatePalette.stroke, shape).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(Res.string.cats_bubble_hidden), color = GatePalette.textPrimary, style = GateType.meta)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        stringResource(Res.string.cats_bubble_undo),
                        color = GatePalette.background,
                        style = GateType.label.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.clip(CircleShape).background(GatePalette.textPrimary)
                            .clickable(role = Role.Button) { hidden = false; undoShown = false }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

/** A small green pill with the mascot's head: the cats' entry inside the "Kampüs Haritası" card. */
@Composable
fun CampusCatsCardEntry(onClick: () -> Unit, modifier: Modifier = Modifier) = ProvideGateType {
    val label = stringResource(Res.string.cats_map_entry)
    Row(
        modifier.heightIn(min = 30.dp).clip(CircleShape).background(PrimaryGreen)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }
            .padding(start = 4.dp, end = 11.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(26.dp, 23.4.dp)) { drawMascot(blink = 1f, tailSway = 0f, onGreen = true) }
        Spacer(Modifier.width(3.dp))
        Text(label, color = Color.White, style = GateType.caption.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
    }
}

/** Debug-only: the sample home with the bubble; tapping it opens the cats feature (drawn scene, no camera). */
@Composable
fun CampusCatsBubbleShowcase(dark: Boolean = false) {
    var open by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    com.good4.core.presentation.Good4Theme(darkTheme = dark) {
        Box(Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalOpenCampusCats provides { open = true }) {
                com.good4.community.EventAdmissionShowcase(if (dark) "home-dark" else "home")
            }
            CampusCatsHomeEntry(showBubble = !open, onOpen = { open = true })
            if (open) CampusCatsApp(useCamera = false, onClose = { open = false })
        }
    }
}
