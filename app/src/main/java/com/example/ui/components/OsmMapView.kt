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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.LatLngPoint
import com.example.data.model.LiveSessionState
import com.example.data.model.MapTileStyle
import com.example.data.model.SessionStatus
import com.example.data.model.SimulationMode
import com.example.ui.MapCameraRequest
import com.example.ui.theme.RadarEmerald
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.VoidBlack
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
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
private val DarkGridLineColor = android.graphics.Color.rgb(24, 35, 48)
private val StandardGridLineColor = android.graphics.Color.rgb(220, 216, 208)

@Composable
fun OsmMapView(
    mapHandle: OsmMapHandle,
    mapStyle: MapTileStyle,
    cameraRequest: MapCameraRequest?,
    draftWaypoints: List<LatLngPoint>,
    liveSession: LiveSessionState,
    showRouteWaypoints: Boolean,
    onCameraRequestHandled: () -> Unit,
    onCenterChanged: (Double, Double, Boolean) -> Unit,
    onMapTapped: (Double, Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val darkTileFilter = remember { createObsidianCyanFilter() }
    // BUG-04 fix: track programmatic flight window so animateTo never misclassifies as user pan
    val suppressUserPanUntilMs = remember { mutableLongStateOf(0L) }

    val mapView = remember {
        MapView(context).apply {
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 3.0
            maxZoomLevel = 19.0
            setTileSource(TileSourceFactory.MAPNIK)
            val isDark = mapStyle == MapTileStyle.DARK
            overlayManager.tilesOverlay.setColorFilter(if (isDark) darkTileFilter else null)
            overlayManager.tilesOverlay.loadingBackgroundColor =
                if (isDark) VoidBlack.toArgb() else StandardOsmBackground
            overlayManager.tilesOverlay.loadingLineColor =
                if (isDark) DarkGridLineColor else StandardGridLineColor
            setBackgroundColor(if (isDark) VoidBlack.toArgb() else StandardOsmBackground)
            controller.setZoom(15.0)
            controller.setCenter(GeoPoint(40.7580, -73.9855))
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

    DisposableEffect(mapView, onCenterChanged, onMapTapped) {
        var userTouchActive = false
        val listener = object : MapListener {
            override fun onScroll(event: ScrollEvent?): Boolean {
                val center = mapView.mapCenter
                val isProgrammatic = SystemClock.elapsedRealtime() < suppressUserPanUntilMs.longValue
                val fromUser = userTouchActive && !isProgrammatic
                onCenterChanged(center.latitude, center.longitude, fromUser)
                return false
            }

            override fun onZoom(event: ZoomEvent?): Boolean = false
        }
        val eventsOverlay = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                p ?: return false
                onMapTapped(p.latitude, p.longitude)
                return true
            }

            override fun longPressHelper(p: GeoPoint?): Boolean {
                p ?: return false
                onMapTapped(p.latitude, p.longitude)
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
        val isDark = mapStyle == MapTileStyle.DARK
        mapView.overlayManager.tilesOverlay.setColorFilter(if (isDark) darkTileFilter else null)
        mapView.overlayManager.tilesOverlay.loadingBackgroundColor =
            if (isDark) VoidBlack.toArgb() else StandardOsmBackground
        mapView.overlayManager.tilesOverlay.loadingLineColor =
            if (isDark) DarkGridLineColor else StandardGridLineColor
        mapView.setBackgroundColor(if (isDark) VoidBlack.toArgb() else StandardOsmBackground)
        mapView.invalidate()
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
    val waypointMarkers = remember { mutableListOf<Marker>() }

    val isLive = liveSession.status == SessionStatus.ACTIVE || liveSession.status == SessionStatus.PAUSED
    val displayedRoutePoints = remember(showRouteWaypoints, isLive, liveSession.mode, liveSession.routeWaypoints, draftWaypoints) {
        val shouldShow = showRouteWaypoints || (isLive && liveSession.mode == SimulationMode.ROUTE)
        if (!shouldShow) {
            emptyList()
        } else if (isLive && liveSession.mode == SimulationMode.ROUTE && liveSession.routeWaypoints.size >= 2) {
            liveSession.routeWaypoints
        } else {
            draftWaypoints
        }
    }

    // Rebuild route polyline & numbered waypoint bitmaps ONLY when waypoint list actually changes
    LaunchedEffect(displayedRoutePoints) {
        mapView.overlays.remove(routeLine)
        waypointMarkers.forEach { mapView.overlays.remove(it) }
        waypointMarkers.clear()

        if (displayedRoutePoints.size >= 2) {
            routeLine.setPoints(displayedRoutePoints.map { GeoPoint(it.latitude, it.longitude) })
            mapView.overlays.add(routeLine)
        }
        displayedRoutePoints.forEachIndexed { idx, pt ->
            val marker = Marker(mapView).apply {
                position = GeoPoint(pt.latitude, pt.longitude)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                icon = createWaypointBadge(
                    context = context,
                    number = idx + 1,
                    isStart = idx == 0,
                    isEnd = idx == displayedRoutePoints.lastIndex
                )
                setInfoWindow(null)
            }
            waypointMarkers.add(marker)
            mapView.overlays.add(marker)
        }
        mapView.invalidate()
    }

    // Reposition existing beacon & accuracy circle smoothly on each tick (zero bitmap churn!)
    LaunchedEffect(isLive, liveSession.currentLat, liveSession.currentLng, liveSession.accuracyMeters) {
        if (isLive) {
            val center = GeoPoint(liveSession.currentLat, liveSession.currentLng)
            val radius = liveSession.accuracyMeters.toDouble().coerceAtLeast(8.0)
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
