package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AltRoute
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.model.LocationCategory
import com.example.data.model.SessionStatus
import com.example.service.MockSessionController
import com.example.service.SetupChecker
import com.example.ui.MainViewModel
import com.example.ui.UiEvent
import com.example.ui.components.PinShiftMotion
import com.example.ui.components.SaveLocationDialog
import com.example.ui.components.SaveRouteDialog
import com.example.ui.components.SetupChecklistSheet
import com.example.ui.screens.MapScreen
import com.example.ui.screens.RoutesScreen
import com.example.ui.screens.SavedVaultScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueContainer
import com.example.ui.theme.CarbonCanvas
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.LiveEmeraldContainer
import com.example.ui.theme.PausedAmber
import com.example.ui.theme.PausedAmberContainer
import com.example.ui.theme.PinShiftTheme
import com.example.ui.theme.StopRed
import com.example.ui.theme.TelemetrySmall
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextOnAccent
import com.example.ui.theme.TextPrimary
import com.example.util.GeoMath
import kotlinx.coroutines.launch

const val ROUTE_MAP = "map"
const val ROUTE_SAVED = "saved"
const val ROUTE_ROUTES = "routes"
const val ROUTE_SETTINGS = "settings"

private data class NavDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val TopDestinations = listOf(
    NavDestination(ROUTE_MAP, R.string.nav_map, Icons.Filled.Map, Icons.Outlined.Map, "nav_map"),
    NavDestination(ROUTE_SAVED, R.string.nav_saved, Icons.Filled.Bookmark, Icons.Outlined.BookmarkBorder, "nav_saved"),
    NavDestination(ROUTE_ROUTES, R.string.nav_routes, Icons.Filled.AltRoute, Icons.Outlined.AltRoute, "nav_routes"),
    NavDestination(ROUTE_SETTINGS, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PinShiftTheme {
                PinShiftRoot()
            }
        }
    }
}

@Composable
private fun PinShiftRoot(
    viewModel: MainViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_MAP
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        viewModel.onLocationPermissionResult(context, granted)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshSetupStatus()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSetupStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val undoLabel = stringResource(R.string.action_undo)
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.ShowMessage -> {
                    val result = snackbarHostState.showSnackbar(
                        message = event.message,
                        actionLabel = if (event.undoAction != null) undoLabel else null,
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        event.undoAction?.invoke()
                    }
                }
                UiEvent.NavigateToMap -> {
                    navController.navigate(ROUTE_MAP) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
                UiEvent.RequestNotificationPermission -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                UiEvent.RequestLocationPermission -> {
                    locationPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }
            }
        }
    }

    val showMessage: (String) -> Unit = { msg ->
        coroutineScope.launch {
            snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)
        }
    }

    val navigateTo: (String) -> Unit = { route ->
        if (route != currentRoute) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CarbonCanvas)
    ) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = CarbonCanvas,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        LiveNavStatusStrip(
                            visibleOnTab = currentRoute != ROUTE_MAP,
                            onTapBanner = { navigateTo(ROUTE_MAP) },
                            onStopClick = { viewModel.stopSimulation(context) }
                        )
                        HorizontalDivider(thickness = 0.5.dp, color = HairlineBorder)
                        NavigationBar(
                            containerColor = CarbonSurface,
                            tonalElevation = 0.dp,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            TopDestinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTo(dest.route) },
                                    icon = {
                                        if (dest.route == ROUTE_MAP) {
                                            MapNavBadgeIcon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = stringResource(dest.labelRes)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = stringResource(dest.labelRes)
                                            )
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(dest.labelRes),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = AccentBlue,
                                        selectedTextColor = AccentBlue,
                                        indicatorColor = AccentBlueContainer,
                                        unselectedIconColor = TextMuted,
                                        unselectedTextColor = TextMuted
                                    ),
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = CarbonSurface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        TopDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    if (dest.route == ROUTE_MAP) {
                                        MapNavBadgeIcon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = AccentBlue,
                                    selectedTextColor = AccentBlue,
                                    indicatorColor = AccentBlueContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_MAP,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            composable(ROUTE_MAP) {
                                MapScreen(
                                    state = state,
                                    viewModel = viewModel,
                                    onShowMessage = showMessage
                                )
                            }
                            composable(ROUTE_SAVED) {
                                SavedVaultScreen(
                                    state = state,
                                    viewModel = viewModel,
                                    onShowMessage = showMessage
                                )
                            }
                            composable(ROUTE_ROUTES) {
                                RoutesScreen(
                                    state = state,
                                    viewModel = viewModel
                                )
                            }
                            composable(ROUTE_SETTINGS) {
                                SettingsScreen(
                                    state = state,
                                    viewModel = viewModel,
                                    onRequestNotifications = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    }
                                )
                            }
                        }
                    }
                    if (useNavRail) {
                        LiveNavStatusStrip(
                            visibleOnTab = currentRoute != ROUTE_MAP,
                            onTapBanner = { navigateTo(ROUTE_MAP) },
                            onStopClick = { viewModel.stopSimulation(context) },
                            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                        )
                    }
                }
            }
        }
    }

    if (state.showSetupSheet) {
        SetupChecklistSheet(
            readiness = state.setupReadiness,
            onRequestLocation = {
                locationPermissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            },
            onRequestNotification = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onOpenDeveloperOptions = { SetupChecker.openDeveloperOptions(context) },
            onRefreshStatus = viewModel::refreshSetupStatus,
            onDismiss = { viewModel.setSetupSheetVisible(false) }
        )
    }

    if (state.showSaveLocationDialog) {
        val editing = state.editingLocation
        SaveLocationDialog(
            dialogTitle = stringResource(if (editing != null) R.string.edit_location_title else R.string.save_location_title),
            initialName = editing?.name ?: state.selectedLabel,
            initialCategory = editing?.category ?: LocationCategory.FAVORITE,
            initialAltitude = editing?.altitude ?: state.settings.altitudeMeters,
            latitude = editing?.latitude ?: state.selectedLat,
            longitude = editing?.longitude ?: state.selectedLng,
            onConfirm = viewModel::saveOrUpdateLocation,
            onDismiss = { viewModel.setSaveLocationDialogVisible(false) }
        )
    }

    if (state.showSaveRouteDialog) {
        SaveRouteDialog(
            waypointCount = state.draftWaypoints.size,
            distanceMeters = state.draftRouteDistanceMeters,
            speedKmh = state.draftRouteSpeedKmh,
            onConfirm = viewModel::saveDraftRoute,
            onDismiss = { viewModel.setSaveRouteDialogVisible(false) }
        )
    }
}

