package com.good4.campuscats

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate

/** Colours of one cat's coat, used by the showcase scene and the collection card. */
data class CatCoat(
    val base: Color,
    val stripe: Color,
    val belly: Color,
    val eye: Color
)

val GingerTabbyCoat = CatCoat(
    base = Color(0xFFE39A4F),
    stripe = Color(0xFFB8692A),
    belly = Color(0xFFF6DDB8),
    eye = Color(0xFF8DBF3F)
)

val GrayCoat = CatCoat(
    base = Color(0xFF9EA3A8),
    stripe = Color(0xFF7D8288),
    belly = Color(0xFFD9DCDF),
    eye = Color(0xFFD9A441)
)

val BlackCoat = CatCoat(
    base = Color(0xFF2C2A29),
    stripe = Color(0xFF2C2A29),
    belly = Color(0xFF3A3836),
    eye = Color(0xFFE2C044)
)

val TuxedoCoat = CatCoat(
    base = Color(0xFF2C2A29),
    stripe = Color(0xFF2C2A29),
    belly = Color(0xFFF4F2EE),
    eye = Color(0xFF8DBF3F)
)

val TabbyCoat = CatCoat(
    base = Color(0xFF9C8B74),
    stripe = Color(0xFF4F4436),
    belly = Color(0xFFE5DCCB),
    eye = Color(0xFF8DBF3F)
)

val WhiteCoat = CatCoat(
    base = Color(0xFFF2F0EB),
    stripe = Color(0xFFE2DED6),
    belly = Color(0xFFFFFFFF),
    eye = Color(0xFF6FA8DC)
)

val CalicoCoat = CatCoat(
    base = Color(0xFFF1E8DA),
    stripe = Color(0xFFD9893F),
    belly = Color(0xFFFFFFFF),
    eye = Color(0xFF8DBF3F)
)

fun coatArt(type: CoatType): CatCoat = when (type) {
    CoatType.TABBY -> TabbyCoat
    CoatType.GINGER -> GingerTabbyCoat
    CoatType.BLACK -> BlackCoat
    CoatType.WHITE -> WhiteCoat
    CoatType.GRAY -> GrayCoat
    CoatType.TUXEDO -> TuxedoCoat
    CoatType.CALICO -> CalicoCoat
}

private val CatNose = Color(0xFFE58A8A)
private val CatInk = Color(0xFF2B211A)

/**
 * A sitting cat facing the camera. [feet] is the bottom centre, [h] the height from feet to ear tips.
 * [tailSway] is -1..1 and moves the tail tip.
 */
