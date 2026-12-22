package com.example.util

import com.example.data.model.LatLngPoint
import java.util.Locale
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object GeoMath {
    private const val EARTH_RADIUS_METERS = 6371000.0

    fun haversineMeters(
        lat1: Double,
        lng1: Double,
        lat2: Double,
        lng2: Double
    ): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val a = (sin(dLat / 2) * sin(dLat / 2) +
            cos(rLat1) * cos(rLat2) * sin(dLng / 2) * sin(dLng / 2)).coerceIn(0.0, 1.0)
        val c = 2 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
        return EARTH_RADIUS_METERS * c
    }

    fun totalDistanceMeters(points: List<LatLngPoint>): Double {
        if (points.size < 2) return 0.0
        var total = 0.0
        for (i in 0 until points.lastIndex) {
            total += haversineMeters(
                points[i].latitude,
                points[i].longitude,
                points[i + 1].latitude,
                points[i + 1].longitude
            )
        }
        return total
    }

    fun bearingDegrees(
        lat1: Double,
        lng1: Double,
        lat2: Double,
        lng2: Double
    ): Float {
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val dLng = Math.toRadians(lng2 - lng1)
        val y = sin(dLng) * cos(rLat2)
        val x = cos(rLat1) * sin(rLat2) - sin(rLat1) * cos(rLat2) * cos(dLng)
        val deg = Math.toDegrees(atan2(y, x))
        return ((deg + 360.0) % 360.0).toFloat()
    }

    fun offsetPoint(
        lat: Double,
        lng: Double,
        distanceMeters: Double,
        bearingDeg: Double
    ): LatLngPoint {
        if (distanceMeters <= 0.0) return LatLngPoint(lat, lng)
        val angularDistance = distanceMeters / EARTH_RADIUS_METERS
        val rBearing = Math.toRadians(bearingDeg)
        val rLat1 = Math.toRadians(lat)
        val rLng1 = Math.toRadians(lng)

        val sinLat2 = (sin(rLat1) * cos(angularDistance) +
            cos(rLat1) * sin(angularDistance) * cos(rBearing)).coerceIn(-1.0, 1.0)
        val rLat2 = asin(sinLat2)
        val rLng2 = rLng1 + atan2(
            sin(rBearing) * sin(angularDistance) * cos(rLat1),
            cos(angularDistance) - sin(rLat1) * sin(rLat2)
        )

        val newLat = Math.toDegrees(rLat2).coerceIn(-85.0511, 85.0511)
        var newLng = Math.toDegrees(rLng2)
        while (newLng > 180.0) newLng -= 360.0
        while (newLng < -180.0) newLng += 360.0
        return LatLngPoint(newLat, newLng)
    }

    fun interpolatePoint(
        start: LatLngPoint,
        end: LatLngPoint,
        fraction: Double
    ): LatLngPoint {
        val t = fraction.coerceIn(0.0, 1.0)
        var deltaLng = end.longitude - start.longitude
        if (deltaLng > 180.0) deltaLng -= 360.0
        if (deltaLng < -180.0) deltaLng += 360.0
        var lng = start.longitude + deltaLng * t
        if (lng > 180.0) lng -= 360.0
        if (lng < -180.0) lng += 360.0
        return LatLngPoint(
            latitude = start.latitude + (end.latitude - start.latitude) * t,
            longitude = lng
        )
    }

    fun parseCoordinates(input: String): LatLngPoint? {
        val trimmed = input.trim()
        val match = Regex("^(-?\\d{1,2}(?:\\.\\d+)?)\\s*[,\\s]+\\s*(-?\\d{1,3}(?:\\.\\d+)?)$")
            .matchEntire(trimmed) ?: return null
        val lat = match.groupValues[1].toDoubleOrNull() ?: return null
        val lng = match.groupValues[2].toDoubleOrNull() ?: return null
        if (lat !in -85.0511..85.0511 || lng !in -180.0..180.0) return null
        return LatLngPoint(lat, lng)
    }

    fun formatCoord(lat: Double, lng: Double, decimals: Int = 5): String {
        val pattern = "%.${decimals}f, %.${decimals}f"
        return String.format(Locale.US, pattern, lat, lng)
    }

    fun formatDistance(meters: Double): String {
        return if (meters < 1000.0) {
            String.format(Locale.US, "%.0f m", meters)
        } else {
            String.format(Locale.US, "%.2f km", meters / 1000.0)
        }
    }

    fun formatDuration(totalSeconds: Long): String {
        val hrs = totalSeconds / 3600
        val mins = (totalSeconds % 3600) / 60
        val secs = totalSeconds % 60
        return if (hrs > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    fun formatEta(distanceMeters: Double, speedKmh: Float): String {
        if (distanceMeters <= 0 || speedKmh <= 0.1f) return "--"
        val metersPerSec = speedKmh / 3.6
        val seconds = (distanceMeters / metersPerSec).toLong().coerceAtLeast(1L)
        return formatDuration(seconds)
    }

    fun formatDecimal(value: Double, decimals: Int = 1): String {
        return String.format(Locale.US, "%.${decimals}f", value)
    }

    fun bearingToCompass(bearingDeg: Float): String {
        val directions = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val normalized = ((bearingDeg % 360f) + 360f) % 360f
        val idx = ((normalized + 22.5f) / 45f).toInt() % 8
        return directions[idx]
    }
}
