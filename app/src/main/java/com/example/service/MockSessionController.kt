package com.example.service

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.data.model.JoystickVector
import com.example.data.model.LatLngPoint
import com.example.data.model.LiveSessionState
import com.example.data.model.LoopMode
import com.example.data.model.SessionStatus
import com.example.data.model.SimulationMode
import com.example.data.model.clampSpeedKmh
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicReference

object MockSessionController {

    private val _sessionState = MutableStateFlow(LiveSessionState())
    val sessionState: StateFlow<LiveSessionState> = _sessionState.asStateFlow()

    // BUG-09 fix: atomic snapshot replaces separate volatile heading/intensity fields
    private val _joystickVector = AtomicReference(JoystickVector())
    val joystickVector: JoystickVector
        get() = _joystickVector.get()

    // BUG-08 fix: pass route waypoints in-process instead of through Binder extras
    @Volatile
    var pendingRouteWaypoints: List<LatLngPoint> = emptyList()
        private set

    @Volatile
    var pendingRouteStops: List<LatLngPoint> = emptyList()
        private set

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
        val safeHeading = headingDeg.takeIf { it.isFinite() } ?: 0f
        val safeIntensity = intensity.takeIf { it.isFinite() } ?: 0f
        val next = JoystickVector(
            headingDeg = ((safeHeading % 360f) + 360f) % 360f,
            intensity = safeIntensity.coerceIn(0f, 1f)
        )
        _joystickVector.set(next)
        _sessionState.update {
            it.copy(
                joystickHeadingDeg = next.headingDeg,
                joystickIntensity = next.intensity
            )
        }
    }

    fun resetJoystickVector() {
        val current = _joystickVector.get()
        val cleared = JoystickVector(headingDeg = current.headingDeg, intensity = 0f)
        _joystickVector.set(cleared)
        _sessionState.update {
            it.copy(joystickIntensity = 0f, cruiseLocked = false)
        }
    }

    fun setCruiseLocked(locked: Boolean) {
        if (!locked) {
            resetJoystickVector()
            return
        }
        _sessionState.update { it.copy(cruiseLocked = true) }
    }

    fun updateSpeed(speedKmh: Float) {
        val clamped = clampSpeedKmh(speedKmh)
        configuredSpeedKmh = clamped
        _sessionState.update {
            if (it.status == SessionStatus.ACTIVE && it.mode == SimulationMode.ROUTE) {
                it.copy(speedKmh = clamped)
            } else {
                it
            }
        }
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
        label: String,
        altitudeMeters: Double? = null,
        preserveTimerAndPause: Boolean = false
    ) {
        val intent = Intent(context, MockLocationService::class.java).apply {
            action = MockLocationService.ACTION_START_STATIC
            putExtra(MockLocationService.EXTRA_LAT, latitude)
            putExtra(MockLocationService.EXTRA_LNG, longitude)
            putExtra(MockLocationService.EXTRA_LABEL, label)
            putExtra(MockLocationService.EXTRA_PRESERVE_SESSION, preserveTimerAndPause)
            altitudeMeters?.let { putExtra(MockLocationService.EXTRA_ALTITUDE, it) }
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun startJoystick(
        context: Context,
        latitude: Double,
        longitude: Double,
        label: String,
        speedKmh: Float,
        preserveTimerAndPause: Boolean = false
    ) {
        configuredSpeedKmh = clampSpeedKmh(speedKmh)
        val intent = Intent(context, MockLocationService::class.java).apply {
            action = MockLocationService.ACTION_START_JOYSTICK
            putExtra(MockLocationService.EXTRA_LAT, latitude)
            putExtra(MockLocationService.EXTRA_LNG, longitude)
            putExtra(MockLocationService.EXTRA_LABEL, label)
            putExtra(MockLocationService.EXTRA_SPEED_KMH, configuredSpeedKmh)
            putExtra(MockLocationService.EXTRA_PRESERVE_SESSION, preserveTimerAndPause)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun startRoute(
        context: Context,
        routeId: Long?,
        routeName: String,
        waypoints: List<LatLngPoint>,
        speedKmh: Float,
        loopMode: LoopMode,
        preserveTimerAndPause: Boolean = false,
        stops: List<LatLngPoint> = waypoints
    ) {
        if (waypoints.size < 2) {
            _sessionState.update {
                it.copy(
                    status = SessionStatus.ERROR,
                    errorMessage = "A route requires at least 2 waypoints."
                )
            }
            return
        }
        configuredSpeedKmh = clampSpeedKmh(speedKmh)
        activeLoopMode = loopMode
        pendingRouteWaypoints = waypoints.toList()
        pendingRouteStops = stops.toList()
        val intent = Intent(context, MockLocationService::class.java).apply {
            action = MockLocationService.ACTION_START_ROUTE
            putExtra(MockLocationService.EXTRA_ROUTE_ID, routeId ?: -1L)
            putExtra(MockLocationService.EXTRA_ROUTE_NAME, routeName)
            putExtra(MockLocationService.EXTRA_SPEED_KMH, configuredSpeedKmh)
            putExtra(MockLocationService.EXTRA_LOOP_MODE, loopMode.name)
            putExtra(MockLocationService.EXTRA_PRESERVE_SESSION, preserveTimerAndPause)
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
        resetJoystickVector()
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
                context = context,
                latitude = state.currentLat,
                longitude = state.currentLng,
                label = state.label,
                preserveTimerAndPause = true
            )
            SimulationMode.JOYSTICK -> startJoystick(
                context = context,
                latitude = state.currentLat,
                longitude = state.currentLng,
                label = state.label,
                speedKmh = configuredSpeedKmh,
                preserveTimerAndPause = true
            )
            SimulationMode.ROUTE -> {
                if (state.routeWaypoints.size >= 2) {
                    startRoute(
                        context = context,
                        routeId = state.activeRouteId,
                        routeName = state.activeRouteName,
                        waypoints = state.routeWaypoints,
                        speedKmh = configuredSpeedKmh,
                        loopMode = activeLoopMode,
                        preserveTimerAndPause = true,
                        stops = state.routeStops.ifEmpty { state.routeWaypoints }
                    )
                }
            }
        }
    }
}
