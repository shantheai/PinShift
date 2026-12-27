package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.MapTileStyle
import com.example.data.model.SessionStatus
import com.example.data.model.SetupReadiness
import com.example.data.model.SimulationMode
import com.example.service.MockSessionController
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.components.GlassHudSurface
import com.example.ui.components.MapControlDock
import com.example.ui.components.OsmMapHandle
import com.example.ui.components.OsmMapView
import com.example.ui.components.PinShiftMotion
import com.example.ui.components.VirtualJoystick
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.CarbonCanvas
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.GlassBackdropSolid
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.PausedAmber
import com.example.ui.theme.StopRed
import com.example.ui.theme.StopRedContainer
import com.example.ui.theme.TelemetrySmall
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.GeoMath

@Composable
fun MapScreen(
    state: MainUiState,
    viewModel: MainViewModel,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val focusManager = LocalFocusManager.current
    val mapHandle = remember { OsmMapHandle() }
    var isPanning by remember { mutableStateOf(false) }
    var layersMenuExpanded by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        // Full-bleed MapLibre vector & hybrid map canvas
        OsmMapView(
            mapHandle = mapHandle,
            mapStyle = state.settings.mapStyle,
            cameraRequest = state.cameraRequest,
            draftWaypoints = state.draftWaypoints,
            routePathPoints = state.activeRoutePath,
            deviceLocation = state.deviceLocation,
            showRouteWaypoints = state.selectedMode == SimulationMode.ROUTE,
            onCameraRequestHandled = viewModel::onCameraRequestHandled,
            onCenterChanged = viewModel::onMapTargetChanged,
            onMapTapped = { lat, lng ->
                focusManager.clearFocus()
                viewModel.onMapTapped(lat, lng)
            },
            onWaypointJump = { stopNumber ->
                onShowMessage(resources.getString(R.string.dock_waypoint_jump_hint, stopNumber))
            },
            onPanStateChanged = { panning -> isPanning = panning },
            modifier = Modifier.fillMaxSize()
        )

        // Minimal 1.5dp precision target ring that scales subtly while panning
        LiveCenterRing(
            selectedMode = state.selectedMode,
            isPanning = isPanning,
            modifier = Modifier.align(Alignment.Center)
        )

        // Top HUD: Single 52dp frosted glass capsule merging status dot + search + layers/clear
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassHudSurface(
                cornerRadius = 26.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusDotButton(
                        setupReadiness = state.setupReadiness,
                        onClick = { viewModel.setSetupSheetVisible(true) }
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (state.searchQuery.isEmpty()) {
                            Text(
                                text = stringResource(R.string.search_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = state.searchQuery,
                            onValueChange = viewModel::onSearchQueryChanged,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                            cursorBrush = SolidColor(AccentBlue),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    focusManager.clearFocus()
                                    viewModel.submitSearch()
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("map_search_input")
                        )
                    }

                    if (state.isSearching) {
                        Box(
                            modifier = Modifier.size(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = AccentBlue
                            )
                        }
                    } else if (state.searchQuery.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clickable {
                                    viewModel.clearSearch()
                                    focusManager.clearFocus()
                                }
                                .testTag("clear_search_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.cd_close_search),
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else {
                        Box {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clickable { layersMenuExpanded = true }
                                    .testTag("map_style_toggle"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Layers,
                                    contentDescription = stringResource(R.string.cd_toggle_map_style),
                                    tint = TextPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = layersMenuExpanded,
                                onDismissRequest = { layersMenuExpanded = false },
                                containerColor = CarbonElevated
                            ) {
                                MapTileStyle.entries.forEach { style ->
                                    val selected = style == state.settings.mapStyle
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(
                                                    text = style.label,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = if (selected) AccentBlue else TextPrimary
                                                )
                                                Text(
                                                    text = style.attribution,
                                                    style = TelemetrySmall,
                                                    color = TextMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        },
                                        trailingIcon = {
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = null,
                                                    tint = AccentBlue,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        },
                                        onClick = {
                                            layersMenuExpanded = false
                                            viewModel.updateSettings { it.copy(mapStyle = style) }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Autocomplete results dropdown
            AnimatedVisibility(
                visible = state.searchResults.isNotEmpty() || state.searchError != null,
                enter = fadeIn(PinShiftMotion.soft()),
                exit = fadeOut(PinShiftMotion.soft())
            ) {
                GlassHudSurface(
                    cornerRadius = 18.dp,
                    backdropColor = GlassBackdropSolid,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (state.searchResults.isEmpty() && state.searchError != null) {
                        Text(
                            text = state.searchError,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(14.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp)
                        ) {
                            items(state.searchResults) { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            focusManager.clearFocus()
                                            viewModel.selectSearchResult(item)
                                        }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Place,
                                        contentDescription = null,
                                        tint = AccentBlue,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.shortTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                HorizontalDivider(color = HairlineBorder, thickness = 0.5.dp)
                            }
                        }
                    }
                }
            }

            // Error recovery banner
            LiveErrorBanner(
                onFixClick = {
                    viewModel.dismissSimulationError()
                    viewModel.setSetupSheetVisible(true)
                }
            )
        }

        // Unified 48dp frosted vertical pill for Zoom +, Zoom −, and My Location
        MapControlsPill(
            isLocatingUser = state.isLocatingUser,
            onZoomIn = mapHandle::zoomIn,
            onZoomOut = mapHandle::zoomOut,
            onRecenter = { viewModel.recenterOrLocateCurrent(context) },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 76.dp, end = 14.dp)
        )

        // Bottom Controls Anchor: Optional Virtual Joystick + Control Dock
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (state.selectedMode == SimulationMode.JOYSTICK) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    VirtualJoystick(
                        onVectorChanged = viewModel::updateJoystickVector,
                        onToggleCruise = viewModel::toggleCruiseLock,
                        modifier = Modifier.align(Alignment.CenterEnd)
                    )
                }
            }

            MapControlDock(
                state = state,
                onSelectMode = viewModel::selectMode,
                onStartSimulation = { viewModel.startPrimarySimulation(context) },
                onPauseResume = { viewModel.pauseOrResumeSimulation(context) },
                onStopSimulation = { viewModel.stopSimulation(context) },
                onBookmarkClick = { viewModel.setSaveLocationDialogVisible(true) },
                onCopyCoords = {
                    val live = MockSessionController.sessionState.value
                    val isLive = live.status == SessionStatus.ACTIVE || live.status == SessionStatus.PAUSED
                    val lat = if (isLive) live.currentLat else state.selectedLat
                    val lng = if (isLive) live.currentLng else state.selectedLng
                    val formatted = GeoMath.formatCoord(lat, lng, 6)
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Coordinates", formatted))
                    onShowMessage(resources.getString(R.string.copied_coords, formatted))
                },
                onShareCoords = {
                    val live = MockSessionController.sessionState.value
                    val isLive = live.status == SessionStatus.ACTIVE || live.status == SessionStatus.PAUSED
                    val lat = if (isLive) live.currentLat else state.selectedLat
                    val lng = if (isLive) live.currentLng else state.selectedLng
                    val label = if (isLive) live.label else state.selectedLabel
                    val url = "https://www.openstreetmap.org/?mlat=$lat&mlon=$lng#map=16/$lat/$lng"
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "$label\n${GeoMath.formatCoord(lat, lng, 5)}\n$url")
                    }
                    context.startActivity(
                        Intent.createChooser(shareIntent, resources.getString(R.string.action_share_location))
                    )
                },
                onJoystickSpeedChanged = viewModel::updateJoystickSpeed,
                onRouteSpeedChanged = viewModel::updateDraftRouteSpeed,
                onLoopModeChanged = viewModel::updateDraftLoopMode,
                onRouteProfileChanged = viewModel::updateDraftRouteProfile,
                onUndoWaypoint = viewModel::undoLastWaypoint,
                onClearWaypoints = viewModel::clearDraftWaypoints,
                onSaveRouteClick = { viewModel.setSaveRouteDialogVisible(true) }
            )
        }
    }
}

@Composable
private fun StatusDotButton(
    setupReadiness: SetupReadiness,
    onClick: () -> Unit
) {
    val live by MockSessionController.sessionState.collectAsStateWithLifecycle()
    val dotColor by animateColorAsState(
        targetValue = when {
            live.status == SessionStatus.ACTIVE -> LiveEmerald
            live.status == SessionStatus.PAUSED -> PausedAmber
            !setupReadiness.isReadyToSpoof -> PausedAmber
            else -> LiveEmerald
        },
        animationSpec = PinShiftMotion.soft(),
        label = "status_dot_color"
    )
    val cdStatus = stringResource(R.string.cd_setup_status)

    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(onClick = onClick)
            .semantics { contentDescription = cdStatus }
            .testTag("status_telemetry_pill"),
        contentAlignment = Alignment.Center
    ) {
        if (live.status == SessionStatus.ACTIVE) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .background(LiveEmerald.copy(alpha = 0.22f), CircleShape)
            )
        }
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(dotColor, CircleShape)
        )
    }
}

