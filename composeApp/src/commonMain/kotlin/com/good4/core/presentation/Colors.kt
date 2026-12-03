package com.good4.core.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class Good4Colors(
    val textPrimary: Color,
    val textSecondary: Color,
    val borderMuted: Color,
    val pistachioGreen: Color,
    val surfaceDefault: Color,
    val surfaceMuted: Color,
    val surfaceCanvasWarm: Color,
    val appBackground: Color
)

// The whole app shares the event pages' tokens (see GateColors below): a warm paper page with white
// cards in light, a near-black page with graphite cards in dark, hairline borders and no shadows.
internal val LightGood4Colors = Good4Colors(
    textPrimary = Color(0xFF1D1D1B),
    textSecondary = Color(0xFF6E6E6B),
    borderMuted = Color(0x4D9D9A90),
    pistachioGreen = Color(0xFFE6F4C2),
    surfaceDefault = Color(0xFFFFFFFF),
    surfaceMuted = Color(0xFFF1F0EC),
    surfaceCanvasWarm = Color(0xFFFAF9F5),
    appBackground = Color(0xFFFAF9F5)
)

internal val DarkGood4Colors = Good4Colors(
    textPrimary = Color(0xFFF7F6F2),
    textSecondary = Color(0xFFA09F9B),
    borderMuted = Color(0x66797976),
    pistachioGreen = Color(0xFF26371D),
    surfaceDefault = Color(0xFF1C1D1C),
    surfaceMuted = Color(0xFF262726),
    surfaceCanvasWarm = Color(0xFF0D0E0D),
    appBackground = Color(0xFF0D0E0D)
)

internal val LocalGood4Colors = staticCompositionLocalOf { LightGood4Colors }

val TextPrimary: Color @Composable get() = LocalGood4Colors.current.textPrimary
val TextSecondary: Color @Composable get() = LocalGood4Colors.current.textSecondary
val AccentYellow = Color(0xFFFFE600)
val BorderMuted: Color @Composable get() = LocalGood4Colors.current.borderMuted
val PistachioGreen: Color @Composable get() = LocalGood4Colors.current.pistachioGreen
val PrimaryGreen = Color(0xFF008556)
val PrimaryGreenDark = Color(0xFF5CD6A9)
val ErrorRed = Color(0xFFD6483B)
val SurfaceDefault: Color @Composable get() = LocalGood4Colors.current.surfaceDefault
val SurfaceMuted: Color @Composable get() = LocalGood4Colors.current.surfaceMuted
val SurfaceCanvasWarm: Color @Composable get() = LocalGood4Colors.current.surfaceCanvasWarm
val AppBackground: Color @Composable get() = LocalGood4Colors.current.appBackground
val SecondaryContainer = Color(0xFFD8E5B4)
val DeepGreen = Color(0xFFA7D80A)
val TertiaryOlive = Color(0xFF4B6400)

// Campus categories share these accents with cards, filters and offer states.
val ClosetOfferAccent = Color(0xFFE08A1E)
val ClosetClothingAccent = Color(0xFFE59AC0)
val ClosetAccessoriesAccent = Color(0xFFF2A66F)
val ClosetElectronicsAccent = Color(0xFF4B9FD1)
val ClosetSportsAccent = Color(0xFF75D9BE)
val ClosetBooksAccent = Color(0xFFA58DEB)
val ClosetDormAccent = Color(0xFF8CB7ED)
val ClosetHobbyAccent = Color(0xFF68CCDC)
val ClosetOtherAccent = Color(0xFFB8B08D)

// Community screens share accents across student and manager views.
val CommunityAccent = Color(0xFF75D9BE)
val DraftAccent = Color(0xFFE08A1E)
val CommunityAttendanceAccent = Color(0xFFA58DEB)

// Social activity posters keep these colours in both themes, like printed artwork.
val SocialSportPoster = Color(0xFF0B5A3A)
val SocialSportLine = Color(0xFFC8EE2E)
val SocialPoster = Color(0xFFF4EFE4)
val SocialPosterLine = Color(0xFF0B5A3A)

// Event check-in page: cover-led like an event poster, in a light and a dark variant.
@Immutable
data class GateColors(
    val isDark: Boolean,
    val background: Color,
    val glass: Color,
    val glassStrong: Color,
    val stroke: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val bar: Color,
    val toast: Color,
    val dock: Color,
    val backdropAlpha: Float,
)

private val LightGateColors = GateColors(
    isDark = false,
    background = Color(0xFFFAF9F5),
    glass = Color(0x0D1D1D1B),
    glassStrong = Color(0x171D1D1B),
    stroke = Color(0x1A1D1D1B),
    textPrimary = Color(0xFF1D1D1B),
    textSecondary = Color(0xFF6E6E6B),
    success = Color(0xFF008556),
    warning = Color(0xFFB86A00),
    error = Color(0xFFD6483B),
    bar = Color(0xFFFAF9F5),
    toast = Color(0xFFFFFFFF),
    dock = Color(0xFFFFFFFF),
    backdropAlpha = 0.45f,
)

private val DarkGateColors = GateColors(
    isDark = true,
    background = Color(0xFF0D0E0D),
    glass = Color(0x1AFFFFFF),
    glassStrong = Color(0x29FFFFFF),
    stroke = Color(0x24FFFFFF),
    textPrimary = Color(0xFFF7F6F2),
    textSecondary = Color(0x99F7F6F2),
    success = Color(0xFF3DDC97),
    warning = Color(0xFFFFB547),
    error = Color(0xFFFF6B5E),
    bar = Color(0xFF151615),
    toast = Color(0xFF232423),
    dock = Color(0xFF1C1D1C),
    backdropAlpha = 0.75f,
)

val GatePalette: GateColors
    @Composable get() = if (LocalGood4Colors.current === DarkGood4Colors) DarkGateColors else LightGateColors
// Live Quiz tokens
val QuizAnswerRed = Color(0xFFE2383F)
val QuizAnswerBlue = Color(0xFF1F6FE5)
val QuizAnswerYellow = Color(0xFFF5B800)
val QuizAnswerGreen = Color(0xFF26A142)

// Live quiz game stage: a fixed dark scene in both themes so the answer colours stay vivid.
val QuizStage = Color(0xFF0E2A1F)
val QuizStageRaised = Color(0xFF173B2D)
val QuizStageInk = Color(0xFF14201A)
val QuizStageAccent = DeepGreen
val QuizCorrectScene = Color(0xFF1E8C3A)
val QuizWrongScene = Color(0xFFC7343A)
val QuizGold = Color(0xFFFFC93C)
val QuizSilver = Color(0xFFCBD3DA)
val QuizBronze = Color(0xFFD9894B)


// Logo-less communities get a stable tone from this set (picked by community id), all from the palette above.
val CommunityAvatarPalette = listOf(
    CommunityAccent,
    ClosetElectronicsAccent,
    ClosetBooksAccent,
    ClosetOfferAccent,
    ClosetClothingAccent,
    DeepGreen,
    ClosetHobbyAccent,
    ClosetDormAccent
)
