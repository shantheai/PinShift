package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.os.SystemClock
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.LatLngPoint
import com.example.data.model.MapTileStyle
import com.example.data.model.SessionStatus
import com.example.data.model.SimulationMode
import com.example.service.MockSessionController
import com.example.ui.MapCameraRequest
import com.example.ui.theme.RadarEmerald
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.VoidBlack
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline

class OsmMapHandle {
    internal var mapView: MapView? = null

    fun zoomIn() {
        mapView?.controller?.zoomIn()
    }

    fun zoomOut() {
        mapView?.controller?.zoomOut()
    }
}

private val ArcGisWorldStreetSource: OnlineTileSourceBase = object : OnlineTileSourceBase(
    "ArcGIS_World_Street",
    0,
    19,
    256,
    ".jpg",
    arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/"),
    "Esri, HERE, Garmin, © OpenStreetMap contributors"
) {
    override fun getTileURLString(pMapTileIndex: Long): String {
        val z = MapTileIndex.getZoom(pMapTileIndex)
        val y = MapTileIndex.getY(pMapTileIndex)
        val x = MapTileIndex.getX(pMapTileIndex)
        return "$baseUrl$z/$y/$x"
    }
}

private val ArcGisWorldImagerySource: OnlineTileSourceBase = object : OnlineTileSourceBase(
    "ArcGIS_World_Imagery",
    0,
    19,
    256,
    ".jpg",
    arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/"),
    "Source: Esri, Maxar, Earthstar Geographics"
) {
    override fun getTileURLString(pMapTileIndex: Long): String {
        val z = MapTileIndex.getZoom(pMapTileIndex)
        val y = MapTileIndex.getY(pMapTileIndex)
        val x = MapTileIndex.getX(pMapTileIndex)
        return "$baseUrl$z/$y/$x"
    }
}

private fun tileSourceFor(style: MapTileStyle) = when (style) {
    MapTileStyle.STANDARD, MapTileStyle.DARK -> TileSourceFactory.MAPNIK
    MapTileStyle.STREET -> ArcGisWorldStreetSource
    MapTileStyle.SATELLITE -> ArcGisWorldImagerySource
}

private fun createObsidianCyanFilter(): ColorMatrixColorFilter {
    val desaturate = ColorMatrix().apply { setSaturation(0.28f) }
    val obsidianCyan = ColorMatrix(
        floatArrayOf(
            -0.78f, 0f, 0f, 0f, 202f,
            0f, -0.93f, 0f, 0f, 245f,
            0f, 0f, -0.98f, 0f, 266f,
            0f, 0f, 0f, 1f, 0f
        )
    )
    obsidianCyan.preConcat(desaturate)
    return ColorMatrixColorFilter(obsidianCyan)
}

private val StandardOsmBackground = android.graphics.Color.rgb(242, 239, 233)
private val SatelliteBackground = android.graphics.Color.rgb(18, 26, 36)
private val DarkGridLineColor = android.graphics.Color.rgb(24, 35, 48)
private val StandardGridLineColor = android.graphics.Color.rgb(220, 216, 208)

private fun applyMapStyle(
    mapView: MapView,
    style: MapTileStyle,
    darkTileFilter: ColorMatrixColorFilter
) {
    val isDark = style == MapTileStyle.DARK
    val isSatellite = style == MapTileStyle.SATELLITE
    val nextSource = tileSourceFor(style)
    if (mapView.tileProvider.tileSource.name() != nextSource.name()) {
        mapView.setTileSource(nextSource)
    }
    mapView.overlayManager.tilesOverlay.setColorFilter(if (isDark) darkTileFilter else null)
    val bg = when {
        isDark -> VoidBlack.toArgb()
        isSatellite -> SatelliteBackground
        else -> StandardOsmBackground
    }
    val grid = if (isDark || isSatellite) DarkGridLineColor else StandardGridLineColor
    mapView.overlayManager.tilesOverlay.loadingBackgroundColor = bg
    mapView.overlayManager.tilesOverlay.loadingLineColor = grid
    mapView.setBackgroundColor(bg)
    mapView.invalidate()
}

