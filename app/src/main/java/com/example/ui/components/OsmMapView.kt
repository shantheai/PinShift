package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.CarbonCanvas
import com.example.ui.theme.LiveEmerald
import com.example.util.GeoMath
import com.example.util.PinShiftIdentity
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.module.http.HttpRequestUtil
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleOpacity
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.fillOpacity
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

private const val MIN_ZOOM_LEVEL = 2.0
private const val MAX_ZOOM_LEVEL = 22.0

private const val STYLE_LIBERTY_URL = "https://tiles.openfreemap.org/styles/liberty"
private const val STYLE_BRIGHT_URL = "https://tiles.openfreemap.org/styles/bright"
private const val STYLE_DARK_URL = "https://tiles.openfreemap.org/styles/dark"

// Hybrid Satellite style: Esri World_Imagery capped at maxzoom 18 so MapLibre smoothly
// overzooms past z18 instead of fetching Esri's gray "Map data not yet available" placeholders,
// topped with razor-sharp OpenFreeMap vector roads, borders, and place labels up to zoom 22.
private val SATELLITE_HYBRID_STYLE_JSON = """
{
  "version": 8,
  "name": "PinShift Satellite Hybrid",
  "glyphs": "https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf",
  "sources": {
    "esri-imagery": {
      "type": "raster",
      "tiles": [
        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"
      ],
      "tileSize": 256,
      "minzoom": 0,
      "maxzoom": 18
    },
    "openmaptiles": {
      "type": "vector",
      "url": "https://tiles.openfreemap.org/planet"
    }
  },
  "layers": [
    {
      "id": "background",
      "type": "background",
      "paint": { "background-color": "#121A24" }
    },
    {
      "id": "satellite-imagery",
      "type": "raster",
      "source": "esri-imagery",
      "paint": {
        "raster-fade-duration": 150
      }
    },
    {
      "id": "hybrid-roads-casing",
      "type": "line",
      "source": "openmaptiles",
      "source-layer": "transportation",
      "minzoom": 10,
      "filter": ["in", "class", "motorway", "trunk", "primary", "secondary", "tertiary", "minor", "service"],
      "layout": { "line-cap": "round", "line-join": "round" },
      "paint": {
        "line-color": "rgba(11, 15, 20, 0.55)",
        "line-width": ["interpolate", ["linear"], ["zoom"], 10, 1.2, 14, 3.0, 18, 6.0, 22, 10.0]
      }
    },
    {
      "id": "hybrid-roads",
      "type": "line",
      "source": "openmaptiles",
      "source-layer": "transportation",
      "minzoom": 10,
      "filter": ["in", "class", "motorway", "trunk", "primary", "secondary", "tertiary", "minor", "service"],
      "layout": { "line-cap": "round", "line-join": "round" },
      "paint": {
        "line-color": [
          "match", ["get", "class"],
          "motorway", "rgba(255, 210, 120, 0.85)",
          "trunk", "rgba(255, 225, 160, 0.80)",
          "primary", "rgba(255, 255, 255, 0.72)",
          "rgba(255, 255, 255, 0.42)"
        ],
        "line-width": ["interpolate", ["linear"], ["zoom"], 10, 0.8, 14, 1.8, 18, 3.6, 22, 6.5]
      }
    },
    {
      "id": "hybrid-boundaries",
      "type": "line",
      "source": "openmaptiles",
      "source-layer": "boundary",
      "filter": ["in", "admin_level", 2, 4],
      "paint": {
        "line-color": "rgba(255, 255, 255, 0.65)",
        "line-width": 1.2,
        "line-dasharray": [3, 2]
      }
    },
    {
      "id": "hybrid-road-labels",
      "type": "symbol",
      "source": "openmaptiles",
      "source-layer": "transportation_name",
      "minzoom": 13,
      "layout": {
        "symbol-placement": "line",
        "text-field": ["coalesce", ["get", "name:en"], ["get", "name"]],
        "text-font": ["Noto Sans Regular"],
        "text-size": ["interpolate", ["linear"], ["zoom"], 13, 10, 18, 13, 22, 15],
        "text-max-angle": 30
      },
      "paint": {
        "text-color": "#FFFFFF",
        "text-halo-color": "rgba(11, 15, 20, 0.90)",
        "text-halo-width": 1.6
      }
    },
    {
      "id": "hybrid-place-labels",
      "type": "symbol",
      "source": "openmaptiles",
      "source-layer": "place",
      "minzoom": 3,
      "filter": ["in", "class", "country", "state", "city", "town", "village", "suburb", "neighbourhood"],
      "layout": {
        "text-field": ["coalesce", ["get", "name:en"], ["get", "name"]],
        "text-font": ["Noto Sans Bold"],
        "text-size": [
          "match", ["get", "class"],
          "country", 14,
          "state", 12,
          "city", 14,
          "town", 12,
          11
        ]
      },
      "paint": {
        "text-color": "#FFFFFF",
        "text-halo-color": "rgba(11, 15, 20, 0.92)",
        "text-halo-width": 1.8
      }
    }
  ]
}
""".trimIndent()

