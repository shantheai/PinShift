package com.example

import com.example.data.model.LatLngPoint
import com.example.data.model.LoopMode
import com.example.service.RouteWalker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteWalkerTest {

    private val threePointRoute = listOf(
        LatLngPoint(40.7500, -73.9800),
        LatLngPoint(40.7510, -73.9800), // ~111 m north
        LatLngPoint(40.7520, -73.9800)  // ~222 m north
    )

    @Test(expected = IllegalArgumentException::class)
    fun constructor_rejectsSinglePoint() {
        RouteWalker(listOf(LatLngPoint(0.0, 0.0)))
    }

    @Test
    fun oneWay_finishesAtLastWaypoint() {
        val walker = RouteWalker(threePointRoute)
        val result = walker.step(distanceMeters = 5000.0, loopMode = LoopMode.ONE_WAY)
        assertTrue(result.finished)
        assertEquals(threePointRoute.lastIndex, result.waypointIndex)
        assertEquals(threePointRoute.last().latitude, result.position.latitude, 1e-6)
    }

    @Test
    fun loop_wrapsBackToStart() {
        val walker = RouteWalker(threePointRoute)
        val halfSeg = walker.totalDistanceMeters * 0.25
        val res1 = walker.step(distanceMeters = halfSeg, loopMode = LoopMode.LOOP)
        assertFalse(res1.finished)

        val resWrap = walker.step(distanceMeters = walker.totalDistanceMeters * 0.9, loopMode = LoopMode.LOOP)
        assertFalse(resWrap.finished)
        assertEquals(1, walker.direction)
        assertTrue(resWrap.distanceCoveredMeters < walker.totalDistanceMeters)
    }

    @Test
    fun pingPong_reversesAtBothEnds() {
        val walker = RouteWalker(threePointRoute)
        // Reach end -> flips to reverse (-1)
        walker.step(distanceMeters = walker.totalDistanceMeters + 10.0, loopMode = LoopMode.PING_PONG)
        assertEquals(-1, walker.direction)

        // Travel past start -> flips back forward (+1)
        walker.step(distanceMeters = walker.totalDistanceMeters + 10.0, loopMode = LoopMode.PING_PONG)
        assertEquals(1, walker.direction)
    }

    @Test
    fun bug01_regression_switchingFromPingPongReverseToLoopDoesNotHang() {
        val walker = RouteWalker(threePointRoute)
        // Enter reverse direction at the far end under PING_PONG
        walker.step(distanceMeters = walker.totalDistanceMeters + 5.0, loopMode = LoopMode.PING_PONG)
        assertEquals(-1, walker.direction)

        // Switch mid-route to LOOP and walk far past waypoint 0
        val result = walker.step(distanceMeters = walker.totalDistanceMeters * 2.5, loopMode = LoopMode.LOOP)
        assertFalse(result.finished)
        assertEquals(1, walker.direction)
        assertTrue(result.waypointIndex in threePointRoute.indices)
    }

    @Test
    fun switchingFromFinishedOneWayToLoop_resumesMovement() {
        val walker = RouteWalker(threePointRoute)
        val done = walker.step(distanceMeters = walker.totalDistanceMeters + 100.0, loopMode = LoopMode.ONE_WAY)
        assertTrue(done.finished)

        val resumed = walker.step(distanceMeters = 50.0, loopMode = LoopMode.LOOP)
        assertFalse(resumed.finished)
        assertEquals(1, walker.direction)
    }

    @Test
    fun jumpTo_clampsAndResetsDirectionAndFinishedFlag() {
        val walker = RouteWalker(threePointRoute)
        walker.step(distanceMeters = walker.totalDistanceMeters + 100.0, loopMode = LoopMode.ONE_WAY)
        assertTrue(walker.finishedOneWay)

        walker.jumpTo(99)
        assertEquals(threePointRoute.lastIndex, walker.currentIndex)
        assertFalse(walker.finishedOneWay)
        assertEquals(1, walker.direction)

        walker.jumpTo(-5)
        assertEquals(0, walker.currentIndex)
        assertEquals(0.0, walker.segmentOffsetMeters, 1e-6)
    }

    @Test
    fun switchingFromPingPongReverseMidSegmentToLoop_preservesPosition() {
        val walker = RouteWalker(threePointRoute)
        val total = walker.totalDistanceMeters
        // Reach end and reverse 25% of the way back along the final segment
        val reversed = walker.step(distanceMeters = total + total * 0.25, loopMode = LoopMode.PING_PONG)
        assertEquals(-1, walker.direction)

        // Switching to LOOP with 0 step should keep the exact same latitude (no teleport)
        val switched = walker.step(distanceMeters = 0.0, loopMode = LoopMode.LOOP)
        assertEquals(1, walker.direction)
        assertEquals(reversed.position.latitude, switched.position.latitude, 1e-6)
        assertEquals(reversed.distanceCoveredMeters, switched.distanceCoveredMeters, 0.5)
    }

    @Test
    fun oneWay_preservesFinalSegmentBearingWhenFinished() {
        val walker = RouteWalker(threePointRoute)
        val done = walker.step(distanceMeters = walker.totalDistanceMeters + 500.0, loopMode = LoopMode.ONE_WAY)
        assertTrue(done.finished)
        // Route travels due North (bearing 0), test with eastbound route to distinguish from default 0f
        val eastRoute = listOf(
            LatLngPoint(0.0, 0.0),
            LatLngPoint(0.0, 0.01)
        )
        val eastWalker = RouteWalker(eastRoute)
        val eastDone = eastWalker.step(distanceMeters = eastWalker.totalDistanceMeters + 500.0, loopMode = LoopMode.ONE_WAY)
        assertTrue(eastDone.finished)
        assertEquals(90f, eastDone.bearingDeg, 1.0f)
    }

    @Test
    fun step_handlesNaNDistanceWithoutPoisoningState() {
        val walker = RouteWalker(threePointRoute)
        val result = walker.step(distanceMeters = Double.NaN, loopMode = LoopMode.LOOP)
        assertTrue(result.position.latitude.isFinite())
        assertTrue(result.position.longitude.isFinite())
        assertEquals(0.0, result.distanceCoveredMeters, 1e-6)
        assertEquals(0, walker.currentIndex)
    }
}
