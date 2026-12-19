package com.justnpcx.starveil.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

/** One grading for every surface that colours a latency. */
class LatencyGradeTest {

    @Test
    fun `the three bands`() {
        assertEquals(LatencyGrade.GOOD, latencyGrade(42L))
        assertEquals(LatencyGrade.GOOD, latencyGrade(185L))
        assertEquals(LatencyGrade.GOOD, latencyGrade(242L))
        assertEquals(LatencyGrade.GOOD, latencyGrade(350L))
        assertEquals(LatencyGrade.FAIR, latencyGrade(351L))
        assertEquals(LatencyGrade.FAIR, latencyGrade(500L))
        assertEquals(LatencyGrade.FAIR, latencyGrade(900L))
        assertEquals(LatencyGrade.POOR, latencyGrade(901L))
        assertEquals(LatencyGrade.POOR, latencyGrade(1988L))
        assertEquals(LatencyGrade.UNKNOWN, latencyGrade(null))
    }

    @Test
    fun `a fast reading from an unreliable window is not good`() {
        assertEquals(LatencyGrade.FAIR, latencyGrade(42L, reliable = false))
        assertEquals(LatencyGrade.FAIR, latencyGrade(200L, reliable = false))
        assertEquals(LatencyGrade.FAIR, latencyGrade(350L, reliable = false))
        assertEquals(LatencyGrade.POOR, latencyGrade(351L, reliable = false))
        assertEquals(LatencyGrade.POOR, latencyGrade(400L, reliable = false))
    }
}
