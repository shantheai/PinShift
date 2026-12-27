package com.example.ui.components

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeveloperMode
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.SetupReadiness
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.OnLiveEmerald
import com.example.ui.theme.PausedAmber
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextOnAccent
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupChecklistSheet(
    readiness: SetupReadiness,
    onRequestLocation: () -> Unit,
    onRequestNotification: () -> Unit,
    onOpenDeveloperOptions: () -> Unit,
    onRefreshStatus: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CarbonElevated,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.setup_title),
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
            Text(
                text = stringResource(R.string.setup_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )

            CarbonGroupSurface(cornerRadius = 18.dp) {
                ChecklistRow(
                    icon = Icons.Default.MyLocation,
                    title = stringResource(R.string.setup_location_title),
                    description = stringResource(R.string.setup_location_desc),
                    isDone = readiness.hasLocationPermission,
                    actionLabel = stringResource(R.string.action_grant_permission),
                    onAction = onRequestLocation,
                    testTag = "setup_grant_location"
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = HairlineBorder
                )
                ChecklistRow(
                    icon = Icons.Default.DeveloperMode,
                    title = stringResource(R.string.setup_mock_title),
                    description = stringResource(R.string.setup_mock_desc),
                    isDone = readiness.isMockLocationAppSelected,
                    actionLabel = stringResource(R.string.action_open),
                    onAction = onOpenDeveloperOptions,
                    testTag = "setup_open_dev_options"
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 0.5.dp,
                        color = HairlineBorder
                    )
                    ChecklistRow(
                        icon = Icons.Default.Notifications,
                        title = stringResource(R.string.setup_notif_title),
                        description = stringResource(R.string.setup_notif_desc),
                        isDone = readiness.hasNotificationPermission,
                        actionLabel = stringResource(R.string.action_grant_permission),
                        onAction = onRequestNotification,
                        testTag = "setup_grant_notification"
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CarbonSurface,
                border = BorderStroke(0.5.dp, HairlineBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.setup_compatibility_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onRefreshStatus,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("setup_refresh_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(0.5.dp, HairlineBorder)
                ) {
                    Text(stringResource(R.string.action_recheck), color = TextPrimary)
                }
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("setup_done_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (readiness.isReadyToSpoof) LiveEmerald else AccentBlue,
                        contentColor = if (readiness.isReadyToSpoof) OnLiveEmerald else TextOnAccent
                    )
                ) {
                    Text(
                        if (readiness.isReadyToSpoof) stringResource(R.string.action_all_set)
                        else stringResource(R.string.action_done)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChecklistRow(
    icon: ImageVector,
    title: String,
    description: String,
    isDone: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isDone) LiveEmerald else PausedAmber,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
                Icon(
                    imageVector = if (isDone) Icons.Default.CheckCircle else Icons.Default.Warning,
                    contentDescription = stringResource(
                        if (isDone) R.string.setup_status_ready else R.string.setup_status_pending
                    ),
                    tint = if (isDone) LiveEmerald else PausedAmber,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        if (!isDone) {
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentBlue,
                    contentColor = TextOnAccent
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag(testTag)
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
