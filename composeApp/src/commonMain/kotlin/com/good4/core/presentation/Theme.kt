package com.good4.core.presentation

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.material3.Typography
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp

// Ink is the action colour, as on the event pages: black pills in light, paper pills in dark.
// Green stays for success and brand moments through PrimaryGreen and the accents.
private val Good4LightColorScheme = lightColorScheme(
    primary = LightGood4Colors.textPrimary,
    onPrimary = LightGood4Colors.appBackground,
    primaryContainer = LightGood4Colors.pistachioGreen,
    onPrimaryContainer = LightGood4Colors.textPrimary,
    secondary = Color(0xFFE6F4C2),
    onSecondary = Color(0xFF1D1D1B),
    secondaryContainer = SecondaryContainer,
    onSecondaryContainer = LightGood4Colors.textPrimary,
    tertiary = AccentYellow,
    onTertiary = Color(0xFF1D1D1B),
    tertiaryContainer = Color(0xFFFFF4B0),
    onTertiaryContainer = Color(0xFF343000),
    background = LightGood4Colors.appBackground,
    onBackground = Color(0xFF1D1D1B),
    surface = Color.White,
    onSurface = Color(0xFF1D1D1B),
    surfaceContainerLowest = LightGood4Colors.appBackground,
    surfaceContainerLow = LightGood4Colors.surfaceDefault,
    surfaceContainer = LightGood4Colors.surfaceDefault,
    surfaceContainerHigh = LightGood4Colors.surfaceCanvasWarm,
    surfaceContainerHighest = LightGood4Colors.surfaceMuted,
    surfaceDim = LightGood4Colors.surfaceMuted,
    surfaceBright = LightGood4Colors.surfaceDefault,
    surfaceVariant = LightGood4Colors.surfaceMuted,
    onSurfaceVariant = LightGood4Colors.textSecondary,
    // Match the base surface so elevation cannot add a coloured tint.
    surfaceTint = LightGood4Colors.surfaceDefault,
    inverseSurface = DarkGood4Colors.surfaceDefault,
    inverseOnSurface = DarkGood4Colors.textPrimary,
    inversePrimary = PrimaryGreenDark,
    error = ErrorRed,
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD5),
    onErrorContainer = Color(0xFF410002),
    outline = Color(0xFF9D9A90),
    outlineVariant = LightGood4Colors.borderMuted,
    scrim = Color.Black
)

private val Good4DarkColorScheme = darkColorScheme(
    primary = DarkGood4Colors.textPrimary,
    onPrimary = DarkGood4Colors.appBackground,
    primaryContainer = Color(0xFF123D2E),
    onPrimaryContainer = Color(0xFFB7F1D7),
    secondary = Color(0xFFBFD79A),
    onSecondary = Color(0xFF18220F),
    secondaryContainer = DarkGood4Colors.pistachioGreen,
    onSecondaryContainer = Color(0xFFDCECC0),
    tertiary = Color(0xFFFFE85A),
    onTertiary = Color(0xFF262200),
    tertiaryContainer = Color(0xFF4B4600),
    onTertiaryContainer = Color(0xFFFFF4B0),
    background = DarkGood4Colors.appBackground,
    onBackground = DarkGood4Colors.textPrimary,
    surface = DarkGood4Colors.surfaceDefault,
    onSurface = DarkGood4Colors.textPrimary,
    surfaceContainerLowest = DarkGood4Colors.appBackground,
    surfaceContainerLow = Color(0xFF151615),
    surfaceContainer = DarkGood4Colors.surfaceDefault,
    surfaceContainerHigh = DarkGood4Colors.surfaceMuted,
    surfaceContainerHighest = Color(0xFF2E2F2E),
    surfaceDim = DarkGood4Colors.surfaceDefault,
    surfaceBright = Color(0xFF2E2F2E),
    surfaceVariant = DarkGood4Colors.surfaceMuted,
    onSurfaceVariant = DarkGood4Colors.textSecondary,
    surfaceTint = DarkGood4Colors.surfaceDefault,
    inverseSurface = LightGood4Colors.surfaceDefault,
    inverseOnSurface = LightGood4Colors.textPrimary,
    inversePrimary = PrimaryGreen,
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD5),
    outline = Color(0xFF7D7D79),
    outlineVariant = DarkGood4Colors.borderMuted,
    scrim = Color.Black
)

/**
 * Geist everywhere, as on the event pages. Sizes keep Material's scale so no screen changes layout;
 * large styles are tracked in slightly, as Geist is drawn for.
 */
@Composable
private fun good4Typography(): Typography {
    val family = com.good4.community.geistFamily()
    return remember(family) {
        val base = Typography()
        fun TextStyle.geist(tracking: Float? = null) =
            copy(fontFamily = family, letterSpacing = tracking?.sp ?: letterSpacing)
        Typography(
            displayLarge = base.displayLarge.geist(-1.2f),
            displayMedium = base.displayMedium.geist(-0.9f),
            displaySmall = base.displaySmall.geist(-0.7f),
            headlineLarge = base.headlineLarge.geist(-0.7f),
            headlineMedium = base.headlineMedium.geist(-0.5f),
            headlineSmall = base.headlineSmall.geist(-0.4f),
            titleLarge = base.titleLarge.geist(-0.35f),
            titleMedium = base.titleMedium.geist(-0.1f),
            titleSmall = base.titleSmall.geist(),
            bodyLarge = base.bodyLarge.geist(-0.1f),
            bodyMedium = base.bodyMedium.geist(0f),
            bodySmall = base.bodySmall.geist(),
            labelLarge = base.labelLarge.geist(0f),
            labelMedium = base.labelMedium.geist(),
            labelSmall = base.labelSmall.geist(),
        )
    }
}

@Immutable
data class ThemeController(
    val isDark: Boolean,
    val mode: ThemeMode,
    val setMode: (ThemeMode) -> Unit
)

val LocalThemeController = staticCompositionLocalOf {
    ThemeController(isDark = false, mode = ThemeMode.AUTO, setMode = {})
}

@Composable
fun Good4Theme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(
        LocalGood4Colors provides if (darkTheme) DarkGood4Colors else LightGood4Colors
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) Good4DarkColorScheme else Good4LightColorScheme,
            typography = good4Typography(),
            content = content
        )
    }
}
