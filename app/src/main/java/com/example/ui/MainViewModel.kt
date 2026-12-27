package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.PinShiftApp
import com.example.R
import com.example.data.model.HistoryEntry
import com.example.data.model.LatLngPoint
import com.example.data.model.LocationCategory
import com.example.data.model.LoopMode
import com.example.data.model.MapTileStyle
import com.example.data.model.RouteProfile
import com.example.data.model.SavedLocation
import com.example.data.model.SavedRoute
import com.example.data.model.SearchResult
import com.example.data.model.SessionStatus
import com.example.data.model.SetupReadiness
import com.example.data.model.SimulationMode
import com.example.data.model.SimulationSettings
import com.example.data.model.clampSpeedKmh
import com.example.service.CurrentLocationProvider
import com.example.service.CurrentLocationResult
import com.example.service.MockSessionController
import com.example.service.SetupChecker
import com.example.util.GeoMath
import com.example.util.SimulationLimits
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MapCameraRequest(
    val latitude: Double,
    val longitude: Double,
    val zoom: Double? = null,
    val token: Long = System.nanoTime()
)

data class MainUiState(
    val selectedLat: Double = 20.5937,
    val selectedLng: Double = 78.9629,
    val selectedLabel: String = "India",
    val deviceLocation: LatLngPoint? = null,
    val isLocatingUser: Boolean = false,
    val isReverseGeocoding: Boolean = false,
    val selectedMode: SimulationMode = SimulationMode.STATIC,
    val joystickSpeedKmh: Float = 12f,
    val draftWaypoints: List<LatLngPoint> = emptyList(),
    val draftRoadPoints: List<LatLngPoint> = emptyList(),
    val draftRouteProfile: RouteProfile = RouteProfile.DRIVING,
    val isRoutingPath: Boolean = false,
    val routeIsFallback: Boolean = false,
    val draftRouteSpeedKmh: Float = 18f,
    val draftLoopMode: LoopMode = LoopMode.LOOP,
    val draftRouteName: String = "",
    val searchQuery: String = "",
    val searchResults: List<SearchResult> = emptyList(),
    val isSearching: Boolean = false,
    val searchError: String? = null,
    val setupReadiness: SetupReadiness = SetupReadiness(),
    val showSetupSheet: Boolean = false,
    val showSaveLocationDialog: Boolean = false,
    val editingLocation: SavedLocation? = null,
    val showSaveRouteDialog: Boolean = false,
    val cameraRequest: MapCameraRequest? = null,
    val savedLocations: List<SavedLocation> = emptyList(),
    val historyEntries: List<HistoryEntry> = emptyList(),
    val savedRoutes: List<SavedRoute> = emptyList(),
    val settings: SimulationSettings = SimulationSettings()
) {
    val activeRoutePath: List<LatLngPoint>
        get() = if (draftRoadPoints.size >= 2) draftRoadPoints else draftWaypoints

    val draftRouteDistanceMeters: Double
        get() = GeoMath.totalDistanceMeters(activeRoutePath)
}

sealed interface UiEvent {
    data class ShowMessage(val message: String, val undoAction: (() -> Unit)? = null) : UiEvent
    data object NavigateToMap : UiEvent
    data object RequestNotificationPermission : UiEvent
    data object RequestLocationPermission : UiEvent
}

private data class PendingHistoryRecord(
    val label: String,
    val latitude: Double,
    val longitude: Double,
    val mode: SimulationMode
)

