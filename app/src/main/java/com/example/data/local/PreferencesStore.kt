package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.MapTileStyle
import com.example.data.model.SimulationSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.pinShiftDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pinshift_settings"
)

class PreferencesStore(private val context: Context) {

    private object Keys {
        val MAP_STYLE = stringPreferencesKey("map_style")
        val UPDATE_INTERVAL_MS = longPreferencesKey("update_interval_ms")
        val ACCURACY_METERS = floatPreferencesKey("accuracy_meters")
        val ALTITUDE_METERS = doublePreferencesKey("altitude_meters")
        val ENABLE_DRIFT = booleanPreferencesKey("enable_drift")
        val DRIFT_RADIUS_METERS = floatPreferencesKey("drift_radius_meters")
        val DEFAULT_SPEED_KMH = floatPreferencesKey("default_speed_kmh")
        val LAST_LAT = doublePreferencesKey("last_lat")
        val LAST_LNG = doublePreferencesKey("last_lng")
    }

    val settingsFlow: Flow<SimulationSettings> = context.pinShiftDataStore.data
        .catch { e ->
            if (e is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw e
        }
        .map { prefs ->
            val styleName = prefs[Keys.MAP_STYLE] ?: MapTileStyle.DARK.name
            val style = runCatching { MapTileStyle.valueOf(styleName) }.getOrDefault(MapTileStyle.DARK)
            SimulationSettings(
                mapStyle = style,
                updateIntervalMs = (prefs[Keys.UPDATE_INTERVAL_MS] ?: 1000L).coerceIn(500L, 2500L),
                accuracyMeters = (prefs[Keys.ACCURACY_METERS] ?: 4.5f).coerceIn(1f, 30f),
                altitudeMeters = prefs[Keys.ALTITUDE_METERS] ?: 15.0,
                enableDrift = prefs[Keys.ENABLE_DRIFT] ?: true,
                driftRadiusMeters = (prefs[Keys.DRIFT_RADIUS_METERS] ?: 2.5f).coerceIn(0.5f, 15f),
                defaultSpeedKmh = (prefs[Keys.DEFAULT_SPEED_KMH] ?: 12f).coerceIn(2f, 120f)
            )
        }

    suspend fun updateSettings(transform: (SimulationSettings) -> SimulationSettings) {
        context.pinShiftDataStore.edit { prefs ->
            val currentStyle = prefs[Keys.MAP_STYLE]
                ?.let { runCatching { MapTileStyle.valueOf(it) }.getOrNull() }
                ?: MapTileStyle.DARK
            val current = SimulationSettings(
                mapStyle = currentStyle,
                updateIntervalMs = prefs[Keys.UPDATE_INTERVAL_MS] ?: 1000L,
                accuracyMeters = prefs[Keys.ACCURACY_METERS] ?: 4.5f,
                altitudeMeters = prefs[Keys.ALTITUDE_METERS] ?: 15.0,
                enableDrift = prefs[Keys.ENABLE_DRIFT] ?: true,
                driftRadiusMeters = prefs[Keys.DRIFT_RADIUS_METERS] ?: 2.5f,
                defaultSpeedKmh = prefs[Keys.DEFAULT_SPEED_KMH] ?: 12f
            )
            val next = transform(current)
            prefs[Keys.MAP_STYLE] = next.mapStyle.name
            prefs[Keys.UPDATE_INTERVAL_MS] = next.updateIntervalMs
            prefs[Keys.ACCURACY_METERS] = next.accuracyMeters
            prefs[Keys.ALTITUDE_METERS] = next.altitudeMeters
            prefs[Keys.ENABLE_DRIFT] = next.enableDrift
            prefs[Keys.DRIFT_RADIUS_METERS] = next.driftRadiusMeters
            prefs[Keys.DEFAULT_SPEED_KMH] = next.defaultSpeedKmh
        }
    }

    suspend fun saveLastCoordinate(lat: Double, lng: Double) {
        context.pinShiftDataStore.edit { prefs ->
            prefs[Keys.LAST_LAT] = lat
            prefs[Keys.LAST_LNG] = lng
        }
    }

    val lastCoordinateFlow: Flow<Pair<Double, Double>> = context.pinShiftDataStore.data
        .catch { e ->
            if (e is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw e
        }
        .map { prefs ->
            val lat = prefs[Keys.LAST_LAT] ?: 40.7580
            val lng = prefs[Keys.LAST_LNG] ?: -73.9855
            lat to lng
        }
}
