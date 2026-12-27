package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.LoopMode
import com.example.data.model.RouteProfile
import com.example.data.model.SessionStatus
import com.example.data.model.SimulationMode
import com.example.service.MockSessionController
import com.example.ui.MainUiState
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.HairlineBorderBright
import com.example.ui.theme.MonoTelemetryMedium
import com.example.ui.theme.MonoTelemetrySmall
import com.example.ui.theme.RadarEmerald
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalCyanContainer
import com.example.ui.theme.SurfaceDarkTranslucent
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHigh
import com.example.ui.theme.TextOnAccent
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.GeoMath
import com.example.util.SimulationLimits

@Composable
fun MapControlDock(
    state: MainUiState,
    onSelectMode: (SimulationMode) -> Unit,
    onStartSimulation: () -> Unit,
    onPauseResume: () -> Unit,
    onStopSimulation: () -> Unit,
    onBookmarkClick: () -> Unit,
    onCopyCoords: () -> Unit,
    onShareCoords: () -> Unit,
    onJoystickSpeedChanged: (Float) -> Unit,
    onRouteSpeedChanged: (Float) -> Unit,
    onLoopModeChanged: (LoopMode) -> Unit,
    onRouteProfileChanged: (RouteProfile) -> Unit,
    onUndoWaypoint: () -> Unit,
    onClearWaypoints: () -> Unit,
    onSaveRouteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val liveSession by MockSessionController.sessionState.collectAsStateWithLifecycle()
    val isLive = liveSession.status == SessionStatus.ACTIVE ||
        liveSession.status == SessionStatus.PAUSED
    val isPaused = liveSession.status == SessionStatus.PAUSED

    // Collapse to a compact 64dp live pill when spoofing transitions active, while preserving user choice across tabs
    var isCollapsed by rememberSaveable { mutableStateOf(false) }
    var wasLive by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(isLive) {
        if (isLive && !wasLive) {
            isCollapsed = true
        } else if (!isLive) {
            isCollapsed = false
        }
        wasLive = isLive
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = SurfaceDarkTranslucent,
        border = BorderStroke(
            width = 1.dp,
            color = if (isLive && !isPaused) RadarEmerald.copy(alpha = 0.45f) else HairlineBorderBright
        ),
        shadowElevation = 10.dp
    ) {
        if (isLive && isCollapsed) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = liveSession.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = GeoMath.formatCoord(liveSession.currentLat, liveSession.currentLng, 5),
                        style = MonoTelemetrySmall,
                        color = if (isPaused) TextSecondary else RadarEmerald,
                        maxLines = 1
                    )
                }

                IconButton(
                    onClick = onPauseResume,
                    modifier = Modifier.testTag("pause_resume_button")
                ) {
                    Icon(
                        imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = stringResource(if (isPaused) R.string.action_resume else R.string.action_pause),
                        tint = if (isPaused) RadarEmerald else SignalCyan
                    )
                }

                Button(
                    onClick = onStopSimulation,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AlertCoral,
                        contentColor = TextOnAccent
                    ),
                    modifier = Modifier
                        .height(44.dp)
                        .testTag("stop_spoofing_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.action_stop),
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                IconButton(
                    onClick = { isCollapsed = false },
                    modifier = Modifier.testTag("expand_dock_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.ExpandLess,
                        contentDescription = stringResource(R.string.action_expand_controls),
                        tint = TextSecondary
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Segmented Mode Selector (+ collapse button while live)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .background(SurfaceElevated, RoundedCornerShape(14.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ModeSegmentTab(
                            label = stringResource(R.string.mode_static),
                            icon = Icons.Default.PushPin,
                            selected = state.selectedMode == SimulationMode.STATIC,
                            onClick = { onSelectMode(SimulationMode.STATIC) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mode_tab_static")
                        )
                        ModeSegmentTab(
                            label = stringResource(R.string.mode_joystick),
                            icon = Icons.Default.Gamepad,
                            selected = state.selectedMode == SimulationMode.JOYSTICK,
                            onClick = { onSelectMode(SimulationMode.JOYSTICK) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mode_tab_joystick")
                        )
                        ModeSegmentTab(
                            label = stringResource(R.string.mode_route),
                            icon = Icons.Default.AltRoute,
                            selected = state.selectedMode == SimulationMode.ROUTE,
                            onClick = { onSelectMode(SimulationMode.ROUTE) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mode_tab_route")
                        )
                    }

                    AnimatedVisibility(
                        visible = isLive,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        IconButton(
                            onClick = { isCollapsed = true },
                            modifier = Modifier.testTag("collapse_dock_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ExpandMore,
                                contentDescription = stringResource(R.string.action_collapse_controls),
                                tint = TextSecondary
                            )
                        }
                    }
                }

                // Mode-Specific Content
                AnimatedContent(
                    targetState = state.selectedMode,
                    transitionSpec = {
                        fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) togetherWith
                            fadeOut(spring(stiffness = Spring.StiffnessMediumLow))
                    },
                    label = "mode_dock_content"
                ) { mode ->
                    when (mode) {
                        SimulationMode.STATIC -> StaticDockContent(
                            label = if (isLive) liveSession.label else state.selectedLabel,
                            lat = if (isLive) liveSession.currentLat else state.selectedLat,
                            lng = if (isLive) liveSession.currentLng else state.selectedLng,
                            accuracyMeters = if (isLive) liveSession.accuracyMeters else state.settings.accuracyMeters,
                            driftEnabled = state.settings.enableDrift,
                            onBookmark = onBookmarkClick,
                            onCopy = onCopyCoords,
                            onShare = onShareCoords
                        )

                        SimulationMode.JOYSTICK -> JoystickDockContent(
                            speedKmh = state.joystickSpeedKmh,
                            activeHeading = liveSession.bearing,
                            activeSpeed = liveSession.speedKmh,
                            isLive = isLive,
                            onSpeedChanged = onJoystickSpeedChanged
                        )

                        SimulationMode.ROUTE -> RouteDockContent(
                            waypointCount = state.draftWaypoints.size,
                            distanceMeters = state.draftRouteDistanceMeters,
                            speedKmh = state.draftRouteSpeedKmh,
                            loopMode = state.draftLoopMode,
                            routeProfile = state.draftRouteProfile,
                            isRoutingPath = state.isRoutingPath,
                            routeIsFallback = state.routeIsFallback,
                            isLiveRoute = isLive && liveSession.mode == SimulationMode.ROUTE,
                            progress = liveSession.routeProgress,
                            coveredMeters = liveSession.routeDistanceCoveredMeters,
                            totalMeters = liveSession.routeTotalDistanceMeters,
                            onSpeedChanged = onRouteSpeedChanged,
                            onLoopModeChanged = onLoopModeChanged,
                            onRouteProfileChanged = onRouteProfileChanged,
                            onUndo = onUndoWaypoint,
                            onClear = onClearWaypoints,
                            onSave = onSaveRouteClick
                        )
                    }
                }

                // Primary Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isLive) {
                        OutlinedButton(
                            onClick = onPauseResume,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, HairlineBorderBright),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pause_resume_button")
                        ) {
                            Icon(
                                imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = null,
                                tint = if (isPaused) RadarEmerald else SignalCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(if (isPaused) R.string.action_resume else R.string.action_pause),
                                color = TextPrimary,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        Button(
                            onClick = onStopSimulation,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AlertCoral,
                                contentColor = TextOnAccent
                            ),
                            modifier = Modifier
                                .weight(1.2f)
                                .height(48.dp)
                                .testTag("stop_spoofing_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Stop,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_stop_spoofing),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    } else {
                        val ctaText = when (state.selectedMode) {
                            SimulationMode.STATIC -> stringResource(R.string.action_start_spoofing)
                            SimulationMode.JOYSTICK -> stringResource(R.string.action_start_joystick)
                            SimulationMode.ROUTE -> if (state.draftWaypoints.size >= 2) {
                                stringResource(R.string.action_start_route_count, state.draftWaypoints.size)
                            } else {
                                stringResource(R.string.action_tap_map_stops)
                            }
                        }
                        val routeNeedsStops = state.selectedMode == SimulationMode.ROUTE && state.draftWaypoints.size < 2

                        Button(
                            onClick = onStartSimulation,
                            enabled = !routeNeedsStops,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RadarEmerald,
                                contentColor = TextOnAccent,
                                disabledContainerColor = SurfaceHigh,
                                disabledContentColor = TextSecondary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("start_spoofing_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = ctaText,
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeSegmentTab(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (selected) SignalCyanContainer else Color.Transparent
    val fg = if (selected) SignalCyan else TextSecondary

    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StaticDockContent(
    label: String,
    lat: Double,
    lng: Double,
    accuracyMeters: Float,
    driftEnabled: Boolean,
    onBookmark: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = GeoMath.formatCoord(lat, lng, 5),
                style = MonoTelemetryMedium,
                color = SignalCyan
            )
            val accFormatted = GeoMath.formatDecimal(accuracyMeters.toDouble(), 1)
            Text(
                text = stringResource(
                    if (driftEnabled) R.string.dock_accuracy_drift else R.string.dock_accuracy_locked,
                    accFormatted
                ),
                style = MonoTelemetrySmall,
                color = TextSecondary
            )
        }

        IconButton(
            onClick = onBookmark,
            modifier = Modifier.testTag("bookmark_location_button")
        ) {
            Icon(
                imageVector = Icons.Default.BookmarkAdd,
                contentDescription = stringResource(R.string.cd_bookmark_location),
                tint = SignalCyan,
                modifier = Modifier.size(22.dp)
            )
        }
        IconButton(
            onClick = onCopy,
            modifier = Modifier.testTag("copy_coords_button")
        ) {
            Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = stringResource(R.string.action_copy_coords),
                tint = TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
        IconButton(
            onClick = onShare,
            modifier = Modifier.testTag("share_coords_button")
        ) {
            Icon(
                imageVector = Icons.Default.Share,
                contentDescription = stringResource(R.string.cd_share_location),
                tint = TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun JoystickDockContent(
    speedKmh: Float,
    activeHeading: Float,
    activeSpeed: Float,
    isLive: Boolean,
    onSpeedChanged: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isLive) {
                    stringResource(R.string.dock_live_speed, GeoMath.formatDecimal(activeSpeed.toDouble(), 1))
                } else {
                    stringResource(R.string.dock_target_speed, speedKmh.toInt())
                },
                style = MonoTelemetryMedium,
                color = SignalCyan
            )
            Text(
                text = stringResource(
                    R.string.dock_heading,
                    GeoMath.bearingToCompass(activeHeading),
                    activeHeading.toInt()
                ),
                style = MonoTelemetrySmall,
                color = TextSecondary
            )
        }

        val presets = listOf(
            stringResource(R.string.speed_preset_walk) to 5f,
            stringResource(R.string.speed_preset_jog) to 10f,
            stringResource(R.string.speed_preset_bike) to 18f,
            stringResource(R.string.speed_preset_drive) to 50f
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            presets.forEach { (label, valKmh) ->
                FilterChip(
                    selected = kotlin.math.abs(speedKmh - valKmh) < 1f,
                    onClick = { onSpeedChanged(valKmh) },
                    label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = SignalCyanContainer,
                        selectedLabelColor = SignalCyan
                    ),
                    modifier = Modifier.testTag("speed_preset_${valKmh.toInt()}")
                )
            }
        }

        Slider(
            value = speedKmh.coerceIn(
                SimulationLimits.MIN_SPEED_KMH,
                SimulationLimits.MAX_SPEED_KMH
            ),
            onValueChange = onSpeedChanged,
            valueRange = SimulationLimits.MIN_SPEED_KMH..SimulationLimits.MAX_SPEED_KMH,
            colors = SliderDefaults.colors(
                thumbColor = SignalCyan,
                activeTrackColor = SignalCyan,
                inactiveTrackColor = SurfaceHigh
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun RouteDockContent(
    waypointCount: Int,
    distanceMeters: Double,
    speedKmh: Float,
    loopMode: LoopMode,
    routeProfile: RouteProfile,
    isRoutingPath: Boolean,
    routeIsFallback: Boolean,
    isLiveRoute: Boolean,
    progress: Float,
    coveredMeters: Double,
    totalMeters: Double,
    onSpeedChanged: (Float) -> Unit,
    onLoopModeChanged: (LoopMode) -> Unit,
    onRouteProfileChanged: (RouteProfile) -> Unit,
    onUndo: () -> Unit,
    onClear: () -> Unit,
    onSave: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (waypointCount == 0) {
                        stringResource(R.string.dock_route_hint)
                    } else {
                        stringResource(
                            R.string.dock_route_summary,
                            waypointCount,
                            GeoMath.formatDistance(distanceMeters),
                            GeoMath.formatEta(distanceMeters, speedKmh)
                        )
                    },
                    style = MonoTelemetryMedium,
                    color = if (waypointCount >= 2) SignalCyan else TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.dock_route_speed, speedKmh.toInt()),
                        style = MonoTelemetrySmall,
                        color = TextSecondary
                    )
                    if (isRoutingPath) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 1.8.dp,
                            color = SignalCyan
                        )
                        Text(
                            text = stringResource(R.string.dock_route_snapping),
                            style = MonoTelemetrySmall,
                            color = SignalCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (routeIsFallback && waypointCount >= 2 && !isLiveRoute) {
                        Text(
                            text = stringResource(R.string.dock_route_fallback),
                            style = MonoTelemetrySmall,
                            color = CautionAmber,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (waypointCount >= 2 && routeProfile != RouteProfile.STRAIGHT && !isLiveRoute) {
                        Text(
                            text = stringResource(R.string.dock_route_roads_ready, routeProfile.label),
                            style = MonoTelemetrySmall,
                            color = RadarEmerald,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Row {
                IconButton(
                    onClick = onUndo,
                    enabled = waypointCount > 0,
                    modifier = Modifier.testTag("route_undo_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = stringResource(R.string.action_undo),
                        tint = if (waypointCount > 0) TextPrimary else TextSecondary.copy(alpha = 0.4f),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onClear,
                    enabled = waypointCount > 0,
                    modifier = Modifier.testTag("route_clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = stringResource(R.string.action_clear),
                        tint = if (waypointCount > 0) AlertCoral else TextSecondary.copy(alpha = 0.4f),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onSave,
                    enabled = waypointCount >= 2,
                    modifier = Modifier.testTag("route_save_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Save,
                        contentDescription = stringResource(R.string.action_save_route),
                        tint = if (waypointCount >= 2) RadarEmerald else TextSecondary.copy(alpha = 0.4f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        if (isLiveRoute && totalMeters > 0.0) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = RadarEmerald,
                    trackColor = SurfaceHigh
                )
                Text(
                    text = "${GeoMath.formatDistance(coveredMeters)} / ${GeoMath.formatDistance(totalMeters)}",
                    style = MonoTelemetrySmall,
                    color = RadarEmerald
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RouteProfile.entries.forEach { profile ->
                    FilterChip(
                        selected = routeProfile == profile,
                        onClick = { onRouteProfileChanged(profile) },
                        label = { Text(profile.label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RadarEmerald.copy(alpha = 0.18f),
                            selectedLabelColor = RadarEmerald
                        ),
                        modifier = Modifier.testTag("route_profile_${profile.name.lowercase()}")
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LoopMode.entries.forEach { mode ->
                    FilterChip(
                        selected = loopMode == mode,
                        onClick = { onLoopModeChanged(mode) },
                        label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SignalCyanContainer,
                            selectedLabelColor = SignalCyan
                        )
                    )
                }
            }
            Slider(
                value = speedKmh.coerceIn(
                    SimulationLimits.MIN_SPEED_KMH,
                    SimulationLimits.MAX_SPEED_KMH
                ),
                onValueChange = onSpeedChanged,
                valueRange = SimulationLimits.MIN_SPEED_KMH..SimulationLimits.MAX_SPEED_KMH,
                colors = SliderDefaults.colors(
                    thumbColor = SignalCyan,
                    activeTrackColor = SignalCyan,
                    inactiveTrackColor = SurfaceHigh
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
