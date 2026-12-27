package com.example.data.remote

import com.example.data.model.LatLngPoint
import com.example.data.model.RouteProfile
import com.example.util.GeoMath
import com.example.util.PinShiftIdentity
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Url
import java.util.LinkedHashMap
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

@JsonClass(generateAdapter = true)
data class OsrmRouteResponseDto(
    @param:Json(name = "code") val code: String? = null,
    @param:Json(name = "routes") val routes: List<OsrmRouteDto>? = null
)

@JsonClass(generateAdapter = true)
data class OsrmRouteDto(
    @param:Json(name = "distance") val distance: Double? = null,
    @param:Json(name = "duration") val duration: Double? = null,
    @param:Json(name = "geometry") val geometry: OsrmGeometryDto? = null
)

@JsonClass(generateAdapter = true)
data class OsrmGeometryDto(
    @param:Json(name = "coordinates") val coordinates: List<List<Double>>? = null
)

interface OsrmRoutingApi {
    @GET
    suspend fun getRoute(@Url url: String): OsrmRouteResponseDto
}

data class RoutedPathResult(
    val points: List<LatLngPoint>,
    val isRoadSnapped: Boolean
)

/**
 * Resolves road-following geometry between map stops using OSRM-compatible
 * OpenStreetMap routing servers (FOSSGIS car/bike/foot profiles, with public
 * OSRM car fallback). Never requires an API key and degrades gracefully to
 * straight segments when offline or outside road coverage.
 */
class OsrmRoutingRepository {
    private val rateLimitMutex = Mutex()
    private var lastRequestTimeMs = 0L
    private var backoffUntilMs = 0L
    private var consecutiveBlocks = 0

