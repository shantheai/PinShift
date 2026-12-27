package com.example.data.model

import com.example.util.SimulationLimits

enum class SimulationMode(val label: String) {
    STATIC("Static"),
    JOYSTICK("Joystick"),
    ROUTE("Route")
}

enum class LoopMode(val label: String) {
    ONE_WAY("One-Way"),
    LOOP("Loop"),
    PING_PONG("Ping-Pong")
}

enum class RouteProfile(val label: String, val osrmProfilePath: String) {
    DRIVING("Drive", "routed-car"),
    CYCLING("Cycle", "routed-bike"),
    WALKING("Walk", "routed-foot"),
    STRAIGHT("Direct", "")
}

enum class MapTileStyle(val label: String, val attribution: String) {
    STANDARD("Vector Map", "© OpenFreeMap • © OpenStreetMap"),
    STREET("Detailed Street", "© OpenFreeMap • © OpenStreetMap"),
    SATELLITE("Satellite Hybrid", "Esri, Maxar • © OpenStreetMap"),
    DARK("Dark Vector", "© OpenFreeMap • © OpenStreetMap")
}

enum class LocationCategory(val label: String) {
    FAVORITE("Favorite"),
    HOME("Home"),
    WORK("Work"),
    TRAVEL("Travel"),
    CUSTOM("Custom")
}

enum class SessionStatus {
    IDLE,
    ACTIVE,
    PAUSED,
    ERROR
}

data class LatLngPoint(
    val latitude: Double,
    val longitude: Double
)

data class JoystickVector(
    val headingDeg: Float = 0f,
    val intensity: Float = 0f
)

data class SavedLocation(
    val id: Long = 0,
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val category: LocationCategory = LocationCategory.FAVORITE,
    val altitude: Double = 15.0,
    val createdAt: Long = System.currentTimeMillis()
)

data class HistoryEntry(
    val id: Long = 0,
    val label: String,
    val latitude: Double,
    val longitude: Double,
    val modeUsed: SimulationMode,
    val startedAt: Long = System.currentTimeMillis()
)

data class RouteWaypoint(
    val latitude: Double,
    val longitude: Double,
    val orderIndex: Int
)

data class SavedRoute(
    val id: Long = 0,
    val name: String,
    val speedKmh: Float = 18f,
    val loopMode: LoopMode = LoopMode.LOOP,
    val totalDistanceMeters: Double = 0.0,
    val waypoints: List<RouteWaypoint> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)

data class SimulationSettings(
    val mapStyle: MapTileStyle = MapTileStyle.STANDARD,
    val updateIntervalMs: Long = 1000L,
    val accuracyMeters: Float = 4.5f,
    val altitudeMeters: Double = 15.0,
    val enableDrift: Boolean = true,
    val driftRadiusMeters: Float = 2.5f,
    val defaultSpeedKmh: Float = 12f,
    val enableReverseGeocoding: Boolean = true
)

data class LiveSessionState(
    val status: SessionStatus = SessionStatus.IDLE,
    val mode: SimulationMode = SimulationMode.STATIC,
    val currentLat: Double = 40.7580,
    val currentLng: Double = -73.9855,
    val label: String = "Times Square, New York",
    val bearing: Float = 0f,
    val speedKmh: Float = 0f,
    val accuracyMeters: Float = 4.5f,
    val altitudeMeters: Double = 15.0,
    val activeRouteId: Long? = null,
    val activeRouteName: String = "",
    val routeWaypoints: List<LatLngPoint> = emptyList(),
    val routeStops: List<LatLngPoint> = emptyList(),
    val routeIndex: Int = 0,
    val routeProgress: Float = 0f,
    val routeDistanceCoveredMeters: Double = 0.0,
    val routeTotalDistanceMeters: Double = 0.0,
    val loopMode: LoopMode = LoopMode.LOOP,
    val elapsedSeconds: Long = 0L,
    val joystickHeadingDeg: Float = 0f,
    val joystickIntensity: Float = 0f,
    val cruiseLocked: Boolean = false,
    val errorMessage: String? = null
)

data class SearchResult(
    val displayName: String,
    val shortTitle: String,
    val subtitle: String,
    val latitude: Double,
    val longitude: Double
)

data class SetupReadiness(
    val hasLocationPermission: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val isMockLocationAppSelected: Boolean = false
) {
    val isReadyToSpoof: Boolean
        get() = hasLocationPermission && isMockLocationAppSelected
}

fun clampSpeedKmh(value: Float): Float =
    (value.takeIf { it.isFinite() } ?: SimulationLimits.MIN_SPEED_KMH)
        .coerceIn(SimulationLimits.MIN_SPEED_KMH, SimulationLimits.MAX_SPEED_KMH)
