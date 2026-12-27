package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.GlassBackdrop
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.SpecularRim
import com.example.ui.theme.TelemetrySmall
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.GeoMath
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private fun nearestCardinalBucket(headingDeg: Float, thresholdDeg: Float = 8f): Int? {
    val norm = ((headingDeg % 360f) + 360f) % 360f
    return when {
        norm <= thresholdDeg || norm >= 360f - thresholdDeg -> 0
        abs(norm - 90f) <= thresholdDeg -> 90
        abs(norm - 180f) <= thresholdDeg -> 180
        abs(norm - 270f) <= thresholdDeg -> 270
        else -> null
    }
}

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

    var rawKnobOffset by remember { mutableStateOf(Offset.Zero) }
    var isDragging by remember { mutableStateOf(false) }
    var isCollapsed by remember { mutableStateOf(false) }

    val haptics = LocalHapticFeedback.current
    val cdJoystick = stringResource(R.string.cd_joystick)
    val latestHeadingDeg by rememberUpdatedState(headingDeg)
    val latestCruiseLocked by rememberUpdatedState(cruiseLocked)
    val latestOnVectorChanged by rememberUpdatedState(onVectorChanged)

    val animatedOffset by animateOffsetAsState(
        targetValue = when {
            isDragging -> rawKnobOffset
            cruiseLocked && intensity > 0.05f -> rawKnobOffset
            else -> Offset.Zero
        },
        animationSpec = if (isDragging) PinShiftMotion.follow() else PinShiftMotion.settle(),
        label = "joystick_knob_offset"
    )

    val thumbColor by animateColorAsState(
        targetValue = when {
            cruiseLocked -> LiveEmerald
            isDragging -> AccentBlue
            else -> CarbonElevated
        },
        animationSpec = PinShiftMotion.soft(),
        label = "joystick_thumb_color"
    )

    val padRimColor by animateColorAsState(
        targetValue = when {
            cruiseLocked -> LiveEmerald.copy(alpha = 0.55f)
            isDragging -> AccentBlue.copy(alpha = 0.55f)
            else -> SpecularRim
        },
        animationSpec = PinShiftMotion.soft(),
        label = "joystick_rim_color"
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Heading + Cruise lock + Collapse frosted controls
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GlassHudSurface(
                cornerRadius = 24.dp,
                accentBorderColor = if (cruiseLocked) LiveEmerald else null,
                modifier = Modifier
                    .height(48.dp)
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onToggleCruise()
                    }
                    .testTag("joystick_cruise_toggle")
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (cruiseLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                        contentDescription = stringResource(
                            if (cruiseLocked) R.string.cruise_locked else R.string.cruise_unlocked
                        ),
                        tint = if (cruiseLocked) LiveEmerald else TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (intensity > 0.05f || cruiseLocked) {
                            "${GeoMath.bearingToCompass(headingDeg)} ${headingDeg.toInt()}°"
                        } else {
                            stringResource(R.string.cruise_label)
                        },
                        style = TelemetrySmall,
                        color = if (cruiseLocked) LiveEmerald else TextPrimary
                    )
                }
            }

            GlassHudSurface(
                cornerRadius = 24.dp,
                modifier = Modifier
                    .size(48.dp)
                    .clickable { isCollapsed = !isCollapsed }
                    .testTag("joystick_collapse_toggle")
            ) {
                Icon(
                    imageVector = if (isCollapsed) Icons.Default.Gamepad else Icons.Default.UnfoldLess,
                    contentDescription = stringResource(
                        if (isCollapsed) R.string.action_show_joystick else R.string.action_hide_joystick
                    ),
                    tint = if (isCollapsed) AccentBlue else TextSecondary,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(20.dp)
                )
            }
        }

        // 140dp frosted glass thumbpad with 38dp crisp thumb cap
        AnimatedVisibility(
            visible = !isCollapsed,
            enter = fadeIn(PinShiftMotion.soft()),
            exit = fadeOut(PinShiftMotion.soft())
        ) {
            Box(
                modifier = Modifier
                    .size(140.dp)
                    .clip(CircleShape)
                    .background(GlassBackdrop)
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(padRimColor, HairlineBorder)
                        ),
                        shape = CircleShape
                    )
                    .semantics { contentDescription = cdJoystick }
                    .testTag("virtual_joystick")
                    .pointerInput(Unit) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val maxRadius = size.width * 0.34f
                        var lastHeading = latestHeadingDeg
                        var lastCardinal: Int? = null

                        fun applyPosition(pos: Offset) {
                            val dx = pos.x - center.x
                            val dy = pos.y - center.y
                            val dist = hypot(dx, dy)
                            val clampedDist = dist.coerceAtMost(maxRadius)
                            val angleRad = atan2(dy.toDouble(), dx.toDouble())
                            rawKnobOffset = Offset(
                                (cos(angleRad) * clampedDist).toFloat(),
                                (sin(angleRad) * clampedDist).toFloat()
                            )
                            val heading = ((Math.toDegrees(atan2(dx.toDouble(), (-dy).toDouble())) + 360.0) % 360.0).toFloat()
                            val newIntensity = (clampedDist / maxRadius).coerceIn(0f, 1f)
                            if (newIntensity > 0.15f) {
                                val cardinal = nearestCardinalBucket(heading)
                                if (cardinal != null && cardinal != lastCardinal) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                lastCardinal = cardinal
                            } else {
                                lastCardinal = null
                            }
                            lastHeading = heading
                            latestOnVectorChanged(heading, newIntensity)
                        }

                        detectDragGestures(
                            onDragStart = { start ->
                                isDragging = true
                                applyPosition(start)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                applyPosition(change.position)
                            },
                            onDragEnd = {
                                isDragging = false
                                lastCardinal = null
                                if (!latestCruiseLocked) {
                                    rawKnobOffset = Offset.Zero
                                    latestOnVectorChanged(lastHeading, 0f)
                                }
                            },
                            onDragCancel = {
                                isDragging = false
                                lastCardinal = null
                                if (!latestCruiseLocked) {
                                    rawKnobOffset = Offset.Zero
                                    latestOnVectorChanged(lastHeading, 0f)
                                }
                            }
                        )
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxRadius = size.width * 0.34f
                    val displayOffset = if (!isDragging && cruiseLocked && intensity > 0.05f) {
                        val rad = Math.toRadians(headingDeg.toDouble())
                        Offset(
                            (sin(rad) * maxRadius * intensity).toFloat(),
                            (-cos(rad) * maxRadius * intensity).toFloat()
                        )
                    } else {
                        animatedOffset
                    }

                    // Subtle cardinal tick marks (0°, 90°, 180°, 270°)
                    val tickOuter = (size.width / 2f) - 6.dp.toPx()
                    val tickInner = tickOuter - 5.dp.toPx()
                    val tickColor = Color.White.copy(alpha = 0.22f)
                    drawLine(tickColor, Offset(center.x, center.y - tickOuter), Offset(center.x, center.y - tickInner), 1.5f)
                    drawLine(tickColor, Offset(center.x, center.y + tickInner), Offset(center.x, center.y + tickOuter), 1.5f)
                    drawLine(tickColor, Offset(center.x - tickOuter, center.y), Offset(center.x - tickInner, center.y), 1.5f)
                    drawLine(tickColor, Offset(center.x + tickInner, center.y), Offset(center.x + tickOuter, center.y), 1.5f)

                    // Subtle travel ring
                    drawCircle(
                        color = HairlineBorder,
                        radius = maxRadius,
                        center = center,
                        style = Stroke(width = 1.dp.toPx())
                    )

                    // Hairline direction vector
                    if (displayOffset.getDistance() > 4f) {
                        drawLine(
                            color = (if (cruiseLocked) LiveEmerald else AccentBlue).copy(alpha = 0.65f),
                            start = center,
                            end = center + displayOffset,
                            strokeWidth = 2.dp.toPx()
                        )
                    }

                    // Crisp 38dp thumb cap
                    val knobCenter = center + displayOffset
                    val thumbRadius = 19.dp.toPx()
                    drawCircle(
                        color = thumbColor,
                        radius = thumbRadius,
                        center = knobCenter
                    )
                    drawCircle(
                        color = if (isDragging || cruiseLocked) {
                            Color.White.copy(alpha = 0.35f)
                        } else {
                            SpecularRim
                        },
                        radius = thumbRadius,
                        center = knobCenter,
                        style = Stroke(width = 1.dp.toPx())
                    )
                    drawCircle(
                        color = if (isDragging || cruiseLocked) Color.White else TextMuted,
                        radius = 4.dp.toPx(),
                        center = knobCenter
                    )
                }

                // Minimal cardinal labels (12sp minimum)
                Text(
                    "N",
                    style = TelemetrySmall,
                    color = if (cruiseLocked) LiveEmerald else TextPrimary,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp)
                )
            }
        }
    }
}
