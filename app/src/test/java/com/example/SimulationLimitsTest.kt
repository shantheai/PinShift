package com.example

import com.example.data.model.clampSpeedKmh
import com.example.util.SimulationLimits
import org.junit.Assert.assertEquals
import org.junit.Test

class SimulationLimitsTest {

    @Test
    fun clampSpeedKmh_enforcesSharedBounds() {
        assertEquals(SimulationLimits.MIN_SPEED_KMH, clampSpeedKmh(0f), 0f)
        assertEquals(SimulationLimits.MIN_SPEED_KMH, clampSpeedKmh(-15f), 0f)
        assertEquals(SimulationLimits.MAX_SPEED_KMH, clampSpeedKmh(150f), 0f)
        assertEquals(SimulationLimits.MAX_SPEED_KMH, clampSpeedKmh(999f), 0f)
        assertEquals(18.5f, clampSpeedKmh(18.5f), 0f)
    }
}