@Composable
fun OsmMapView(
    mapHandle: OsmMapHandle,
    mapStyle: MapTileStyle,
    cameraRequest: MapCameraRequest?,
    draftWaypoints: List<LatLngPoint>,
    routePathPoints: List<LatLngPoint> = draftWaypoints,
    deviceLocation: LatLngPoint?,
    showRouteWaypoints: Boolean,
    onCameraRequestHandled: () -> Unit,
    onCenterChanged: (Double, Double, Boolean) -> Unit,
    onMapTapped: (Double, Double) -> Unit,
    onWaypointJump: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val liveSession by MockSessionController.sessionState.collectAsStateWithLifecycle()
    val latestOnWaypointJump by rememberUpdatedState(onWaypointJump)

    val darkTileFilter = remember { createObsidianCyanFilter() }
    // BUG-04 fix: track programmatic flight window so animateTo never misclassifies as user pan
    val suppressUserPanUntilMs = remember { mutableLongStateOf(0L) }

    val mapView = remember {
        MapView(context).apply {
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 3.0
            maxZoomLevel = 19.0
            setZoomRounding(true)
            isHorizontalMapRepetitionEnabled = true
            isVerticalMapRepetitionEnabled = false
            // Crisp raster scaling: avoid full 3x DPI stretching blur while keeping street labels readable
            setTilesScaledToDpi(false)
            setTilesScaleFactor(1.35f)
            setTileSource(tileSourceFor(mapStyle))
            applyMapStyle(this, mapStyle, darkTileFilter)
            controller.setZoom(15.0)
            // Broad initial view until saved coordinate or real GPS sync arrives
            controller.setCenter(GeoPoint(20.5937, 78.9629))
        }
    }

    DisposableEffect(mapView) {
        mapHandle.mapView = mapView
        onDispose {
            mapHandle.mapView = null
            mapView.onDetach()
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val latestOnCenterChanged = androidx.compose.runtime.rememberUpdatedState(onCenterChanged)
    val latestOnMapTapped = androidx.compose.runtime.rememberUpdatedState(onMapTapped)

    DisposableEffect(mapView) {
        var userTouchActive = false
        val listener = object : MapListener {
            override fun onScroll(event: ScrollEvent?): Boolean {
                val center = mapView.mapCenter
                val isProgrammatic = SystemClock.elapsedRealtime() < suppressUserPanUntilMs.longValue
                val fromUser = userTouchActive && !isProgrammatic
                latestOnCenterChanged.value(center.latitude, center.longitude, fromUser)
                return false
            }

            override fun onZoom(event: ZoomEvent?): Boolean = false
        }
        val eventsOverlay = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                p ?: return false
                latestOnMapTapped.value(p.latitude, p.longitude)
                return true
            }

            override fun longPressHelper(p: GeoPoint?): Boolean {
                p ?: return false
                latestOnMapTapped.value(p.latitude, p.longitude)
                return true
            }
        })

        mapView.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    userTouchActive = true
                    suppressUserPanUntilMs.longValue = 0L
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    userTouchActive = false
                }
            }
            false
        }
        mapView.addMapListener(listener)
        mapView.overlays.add(0, eventsOverlay)

        onDispose {
            mapView.removeMapListener(listener)
            mapView.overlays.remove(eventsOverlay)
            mapView.setOnTouchListener(null)
        }
    }

    LaunchedEffect(mapStyle) {
        applyMapStyle(mapView, mapStyle, darkTileFilter)
    }

    LaunchedEffect(cameraRequest?.token) {
        cameraRequest ?: return@LaunchedEffect
        suppressUserPanUntilMs.longValue = SystemClock.elapsedRealtime() + 1200L
        val target = GeoPoint(cameraRequest.latitude, cameraRequest.longitude)
        if (cameraRequest.zoom != null) {
            mapView.controller.setZoom(cameraRequest.zoom)
        }
        mapView.controller.animateTo(target)
        onCameraRequestHandled()
    }

    // PERF-01 fix: split static route/waypoint overlays from per-tick beacon repositioning
    val routeLineCasing = remember {
        Polyline().apply {
            outlinePaint.color = android.graphics.Color.argb(175, 11, 15, 20)
            outlinePaint.strokeWidth = 15f
            outlinePaint.strokeCap = Paint.Cap.ROUND
            outlinePaint.strokeJoin = Paint.Join.ROUND
            outlinePaint.isAntiAlias = true
        }
    }
    val routeLine = remember {
        Polyline().apply {
            outlinePaint.color = SignalCyan.toArgb()
            outlinePaint.strokeWidth = 9f
            outlinePaint.strokeCap = Paint.Cap.ROUND
            outlinePaint.strokeJoin = Paint.Join.ROUND
            outlinePaint.isAntiAlias = true
        }
    }
    val accuracyCircle = remember {
        Polygon().apply {
            fillPaint.color = android.graphics.Color.argb(42, 0, 230, 118)
            outlinePaint.color = RadarEmerald.toArgb()
            outlinePaint.strokeWidth = 2.5f
            outlinePaint.isAntiAlias = true
        }
    }
    val activeBeaconDrawable = remember(context) { createBeaconDrawable(context) }
    val activeMarker = remember {
        Marker(mapView).apply {
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            icon = activeBeaconDrawable
            setInfoWindow(null)
        }
    }
    val myLocationDrawable = remember(context) { createMyLocationDrawable(context) }
    val myLocationMarker = remember {
        Marker(mapView).apply {
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            icon = myLocationDrawable
            setInfoWindow(null)
        }
    }
    val waypointMarkers = remember { mutableListOf<Marker>() }

    val isLive = liveSession.status == SessionStatus.ACTIVE || liveSession.status == SessionStatus.PAUSED
    val shouldShowRoute = showRouteWaypoints || (isLive && liveSession.mode == SimulationMode.ROUTE)
    val displayedPathPoints = remember(
        shouldShowRoute,
        isLive,
        liveSession.mode,
        liveSession.routeWaypoints,
        routePathPoints,
        draftWaypoints
    ) {
        if (!shouldShowRoute) {
            emptyList()
        } else if (isLive && liveSession.mode == SimulationMode.ROUTE && liveSession.routeWaypoints.size >= 2) {
            liveSession.routeWaypoints
        } else if (routePathPoints.size >= 2) {
            routePathPoints
        } else {
            draftWaypoints
        }
    }
    val displayedStopMarkers = remember(
        shouldShowRoute,
        isLive,
        liveSession.mode,
        liveSession.routeStops,
        liveSession.routeWaypoints,
        draftWaypoints
    ) {
        if (!shouldShowRoute) {
            emptyList()
        } else if (isLive && liveSession.mode == SimulationMode.ROUTE) {
            liveSession.routeStops.ifEmpty { liveSession.routeWaypoints }
        } else {
            draftWaypoints
        }
    }

    // Rebuild road polyline & numbered stop badges ONLY when the path or stop list actually changes
    LaunchedEffect(displayedPathPoints, displayedStopMarkers) {
        mapView.overlays.remove(routeLineCasing)
        mapView.overlays.remove(routeLine)
        waypointMarkers.forEach { mapView.overlays.remove(it) }
        waypointMarkers.clear()

        if (displayedPathPoints.size >= 2) {
            val geoPoints = displayedPathPoints.map { GeoPoint(it.latitude, it.longitude) }
            routeLineCasing.setPoints(geoPoints)
            routeLine.setPoints(geoPoints)
            mapView.overlays.add(routeLineCasing)
            mapView.overlays.add(routeLine)
        }
        displayedStopMarkers.forEachIndexed { idx, pt ->
            val marker = Marker(mapView).apply {
                position = GeoPoint(pt.latitude, pt.longitude)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                icon = createWaypointBadge(
                    context = context,
                    number = idx + 1,
                    isStart = idx == 0,
                    isEnd = idx == displayedStopMarkers.lastIndex
                )
                setInfoWindow(null)
                setOnMarkerClickListener { _, _ ->
                    val current = MockSessionController.sessionState.value
                    val liveRoute = (current.status == SessionStatus.ACTIVE || current.status == SessionStatus.PAUSED) &&
                        current.mode == SimulationMode.ROUTE
                    if (liveRoute) {
                        val jumpIdx = com.example.util.GeoMath.findNearestPointIndex(
                            current.routeWaypoints,
                            pt
                        )
                        MockSessionController.requestJumpToWaypoint(jumpIdx)
                        latestOnWaypointJump(idx + 1)
                        true
                    } else {
                        false
                    }
                }
            }
            waypointMarkers.add(marker)
            mapView.overlays.add(marker)
        }
        mapView.invalidate()
    }

    // Show subtle blue current-location dot when device GPS fix is known and not spoofing
    LaunchedEffect(isLive, deviceLocation) {
        if (!isLive && deviceLocation != null) {
            myLocationMarker.position = GeoPoint(deviceLocation.latitude, deviceLocation.longitude)
            if (!mapView.overlays.contains(myLocationMarker)) {
                mapView.overlays.add(myLocationMarker)
            }
        } else {
            mapView.overlays.remove(myLocationMarker)
        }
        mapView.invalidate()
    }

    // Reposition existing beacon & accuracy circle smoothly on each tick (zero bitmap churn!)
    LaunchedEffect(isLive, liveSession.currentLat, liveSession.currentLng, liveSession.accuracyMeters) {
        if (isLive && liveSession.currentLat.isFinite() && liveSession.currentLng.isFinite()) {
            val center = GeoPoint(liveSession.currentLat, liveSession.currentLng)
            val safeAcc = liveSession.accuracyMeters.takeIf { it.isFinite() } ?: 8f
            val radius = safeAcc.toDouble().coerceAtLeast(8.0)
            accuracyCircle.points = Polygon.pointsAsCircle(center, radius)
            activeMarker.position = center

            if (!mapView.overlays.contains(accuracyCircle)) {
                mapView.overlays.add(accuracyCircle)
            }
            if (!mapView.overlays.contains(activeMarker)) {
                mapView.overlays.add(activeMarker)
            }
        } else {
            mapView.overlays.remove(accuracyCircle)
            mapView.overlays.remove(activeMarker)
        }
        mapView.invalidate()
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier
    )
}

