package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.SessionStatus
import com.example.data.model.SetupReadiness
import com.example.data.model.SimulationMode
import com.example.service.MockSessionController
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.components.MapControlDock
import com.example.ui.components.OsmMapHandle
import com.example.ui.components.OsmMapView
import com.example.ui.components.VirtualJoystick
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.AlertCoralContainer
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.CautionAmberContainer
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.HairlineBorderBright
import com.example.ui.theme.MonoTelemetrySmall
import com.example.ui.theme.RadarEmerald
import com.example.ui.theme.RadarEmeraldContainer
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SurfaceDarkTranslucent
import com.example.ui.theme.SurfaceElevated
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
    val resources = androidx.compose.ui.platform.LocalResources.current
    val focusManager = LocalFocusManager.current
    val mapHandle = remember { OsmMapHandle() }

    Box(modifier = modifier.fillMaxSize()) {
        // Full-bleed interactive OpenStreetMap Canvas (collects liveSession locally)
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
            modifier = Modifier.fillMaxSize()
        )

        // Centered precision crosshair reticle
        LiveCenterReticle(
            selectedMode = state.selectedMode,
            modifier = Modifier.align(Alignment.Center)
        )

        // Top Floating HUD: Search Bar + Live Status / Setup Pill + Error Banner
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Search Input Surface
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceDarkTranslucent,
                border = BorderStroke(1.dp, HairlineBorderBright),
                shadowElevation = 6.dp
            ) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = viewModel::onSearchQueryChanged,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.search_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        if (state.isSearching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = SignalCyan
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = SignalCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    viewModel.clearSearch()
                                    focusManager.clearFocus()
                                },
                                modifier = Modifier.testTag("clear_search_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.cd_close_search),
                                    tint = TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            focusManager.clearFocus()
                            viewModel.submitSearch()
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = SignalCyan
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("map_search_input")
                )
            }

            // Autocomplete Results Dropdown
            AnimatedVisibility(
                visible = state.searchResults.isNotEmpty() || state.searchError != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SurfaceElevated,
                    border = BorderStroke(1.dp, HairlineBorderBright),
                    shadowElevation = 8.dp,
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
                                        tint = SignalCyan,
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

            // Live Status / Setup Pill Row + subtle map attribution
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusTelemetryPill(
                    setupReadiness = state.setupReadiness,
                    onClick = { viewModel.setSetupSheetVisible(true) },
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SurfaceDarkTranslucent
                ) {
                    Text(
                        text = state.settings.mapStyle.attribution,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Error Recovery Banner
            LiveErrorBanner(
                onFixClick = {
                    viewModel.dismissSimulationError()
                    viewModel.setSetupSheetVisible(true)
                }
            )
        }

        // Right-side Map Controls Rail anchored below top HUD so it never collides with VirtualJoystick
        MapControlsRail(
            isLocatingUser = state.isLocatingUser,
            onToggleStyle = viewModel::toggleMapStyle,
            onZoomIn = mapHandle::zoomIn,
            onZoomOut = mapHandle::zoomOut,
            onRecenter = { viewModel.recenterOrLocateCurrent(context) },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 132.dp, end = 12.dp)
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
private fun LiveCenterReticle(
    selectedMode: SimulationMode,
    modifier: Modifier = Modifier
) {
    val live by MockSessionController.sessionState.collectAsStateWithLifecycle()
    val isLive = live.status == SessionStatus.ACTIVE || live.status == SessionStatus.PAUSED
    if (!isLive || selectedMode == SimulationMode.STATIC) {
        CenterTargetReticle(
            isActive = isLive,
            isRouteMode = selectedMode == SimulationMode.ROUTE,
            modifier = modifier
        )
    }
}

@Composable
private fun LiveErrorBanner(
    onFixClick: () -> Unit
) {
    val live by MockSessionController.sessionState.collectAsStateWithLifecycle()
    AnimatedVisibility(visible = live.status == SessionStatus.ERROR && live.errorMessage != null) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = AlertCoralContainer,
            border = BorderStroke(1.dp, AlertCoral.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = AlertCoral,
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
                    Text(stringResource(R.string.action_fix), color = SignalCyan)
                }
            }
        }
    }
}