fun DrawScope.drawSittingCat(feet: Offset, h: Float, coat: CatCoat, tailSway: Float = 0f) {
    val cx = feet.x
    val by = feet.y

    // Ground shadow.
    drawOval(
        color = Color.Black.copy(alpha = 0.18f),
        topLeft = Offset(cx - 0.42f * h, by - 0.05f * h),
        size = Size(0.84f * h, 0.1f * h)
    )

    // Tail first, so the body sits on top of it.
    val tail = Path().apply {
        moveTo(cx + 0.22f * h, by - 0.06f * h)
        cubicTo(
            cx + 0.52f * h, by - 0.04f * h,
            cx + 0.56f * h, by - 0.26f * h,
            cx + (0.44f + 0.06f * tailSway) * h, by - (0.46f - 0.02f * tailSway) * h
        )
    }
    drawPath(tail, coat.base, style = Stroke(width = 0.085f * h, cap = StrokeCap.Round))
    drawPath(tail, coat.stripe.copy(alpha = 0.35f), style = Stroke(width = 0.03f * h, cap = StrokeCap.Round))

    // Body and belly.
    drawOval(coat.base, Offset(cx - 0.31f * h, by - 0.56f * h), Size(0.62f * h, 0.56f * h))
    for (i in 0..2) {
        val y = by - (0.42f - i * 0.1f) * h
        drawLine(coat.stripe, Offset(cx - 0.29f * h, y), Offset(cx - 0.2f * h, y + 0.02f * h), 0.025f * h, StrokeCap.Round)
        drawLine(coat.stripe, Offset(cx + 0.29f * h, y), Offset(cx + 0.2f * h, y + 0.02f * h), 0.025f * h, StrokeCap.Round)
    }
    drawOval(coat.belly, Offset(cx - 0.15f * h, by - 0.42f * h), Size(0.3f * h, 0.38f * h))

    // Front paws.
    drawOval(coat.belly, Offset(cx - 0.17f * h, by - 0.08f * h), Size(0.14f * h, 0.09f * h))
    drawOval(coat.belly, Offset(cx + 0.03f * h, by - 0.08f * h), Size(0.14f * h, 0.09f * h))

    // Ears.
    fun ear(sign: Float) {
        val outer = Path().apply {
            moveTo(cx + sign * 0.23f * h, by - 0.68f * h)
            lineTo(cx + sign * 0.19f * h, by - 1.0f * h)
            lineTo(cx + sign * 0.03f * h, by - 0.84f * h)
            close()
        }
        drawPath(outer, coat.base)
        val inner = Path().apply {
            moveTo(cx + sign * 0.19f * h, by - 0.74f * h)
            lineTo(cx + sign * 0.18f * h, by - 0.92f * h)
            lineTo(cx + sign * 0.08f * h, by - 0.82f * h)
            close()
        }
        drawPath(inner, CatNose.copy(alpha = 0.75f))
    }
    ear(-1f)
    ear(1f)

    // Head.
    val headCenter = Offset(cx, by - 0.64f * h)
    drawCircle(coat.base, 0.25f * h, headCenter)
    for (i in -1..1) {
        drawLine(
            coat.stripe,
            Offset(cx + i * 0.06f * h, by - 0.86f * h),
            Offset(cx + i * 0.045f * h, by - 0.77f * h),
            0.028f * h,
            StrokeCap.Round
        )
    }
    drawOval(coat.belly, Offset(cx - 0.13f * h, by - 0.6f * h), Size(0.26f * h, 0.16f * h))

    // Eyes.
    for (sign in listOf(-1f, 1f)) {
        val ex = cx + sign * 0.095f * h
        drawOval(coat.eye, Offset(ex - 0.04f * h, by - 0.71f * h), Size(0.08f * h, 0.095f * h))
        drawOval(CatInk, Offset(ex - 0.012f * h, by - 0.705f * h), Size(0.024f * h, 0.085f * h))
        drawCircle(Color.White, 0.011f * h, Offset(ex + 0.016f * h, by - 0.69f * h))
    }

    // Nose, mouth, whiskers.
    val nose = Path().apply {
        moveTo(cx - 0.03f * h, by - 0.575f * h)
        lineTo(cx + 0.03f * h, by - 0.575f * h)
        lineTo(cx, by - 0.545f * h)
        close()
    }
    drawPath(nose, CatNose)
    drawLine(CatInk, Offset(cx, by - 0.545f * h), Offset(cx - 0.035f * h, by - 0.515f * h), 0.008f * h, StrokeCap.Round)
    drawLine(CatInk, Offset(cx, by - 0.545f * h), Offset(cx + 0.035f * h, by - 0.515f * h), 0.008f * h, StrokeCap.Round)
    for (sign in listOf(-1f, 1f)) {
        for (k in 0..1) {
            drawLine(
                Color.White.copy(alpha = 0.85f),
                Offset(cx + sign * 0.08f * h, by - (0.56f - k * 0.03f) * h),
                Offset(cx + sign * 0.3f * h, by - (0.6f - k * 0.07f) * h),
                0.006f * h,
                StrokeCap.Round
            )
        }
    }
}

// Yarn in Good4's greens: lime body, olive strands, pistachio highlights.
private val YarnBase = Color(0xFFA7D80A)
private val YarnShade = Color(0xFF4B6400)
private val YarnLight = Color(0xFFE6F4C2)

/** The virtual yarn ball. [spin] is in degrees and turns the strands. */
fun DrawScope.drawYarnBall(center: Offset, radius: Float, spin: Float = 0f) {
    drawCircle(YarnBase, radius, center)
    rotate(spin, center) {
        val strand = Stroke(width = radius * 0.09f, cap = StrokeCap.Round)
        for (i in 0..3) {
            val inset = radius * (0.18f + i * 0.17f)
            drawArc(
                color = if (i % 2 == 0) YarnShade else YarnLight,
                startAngle = 200f + i * 12f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(center.x - radius + inset * 0.3f, center.y - radius + inset),
                size = Size((radius - inset * 0.3f) * 2f, (radius - inset) * 2f + 0.01f),
                style = strand
            )
        }
        drawArc(
            color = YarnShade,
            startAngle = -60f,
            sweepAngle = 150f,
            useCenter = false,
            topLeft = Offset(center.x - radius * 0.7f, center.y - radius * 0.95f),
            size = Size(radius * 1.4f, radius * 1.9f),
            style = strand
        )
        // Loose end.
        val end = Path().apply {
            moveTo(center.x + radius * 0.7f, center.y + radius * 0.7f)
            quadraticTo(
                center.x + radius * 1.25f, center.y + radius * 0.9f,
                center.x + radius * 1.1f, center.y + radius * 1.35f
            )
        }
        drawPath(end, YarnShade, style = Stroke(width = radius * 0.08f, cap = StrokeCap.Round))
    }
    drawCircle(Color.White.copy(alpha = 0.22f), radius * 0.28f, Offset(center.x - radius * 0.38f, center.y - radius * 0.4f))
    drawCircle(YarnShade, radius, center, style = Stroke(width = radius * 0.06f))
}
