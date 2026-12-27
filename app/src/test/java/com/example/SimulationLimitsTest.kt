package com.example

import com.example.data.model.clampSpeedKmh
import com.example.service.MockSessionController
import com.example.util.SimulationLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    @Test
    fun clampSpeedKmh_handlesNonFiniteValues() {
        assertEquals(SimulationLimits.MIN_SPEED_KMH, clampSpeedKmh(Float.NaN), 0f)
        assertEquals(SimulationLimits.MIN_SPEED_KMH, clampSpeedKmh(Float.POSITIVE_INFINITY), 0f)
        assertEquals(SimulationLimits.MIN_SPEED_KMH, clampSpeedKmh(Float.NEGATIVE_INFINITY), 0f)
    }

    @Test
    fun updateJoystickVector_sanitizesNonFiniteInputs() {
        MockSessionController.updateJoystickVector(Float.NaN, Float.NaN)
        val vec = MockSessionController.joystickVector
        assertTrue(vec.headingDeg.isFinite())
        assertTrue(vec.intensity.isFinite())
        assertEquals(0f, vec.headingDeg, 0f)
        assertEquals(0f, vec.intensity, 0f)

        MockSessionController.updateJoystickVector(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
        val vecInf = MockSessionController.joystickVector
        assertEquals(0f, vecInf.headingDeg, 0f)
        assertEquals(0f, vecInf.intensity, 0f)

        MockSessionController.resetJoystickVector()
    }
}
