package com.justnpcx.starveil.feature.settings

import com.justnpcx.starveil.core.data.geo.DnsEntry
import com.justnpcx.starveil.core.data.geo.DnsOutcome
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** E1: the window every view and statistic shares — the last hour. */
internal const val DNS_WINDOW_MS: Long = 60 * 60 * 1000L

/** E1: a single query at or above this is slow. */
internal const val DNS_SLOW_MS: Long = 400L

/** The five views the single row switches between. */
internal enum class DnsView {
    ALL,
    ANOMALY,
    RECENT,
    MOST,
    SLOWEST,
}

/**
 * One hostname's queries, aggregated.
 *
 * [avgMs]/[fastestMs]/[slowestMs] are computed over non-cache queries only:
 * a cache hit takes one millisecond and would drag an average toward zero
 * without saying anything about the network. They are null when every entry
 * was a cache hit (the UI shows "—" and says so).
 */
internal data class DnsDomainGroup(
    val host: String,
    val entries: List<DnsEntry>,
    val count: Int,
    val avgMs: Long?,
    val fastestMs: Long?,
    val slowestMs: Long?,
    val cacheHits: Int,
    val hasFailure: Boolean,
    val lastAtMs: Long,
    /** The newest query's duration (ms), shown as the grouped row's recent latency. */
    val lastDurationMs: Long,
) {
    val allCached: Boolean get() = avgMs == null
    /** A measured duration exists (0ms is treated as no duration, e.g. instant failure). */
    val hasDuration: Boolean get() = slowestMs != null && slowestMs > 0L
    // E0 branch 3 + E1 P2: an anomaly is a slow single query (>= 400ms) or a failure.
    val isAnomaly: Boolean get() = hasFailure || (slowestMs != null && slowestMs >= DNS_SLOW_MS)
}

/** Same-day timestamps show HH:mm; anything older carries its date. */
internal fun dnsStamp(atMs: Long, nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val at = Instant.ofEpochMilli(atMs).atZone(zone)
    val now = Instant.ofEpochMilli(nowMs).atZone(zone)
    val pattern = if (at.toLocalDate() == now.toLocalDate()) "HH:mm" else "MM-dd HH:mm"
    return DateTimeFormatter.ofPattern(pattern).format(at)
}

/**
 * E0 branch 3: the ring is fed by the DoH probe that resolves node hostnames,
 * not by the tunnel. Probe bookkeeping entries — cache hits with no host and
 * address literals that never left the device — are not queries and do not
 * belong in any view.
 */
internal fun dnsQueries(entries: List<DnsEntry>, nowMs: Long): List<DnsEntry> {
    val windowStart = nowMs - DNS_WINDOW_MS
    return entries
        .asSequence()
        .filter { it.atMs in windowStart..nowMs }
        .filter { it.host.isNotBlank() }
        .filter { it.outcome != DnsOutcome.CACHE && it.outcome != DnsOutcome.LITERAL }
        .sortedByDescending { it.atMs }
        .toList()
}

internal fun dnsGroups(queries: List<DnsEntry>): List<DnsDomainGroup> =
    queries
        .groupBy { it.host }
        .map { (host, list) ->
            val newestFirst = list.sortedByDescending { it.atMs }
            val measured = newestFirst.filter { it.outcome != DnsOutcome.CACHE && it.outcome != DnsOutcome.LITERAL }
            val durations = measured.map { it.durationMs }
            DnsDomainGroup(
                host = host,
                entries = newestFirst,
                count = newestFirst.size,
                avgMs = if (durations.isEmpty()) null else Math.round(durations.sum().toDouble() / durations.size),
                fastestMs = durations.minOrNull(),
                slowestMs = durations.maxOrNull(),
                cacheHits = newestFirst.count { it.outcome == DnsOutcome.CACHE },
                hasFailure = newestFirst.any { it.outcome == DnsOutcome.FAILED },
                lastAtMs = newestFirst.first().atMs,
                lastDurationMs = newestFirst.first().durationMs,
            )
        }

/** z71 C1: a single query is an anomaly when it failed or took >= 400 ms. */
internal fun dnsIsAnomaly(entry: DnsEntry): Boolean =
    entry.outcome == DnsOutcome.FAILED || entry.durationMs >= DNS_SLOW_MS

/**
 * z71 C1: All and Issues are flat query feeds — one row per query, repeated
 * hosts shown each time; Issues only filters the stream, preserving order.
 */
internal fun dnsViewQueries(view: DnsView, queries: List<DnsEntry>): List<DnsEntry> = when (view) {
    DnsView.ALL -> queries
    DnsView.ANOMALY -> queries.filter(::dnsIsAnomaly)
    else -> emptyList()
}

/** E1: each view is its own ordering; ties fall back to the most recent. */
internal fun dnsViewGroups(view: DnsView, groups: List<DnsDomainGroup>): List<DnsDomainGroup> = when (view) {
    DnsView.ALL, DnsView.RECENT -> groups.sortedWith(
        compareByDescending<DnsDomainGroup> { it.lastAtMs }.thenBy { it.host },
    )
    DnsView.ANOMALY -> groups
        .filter { it.isAnomaly }
        .sortedWith(
            // Failures with no duration pin to the top, then slowest single
            // query descending, ties to the most recent.
            compareByDescending<DnsDomainGroup> { it.hasFailure && !it.hasDuration }
                .thenByDescending { it.slowestMs ?: -1L }
                .thenByDescending { it.lastAtMs }
                .thenBy { it.host },
        )
    DnsView.MOST -> groups.sortedWith(
        compareByDescending<DnsDomainGroup> { it.count }
            .thenByDescending { it.lastAtMs }
            .thenBy { it.host },
    )
    DnsView.SLOWEST -> groups.sortedWith(
        compareByDescending<DnsDomainGroup> { it.slowestMs ?: -1L }
            .thenByDescending { it.lastAtMs }
            .thenBy { it.host },
    )
}

/** Weighted mean over non-cache queries; null when there is nothing measured. */
internal fun dnsAverage(queries: List<DnsEntry>): Long? {
    val measured = queries.filter { it.outcome != DnsOutcome.CACHE && it.outcome != DnsOutcome.LITERAL }
    if (measured.isEmpty()) return null
    return Math.round(measured.sumOf { it.durationMs }.toDouble() / measured.size)
}

/** E1: JSON export — one aggregate object per domain, fields matching the row + cells. */
internal fun dnsExportJson(groups: List<DnsDomainGroup>): String {
    val array = JSONArray()
    dnsViewGroups(DnsView.ALL, groups).forEach { group ->
        array.put(
            JSONObject().apply {
                put("host", group.host)
                put("count", group.count)
                put("avgMs", group.avgMs ?: JSONObject.NULL)
                put("fastestMs", group.fastestMs ?: JSONObject.NULL)
                put("slowestMs", group.slowestMs ?: JSONObject.NULL)
                put("lastAtMs", group.lastAtMs)
                put("failed", group.hasFailure)
            },
        )
    }
    return array.toString(2)
}