private const val ROUTE_SOURCE_ID = "pinshift-route-source"
private const val ROUTE_CASING_LAYER_ID = "pinshift-route-casing"
private const val ROUTE_LINE_LAYER_ID = "pinshift-route-line"

private const val ACCURACY_SOURCE_ID = "pinshift-accuracy-source"
private const val ACCURACY_FILL_LAYER_ID = "pinshift-accuracy-fill"
private const val ACCURACY_OUTLINE_LAYER_ID = "pinshift-accuracy-outline"

private const val MY_LOCATION_SOURCE_ID = "pinshift-myloc-source"
private const val MY_LOCATION_LAYER_ID = "pinshift-myloc-layer"

private const val STOPS_SOURCE_ID = "pinshift-stops-source"
private const val STOPS_HIT_LAYER_ID = "pinshift-stops-hit"
private const val STOPS_ICON_LAYER_ID = "pinshift-stops-icon"

private const val BEACON_SOURCE_ID = "pinshift-beacon-source"
private const val BEACON_LAYER_ID = "pinshift-beacon-layer"

private const val IMAGE_BEACON = "pinshift-beacon-img"
private const val IMAGE_MY_LOCATION = "pinshift-myloc-img"
private const val PROP_STOP_ICON = "icon"
private const val PROP_STOP_INDEX = "stopIndex"

@Volatile
private var mapLibreInitialized = false

private fun ensureMapLibreInitialized(context: Context) {
    if (mapLibreInitialized) return
    synchronized(OsmMapHandle::class.java) {
        if (mapLibreInitialized) return
        MapLibre.getInstance(context.applicationContext)
        val client = OkHttpClient.Builder()
            .addInterceptor(
                Interceptor { chain ->
                    chain.proceed(
                        chain.request().newBuilder()
                            .header("User-Agent", PinShiftIdentity.USER_AGENT)
                            .build()
                    )
                }
            )
            .build()
        HttpRequestUtil.setOkHttpClient(client)
        mapLibreInitialized = true
    }
}

private fun styleBuilderFor(style: MapTileStyle): Style.Builder = when (style) {
    MapTileStyle.STANDARD -> Style.Builder().fromUri(STYLE_LIBERTY_URL)
    MapTileStyle.STREET -> Style.Builder().fromUri(STYLE_BRIGHT_URL)
    MapTileStyle.DARK -> Style.Builder().fromUri(STYLE_DARK_URL)
    MapTileStyle.SATELLITE -> Style.Builder().fromJson(SATELLITE_HYBRID_STYLE_JSON)
}

class OsmMapHandle {
    internal var map: MapLibreMap? = null

    fun zoomIn() {
        val m = map ?: return
        if (m.cameraPosition.zoom < MAX_ZOOM_LEVEL) {
            m.animateCamera(CameraUpdateFactory.zoomIn(), 220)
        }
    }

    fun zoomOut() {
        val m = map ?: return
        if (m.cameraPosition.zoom > MIN_ZOOM_LEVEL) {
            m.animateCamera(CameraUpdateFactory.zoomOut(), 220)
        }
    }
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
    onPanStateChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val liveSession by MockSessionController.sessionState.collectAsStateWithLifecycle()

