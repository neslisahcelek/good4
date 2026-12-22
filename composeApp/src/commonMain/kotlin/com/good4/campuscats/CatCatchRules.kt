package com.good4.campuscats

import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.tan

/**
 * A real campus cat as everyone sees it: one shared record per animal, named by whoever found it
 * first. [coat] is how the app draws it when there is no photo (sample data).
 */
data class CampusCat(
    val id: String,
    val name: String,
    val zone: String,
    /** Null when the finder did not say. */
    val coatType: CoatType?,
    val metCount: Int,
    val firstFinder: String,
    val coat: CatCoat,
    val latitude: Double? = null,
    val longitude: Double? = null,
    /** This phone's player found and named it. */
    val discoveredByMe: Boolean = false,
    /** True once enough players have met the cat for it to be confirmed in the atlas. */
    val confirmed: Boolean = true,
    /** How many times this player has caught it; 0 means not met yet. */
    val mySightings: Int = 0,
    /** Local album id before the server assigned a shared id, so an open profile stays attached. */
    val localId: String? = null,
    /** The shared cover photo (small), from whoever met the cat first; shown when this phone has none. */
    val coverThumbUrl: String? = null
)

/** Fur types the album is sorted by; picked by the finder, later suggested from the photo. */
enum class CoatType { TABBY, GINGER, BLACK, WHITE, GRAY, TUXEDO, CALICO }

/**
 * Where the camera sees the cat. Centre and size are fractions of the on-screen camera view (0..1),
 * used for drawing. Distance comes from the camera's depth map when the phone has one
 * ([depthMeters]); otherwise it is estimated from the cat's width in the image
 * ([imageWidthFraction], [fovDeg]). [looksLikeScreen] means the area around the cat looks like a
 * screen, phone or printed photo, so it is a picture of a cat and must not be caught.
 */
data class CatDetection(
    val centerX: Float,
    val centerY: Float,
    val widthFraction: Float,
    val heightFraction: Float,
    val imageWidthFraction: Float = widthFraction,
    val fovDeg: Float = CatDistance.PORTRAIT_HFOV_DEG,
    val depthMeters: Float? = null,
    val screenScore: Float? = 0f,
    val looksLikeScreen: Boolean = false
) {
    val meters: Float get() = depthMeters ?: CatDistance.estimateMeters(imageWidthFraction, fovDeg)
    val measured: Boolean get() = depthMeters != null
    /** False until the picture check has run; the yarn stays locked until then. */
    val screenChecked: Boolean get() = screenScore != null
}

/**
 * Turns the size of the cat in the frame into an approximate distance. The detector's box around an
 * adult cat is about 35 cm wide on average (narrower facing you, wider side-on), and a phone's main
 * camera in 16:9 portrait sees about 42° across, so the image is ~0.77 m wide at 1 m. Good enough to
 * say "come closer"; not a measuring tape.
 */
object CatDistance {
    const val CAT_WIDTH_M = 0.35f
    const val PORTRAIT_HFOV_DEG = 42f
    /** The ball is thrown from about a metre away; a little slack keeps it from flickering. */
    const val CATCH_RANGE_M = 1.2f
    /** Closer than this the cat would be crowded; the player is asked to step back. */
    const val TOO_CLOSE_M = 0.35f

    private fun frameWidthPerMetre(fovDeg: Float): Float {
        val safeFov = if (fovDeg.isFinite()) fovDeg.coerceIn(10f, 150f) else PORTRAIT_HFOV_DEG
        return (2 * tan(safeFov / 2 * PI / 180)).toFloat().coerceAtLeast(0.01f)
    }

    fun estimateMeters(widthFraction: Float, fovDeg: Float = PORTRAIT_HFOV_DEG): Float =
        CAT_WIDTH_M / ((if (widthFraction.isFinite()) widthFraction else 0.01f).coerceAtLeast(0.01f) * frameWidthPerMetre(fovDeg))

    fun widthFractionAt(meters: Float, fovDeg: Float = PORTRAIT_HFOV_DEG): Float =
        CAT_WIDTH_M / ((if (meters.isFinite()) meters else 1f).coerceAtLeast(0.1f) * frameWidthPerMetre(fovDeg))

    fun isInRange(meters: Float) = meters.isFinite() && meters <= CATCH_RANGE_M

    /** "2,4" style text for the Turkish UI. */
    fun format(meters: Float): String {
        if (!meters.isFinite()) return "—"
        val tenths = (meters * 10).roundToInt().coerceAtLeast(1)
        return "${tenths / 10},${tenths % 10}"
    }
}

enum class ThrowQuality { PERFECT, GREAT, NICE }

object CatCatchRules {
    // Campus test: real cats move and players lost too many good throws, so a hit nearly always catches.
    fun catchChance(quality: ThrowQuality): Float = when (quality) {
        ThrowQuality.PERFECT -> 0.98f
        ThrowQuality.GREAT -> 0.9f
        ThrowQuality.NICE -> 0.75f
    }

    /** [roll] is 0..1; the catch succeeds when it falls under the quality's chance. */
    fun isCaught(quality: ThrowQuality, roll: Float) = roll < catchChance(quality)
}
