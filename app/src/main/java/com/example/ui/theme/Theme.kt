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

private val ColorShiftHigh = androidx.compose.ui.graphics.Color(0xFF2B3848)

private val PinShiftDarkColorScheme = darkColorScheme(
    primary = SignalCyan,
    onPrimary = TextOnAccent,
    primaryContainer = SignalCyanContainer,
    onPrimaryContainer = SignalCyan,
    secondary = RadarEmerald,
    onSecondary = TextOnAccent,
    secondaryContainer = RadarEmeraldContainer,
    onSecondaryContainer = RadarEmerald,
    tertiary = CautionAmber,
    onTertiary = TextOnAccent,
    tertiaryContainer = CautionAmberContainer,
    onTertiaryContainer = CautionAmber,
    background = VoidBlack,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = VoidBlack,
    surfaceContainerLow = SurfaceDark,
    surfaceContainer = SurfaceElevated,
    surfaceContainerHigh = SurfaceHigh,
    surfaceContainerHighest = ColorShiftHigh,
    outline = HairlineBorder,
    outlineVariant = HairlineBorderBright,
    error = AlertCoral,
    onError = TextOnAccent,
    errorContainer = AlertCoralContainer,
    onErrorContainer = AlertCoral
)

val PinShiftShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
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
