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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

class MockLocationService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var injector: MockLocationInjector
    private var tickerJob: Job? = null
    private var isPaused = false
    private var sessionStartElapsedMs = 0L
    private var lastNotificationUpdateMs = 0L
    private var currentSettings = SimulationSettings()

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
                startForegroundSafe(
                    buildNotification(
                        title = getString(R.string.notif_title_active, "Static"),
                        content = "$label • ${GeoMath.formatCoord(lat, lng, 4)}",
                        paused = false
                    )
                )
                beginStaticSimulation(lat, lng, label)
            }

            ACTION_START_JOYSTICK -> {
                val lat = intent.getDoubleExtra(EXTRA_LAT, 40.7580)
                val lng = intent.getDoubleExtra(EXTRA_LNG, -73.9855)
                val label = intent.getStringExtra(EXTRA_LABEL) ?: GeoMath.formatCoord(lat, lng, 4)
                val speedKmh = intent.getFloatExtra(EXTRA_SPEED_KMH, MockSessionController.configuredSpeedKmh)
                startForegroundSafe(
                    buildNotification(
                        title = getString(R.string.notif_title_active, "Joystick"),
                        content = "$label • ${GeoMath.formatCoord(lat, lng, 4)}",
                        paused = false
                    )
                )
                beginJoystickSimulation(lat, lng, label, speedKmh)
            }

            ACTION_START_ROUTE -> {
                val routeId = intent.getLongExtra(EXTRA_ROUTE_ID, -1L).takeIf { it > 0L }
                val routeName = intent.getStringExtra(EXTRA_ROUTE_NAME) ?: "Custom Route"
                val lats = intent.getDoubleArrayExtra(EXTRA_ROUTE_LATS) ?: DoubleArray(0)
                val lngs = intent.getDoubleArrayExtra(EXTRA_ROUTE_LNGS) ?: DoubleArray(0)
                val speedKmh = intent.getFloatExtra(EXTRA_SPEED_KMH, MockSessionController.configuredSpeedKmh)
                val loopMode = intent.getStringExtra(EXTRA_LOOP_MODE)
                    ?.let { runCatching { LoopMode.valueOf(it) }.getOrNull() }
                    ?: LoopMode.LOOP
                val points = lats.indices.mapNotNull { i ->
                    if (i < lngs.size) LatLngPoint(lats[i], lngs[i]) else null
                }
                if (points.size < 2) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundSafe(
                    buildNotification(
                        title = getString(R.string.notif_title_active, "Route"),
                        content = "$routeName • ${points.size} stops",
                        paused = false
                    )
                )
                beginRouteSimulation(routeId, routeName, points, speedKmh, loopMode)
            }

            ACTION_PAUSE_RESUME -> {
                isPaused = !isPaused
                MockSessionController.updateState {
                    it.copy(status = if (isPaused) SessionStatus.PAUSED else SessionStatus.ACTIVE)
                }
                updateNotificationNow()
            }

            ACTION_STOP -> {
                stopSimulationAndExit()
            }
        }
        return START_NOT_STICKY
    }

    private fun beginStaticSimulation(lat: Double, lng: Double, label: String) {
        tickerJob?.cancel()
        isPaused = false
        sessionStartElapsedMs = SystemClock.elapsedRealtime()
        tickerJob = serviceScope.launch {
            currentSettings = (application as PinShiftApp).preferencesStore.settingsFlow.first()
            val initResult = injector.initialize()
            if (initResult is InjectionResult.Error) {
                failSession(initResult.message)
                return@launch
            }

            MockSessionController.updateState {
                it.copy(
                    status = SessionStatus.ACTIVE,
                    mode = SimulationMode.STATIC,
                    currentLat = lat,
                    currentLng = lng,
                    anchorLat = lat,
                    anchorLng = lng,
                    label = label,
                    speedKmh = 0f,
                    accuracyMeters = currentSettings.accuracyMeters,
                    elapsedSeconds = 0L,
                    errorMessage = null
                )
            }

            while (isActive) {
                val intervalMs = currentSettings.updateIntervalMs.coerceIn(500L, 2500L)
                val driftPoint = if (!isPaused && currentSettings.enableDrift) {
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
                    altitudeMeters = currentSettings.altitudeMeters,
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
        speedKmh: Float
    ) {
        tickerJob?.cancel()
        isPaused = false
        MockSessionController.configuredSpeedKmh = speedKmh
        sessionStartElapsedMs = SystemClock.elapsedRealtime()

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

            MockSessionController.updateState {
                it.copy(
                    status = SessionStatus.ACTIVE,
                    mode = SimulationMode.JOYSTICK,
                    currentLat = lat,
                    currentLng = lng,
                    anchorLat = lat,
                    anchorLng = lng,
                    label = label,
                    speedKmh = speedKmh,
                    accuracyMeters = currentSettings.accuracyMeters,
                    elapsedSeconds = 0L,
                    errorMessage = null
                )
            }

            while (isActive) {
                val nowTick = SystemClock.elapsedRealtime()
                val dtSec = ((nowTick - lastTickMs) / 1000.0).coerceIn(0.1, 2.0)
                lastTickMs = nowTick

                val intensity = MockSessionController.joystickIntensity
                val heading = MockSessionController.joystickHeadingDeg
                val activeSpeedKmh = if (!isPaused && intensity > 0.05f) {
                    MockSessionController.configuredSpeedKmh * intensity
                } else {
                    0f
                }

                if (activeSpeedKmh > 0.1f) {
                    val speedMps = activeSpeedKmh / 3.6
                    val stepMeters = speedMps * dtSec
                    val next = GeoMath.offsetPoint(lat, lng, stepMeters, heading.toDouble())
                    lat = next.latitude
                    lng = next.longitude
                }

                val displayPoint = if (activeSpeedKmh < 0.1f && !isPaused && currentSettings.enableDrift) {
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
                    bearingDeg = heading,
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
                        bearing = heading,
                        speedKmh = activeSpeedKmh,
                        accuracyMeters = accuracy,
                        elapsedSeconds = elapsed
                    )
                }
                maybeRefreshNotification()
                // Responsive 450ms joystick update tick
                delay(450L)
            }
        }
    }

    private fun beginRouteSimulation(
        routeId: Long?,
        routeName: String,
        points: List<LatLngPoint>,
        speedKmh: Float,
        initialLoopMode: LoopMode
    ) {
        tickerJob?.cancel()
        isPaused = false
        MockSessionController.configuredSpeedKmh = speedKmh
        MockSessionController.activeLoopMode = initialLoopMode
        MockSessionController.pendingJumpWaypointIndex = null
        sessionStartElapsedMs = SystemClock.elapsedRealtime()

        val segmentDistances = DoubleArray(points.lastIndex) { i ->
            GeoMath.haversineMeters(
                points[i].latitude,
                points[i].longitude,
                points[i + 1].latitude,
                points[i + 1].longitude
            ).coerceAtLeast(0.5)
        }
        val cumulative = DoubleArray(points.size)
        for (i in 1 until points.size) {
            cumulative[i] = cumulative[i - 1] + segmentDistances[i - 1]
        }
        val totalDistance = cumulative.last().coerceAtLeast(1.0)

        tickerJob = serviceScope.launch {
            currentSettings = (application as PinShiftApp).preferencesStore.settingsFlow.first()
            val initResult = injector.initialize()
            if (initResult is InjectionResult.Error) {
                failSession(initResult.message)
                return@launch
            }

            var currentIdx = 0
            var segmentOffsetMeters = 0.0
            var direction = 1 // 1 = forward, -1 = reverse (for PING_PONG)
            var lastTickMs = SystemClock.elapsedRealtime()
            var finishedOneWay = false

            MockSessionController.updateState {
                it.copy(
                    status = SessionStatus.ACTIVE,
                    mode = SimulationMode.ROUTE,
                    currentLat = points.first().latitude,
                    currentLng = points.first().longitude,
                    anchorLat = points.first().latitude,
                    anchorLng = points.first().longitude,
                    label = routeName,
                    activeRouteId = routeId,
                    activeRouteName = routeName,
                    routeWaypoints = points,
                    routeIndex = 0,
                    routeProgress = 0f,
                    routeDistanceCoveredMeters = 0.0,
                    routeTotalDistanceMeters = totalDistance,
                    loopMode = initialLoopMode,
                    speedKmh = speedKmh,
                    elapsedSeconds = 0L,
                    errorMessage = null
                )
            }

            while (isActive) {
                val nowTick = SystemClock.elapsedRealtime()
                val dtSec = ((nowTick - lastTickMs) / 1000.0).coerceIn(0.1, 2.0)
                lastTickMs = nowTick

                // Check jump-to-waypoint requests from UI
                MockSessionController.pendingJumpWaypointIndex?.let { jumpIdx ->
                    MockSessionController.pendingJumpWaypointIndex = null
                    currentIdx = jumpIdx.coerceIn(0, points.lastIndex)
                    segmentOffsetMeters = 0.0
                    finishedOneWay = false
                }

                val loopMode = MockSessionController.activeLoopMode
                val targetSpeedKmh = if (!isPaused && !finishedOneWay) {
                    MockSessionController.configuredSpeedKmh
                } else {
                    0f
                }

                var bearing = 0f
                var currentPoint = points[currentIdx]

                if (targetSpeedKmh > 0.1f && points.size >= 2) {
                    var remainingStep = (targetSpeedKmh / 3.6) * dtSec
                    while (remainingStep > 0.0 && !finishedOneWay) {
                        val nextIdx = currentIdx + direction
                        if (nextIdx !in points.indices) {
                            when (loopMode) {
                                LoopMode.ONE_WAY -> {
                                    finishedOneWay = true
                                    remainingStep = 0.0
                                }
                                LoopMode.LOOP -> {
                                    currentIdx = 0
                                    segmentOffsetMeters = 0.0
                                }
                                LoopMode.PING_PONG -> {
                                    direction = -direction
                                    segmentOffsetMeters = 0.0
                                }
                            }
                            continue
                        }

                        val segLen = if (direction == 1) {
                            segmentDistances[currentIdx]
                        } else {
                            segmentDistances[nextIdx]
                        }
                        val leftInSeg = (segLen - segmentOffsetMeters).coerceAtLeast(0.0)
                        if (remainingStep < leftInSeg) {
                            segmentOffsetMeters += remainingStep
                            remainingStep = 0.0
                        } else {
                            remainingStep -= leftInSeg
                            currentIdx = nextIdx
                            segmentOffsetMeters = 0.0
                        }
                    }
                }

                val segTargetIdx = (currentIdx + direction).coerceIn(0, points.lastIndex)
                if (segTargetIdx != currentIdx) {
                    val segLen = if (direction == 1) {
                        segmentDistances[currentIdx]
                    } else {
                        segmentDistances[segTargetIdx]
                    }
                    val fraction = (segmentOffsetMeters / segLen).coerceIn(0.0, 1.0)
                    currentPoint = GeoMath.interpolatePoint(
                        points[currentIdx],
                        points[segTargetIdx],
                        fraction
                    )
                    bearing = GeoMath.bearingDegrees(
                        points[currentIdx].latitude,
                        points[currentIdx].longitude,
                        points[segTargetIdx].latitude,
                        points[segTargetIdx].longitude
                    )
                } else {
                    currentPoint = points[currentIdx]
                }

                val drifted = if (currentSettings.enableDrift && !isPaused) {
                    GeoMath.offsetPoint(
                        currentPoint.latitude,
                        currentPoint.longitude,
                        Random.nextDouble(0.0, currentSettings.driftRadiusMeters.toDouble() * 0.4),
                        Random.nextDouble(0.0, 360.0)
                    )
                } else {
                    currentPoint
                }

                val covered = if (direction == 1) {
                    (cumulative[currentIdx] + segmentOffsetMeters).coerceIn(0.0, totalDistance)
                } else {
                    (cumulative[currentIdx] - segmentOffsetMeters).coerceIn(0.0, totalDistance)
                }
                val progress = (covered / totalDistance).toFloat().coerceIn(0f, 1f)
                val accuracy = jitterAccuracy(currentSettings.accuracyMeters)

                val res = injector.pushLocation(
                    latitude = drifted.latitude,
                    longitude = drifted.longitude,
                    altitudeMeters = currentSettings.altitudeMeters,
                    accuracyMeters = accuracy,
                    bearingDeg = bearing,
                    speedMetersPerSec = (targetSpeedKmh / 3.6f)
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
                        bearing = bearing,
                        speedKmh = targetSpeedKmh,
                        accuracyMeters = accuracy,
                        routeIndex = currentIdx,
                        routeProgress = progress,
                        routeDistanceCoveredMeters = covered,
                        routeTotalDistanceMeters = totalDistance,
                        loopMode = loopMode,
                        elapsedSeconds = elapsed
                    )
                }
                maybeRefreshNotification()
                delay(currentSettings.updateIntervalMs.coerceIn(500L, 1500L))
            }
        }
    }

    private fun failSession(message: String) {
        tickerJob?.cancel()
        injector.shutdown()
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
        isPaused = false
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

    private fun startForegroundSafe(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (se: SecurityException) {
            failSession("Location permission is required to start the live simulation service.")
        } catch (e: Exception) {
            failSession("Unable to launch background location service: ${e.localizedMessage}")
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
        val title = if (isPaused) {
            getString(R.string.notif_title_paused, state.mode.label)
        } else {
            getString(R.string.notif_title_active, state.mode.label)
        }
        val coords = GeoMath.formatCoord(state.currentLat, state.currentLng, 4)
        val speedPart = if (state.speedKmh > 0.2f) " • ${"%.1f".format(state.speedKmh)} km/h" else ""
        val content = "$coords$speedPart • ${GeoMath.formatDuration(state.elapsedSeconds)}"
        val mgr = getSystemService(NotificationManager::class.java)
        mgr.notify(NOTIFICATION_ID, buildNotification(title, content, isPaused))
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

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_pin)
            .setContentTitle(title)
            .setContentText(content)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(
                if (paused) R.drawable.ic_notif_play else R.drawable.ic_notif_pause,
                getString(if (paused) R.string.action_resume else R.string.action_pause),
                pauseResumeIntent
            )
            .addAction(
                R.drawable.ic_notif_stop,
                getString(R.string.action_stop_spoofing),
                stopIntent
            )
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        tickerJob?.cancel()
        injector.shutdown()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "pinshift_live_mock"
        private const val NOTIFICATION_ID = 4109

        const val ACTION_START_STATIC = "com.example.action.START_STATIC"
        const val ACTION_START_JOYSTICK = "com.example.action.START_JOYSTICK"
        const val ACTION_START_ROUTE = "com.example.action.START_ROUTE"
        const val ACTION_PAUSE_RESUME = "com.example.action.PAUSE_RESUME"
        const val ACTION_STOP = "com.example.action.STOP"

        const val EXTRA_LAT = "extra_lat"
        const val EXTRA_LNG = "extra_lng"
        const val EXTRA_LABEL = "extra_label"
        const val EXTRA_SPEED_KMH = "extra_speed_kmh"
        const val EXTRA_ROUTE_ID = "extra_route_id"
        const val EXTRA_ROUTE_NAME = "extra_route_name"
        const val EXTRA_ROUTE_LATS = "extra_route_lats"
        const val EXTRA_ROUTE_LNGS = "extra_route_lngs"
        const val EXTRA_LOOP_MODE = "extra_loop_mode"
    }
}
