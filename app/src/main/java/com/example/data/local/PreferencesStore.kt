package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.MapTileStyle
import com.example.data.model.SimulationSettings
import com.example.util.SimulationLimits
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.pinShiftDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pinshift_settings"
)

class PreferencesStore(private val context: Context) {

    private object Keys {
        val MAP_STYLE = stringPreferencesKey("map_style_v2")
        val UPDATE_INTERVAL_MS = longPreferencesKey("update_interval_ms")
        val ACCURACY_METERS = floatPreferencesKey("accuracy_meters")
        val ALTITUDE_METERS = doublePreferencesKey("altitude_meters")
        val ENABLE_DRIFT = booleanPreferencesKey("enable_drift")
        val DRIFT_RADIUS_METERS = floatPreferencesKey("drift_radius_meters")
        val DEFAULT_SPEED_KMH = floatPreferencesKey("default_speed_kmh")
        val ENABLE_REVERSE_GEOCODING = booleanPreferencesKey("enable_reverse_geocoding")
        val LAST_LAT = doublePreferencesKey("last_lat")
        val LAST_LNG = doublePreferencesKey("last_lng")
    }

    val settingsFlow: Flow<SimulationSettings> = context.pinShiftDataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences())
            else throw e
        }
        .map { prefs -> readSettings(prefs) }

    suspend fun updateSettings(transform: (SimulationSettings) -> SimulationSettings) {
        context.pinShiftDataStore.edit { prefs ->
            val next = transform(readSettings(prefs))
            prefs[Keys.MAP_STYLE] = next.mapStyle.name
            prefs[Keys.UPDATE_INTERVAL_MS] = next.updateIntervalMs
                .coerceIn(SimulationLimits.MIN_INTERVAL_MS, SimulationLimits.MAX_INTERVAL_MS)
            prefs[Keys.ACCURACY_METERS] = (next.accuracyMeters.takeIf { it.isFinite() } ?: 4.5f)
                .coerceIn(SimulationLimits.MIN_ACCURACY_METERS, SimulationLimits.MAX_ACCURACY_METERS)
            prefs[Keys.ALTITUDE_METERS] = (next.altitudeMeters.takeIf { it.isFinite() } ?: 15.0)
                .coerceIn(0.0, SimulationLimits.MAX_ALTITUDE_METERS.toDouble())
            prefs[Keys.ENABLE_DRIFT] = next.enableDrift
            prefs[Keys.DRIFT_RADIUS_METERS] = (next.driftRadiusMeters.takeIf { it.isFinite() } ?: 2.5f)
                .coerceIn(SimulationLimits.MIN_DRIFT_METERS, SimulationLimits.MAX_DRIFT_METERS)
            prefs[Keys.DEFAULT_SPEED_KMH] = (next.defaultSpeedKmh.takeIf { it.isFinite() } ?: 12f)
                .coerceIn(SimulationLimits.MIN_SPEED_KMH, SimulationLimits.MAX_SPEED_KMH)
            prefs[Keys.ENABLE_REVERSE_GEOCODING] = next.enableReverseGeocoding
        }
    }

    suspend fun saveLastCoordinate(lat: Double, lng: Double) {
        if (!lat.isFinite() || !lng.isFinite() || lat !in -90.0..90.0 || lng !in -180.0..180.0) {
            return
        }
        context.pinShiftDataStore.edit { prefs ->
            prefs[Keys.LAST_LAT] = lat
            prefs[Keys.LAST_LNG] = lng
        }
    }

    val lastCoordinateOrNullFlow: Flow<Pair<Double, Double>?> = context.pinShiftDataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences())
            else throw e
        }
        .map { prefs ->
            val lat = prefs[Keys.LAST_LAT]
            val lng = prefs[Keys.LAST_LNG]
            if (lat != null && lng != null && lat.isFinite() && lng.isFinite() &&
                lat in -90.0..90.0 && lng in -180.0..180.0
            ) {
                lat to lng
            } else {
                null
            }
        }

    private fun readSettings(prefs: Preferences): SimulationSettings {
        val styleName = prefs[Keys.MAP_STYLE] ?: MapTileStyle.STANDARD.name
        val style = runCatching { MapTileStyle.valueOf(styleName) }.getOrDefault(MapTileStyle.STANDARD)
        return SimulationSettings(
            mapStyle = style,
            updateIntervalMs = (prefs[Keys.UPDATE_INTERVAL_MS] ?: 1000L)
                .coerceIn(SimulationLimits.MIN_INTERVAL_MS, SimulationLimits.MAX_INTERVAL_MS),
            accuracyMeters = (prefs[Keys.ACCURACY_METERS]?.takeIf { it.isFinite() } ?: 4.5f)
                .coerceIn(SimulationLimits.MIN_ACCURACY_METERS, SimulationLimits.MAX_ACCURACY_METERS),
            altitudeMeters = (prefs[Keys.ALTITUDE_METERS]?.takeIf { it.isFinite() } ?: 15.0)
                .coerceIn(0.0, SimulationLimits.MAX_ALTITUDE_METERS.toDouble()),
            enableDrift = prefs[Keys.ENABLE_DRIFT] ?: true,
            driftRadiusMeters = (prefs[Keys.DRIFT_RADIUS_METERS]?.takeIf { it.isFinite() } ?: 2.5f)
                .coerceIn(SimulationLimits.MIN_DRIFT_METERS, SimulationLimits.MAX_DRIFT_METERS),
            defaultSpeedKmh = (prefs[Keys.DEFAULT_SPEED_KMH]?.takeIf { it.isFinite() } ?: 12f)
                .coerceIn(SimulationLimits.MIN_SPEED_KMH, SimulationLimits.MAX_SPEED_KMH),
            enableReverseGeocoding = prefs[Keys.ENABLE_REVERSE_GEOCODING] ?: true
        )
    }
}
