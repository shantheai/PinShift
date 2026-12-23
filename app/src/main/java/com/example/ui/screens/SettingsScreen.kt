package com.example.ui.screens

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeveloperMode
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.MapTileStyle
import com.example.service.SetupChecker
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.MonoTelemetryMedium
import com.example.ui.theme.RadarEmerald
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalCyanContainer
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHigh
import com.example.ui.theme.TextOnAccent
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import com.example.util.GeoMath
import com.example.util.SimulationLimits

@Composable
fun SettingsScreen(
    state: MainUiState,
    viewModel: MainViewModel,
    onRequestNotifications: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings = state.settings
    val readiness = state.setupReadiness

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(VoidBlack)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.title_settings),
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )

            // System Mock Setup Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceElevated,
                border = BorderStroke(
                    1.dp,
                    if (readiness.isReadyToSpoof) RadarEmerald.copy(alpha = 0.45f) else CautionAmber.copy(alpha = 0.5f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (readiness.isReadyToSpoof) Icons.Default.CheckCircle else Icons.Default.Warning,
                            contentDescription = null,
                            tint = if (readiness.isReadyToSpoof) RadarEmerald else CautionAmber,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = stringResource(
                                if (readiness.isReadyToSpoof) R.string.settings_mock_ready
                                else R.string.settings_mock_incomplete
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    Text(
                        text = stringResource(
                            if (readiness.isReadyToSpoof) R.string.settings_mock_ready_desc
                            else R.string.settings_mock_incomplete_desc
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.setSetupSheetVisible(true) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SignalCyan,
                                contentColor = TextOnAccent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_open_checklist")
                        ) {
                            Text(stringResource(R.string.action_checklist))
                        }
                        Button(
                            onClick = { SetupChecker.openDeveloperOptions(context) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SurfaceHigh,
                                contentColor = TextPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_open_dev_options")
                        ) {
                            Icon(Icons.Default.DeveloperMode, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_open_dev_options))
                        }
                    }
                }
            }

            // Silent Notification Panel Card
            SettingsCard(title = stringResource(R.string.settings_notif_card_title)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = null,
                        tint = if (readiness.hasNotificationPermission) RadarEmerald else CautionAmber,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(
                                if (readiness.hasNotificationPermission) R.string.settings_notif_enabled
                                else R.string.settings_notif_disabled
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = stringResource(R.string.settings_notif_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    if (!readiness.hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Button(
                            onClick = onRequestNotifications,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SignalCyan,
                                contentColor = TextOnAccent
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("settings_enable_notifications")
                        ) {
                            Text(stringResource(R.string.action_enable))
                        }
                    }
                }
            }

            // Map Style Card
            SettingsCard(title = stringResource(R.string.settings_map_appearance)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MapTileStyle.entries.chunked(2).forEach { rowStyles ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowStyles.forEach { style ->
                                FilterChip(
                                    selected = settings.mapStyle == style,
                                    onClick = { viewModel.updateSettings { it.copy(mapStyle = style) } },
                                    label = { Text(style.label, maxLines = 1) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = SignalCyanContainer,
                                        selectedLabelColor = SignalCyan
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // Privacy & Geocoding Card (SEC-01)
            SettingsCard(title = stringResource(R.string.settings_privacy_geocoding)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.settings_reverse_geocode_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            stringResource(R.string.settings_reverse_geocode_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Switch(
                        checked = settings.enableReverseGeocoding,
                        onCheckedChange = { checked ->
                            viewModel.updateSettings { it.copy(enableReverseGeocoding = checked) }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = TextOnAccent,
                            checkedTrackColor = RadarEmerald
                        ),
                        modifier = Modifier.testTag("settings_reverse_geocode_switch")
                    )
                }
            }

            // Natural GPS Drift Card
            SettingsCard(title = stringResource(R.string.settings_signal_realism)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.settings_natural_drift_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            stringResource(R.string.settings_natural_drift_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Switch(
                        checked = settings.enableDrift,
                        onCheckedChange = { checked ->
                            viewModel.updateSettings { it.copy(enableDrift = checked) }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = TextOnAccent,
                            checkedTrackColor = RadarEmerald
                        ),
                        modifier = Modifier.testTag("settings_drift_switch")
                    )
                }

                if (settings.enableDrift) {
                    SliderSettingRow(
                        label = stringResource(R.string.settings_drift_radius),
                        valueText = "${GeoMath.formatDecimal(settings.driftRadiusMeters.toDouble(), 1)} m",
                        value = settings.driftRadiusMeters,
                        range = SimulationLimits.MIN_DRIFT_METERS..SimulationLimits.MAX_DRIFT_METERS,
                        onChange = { valM ->
                            viewModel.updateSettings { it.copy(driftRadiusMeters = valM) }
                        }
                    )
                }

                SliderSettingRow(
                    label = stringResource(R.string.settings_update_interval),
                    valueText = "${settings.updateIntervalMs} ms",
                    value = settings.updateIntervalMs.toFloat(),
                    range = SimulationLimits.MIN_INTERVAL_MS.toFloat()..SimulationLimits.MAX_INTERVAL_MS.toFloat(),
                    steps = 7,
                    onChange = { valMs ->
                        viewModel.updateSettings {
                            it.copy(updateIntervalMs = kotlin.math.round(valMs / 250f).toLong() * 250L)
                        }
                    }
                )

                SliderSettingRow(
                    label = stringResource(R.string.settings_reported_accuracy),
                    valueText = "±${GeoMath.formatDecimal(settings.accuracyMeters.toDouble(), 1)} m",
                    value = settings.accuracyMeters,
                    range = SimulationLimits.MIN_ACCURACY_METERS..SimulationLimits.MAX_ACCURACY_METERS,
                    onChange = { valA ->
                        viewModel.updateSettings { it.copy(accuracyMeters = valA) }
                    }
                )

                SliderSettingRow(
                    label = stringResource(R.string.settings_altitude_override),
                    valueText = "${settings.altitudeMeters.toInt()} m",
                    value = settings.altitudeMeters.toFloat(),
                    range = 0f..SimulationLimits.MAX_ALTITUDE_METERS,
                    onChange = { valAlt ->
                        viewModel.updateSettings { it.copy(altitudeMeters = valAlt.toDouble()) }
                    }
                )
            }

            // Default Speed Card
            SettingsCard(title = stringResource(R.string.settings_movement_defaults)) {
                SliderSettingRow(
                    label = stringResource(R.string.settings_default_joystick_speed),
                    valueText = "${settings.defaultSpeedKmh.toInt()} km/h",
                    value = settings.defaultSpeedKmh,
                    range = SimulationLimits.MIN_SPEED_KMH..SimulationLimits.MAX_SPEED_KMH,
                    onChange = { valSpd ->
                        viewModel.updateSettings { it.copy(defaultSpeedKmh = valSpd) }
                        if (com.example.service.MockSessionController.sessionState.value.mode !=
                            com.example.data.model.SimulationMode.ROUTE
                        ) {
                            viewModel.updateJoystickSpeed(valSpd)
                        }
                    }
                )
            }

            // Transparency Note
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SurfaceElevated,
                border = BorderStroke(1.dp, HairlineBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = SignalCyan, modifier = Modifier.size(18.dp))
                    Text(
                        text = stringResource(R.string.setup_compatibility_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SurfaceElevated,
        border = BorderStroke(1.dp, HairlineBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            content()
        }
    }
}

@Composable
private fun SliderSettingRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Text(valueText, style = MonoTelemetryMedium, color = SignalCyan)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = SignalCyan,
                activeTrackColor = SignalCyan,
                inactiveTrackColor = SurfaceHigh
            )
        )
    }
}
