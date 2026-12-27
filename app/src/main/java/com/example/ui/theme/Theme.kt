package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val PinShiftDarkColorScheme = darkColorScheme(
    primary = AccentBlue,
    onPrimary = TextOnAccent,
    primaryContainer = AccentBlueContainer,
    onPrimaryContainer = AccentBlue,
    secondary = LiveEmerald,
    onSecondary = OnLiveEmerald,
    secondaryContainer = LiveEmeraldContainer,
    onSecondaryContainer = LiveEmerald,
    tertiary = PausedAmber,
    onTertiary = CarbonCanvas,
    tertiaryContainer = PausedAmberContainer,
    onTertiaryContainer = PausedAmber,
    background = CarbonCanvas,
    onBackground = TextPrimary,
    surface = CarbonSurface,
    onSurface = TextPrimary,
    surfaceVariant = CarbonElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = CarbonCanvas,
    surfaceContainerLow = CarbonSurface,
    surfaceContainer = CarbonElevated,
    surfaceContainerHigh = CarbonHigh,
    surfaceContainerHighest = CarbonHigh,
    outline = HairlineBorder,
    outlineVariant = SpecularRim,
    error = StopRed,
    onError = TextOnAccent,
    errorContainer = StopRedContainer,
    onErrorContainer = StopRed
)

val PinShiftShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun PinShiftTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = false
            insetsController.isAppearanceLightNavigationBars = false
        }
    }

    MaterialTheme(
        colorScheme = PinShiftDarkColorScheme,
        typography = AppTypography,
        shapes = PinShiftShapes,
        content = content
    )
}
