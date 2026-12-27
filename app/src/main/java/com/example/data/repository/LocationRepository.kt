package com.example.data.repository

import com.example.data.local.HistoryEntity
import com.example.data.local.PinShiftDao
import com.example.data.local.RouteEntity
import com.example.data.local.RouteWaypointEntity
import com.example.data.local.RouteWithWaypoints
import com.example.data.local.SavedLocationEntity
import com.example.data.model.HistoryEntry
import com.example.data.model.LatLngPoint
import com.example.data.model.LocationCategory
import com.example.data.model.LoopMode
import com.example.data.model.RouteWaypoint
import com.example.data.model.SavedLocation
import com.example.data.model.SavedRoute
import com.example.data.model.SimulationMode
import com.example.util.GeoMath
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class LocationRepository(private val dao: PinShiftDao) {

    val savedLocations: Flow<List<SavedLocation>> = dao.observeSavedLocations().map { list ->
        list.map { it.toDomain() }
    }

    val historyEntries: Flow<List<HistoryEntry>> = dao.observeHistory().map { list ->
        list.map { it.toDomain() }
    }

    val savedRoutes: Flow<List<SavedRoute>> = dao.observeRoutes().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun saveLocation(location: SavedLocation): Long {
        return dao.insertSavedLocation(location.toEntity())
    }

    suspend fun updateLocation(location: SavedLocation) {
        dao.updateSavedLocation(location.toEntity())
    }

    suspend fun deleteLocation(id: Long) {
        dao.deleteSavedLocationById(id)
    }

    suspend fun recordHistory(
        label: String,
        latitude: Double,
        longitude: Double,
        mode: SimulationMode
    ) {
        dao.insertHistory(
            HistoryEntity(
                label = label.ifBlank { GeoMath.formatCoord(latitude, longitude, 4) },
                latitude = latitude,
                longitude = longitude,
                modeUsed = mode.name,
                startedAt = System.currentTimeMillis()
            )
        )
        dao.pruneHistory(com.example.util.SimulationLimits.MAX_HISTORY_ENTRIES)
    }

    suspend fun deleteHistory(id: Long) {
        dao.deleteHistoryById(id)
    }

    suspend fun clearHistory() {
        dao.clearHistory()
    }

    suspend fun saveRoute(
        name: String,
        points: List<LatLngPoint>,
        speedKmh: Float,
        loopMode: LoopMode,
        totalDistanceMeters: Double? = null
    ): Long {
        val distance = totalDistanceMeters?.takeIf { it.isFinite() && it >= 0.0 }
            ?: GeoMath.totalDistanceMeters(points)
        val route = RouteEntity(
            name = name,
            speedKmh = speedKmh,
            loopMode = loopMode.name,
            totalDistanceMeters = distance,
            createdAt = System.currentTimeMillis()
        )
        val waypoints = points.mapIndexed { idx, p ->
            RouteWaypointEntity(
                routeId = 0L,
                latitude = p.latitude,
                longitude = p.longitude,
                orderIndex = idx
            )
        }
        return dao.insertRouteWithWaypoints(route, waypoints)
    }

    suspend fun deleteRoute(id: Long) {
        dao.deleteRouteById(id)
    }

    private fun SavedLocationEntity.toDomain() = SavedLocation(
        id = id,
        name = name,
        address = address,
        latitude = latitude,
        longitude = longitude,
        category = runCatching { LocationCategory.valueOf(category) }.getOrDefault(LocationCategory.FAVORITE),
        altitude = altitude,
        createdAt = createdAt
    )

    private fun SavedLocation.toEntity() = SavedLocationEntity(
        id = id,
        name = name,
        address = address,
        latitude = latitude,
        longitude = longitude,
        category = category.name,
        altitude = altitude,
        createdAt = createdAt
    )

    private fun HistoryEntity.toDomain() = HistoryEntry(
        id = id,
        label = label,
        latitude = latitude,
        longitude = longitude,
        modeUsed = runCatching { SimulationMode.valueOf(modeUsed) }.getOrDefault(SimulationMode.STATIC),
        startedAt = startedAt
    )

    private fun RouteWithWaypoints.toDomain() = SavedRoute(
        id = route.id,
        name = route.name,
        speedKmh = route.speedKmh,
        loopMode = runCatching { LoopMode.valueOf(route.loopMode) }.getOrDefault(LoopMode.LOOP),
        totalDistanceMeters = route.totalDistanceMeters,
        waypoints = waypoints.sortedBy { it.orderIndex }.map {
            RouteWaypoint(it.latitude, it.longitude, it.orderIndex)
        },
        createdAt = route.createdAt
    )
}
