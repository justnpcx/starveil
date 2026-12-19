package com.justnpcx.starveil.core.model

/**
 * The one grading of a latency reading.
 *
 * Every surface that colours a latency — the node card, the picker, the home
 * tile — uses these three bands and this one reliability rule, so the same
 * number cannot be green on one page and amber on another. A fast reading
 * from an unreliable window is not good: it is fair at best.
 */
enum class LatencyGrade { GOOD, FAIR, POOR, UNKNOWN }

/** Grades [ms] in the three bands, with [reliable] demoting a fast reading. */
fun latencyGrade(ms: Long?, reliable: Boolean = true): LatencyGrade = when {
    ms == null -> LatencyGrade.UNKNOWN
    !reliable -> if (ms <= 350L) LatencyGrade.FAIR else LatencyGrade.POOR
    ms <= 350L -> LatencyGrade.GOOD
    ms <= 900L -> LatencyGrade.FAIR
    else -> LatencyGrade.POOR
}

/** Whether a health window is trustworthy enough to colour green. */
fun NodeHealth.isReliable(): Boolean = band != AvailabilityBand.POOR
