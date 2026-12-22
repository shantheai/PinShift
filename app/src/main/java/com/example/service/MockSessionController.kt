package com.example.service

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.data.model.LatLngPoint
import com.example.data.model.LiveSessionState
import com.example.data.model.LoopMode
import com.example.data.model.SessionStatus
import com.example.data.model.SimulationMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object MockSessionController {

    private val _sessionState = MutableStateFlow(LiveSessionState())
    val sessionState: StateFlow<LiveSessionState> = _sessionState.asStateFlow()

    // Live steering inputs read by the service loop
    @Volatile
    var joystickHeadingDeg: Float = 0f

    @Volatile
    var joystickIntensity: Float = 0f

    @Volatile
    var joystickCruiseLocked: Boolean = false

    @Volatile
    var configuredSpeedKmh: Float = 12f

    @Volatile
    var activeLoopMode: LoopMode = LoopMode.LOOP

    @Volatile
    var pendingJumpWaypointIndex: Int? = null

    fun updateState(transform: (LiveSessionState) -> LiveSessionState) {
        _sessionState.update(transform)
    }

    fun updateJoystickVector(headingDeg: Float, intensity: Float) {
        val clamped = intensity.coerceIn(0f, 1f)
        joystickHeadingDeg = ((headingDeg % 360f) + 360f) % 360f
        joystickIntensity = clamped
        _sessionState.update {
            it.copy(
                joystickHeadingDeg = joystickHeadingDeg,
                joystickIntensity = clamped
            )
        }
    }

    fun setCruiseLocked(locked: Boolean) {
        joystickCruiseLocked = locked
        if (!locked) {
            joystickIntensity = 0f
        }
        _sessionState.update {
            it.copy(
                cruiseLocked = locked,
                joystickIntensity = if (locked) it.joystickIntensity else 0f
            )
        }
    }

    fun updateSpeed(speedKmh: Float) {
        val clamped = speedKmh.coerceIn(1f, 150f)
        configuredSpeedKmh = clamped
        _sessionState.update { it.copy(speedKmh = clamped) }
    }

    fun updateLoopMode(loopMode: LoopMode) {
        activeLoopMode = loopMode
        _sessionState.update { it.copy(loopMode = loopMode) }
    }

    fun requestJumpToWaypoint(index: Int) {
        pendingJumpWaypointIndex = index
    }

    fun clearError() {
        _sessionState.update {
            if (it.status == SessionStatus.ERROR) {
                it.copy(status = SessionStatus.IDLE, errorMessage = null)
            } else {
                it.copy(errorMessage = null)
            }
        }
    }

    fun startStatic(
        context: Context,
        latitude: Double,
        longitude: Double,
        label: String
    ) {
        val intent = Intent(context, MockLocationService::class.java).apply {
            action = MockLocationService.ACTION_START_STATIC
            putExtra(MockLocationService.EXTRA_LAT, latitude)
            putExtra(MockLocationService.EXTRA_LNG, longitude)
            putExtra(MockLocationService.EXTRA_LABEL, label)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun startJoystick(
        context: Context,
        latitude: Double,
        longitude: Double,
        label: String,
        speedKmh: Float
    ) {
        configuredSpeedKmh = speedKmh.coerceIn(1f, 150f)
        val intent = Intent(context, MockLocationService::class.java).apply {
            action = MockLocationService.ACTION_START_JOYSTICK
            putExtra(MockLocationService.EXTRA_LAT, latitude)
            putExtra(MockLocationService.EXTRA_LNG, longitude)
            putExtra(MockLocationService.EXTRA_LABEL, label)
            putExtra(MockLocationService.EXTRA_SPEED_KMH, configuredSpeedKmh)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun startRoute(
        context: Context,
        routeId: Long?,
        routeName: String,
        waypoints: List<LatLngPoint>,
        speedKmh: Float,
        loopMode: LoopMode
    ) {
        if (waypoints.size < 2) return
        configuredSpeedKmh = speedKmh.coerceIn(1f, 150f)
        activeLoopMode = loopMode
        val lats = waypoints.map { it.latitude }.toDoubleArray()
        val lngs = waypoints.map { it.longitude }.toDoubleArray()
        val intent = Intent(context, MockLocationService::class.java).apply {
            action = MockLocationService.ACTION_START_ROUTE
            putExtra(MockLocationService.EXTRA_ROUTE_ID, routeId ?: -1L)
            putExtra(MockLocationService.EXTRA_ROUTE_NAME, routeName)
            putExtra(MockLocationService.EXTRA_ROUTE_LATS, lats)
            putExtra(MockLocationService.EXTRA_ROUTE_LNGS, lngs)
            putExtra(MockLocationService.EXTRA_SPEED_KMH, configuredSpeedKmh)
            putExtra(MockLocationService.EXTRA_LOOP_MODE, loopMode.name)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun togglePauseResume(context: Context) {
        val current = _sessionState.value.status
        if (current != SessionStatus.ACTIVE && current != SessionStatus.PAUSED) return
        val intent = Intent(context, MockLocationService::class.java).apply {
            action = MockLocationService.ACTION_PAUSE_RESUME
        }
        context.startService(intent)
    }

    fun stop(context: Context) {
        joystickIntensity = 0f
        joystickCruiseLocked = false
        val intent = Intent(context, MockLocationService::class.java).apply {
            action = MockLocationService.ACTION_STOP
        }
        context.startService(intent)
    }

    fun switchModeWhileActive(context: Context, targetMode: SimulationMode) {
        val state = _sessionState.value
        if (state.status != SessionStatus.ACTIVE && state.status != SessionStatus.PAUSED) return
        when (targetMode) {
            SimulationMode.STATIC -> startStatic(
                context,
                state.currentLat,
                state.currentLng,
                state.label
            )
            SimulationMode.JOYSTICK -> startJoystick(
                context,
                state.currentLat,
                state.currentLng,
                state.label,
                configuredSpeedKmh
            )
            SimulationMode.ROUTE -> {
                if (state.routeWaypoints.size >= 2) {
                    startRoute(
                        context,
                        state.activeRouteId,
                        state.activeRouteName,
                        state.routeWaypoints,
                        configuredSpeedKmh,
                        activeLoopMode
                    )
                }
            }
        }
    }
}