@Composable
private fun LiveCenterRing(
    selectedMode: SimulationMode,
    isPanning: Boolean,
    modifier: Modifier = Modifier
) {
    val live by MockSessionController.sessionState.collectAsStateWithLifecycle()
    val isLive = live.status == SessionStatus.ACTIVE || live.status == SessionStatus.PAUSED
    if (!isLive || selectedMode == SimulationMode.STATIC) {
        PrecisionTargetRing(
            isActive = isLive,
            isRouteMode = selectedMode == SimulationMode.ROUTE,
            isPanning = isPanning,
            modifier = modifier
        )
    }
}

@Composable
private fun PrecisionTargetRing(
    isActive: Boolean,
    isRouteMode: Boolean,
    isPanning: Boolean,
    modifier: Modifier = Modifier
) {
    val ringColor = when {
        isActive -> LiveEmerald
        isRouteMode -> PausedAmber
        else -> AccentBlue
    }
    val ringScale by animateFloatAsState(
        targetValue = if (isPanning) 1.28f else 1.0f,
        animationSpec = PinShiftMotion.settle(),
        label = "reticle_scale"
    )
    val cdReticle = stringResource(R.string.cd_center_reticle)

    Canvas(
        modifier = modifier
            .size(44.dp)
            .semantics { contentDescription = cdReticle }
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = 11.dp.toPx() * ringScale
        val strokePx = 1.5.dp.toPx()

        // Subtle dark halo for legibility over bright satellite tiles
        drawCircle(
            color = CarbonCanvas.copy(alpha = 0.55f),
            radius = radius,
            center = Offset(cx, cy),
            style = Stroke(width = strokePx + 2.dp.toPx())
        )
        drawCircle(
            color = ringColor,
            radius = radius,
            center = Offset(cx, cy),
            style = Stroke(width = strokePx)
        )
        drawCircle(
            color = ringColor,
            radius = 2.5.dp.toPx(),
            center = Offset(cx, cy)
        )
    }
}