    val latestOnWaypointJump by rememberUpdatedState(onWaypointJump)
    val latestOnCenterChanged by rememberUpdatedState(onCenterChanged)
    val latestOnMapTapped by rememberUpdatedState(onMapTapped)
    val latestOnCameraRequestHandled by rememberUpdatedState(onCameraRequestHandled)
    val latestOnPanStateChanged by rememberUpdatedState(onPanStateChanged)

    val mapView = remember {
        ensureMapLibreInitialized(context)
        MapView(context).apply {
            onCreate(null)
        }
    }

    var mapRef by remember { mutableStateOf<MapLibreMap?>(null) }
    var activeStyle by remember { mutableStateOf<Style?>(null) }
    var loadedStyleKey by remember { mutableStateOf<MapTileStyle?>(null) }
    val registeredStopImageIds = remember { mutableSetOf<String>() }

    val beaconBitmap = remember { createBeaconBitmap() }
    val myLocationBitmap = remember { createMyLocationBitmap() }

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
    val latestDisplayedStops by rememberUpdatedState(displayedStopMarkers)

    // Initialize MapLibreMap instance once
    DisposableEffect(mapView) {
        var userPanActive = false
        var moveListener: MapLibreMap.OnCameraMoveListener? = null
        var moveStartedListener: MapLibreMap.OnCameraMoveStartedListener? = null
        var cameraIdleListener: MapLibreMap.OnCameraIdleListener? = null
        var clickListener: MapLibreMap.OnMapClickListener? = null
        var longClickListener: MapLibreMap.OnMapLongClickListener? = null

        mapView.getMapAsync { mlMap ->
            mapRef = mlMap
            mapHandle.map = mlMap

            mlMap.setMinZoomPreference(MIN_ZOOM_LEVEL)
            mlMap.setMaxZoomPreference(MAX_ZOOM_LEVEL)
            mlMap.uiSettings.apply {
                isZoomGesturesEnabled = true
                isScrollGesturesEnabled = true
                isRotateGesturesEnabled = true
                isTiltGesturesEnabled = true
                isDoubleTapGesturesEnabled = true
                isCompassEnabled = false
                // Attribution is accessible cleanly inside MapScreen's layer sheet
                isLogoEnabled = false
                isAttributionEnabled = false
            }
            mlMap.cameraPosition = CameraPosition.Builder()
                .target(LatLng(20.5937, 78.9629))
                .zoom(15.0)
                .build()

            moveStartedListener = MapLibreMap.OnCameraMoveStartedListener { reason ->
                userPanActive = (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE)
                if (userPanActive) {
                    latestOnPanStateChanged(true)
                }
            }
            cameraIdleListener = MapLibreMap.OnCameraIdleListener {
                if (userPanActive) {
                    userPanActive = false
                }
                latestOnPanStateChanged(false)
            }
            moveListener = MapLibreMap.OnCameraMoveListener {
                val target = mlMap.cameraPosition.target ?: return@OnCameraMoveListener
                if (target.latitude.isFinite() && target.longitude.isFinite()) {
                    latestOnCenterChanged(target.latitude, target.longitude, userPanActive)
                }
            }
            clickListener = MapLibreMap.OnMapClickListener { latLng ->
                val screenPt = mlMap.projection.toScreenLocation(latLng)
                val hits = runCatching {
                    mlMap.queryRenderedFeatures(screenPt, STOPS_HIT_LAYER_ID, STOPS_ICON_LAYER_ID)
                }.getOrDefault(emptyList())
                val current = MockSessionController.sessionState.value
                val liveRoute = (current.status == SessionStatus.ACTIVE || current.status == SessionStatus.PAUSED) &&
                    current.mode == SimulationMode.ROUTE
                val stopIdx = hits.firstOrNull()
                    ?.takeIf { it.hasProperty(PROP_STOP_INDEX) }
                    ?.getNumberProperty(PROP_STOP_INDEX)
                    ?.toInt()
                if (liveRoute && stopIdx != null && stopIdx in latestDisplayedStops.indices) {
                    val stopPt = latestDisplayedStops[stopIdx]
                    val jumpIdx = GeoMath.findNearestPointIndex(current.routeWaypoints, stopPt)
                    MockSessionController.requestJumpToWaypoint(jumpIdx)
                    latestOnWaypointJump(stopIdx + 1)
                } else {
                    latestOnMapTapped(latLng.latitude, latLng.longitude)
                }
                true
            }
            longClickListener = MapLibreMap.OnMapLongClickListener { latLng ->
                latestOnMapTapped(latLng.latitude, latLng.longitude)
                true
            }

            mlMap.addOnCameraMoveStartedListener(moveStartedListener)
            mlMap.addOnCameraIdleListener(cameraIdleListener)
            mlMap.addOnCameraMoveListener(moveListener)
            mlMap.addOnMapClickListener(clickListener)
            mlMap.addOnMapLongClickListener(longClickListener)
        }

        onDispose {
            val mlMap = mapRef
            if (mlMap != null) {
                moveStartedListener?.let(mlMap::removeOnCameraMoveStartedListener)
                cameraIdleListener?.let(mlMap::removeOnCameraIdleListener)
                moveListener?.let(mlMap::removeOnCameraMoveListener)
                clickListener?.let(mlMap::removeOnMapClickListener)
                longClickListener?.let(mlMap::removeOnMapLongClickListener)
            }
            mapHandle.map = null
            activeStyle = null
            loadedStyleKey = null
            mapRef = null
            registeredStopImageIds.clear()
            mapView.onDestroy()
        }
    }

