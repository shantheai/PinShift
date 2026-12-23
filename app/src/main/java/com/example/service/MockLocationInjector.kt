package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed class InjectionResult {
    data object Success : InjectionResult()
    data class Error(val message: String, val isSecurityError: Boolean = false) : InjectionResult()
}

class MockLocationInjector(context: Context) {

    private val locationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val fusedClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)

    private val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
    private val providerLock = Any()
    private val lifecycleMutex = Mutex()
    private val registeredProviders = mutableSetOf<String>()

    @Volatile
    private var fusedMockActive = false

    @SuppressLint("MissingPermission")
    suspend fun initialize(): InjectionResult = lifecycleMutex.withLock {
        var anyLocationManagerSuccess = false
        var lastSecurityError: String? = null
        synchronized(providerLock) { registeredProviders.clear() }

        for (provider in providers) {
            try {
                try {
                    locationManager.removeTestProvider(provider)
                } catch (_: IllegalArgumentException) {
                    // Provider was not registered yet
                } catch (_: SecurityException) {
                    // Handled below
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val properties = ProviderProperties.Builder()
                        .setHasAltitudeSupport(true)
                        .setHasSpeedSupport(true)
                        .setHasBearingSupport(true)
                        .setPowerUsage(ProviderProperties.POWER_USAGE_LOW)
                        .setAccuracy(ProviderProperties.ACCURACY_FINE)
                        .build()
                    locationManager.addTestProvider(provider, properties)
                } else {
                    addLegacyTestProvider(provider)
                }
                locationManager.setTestProviderEnabled(provider, true)
                synchronized(providerLock) {
                    registeredProviders.add(provider)
                }
                anyLocationManagerSuccess = true
            } catch (se: SecurityException) {
                Log.w(TAG, "Mock permission missing for $provider", se)
                lastSecurityError = "Select PinShift as your Mock location app in Developer Options."
            } catch (e: Exception) {
                Log.w(TAG, "Failed adding test provider $provider", e)
            }
        }

        try {
            fusedClient.setMockMode(true).awaitTask()
            fusedMockActive = true
        } catch (se: SecurityException) {
            Log.w(TAG, "FusedLocationProvider mock mode rejected", se)
            if (lastSecurityError == null) {
                lastSecurityError = "Select PinShift as your Mock location app in Developer Options."
            }
        } catch (e: Exception) {
            Log.w(TAG, "FusedLocationProvider unavailable or failed to enter mock mode", e)
        }

        if (anyLocationManagerSuccess || fusedMockActive) {
            InjectionResult.Success
        } else {
            InjectionResult.Error(
                message = lastSecurityError
                    ?: "Could not activate mock location providers. Check Developer Options.",
                isSecurityError = true
            )
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun pushLocation(
        latitude: Double,
        longitude: Double,
        altitudeMeters: Double,
        accuracyMeters: Float,
        bearingDeg: Float,
        speedMetersPerSec: Float
    ): InjectionResult = lifecycleMutex.withLock {
        if (!latitude.isFinite() || !longitude.isFinite()) {
            return@withLock InjectionResult.Error("Invalid coordinates received (non-finite value).")
        }

        val nowMs = System.currentTimeMillis()
        val elapsedNanos = SystemClock.elapsedRealtimeNanos()
        var pushedAny = false
        var securityError: String? = null

        val snapshot = synchronized(providerLock) { registeredProviders.toList() }
        for (provider in snapshot) {
            try {
                val loc = buildLocation(
                    provider = provider,
                    latitude = latitude,
                    longitude = longitude,
                    altitudeMeters = altitudeMeters,
                    accuracyMeters = accuracyMeters,
                    bearingDeg = bearingDeg,
                    speedMetersPerSec = speedMetersPerSec,
                    nowMs = nowMs,
                    elapsedNanos = elapsedNanos
                )
                locationManager.setTestProviderLocation(provider, loc)
                pushedAny = true
            } catch (se: SecurityException) {
                securityError = "Mock location permission was revoked in Developer Options."
                Log.w(TAG, "Lost mock permission on $provider", se)
            } catch (e: Exception) {
                Log.w(TAG, "Error pushing mock location to $provider", e)
            }
        }

        if (fusedMockActive) {
            try {
                val fusedLoc = buildLocation(
                    provider = LocationManager.GPS_PROVIDER,
                    latitude = latitude,
                    longitude = longitude,
                    altitudeMeters = altitudeMeters,
                    accuracyMeters = accuracyMeters,
                    bearingDeg = bearingDeg,
                    speedMetersPerSec = speedMetersPerSec,
                    nowMs = nowMs,
                    elapsedNanos = elapsedNanos
                )
                fusedClient.setMockLocation(fusedLoc).awaitTask()
                pushedAny = true
            } catch (se: SecurityException) {
                securityError = "Mock location permission was revoked in Developer Options."
                Log.w(TAG, "Lost fused mock permission", se)
            } catch (e: Exception) {
                Log.w(TAG, "Error pushing mock location to FusedLocationProvider", e)
            }
        }

        when {
            pushedAny -> InjectionResult.Success
            securityError != null -> InjectionResult.Error(securityError, isSecurityError = true)
            else -> InjectionResult.Error("No active mock location provider available.")
        }
    }

    @SuppressLint("MissingPermission")
    fun shutdown() {
        val toRemove = synchronized(providerLock) {
            val copy = registeredProviders.toList()
            registeredProviders.clear()
            copy
        }
        for (provider in toRemove) {
            try {
                locationManager.setTestProviderEnabled(provider, false)
            } catch (_: Exception) {
            }
            try {
                locationManager.removeTestProvider(provider)
            } catch (_: Exception) {
            }
        }

        if (fusedMockActive) {
            fusedMockActive = false
            try {
                fusedClient.setMockMode(false)
            } catch (_: Exception) {
            }
        }
    }

    private fun buildLocation(
        provider: String,
        latitude: Double,
        longitude: Double,
        altitudeMeters: Double,
        accuracyMeters: Float,
        bearingDeg: Float,
        speedMetersPerSec: Float,
        nowMs: Long,
        elapsedNanos: Long
    ): Location {
        val safeLat = latitude.takeIf { it.isFinite() }?.coerceIn(-90.0, 90.0) ?: 0.0
        val safeLng = longitude.takeIf { it.isFinite() }?.coerceIn(-180.0, 180.0) ?: 0.0
        val safeAlt = altitudeMeters.takeIf { it.isFinite() } ?: 0.0
        val safeAccuracy = accuracyMeters.takeIf { it.isFinite() }?.coerceAtLeast(1f) ?: 5f
        val safeBearing = bearingDeg.takeIf { it.isFinite() }?.let { ((it % 360f) + 360f) % 360f } ?: 0f
        val safeSpeed = speedMetersPerSec.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f

        return Location(provider).apply {
            this.latitude = safeLat
            this.longitude = safeLng
            this.altitude = safeAlt
            this.accuracy = safeAccuracy
            this.bearing = safeBearing
            this.speed = safeSpeed
            this.time = nowMs
            this.elapsedRealtimeNanos = elapsedNanos
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                this.verticalAccuracyMeters = (safeAccuracy * 1.4f).coerceAtLeast(1.5f)
                this.speedAccuracyMetersPerSecond = 0.5f
                this.bearingAccuracyDegrees = 3.0f
            }
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission", "WrongConstant")
    private fun addLegacyTestProvider(provider: String) {
        locationManager.addTestProvider(
            provider,
            false,
            false,
            false,
            false,
            true,
            true,
            true,
            Criteria.POWER_LOW,
            Criteria.ACCURACY_FINE
        )
    }

    private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation {
            // GMS Task cannot be aborted directly; guard callbacks via isActive so cancelled
            // callers unwind cleanly without resuming or retaining references.
        }
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener { exc ->
            if (cont.isActive) cont.resumeWithException(exc)
        }
        addOnCanceledListener {
            if (cont.isActive) cont.cancel()
        }
    }

    companion object {
        private const val TAG = "MockLocationInjector"
    }
}
