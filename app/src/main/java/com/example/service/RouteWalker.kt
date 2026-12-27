package com.example.service

import com.example.data.model.LatLngPoint
import com.example.data.model.LoopMode
import com.example.util.GeoMath

data class RouteStepResult(
    val position: LatLngPoint,
    val bearingDeg: Float,
    val waypointIndex: Int,
    val distanceCoveredMeters: Double,
    val progress: Float,
    val finished: Boolean
)

/**
 * Pure, testable route progression state machine.
 * Fixes BUG-01: switching from PING_PONG to LOOP while reversing resets direction forward
 * and guards the stepping loop so it can never hang.
 */
class RouteWalker(private val points: List<LatLngPoint>) {
    init {
        require(points.size >= 2) { "RouteWalker requires at least 2 waypoints." }
    }

    private val segmentDistances = DoubleArray(points.lastIndex) { i ->
        GeoMath.haversineMeters(
            points[i].latitude,
            points[i].longitude,
            points[i + 1].latitude,
            points[i + 1].longitude
        ).coerceAtLeast(0.5)
    }

    private val cumulative = DoubleArray(points.size).apply {
        for (i in 1 until points.size) {
            this[i] = this[i - 1] + segmentDistances[i - 1]
        }
    }

    val totalDistanceMeters: Double = cumulative.last().coerceAtLeast(1.0)

    var currentIndex: Int = 0
        private set

    var segmentOffsetMeters: Double = 0.0
        private set

    var direction: Int = 1 // 1 = forward, -1 = reverse
        private set

    var finishedOneWay: Boolean = false
        private set

    fun jumpTo(index: Int) {
        currentIndex = index.coerceIn(0, points.lastIndex)
        segmentOffsetMeters = 0.0
        direction = 1
        finishedOneWay = false
    }

    fun step(distanceMeters: Double, loopMode: LoopMode): RouteStepResult {
        // Ensure direction is always valid for non-ping-pong modes without teleporting mid-segment
        if (loopMode != LoopMode.PING_PONG && direction < 0) {
            if (segmentOffsetMeters > 0.0 && currentIndex > 0) {
                val prevIdx = currentIndex - 1
                val segLen = segmentDistances[prevIdx]
                currentIndex = prevIdx
                segmentOffsetMeters = (segLen - segmentOffsetMeters).coerceIn(0.0, segLen)
            }
            direction = 1
        }
        if (loopMode != LoopMode.ONE_WAY && finishedOneWay) {
            finishedOneWay = false
        }

        var remaining = (distanceMeters.takeIf { it.isFinite() } ?: 0.0).coerceAtLeast(0.0)
        var guardIterations = 0
        val maxIterations = points.size * 4 + 16

        while (remaining > 0.0 && !finishedOneWay && guardIterations < maxIterations) {
            guardIterations++
            val nextIdx = currentIndex + direction
            if (nextIdx !in points.indices) {
                when (loopMode) {
                    LoopMode.ONE_WAY -> {
                        finishedOneWay = true
                        remaining = 0.0
                    }
                    LoopMode.LOOP -> {
                        direction = 1
                        currentIndex = 0
                        segmentOffsetMeters = 0.0
                    }
                    LoopMode.PING_PONG -> {
                        direction = -direction
                        segmentOffsetMeters = 0.0
                    }
                }
                continue
            }

            val segLen = if (direction == 1) {
                segmentDistances[currentIndex]
            } else {
                segmentDistances[nextIdx]
            }
            val leftInSeg = (segLen - segmentOffsetMeters).coerceAtLeast(0.0)
            if (remaining < leftInSeg) {
                segmentOffsetMeters += remaining
                remaining = 0.0
            } else {
                remaining -= leftInSeg
                currentIndex = nextIdx
                segmentOffsetMeters = 0.0
            }
        }

        val targetIdx = (currentIndex + direction).coerceIn(0, points.lastIndex)
        val position: LatLngPoint
        val bearing: Float
        if (targetIdx != currentIndex) {
            val segLen = if (direction == 1) {
                segmentDistances[currentIndex]
            } else {
                segmentDistances[targetIdx]
            }
            val fraction = (segmentOffsetMeters / segLen).coerceIn(0.0, 1.0)
            position = GeoMath.interpolatePoint(points[currentIndex], points[targetIdx], fraction)
            bearing = GeoMath.bearingDegrees(
                points[currentIndex].latitude,
                points[currentIndex].longitude,
                points[targetIdx].latitude,
                points[targetIdx].longitude
            )
        } else {
            position = points[currentIndex]
            bearing = if (currentIndex > 0) {
                GeoMath.bearingDegrees(
                    points[currentIndex - 1].latitude,
                    points[currentIndex - 1].longitude,
                    points[currentIndex].latitude,
                    points[currentIndex].longitude
                )
            } else {
                0f
            }
        }

        val covered = if (direction == 1) {
            (cumulative[currentIndex] + segmentOffsetMeters).coerceIn(0.0, totalDistanceMeters)
        } else {
            (cumulative[currentIndex] - segmentOffsetMeters).coerceIn(0.0, totalDistanceMeters)
        }

        return RouteStepResult(
            position = position,
            bearingDeg = bearing,
            waypointIndex = currentIndex,
            distanceCoveredMeters = covered,
            progress = (covered / totalDistanceMeters).toFloat().coerceIn(0f, 1f),
            finished = finishedOneWay
        )
    }
}