@Composable
private fun MapControlsRail(
    isLocatingUser: Boolean,
    onToggleStyle: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onRecenter: () -> Unit,
    modifier: Modifier = Modifier
) {
    val live by MockSessionController.sessionState.collectAsStateWithLifecycle()
    val isLive = live.status == SessionStatus.ACTIVE || live.status == SessionStatus.PAUSED

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MapRailButton(
            icon = Icons.Default.Layers,
            contentDescription = stringResource(R.string.cd_toggle_map_style),
            onClick = onToggleStyle,
            testTag = "map_style_toggle"
        )
        MapRailButton(
            icon = Icons.Default.Add,
            contentDescription = stringResource(R.string.cd_zoom_in),
            onClick = onZoomIn,
            testTag = "map_zoom_in"
        )
        MapRailButton(
            icon = Icons.Default.Remove,
            contentDescription = stringResource(R.string.cd_zoom_out),
            onClick = onZoomOut,
            testTag = "map_zoom_out"
        )
        MapRailButton(
            icon = Icons.Default.MyLocation,
            contentDescription = stringResource(R.string.cd_recenter_target),
            onClick = onRecenter,
            tint = if (isLive) RadarEmerald else SignalCyan,
            isLoading = isLocatingUser,
            testTag = "map_recenter_button"
        )
    }
}

@Composable
private fun StatusTelemetryPill(
    setupReadiness: SetupReadiness,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val live by MockSessionController.sessionState.collectAsStateWithLifecycle()
    val isReady = setupReadiness.isReadyToSpoof

    val (bg, border, iconTint, icon, text) = when {
        live.status == SessionStatus.ACTIVE -> PillVisual(
            RadarEmeraldContainer.copy(alpha = 0.92f),
            RadarEmerald.copy(alpha = 0.65f),
            RadarEmerald,
            Icons.Default.CheckCircle,
            stringResource(
                R.string.status_active_detail,
                stringResource(R.string.status_active),
                live.mode.label,
                GeoMath.formatDuration(live.elapsedSeconds)
            )
        )
        live.status == SessionStatus.PAUSED -> PillVisual(
            CautionAmberContainer.copy(alpha = 0.92f),
            CautionAmber.copy(alpha = 0.65f),
            CautionAmber,
            Icons.Default.Warning,
            stringResource(
                R.string.status_paused_detail,
                stringResource(R.string.status_paused),
                live.mode.label
            )
        )
        !isReady -> PillVisual(
            CautionAmberContainer.copy(alpha = 0.92f),
            CautionAmber.copy(alpha = 0.65f),
            CautionAmber,
            Icons.Default.Warning,
            stringResource(R.string.status_setup_needed)
        )
        else -> PillVisual(
            SurfaceDarkTranslucent,
            HairlineBorderBright,
            RadarEmerald,
            Icons.Default.CheckCircle,
            stringResource(R.string.status_ready_mock_enabled)
        )
    }

    val cdStatus = stringResource(R.string.cd_setup_status)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = modifier
            .height(48.dp)
            .semantics { contentDescription = cdStatus }
            .testTag("status_telemetry_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = text,
                style = MonoTelemetrySmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private data class PillVisual(
    val bg: Color,
    val border: Color,
    val iconTint: Color,
    val icon: ImageVector,
    val text: String
)

@Composable
private fun MapRailButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = TextPrimary,
    isLoading: Boolean = false,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = SurfaceDarkTranslucent,
        border = BorderStroke(1.dp, HairlineBorderBright),
        shadowElevation = 4.dp,
        modifier = Modifier
            .size(48.dp)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = tint
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun CenterTargetReticle(
    isActive: Boolean,
    isRouteMode: Boolean,
    modifier: Modifier = Modifier
) {
    val color = when {
        isActive -> RadarEmerald
        isRouteMode -> CautionAmber
        else -> SignalCyan
    }
    val cdReticle = stringResource(R.string.cd_center_reticle)

    Canvas(
        modifier = modifier
            .size(48.dp)
            .semantics { contentDescription = cdReticle }
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val outerR = 14.dp.toPx()
        val lineLen = 6.dp.toPx()

        drawCircle(
            color = Color(0xFF0B0F14).copy(alpha = 0.6f),
            radius = outerR + 3.dp.toPx(),
            center = Offset(cx, cy),
            style = Stroke(width = 4f)
        )
        drawCircle(
            color = color,
            radius = outerR,
            center = Offset(cx, cy),
            style = Stroke(width = 3f)
        )
        drawLine(color, Offset(cx - outerR - lineLen, cy), Offset(cx - outerR + 2f, cy), 3f)
        drawLine(color, Offset(cx + outerR - 2f, cy), Offset(cx + outerR + lineLen, cy), 3f)
        drawLine(color, Offset(cx, cy - outerR - lineLen), Offset(cx, cy - outerR + 2f), 3f)
        drawLine(color, Offset(cx, cy + outerR - 2f), Offset(cx, cy + outerR + lineLen), 3f)
        drawCircle(color = color, radius = 3.5.dp.toPx(), center = Offset(cx, cy))
    }
}
