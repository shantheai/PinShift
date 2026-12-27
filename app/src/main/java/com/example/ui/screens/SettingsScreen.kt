package com.example.ui.screens

import android.os.Build
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeveloperMode
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import com.example.data.model.SimulationMode
import com.example.service.MockSessionController
import com.example.service.SetupChecker
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.components.CarbonGroupSurface
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueContainer
import com.example.ui.theme.CarbonCanvas
import com.example.ui.theme.CarbonHigh
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.PausedAmber
import com.example.ui.theme.TelemetryMedium
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextOnAccent
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.GeoMath
import com.example.util.SimulationLimits
import kotlin.math.round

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
            .background(CarbonCanvas)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.title_settings),
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(20.dp))

            // Section: Setup
            SectionHeader(stringResource(R.string.settings_section_setup))
            CarbonGroupSurface {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.setSetupSheetVisible(true) }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("settings_open_checklist"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (readiness.isReadyToSpoof) Icons.Default.CheckCircle else Icons.Default.Warning,
                        contentDescription = null,
                        tint = if (readiness.isReadyToSpoof) LiveEmerald else PausedAmber,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(
                                if (readiness.isReadyToSpoof) R.string.settings_mock_ready
                                else R.string.settings_mock_incomplete
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = stringResource(
                                if (readiness.isReadyToSpoof) R.string.settings_mock_ready_desc
                                else R.string.settings_mock_incomplete_desc
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }

                GroupDivider()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { SetupChecker.openDeveloperOptions(context) }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("settings_open_dev_options"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.DeveloperMode,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Text(
                        text = stringResource(R.string.action_open_dev_options),
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }

                GroupDivider()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = null,
                        tint = if (readiness.hasNotificationPermission) TextSecondary else PausedAmber,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_notif_card_title),
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = stringResource(
                                if (readiness.hasNotificationPermission) R.string.settings_notif_enabled
                                else R.string.settings_notif_disabled
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    if (!readiness.hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Button(
                            onClick = onRequestNotifications,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AccentBlue,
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

            Spacer(modifier = Modifier.height(22.dp))

            // Section: Map
            SectionHeader(stringResource(R.string.settings_section_map))
            CarbonGroupSurface {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MapTileStyle.entries.chunked(2).forEach { rowStyles ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowStyles.forEach { style ->
                                val selected = settings.mapStyle == style
                                Surface(
                                    onClick = { viewModel.updateSettings { it.copy(mapStyle = style) } },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) AccentBlueContainer else CarbonCanvas,
                                    border = BorderStroke(
                                        width = 0.5.dp,
                                        color = if (selected) AccentBlue.copy(alpha = 0.5f) else HairlineBorder
                                    ),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = style.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) AccentBlue else TextSecondary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Section: GPS behavior
            SectionHeader(stringResource(R.string.settings_signal_realism))
            CarbonGroupSurface {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            stringResource(R.string.settings_natural_drift_title),
                            style = MaterialTheme.typography.bodyLarge,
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
                            checkedTrackColor = AccentBlue,
                            uncheckedTrackColor = CarbonHigh,
                            uncheckedBorderColor = HairlineBorder
                        ),
                        modifier = Modifier.testTag("settings_drift_switch")
                    )
                }

                if (settings.enableDrift) {
                    GroupDivider()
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

                GroupDivider()
                SliderSettingRow(
                    label = stringResource(R.string.settings_update_interval),
                    valueText = "${settings.updateIntervalMs} ms",
                    value = settings.updateIntervalMs.toFloat(),
                    range = SimulationLimits.MIN_INTERVAL_MS.toFloat()..SimulationLimits.MAX_INTERVAL_MS.toFloat(),
                    steps = 7,
                    onChange = { valMs ->
                        viewModel.updateSettings {
                            it.copy(updateIntervalMs = round(valMs / 250f).toLong() * 250L)
                        }
                    }
                )

                GroupDivider()
                SliderSettingRow(
                    label = stringResource(R.string.settings_reported_accuracy),
                    valueText = "±${GeoMath.formatDecimal(settings.accuracyMeters.toDouble(), 1)} m",
                    value = settings.accuracyMeters,
                    range = SimulationLimits.MIN_ACCURACY_METERS..SimulationLimits.MAX_ACCURACY_METERS,
                    onChange = { valA ->
                        viewModel.updateSettings { it.copy(accuracyMeters = valA) }
                    }
                )

                GroupDivider()
                SliderSettingRow(
                    label = stringResource(R.string.settings_altitude_override),
                    valueText = "${settings.altitudeMeters.toInt()} m",
                    value = settings.altitudeMeters.toFloat(),
                    range = 0f..SimulationLimits.MAX_ALTITUDE_METERS,
                    onChange = { valAlt ->
                        viewModel.updateSettings { it.copy(altitudeMeters = valAlt.toDouble()) }
                    }
                )

                GroupDivider()
                SliderSettingRow(
                    label = stringResource(R.string.settings_default_joystick_speed),
                    valueText = "${settings.defaultSpeedKmh.toInt()} km/h",
                    value = settings.defaultSpeedKmh,
                    range = SimulationLimits.MIN_SPEED_KMH..SimulationLimits.MAX_SPEED_KMH,
                    onChange = { valSpd ->
                        viewModel.updateSettings { it.copy(defaultSpeedKmh = valSpd) }
                        if (MockSessionController.sessionState.value.mode != SimulationMode.ROUTE) {
                            viewModel.updateJoystickSpeed(valSpd)
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Section: Privacy
            SectionHeader(stringResource(R.string.settings_section_privacy))
            CarbonGroupSurface {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            stringResource(R.string.settings_reverse_geocode_title),
                            style = MaterialTheme.typography.bodyLarge,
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
                            checkedTrackColor = AccentBlue,
                            uncheckedTrackColor = CarbonHigh,
                            uncheckedBorderColor = HairlineBorder
                        ),
                        modifier = Modifier.testTag("settings_reverse_geocode_switch")
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = TextSecondary,
        modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
    )
}

@Composable
private fun GroupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        thickness = 0.5.dp,
        color = HairlineBorder
    )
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
            Text(valueText, style = TelemetryMedium, color = AccentBlue)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = AccentBlue,
                activeTrackColor = AccentBlue,
                inactiveTrackColor = CarbonHigh
            )
        )
    }
}