    // Forward Android Lifecycle callbacks to MapLibre MapView
    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Load or swap MapLibre style and register overlay sources/layers
    LaunchedEffect(mapRef, mapStyle) {
        val mlMap = mapRef ?: return@LaunchedEffect
        if (loadedStyleKey == mapStyle && activeStyle != null) return@LaunchedEffect
        activeStyle = null
        registeredStopImageIds.clear()
        mlMap.setStyle(styleBuilderFor(mapStyle)) { style ->
            installOverlayLayers(style, beaconBitmap, myLocationBitmap)
            activeStyle = style
            loadedStyleKey = mapStyle
        }
    }

    // Animate camera on explicit search/jump/locate requests
    LaunchedEffect(mapRef, cameraRequest?.token) {
        val req = cameraRequest ?: return@LaunchedEffect
        val mlMap = mapRef ?: return@LaunchedEffect
        val targetZoom = (req.zoom ?: mlMap.cameraPosition.zoom).coerceIn(MIN_ZOOM_LEVEL, MAX_ZOOM_LEVEL)
        val pos = CameraPosition.Builder()
            .target(LatLng(req.latitude, req.longitude))
            .zoom(targetZoom)
            .build()
        mlMap.animateCamera(CameraUpdateFactory.newCameraPosition(pos), 500)
        latestOnCameraRequestHandled()
    }

    // Update road polyline
    LaunchedEffect(activeStyle, displayedPathPoints) {
        val style = activeStyle ?: return@LaunchedEffect
        val source = style.getSourceAs<GeoJsonSource>(ROUTE_SOURCE_ID) ?: return@LaunchedEffect
        if (displayedPathPoints.size >= 2) {
            val coords = displayedPathPoints.map { Point.fromLngLat(it.longitude, it.latitude) }
            source.setGeoJson(LineString.fromLngLats(coords))
        } else {
            source.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
        }
    }

