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

    fun findNearestPointIndex(path: List<LatLngPoint>, target: LatLngPoint): Int {
        if (path.isEmpty()) return 0
        var bestIdx = 0
        var bestDist = Double.POSITIVE_INFINITY
        for (i in path.indices) {
            val d = haversineMeters(
                path[i].latitude,
                path[i].longitude,
                target.latitude,
                target.longitude
            )
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        return bestIdx
    }

    fun downsamplePath(points: List<LatLngPoint>, maxPoints: Int): List<LatLngPoint> {
        if (maxPoints < 2 || points.size <= maxPoints) return points
        val result = ArrayList<LatLngPoint>(maxPoints)
        val lastIdx = points.lastIndex
        for (i in 0 until maxPoints) {
            val srcIdx = ((i.toLong() * lastIdx) / (maxPoints - 1)).toInt().coerceIn(0, lastIdx)
            result.add(points[srcIdx])
        }
        return result
    }

    private const val WEB_MERCATOR_MAX_LAT = 85.0511
    private const val WGS84_A = 6378137.0
    private const val WGS84_F = 1.0 / 298.257223563
    private const val WGS84_E2 = WGS84_F * (2.0 - WGS84_F)
    private const val UTM_K0 = 0.9996
    private const val MGRS_BAND_LETTERS = "CDEFGHJKLMNPQRSTUVWX"
    private const val MGRS_ROW_LETTERS = "ABCDEFGHJKLMNPQRSTUV"
    private val MGRS_COL_SETS = arrayOf("ABCDEFGH", "JKLMNPQR", "STUVWXYZ")

    private val NUM = """[+-]?\d+(?:\.\d+)?"""
    private val URL_3D_4D_REGEX = Regex("""!3d($NUM)!4d($NUM)""")
    private val URL_OSM_MLAT_REGEX = Regex("""mlat=($NUM).*?mlon=($NUM)""", RegexOption.IGNORE_CASE)
    private val URL_AT_REGEX = Regex("""@($NUM),($NUM)""")
    private val URL_PARAM_REGEX = Regex("""(?:[?&#](?:q|query|ll|center|loc|destination|daddr)=|geo:)(?:loc:)?($NUM)\s*[,+]\s*($NUM)""", RegexOption.IGNORE_CASE)
    private val URL_HASH_MAP_REGEX = Regex("""#map=\d+(?:\.\d+)?/($NUM)/($NUM)""", RegexOption.IGNORE_CASE)
    private val LABELED_DEC_REGEX = Regex("""(?:lat(?:itude)?\s*[:=]\s*)?($NUM)\s*°?\s*[,;\s/]+\s*(?:lon(?:g(?:itude)?)?|lng)\s*[:=]\s*($NUM)\s*°?""", RegexOption.IGNORE_CASE)
    private val DMS_SUFFIX_REGEX = Regex("""(\d{1,2})\s*[°d]\s*(\d{1,2})\s*['m]\s*(\d{1,2}(?:\.\d+)?)\s*["s]?\s*([NS])(?![A-Za-z])\s*[,;\s/]*\s*(\d{1,3})\s*[°d]\s*(\d{1,2})\s*['m]\s*(\d{1,2}(?:\.\d+)?)\s*["s]?\s*([EW])(?![A-Za-z])""", RegexOption.IGNORE_CASE)
    private val DMS_PREFIX_REGEX = Regex("""(?<![A-Za-z])([NS])\s*(\d{1,2})\s*[°d]\s*(\d{1,2})\s*['m]\s*(\d{1,2}(?:\.\d+)?)\s*["s]?\s*[,;\s/]*\s*([EW])\s*(\d{1,3})\s*[°d]\s*(\d{1,2})\s*['m]\s*(\d{1,2}(?:\.\d+)?)\s*["s]?(?![A-Za-z])""", RegexOption.IGNORE_CASE)
    private val DDM_SUFFIX_REGEX = Regex("""(\d{1,2})\s*[°d]\s*(\d{1,2}(?:\.\d+)?)\s*['m]?\s*([NS])(?![A-Za-z])\s*[,;\s/]*\s*(\d{1,3})\s*[°d]\s*(\d{1,2}(?:\.\d+)?)\s*['m]?\s*([EW])(?![A-Za-z])""", RegexOption.IGNORE_CASE)
    private val DDM_PREFIX_REGEX = Regex("""(?<![A-Za-z])([NS])\s*(\d{1,2})\s*[°d\s]\s*(\d{1,2}(?:\.\d+)?)\s*['m]?\s*[,;\s/]*\s*([EW])\s*(\d{1,3})\s*[°d\s]\s*(\d{1,2}(?:\.\d+)?)\s*['m]?(?![A-Za-z])""", RegexOption.IGNORE_CASE)
    private val DEC_SUFFIX_REGEX = Regex("""(?<![A-Za-z\d])(\d{1,2}(?:\.\d+)?)\s*°?\s*([NS])(?![A-Za-z])\s*[,;\s/]+\s*(\d{1,3}(?:\.\d+)?)\s*°?\s*([EW])(?![A-Za-z])""", RegexOption.IGNORE_CASE)
    private val DEC_PREFIX_REGEX = Regex("""(?<![A-Za-z\d])([NS])\s*(\d{1,2}(?:\.\d+)?)\s*°?\s*[,;\s/]+\s*([EW])\s*(\d{1,3}(?:\.\d+)?)(?![A-Za-z])""", RegexOption.IGNORE_CASE)
    private val PLAIN_DEC_REGEX = Regex("""^\s*\(?\s*([+-]?\d{1,2}(?:\.\d+)?)\s*°?\s*[,;\s/]+\s*([+-]?\d{1,3}(?:\.\d+)?)\s*°?\s*\)?\s*$""")
    private val EMBEDDED_DEC_REGEX = Regex("""(?<!\d)([+-]?\d{1,2}\.\d{3,})\s*[,;\s]+\s*([+-]?\d{1,3}\.\d{3,})(?!\d)""")
    private val MGRS_REGEX = Regex("""(?:^|\b)(\d{1,2})\s*([C-HJ-NP-X])\s*([A-HJ-NP-Z]{2})\s*(\d{1,5}[\s/-]+\d{1,5}|\d{2,10})(?:\b|$)""", RegexOption.IGNORE_CASE)
    private val UTM_REGEX = Regex("""(?:^|\b)(\d{1,2})\s*([C-HJ-NP-XNS])\s+(?:E\s*[:=]?\s*)?(\d{5,7}(?:\.\d+)?)\s*E?\s*[,;\s/]+\s*(?:N\s*[:=]?\s*)?(\d{5,8}(?:\.\d+)?)\s*N?(?:\b|$)""", RegexOption.IGNORE_CASE)

    fun parseCoordinates(input: String): LatLngPoint? {
        val normalized = normalizeCoordInput(input)
        if (normalized.isEmpty()) return null

        // 1. Check URLs / geo: URIs first (Google Maps !3d!4d pin takes priority over @ viewport)
        parseUrlCoordinates(normalized)?.let { return it }

        // 2. Check plain / signed / parenthesized decimal degrees
        PLAIN_DEC_REGEX.matchEntire(normalized)?.let { m ->
            val lat = m.groupValues[1].toDoubleOrNull() ?: return@let
            val lng = m.groupValues[2].toDoubleOrNull() ?: return@let
            return validLatLng(lat, lng)
        }

        // 3. Check labeled decimal degrees (e.g. "lat: 28.6139, lng: 77.2090")
        LABELED_DEC_REGEX.find(normalized)?.let { m ->
            val lat = m.groupValues[1].toDoubleOrNull() ?: return@let
            val lng = m.groupValues[2].toDoubleOrNull() ?: return@let
            validLatLng(lat, lng)?.let { return it }
        }

        // 4. Check DMS (suffix then prefix)
        DMS_SUFFIX_REGEX.find(normalized)?.let { m ->
            val lat = dmsToDecimal(m.groupValues[1], m.groupValues[2], m.groupValues[3], m.groupValues[4]) ?: return@let
            val lng = dmsToDecimal(m.groupValues[5], m.groupValues[6], m.groupValues[7], m.groupValues[8]) ?: return@let
            validLatLng(lat, lng)?.let { return it }
        }
        DMS_PREFIX_REGEX.find(normalized)?.let { m ->
            val lat = dmsToDecimal(m.groupValues[2], m.groupValues[3], m.groupValues[4], m.groupValues[1]) ?: return@let
            val lng = dmsToDecimal(m.groupValues[6], m.groupValues[7], m.groupValues[8], m.groupValues[5]) ?: return@let
            validLatLng(lat, lng)?.let { return it }
        }

        // 5. Check DDM (degrees + decimal minutes)
        DDM_SUFFIX_REGEX.find(normalized)?.let { m ->
            val lat = ddmToDecimal(m.groupValues[1], m.groupValues[2], m.groupValues[3]) ?: return@let
            val lng = ddmToDecimal(m.groupValues[4], m.groupValues[5], m.groupValues[6]) ?: return@let
            validLatLng(lat, lng)?.let { return it }
        }
        DDM_PREFIX_REGEX.find(normalized)?.let { m ->
            val lat = ddmToDecimal(m.groupValues[2], m.groupValues[3], m.groupValues[1]) ?: return@let
            val lng = ddmToDecimal(m.groupValues[5], m.groupValues[6], m.groupValues[4]) ?: return@let
            validLatLng(lat, lng)?.let { return it }
        }

        // 6. Check decimal degrees with hemisphere letters (e.g. "28.6139° N, 77.2090° E")
        DEC_SUFFIX_REGEX.find(normalized)?.let { m ->
            val latMag = m.groupValues[1].toDoubleOrNull() ?: return@let
            val lngMag = m.groupValues[3].toDoubleOrNull() ?: return@let
            val lat = if (m.groupValues[2].equals("S", true)) -latMag else latMag
            val lng = if (m.groupValues[4].equals("W", true)) -lngMag else lngMag
            validLatLng(lat, lng)?.let { return it }
        }
        DEC_PREFIX_REGEX.find(normalized)?.let { m ->
            val latMag = m.groupValues[2].toDoubleOrNull() ?: return@let
            val lngMag = m.groupValues[4].toDoubleOrNull() ?: return@let
            val lat = if (m.groupValues[1].equals("S", true)) -latMag else latMag
            val lng = if (m.groupValues[3].equals("W", true)) -lngMag else lngMag
            validLatLng(lat, lng)?.let { return it }
        }

        // 7. Check MGRS Grid Reference (e.g. "43R FM 12345 67890" or "43RFM1234567890")
        parseMgrs(normalized)?.let { return it }

        // 8. Check UTM coordinates (e.g. "43R 716058 3167054")
        parseUtm(normalized)?.let { return it }

        // 9. Fallback: embedded high-precision decimal coordinate pair (e.g. "Pin 28.612912, 77.229510 India Gate")
        EMBEDDED_DEC_REGEX.find(normalized)?.let { m ->
            val lat = m.groupValues[1].toDoubleOrNull() ?: return@let
            val lng = m.groupValues[2].toDoubleOrNull() ?: return@let
            validLatLng(lat, lng)?.let { return it }
        }

        return null
    }

    private fun normalizeCoordInput(input: String): String =
        input
            .replace('\u00A0', ' ')
            .replace('\u202F', ' ')
            .replace('\u2007', ' ')
            .replace('\u2009', ' ')
            .replace('\n', ' ')
            .replace('\r', ' ')
            .replace('\t', ' ')
            .replace('º', '°')
            .replace('˚', '°')
            .replace('′', '\'')
            .replace('’', '\'')
            .replace('‘', '\'')
            .replace('´', '\'')
            .replace('″', '"')
            .replace('”', '"')
            .replace('“', '"')
            .replace('−', '-')
            .replace('–', '-')
            .trim()

    private fun parseUrlCoordinates(input: String): LatLngPoint? {
        val decoded = input
            .replace("%2C", ",", ignoreCase = true)
            .replace("%20", " ", ignoreCase = true)
            .replace("%2B", "+", ignoreCase = true)
            .replace("%3A", ":", ignoreCase = true)
        for (regex in listOf(URL_3D_4D_REGEX, URL_OSM_MLAT_REGEX, URL_PARAM_REGEX, URL_HASH_MAP_REGEX, URL_AT_REGEX)) {
            regex.find(decoded)?.let { m ->
                val lat = m.groupValues[1].toDoubleOrNull() ?: return@let
                val lng = m.groupValues[2].toDoubleOrNull() ?: return@let
                validLatLng(lat, lng)?.let { return it }
            }
        }
        return null
    }

    private fun dmsToDecimal(degStr: String, minStr: String, secStr: String, hemi: String): Double? {
        val deg = degStr.toDoubleOrNull() ?: return null
        val min = minStr.toDoubleOrNull() ?: return null
        val sec = secStr.toDoubleOrNull() ?: return null
        if (min >= 60.0 || sec >= 60.0) return null
        val magnitude = deg + min / 60.0 + sec / 3600.0
        return if (hemi.equals("S", true) || hemi.equals("W", true)) -magnitude else magnitude
    }

    private fun ddmToDecimal(degStr: String, minStr: String, hemi: String): Double? {
        val deg = degStr.toDoubleOrNull() ?: return null
        val min = minStr.toDoubleOrNull() ?: return null
        if (min >= 60.0) return null
        val magnitude = deg + min / 60.0
        return if (hemi.equals("S", true) || hemi.equals("W", true)) -magnitude else magnitude
    }

    private fun validLatLng(lat: Double, lng: Double): LatLngPoint? {
        if (!lat.isFinite() || !lng.isFinite()) return null
        if (lat !in -WEB_MERCATOR_MAX_LAT..WEB_MERCATOR_MAX_LAT || lng !in -180.0..180.0) return null
        return LatLngPoint(lat, lng)
    }

    private fun parseMgrs(input: String): LatLngPoint? {
        val match = MGRS_REGEX.find(input) ?: return null
        val zone = match.groupValues[1].toIntOrNull() ?: return null
        if (zone !in 1..60) return null
        val bandChar = match.groupValues[2].uppercase()[0]
        val bandIdx = MGRS_BAND_LETTERS.indexOf(bandChar)
        if (bandIdx < 0) return null

        val sq = match.groupValues[3].uppercase()
        val colChar = sq[0]
        val rowChar = sq[1]

        val rawDigits = match.groupValues[4].trim()
        val (eStr, nStr) = if (rawDigits.any { it.isWhitespace() || it == '/' || it == '-' }) {
            val parts = rawDigits.split(Regex("""[\s/-]+""")).filter { it.isNotEmpty() }
            if (parts.size != 2 || parts[0].length != parts[1].length) return null
            parts[0] to parts[1]
        } else {
            if (rawDigits.length % 2 != 0) return null
            val half = rawDigits.length / 2
            rawDigits.substring(0, half) to rawDigits.substring(half)
        }
        if (eStr.length !in 1..5) return null

        val colSet = MGRS_COL_SETS[(zone - 1) % 3]
        val colIdx = colSet.indexOf(colChar)
        if (colIdx < 0) return null

        val rowOriginOffset = if (zone % 2 == 0) 5 else 0
        val rawRowIdx = MGRS_ROW_LETTERS.indexOf(rowChar)
        if (rawRowIdx < 0) return null
        val rowIdx = (rawRowIdx - rowOriginOffset + 20) % 20

        val scale = Math.pow(10.0, (5 - eStr.length).toDouble())
        val easting = (colIdx + 1) * 100_000.0 + eStr.toDouble() * scale
        val northingBase = rowIdx * 100_000.0 + nStr.toDouble() * scale

        val minBandLat = -80.0 + bandIdx * 8.0
        val isNorth = bandChar >= 'N'
        val approxBandNorthing = approxMinBandNorthing(minBandLat, isNorth)
        var northing = northingBase
        while (northing < approxBandNorthing - 100_000.0) {
            northing += 2_000_000.0
        }

        return utmToLatLng(zone, isNorth, easting, northing)
    }

    private fun parseUtm(input: String): LatLngPoint? {
        val match = UTM_REGEX.find(input) ?: return null
        val zone = match.groupValues[1].toIntOrNull() ?: return null
        if (zone !in 1..60) return null
        val bandOrHemi = match.groupValues[2].uppercase()[0]
        val easting = match.groupValues[3].toDoubleOrNull() ?: return null
        val northing = match.groupValues[4].toDoubleOrNull() ?: return null
        if (easting !in 100_000.0..900_000.0 || northing !in 0.0..10_000_000.0) return null
        val isNorth = when (bandOrHemi) {
            'N' -> true
            // Disambiguate MGRS band S (32°-40°N, northing ~3.5-4.4M) from Southern hemisphere S (>5.0M)
            'S' -> northing < 5_000_000.0
            else -> bandOrHemi >= 'N'
        }
        return utmToLatLng(zone, isNorth, easting, northing)
    }

    private fun approxMinBandNorthing(minLatDeg: Double, isNorth: Boolean): Double {
        val lat = Math.toRadians(minLatDeg)
        val e2 = WGS84_E2
        val e4 = e2 * e2
        val e6 = e4 * e2
        val m = WGS84_A * (
            (1.0 - e2 / 4.0 - 3.0 * e4 / 64.0 - 5.0 * e6 / 256.0) * lat -
                (3.0 * e2 / 8.0 + 3.0 * e4 / 32.0 + 45.0 * e6 / 1024.0) * sin(2.0 * lat) +
                (15.0 * e4 / 256.0 + 45.0 * e6 / 1024.0) * sin(4.0 * lat) -
                (35.0 * e6 / 3072.0) * sin(6.0 * lat)
            )
        val northing = UTM_K0 * m
        return if (isNorth) northing else northing + 10_000_000.0
    }

    private fun utmToLatLng(zone: Int, isNorth: Boolean, easting: Double, northing: Double): LatLngPoint? {
        val x = easting - 500_000.0
        val y = if (isNorth) northing else northing - 10_000_000.0

        val e2 = WGS84_E2
        val e4 = e2 * e2
        val e6 = e4 * e2
        val ep2 = e2 / (1.0 - e2)

        val m = y / UTM_K0
        val mu = m / (WGS84_A * (1.0 - e2 / 4.0 - 3.0 * e4 / 64.0 - 5.0 * e6 / 256.0))
        val e1 = (1.0 - sqrt(1.0 - e2)) / (1.0 + sqrt(1.0 - e2))

        val phi1 = mu +
            (3.0 * e1 / 2.0 - 27.0 * e1 * e1 * e1 / 32.0) * sin(2.0 * mu) +
            (21.0 * e1 * e1 / 16.0 - 55.0 * e1 * e1 * e1 * e1 / 32.0) * sin(4.0 * mu) +
            (151.0 * e1 * e1 * e1 / 96.0) * sin(6.0 * mu) +
            (1097.0 * e1 * e1 * e1 * e1 / 512.0) * sin(8.0 * mu)

        val sinPhi = sin(phi1)
        val cosPhi = cos(phi1)
        val tanPhi = sinPhi / cosPhi
        val c1 = ep2 * cosPhi * cosPhi
        val t1 = tanPhi * tanPhi
        val n1 = WGS84_A / sqrt(1.0 - e2 * sinPhi * sinPhi)
        val r1 = WGS84_A * (1.0 - e2) / Math.pow(1.0 - e2 * sinPhi * sinPhi, 1.5)
        val d = x / (n1 * UTM_K0)

        val d2 = d * d
        val d3 = d2 * d
        val d4 = d2 * d2
        val d5 = d4 * d
        val d6 = d4 * d2

        val latRad = phi1 - (n1 * tanPhi / r1) * (
            d2 / 2.0 -
                (5.0 + 3.0 * t1 + 10.0 * c1 - 4.0 * c1 * c1 - 9.0 * ep2) * d4 / 24.0 +
                (61.0 + 90.0 * t1 + 298.0 * c1 + 45.0 * t1 * t1 - 252.0 * ep2 - 3.0 * c1 * c1) * d6 / 720.0
            )
        val lonOrigin = Math.toRadians(((zone - 1) * 6 - 180 + 3).toDouble())
        val lngRad = lonOrigin + (
            d -
                (1.0 + 2.0 * t1 + c1) * d3 / 6.0 +
                (5.0 - 2.0 * c1 + 28.0 * t1 - 3.0 * c1 * c1 + 8.0 * ep2 + 24.0 * t1 * t1) * d5 / 120.0
            ) / cosPhi

        return validLatLng(Math.toDegrees(latRad), Math.toDegrees(lngRad))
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
        if (!distanceMeters.isFinite() || !speedKmh.isFinite() ||
            distanceMeters <= 0.0 || speedKmh <= 0.1f
        ) {
            return "--"
        }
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
