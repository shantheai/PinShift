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

    @Test
    fun parseCoordinates_dmsAndDdmAndHemisphereFormats() {
        // India Gate in DMS with Unicode primes and non-breaking space
        val dms = GeoMath.parseCoordinates("28°36′46.5″N\u00A077°13′46.2″E")
        assertNotNull(dms)
        assertEquals(28.612917, dms!!.latitude, 1e-4)
        assertEquals(77.229500, dms.longitude, 1e-4)

        // Hemisphere prefix DMS
        val dmsPrefix = GeoMath.parseCoordinates("N 28° 36' 46.5\", E 77° 13' 46.2\"")
        assertNotNull(dmsPrefix)
        assertEquals(28.612917, dmsPrefix!!.latitude, 1e-4)
        assertEquals(77.229500, dmsPrefix.longitude, 1e-4)

        // DDM (degrees decimal minutes)
        val ddm = GeoMath.parseCoordinates("28° 36.775' N, 77° 13.770' E")
        assertNotNull(ddm)
        assertEquals(28.612917, ddm!!.latitude, 1e-4)
        assertEquals(77.229500, ddm.longitude, 1e-4)

        // Decimal with degree symbols and hemisphere letters (Sydney)
        val decHemi = GeoMath.parseCoordinates("33.8688° S, 151.2093° E")
        assertNotNull(decHemi)
        assertEquals(-33.8688, decHemi!!.latitude, 1e-4)
        assertEquals(151.2093, decHemi.longitude, 1e-4)
    }

    @Test
    fun parseCoordinates_signedParenthesizedLabeledAndEmbedded() {
        val parens = GeoMath.parseCoordinates("(+28.612912, +77.229510)")
        assertNotNull(parens)
        assertEquals(28.612912, parens!!.latitude, 1e-6)
        assertEquals(77.229510, parens.longitude, 1e-6)

        val labeled = GeoMath.parseCoordinates("lat: 28.612912, lng: 77.229510")
        assertNotNull(labeled)
        assertEquals(28.612912, labeled!!.latitude, 1e-6)
        assertEquals(77.229510, labeled.longitude, 1e-6)

        val embedded = GeoMath.parseCoordinates("Dropped pin 28.612912, 77.229510 New Delhi")
        assertNotNull(embedded)
        assertEquals(28.612912, embedded!!.latitude, 1e-6)
        assertEquals(77.229510, embedded.longitude, 1e-6)

        // Must NOT falsely parse normal street addresses
        assertNull(GeoMath.parseCoordinates("12, 4th Main Road, Bengaluru"))
    }

    @Test
    fun parseCoordinates_mapsUrlsAndGeoUris() {
        val geo = GeoMath.parseCoordinates("geo:28.612912,77.229510?z=16")
        assertNotNull(geo)
        assertEquals(28.612912, geo!!.latitude, 1e-6)
        assertEquals(77.229510, geo.longitude, 1e-6)

        val gmapsQuery = GeoMath.parseCoordinates("https://www.google.com/maps?q=28.612912,77.229510")
        assertNotNull(gmapsQuery)
        assertEquals(28.612912, gmapsQuery!!.latitude, 1e-6)

        // !3d!4d exact pin must take precedence over @ viewport center
        val gmapsPlace = GeoMath.parseCoordinates(
            "https://www.google.com/maps/place/Test/@28.600000,77.200000,15z/data=!3m1!4b1!4m5!3m4!1s0x0:0x0!8m2!3d28.612912!4d77.229510"
        )
        assertNotNull(gmapsPlace)
        assertEquals(28.612912, gmapsPlace!!.latitude, 1e-6)
        assertEquals(77.229510, gmapsPlace.longitude, 1e-6)

        val osm = GeoMath.parseCoordinates("https://www.openstreetmap.org/?mlat=28.612912&mlon=77.229510#map=16/28.61/77.22")
        assertNotNull(osm)
        assertEquals(28.612912, osm!!.latitude, 1e-6)
        assertEquals(77.229510, osm.longitude, 1e-6)
    }

    @Test
    fun parseCoordinates_mgrsAndUtmGridReferences() {
        // Times Square NYC in spaced MGRS (18T WL 85633 12388) -> 40.7580, -73.9855
        val nyc = GeoMath.parseCoordinates("18T WL 85633 12388")
        assertNotNull(nyc)
        assertEquals(40.7580, nyc!!.latitude, 0.0002)
        assertEquals(-73.9855, nyc.longitude, 0.0002)

        // India Gate New Delhi in compact MGRS (43RGM1798767131) -> 28.6129, 77.2295
        val delhiMgrs = GeoMath.parseCoordinates("GR: 43RGM1798767131")
        assertNotNull(delhiMgrs)
        assertEquals(28.6129, delhiMgrs!!.latitude, 0.0002)
        assertEquals(77.2295, delhiMgrs.longitude, 0.0002)

        // India Gate New Delhi in UTM (43R 717987 3167131) -> 28.6129, 77.2295
        val delhiUtm = GeoMath.parseCoordinates("43R 717987 3167131")
        assertNotNull(delhiUtm)
        assertEquals(28.6129, delhiUtm!!.latitude, 0.0002)
        assertEquals(77.2295, delhiUtm.longitude, 0.0002)

        // Northern India MGRS band S (32°-40°N) must NOT be flipped into Southern hemisphere
        val kashmir = GeoMath.parseCoordinates("43S 481500 3772000")
        assertNotNull(kashmir)
        assertTrue("Expected northern latitude for 43S, got ${kashmir!!.latitude}", kashmir.latitude > 30.0)
    }

    @Test
    fun parseCoordinates_encodedUrlsAndExtraFormats() {
        val encoded = GeoMath.parseCoordinates("https://maps.google.com/?q=loc:28.612912%2C77.229510")
        assertNotNull(encoded)
        assertEquals(28.612912, encoded!!.latitude, 1e-6)
        assertEquals(77.229510, encoded.longitude, 1e-6)

        val apiQuery = GeoMath.parseCoordinates("https://www.google.com/maps/search/?api=1&query=28.612912%2C%2077.229510")
        assertNotNull(apiQuery)
        assertEquals(28.612912, apiQuery!!.latitude, 1e-6)
        assertEquals(77.229510, apiQuery.longitude, 1e-6)

        val slashMgrs = GeoMath.parseCoordinates("43R GM 17987/67131")
        assertNotNull(slashMgrs)
        assertEquals(28.6129, slashMgrs!!.latitude, 0.0002)
        assertEquals(77.2295, slashMgrs.longitude, 0.0002)

        val colonUtm = GeoMath.parseCoordinates("43R E:717987 N:3167131")
        assertNotNull(colonUtm)
        assertEquals(28.6129, colonUtm!!.latitude, 0.0002)
        assertEquals(77.2295, colonUtm.longitude, 0.0002)

        // Word-boundary safety: must not falsely parse street-like text
        assertNull(GeoMath.parseCoordinates("12North 34East Street"))
    }

    @Test
    fun formatEta_handlesNonFiniteValues() {
        assertEquals("--", GeoMath.formatEta(Double.NaN, 10f))
        assertEquals("--", GeoMath.formatEta(100.0, Float.NaN))
        assertEquals("--", GeoMath.formatEta(Double.POSITIVE_INFINITY, 10f))
        assertEquals("--", GeoMath.formatEta(100.0, Float.POSITIVE_INFINITY))
    }

    @Test
    fun findNearestPointIndex_returnsClosestVertex() {
        val path = listOf(
            LatLngPoint(28.6100, 77.2200),
            LatLngPoint(28.6150, 77.2250),
            LatLngPoint(28.6200, 77.2300)
        )
        assertEquals(0, GeoMath.findNearestPointIndex(path, LatLngPoint(28.6101, 77.2201)))
        assertEquals(1, GeoMath.findNearestPointIndex(path, LatLngPoint(28.6149, 77.2252)))
        assertEquals(2, GeoMath.findNearestPointIndex(path, LatLngPoint(28.6250, 77.2350)))
        assertEquals(0, GeoMath.findNearestPointIndex(emptyList(), LatLngPoint(0.0, 0.0)))
    }

    @Test
    fun downsamplePath_preservesEndpointsAndCapsSize() {
        val dense = (0 until 100).map { i -> LatLngPoint(28.0 + i * 0.001, 77.0) }
        val reduced = GeoMath.downsamplePath(dense, maxPoints = 10)
        assertEquals(10, reduced.size)
        assertEquals(dense.first(), reduced.first())
        assertEquals(dense.last(), reduced.last())
        assertEquals(dense, GeoMath.downsamplePath(dense, maxPoints = 200))
    }
}
