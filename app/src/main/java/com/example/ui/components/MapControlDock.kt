package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.remember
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
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueContainer
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonHigh
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.OnLiveEmerald
import com.example.ui.theme.PausedAmber
import com.example.ui.theme.StopRed
import com.example.ui.theme.TelemetryMedium
import com.example.ui.theme.TelemetrySmall
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextOnAccent
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.GeoMath
import com.example.util.SimulationLimits
import kotlin.math.abs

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

    // Collapse to a 60dp glass bar when active so ≥80% of the map stays clear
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

    GlassHudSurface(
        cornerRadius = 26.dp,
        accentBorderColor = if (isLive && !isPaused) LiveEmerald else if (isPaused) PausedAmber else null,
        modifier = modifier.fillMaxWidth()
    ) {
        if (isLive && isCollapsed) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(if (isPaused) PausedAmber else LiveEmerald, RoundedCornerShape(50))
                )
                Column(modifier = Modifier.weight(1f).padding(start = 2.dp)) {
                    Text(
                        text = liveSession.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = GeoMath.formatCoord(liveSession.currentLat, liveSession.currentLng, 5),
                        style = TelemetrySmall,
                        color = if (isPaused) PausedAmber else LiveEmerald,
                        maxLines = 1
                    )
                }

                IconButton(
                    onClick = onPauseResume,
                    modifier = Modifier.size(48.dp).testTag("pause_resume_button")
                ) {
                    Icon(
                        imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = stringResource(if (isPaused) R.string.action_resume else R.string.action_pause),
                        tint = if (isPaused) LiveEmerald else TextPrimary
                    )
                }

                Button(
                    onClick = onStopSimulation,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StopRed,
                        contentColor = TextOnAccent
                    ),
                    modifier = Modifier
                        .height(48.dp)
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
                    modifier = Modifier.size(48.dp).testTag("expand_dock_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.ExpandLess,
                        contentDescription = stringResource(R.string.action_expand_controls),
                        tint = TextSecondary
                    )
                }
            }
        } else {
            // Concentric geometry: outer 26dp - 10dp padding = 16dp inner trays
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SpringSegmentedModeBar(
                        selectedMode = state.selectedMode,
                        onSelectMode = onSelectMode,
                        modifier = Modifier.weight(1f)
                    )

                    AnimatedVisibility(
                        visible = isLive,
                        enter = fadeIn(PinShiftMotion.soft()),
                        exit = fadeOut(PinShiftMotion.soft())
                    ) {
                        IconButton(
                            onClick = { isCollapsed = true },
                            modifier = Modifier.size(48.dp).testTag("collapse_dock_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ExpandMore,
                                contentDescription = stringResource(R.string.action_collapse_controls),
                                tint = TextSecondary
                            )
                        }
                    }
                }

                AnimatedContent(
                    targetState = state.selectedMode,
                    transitionSpec = {
                        fadeIn(PinShiftMotion.soft()) togetherWith fadeOut(PinShiftMotion.soft())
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

                // Primary Action Row (concentric 16dp corner radius inside 26dp dock with 10dp padding)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isLive) {
                        OutlinedButton(
                            onClick = onPauseResume,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, HairlineBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pause_resume_button")
                        ) {
                            Icon(
                                imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = null,
                                tint = if (isPaused) LiveEmerald else TextPrimary,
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
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StopRed,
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
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LiveEmerald,
                                contentColor = OnLiveEmerald,
                                disabledContainerColor = CarbonHigh,
                                disabledContentColor = TextSecondary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("start_spoofing_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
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
private fun SpringSegmentedModeBar(
    selectedMode: SimulationMode,
    onSelectMode: (SimulationMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val modes = listOf(
        Triple(SimulationMode.STATIC, R.string.mode_static, Icons.Default.PushPin),
        Triple(SimulationMode.JOYSTICK, R.string.mode_joystick, Icons.Default.Gamepad),
        Triple(SimulationMode.ROUTE, R.string.mode_route, Icons.Default.AltRoute)
    )
    val selectedIndex = modes.indexOfFirst { it.first == selectedMode }.coerceAtLeast(0)

    // 16dp outer bar - 4dp padding = 12dp inner pill
    BoxWithConstraints(
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(CarbonElevated)
            .padding(4.dp)
    ) {
        val segmentWidth = maxWidth / modes.size
        val pillOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            animationSpec = PinShiftMotion.soft(),
            label = "mode_pill_offset"
        )

        Box(
            modifier = Modifier
                .offset(x = pillOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(12.dp))
                .background(AccentBlueContainer)
        )

        Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            modes.forEach { (mode, labelRes, icon) ->
                val selected = mode == selectedMode
                val fg = if (selected) AccentBlue else TextSecondary
                val tag = when (mode) {
                    SimulationMode.STATIC -> "mode_tab_static"
                    SimulationMode.JOYSTICK -> "mode_tab_joystick"
                    SimulationMode.ROUTE -> "mode_tab_route"
                }
                ModeSegmentTab(
                    label = stringResource(labelRes),
                    icon = icon,
                    contentColor = fg,
                    onClick = { onSelectMode(mode) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag(tag)
                )
            }
        }
    }
}

@Composable
private fun ModeSegmentTab(
    label: String,
    icon: ImageVector,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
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
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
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
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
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
                style = TelemetryMedium,
                color = TextSecondary
            )
            val accFormatted = GeoMath.formatDecimal(accuracyMeters.toDouble(), 1)
            Text(
                text = stringResource(
                    if (driftEnabled) R.string.dock_accuracy_drift else R.string.dock_accuracy_locked,
                    accFormatted
                ),
                style = TelemetrySmall,
                color = TextMuted
            )
        }

        IconButton(
            onClick = onBookmark,
            modifier = Modifier.size(48.dp).testTag("bookmark_location_button")
        ) {
            Icon(
                imageVector = Icons.Default.BookmarkAdd,
                contentDescription = stringResource(R.string.cd_bookmark_location),
                tint = AccentBlue,
                modifier = Modifier.size(20.dp)
            )
        }
        IconButton(
            onClick = onCopy,
            modifier = Modifier.size(48.dp).testTag("copy_coords_button")
        ) {
            Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = stringResource(R.string.action_copy_coords),
                tint = TextSecondary,
                modifier = Modifier.size(19.dp)
            )
        }
        IconButton(
            onClick = onShare,
            modifier = Modifier.size(48.dp).testTag("share_coords_button")
        ) {
            Icon(
                imageVector = Icons.Default.Share,
                contentDescription = stringResource(R.string.cd_share_location),
                tint = TextSecondary,
                modifier = Modifier.size(19.dp)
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
    Column(
        modifier = Modifier.padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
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
                style = TelemetryMedium,
                color = TextPrimary
            )
            Text(
                text = stringResource(
                    R.string.dock_heading,
                    GeoMath.bearingToCompass(activeHeading),
                    activeHeading.toInt()
                ),
                style = TelemetrySmall,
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
                val selected = abs(speedKmh - valKmh) < 1f
                Surface(
                    onClick = { onSpeedChanged(valKmh) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) AccentBlueContainer else CarbonElevated,
                    border = BorderStroke(
                        width = 0.5.dp,
                        color = if (selected) AccentBlue.copy(alpha = 0.5f) else HairlineBorder
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("speed_preset_${valKmh.toInt()}")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = TelemetrySmall,
                            color = if (selected) AccentBlue else TextSecondary
                        )
                    }
                }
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
                thumbColor = AccentBlue,
                activeTrackColor = AccentBlue,
                inactiveTrackColor = CarbonHigh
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
    var profileMenuExpanded by remember { mutableStateOf(false) }
    var loopMenuExpanded by remember { mutableStateOf(false) }
    var showSpeedSlider by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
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
                    style = TelemetryMedium,
                    color = if (waypointCount >= 2) TextPrimary else TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isRoutingPath || (waypointCount >= 2 && !isLiveRoute)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isRoutingPath) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(12.dp),
                                strokeWidth = 1.5.dp,
                                color = AccentBlue
                            )
                            Text(
                                text = stringResource(R.string.dock_route_snapping),
                                style = TelemetrySmall,
                                color = AccentBlue,
                                maxLines = 1
                            )
                        } else if (routeIsFallback) {
                            Text(
                                text = stringResource(R.string.dock_route_fallback),
                                style = TelemetrySmall,
                                color = PausedAmber,
                                maxLines = 1
                            )
                        } else if (routeProfile != RouteProfile.STRAIGHT) {
                            Text(
                                text = stringResource(R.string.dock_route_roads_ready, routeProfile.label),
                                style = TelemetrySmall,
                                color = TextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            Row {
                IconButton(
                    onClick = onUndo,
                    enabled = waypointCount > 0 && !isLiveRoute,
                    modifier = Modifier.size(48.dp).testTag("route_undo_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = stringResource(R.string.action_undo),
                        tint = if (waypointCount > 0 && !isLiveRoute) TextPrimary else TextMuted.copy(alpha = 0.4f),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onClear,
                    enabled = waypointCount > 0 && !isLiveRoute,
                    modifier = Modifier.size(48.dp).testTag("route_clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = stringResource(R.string.action_clear),
                        tint = if (waypointCount > 0 && !isLiveRoute) StopRed else TextMuted.copy(alpha = 0.4f),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onSave,
                    enabled = waypointCount >= 2,
                    modifier = Modifier.size(48.dp).testTag("route_save_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Save,
                        contentDescription = stringResource(R.string.action_save_route),
                        tint = if (waypointCount >= 2) AccentBlue else TextMuted.copy(alpha = 0.4f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        if (isLiveRoute && totalMeters > 0.0) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = LiveEmerald,
                    trackColor = CarbonHigh
                )
                Text(
                    text = "${GeoMath.formatDistance(coveredMeters)} / ${GeoMath.formatDistance(totalMeters)}",
                    style = TelemetrySmall,
                    color = LiveEmerald
                )
            }
        } else {
            // Single inline row: [Drive ▾] [Loop ▾] [18 km/h]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    InlineOptionPill(
                        label = routeProfile.label,
                        showChevron = true,
                        onClick = { profileMenuExpanded = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("route_profile_dropdown")
                    )
                    DropdownMenu(
                        expanded = profileMenuExpanded,
                        onDismissRequest = { profileMenuExpanded = false },
                        containerColor = CarbonElevated
                    ) {
                        RouteProfile.entries.forEach { profile ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = profile.label,
                                        color = if (profile == routeProfile) AccentBlue else TextPrimary
                                    )
                                },
                                onClick = {
                                    profileMenuExpanded = false
                                    onRouteProfileChanged(profile)
                                },
                                modifier = Modifier.testTag("route_profile_${profile.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    InlineOptionPill(
                        label = loopMode.label,
                        showChevron = true,
                        onClick = { loopMenuExpanded = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("route_loop_dropdown")
                    )
                    DropdownMenu(
                        expanded = loopMenuExpanded,
                        onDismissRequest = { loopMenuExpanded = false },
                        containerColor = CarbonElevated
                    ) {
                        LoopMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = mode.label,
                                        color = if (mode == loopMode) AccentBlue else TextPrimary
                                    )
                                },
                                onClick = {
                                    loopMenuExpanded = false
                                    onLoopModeChanged(mode)
                                }
                            )
                        }
                    }
                }

                InlineOptionPill(
                    label = stringResource(R.string.dock_route_speed, speedKmh.toInt()),
                    showChevron = false,
                    highlighted = showSpeedSlider,
                    onClick = { showSpeedSlider = !showSpeedSlider },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("route_speed_toggle")
                )
            }

            AnimatedVisibility(
                visible = showSpeedSlider,
                enter = fadeIn(PinShiftMotion.soft()) + expandVertically(PinShiftMotion.soft()),
                exit = fadeOut(PinShiftMotion.soft()) + shrinkVertically(PinShiftMotion.soft())
            ) {
                Slider(
                    value = speedKmh.coerceIn(
                        SimulationLimits.MIN_SPEED_KMH,
                        SimulationLimits.MAX_SPEED_KMH
                    ),
                    onValueChange = onSpeedChanged,
                    valueRange = SimulationLimits.MIN_SPEED_KMH..SimulationLimits.MAX_SPEED_KMH,
                    colors = SliderDefaults.colors(
                        thumbColor = AccentBlue,
                        activeTrackColor = AccentBlue,
                        inactiveTrackColor = CarbonHigh
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun InlineOptionPill(
    label: String,
    showChevron: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (highlighted) AccentBlueContainer else CarbonElevated,
        border = BorderStroke(
            width = 0.5.dp,
            color = if (highlighted) AccentBlue.copy(alpha = 0.5f) else HairlineBorder
        ),
        modifier = modifier.height(48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                style = TelemetrySmall,
                color = if (highlighted) AccentBlue else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (showChevron) {
                Spacer(modifier = Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
