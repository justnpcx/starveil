package com.justnpcx.starveil.core.model

/** One day's counter reading for a subscription. */
data class UsageReading(val epochDay: Long, val usedBytes: Long)

/**
 * What the quota will do before the plan ends.
 *
 * Six answers, and each one is a sentence the UI can print without doing
 * arithmetic of its own. [Until] is the case with no expiry to compare
 * against; [Early] is the case that matters — the quota runs out before the
 * plan does, and by how many days.
 */
sealed interface TrafficForecast {
    /** Not enough readings yet, or no total quota. Never a guess. */
    data object Gathering : TrafficForecast

    /** The allowance is spent. */
    data object Depleted : TrafficForecast

    /** Nothing is being used at the current rate. */
    data object Plenty : TrafficForecast

    /** The quota outlives the plan. */
    data object Lasts : TrafficForecast

    /** Runs out on [day] (days since the Unix epoch), with no expiry set. */
    data class Until(val day: Long) : TrafficForecast

    /** Runs out [days] before the plan ends, on [day]. */
    data class Early(val days: Int, val day: Long) : TrafficForecast
}

/**
 * The forecast, from the counter's own history.
 *
 * The rate is measured over the last [WINDOW_DAYS] days and missing days are
 * amortised: two readings four days apart say what those four days used, not
 * what one day did. A counter that goes backwards is a provider reset, and
 * that interval is skipped rather than counted as negative usage.
 *
 * Pure: no clock, no storage, no rounding surprises — [todayEpochDay] is a
 * parameter and every division is explicit.
 */
object TrafficForecastCalculator {

    /** The rate window. A week is short enough to notice a change and long enough to be stable. */
    const val WINDOW_DAYS = 7L

    /** Two readings is the least that can produce a rate. */
    const val MIN_READINGS = 2

    fun forecast(
        readings: List<UsageReading>,
        totalBytes: Long?,
        expireEpochDay: Long?,
        todayEpochDay: Long,
    ): TrafficForecast {
        if (totalBytes == null) return TrafficForecast.Gathering

        val window = readings
            .filter { it.epochDay in (todayEpochDay - WINDOW_DAYS)..todayEpochDay }
            .sortedBy { it.epochDay }
        if (window.size < MIN_READINGS) return TrafficForecast.Gathering

        val used = window.last().usedBytes
        val remaining = totalBytes - used
        if (remaining <= 0L) return TrafficForecast.Depleted

        var deltaBytes = 0L
        var deltaDays = 0L
        for (i in 1 until window.size) {
            val days = window[i].epochDay - window[i - 1].epochDay
            if (days <= 0L) continue
            val delta = window[i].usedBytes - window[i - 1].usedBytes
            // A decrease is a provider reset, not negative usage.
            if (delta < 0L) continue
            deltaBytes += delta
            deltaDays += days
        }
        if (deltaDays == 0L) return TrafficForecast.Gathering
        if (deltaBytes == 0L) return TrafficForecast.Plenty

        val perDay = deltaBytes.toDouble() / deltaDays.toDouble()
        val daysLeft = kotlin.math.ceil(remaining / perDay).toLong().coerceAtLeast(1L)
        val runOutDay = todayEpochDay + daysLeft

        if (expireEpochDay == null) return TrafficForecast.Until(runOutDay)
        return if (runOutDay >= expireEpochDay) {
            TrafficForecast.Lasts
        } else {
            TrafficForecast.Early(
                days = (expireEpochDay - runOutDay).toInt(),
                day = runOutDay,
            )
        }
    }
}
