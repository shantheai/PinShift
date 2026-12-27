package com.example

import com.example.data.model.LatLngPoint
import com.example.data.model.RouteProfile
import com.example.data.remote.OsrmGeometryDto
import com.example.data.remote.OsrmRouteDto
import com.example.data.remote.OsrmRouteResponseDto
import com.example.data.remote.OsrmRoutingRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OsrmRoutingTest {

    @Test
    fun candidateUrls_usesLonLatOrderAndDrivingFallbackOnly() {
        val stops = listOf(
            LatLngPoint(28.612912, 77.229510),
            LatLngPoint(28.627981, 77.219023)
        )
        val driveUrls = OsrmRoutingRepository.candidateUrls(stops, RouteProfile.DRIVING)
        assertEquals(2, driveUrls.size)
        assertTrue(driveUrls[0].startsWith("https://routing.openstreetmap.de/routed-car/route/v1/driving/"))
        assertTrue(driveUrls[0].contains("77.229510,28.612912;77.219023,28.627981"))
        assertTrue(driveUrls[0].contains("overview=full&geometries=geojson"))
        assertTrue(driveUrls[1].startsWith("https://router.project-osrm.org/route/v1/driving/"))

        val walkUrls = OsrmRoutingRepository.candidateUrls(stops, RouteProfile.WALKING)
        assertEquals(1, walkUrls.size)
        assertTrue(walkUrls[0].startsWith("https://routing.openstreetmap.de/routed-foot/route/v1/driving/"))

        val bikeUrls = OsrmRoutingRepository.candidateUrls(stops, RouteProfile.CYCLING)
        assertEquals(1, bikeUrls.size)
        assertTrue(bikeUrls[0].startsWith("https://routing.openstreetmap.de/routed-bike/route/v1/driving/"))
    }

    @Test
    fun extractPoints_swapsGeoJsonOrderAndFiltersInvalidCoords() {
        val dto = OsrmRouteResponseDto(
            code = "Ok",
            routes = listOf(
                OsrmRouteDto(
                    distance = 1234.0,
                    duration = 120.0,
                    geometry = OsrmGeometryDto(
                        coordinates = listOf(
                            listOf(77.2295, 28.6129),
                            listOf(Double.NaN, 28.62),
                            listOf(190.0, 28.62),
                            listOf(77.2190, 28.6280)
                        )
                    )
                )
            )
        )
        val points = OsrmRoutingRepository.extractPoints(dto)
        assertNotNull(points)
        assertEquals(2, points!!.size)
        assertEquals(28.6129, points[0].latitude, 1e-6)
        assertEquals(77.2295, points[0].longitude, 1e-6)
        assertEquals(28.6280, points[1].latitude, 1e-6)
        assertEquals(77.2190, points[1].longitude, 1e-6)

        val errDto = dto.copy(code = "NoRoute")
        assertNull(OsrmRoutingRepository.extractPoints(errDto))
    }

    @Test
    fun buildEffectiveStops_closesOpenLoopOnly() {
        val openStops = listOf(
            LatLngPoint(28.6129, 77.2295),
            LatLngPoint(28.6280, 77.2190)
        )
        assertEquals(2, OsrmRoutingRepository.buildEffectiveStops(openStops, closeLoop = false).size)
        val closed = OsrmRoutingRepository.buildEffectiveStops(openStops, closeLoop = true)
        assertEquals(3, closed.size)
        assertEquals(openStops.first(), closed.last())

        val alreadyClosed = openStops + openStops.first()
        assertEquals(3, OsrmRoutingRepository.buildEffectiveStops(alreadyClosed, closeLoop = true).size)
    }

    @Test
    fun chunkWaypoints_overlapsJunctionStops() {
        val stops = (0 until 60).map { i -> LatLngPoint(28.6 + i * 0.001, 77.2) }
        val chunks = OsrmRoutingRepository.chunkWaypoints(stops, maxPerChunk = 25)
        assertEquals(3, chunks.size)
        assertEquals(25, chunks[0].size)
        assertEquals(25, chunks[1].size)
        assertEquals(12, chunks[2].size)
        assertEquals(chunks[0].last(), chunks[1].first())
        assertEquals(chunks[1].last(), chunks[2].first())
        assertEquals(stops.last(), chunks.last().last())
    }
}