private data class LocalScreenState(
    val selectedLat: Double = 20.5937,
    val selectedLng: Double = 78.9629,
    val selectedLabel: String = "India",
    val deviceLocation: LatLngPoint? = null,
    val isLocatingUser: Boolean = false,
    val isReverseGeocoding: Boolean = false,
    val selectedMode: SimulationMode = SimulationMode.STATIC,
    val joystickSpeedKmh: Float = 12f,
    val draftWaypoints: List<LatLngPoint> = emptyList(),
    val draftRoadPoints: List<LatLngPoint> = emptyList(),
    val draftRouteProfile: RouteProfile = RouteProfile.DRIVING,
    val isRoutingPath: Boolean = false,
    val routeIsFallback: Boolean = false,
    val draftRouteSpeedKmh: Float = 18f,
    val draftLoopMode: LoopMode = LoopMode.LOOP,
    val draftRouteName: String = "",
    val searchQuery: String = "",
    val searchResults: List<SearchResult> = emptyList(),
    val isSearching: Boolean = false,
    val searchError: String? = null,
    val setupReadiness: SetupReadiness = SetupReadiness(),
    val showSetupSheet: Boolean = false,
    val showSaveLocationDialog: Boolean = false,
    val editingLocation: SavedLocation? = null,
    val showSaveRouteDialog: Boolean = false,
    val cameraRequest: MapCameraRequest? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PinShiftApp
    private val locationRepo = app.locationRepository
    private val preferencesStore = app.preferencesStore
    private val geocodingRepo = app.geocodingRepository
    private val routingRepo = app.routingRepository

    private val localState = MutableStateFlow(
        LocalScreenState(setupReadiness = SetupChecker.check(application))
    )

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    private var searchJob: Job? = null
    private var reverseGeocodeJob: Job? = null
    private var saveCoordJob: Job? = null
    private var locateJob: Job? = null
    private var routeFetchJob: Job? = null
    private var startRouteJob: Job? = null
    private var pendingHistory: PendingHistoryRecord? = null
    private var hasPromptedNotifications = false
    private var pendingLocateAfterPermission = false
    private var hasUserMovedTarget = false

    val uiState: StateFlow<MainUiState> = combine(
        localState,
        locationRepo.savedLocations,
        locationRepo.historyEntries,
        locationRepo.savedRoutes,
        preferencesStore.settingsFlow
    ) { local, saved, history, routes, settings ->
        MainUiState(
            selectedLat = local.selectedLat,
            selectedLng = local.selectedLng,
            selectedLabel = local.selectedLabel,
            deviceLocation = local.deviceLocation,
            isLocatingUser = local.isLocatingUser,
            isReverseGeocoding = local.isReverseGeocoding,
            selectedMode = local.selectedMode,
            joystickSpeedKmh = local.joystickSpeedKmh,
            draftWaypoints = local.draftWaypoints,
            draftRoadPoints = local.draftRoadPoints,
            draftRouteProfile = local.draftRouteProfile,
            isRoutingPath = local.isRoutingPath,
            routeIsFallback = local.routeIsFallback,
            draftRouteSpeedKmh = local.draftRouteSpeedKmh,
            draftLoopMode = local.draftLoopMode,
            draftRouteName = local.draftRouteName,
            searchQuery = local.searchQuery,
            searchResults = local.searchResults,
            isSearching = local.isSearching,
            searchError = local.searchError,
            setupReadiness = local.setupReadiness,
            showSetupSheet = local.showSetupSheet,
            showSaveLocationDialog = local.showSaveLocationDialog,
            editingLocation = local.editingLocation,
            showSaveRouteDialog = local.showSaveRouteDialog,
            cameraRequest = local.cameraRequest,
            savedLocations = saved,
            historyEntries = history,
            savedRoutes = routes,
            settings = settings
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState(setupReadiness = SetupChecker.check(application))
    )

    init {
        viewModelScope.launch {
            val savedCoord = preferencesStore.lastCoordinateOrNullFlow.first()
            val settings = preferencesStore.settingsFlow.first()
            MockSessionController.configuredSpeedKmh = settings.defaultSpeedKmh

            if (savedCoord != null) {
                val (lat, lng) = savedCoord
                localState.update {
                    it.copy(
                        selectedLat = lat,
                        selectedLng = lng,
                        joystickSpeedKmh = settings.defaultSpeedKmh,
                        cameraRequest = MapCameraRequest(lat, lng, zoom = 15.0)
                    )
                }
                scheduleReverseGeocode(lat, lng)
            } else {
                localState.update {
                    it.copy(joystickSpeedKmh = settings.defaultSpeedKmh)
                }
                // Auto-sync real device location on first launch if permission is already granted
                if (CurrentLocationProvider.hasLocationPermission(app)) {
                    locateCurrentPosition(app, showErrors = false)
                }
            }
        }

        // Write history only after MockLocationService confirms ACTIVE status
        viewModelScope.launch {
            MockSessionController.sessionState.collect { live ->
                when (live.status) {
                    SessionStatus.ACTIVE -> {
                        pendingHistory?.let { pending ->
                            pendingHistory = null
                            locationRepo.recordHistory(
                                label = pending.label,
                                latitude = pending.latitude,
                                longitude = pending.longitude,
                                mode = pending.mode
                            )
                        }
                    }
                    SessionStatus.ERROR, SessionStatus.IDLE -> {
                        pendingHistory = null
                    }
                    SessionStatus.PAUSED -> Unit
                }
            }
        }
    }

    fun refreshSetupStatus() {
        val status = SetupChecker.check(app)
        localState.update { it.copy(setupReadiness = status) }
    }

    fun setSetupSheetVisible(visible: Boolean) {
        if (visible) refreshSetupStatus()
        localState.update { it.copy(showSetupSheet = visible) }
    }

    fun setSaveLocationDialogVisible(visible: Boolean) {
        localState.update { it.copy(showSaveLocationDialog = visible, editingLocation = null) }
    }

    fun startEditingLocation(location: SavedLocation) {
        localState.update { it.copy(editingLocation = location, showSaveLocationDialog = true) }
    }

    fun setSaveRouteDialogVisible(visible: Boolean) {
        localState.update { it.copy(showSaveRouteDialog = visible) }
    }

    fun selectMode(mode: SimulationMode) {
        localState.update { it.copy(selectedMode = mode) }
        val live = MockSessionController.sessionState.value
        if (live.status == SessionStatus.ACTIVE || live.status == SessionStatus.PAUSED) {
            if (mode == SimulationMode.STATIC || mode == SimulationMode.JOYSTICK) {
                MockSessionController.switchModeWhileActive(app, mode)
            }
        }
    }

    fun onMapTargetChanged(lat: Double, lng: Double, fromUserPan: Boolean) {
        if (!fromUserPan) return
        val current = localState.value
        val dist = GeoMath.haversineMeters(current.selectedLat, current.selectedLng, lat, lng)
        if (dist < 1.5) return

        hasUserMovedTarget = true
        localState.update {
            it.copy(
                selectedLat = lat,
                selectedLng = lng,
                selectedLabel = GeoMath.formatCoord(lat, lng, 5)
            )
        }
        scheduleLastCoordSave(lat, lng)
        scheduleReverseGeocode(lat, lng)
    }

    fun onMapTapped(lat: Double, lng: Double) {
        val current = localState.value
        if (current.selectedMode == SimulationMode.ROUTE) {
            val live = MockSessionController.sessionState.value
            val isLiveRoute = (live.status == SessionStatus.ACTIVE || live.status == SessionStatus.PAUSED) &&
                live.mode == SimulationMode.ROUTE
            if (isLiveRoute) {
                _events.tryEmit(UiEvent.ShowMessage(app.getString(R.string.msg_stop_route_to_edit)))
                return
            }
            appendDraftWaypoint(LatLngPoint(lat, lng))
        } else {
            hasUserMovedTarget = true
            localState.update {
                it.copy(
                    selectedLat = lat,
                    selectedLng = lng,
                    selectedLabel = GeoMath.formatCoord(lat, lng, 5),
                    cameraRequest = MapCameraRequest(lat, lng)
                )
            }
            scheduleReverseGeocode(lat, lng)
            scheduleLastCoordSave(lat, lng)
        }
    }

    fun onCameraRequestHandled() {
        localState.update { it.copy(cameraRequest = null) }
    }

    fun onSearchQueryChanged(query: String) {
        localState.update { it.copy(searchQuery = query, searchError = null) }
        searchJob?.cancel()
        if (query.trim().length < 2) {
            localState.update { it.copy(searchResults = emptyList(), isSearching = false) }
            return
        }

        // Resolve pasted coordinates / GR immediately without hitting Nominatim
        GeoMath.parseCoordinates(query)?.let { point ->
            val formatted = GeoMath.formatCoord(point.latitude, point.longitude, 6)
            localState.update {
                it.copy(
                    searchResults = listOf(
                        SearchResult(
                            displayName = formatted,
                            shortTitle = formatted,
                            subtitle = app.getString(R.string.search_exact_coords_subtitle),
                            latitude = point.latitude,
                            longitude = point.longitude
                        )
                    ),
                    isSearching = false,
                    searchError = null
                )
            }
            return
        }

        searchJob = viewModelScope.launch {
            delay(450L)
            localState.update { it.copy(isSearching = true, searchError = null) }
            val result = geocodingRepo.search(query)
            result.fold(
                onSuccess = { list ->
                    localState.update {
                        it.copy(
                            searchResults = list,
                            isSearching = false,
                            searchError = if (list.isEmpty()) app.getString(R.string.search_no_matches) else null
                        )
                    }
                },
                onFailure = {
                    localState.update {
                        it.copy(
                            searchResults = emptyList(),
                            isSearching = false,
                            searchError = app.getString(R.string.search_unavailable)
                        )
                    }
                }
            )
        }
    }

    fun submitSearch() {
        val current = localState.value
        val direct = GeoMath.parseCoordinates(current.searchQuery)
        if (direct != null) {
            val formatted = GeoMath.formatCoord(direct.latitude, direct.longitude, 6)
            selectSearchResult(
                SearchResult(
                    displayName = formatted,
                    shortTitle = formatted,
                    subtitle = app.getString(R.string.search_exact_coords_subtitle),
                    latitude = direct.latitude,
                    longitude = direct.longitude
                )
            )
            return
        }
        if (current.searchResults.size == 1) {
            selectSearchResult(current.searchResults.first())
        }
    }

    fun selectSearchResult(item: SearchResult) {
        searchJob?.cancel()
        reverseGeocodeJob?.cancel()
        hasUserMovedTarget = true
        localState.update {
            it.copy(
                selectedLat = item.latitude,
                selectedLng = item.longitude,
                selectedLabel = item.shortTitle,
                isReverseGeocoding = false,
                searchQuery = "",
                searchResults = emptyList(),
                isSearching = false,
                searchError = null,
                cameraRequest = MapCameraRequest(item.latitude, item.longitude, zoom = 17.0)
            )
        }
        scheduleLastCoordSave(item.latitude, item.longitude)
    }

    fun clearSearch() {
        searchJob?.cancel()
        localState.update {
            it.copy(searchQuery = "", searchResults = emptyList(), isSearching = false, searchError = null)
        }
    }

    // Joystick Controls
    fun updateJoystickSpeed(speedKmh: Float) {
        val clamped = clampSpeedKmh(speedKmh)
        localState.update { it.copy(joystickSpeedKmh = clamped) }
        MockSessionController.updateSpeed(clamped)
    }

    fun updateJoystickVector(headingDeg: Float, intensity: Float) {
        MockSessionController.updateJoystickVector(headingDeg, intensity)
    }

    fun toggleCruiseLock() {
        val next = !MockSessionController.sessionState.value.cruiseLocked
        MockSessionController.setCruiseLocked(next)
    }

    // Route Draft Controls
    fun appendDraftWaypoint(point: LatLngPoint) {
        val current = localState.value.draftWaypoints
        if (current.size >= SimulationLimits.MAX_ROUTE_WAYPOINTS) {
            _events.tryEmit(
                UiEvent.ShowMessage(app.getString(R.string.msg_max_waypoints, SimulationLimits.MAX_ROUTE_WAYPOINTS))
            )
            return
        }
        val next = current + point
        localState.update {
            it.copy(
                draftWaypoints = next,
                draftRoadPoints = emptyList(),
                routeIsFallback = false
            )
        }
        scheduleRouteFetch(debounceMs = 250L)
    }

    fun undoLastWaypoint() {
        val current = localState.value.draftWaypoints
        if (current.isEmpty()) return
        val next = current.dropLast(1)
        startRouteJob?.cancel()
        localState.update {
            it.copy(
                draftWaypoints = next,
                draftRoadPoints = emptyList(),
                routeIsFallback = false,
                isRoutingPath = false
            )
        }
        if (next.size >= 2) {
            scheduleRouteFetch(debounceMs = 200L)
        } else {
            routeFetchJob?.cancel()
        }
    }

    fun clearDraftWaypoints() {
        routeFetchJob?.cancel()
        startRouteJob?.cancel()
        localState.update {
            it.copy(
                draftWaypoints = emptyList(),
                draftRoadPoints = emptyList(),
                draftRouteName = "",
                isRoutingPath = false,
                routeIsFallback = false
            )
        }
    }

    fun updateDraftRouteSpeed(speedKmh: Float) {
        val clamped = clampSpeedKmh(speedKmh)
        localState.update { it.copy(draftRouteSpeedKmh = clamped) }
        if (MockSessionController.sessionState.value.mode == SimulationMode.ROUTE) {
            MockSessionController.updateSpeed(clamped)
        }
    }

    fun updateDraftLoopMode(mode: LoopMode) {
        val prev = localState.value.draftLoopMode
        localState.update { it.copy(draftLoopMode = mode) }
        MockSessionController.updateLoopMode(mode)
        val closeChanged = (prev == LoopMode.LOOP) != (mode == LoopMode.LOOP)
        if (closeChanged && localState.value.draftWaypoints.size >= 2 &&
            localState.value.draftRouteProfile != RouteProfile.STRAIGHT
        ) {
            localState.update { it.copy(draftRoadPoints = emptyList(), routeIsFallback = false) }
            scheduleRouteFetch(debounceMs = 150L)
        }
    }

    fun updateDraftRouteProfile(profile: RouteProfile) {
        if (localState.value.draftRouteProfile == profile) return
        localState.update {
            it.copy(
                draftRouteProfile = profile,
                draftRoadPoints = emptyList(),
                routeIsFallback = false,
                isRoutingPath = false
            )
        }
        if (localState.value.draftWaypoints.size >= 2) {
            scheduleRouteFetch(debounceMs = 0L)
        } else {
            routeFetchJob?.cancel()
        }
    }

    // Primary Spoofing Actions
    fun startPrimarySimulation(context: Context) {
        refreshSetupStatus()
        val readiness = localState.value.setupReadiness
        if (!readiness.isReadyToSpoof) {
            localState.update { it.copy(showSetupSheet = true) }
            return
        }
        maybePromptNotificationPermission(readiness)

        val state = localState.value
        when (state.selectedMode) {
            SimulationMode.STATIC -> {
                pendingHistory = PendingHistoryRecord(
                    state.selectedLabel,
                    state.selectedLat,
                    state.selectedLng,
                    SimulationMode.STATIC
                )
                MockSessionController.startStatic(
                    context = context,
                    latitude = state.selectedLat,
                    longitude = state.selectedLng,
                    label = state.selectedLabel
                )
            }

            SimulationMode.JOYSTICK -> {
                pendingHistory = PendingHistoryRecord(
                    state.selectedLabel,
                    state.selectedLat,
                    state.selectedLng,
                    SimulationMode.JOYSTICK
                )
                MockSessionController.startJoystick(
                    context = context,
                    latitude = state.selectedLat,
                    longitude = state.selectedLng,
                    label = state.selectedLabel,
                    speedKmh = state.joystickSpeedKmh
                )
            }

            SimulationMode.ROUTE -> {
                if (state.draftWaypoints.size < 2) {
                    _events.tryEmit(UiEvent.ShowMessage(app.getString(R.string.msg_route_need_two_start)))
                    return
                }
                val name = state.draftRouteName.ifBlank { "Route (${state.draftWaypoints.size} stops)" }
                launchResolvedRoute(
                    context = context,
                    routeId = null,
                    routeName = name,
                    stops = state.draftWaypoints,
                    precomputedPath = state.draftRoadPoints.takeIf { it.size >= 2 },
                    speedKmh = state.draftRouteSpeedKmh,
                    loopMode = state.draftLoopMode,
                    profile = state.draftRouteProfile
                )
            }
        }
    }

    fun pauseOrResumeSimulation(context: Context) {
        MockSessionController.togglePauseResume(context)
    }

    fun stopSimulation(context: Context) {
        MockSessionController.stop(context)
    }

    fun recenterOrLocateCurrent(context: Context) {
        val live = MockSessionController.sessionState.value
        if (live.status == SessionStatus.ACTIVE || live.status == SessionStatus.PAUSED) {
            localState.update {
                it.copy(cameraRequest = MapCameraRequest(live.currentLat, live.currentLng, zoom = 16.0))
            }
            return
        }
        if (!CurrentLocationProvider.hasLocationPermission(context)) {
            pendingLocateAfterPermission = true
            _events.tryEmit(UiEvent.RequestLocationPermission)
            return
        }
        locateCurrentPosition(context, showErrors = true)
    }

    fun onLocationPermissionResult(context: Context, granted: Boolean) {
        refreshSetupStatus()
        if (granted) {
            val explicitLocate = pendingLocateAfterPermission
            if (explicitLocate || localState.value.deviceLocation == null) {
                pendingLocateAfterPermission = false
                locateCurrentPosition(context, showErrors = explicitLocate)
            }
        } else if (pendingLocateAfterPermission) {
            pendingLocateAfterPermission = false
            _events.tryEmit(UiEvent.ShowMessage(app.getString(R.string.msg_location_permission_jump)))
        }
    }

    private fun locateCurrentPosition(context: Context, showErrors: Boolean) {
        locateJob?.cancel()
        locateJob = viewModelScope.launch {
            localState.update { it.copy(isLocatingUser = true) }
            when (val result = CurrentLocationProvider.fetchCurrentLocation(context)) {
                is CurrentLocationResult.Success -> {
                    val pt = result.point
                    val liveStatus = MockSessionController.sessionState.value.status
                    val skipTargetUpdate = !showErrors && (
                        hasUserMovedTarget ||
                            liveStatus == SessionStatus.ACTIVE ||
                            liveStatus == SessionStatus.PAUSED
                        )
                    if (skipTargetUpdate) {
                        localState.update { it.copy(isLocatingUser = false, deviceLocation = pt) }
                        return@launch
                    }
                    localState.update {
                        it.copy(
                            isLocatingUser = false,
                            deviceLocation = pt,
                            selectedLat = pt.latitude,
                            selectedLng = pt.longitude,
                            selectedLabel = GeoMath.formatCoord(pt.latitude, pt.longitude, 5),
                            cameraRequest = MapCameraRequest(pt.latitude, pt.longitude, zoom = 16.0)
                        )
                    }
                    scheduleLastCoordSave(pt.latitude, pt.longitude)
                    scheduleReverseGeocode(pt.latitude, pt.longitude)
                }
                CurrentLocationResult.LocationDisabled -> {
                    localState.update { it.copy(isLocatingUser = false) }
                    if (showErrors) {
                        _events.tryEmit(UiEvent.ShowMessage(app.getString(R.string.msg_turn_on_gps)))
                    }
                }
                CurrentLocationResult.PermissionDenied -> {
                    localState.update { it.copy(isLocatingUser = false) }
                    if (showErrors) {
                        pendingLocateAfterPermission = true
                        _events.tryEmit(UiEvent.RequestLocationPermission)
                    }
                }
                CurrentLocationResult.Unavailable -> {
                    localState.update { it.copy(isLocatingUser = false) }
                    if (showErrors) {
                        _events.tryEmit(UiEvent.ShowMessage(app.getString(R.string.msg_gps_unavailable)))
                    }
                }
            }
        }
    }

    fun dismissSimulationError() {
        MockSessionController.clearError()
    }

    // Persistence Actions (DC-01, DC-12)
    fun saveOrUpdateLocation(name: String, category: LocationCategory, altitudeMeters: Double) {
        val state = localState.value
        val editing = state.editingLocation
        val safeAlt = (altitudeMeters.takeIf { it.isFinite() } ?: 15.0)
            .coerceIn(0.0, SimulationLimits.MAX_ALTITUDE_METERS.toDouble())

        viewModelScope.launch {
            if (editing != null) {
                val finalName = name.trim().ifBlank { editing.name }
                locationRepo.updateLocation(
                    editing.copy(
                        name = finalName,
                        category = category,
                        altitude = safeAlt
                    )
                )
                localState.update { it.copy(showSaveLocationDialog = false, editingLocation = null) }
                _events.tryEmit(UiEvent.ShowMessage(app.getString(R.string.msg_updated_location, finalName)))
            } else {
                val finalName = name.trim().ifBlank { state.selectedLabel }
                locationRepo.saveLocation(
                    SavedLocation(
                        name = finalName,
                        address = state.selectedLabel,
                        latitude = state.selectedLat,
                        longitude = state.selectedLng,
                        category = category,
                        altitude = safeAlt
                    )
                )
                localState.update { it.copy(showSaveLocationDialog = false, editingLocation = null) }
                _events.tryEmit(UiEvent.ShowMessage(app.getString(R.string.msg_saved_favorite, finalName)))
            }
        }
    }

    fun promoteHistoryToFavorite(entry: HistoryEntry) {
        val alt = uiState.value.settings.altitudeMeters
        viewModelScope.launch {
            locationRepo.saveLocation(
                SavedLocation(
                    name = entry.label,
                    address = GeoMath.formatCoord(entry.latitude, entry.longitude, 5),
                    latitude = entry.latitude,
                    longitude = entry.longitude,
                    category = LocationCategory.FAVORITE,
                    altitude = alt
                )
            )
            _events.tryEmit(UiEvent.ShowMessage(app.getString(R.string.msg_added_favorite, entry.label)))
        }
    }

    fun deleteSavedLocation(item: SavedLocation) {
        viewModelScope.launch {
            locationRepo.deleteLocation(item.id)
            _events.tryEmit(
                UiEvent.ShowMessage(app.getString(R.string.msg_removed_location, item.name)) {
                    viewModelScope.launch { locationRepo.saveLocation(item.copy(id = 0)) }
                }
            )
        }
    }

    fun deleteHistoryEntry(id: Long) {
        viewModelScope.launch { locationRepo.deleteHistory(id) }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            locationRepo.clearHistory()
            _events.tryEmit(UiEvent.ShowMessage(app.getString(R.string.msg_history_cleared)))
        }
    }

    fun saveDraftRoute(name: String) {
        val points = localState.value.draftWaypoints
        if (points.size < 2) {
            _events.tryEmit(UiEvent.ShowMessage(app.getString(R.string.msg_route_need_two_save)))
            return
        }
        val finalName = name.trim().ifBlank { "Route (${points.size} stops)" }
        val activePath = localState.value.draftRoadPoints.takeIf { it.size >= 2 } ?: points
        val routedDistance = GeoMath.totalDistanceMeters(activePath)
        viewModelScope.launch {
            locationRepo.saveRoute(
                name = finalName,
                points = points,
                speedKmh = localState.value.draftRouteSpeedKmh,
                loopMode = localState.value.draftLoopMode,
                totalDistanceMeters = routedDistance
            )
            localState.update { it.copy(showSaveRouteDialog = false, draftRouteName = finalName) }
            _events.tryEmit(UiEvent.ShowMessage(app.getString(R.string.msg_saved_route, finalName)))
        }
    }

    fun deleteRoute(route: SavedRoute) {
        viewModelScope.launch {
            locationRepo.deleteRoute(route.id)
            _events.tryEmit(
                UiEvent.ShowMessage(app.getString(R.string.msg_deleted_route, route.name)) {
                    viewModelScope.launch {
                        locationRepo.saveRoute(
                            name = route.name,
                            points = route.waypoints.map { LatLngPoint(it.latitude, it.longitude) },
                            speedKmh = route.speedKmh,
                            loopMode = route.loopMode,
                            totalDistanceMeters = route.totalDistanceMeters
                        )
                    }
                }
            )
        }
    }

    fun loadLocationOntoMap(
        context: Context,
        latitude: Double,
        longitude: Double,
        label: String,
        altitudeMeters: Double? = null,
        autoStart: Boolean
    ) {
        reverseGeocodeJob?.cancel()
        hasUserMovedTarget = true
        localState.update {
            it.copy(
                selectedLat = latitude,
                selectedLng = longitude,
                selectedLabel = label,
                isReverseGeocoding = false,
                selectedMode = SimulationMode.STATIC,
                cameraRequest = MapCameraRequest(latitude, longitude, zoom = 16.0)
            )
        }
        scheduleLastCoordSave(latitude, longitude)
        _events.tryEmit(UiEvent.NavigateToMap)

        if (autoStart) {
            refreshSetupStatus()
            val readiness = localState.value.setupReadiness
            if (readiness.isReadyToSpoof) {
                maybePromptNotificationPermission(readiness)
                pendingHistory = PendingHistoryRecord(label, latitude, longitude, SimulationMode.STATIC)
                MockSessionController.startStatic(context, latitude, longitude, label, altitudeMeters)
            } else {
                localState.update { it.copy(showSetupSheet = true) }
            }
        }
    }

    fun loadRouteOntoMap(context: Context, route: SavedRoute, autoStart: Boolean) {
        val points = route.waypoints.map { LatLngPoint(it.latitude, it.longitude) }
        if (points.size < 2) return
        reverseGeocodeJob?.cancel()
        routeFetchJob?.cancel()
        startRouteJob?.cancel()
        hasUserMovedTarget = true
        val first = points.first()
        val profile = localState.value.draftRouteProfile
        localState.update {
            it.copy(
                selectedMode = SimulationMode.ROUTE,
                draftWaypoints = points,
                draftRoadPoints = emptyList(),
                isRoutingPath = false,
                routeIsFallback = false,
                draftRouteSpeedKmh = clampSpeedKmh(route.speedKmh),
                draftLoopMode = route.loopMode,
                draftRouteName = route.name,
                selectedLat = first.latitude,
                selectedLng = first.longitude,
                selectedLabel = route.name,
                isReverseGeocoding = false,
                cameraRequest = MapCameraRequest(first.latitude, first.longitude, zoom = 15.0)
            )
        }
        _events.tryEmit(UiEvent.NavigateToMap)

        if (autoStart) {
            refreshSetupStatus()
            val readiness = localState.value.setupReadiness
            if (readiness.isReadyToSpoof) {
                maybePromptNotificationPermission(readiness)
                launchResolvedRoute(
                    context = context,
                    routeId = route.id,
                    routeName = route.name,
                    stops = points,
                    precomputedPath = null,
                    speedKmh = clampSpeedKmh(route.speedKmh),
                    loopMode = route.loopMode,
                    profile = profile
                )
            } else {
                scheduleRouteFetch(debounceMs = 0L)
                localState.update { it.copy(showSetupSheet = true) }
            }
        } else {
            scheduleRouteFetch(debounceMs = 0L)
        }
    }

    fun startNewRouteDraft() {
        routeFetchJob?.cancel()
        startRouteJob?.cancel()
        val live = MockSessionController.sessionState.value
        val stoppedLiveRoute = (live.status == SessionStatus.ACTIVE || live.status == SessionStatus.PAUSED) &&
            live.mode == SimulationMode.ROUTE
        if (stoppedLiveRoute) {
            MockSessionController.stop(app)
        }
        localState.update {
            it.copy(
                selectedMode = SimulationMode.ROUTE,
                draftWaypoints = emptyList(),
                draftRoadPoints = emptyList(),
                draftRouteName = "",
                isRoutingPath = false,
                routeIsFallback = false
            )
        }
        _events.tryEmit(UiEvent.NavigateToMap)
        _events.tryEmit(
            UiEvent.ShowMessage(
                app.getString(
                    if (stoppedLiveRoute) R.string.msg_stopped_route_new_draft else R.string.msg_tap_map_waypoints
                )
            )
        )
    }

    private fun scheduleRouteFetch(debounceMs: Long) {
        routeFetchJob?.cancel()
        val snapshot = localState.value
        val stops = snapshot.draftWaypoints
        val profile = snapshot.draftRouteProfile
        val closeLoop = snapshot.draftLoopMode == LoopMode.LOOP
        if (stops.size < 2) {
            localState.update {
                it.copy(draftRoadPoints = emptyList(), isRoutingPath = false, routeIsFallback = false)
            }
            return
        }
        if (profile == RouteProfile.STRAIGHT) {
            localState.update {
                it.copy(draftRoadPoints = stops, isRoutingPath = false, routeIsFallback = false)
            }
            return
        }

        routeFetchJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            localState.update { it.copy(isRoutingPath = true, routeIsFallback = false) }
            val result = routingRepo.fetchRoadRoute(stops, profile, closeLoop = closeLoop)
            val current = localState.value
            if (current.draftWaypoints != stops ||
                current.draftRouteProfile != profile ||
                (current.draftLoopMode == LoopMode.LOOP) != closeLoop
            ) {
                return@launch
            }
            localState.update {
                it.copy(
                    draftRoadPoints = result.points,
                    isRoutingPath = false,
                    routeIsFallback = !result.isRoadSnapped
                )
            }
        }
    }

    private fun launchResolvedRoute(
        context: Context,
        routeId: Long?,
        routeName: String,
        stops: List<LatLngPoint>,
        precomputedPath: List<LatLngPoint>?,
        speedKmh: Float,
        loopMode: LoopMode,
        profile: RouteProfile
    ) {
        startRouteJob?.cancel()
        val first = stops.first()
        if (precomputedPath != null && precomputedPath.size >= 2) {
            pendingHistory = PendingHistoryRecord(routeName, first.latitude, first.longitude, SimulationMode.ROUTE)
            MockSessionController.startRoute(
                context = context,
                routeId = routeId,
                routeName = routeName,
                waypoints = precomputedPath,
                speedKmh = speedKmh,
                loopMode = loopMode,
                stops = stops
            )
            return
        }

        if (profile == RouteProfile.STRAIGHT) {
            pendingHistory = PendingHistoryRecord(routeName, first.latitude, first.longitude, SimulationMode.ROUTE)
            MockSessionController.startRoute(
                context = context,
                routeId = routeId,
                routeName = routeName,
                waypoints = stops,
                speedKmh = speedKmh,
                loopMode = loopMode,
                stops = stops
            )
            return
        }

        startRouteJob = viewModelScope.launch {
            localState.update { it.copy(isRoutingPath = true, routeIsFallback = false) }
            val closeLoop = loopMode == LoopMode.LOOP
            val result = routingRepo.fetchRoadRoute(stops, profile, closeLoop = closeLoop)
            if (localState.value.draftWaypoints == stops && localState.value.draftRouteProfile == profile) {
                localState.update {
                    it.copy(
                        draftRoadPoints = result.points,
                        isRoutingPath = false,
                        routeIsFallback = !result.isRoadSnapped
                    )
                }
            } else {
                localState.update { it.copy(isRoutingPath = false) }
            }
            if (!result.isRoadSnapped) {
                _events.tryEmit(UiEvent.ShowMessage(app.getString(R.string.msg_route_direct_fallback)))
            }
            pendingHistory = PendingHistoryRecord(routeName, first.latitude, first.longitude, SimulationMode.ROUTE)
            MockSessionController.startRoute(
                context = context,
                routeId = routeId,
                routeName = routeName,
                waypoints = result.points,
                speedKmh = speedKmh,
                loopMode = loopMode,
                stops = stops
            )
        }
    }

    // Settings
    fun toggleMapStyle() {
        viewModelScope.launch {
            val entries = MapTileStyle.entries
            var nextStyle = MapTileStyle.STANDARD
            preferencesStore.updateSettings { s ->
                val nextIndex = (entries.indexOf(s.mapStyle) + 1) % entries.size
                nextStyle = entries[nextIndex]
                s.copy(mapStyle = nextStyle)
            }
            _events.tryEmit(UiEvent.ShowMessage(app.getString(R.string.msg_map_style, nextStyle.label)))
        }
    }

    fun updateSettings(transform: (SimulationSettings) -> SimulationSettings) {
        viewModelScope.launch {
            preferencesStore.updateSettings(transform)
        }
    }

    private fun maybePromptNotificationPermission(readiness: SetupReadiness) {
        if (!readiness.hasNotificationPermission && !hasPromptedNotifications) {
            hasPromptedNotifications = true
            _events.tryEmit(UiEvent.RequestNotificationPermission)
        }
    }

    // PERF-03 fix: debounce DataStore writes so rapid pans coalesce into a single disk write
    private fun scheduleLastCoordSave(lat: Double, lng: Double) {
        saveCoordJob?.cancel()
        saveCoordJob = viewModelScope.launch {
            delay(800L)
            preferencesStore.saveLastCoordinate(lat, lng)
        }
    }

    private fun scheduleReverseGeocode(lat: Double, lng: Double) {
        reverseGeocodeJob?.cancel()
        reverseGeocodeJob = viewModelScope.launch {
            if (!preferencesStore.settingsFlow.first().enableReverseGeocoding) {
                localState.update {
                    it.copy(isReverseGeocoding = false, selectedLabel = GeoMath.formatCoord(lat, lng, 5))
                }
                return@launch
            }
            delay(900L)
            if (!preferencesStore.settingsFlow.first().enableReverseGeocoding) {
                localState.update {
                    it.copy(isReverseGeocoding = false, selectedLabel = GeoMath.formatCoord(lat, lng, 5))
                }
                return@launch
            }
            localState.update { it.copy(isReverseGeocoding = true) }
            val resolved = geocodingRepo.reverseGeocode(lat, lng)
            localState.update {
                it.copy(
                    isReverseGeocoding = false,
                    selectedLabel = resolved ?: GeoMath.formatCoord(lat, lng, 5)
                )
            }
        }
    }
}
