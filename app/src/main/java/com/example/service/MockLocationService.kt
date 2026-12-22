package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.PinShiftApp
import com.example.R
import com.example.data.model.LatLngPoint
import com.example.data.model.LoopMode
import com.example.data.model.SessionStatus
import com.example.data.model.SimulationMode
import com.example.data.model.SimulationSettings
import com.example.util.GeoMath
import com.example.util.PinShiftIdentity
import com.example.util.SimulationLimits
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random

class MockLocationService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var injector: MockLocationInjector
    private var tickerJob: Job? = null

    // BUG-02 fix: AtomicBoolean guarantees thread visibility across main and worker dispatchers
    private val isPaused = AtomicBoolean(false)

    @Volatile
    private var sessionStartElapsedMs = 0L

    @Volatile
    private var lastNotificationUpdateMs = 0L

    @Volatile
    private var currentSettings = SimulationSettings()

    @Volatile
    private var altitudeOverrideMeters: Double? = null

    override fun onCreate() {
        super.onCreate()
        injector = MockLocationInjector(applicationContext)
        createNotificationChannel()
        serviceScope.launch {
            (application as PinShiftApp).preferencesStore.settingsFlow.collect {
                currentSettings = it
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_STATIC -> {
                val lat = intent.getDoubleExtra(EXTRA_LAT, 40.7580)
                val lng = intent.getDoubleExtra(EXTRA_LNG, -73.9855)
                val label = intent.getStringExtra(EXTRA_LABEL) ?: GeoMath.formatCoord(lat, lng, 4)
                val preserve = intent.getBooleanExtra(EXTRA_PRESERVE_SESSION, false)
                altitudeOverrideMeters = if (intent.hasExtra(EXTRA_ALTITUDE)) {
                    intent.getDoubleExtra(EXTRA_ALTITUDE, currentSettings.altitudeMeters)
                } else null

                if (!preserve) isPaused.set(false)
                val pausedNow = isPaused.get()
                if (!startForegroundSafe(
                    buildNotification(
                        title = getString(
                            if (pausedNow) R.string.notif_title_paused else R.string.notif_title_active,
                            getString(R.string.mode_static)
                        ),
                        content = "$label • ${GeoMath.formatCoord(lat, lng, 4)}",
                        paused = pausedNow
                    )
                )) {
                    return START_NOT_STICKY
                }
                beginStaticSimulation(lat, lng, label, preserve)
            }

            ACTION_START_JOYSTICK -> {
                val lat = intent.getDoubleExtra(EXTRA_LAT, 40.7580)
                val lng = intent.getDoubleExtra(EXTRA_LNG, -73.9855)
                val label = intent.getStringExtra(EXTRA_LABEL) ?: GeoMath.formatCoord(lat, lng, 4)
                val speedKmh = intent.getFloatExtra(EXTRA_SPEED_KMH, MockSessionController.configuredSpeedKmh)
                val preserve = intent.getBooleanExtra(EXTRA_PRESERVE_SESSION, false)
                altitudeOverrideMeters = null

                if (!preserve) isPaused.set(false)
                val pausedNow = isPaused.get()
                if (!startForegroundSafe(
                    buildNotification(
                        title = getString(
                            if (pausedNow) R.string.notif_title_paused else R.string.notif_title_active,
                            getString(R.string.mode_joystick)
                        ),
                        content = "$label • ${GeoMath.formatCoord(lat, lng, 4)}",
                        paused = pausedNow
                    )
                )) {
                    return START_NOT_STICKY
                }
                beginJoystickSimulation(lat, lng, label, speedKmh, preserve)
            }

            ACTION_START_ROUTE -> {
                val routeId = intent.getLongExtra(EXTRA_ROUTE_ID, -1L).takeIf { it > 0L }
                val routeName = intent.getStringExtra(EXTRA_ROUTE_NAME) ?: "Custom Route"
                val speedKmh = intent.getFloatExtra(EXTRA_SPEED_KMH, MockSessionController.configuredSpeedKmh)
                val loopMode = intent.getStringExtra(EXTRA_LOOP_MODE)
                    ?.let { runCatching { LoopMode.valueOf(it) }.getOrNull() }
                    ?: LoopMode.LOOP
                val preserve = intent.getBooleanExtra(EXTRA_PRESERVE_SESSION, false)
                val points = MockSessionController.pendingRouteWaypoints
                altitudeOverrideMeters = null

                if (points.size < 2) {
                    // Promote to foreground before stopSelf() to avoid ForegroundServiceDidNotStartInTimeException
                    if (startForegroundSafe(
                        buildNotification(
                            title = getString(R.string.notif_title_active, getString(R.string.mode_route)),
                            content = routeName,
                            paused = false
                        )
                    )) {
                        // BUG-06 fix: surface explicit error state instead of exiting silently
                        failSession("Route requires at least 2 waypoints to start.")
                    }
                    return START_NOT_STICKY
                }

                if (!preserve) isPaused.set(false)
                val pausedNow = isPaused.get()
                if (!startForegroundSafe(
                    buildNotification(
                        title = getString(
                            if (pausedNow) R.string.notif_title_paused else R.string.notif_title_active,
                            getString(R.string.mode_route)
                        ),
                        content = "$routeName • ${points.size} stops",
                        paused = pausedNow
                    )
                )) {
                    return START_NOT_STICKY
                }
                beginRouteSimulation(routeId, routeName, points, speedKmh, loopMode, preserve)
            }

            ACTION_PAUSE_RESUME -> {
                // BUG-03 fix: only toggle ACTIVE <-> PAUSED when a simulation is actually running
                val currentStatus = MockSessionController.sessionState.value.status
                if (currentStatus != SessionStatus.ACTIVE && currentStatus != SessionStatus.PAUSED) {
                    return START_NOT_STICKY
                }
                val nowPaused = !isPaused.get()
                isPaused.set(nowPaused)
                MockSessionController.updateState {
                    it.copy(status = if (nowPaused) SessionStatus.PAUSED else SessionStatus.ACTIVE)
                }
                updateNotificationNow()
            }

            ACTION_STOP -> {
                stopSimulationAndExit()
            }
        }
        return START_NOT_STICKY
    }

    private fun beginStaticSimulation(
        lat: Double,
        lng: Double,
        label: String,
        preserveSession: Boolean
    ) {
        tickerJob?.cancel()
        if (!preserveSession || sessionStartElapsedMs == 0L) {
            isPaused.set(false)
            sessionStartElapsedMs = SystemClock.elapsedRealtime()
        }
        tickerJob = serviceScope.launch {
            currentSettings = (application as PinShiftApp).preferencesStore.settingsFlow.first()
            val initResult = injector.initialize()
            if (initResult is InjectionResult.Error) {
                failSession(initResult.message)
                return@launch
            }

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
            updateNotificationNow()

            while (isActive) {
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
                if (res is InjectionResult.Error && res.isSecurityError) {
                    failSession(res.message)
                    return@launch
                }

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
                maybeRefreshNotification()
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
        tickerJob?.cancel()
        MockSessionController.configuredSpeedKmh = speedKmh
            .coerceIn(SimulationLimits.MIN_SPEED_KMH, SimulationLimits.MAX_SPEED_KMH)
        if (!preserveSession || sessionStartElapsedMs == 0L) {
            isPaused.set(false)
            sessionStartElapsedMs = SystemClock.elapsedRealtime()
        }

        tickerJob = serviceScope.launch {
            currentSettings = (application as PinShiftApp).preferencesStore.settingsFlow.first()
            val initResult = injector.initialize()
            if (initResult is InjectionResult.Error) {
                failSession(initResult.message)
                return@launch
            }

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
            updateNotificationNow()

            while (isActive) {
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
                if (res is InjectionResult.Error && res.isSecurityError) {
                    failSession(res.message)
                    return@launch
                }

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
                maybeRefreshNotification()
                // PERF-05 fix: relax cadence when paused or idle with no drift
                val nextDelayMs = if (isMoving) 450L else if (pausedNow || !currentSettings.enableDrift) 1200L else 900L
                delay(nextDelayMs)
            }
        }
    }

    private fun beginRouteSimulation(
        routeId: Long?,
        routeName: String,
        points: List<LatLngPoint>,
        speedKmh: Float,
        initialLoopMode: LoopMode,
        preserveSession: Boolean
    ) {
        tickerJob?.cancel()
        MockSessionController.configuredSpeedKmh = speedKmh
            .coerceIn(SimulationLimits.MIN_SPEED_KMH, SimulationLimits.MAX_SPEED_KMH)
        MockSessionController.activeLoopMode = initialLoopMode
        MockSessionController.pendingJumpWaypointIndex = null
        if (!preserveSession || sessionStartElapsedMs == 0L) {
            isPaused.set(false)
            sessionStartElapsedMs = SystemClock.elapsedRealtime()
        }

        val walker = RouteWalker(points)

        tickerJob = serviceScope.launch {
            currentSettings = (application as PinShiftApp).preferencesStore.settingsFlow.first()
            val initResult = injector.initialize()
            if (initResult is InjectionResult.Error) {
                failSession(initResult.message)
                return@launch
            }

            var lastTickMs = SystemClock.elapsedRealtime()
            val initialStatus = if (isPaused.get()) SessionStatus.PAUSED else SessionStatus.ACTIVE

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
                    routeIndex = 0,
                    routeProgress = 0f,
                    routeDistanceCoveredMeters = 0.0,
                    routeTotalDistanceMeters = walker.totalDistanceMeters,
                    loopMode = initialLoopMode,
                    speedKmh = MockSessionController.configuredSpeedKmh,
                    altitudeMeters = currentSettings.altitudeMeters,
                    elapsedSeconds = (SystemClock.elapsedRealtime() - sessionStartElapsedMs) / 1000L,
                    errorMessage = null
                )
            }
            updateNotificationNow()

            while (isActive) {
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
                if (res is InjectionResult.Error && res.isSecurityError) {
                    failSession(res.message)
                    return@launch
                }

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
                maybeRefreshNotification()
                // BUG-07 fix: honor the full configured 500–2500ms interval range
                delay(
                    currentSettings.updateIntervalMs
                        .coerceIn(SimulationLimits.MIN_INTERVAL_MS, SimulationLimits.MAX_INTERVAL_MS)
                )
            }
        }
    }

    private fun failSession(message: String) {
        tickerJob?.cancel()
        injector.shutdown()
        isPaused.set(false)
        MockSessionController.updateState {
            it.copy(
                status = SessionStatus.ERROR,
                errorMessage = message,
                speedKmh = 0f
            )
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun stopSimulationAndExit() {
        tickerJob?.cancel()
        injector.shutdown()
        isPaused.set(false)
        sessionStartElapsedMs = 0L
        altitudeOverrideMeters = null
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
        stopSelf()
    }

    private fun jitterAccuracy(base: Float): Float {
        val delta = Random.nextFloat() * 1.4f - 0.7f
        return (base + delta).coerceIn(1.2f, 30f)
    }

    private fun startForegroundSafe(notification: Notification): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (se: SecurityException) {
            failSession("Location permission is required to start the live simulation service.")
            false
        } catch (e: Exception) {
            failSession("Unable to launch background location service: ${e.localizedMessage}")
            false
        }
    }

    private fun maybeRefreshNotification() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastNotificationUpdateMs < 2000L) return
        lastNotificationUpdateMs = now
        updateNotificationNow()
    }

    private fun updateNotificationNow() {
        val state = MockSessionController.sessionState.value
        val pausedNow = isPaused.get()
        val title = if (pausedNow) {
            getString(R.string.notif_title_paused, state.mode.label)
        } else {
            getString(R.string.notif_title_active, state.mode.label)
        }
        val coords = GeoMath.formatCoord(state.currentLat, state.currentLng, 4)
        // BUG-12 fix: Locale.US formatting for telemetry
        val speedPart = if (state.speedKmh > 0.2f) {
            String.format(Locale.US, " • %.1f km/h", state.speedKmh)
        } else ""
        val content = "$coords$speedPart • ${GeoMath.formatDuration(state.elapsedSeconds)}"
        val mgr = getSystemService(NotificationManager::class.java)
        mgr.notify(NOTIFICATION_ID, buildNotification(title, content, pausedNow))
    }

    private fun buildNotification(
        title: String,
        content: String,
        paused: Boolean
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseResumeIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, MockLocationService::class.java).apply { action = ACTION_PAUSE_RESUME },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, MockLocationService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // IMPORTANCE_MIN + PRIORITY_MIN + setSilent(true) keeps the live card quietly inside
        // the pull-down notification panel without placing an icon across the top status bar.
        return NotificationCompat.Builder(this, PinShiftIdentity.NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_pin)
            .setContentTitle(title)
            .setContentText(content)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(
                if (paused) R.drawable.ic_notif_play else R.drawable.ic_notif_pause,
                getString(if (paused) R.string.action_resume else R.string.action_pause),
                pauseResumeIntent
            )
            .addAction(
                R.drawable.ic_notif_stop,
                getString(R.string.action_turn_off),
                stopIntent
            )
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java)
            // Retire older IMPORTANCE_LOW channel if present so user gets clean panel-only behavior
            runCatching { mgr.deleteNotificationChannel(LEGACY_CHANNEL_ID) }

            val channel = NotificationChannel(
                PinShiftIdentity.NOTIFICATION_CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
                setSound(null, null)
            }
            mgr.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        tickerJob?.cancel()
        injector.shutdown()
        serviceScope.cancel()
        // Avoid leaving UI stuck in ACTIVE/PAUSED if the OS terminates the service externally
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
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val LEGACY_CHANNEL_ID = "pinshift_live_mock"
        private const val NOTIFICATION_ID = 4109

        const val ACTION_START_STATIC = "com.example.action.START_STATIC"
        const val ACTION_START_JOYSTICK = "com.example.action.START_JOYSTICK"
        const val ACTION_START_ROUTE = "com.example.action.START_ROUTE"
        const val ACTION_PAUSE_RESUME = "com.example.action.PAUSE_RESUME"
        const val ACTION_STOP = "com.example.action.STOP"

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
