package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.GlassBackdrop
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.SpecularRim

object PinShiftMotion {
    fun <T> follow() = spring<T>(stiffness = 900f, dampingRatio = Spring.DampingRatioNoBouncy)
    fun <T> settle() = spring<T>(stiffness = 280f, dampingRatio = 0.78f)
    fun <T> soft() = spring<T>(stiffness = 260f, dampingRatio = 0.85f)
}

/**
 * Translucent frosted surface reserved strictly for floating Map HUD overlays.
 */
@Composable
fun GlassHudSurface(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    backdropColor: Color = GlassBackdrop,
    accentBorderColor: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val shape: Shape = RoundedCornerShape(cornerRadius)
    val rimBrush = if (accentBorderColor != null) {
        Brush.verticalGradient(
            colors = listOf(
                accentBorderColor.copy(alpha = 0.55f),
                accentBorderColor.copy(alpha = 0.20f)
            )
        )
    } else {
        Brush.verticalGradient(colors = listOf(SpecularRim, HairlineBorder))
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(backdropColor)
            .border(width = 1.dp, brush = rimBrush, shape = shape),
        content = content
    )
}

/**
 * Flat inset grouped container for secondary screens (Saved, Routes, Settings).
 */
@Composable
fun CarbonGroupSurface(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        color = CarbonSurface,
        border = BorderStroke(0.5.dp, HairlineBorder)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            content = content
        )
    }
}