    // Update numbered stop badges and prune unused GL bitmaps
    LaunchedEffect(activeStyle, displayedStopMarkers) {
        val style = activeStyle ?: return@LaunchedEffect
        val source = style.getSourceAs<GeoJsonSource>(STOPS_SOURCE_ID) ?: return@LaunchedEffect
        if (displayedStopMarkers.isEmpty()) {
            source.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
            if (registeredStopImageIds.isNotEmpty()) {
                registeredStopImageIds.forEach { staleId -> style.removeImage(staleId) }
                registeredStopImageIds.clear()
            }
            return@LaunchedEffect
        }
        val neededIds = HashSet<String>(displayedStopMarkers.size)
        val features = displayedStopMarkers.mapIndexed { idx, pt ->
            val isStart = idx == 0
            val isEnd = idx == displayedStopMarkers.lastIndex
            val role = when {
                isStart -> "start"
                isEnd -> "end"
                else -> "mid"
            }
            val iconId = "pinshift-stop-$role-${idx + 1}"
            neededIds.add(iconId)
            if (iconId !in registeredStopImageIds || style.getImage(iconId) == null) {
                style.addImage(iconId, createWaypointBadgeBitmap(idx + 1, isStart, isEnd))
                registeredStopImageIds.add(iconId)
            }
            Feature.fromGeometry(Point.fromLngLat(pt.longitude, pt.latitude)).apply {
                addStringProperty(PROP_STOP_ICON, iconId)
                addNumberProperty(PROP_STOP_INDEX, idx)
            }
        }
        source.setGeoJson(FeatureCollection.fromFeatures(features))
        val iterator = registeredStopImageIds.iterator()
        while (iterator.hasNext()) {
            val existingId = iterator.next()
            if (existingId !in neededIds) {
                style.removeImage(existingId)
                iterator.remove()
            }
        }
    }

    // Update real device GPS blue dot (hidden while spoofing)
    LaunchedEffect(activeStyle, isLive, deviceLocation) {
        val style = activeStyle ?: return@LaunchedEffect
        val source = style.getSourceAs<GeoJsonSource>(MY_LOCATION_SOURCE_ID) ?: return@LaunchedEffect
        if (!isLive && deviceLocation != null &&
            deviceLocation.latitude.isFinite() && deviceLocation.longitude.isFinite()
        ) {
            source.setGeoJson(Point.fromLngLat(deviceLocation.longitude, deviceLocation.latitude))
        } else {
            source.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
        }
    }