    private val routeCache = object : LinkedHashMap<String, List<LatLngPoint>>(MAX_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<LatLngPoint>>?): Boolean {
            return size > MAX_CACHE_ENTRIES
        }
    }

    private val api: OsrmRoutingApi by lazy {
        val userAgentInterceptor = Interceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", PinShiftIdentity.USER_AGENT)
                .header("Accept", "application/json")
                .build()
            chain.proceed(request)
        }

        val okHttp = OkHttpClient.Builder()
            .addInterceptor(userAgentInterceptor)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()

        val moshi = Moshi.Builder().build()

        Retrofit.Builder()
            .baseUrl("https://routing.openstreetmap.de/")
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(OsrmRoutingApi::class.java)
    }

    suspend fun fetchRoadRoute(
        stops: List<LatLngPoint>,
        profile: RouteProfile,
        closeLoop: Boolean = false
    ): RoutedPathResult = withContext(Dispatchers.IO) {
        val cleanStops = stops.filter {
            it.latitude.isFinite() && it.longitude.isFinite() &&
                it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0
        }
        if (cleanStops.size < 2) {
            return@withContext RoutedPathResult(cleanStops, isRoadSnapped = false)
        }

        val effectiveStops = buildEffectiveStops(cleanStops, closeLoop)
        if (profile == RouteProfile.STRAIGHT) {
            return@withContext RoutedPathResult(effectiveStops, isRoadSnapped = false)
        }

        val cacheKey = buildCacheKey(effectiveStops, profile)
        synchronized(routeCache) {
            routeCache[cacheKey]?.let { cached ->
                return@withContext RoutedPathResult(cached, isRoadSnapped = true)
            }
        }

        val chunks = chunkWaypoints(effectiveStops, MAX_STOPS_PER_REQUEST)
        val stitched = ArrayList<LatLngPoint>()

        for ((idx, chunk) in chunks.withIndex()) {
            val chunkPoints = fetchChunk(chunk, profile)
            if (chunkPoints == null || chunkPoints.size < 2) {
                return@withContext RoutedPathResult(effectiveStops, isRoadSnapped = false)
            }
            if (idx > 0 && stitched.isNotEmpty()) {
                // Drop duplicate connecting vertex between consecutive chunks
                val first = chunkPoints.first()
                val last = stitched.last()
                val dist = GeoMath.haversineMeters(last.latitude, last.longitude, first.latitude, first.longitude)
                stitched.addAll(if (dist < 1.0) chunkPoints.drop(1) else chunkPoints)
            } else {
                stitched.addAll(chunkPoints)
            }
        }

        val finalPath = GeoMath.downsamplePath(stitched, MAX_PATH_POINTS)
        if (finalPath.size < 2) {
            return@withContext RoutedPathResult(effectiveStops, isRoadSnapped = false)
        }
        synchronized(routeCache) {
            routeCache[cacheKey] = finalPath
        }
        RoutedPathResult(finalPath, isRoadSnapped = true)
    }

    private suspend fun fetchChunk(
        chunk: List<LatLngPoint>,
        profile: RouteProfile
    ): List<LatLngPoint>? {
        val urls = candidateUrls(chunk, profile)
        for (url in urls) {
            if (!awaitRateLimit()) return null
            val parsed = runCatching {
                val response = api.getRoute(url)
                recordSuccess()
                extractPoints(response)
            }.onFailure { err ->
                if (err is CancellationException) throw err
                handleHttpBlock(err)
            }.getOrNull()

            if (!parsed.isNullOrEmpty() && parsed.size >= 2) {
                return parsed
            }
        }
        return null
    }

    private suspend fun awaitRateLimit(): Boolean = rateLimitMutex.withLock {
        val now = System.currentTimeMillis()
        if (now < backoffUntilMs) return false
        val elapsed = now - lastRequestTimeMs
        if (elapsed < MIN_REQUEST_INTERVAL_MS) {
            delay(MIN_REQUEST_INTERVAL_MS - elapsed)
        }
        lastRequestTimeMs = System.currentTimeMillis()
        true
    }

    private suspend fun recordSuccess() = rateLimitMutex.withLock {
        consecutiveBlocks = 0
    }

    private suspend fun handleHttpBlock(err: Throwable) = rateLimitMutex.withLock {
        if (err is HttpException && (err.code() == 429 || err.code() == 403)) {
            consecutiveBlocks = (consecutiveBlocks + 1).coerceAtMost(4)
            val waitMs = 5_000L * (1 shl (consecutiveBlocks - 1))
            backoffUntilMs = System.currentTimeMillis() + waitMs
        }
    }

    companion object {
        private const val MIN_REQUEST_INTERVAL_MS = 1_100L
        private const val MAX_CACHE_ENTRIES = 32
        private const val MAX_STOPS_PER_REQUEST = 25
        private const val MAX_PATH_POINTS = 4_000
        private const val LOOP_CLOSE_THRESHOLD_METERS = 25.0

        internal fun buildEffectiveStops(
            stops: List<LatLngPoint>,
            closeLoop: Boolean
        ): List<LatLngPoint> {
            if (!closeLoop || stops.size < 2) return stops
            val first = stops.first()
            val last = stops.last()
            val gap = GeoMath.haversineMeters(first.latitude, first.longitude, last.latitude, last.longitude)
            return if (gap > LOOP_CLOSE_THRESHOLD_METERS) stops + first else stops
        }

        internal fun chunkWaypoints(
            stops: List<LatLngPoint>,
            maxPerChunk: Int
        ): List<List<LatLngPoint>> {
            if (stops.size <= maxPerChunk) return listOf(stops)
            val step = (maxPerChunk - 1).coerceAtLeast(1)
            val chunks = ArrayList<List<LatLngPoint>>()
            var start = 0
            while (start < stops.lastIndex) {
                val end = (start + maxPerChunk).coerceAtMost(stops.size)
                chunks.add(stops.subList(start, end))
                if (end == stops.size) break
                start += step
            }
            return chunks
        }

        internal fun candidateUrls(
            stops: List<LatLngPoint>,
            profile: RouteProfile
        ): List<String> {
            val coords = stops.joinToString(";") { pt ->
                // OSRM strictly expects longitude,latitude order
                String.format(Locale.US, "%.6f,%.6f", pt.longitude, pt.latitude)
            }
            val query = "?overview=full&geometries=geojson"
            val primary = "https://routing.openstreetmap.de/${profile.osrmProfilePath}/route/v1/driving/$coords$query"
            return if (profile == RouteProfile.DRIVING) {
                listOf(
                    primary,
                    "https://router.project-osrm.org/route/v1/driving/$coords$query"
                )
            } else {
                listOf(primary)
            }
        }

        internal fun extractPoints(response: OsrmRouteResponseDto): List<LatLngPoint>? {
            if (!response.code.equals("Ok", ignoreCase = true)) return null
            val coords = response.routes?.firstOrNull()?.geometry?.coordinates ?: return null
            if (coords.size < 2) return null
            val points = ArrayList<LatLngPoint>(coords.size)
            for (pair in coords) {
                if (pair.size < 2) continue
                val lng = pair[0]
                val lat = pair[1]
                if (!lat.isFinite() || !lng.isFinite()) continue
                if (lat !in -90.0..90.0 || lng !in -180.0..180.0) continue
                points.add(LatLngPoint(lat, lng))
            }
            return points.takeIf { it.size >= 2 }
        }

        private fun buildCacheKey(stops: List<LatLngPoint>, profile: RouteProfile): String {
            val coordsKey = stops.joinToString(";") { pt ->
                "${(pt.latitude * 100_000).roundToInt()},${(pt.longitude * 100_000).roundToInt()}"
            }
            return "${profile.name}:$coordsKey"
        }
    }
}