@Composable
private fun LiveErrorBanner(
    onFixClick: () -> Unit
) {
    val live by MockSessionController.sessionState.collectAsStateWithLifecycle()
    AnimatedVisibility(
        visible = live.status == SessionStatus.ERROR && live.errorMessage != null,
        enter = fadeIn(PinShiftMotion.soft()),
        exit = fadeOut(PinShiftMotion.soft())
    ) {
        GlassHudSurface(
            cornerRadius = 16.dp,
            backdropColor = StopRedContainer.copy(alpha = 0.92f),
            accentBorderColor = StopRed,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = StopRed,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = live.errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onFixClick) {
                    Text(stringResource(R.string.action_fix), color = TextPrimary)
                }
            }
        }
    }
}

@Composable
private fun MapControlsPill(
    isLocatingUser: Boolean,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onRecenter: () -> Unit,
    modifier: Modifier = Modifier
) {
    val live by MockSessionController.sessionState.collectAsStateWithLifecycle()
    val isLive = live.status == SessionStatus.ACTIVE || live.status == SessionStatus.PAUSED

    GlassHudSurface(
        cornerRadius = 24.dp,
        modifier = modifier.width(48.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            PillIconButton(
                icon = Icons.Default.Add,
                contentDescription = stringResource(R.string.cd_zoom_in),
                onClick = onZoomIn,
                testTag = "map_zoom_in"
            )
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 8.dp),
                thickness = 0.5.dp,
                color = HairlineBorder
            )
            PillIconButton(
                icon = Icons.Default.Remove,
                contentDescription = stringResource(R.string.cd_zoom_out),
                onClick = onZoomOut,
                testTag = "map_zoom_out"
            )
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 8.dp),
                thickness = 0.5.dp,
                color = HairlineBorder
            )
            PillIconButton(
                icon = Icons.Default.MyLocation,
                contentDescription = stringResource(R.string.cd_recenter_target),
                onClick = onRecenter,
                tint = if (isLive) LiveEmerald else AccentBlue,
                isLoading = isLocatingUser,
                testTag = "map_recenter_button"
            )
        }
    }
}

@Composable
private fun PillIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: androidx.compose.ui.graphics.Color = TextPrimary,
    isLoading: Boolean = false,
    testTag: String
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = tint
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
