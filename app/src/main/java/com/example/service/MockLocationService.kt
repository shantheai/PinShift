package com.example.service

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import com.example.BuildConfig
import com.example.PinShiftApp
import com.example.R
import com.example.data.model.LatLngPoint
import com.example.data.model.LoopMode
import com.example.data.model.SessionStatus
import com.example.data.model.SimulationMode
import com.example.data.model.SimulationSettings
import com.example.data.model.clampSpeedKmh
import com.example.util.GeoMath
import com.example.util.SimulationLimits
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random

class MockLocationService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var injector: MockLocationInjector
    private lateinit var notificationController: MockNotificationController
    private var tickerJob: Job? = null

    private val isPaused = AtomicBoolean(false)
    private val isStopping = AtomicBoolean(false)

    @Volatile
    private var sessionStartElapsedMs = 0L

    @Volatile
    private var currentSettings = SimulationSettings()

    @Volatile
    private var altitudeOverrideMeters: Double? = null

    override fun onCreate() {
        super.onCreate()
        injector = MockLocationInjector(applicationContext)
        notificationController = MockNotificationController(applicationContext, isStopping)
        notificationController.createChannel()
        serviceScope.launch {
            (application as PinShiftApp).preferencesStore.settingsFlow.collect {
                currentSettings = it
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_STATIC -> {
                val lat = sanitizeLat(intent.getDoubleExtra(EXTRA_LAT, DEFAULT_LAT))
                val lng = sanitizeLng(intent.getDoubleExtra(EXTRA_LNG, DEFAULT_LNG))
                val label = intent.getStringExtra(EXTRA_LABEL) ?: GeoMath.formatCoord(lat, lng, 4)
                val preserve = intent.getBooleanExtra(EXTRA_PRESERVE_SESSION, false)
                altitudeOverrideMeters = if (intent.hasExtra(EXTRA_ALTITUDE)) {
                    intent.getDoubleExtra(EXTRA_ALTITUDE, currentSettings.altitudeMeters)
                        .takeIf { it.isFinite() }
                        ?.coerceIn(0.0, SimulationLimits.MAX_ALTITUDE_METERS.toDouble())
                } else null

                isStopping.set(false)
                if (!preserve) isPaused.set(false)
                val pausedNow = isPaused.get()
                if (!startForegroundSafe(
                        notificationController.build(
                            title = getString(
                                if (pausedNow) R.string.notif_title_paused else R.string.notif_title_active,
                                getString(R.string.mode_static)
                            ),
                            content = "$label • ${GeoMath.formatCoord(lat, lng, 4)}",
                            paused = pausedNow
                        )
                    )
                ) {
                    return START_NOT_STICKY
                }
                beginStaticSimulation(lat, lng, label, preserve)
            }

            ACTION_START_JOYSTICK -> {
                val lat = sanitizeLat(intent.getDoubleExtra(EXTRA_LAT, DEFAULT_LAT))
                val lng = sanitizeLng(intent.getDoubleExtra(EXTRA_LNG, DEFAULT_LNG))
                val label = intent.getStringExtra(EXTRA_LABEL) ?: GeoMath.formatCoord(lat, lng, 4)
                val speedKmh = intent.getFloatExtra(EXTRA_SPEED_KMH, MockSessionController.configuredSpeedKmh)
                    .takeIf { it.isFinite() }
                    ?: MockSessionController.configuredSpeedKmh
                val preserve = intent.getBooleanExtra(EXTRA_PRESERVE_SESSION, false)
                altitudeOverrideMeters = null

                isStopping.set(false)
                if (!preserve) isPaused.set(false)
                val pausedNow = isPaused.get()
                if (!startForegroundSafe(
                        notificationController.build(
                            title = getString(
                                if (pausedNow) R.string.notif_title_paused else R.string.notif_title_active,
                                getString(R.string.mode_joystick)
                            ),
                            content = "$label • ${GeoMath.formatCoord(lat, lng, 4)}",
                            paused = pausedNow
                        )
                    )
                ) {
                    return START_NOT_STICKY
                }
                beginJoystickSimulation(lat, lng, label, speedKmh, preserve)
            }

            ACTION_START_ROUTE -> {
                val routeId = intent.getLongExtra(EXTRA_ROUTE_ID, -1L).takeIf { it > 0L }
                val routeName = intent.getStringExtra(EXTRA_ROUTE_NAME) ?: getString(R.string.default_route_name)
                val speedKmh = intent.getFloatExtra(EXTRA_SPEED_KMH, MockSessionController.configuredSpeedKmh)
                    .takeIf { it.isFinite() }
                    ?: MockSessionController.configuredSpeedKmh
                val loopMode = intent.getStringExtra(EXTRA_LOOP_MODE)
                    ?.let { runCatching { LoopMode.valueOf(it) }.getOrNull() }
                    ?: LoopMode.LOOP
                val preserve = intent.getBooleanExtra(EXTRA_PRESERVE_SESSION, false)
                val points = MockSessionController.pendingRouteWaypoints.filter {
                    it.latitude.isFinite() && it.longitude.isFinite() &&
                        it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0
                }
                val stops = MockSessionController.pendingRouteStops.filter {
                    it.latitude.isFinite() && it.longitude.isFinite() &&
                        it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0
                }.ifEmpty { points }
                altitudeOverrideMeters = null

                isStopping.set(false)
                if (points.size < 2) {
                    if (startForegroundSafe(
                            notificationController.build(
                                title = getString(R.string.notif_title_active, getString(R.string.mode_route)),
                                content = routeName,
                                paused = false
                            )
                        )
                    ) {
                        failSession(getString(R.string.error_route_min_waypoints))
                    }
                    return START_NOT_STICKY
                }

                if (!preserve) isPaused.set(false)
                val pausedNow = isPaused.get()
                if (!startForegroundSafe(
                        notificationController.build(
                            title = getString(
                                if (pausedNow) R.string.notif_title_paused else R.string.notif_title_active,
                                getString(R.string.mode_route)
                            ),
                            content = "$routeName • ${stops.size} stops",
                            paused = pausedNow
                        )
                    )
                ) {
                    return START_NOT_STICKY
                }
                beginRouteSimulation(routeId, routeName, points, stops, speedKmh, loopMode, preserve)
            }

            ACTION_PAUSE_RESUME -> {
                if (isStopping.get()) return START_NOT_STICKY
                val currentStatus = MockSessionController.sessionState.value.status
                if (currentStatus != SessionStatus.ACTIVE && currentStatus != SessionStatus.PAUSED) {
                    return START_NOT_STICKY
                }
                val nowPaused = !isPaused.get()
                isPaused.set(nowPaused)
                MockSessionController.updateState {
                    it.copy(status = if (nowPaused) SessionStatus.PAUSED else SessionStatus.ACTIVE)
                }
                notificationController.updateNow(nowPaused)
            }

            ACTION_STOP -> {
                stopSimulationAndExit()
            }
        }
        return START_NOT_STICKY
    }

    private fun launchSimulation(
        preserveSession: Boolean,
        block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit
    ) {
        val previousJob = tickerJob
        if (!preserveSession || sessionStartElapsedMs == 0L) {
            isPaused.set(false)
            sessionStartElapsedMs = SystemClock.elapsedRealtime()
        }
        tickerJob = serviceScope.launch {
            previousJob?.cancelAndJoin()
            if (isStopping.get()) return@launch
            currentSettings = (application as PinShiftApp).preferencesStore.settingsFlow.first()
            val initResult = injector.initialize()
            if (isStopping.get() || !isActive) return@launch
            if (initResult is InjectionResult.Error) {
                failSession(initResult.message)
                return@launch
            }
            block()
        }
    }

    private fun beginStaticSimulation(
        lat: Double,
        lng: Double,
        label: String,
        preserveSession: Boolean
    ) {
        launchSimulation(preserveSession) {
            val alt = altitudeOverrideMeters ?: currentSettings.altitudeMeters
            val initialStatus = if (isPaused.get()) SessionStatus.PAUSED else SessionStatus.ACTIVE
            MockSessionController.updateState {
                it.copy(
                    status = initialStatus,
                    mode = SimulationMode.STATIC,
                    currentLat = lat,
                    currentLng = lng,
                    label = label,
                    speedKmh = 0f,
                    accuracyMeters = currentSettings.accuracyMeters,
                    altitudeMeters = alt,
                    elapsedSeconds = (SystemClock.elapsedRealtime() - sessionStartElapsedMs) / 1000L,
                    errorMessage = null
                )
            }
            notificationController.updateNow(isPaused.get())

            val watchdog = ProviderWatchdog()
            while (isActive && !isStopping.get()) {
                val intervalMs = currentSettings.updateIntervalMs
                    .coerceIn(SimulationLimits.MIN_INTERVAL_MS, SimulationLimits.MAX_INTERVAL_MS)
                val pausedNow = isPaused.get()
                val driftPoint = if (!pausedNow && currentSettings.enableDrift) {
                    val dist = Random.nextDouble(0.0, currentSettings.driftRadiusMeters.toDouble())
                    val bearing = Random.nextDouble(0.0, 360.0)
                    GeoMath.offsetPoint(lat, lng, dist, bearing)
                } else {
                    LatLngPoint(lat, lng)
                }

                val accuracy = jitterAccuracy(currentSettings.accuracyMeters)
                val res = injector.pushLocation(
                    latitude = driftPoint.latitude,
                    longitude = driftPoint.longitude,
                    altitudeMeters = alt,
                    accuracyMeters = accuracy,
                    bearingDeg = 0f,
                    speedMetersPerSec = 0f
                )
                if (!handlePushResult(res, watchdog)) return@launchSimulation
                if (isStopping.get() || !isActive) return@launchSimulation

                val elapsed = (SystemClock.elapsedRealtime() - sessionStartElapsedMs) / 1000L
                MockSessionController.updateState {
                    it.copy(
                        currentLat = driftPoint.latitude,
                        currentLng = driftPoint.longitude,
                        accuracyMeters = accuracy,
                        altitudeMeters = alt,
                        speedKmh = 0f,
                        elapsedSeconds = elapsed
                    )
                }
                notificationController.maybeRefresh(pausedNow)
                delay(intervalMs)
            }
        }
    }

    private fun beginJoystickSimulation(
        startLat: Double,
        startLng: Double,
        label: String,
        speedKmh: Float,
        preserveSession: Boolean
    ) {
        MockSessionController.configuredSpeedKmh = clampSpeedKmh(speedKmh)

        launchSimulation(preserveSession) {
            var lat = startLat
            var lng = startLng
            var lastTickMs = SystemClock.elapsedRealtime()
            val initialStatus = if (isPaused.get()) SessionStatus.PAUSED else SessionStatus.ACTIVE

            MockSessionController.updateState {
                it.copy(
                    status = initialStatus,
                    mode = SimulationMode.JOYSTICK,
                    currentLat = lat,
                    currentLng = lng,
                    label = label,
                    speedKmh = 0f,
                    accuracyMeters = currentSettings.accuracyMeters,
                    altitudeMeters = currentSettings.altitudeMeters,
                    elapsedSeconds = (SystemClock.elapsedRealtime() - sessionStartElapsedMs) / 1000L,
                    errorMessage = null
                )
            }
            notificationController.updateNow(isPaused.get())

            val watchdog = ProviderWatchdog()
            while (isActive && !isStopping.get()) {
                val nowTick = SystemClock.elapsedRealtime()
                val dtSec = ((nowTick - lastTickMs) / 1000.0).coerceIn(0.1, 2.5)
                lastTickMs = nowTick

                val vector = MockSessionController.joystickVector
                val pausedNow = isPaused.get()
                val isMoving = !pausedNow && vector.intensity > 0.05f
                val activeSpeedKmh = if (isMoving) {
                    MockSessionController.configuredSpeedKmh * vector.intensity
                } else {
                    0f
                }

                if (activeSpeedKmh > 0.1f) {
                    val speedMps = activeSpeedKmh / 3.6
                    val stepMeters = speedMps * dtSec
                    val next = GeoMath.offsetPoint(lat, lng, stepMeters, vector.headingDeg.toDouble())
                    lat = next.latitude
                    lng = next.longitude
                }

                val displayPoint = if (!isMoving && !pausedNow && currentSettings.enableDrift) {
                    GeoMath.offsetPoint(
                        lat,
                        lng,
                        Random.nextDouble(0.0, currentSettings.driftRadiusMeters.toDouble() * 0.6),
                        Random.nextDouble(0.0, 360.0)
                    )
                } else {
                    LatLngPoint(lat, lng)
                }

                val accuracy = jitterAccuracy(currentSettings.accuracyMeters)
                val res = injector.pushLocation(
                    latitude = displayPoint.latitude,
                    longitude = displayPoint.longitude,
                    altitudeMeters = currentSettings.altitudeMeters,
                    accuracyMeters = accuracy,
                    bearingDeg = vector.headingDeg,
                    speedMetersPerSec = (activeSpeedKmh / 3.6f)
                )
                if (!handlePushResult(res, watchdog)) return@launchSimulation
                if (isStopping.get() || !isActive) return@launchSimulation

                val elapsed = (SystemClock.elapsedRealtime() - sessionStartElapsedMs) / 1000L
                MockSessionController.updateState {
                    it.copy(
                        currentLat = displayPoint.latitude,
                        currentLng = displayPoint.longitude,
                        bearing = vector.headingDeg,
                        speedKmh = activeSpeedKmh,
                        accuracyMeters = accuracy,
                        altitudeMeters = currentSettings.altitudeMeters,
                        elapsedSeconds = elapsed
                    )
                }
                notificationController.maybeRefresh(pausedNow)
                val nextDelayMs = if (isMoving) 450L else if (pausedNow || !currentSettings.enableDrift) 1200L else 900L
                delay(nextDelayMs)
            }
        }
    }

    private fun beginRouteSimulation(
        routeId: Long?,
        routeName: String,
        points: List<LatLngPoint>,
        stops: List<LatLngPoint>,
        speedKmh: Float,
        initialLoopMode: LoopMode,
        preserveSession: Boolean
    ) {
        MockSessionController.configuredSpeedKmh = clampSpeedKmh(speedKmh)
        MockSessionController.activeLoopMode = initialLoopMode
        MockSessionController.pendingJumpWaypointIndex = null

        val walker = RouteWalker(points)

        launchSimulation(preserveSession) {
            var lastTickMs = SystemClock.elapsedRealtime()
            val pausedAtStart = isPaused.get()
            val initialStatus = if (pausedAtStart) SessionStatus.PAUSED else SessionStatus.ACTIVE

            MockSessionController.updateState {
                it.copy(
                    status = initialStatus,
                    mode = SimulationMode.ROUTE,
                    currentLat = points.first().latitude,
                    currentLng = points.first().longitude,
                    label = routeName,
                    activeRouteId = routeId,
                    activeRouteName = routeName,
                    routeWaypoints = points,
                    routeStops = stops,
                    routeIndex = 0,
                    routeProgress = 0f,
                    routeDistanceCoveredMeters = 0.0,
                    routeTotalDistanceMeters = walker.totalDistanceMeters,
                    loopMode = initialLoopMode,
                    speedKmh = if (pausedAtStart) 0f else MockSessionController.configuredSpeedKmh,
                    altitudeMeters = currentSettings.altitudeMeters,
                    elapsedSeconds = (SystemClock.elapsedRealtime() - sessionStartElapsedMs) / 1000L,
                    errorMessage = null
                )
            }
            notificationController.updateNow(pausedAtStart)

            val watchdog = ProviderWatchdog()
            while (isActive && !isStopping.get()) {
                val nowTick = SystemClock.elapsedRealtime()
                val dtSec = ((nowTick - lastTickMs) / 1000.0).coerceIn(0.1, 3.0)
                lastTickMs = nowTick

                MockSessionController.pendingJumpWaypointIndex?.let { jumpIdx ->
                    MockSessionController.pendingJumpWaypointIndex = null
                    walker.jumpTo(jumpIdx)
                }

                val loopMode = MockSessionController.activeLoopMode
                val pausedNow = isPaused.get()
                val isFinishedForMode = walker.finishedOneWay && loopMode == LoopMode.ONE_WAY
                val targetSpeedKmh = if (!pausedNow && !isFinishedForMode) {
                    MockSessionController.configuredSpeedKmh
                } else {
                    0f
                }

                val stepMeters = if (targetSpeedKmh > 0.1f) (targetSpeedKmh / 3.6) * dtSec else 0.0
                val result = walker.step(stepMeters, loopMode)

                val drifted = if (currentSettings.enableDrift && !pausedNow) {
                    GeoMath.offsetPoint(
                        result.position.latitude,
                        result.position.longitude,
                        Random.nextDouble(0.0, currentSettings.driftRadiusMeters.toDouble() * 0.4),
                        Random.nextDouble(0.0, 360.0)
                    )
                } else {
                    result.position
                }

                val effectiveSpeedKmh = if (result.finished) 0f else targetSpeedKmh
                val accuracy = jitterAccuracy(currentSettings.accuracyMeters)
                val res = injector.pushLocation(
                    latitude = drifted.latitude,
                    longitude = drifted.longitude,
                    altitudeMeters = currentSettings.altitudeMeters,
                    accuracyMeters = accuracy,
                    bearingDeg = result.bearingDeg,
                    speedMetersPerSec = (effectiveSpeedKmh / 3.6f)
                )
                if (!handlePushResult(res, watchdog)) return@launchSimulation
                if (isStopping.get() || !isActive) return@launchSimulation

                val elapsed = (SystemClock.elapsedRealtime() - sessionStartElapsedMs) / 1000L
                MockSessionController.updateState {
                    it.copy(
                        currentLat = drifted.latitude,
                        currentLng = drifted.longitude,
                        bearing = result.bearingDeg,
                        speedKmh = effectiveSpeedKmh,
                        accuracyMeters = accuracy,
                        altitudeMeters = currentSettings.altitudeMeters,
                        routeIndex = result.waypointIndex,
                        routeProgress = result.progress,
                        routeDistanceCoveredMeters = result.distanceCoveredMeters,
                        routeTotalDistanceMeters = walker.totalDistanceMeters,
                        loopMode = loopMode,
                        elapsedSeconds = elapsed
                    )
                }
                notificationController.maybeRefresh(pausedNow)
                delay(
                    currentSettings.updateIntervalMs
                        .coerceIn(SimulationLimits.MIN_INTERVAL_MS, SimulationLimits.MAX_INTERVAL_MS)
                )
            }
        }
    }

    private suspend fun handlePushResult(
        result: InjectionResult,
        watchdog: ProviderWatchdog
    ): Boolean {
        if (isStopping.get()) return false
        if (result !is InjectionResult.Error) {
            watchdog.reset()
            return true
        }
        if (result.isSecurityError) {
            failSession(result.message)
            return false
        }
        val count = watchdog.recordFailure()
        if (count == 1) {
            // Attempt one automatic provider re-registration if OS/Doze evicted the test provider
            val reinit = injector.initialize()
            if (isStopping.get()) return false
            if (reinit is InjectionResult.Error && reinit.isSecurityError) {
                failSession(reinit.message)
                return false
            }
        } else if (count >= MAX_CONSECUTIVE_PUSH_FAILURES) {
            failSession(result.message)
            return false
        }
        return true
    }

    private fun failSession(message: String) {
        isStopping.set(true)
        tickerJob?.cancel()
        injector.shutdown()
        isPaused.set(false)
        MockSessionController.resetJoystickVector()
        MockSessionController.updateState {
            it.copy(
                status = SessionStatus.ERROR,
                errorMessage = message,
                speedKmh = 0f,
                joystickIntensity = 0f,
                cruiseLocked = false
            )
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        notificationController.cancel()
        stopSelf()
    }

    private fun stopSimulationAndExit() {
        isStopping.set(true)
        tickerJob?.cancel()
        injector.shutdown()
        isPaused.set(false)
        sessionStartElapsedMs = 0L
        altitudeOverrideMeters = null
        MockSessionController.resetJoystickVector()
        MockSessionController.updateState {
            it.copy(
                status = SessionStatus.IDLE,
                speedKmh = 0f,
                joystickIntensity = 0f,
                cruiseLocked = false,
                errorMessage = null
            )
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        notificationController.cancel()
        stopSelf()
    }

    private fun jitterAccuracy(base: Float): Float {
        val safeBase = base.takeIf { it.isFinite() } ?: 4.5f
        val delta = Random.nextFloat() * 1.4f - 0.7f
        return (safeBase + delta).coerceIn(1.2f, 30f)
    }

    private fun sanitizeLat(value: Double): Double =
        value.takeIf { it.isFinite() }?.coerceIn(-90.0, 90.0) ?: DEFAULT_LAT

    private fun sanitizeLng(value: Double): Double =
        value.takeIf { it.isFinite() }?.coerceIn(-180.0, 180.0) ?: DEFAULT_LNG

    private fun startForegroundSafe(notification: Notification): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    MockNotificationController.NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } else {
                startForeground(MockNotificationController.NOTIFICATION_ID, notification)
            }
            true
        } catch (_: SecurityException) {
            failSession(getString(R.string.error_location_permission_service))
            false
        } catch (e: Exception) {
            failSession(getString(R.string.error_launch_service, e.localizedMessage.orEmpty()))
            false
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val status = MockSessionController.sessionState.value.status
        if (status != SessionStatus.ACTIVE && status != SessionStatus.PAUSED) {
            notificationController.cancel()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        isStopping.set(true)
        tickerJob?.cancel()
        injector.shutdown()
        notificationController.cancel()
        serviceScope.cancel()
        val currentStatus = MockSessionController.sessionState.value.status
        if (currentStatus == SessionStatus.ACTIVE || currentStatus == SessionStatus.PAUSED) {
            MockSessionController.resetJoystickVector()
            MockSessionController.updateState {
                if (it.status == SessionStatus.ACTIVE || it.status == SessionStatus.PAUSED) {
                    it.copy(
                        status = SessionStatus.IDLE,
                        speedKmh = 0f,
                        joystickIntensity = 0f,
                        cruiseLocked = false
                    )
                } else {
                    it
                }
            }
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private class ProviderWatchdog {
        var failures: Int = 0
            private set

        fun recordFailure(): Int {
            failures += 1
            return failures
        }

        fun reset() {
            failures = 0
        }
    }

    companion object {
        private const val DEFAULT_LAT = 40.7580
        private const val DEFAULT_LNG = -73.9855
        private const val MAX_CONSECUTIVE_PUSH_FAILURES = 3

        const val ACTION_START_STATIC = "${BuildConfig.APPLICATION_ID}.action.START_STATIC"
        const val ACTION_START_JOYSTICK = "${BuildConfig.APPLICATION_ID}.action.START_JOYSTICK"
        const val ACTION_START_ROUTE = "${BuildConfig.APPLICATION_ID}.action.START_ROUTE"
        const val ACTION_PAUSE_RESUME = "${BuildConfig.APPLICATION_ID}.action.PAUSE_RESUME"
        const val ACTION_STOP = "${BuildConfig.APPLICATION_ID}.action.STOP"

        const val EXTRA_LAT = "extra_lat"
        const val EXTRA_LNG = "extra_lng"
        const val EXTRA_LABEL = "extra_label"
        const val EXTRA_ALTITUDE = "extra_altitude"
        const val EXTRA_SPEED_KMH = "extra_speed_kmh"
        const val EXTRA_ROUTE_ID = "extra_route_id"
        const val EXTRA_ROUTE_NAME = "extra_route_name"
        const val EXTRA_LOOP_MODE = "extra_loop_mode"
        const val EXTRA_PRESERVE_SESSION = "extra_preserve_session"
    }
}
