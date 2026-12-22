package com.example

import com.example.data.model.LatLngPoint
import com.example.util.GeoMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class GeoMathTest {

    @Test
    fun haversineMeters_knownDistances() {
        val zero = GeoMath.haversineMeters(40.7580, -73.9855, 40.7580, -73.9855)
        assertEquals(0.0, zero, 1e-6)

        // ~1 degree of latitude is ~111.19 km
        val oneDegLat = GeoMath.haversineMeters(0.0, 0.0, 1.0, 0.0)
        assertEquals(111_195.0, oneDegLat, 250.0)
    }

    @Test
    fun totalDistanceMeters_sumsSegments() {
        assertEquals(0.0, GeoMath.totalDistanceMeters(emptyList()), 1e-6)
        assertEquals(0.0, GeoMath.totalDistanceMeters(listOf(LatLngPoint(0.0, 0.0))), 1e-6)

        val points = listOf(
            LatLngPoint(0.0, 0.0),
            LatLngPoint(0.01, 0.0),
            LatLngPoint(0.02, 0.0)
        )
        val total = GeoMath.totalDistanceMeters(points)
        val single = GeoMath.haversineMeters(0.0, 0.0, 0.01, 0.0)
        assertEquals(single * 2.0, total, 1.0)
    }

    @Test
    fun bearingDegrees_cardinalDirections() {
        assertEquals(0f, GeoMath.bearingDegrees(0.0, 0.0, 1.0, 0.0), 0.1f)
        assertEquals(90f, GeoMath.bearingDegrees(0.0, 0.0, 0.0, 1.0), 0.1f)
        assertEquals(180f, GeoMath.bearingDegrees(1.0, 0.0, 0.0, 0.0), 0.1f)
        assertEquals(270f, GeoMath.bearingDegrees(0.0, 1.0, 0.0, 0.0), 0.1f)
    }

    @Test
    fun offsetPoint_matchesRequestedDistanceAndBearing() {
        val origin = LatLngPoint(40.7580, -73.9855)
        val moved = GeoMath.offsetPoint(origin.latitude, origin.longitude, 500.0, 90.0)
        val actualDist = GeoMath.haversineMeters(origin.latitude, origin.longitude, moved.latitude, moved.longitude)
        assertEquals(500.0, actualDist, 1.0)

        val zeroMove = GeoMath.offsetPoint(origin.latitude, origin.longitude, 0.0, 45.0)
        assertEquals(origin, zeroMove)
    }

    @Test
    fun interpolatePoint_clampsFraction() {
        val a = LatLngPoint(10.0, 20.0)
        val b = LatLngPoint(20.0, 40.0)
        assertEquals(a, GeoMath.interpolatePoint(a, b, -0.5))
        assertEquals(b, GeoMath.interpolatePoint(a, b, 1.5))
        assertEquals(LatLngPoint(15.0, 30.0), GeoMath.interpolatePoint(a, b, 0.5))
    }

    @Test
    fun parseCoordinates_validAndInvalidInputs() {
        val parsed = GeoMath.parseCoordinates("40.7580, -73.9855")
        assertNotNull(parsed)
        assertEquals(40.7580, parsed!!.latitude, 1e-6)
        assertEquals(-73.9855, parsed.longitude, 1e-6)

        val spaceSeparated = GeoMath.parseCoordinates("-33.8688 151.2093")
        assertNotNull(spaceSeparated)
        assertEquals(-33.8688, spaceSeparated!!.latitude, 1e-6)

        assertNull(GeoMath.parseCoordinates("95.0, 0.0"))
        assertNull(GeoMath.parseCoordinates("0.0, 190.0"))
        assertNull(GeoMath.parseCoordinates("Times Square"))
    }

    @Test
    fun formatting_alwaysUsesUsLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            assertEquals("40.75800, -73.98550", GeoMath.formatCoord(40.758, -73.9855, 5))
            assertEquals("4.5", GeoMath.formatDecimal(4.5, 1))
            assertEquals("250 m", GeoMath.formatDistance(250.0))
            assertEquals("1.25 km", GeoMath.formatDistance(1250.0))
            assertEquals("02:05", GeoMath.formatDuration(125))
            assertEquals("1:01:01", GeoMath.formatDuration(3661))
            assertEquals("--", GeoMath.formatEta(0.0, 10f))
            assertEquals("00:36", GeoMath.formatEta(100.0, 10f))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun bearingToCompass_mapsAllOctants() {
        assertEquals("N", GeoMath.bearingToCompass(0f))
        assertEquals("N", GeoMath.bearingToCompass(359f))
        assertEquals("NE", GeoMath.bearingToCompass(45f))
        assertEquals("E", GeoMath.bearingToCompass(90f))
        assertEquals("SE", GeoMath.bearingToCompass(135f))
        assertEquals("S", GeoMath.bearingToCompass(180f))
        assertEquals("SW", GeoMath.bearingToCompass(225f))
        assertEquals("W", GeoMath.bearingToCompass(270f))
        assertEquals("NW", GeoMath.bearingToCompass(315f))
        assertTrue(GeoMath.bearingToCompass(-90f) == "W")
    }

    @Test
    fun interpolatePoint_wrapsAcrossAntimeridian() {
        val west = LatLngPoint(0.0, 179.0)
        val east = LatLngPoint(0.0, -179.0)
        val mid = GeoMath.interpolatePoint(west, east, 0.5)
        assertEquals(0.0, mid.latitude, 1e-6)
        assertEquals(180.0, kotlin.math.abs(mid.longitude), 1e-6)
    }

    @Test
    fun offsetPoint_handlesExtremeLatitudesWithoutNaN() {
        val moved = GeoMath.offsetPoint(85.0, 179.9, 50_000.0, 45.0)
        assertTrue(moved.latitude.isFinite())
        assertTrue(moved.longitude.isFinite())
        assertTrue(moved.longitude in -180.0..180.0)
    }
}
