package com.justnpcx.starveil.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

/** One grading for every surface that colours a latency. */
class LatencyGradeTest {

    @Test
    fun `the three bands`() {
        assertEquals(LatencyGrade.GOOD, latencyGrade(42L))
        assertEquals(LatencyGrade.GOOD, latencyGrade(90L))
        assertEquals(LatencyGrade.FAIR, latencyGrade(180L))
        assertEquals(LatencyGrade.POOR, latencyGrade(181L))
        assertEquals(LatencyGrade.UNKNOWN, latencyGrade(null))
    }

    @Test
    fun `a fast reading from an unreliable window is not good`() {
        assertEquals(LatencyGrade.FAIR, latencyGrade(42L, reliable = false))
        assertEquals(LatencyGrade.POOR, latencyGrade(400L, reliable = false))
    }
}
