package com.cycoel.gymtracker.core.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.cycoel.gymtracker.domain.model.AppTheme

// ─────────────────────────────────────────────────────────────────────────────
// Material 3 Color Schemes — mapped from docs/design/TOKENS.md
// ─────────────────────────────────────────────────────────────────────────────

private val LightColorScheme = lightColorScheme(
    primary              = LightPrimary,
    onPrimary            = LightOnPrimary,
    primaryContainer     = LightPrimaryContainer,
    onPrimaryContainer   = LightOnPrimaryContainer,

    secondary            = LightPrimary,
    onSecondary          = LightOnPrimary,
    secondaryContainer   = LightPrimaryContainer,
    onSecondaryContainer = LightOnPrimaryContainer,

    background           = LightBackground,
    onBackground         = LightText,

    surface              = LightSurface,
    onSurface            = LightText,
    surfaceVariant       = LightSurfaceAlt,
    onSurfaceVariant     = LightTextMuted,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow  = LightBackground,
    surfaceContainer     = LightSurface,
    surfaceContainerHigh = LightSurfaceAlt,
    surfaceContainerHighest = LightSurfaceAlt,

    outline              = LightBorder,
    outlineVariant       = LightBorder,

    error                = LightError,
    onError              = LightOnError,
    errorContainer       = LightErrorContainer,
    onErrorContainer     = LightOnErrorContainer,
)

private val DarkColorScheme = darkColorScheme(
    primary              = DarkPrimary,
    onPrimary            = DarkOnPrimary,
    primaryContainer     = DarkPrimaryContainer,
    onPrimaryContainer   = DarkOnPrimaryContainer,

    secondary            = DarkPrimary,
    onSecondary          = DarkOnPrimary,
    secondaryContainer   = DarkPrimaryContainer,
    onSecondaryContainer = DarkOnPrimaryContainer,

    background           = DarkBackground,
    onBackground         = DarkText,

    surface              = DarkSurface,
    onSurface            = DarkText,
    surfaceVariant       = DarkSurfaceAlt,
    onSurfaceVariant     = DarkTextMuted,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow  = DarkSurface,
    surfaceContainer     = DarkSurface,
    surfaceContainerHigh = DarkSurfaceAlt,
    surfaceContainerHighest = DarkSurfaceAlt,

    outline              = DarkBorder,
    outlineVariant       = DarkBorder,

    error                = DarkError,
    onError              = DarkOnError,
    errorContainer       = DarkErrorContainer,
    onErrorContainer     = DarkOnErrorContainer,
)

// ─────────────────────────────────────────────────────────────────────────────
// Extended semantic colors from docs/design/TOKENS.md not in default M3 scheme
// ─────────────────────────────────────────────────────────────────────────────
@Immutable
data class GymTrackerExtendedColors(
    val success: Color,
    val successContainer: Color,
    val prGold: Color,
    val prContainer: Color,
    val surfaceAlt: Color,
    val heroEnd: Color,
)

private val LightExtendedColors = GymTrackerExtendedColors(
    success          = LightSuccess,
    successContainer = LightSuccessContainer,
    prGold           = LightPrGold,
    prContainer      = LightPrContainer,
    surfaceAlt       = LightSurfaceAlt,
    heroEnd          = LightHeroEnd,
)

private val DarkExtendedColors = GymTrackerExtendedColors(
    success          = DarkSuccess,
    successContainer = DarkSuccessContainer,
    prGold           = DarkPrGold,
    prContainer      = DarkPrContainer,
    surfaceAlt       = DarkSurfaceAlt,
    heroEnd          = DarkHeroEnd,
)

val LocalGymTrackerColors = staticCompositionLocalOf { LightExtendedColors }

// ─────────────────────────────────────────────────────────────────────────────
// Shapes — sourced from docs/design/TOKENS.md
// Chip radius: 8dp (small) | Card radius: 16dp (medium) | Button radius: 24dp (large)
// ─────────────────────────────────────────────────────────────────────────────
val GymTrackerShapes = Shapes(
    small  = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large  = RoundedCornerShape(24.dp),
)

// ─────────────────────────────────────────────────────────────────────────────
// GymTrackerTheme
//
// Usage:
//   GymTrackerTheme(appTheme = AppTheme.SYSTEM) { /* content */ }
//
// appTheme is sourced from DataStore preferences (Milestone 7).
// Until DataStore is wired, it defaults to SYSTEM.
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun GymTrackerTheme(
    appTheme: AppTheme = AppTheme.SYSTEM,
    content: @Composable () -> Unit,
) {
    val useDark = when (appTheme) {
        AppTheme.LIGHT  -> false
        AppTheme.DARK   -> true
        AppTheme.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (useDark) DarkColorScheme else LightColorScheme
    val extendedColors = if (useDark) DarkExtendedColors else LightExtendedColors

    // Edge-to-edge: sync status/nav bar icon tint with in-app Light/Dark override.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity ?: return@SideEffect
            val window = activity.window
            val windowInsetsController = WindowCompat.getInsetsController(window, view)
            windowInsetsController.isAppearanceLightStatusBars = !useDark
            windowInsetsController.isAppearanceLightNavigationBars = !useDark
        }
    }

    CompositionLocalProvider(LocalGymTrackerColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography  = GymTrackerTypography,
            shapes      = GymTrackerShapes,
            content     = content,
        )
    }
}
