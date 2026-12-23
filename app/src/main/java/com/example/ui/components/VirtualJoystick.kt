package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.service.MockSessionController
import com.example.ui.theme.HairlineBorderBright
import com.example.ui.theme.MonoTelemetrySmall
import com.example.ui.theme.RadarEmerald
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SurfaceDarkTranslucent
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.GeoMath
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun VirtualJoystick(
    onVectorChanged: (headingDeg: Float, intensity: Float) -> Unit,
    onToggleCruise: () -> Unit,
    modifier: Modifier = Modifier
) {
    val liveSession by MockSessionController.sessionState.collectAsStateWithLifecycle()
    val headingDeg = liveSession.joystickHeadingDeg
    val intensity = liveSession.joystickIntensity
    val cruiseLocked = liveSession.cruiseLocked

    var localKnobOffset by remember { mutableStateOf(Offset.Zero) }
    var isDragging by remember { mutableStateOf(false) }
    var isCollapsed by remember { mutableStateOf(false) }

    val haptics = LocalHapticFeedback.current
    val cdJoystick = stringResource(R.string.cd_joystick)
    val latestHeadingDeg by rememberUpdatedState(headingDeg)
    val latestOnVectorChanged by rememberUpdatedState(onVectorChanged)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Heading + Cruise lock + Collapse pill row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggleCruise()
                },
                shape = RoundedCornerShape(50),
                color = if (cruiseLocked) RadarEmerald.copy(alpha = 0.2f) else SurfaceDarkTranslucent,
                modifier = Modifier
                    .border(
                        width = 1.dp,
                        color = if (cruiseLocked) RadarEmerald else HairlineBorderBright,
                        shape = RoundedCornerShape(50)
                    )
                    .testTag("joystick_cruise_toggle")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (cruiseLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                        contentDescription = stringResource(
                            if (cruiseLocked) R.string.cruise_locked else R.string.cruise_unlocked
                        ),
                        tint = if (cruiseLocked) RadarEmerald else TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (intensity > 0.05f || cruiseLocked) {
                            "${GeoMath.bearingToCompass(headingDeg)} ${headingDeg.toInt()}°"
                        } else {
                            stringResource(R.string.cruise_label)
                        },
                        style = MonoTelemetrySmall,
                        color = if (cruiseLocked) RadarEmerald else TextPrimary
                    )
                }
            }

            Surface(
                onClick = { isCollapsed = !isCollapsed },
                shape = CircleShape,
                color = SurfaceDarkTranslucent,
                modifier = Modifier
                    .size(36.dp)
                    .border(1.dp, HairlineBorderBright, CircleShape)
                    .testTag("joystick_collapse_toggle")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isCollapsed) Icons.Default.Gamepad else Icons.Default.UnfoldLess,
                        contentDescription = stringResource(
                            if (isCollapsed) R.string.action_show_joystick else R.string.action_hide_joystick
                        ),
                        tint = if (isCollapsed) SignalCyan else TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Tactile radar thumbstick
        AnimatedVisibility(
            visible = !isCollapsed,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .size(144.dp)
                    .background(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                SurfaceElevated.copy(alpha = 0.90f),
                                SurfaceDarkTranslucent
                            )
                        ),
                        shape = CircleShape
                    )
                    .border(
                        width = 1.5.dp,
                        color = when {
                            isDragging || intensity > 0.08f -> RadarEmerald.copy(alpha = 0.7f)
                            else -> HairlineBorderBright
                        },
                        shape = CircleShape
                    )
                    .semantics { contentDescription = cdJoystick }
                    .testTag("virtual_joystick")
                    .pointerInput(cruiseLocked) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val maxRadius = size.width * 0.34f
                        var lastHeading = latestHeadingDeg
                        detectDragGestures(
                            onDragStart = { start ->
                                isDragging = true
                                val dx = start.x - center.x
                                val dy = start.y - center.y
                                val dist = hypot(dx, dy)
                                val clampedDist = dist.coerceAtMost(maxRadius)
                                val angleRad = atan2(dy.toDouble(), dx.toDouble())
                                localKnobOffset = Offset(
                                    (cos(angleRad) * clampedDist).toFloat(),
                                    (sin(angleRad) * clampedDist).toFloat()
                                )
                                val heading = ((Math.toDegrees(atan2(dx.toDouble(), (-dy).toDouble())) + 360.0) % 360.0).toFloat()
                                lastHeading = heading
                                latestOnVectorChanged(heading, (clampedDist / maxRadius).coerceIn(0f, 1f))
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val dx = change.position.x - center.x
                                val dy = change.position.y - center.y
                                val dist = hypot(dx, dy)
                                val clampedDist = dist.coerceAtMost(maxRadius)
                                val angleRad = atan2(dy.toDouble(), dx.toDouble())
                                localKnobOffset = Offset(
                                    (cos(angleRad) * clampedDist).toFloat(),
                                    (sin(angleRad) * clampedDist).toFloat()
                                )
                                // Bearing: 0 deg = North (-Y), 90 deg = East (+X)
                                val heading = ((Math.toDegrees(atan2(dx.toDouble(), (-dy).toDouble())) + 360.0) % 360.0).toFloat()
                                lastHeading = heading
                                latestOnVectorChanged(heading, (clampedDist / maxRadius).coerceIn(0f, 1f))
                            },
                            onDragEnd = {
                                isDragging = false
                                if (!cruiseLocked) {
                                    localKnobOffset = Offset.Zero
                                    latestOnVectorChanged(lastHeading, 0f)
                                }
                            },
                            onDragCancel = {
                                isDragging = false
                                if (!cruiseLocked) {
                                    localKnobOffset = Offset.Zero
                                    latestOnVectorChanged(lastHeading, 0f)
                                }
                            }
                        )
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxRadius = size.width * 0.34f
                    val effectiveOffset = if (isDragging) {
                        localKnobOffset
                    } else if (cruiseLocked && intensity > 0.05f) {
                        val rad = Math.toRadians(headingDeg.toDouble())
                        Offset(
                            (sin(rad) * maxRadius * intensity).toFloat(),
                            (-cos(rad) * maxRadius * intensity).toFloat()
                        )
                    } else {
                        Offset.Zero
                    }

                    // Crosshair grid lines
                    val gridColor = Color.White.copy(alpha = 0.14f)
                    drawLine(gridColor, Offset(center.x, 18.dp.toPx()), Offset(center.x, size.height - 18.dp.toPx()), 1.5f)
                    drawLine(gridColor, Offset(18.dp.toPx(), center.y), Offset(size.width - 18.dp.toPx(), center.y), 1.5f)

                    // Inner ring
                    drawCircle(
                        color = Color.White.copy(alpha = 0.10f),
                        radius = maxRadius * 0.6f,
                        center = center,
                        style = Stroke(width = 1.5f)
                    )

                    // Vector tether line
                    if (effectiveOffset.getDistance() > 4f) {
                        drawLine(
                            color = RadarEmerald.copy(alpha = 0.7f),
                            start = center,
                            end = center + effectiveOffset,
                            strokeWidth = 5f
                        )
                    }

                    // Floating knob
                    val knobCenter = center + effectiveOffset
                    val active = isDragging || (cruiseLocked && intensity > 0.05f)
                    drawCircle(
                        color = (if (active) RadarEmerald else SignalCyan).copy(alpha = 0.25f),
                        radius = 28.dp.toPx(),
                        center = knobCenter
                    )
                    drawCircle(
                        color = if (active) RadarEmerald else SignalCyan,
                        radius = 20.dp.toPx(),
                        center = knobCenter
                    )
                    drawCircle(
                        color = Color(0xFF06151C),
                        radius = 8.dp.toPx(),
                        center = knobCenter
                    )
                }

                // Cardinal direction labels
                Text("N", style = MaterialTheme.typography.labelSmall, color = SignalCyan, modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp))
                Text("S", style = MaterialTheme.typography.labelSmall, color = TextSecondary, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp))
                Text("W", style = MaterialTheme.typography.labelSmall, color = TextSecondary, modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp))
                Text("E", style = MaterialTheme.typography.labelSmall, color = TextSecondary, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp))
            }
        }
    }
}
