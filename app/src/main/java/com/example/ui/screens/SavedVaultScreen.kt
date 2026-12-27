package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.HistoryEntry
import com.example.data.model.LocationCategory
import com.example.data.model.SavedLocation
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.components.CarbonGroupSurface
import com.example.ui.components.PinShiftMotion
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueContainer
import com.example.ui.theme.CarbonCanvas
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.StopRed
import com.example.ui.theme.TelemetrySmall
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextOnAccent
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.GeoMath
import java.text.DateFormat
import java.util.Date

@Composable
fun SavedVaultScreen(
    state: MainUiState,
    viewModel: MainViewModel,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedCategory by remember { mutableStateOf<LocationCategory?>(null) }
    var showClearHistoryConfirm by remember { mutableStateOf(false) }

    val filteredFavorites = remember(state.savedLocations, selectedCategory) {
        if (selectedCategory == null) state.savedLocations
        else state.savedLocations.filter { it.category == selectedCategory }
    }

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
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.title_saved_vault),
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                if (selectedTab == 1 && state.historyEntries.isNotEmpty()) {
                    TextButton(
                        onClick = { showClearHistoryConfirm = true },
                        modifier = Modifier.height(48.dp).testTag("clear_history_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = null,
                            tint = StopRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_clear), color = StopRed)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Segmented control: 16dp outer - 4dp padding = 12dp active pill
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(CarbonSurface)
                    .padding(4.dp)
            ) {
                val segW = maxWidth / 2
                val offset by animateDpAsState(
                    targetValue = segW * selectedTab,
                    animationSpec = PinShiftMotion.soft(),
                    label = "saved_tab_offset"
                )
                Box(
                    modifier = Modifier
                        .offset(x = offset)
                        .width(segW)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AccentBlueContainer)
                )
                Row(modifier = Modifier.fillMaxSize()) {
                    VaultSegmentTab(
                        label = stringResource(R.string.vault_tab_favorites, state.savedLocations.size),
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        modifier = Modifier.weight(1f).fillMaxHeight().testTag("vault_tab_favorites")
                    )
                    VaultSegmentTab(
                        label = stringResource(R.string.vault_tab_history, state.historyEntries.size),
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        modifier = Modifier.weight(1f).fillMaxHeight().testTag("vault_tab_history")
                    )
                }
            }

            if (selectedTab == 0) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CategoryFilterPill(
                        label = stringResource(R.string.filter_all),
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null }
                    )
                    LocationCategory.entries.forEach { cat ->
                        CategoryFilterPill(
                            label = cat.label,
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))

                if (filteredFavorites.isEmpty()) {
                    EmptyVaultState(
                        icon = Icons.Default.Bookmark,
                        title = stringResource(R.string.empty_favorites_title),
                        description = stringResource(R.string.empty_favorites_desc)
                    )
                } else {
                    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                        item(key = "favorites_group") {
                            CarbonGroupSurface {
                                filteredFavorites.forEachIndexed { index, item ->
                                    FavoriteRow(
                                        item = item,
                                        onLoad = {
                                            viewModel.loadLocationOntoMap(
                                                context,
                                                item.latitude,
                                                item.longitude,
                                                item.name,
                                                altitudeMeters = item.altitude,
                                                autoStart = false
                                            )
                                        },
                                        onStartNow = {
                                            viewModel.loadLocationOntoMap(
                                                context,
                                                item.latitude,
                                                item.longitude,
                                                item.name,
                                                altitudeMeters = item.altitude,
                                                autoStart = true
                                            )
                                        },
                                        onEdit = { viewModel.startEditingLocation(item) },
                                        onCopy = {
                                            copyToClipboard(context, GeoMath.formatCoord(item.latitude, item.longitude, 6), onShowMessage)
                                        },
                                        onDelete = { viewModel.deleteSavedLocation(item) }
                                    )
                                    if (index < filteredFavorites.lastIndex) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(start = 52.dp),
                                            thickness = 0.5.dp,
                                            color = HairlineBorder
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(14.dp))
                if (state.historyEntries.isEmpty()) {
                    EmptyVaultState(
                        icon = Icons.Default.History,
                        title = stringResource(R.string.empty_history_title),
                        description = stringResource(R.string.empty_history_desc)
                    )
                } else {
                    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                        item(key = "history_group") {
                            CarbonGroupSurface {
                                state.historyEntries.forEachIndexed { index, entry ->
                                    HistoryRow(
                                        entry = entry,
                                        onLoad = {
                                            viewModel.loadLocationOntoMap(
                                                context,
                                                entry.latitude,
                                                entry.longitude,
                                                entry.label,
                                                autoStart = false
                                            )
                                        },
                                        onPromote = { viewModel.promoteHistoryToFavorite(entry) },
                                        onDelete = { viewModel.deleteHistoryEntry(entry.id) }
                                    )
                                    if (index < state.historyEntries.lastIndex) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(start = 52.dp),
                                            thickness = 0.5.dp,
                                            color = HairlineBorder
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearHistoryConfirm) {
        AlertDialog(
            onDismissRequest = { showClearHistoryConfirm = false },
            containerColor = CarbonElevated,
            title = {
                Text(
                    text = stringResource(R.string.clear_history_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.clear_history_dialog_body, state.historyEntries.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearHistoryConfirm = false
                        viewModel.clearAllHistory()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StopRed,
                        contentColor = TextOnAccent
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(48.dp).testTag("confirm_clear_history_button")
                ) {
                    Text(stringResource(R.string.action_clear))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearHistoryConfirm = false },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(stringResource(R.string.action_cancel), color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun VaultSegmentTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) AccentBlue else TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CategoryFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) AccentBlueContainer else CarbonSurface,
        border = BorderStroke(
            width = 0.5.dp,
            color = if (selected) AccentBlue.copy(alpha = 0.5f) else HairlineBorder
        ),
        modifier = Modifier.height(48.dp)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) AccentBlue else TextSecondary
            )
        }
    }
}

@Composable
private fun FavoriteRow(
    item: SavedLocation,
    onLoad: () -> Unit,
    onStartNow: () -> Unit,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val catIcon = when (item.category) {
        LocationCategory.HOME -> Icons.Default.Home
        LocationCategory.WORK -> Icons.Default.Work
        LocationCategory.TRAVEL -> Icons.Default.FlightTakeoff
        else -> Icons.Default.Place
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onLoad)
            .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp)
            .testTag("favorite_item_card"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = catIcon,
            contentDescription = item.category.label,
            tint = TextSecondary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyLarge,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${GeoMath.formatCoord(item.latitude, item.longitude, 4)} • ${stringResource(R.string.favorite_subtitle, item.category.label, item.altitude.toInt())}",
                style = TelemetrySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onStartNow, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = stringResource(R.string.action_spoof_now),
                tint = LiveEmerald,
                modifier = Modifier.size(22.dp)
            )
        }
        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.size(48.dp).testTag("favorite_more_button")
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.action_more_options),
                    tint = TextSecondary
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = CarbonElevated
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_edit), color = TextPrimary) },
                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, tint = AccentBlue) },
                    onClick = {
                        menuExpanded = false
                        onEdit()
                    },
                    modifier = Modifier.testTag("edit_favorite_button")
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_copy_coords), color = TextPrimary) },
                    leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null, tint = TextSecondary) },
                    onClick = {
                        menuExpanded = false
                        onCopy()
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_delete), color = StopRed) },
                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = StopRed) },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    }
                )
            }
        }
    }
}

@Composable
private fun HistoryRow(
    entry: HistoryEntry,
    onLoad: () -> Unit,
    onPromote: () -> Unit,
    onDelete: () -> Unit
) {
    val dateLabel = remember(entry.startedAt) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(entry.startedAt))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onLoad)
            .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp)
            .testTag("history_item_card"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.History,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = entry.label,
                style = MaterialTheme.typography.bodyLarge,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${entry.modeUsed.label} • ${GeoMath.formatCoord(entry.latitude, entry.longitude, 4)} • $dateLabel",
                style = TelemetrySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onPromote, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = Icons.Default.BookmarkAdd,
                contentDescription = stringResource(R.string.action_save_to_favorites),
                tint = AccentBlue,
                modifier = Modifier.size(20.dp)
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = stringResource(R.string.action_delete),
                tint = TextMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun EmptyVaultState(
    icon: ImageVector,
    title: String,
    description: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 72.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TextMuted,
            modifier = Modifier.size(32.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            textAlign = TextAlign.Center
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center
        )
    }
}

private fun copyToClipboard(
    context: Context,
    text: String,
    onShowMessage: (String) -> Unit
) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Coordinates", text))
    onShowMessage(context.getString(R.string.copied_coords, text))
}