    // Update active spoof beacon & accuracy circle smoothly on each tick
    LaunchedEffect(activeStyle, isLive, liveSession.currentLat, liveSession.currentLng, liveSession.accuracyMeters) {
        val style = activeStyle ?: return@LaunchedEffect
        val beaconSource = style.getSourceAs<GeoJsonSource>(BEACON_SOURCE_ID) ?: return@LaunchedEffect
        val accuracySource = style.getSourceAs<GeoJsonSource>(ACCURACY_SOURCE_ID) ?: return@LaunchedEffect
        if (isLive && liveSession.currentLat.isFinite() && liveSession.currentLng.isFinite()) {
            val lat = liveSession.currentLat
            val lng = liveSession.currentLng
            val safeAcc = (liveSession.accuracyMeters.takeIf { it.isFinite() } ?: 8f)
                .toDouble()
                .coerceAtLeast(8.0)
            beaconSource.setGeoJson(Point.fromLngLat(lng, lat))
            accuracySource.setGeoJson(buildCirclePolygon(lat, lng, safeAcc))
        } else {
            beaconSource.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
            accuracySource.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier
    )
}

private fun installOverlayLayers(
    style: Style,
    beaconBitmap: Bitmap,
    myLocationBitmap: Bitmap
) {
    style.addImage(IMAGE_BEACON, beaconBitmap)
    style.addImage(IMAGE_MY_LOCATION, myLocationBitmap)

    val empty = FeatureCollection.fromFeatures(emptyArray())
    style.addSource(GeoJsonSource(ROUTE_SOURCE_ID, empty))
    style.addSource(GeoJsonSource(ACCURACY_SOURCE_ID, empty))
    style.addSource(GeoJsonSource(MY_LOCATION_SOURCE_ID, empty))
    style.addSource(GeoJsonSource(STOPS_SOURCE_ID, empty))
    style.addSource(GeoJsonSource(BEACON_SOURCE_ID, empty))

    style.addLayer(
        LineLayer(ROUTE_CASING_LAYER_ID, ROUTE_SOURCE_ID).withProperties(
            lineColor(android.graphics.Color.argb(190, 9, 9, 11)),
            lineWidth(7.5f),
            lineCap(Property.LINE_CAP_ROUND),
            lineJoin(Property.LINE_JOIN_ROUND)
        )
    )
    style.addLayer(
        LineLayer(ROUTE_LINE_LAYER_ID, ROUTE_SOURCE_ID).withProperties(
            lineColor(AccentBlue.toArgb()),
            lineWidth(4.5f),
            lineCap(Property.LINE_CAP_ROUND),
            lineJoin(Property.LINE_JOIN_ROUND)
        )
    )
    style.addLayer(
        FillLayer(ACCURACY_FILL_LAYER_ID, ACCURACY_SOURCE_ID).withProperties(
            fillColor(LiveEmerald.toArgb()),
            fillOpacity(0.16f)
        )
    )
    style.addLayer(
        LineLayer(ACCURACY_OUTLINE_LAYER_ID, ACCURACY_SOURCE_ID).withProperties(
            lineColor(LiveEmerald.toArgb()),
            lineWidth(1.6f)
        )
    )
    style.addLayer(
        SymbolLayer(MY_LOCATION_LAYER_ID, MY_LOCATION_SOURCE_ID).withProperties(
            iconImage(IMAGE_MY_LOCATION),
            iconAllowOverlap(true),
            iconIgnorePlacement(true)
        )
    )
    // Transparent hit target circle slightly larger than badge for easy stop tapping
    style.addLayer(
        CircleLayer(STOPS_HIT_LAYER_ID, STOPS_SOURCE_ID).withProperties(
            circleRadius(18f),
            circleColor(android.graphics.Color.TRANSPARENT),
            circleOpacity(0f)
        )
    )
    style.addLayer(
        SymbolLayer(STOPS_ICON_LAYER_ID, STOPS_SOURCE_ID).withProperties(
            iconImage(Expression.get(PROP_STOP_ICON)),
            iconAllowOverlap(true),
            iconIgnorePlacement(true)
        )
    )
    style.addLayer(
        SymbolLayer(BEACON_LAYER_ID, BEACON_SOURCE_ID).withProperties(
            iconImage(IMAGE_BEACON),
            iconAllowOverlap(true),
            iconIgnorePlacement(true)
        )
    )
}

private fun buildCirclePolygon(
    centerLat: Double,
    centerLng: Double,
    radiusMeters: Double,
    steps: Int = 48
): Polygon {
    val ring = ArrayList<Point>(steps + 1)
    for (i in 0..steps) {
        val bearing = (i.toDouble() / steps) * 360.0
        val pt = GeoMath.offsetPoint(centerLat, centerLng, radiusMeters, bearing)
        ring.add(Point.fromLngLat(pt.longitude, pt.latitude))
    }
    return Polygon.fromLngLats(listOf(ring))
}

private fun createMyLocationBitmap(): Bitmap {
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

    return bitmap
}

private fun createBeaconBitmap(): Bitmap {
    val sizePx = 64
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = sizePx / 2f
    val cy = sizePx / 2f

    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(80, 16, 185, 129)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 28f, glowPaint)

    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = LiveEmerald.toArgb()
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    canvas.drawCircle(cx, cy, 19f, ringPaint)

    val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = LiveEmerald.toArgb()
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 10f, corePaint)

    val whiteDot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 4f, whiteDot)

    return bitmap
}

private fun createWaypointBadgeBitmap(
    number: Int,
    isStart: Boolean,
    isEnd: Boolean
): Bitmap {
    val sizePx = 56
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = sizePx / 2f
    val cy = sizePx / 2f

    val bgColor = when {
        isStart -> LiveEmerald.toArgb()
        isEnd -> android.graphics.Color.rgb(245, 158, 11)
        else -> AccentBlue.toArgb()
    }

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = CarbonCanvas.toArgb()
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 24f, borderPaint)

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = bgColor
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 20f, fillPaint)

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isStart || isEnd) CarbonCanvas.toArgb() else android.graphics.Color.WHITE
        textSize = 24f
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(number.toString(), cx, textY, textPaint)

    return bitmap
}