private fun createMyLocationDrawable(context: android.content.Context): BitmapDrawable {
    val sizePx = 56
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = sizePx / 2f
    val cy = sizePx / 2f

    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(65, 26, 115, 232)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 24f, haloPaint)

    val whiteRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 13f, whiteRing)

    val blueCore = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(26, 115, 232)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 9.5f, blueCore)

    return BitmapDrawable(context.resources, bitmap)
}

private fun createBeaconDrawable(context: android.content.Context): BitmapDrawable {
    val sizePx = 64
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = sizePx / 2f
    val cy = sizePx / 2f

    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(95, 0, 230, 118)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 28f, glowPaint)

    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = RadarEmerald.toArgb()
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    canvas.drawCircle(cx, cy, 19f, ringPaint)

    val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = RadarEmerald.toArgb()
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 10f, corePaint)

    val whiteDot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 4f, whiteDot)

    return BitmapDrawable(context.resources, bitmap)
}

private fun createWaypointBadge(
    context: android.content.Context,
    number: Int,
    isStart: Boolean,
    isEnd: Boolean
): BitmapDrawable {
    val sizePx = 56
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = sizePx / 2f
    val cy = sizePx / 2f

    val bgColor = when {
        isStart -> RadarEmerald.toArgb()
        isEnd -> android.graphics.Color.rgb(255, 179, 0)
        else -> SignalCyan.toArgb()
    }

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = VoidBlack.toArgb()
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 24f, borderPaint)

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = bgColor
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 20f, fillPaint)

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = VoidBlack.toArgb()
        textSize = 24f
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(number.toString(), cx, textY, textPaint)

    return BitmapDrawable(context.resources, bitmap)
}
