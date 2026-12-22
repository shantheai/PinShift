package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PinShiftDao {

    // Saved Locations
    @Query("SELECT * FROM saved_locations ORDER BY createdAt DESC")
    fun observeSavedLocations(): Flow<List<SavedLocationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSavedLocation(location: SavedLocationEntity): Long

    @Update
    suspend fun updateSavedLocation(location: SavedLocationEntity)

    @Query("DELETE FROM saved_locations WHERE id = :id")
    suspend fun deleteSavedLocationById(id: Long)

    // History
    @Query("SELECT * FROM history_entries ORDER BY startedAt DESC LIMIT 100")
    fun observeHistory(): Flow<List<HistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: HistoryEntity): Long

    @Query("DELETE FROM history_entries WHERE id NOT IN (SELECT id FROM history_entries ORDER BY startedAt DESC LIMIT :maxRows)")
    suspend fun pruneHistory(maxRows: Int)

    @Query("DELETE FROM history_entries WHERE id = :id")
    suspend fun deleteHistoryById(id: Long)

    @Query("DELETE FROM history_entries")
    suspend fun clearHistory()

    // Routes
    @Transaction
    @Query("SELECT * FROM saved_routes ORDER BY createdAt DESC")
    fun observeRoutes(): Flow<List<RouteWithWaypoints>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoute(route: RouteEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWaypoints(waypoints: List<RouteWaypointEntity>)

    @Transaction
    suspend fun insertRouteWithWaypoints(
        route: RouteEntity,
        waypoints: List<RouteWaypointEntity>
    ): Long {
        val routeId = insertRoute(route)
        val linked = waypoints.mapIndexed { idx, wp ->
            wp.copy(routeId = routeId, orderIndex = idx)
        }
        insertWaypoints(linked)
        return routeId
    }

    @Query("DELETE FROM saved_routes WHERE id = :id")
    suspend fun deleteRouteById(id: Long)
}