@Composable
private fun MapNavBadgeIcon(
    imageVector: ImageVector,
    contentDescription: String
) {
    val live by MockSessionController.sessionState.collectAsStateWithLifecycle()
    val isLive = live.status == SessionStatus.ACTIVE || live.status == SessionStatus.PAUSED
    Box {
        Icon(imageVector = imageVector, contentDescription = contentDescription)
        if (isLive) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(8.dp)
                    .background(
                        color = if (live.status == SessionStatus.PAUSED) PausedAmber else LiveEmerald,
                        shape = CircleShape
                    )
            )
        }
    }
}

@Composable
private fun LiveNavStatusStrip(
    visibleOnTab: Boolean,
    onTapBanner: () -> Unit,
    onStopClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val live by MockSessionController.sessionState.collectAsStateWithLifecycle()
    val isLive = live.status == SessionStatus.ACTIVE || live.status == SessionStatus.PAUSED
    val isPaused = live.status == SessionStatus.PAUSED

    AnimatedVisibility(
        visible = visibleOnTab && isLive,
        enter = fadeIn(PinShiftMotion.soft()) + expandVertically(PinShiftMotion.soft()),
        exit = fadeOut(PinShiftMotion.soft()) + shrinkVertically(PinShiftMotion.soft()),
        modifier = modifier
    ) {
        Surface(
            color = if (isPaused) PausedAmberContainer else LiveEmeraldContainer,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clickable(onClick = onTapBanner)
                .testTag("cross_tab_live_strip")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(
                            color = if (isPaused) PausedAmber else LiveEmerald,
                            shape = CircleShape
                        )
                )
                Text(
                    text = stringResource(
                        if (isPaused) R.string.live_strip_paused else R.string.live_strip_active,
                        live.mode.label,
                        GeoMath.formatCoord(live.currentLat, live.currentLng, 4)
                    ),
                    style = TelemetrySmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = onStopClick,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StopRed,
                        contentColor = TextOnAccent
                    ),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("cross_tab_stop_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.action_stop),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}
