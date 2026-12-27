package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.model.LatLngPoint
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

sealed interface CurrentLocationResult {
    data class Success(val point: LatLngPoint) : CurrentLocationResult
    data object PermissionDenied : CurrentLocationResult
    data object LocationDisabled : CurrentLocationResult
    data object Unavailable : CurrentLocationResult
}

object CurrentLocationProvider {

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun isLocationEnabled(context: Context): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lm.isLocationEnabled
        } else {
            runCatching {
                lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                    lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            }.getOrDefault(false)
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(context: Context): CurrentLocationResult {
        if (!hasLocationPermission(context)) return CurrentLocationResult.PermissionDenied
        if (!isLocationEnabled(context)) return CurrentLocationResult.LocationDisabled

        val appCtx = context.applicationContext
        val fused = runCatching { LocationServices.getFusedLocationProviderClient(appCtx) }.getOrNull()

        // 1. Fresh high-accuracy fix from FusedLocationProviderClient (8s ceiling)
        if (fused != null) {
            val fresh = withTimeoutOrNull(8_000L) {
                val cts = CancellationTokenSource()
                try {
                    fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                        .awaitNullable(onCancel = { cts.cancel() })
                } catch (_: SecurityException) {
                    null
                } catch (_: Exception) {
                    null
                }
            }
            if (fresh != null && isValidLocation(fresh)) {
                return CurrentLocationResult.Success(LatLngPoint(fresh.latitude, fresh.longitude))
            }

            // 2. Fallback to fused lastLocation
            val lastFused = withTimeoutOrNull(3_000L) {
                try {
                    fused.lastLocation.awaitNullable()
                } catch (_: SecurityException) {
                    null
                } catch (_: Exception) {
                    null
                }
            }
            if (lastFused != null && isValidLocation(lastFused)) {
                return CurrentLocationResult.Success(LatLngPoint(lastFused.latitude, lastFused.longitude))
            }
        }

        // 3. Fallback to framework LocationManager last-known fix (works on de-Googled devices)
        val lm = appCtx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (lm != null) {
            val candidates = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            ).mapNotNull { provider ->
                runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
            }.filter(::isValidLocation)
            val best: Location? = candidates.maxByOrNull { it.time }
            if (best != null) {
                return CurrentLocationResult.Success(LatLngPoint(best.latitude, best.longitude))
            }
        }

        return CurrentLocationResult.Unavailable
    }

    private fun isValidLocation(loc: Location): Boolean =
        loc.latitude.isFinite() && loc.longitude.isFinite() &&
            loc.latitude in -90.0..90.0 && loc.longitude in -180.0..180.0

    private suspend fun <T> Task<T>.awaitNullable(onCancel: (() -> Unit)? = null): T? =
        suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { onCancel?.invoke() }
            addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }
            addOnFailureListener {
                if (cont.isActive) cont.resume(null)
            }
            addOnCanceledListener {
                if (cont.isActive) cont.resume(null)
            }
        }
}
