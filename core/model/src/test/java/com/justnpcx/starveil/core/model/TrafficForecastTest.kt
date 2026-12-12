package com.justnpcx.starveil.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class TrafficForecastTest {

    private val today = 20_000L
    private val gb = 1_000_000_000L

    private fun readings(vararg pairs: Pair<Long, Long>) =
        pairs.map { (day, used) -> UsageReading(today - day, used) }

    @Test
    fun `no total is gathering, never a guess`() {
        assertEquals(
            TrafficForecast.Gathering,
            TrafficForecastCalculator.forecast(
                readings = readings(6L to 0L, 0L to gb),
                totalBytes = null,
                expireEpochDay = null,
                todayEpochDay = today,
            ),
        )
    }

    @Test
    fun `one reading cannot make a rate`() {
        assertEquals(
            TrafficForecast.Gathering,
            TrafficForecastCalculator.forecast(readings(0L to gb), 10 * gb, null, today),
        )
    }

    @Test
    fun `a spent allowance is depleted`() {
        assertEquals(
            TrafficForecast.Depleted,
            TrafficForecastCalculator.forecast(
                readings(6L to 0L, 0L to 10 * gb),
                10 * gb,
                null,
                today,
            ),
        )
    }

    @Test
    fun `no usage over the window is plenty`() {
        assertEquals(
            TrafficForecast.Plenty,
            TrafficForecastCalculator.forecast(
                readings(6L to gb, 0L to gb),
                100 * gb,
                null,
                today,
            ),
        )
    }

    @Test
    fun `steady use with no expiry gives the day it runs out`() {
        // 1GB a day for six days, 4GB left: four more days.
        val forecast = TrafficForecastCalculator.forecast(
            readings = readings(6L to 0L, 0L to 6 * gb),
            totalBytes = 10 * gb,
            expireEpochDay = null,
            todayEpochDay = today,
        )
        assertEquals(TrafficForecast.Until(today + 4), forecast)
    }

    @Test
    fun `a quota that outlives the plan lasts`() {
        assertEquals(
            TrafficForecast.Lasts,
            TrafficForecastCalculator.forecast(
                readings = readings(6L to 0L, 0L to 6 * gb),
                totalBytes = 10 * gb,
                // Four days of quota, three days of plan: it outlives it.
                expireEpochDay = today + 3,
                todayEpochDay = today,
            ),
        )
    }

    @Test
    fun `a quota that runs out early says how many days`() {
        // Four days of quota left, plan ends in ten: six days short.
        val forecast = TrafficForecastCalculator.forecast(
            readings = readings(6L to 0L, 0L to 6 * gb),
            totalBytes = 10 * gb,
            expireEpochDay = today + 10,
            todayEpochDay = today,
        )
        assertEquals(TrafficForecast.Early(days = 6, day = today + 4), forecast)
    }

    @Test
    fun `missing days are amortised across the gap`() {
        // Two readings four days apart, 4GB: 1GB a day, not 4.
        val forecast = TrafficForecastCalculator.forecast(
            readings = readings(4L to 0L, 0L to 4 * gb),
            totalBytes = 8 * gb,
            expireEpochDay = null,
            todayEpochDay = today,
        )
        assertEquals(TrafficForecast.Until(today + 4), forecast)
    }

    @Test
    fun `a counter reset is skipped, not counted as negative`() {
        // 0 -> 2GB over two days, then a reset to 0.5GB: the first interval
        // still says 1GB a day, and the reset contributes nothing.
        val forecast = TrafficForecastCalculator.forecast(
            readings = readings(6L to 0L, 4L to 2 * gb, 0L to gb / 2),
            totalBytes = 3 * gb,
            expireEpochDay = null,
            todayEpochDay = today,
        )
        // Remaining 2.5GB at 1GB/day: three days (ceil).
        assertEquals(TrafficForecast.Until(today + 3), forecast)
    }

    @Test
    fun `readings older than the window are ignored`() {
        val forecast = TrafficForecastCalculator.forecast(
            readings = readings(30L to 0L, 6L to 0L, 0L to 6 * gb),
            totalBytes = 10 * gb,
            expireEpochDay = null,
            todayEpochDay = today,
        )
        assertEquals(TrafficForecast.Until(today + 4), forecast)
    }
}
