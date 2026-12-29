package com.justnpcx.starveil.feature.settings

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.geo.DnsEntry
import com.justnpcx.starveil.core.data.geo.DnsOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class DnsLogModelTest {

    private val now = 1_700_000_000_000L

    private fun entry(
        host: String,
        durationMs: Long,
        outcome: DnsOutcome = DnsOutcome.DOH,
        atMs: Long,
        resolver: String = "223.5.5.5",
    ) = DnsEntry(host, resolver, durationMs, outcome, atMs)

    @Test
    fun `queries keep only the last hour and drop probe bookkeeping`() {
        val entries = listOf(
            entry("a.example.com", 10, atMs = now - 1_000),
            entry("old.example.com", 10, atMs = now - DNS_WINDOW_MS - 1),
            entry("future.example.com", 10, atMs = now + 1),
            entry("", 0, DnsOutcome.CACHE, atMs = now - 500),
            entry("1.2.3.4", 0, DnsOutcome.LITERAL, atMs = now - 400),
            entry("cached.example.com", 1, DnsOutcome.CACHE, atMs = now - 300),
        )
        val queries = dnsQueries(entries, now)
        assertEquals(listOf("a.example.com"), queries.map { it.host })
    }

    @Test
    fun `average excludes cache hits and is null when everything is cached`() {
        val mixed = listOf(
            entry("mixed.example.com", 100, atMs = now - 1_000),
            entry("mixed.example.com", 301, atMs = now - 2_000),
            entry("mixed.example.com", 1, DnsOutcome.CACHE, atMs = now - 3_000),
        )
        val group = dnsGroups(mixed).single()
        assertEquals(3, group.count)
        assertEquals(1, group.cacheHits)
        // (100 + 301) / 2 = 200.5 -> 201; the 1 ms cache hit is not in it.
        assertEquals(201L, group.avgMs)
        assertEquals(100L, group.fastestMs)
        assertEquals(301L, group.slowestMs)
        assertFalse(group.allCached)

        val cachedOnly = listOf(
            entry("cached.example.com", 1, DnsOutcome.CACHE, atMs = now - 1_000),
        )
        val cachedGroup = dnsGroups(cachedOnly).single()
        assertNull(cachedGroup.avgMs)
        assertNull(cachedGroup.fastestMs)
        assertNull(cachedGroup.slowestMs)
        assertTrue(cachedGroup.allCached)
        assertNull(dnsAverage(cachedOnly))
    }

    @Test
    fun `views use their own order and failures pin to the top of anomalies`() {
        val queries = listOf(
            entry("fast.example.com", 300, atMs = now - 9_000),
            entry("fast.example.com", 200, atMs = now - 5_000),
            entry("fast.example.com", 100, atMs = now - 1_000),
            entry("slow.example.com", 120, atMs = now - 4_000),
            entry("slow.example.com", 500, atMs = now - 3_000),
            entry("slow.example.com", 900, atMs = now - 2_000),
            entry("fail.example.com", 80, DnsOutcome.FAILED, atMs = now - 1_500),
        )
        val groups = dnsGroups(queries)

        assertEquals(
            listOf("fast.example.com", "fail.example.com", "slow.example.com"),
            dnsViewGroups(DnsView.ALL, groups).map { it.host },
        )
        // E1 P2: anomalies include failures; slowest single descending.
        assertEquals(
            listOf("slow.example.com", "fail.example.com"),
            dnsViewGroups(DnsView.ANOMALY, groups).map { it.host },
        )
        assertEquals(
            listOf("fast.example.com", "slow.example.com", "fail.example.com"),
            dnsViewGroups(DnsView.MOST, groups).map { it.host },
        )
        assertEquals(
            listOf("slow.example.com", "fast.example.com", "fail.example.com"),
            dnsViewGroups(DnsView.SLOWEST, groups).map { it.host },
        )
        // C (z45③): Recent is the same grouped order as All (most recent
        // first); raw queries live only in the expanded area (max 5).
        assertEquals(
            listOf("fast.example.com", "fail.example.com", "slow.example.com"),
            dnsViewGroups(DnsView.RECENT, groups).map { it.host },
        )
        assertEquals(3, dnsViewGroups(DnsView.RECENT, groups).first().entries.size)
        assertEquals(314L, dnsAverage(queries))
    }

    @Test
    fun `flat views keep every query and anomaly only filters in stream order`() {
        val queries = listOf(
            entry("fast.example.com", 100, atMs = now - 1_000),
            entry("fast.example.com", 120, atMs = now - 2_000),
            entry("slow.example.com", 900, atMs = now - 3_000),
            entry("fail.example.com", 80, DnsOutcome.FAILED, atMs = now - 4_000),
            entry("mid.example.com", 250, atMs = now - 5_000),
        )
        assertEquals(
            listOf("fast.example.com", "fast.example.com", "slow.example.com", "fail.example.com", "mid.example.com"),
            dnsViewQueries(DnsView.ALL, queries).map { it.host },
        )
        assertEquals(
            listOf("slow.example.com", "fail.example.com"),
            dnsViewQueries(DnsView.ANOMALY, queries).map { it.host },
        )
        // Anomaly preserves the stream order: the failure stays after the slow query.
        assertEquals(listOf(900L, 80L), dnsViewQueries(DnsView.ANOMALY, queries).map { it.durationMs })
        val group = dnsGroups(queries).first { it.host == "fast.example.com" }
        assertEquals(100L, group.lastDurationMs)
        assertEquals(110L, group.avgMs)
    }

    @Test
    fun `json export carries one aggregate object per domain`() {
        val groups = dnsGroups(
            listOf(
                entry("a.example.com", 100, atMs = now - 1_000),
                entry("a.example.com", 300, atMs = now - 2_000),
                entry("b.example.com", 80, DnsOutcome.FAILED, atMs = now - 3_000),
            ),
        )
        val json = dnsExportJson(groups)
        assertTrue(json.contains("\"host\": \"a.example.com\""))
        assertTrue(json.contains("\"avgMs\": 200"))
        assertTrue(json.contains("\"fastestMs\": 100"))
        assertTrue(json.contains("\"slowestMs\": 300"))
        assertTrue(json.contains("\"failed\": true"))
    }

    @Test
    fun `same day stamps show hours and older ones carry the date`() {
        val zone = java.time.ZoneId.of("UTC")
        val at = java.time.Instant.parse("2023-11-14T10:05:00Z").toEpochMilli()
        val sameDay = java.time.Instant.parse("2023-11-14T22:13:20Z").toEpochMilli()
        val nextDay = java.time.Instant.parse("2023-11-15T00:00:01Z").toEpochMilli()
        assertEquals("10:05", dnsStamp(at, sameDay, zone))
        assertEquals("11-14 10:05", dnsStamp(at, nextDay, zone))
    }

    @Test
    fun `anomaly sort pins failures without a duration and orders by slowest single query`() {
        val queries = listOf(
            entry("mid.example.com", 450, atMs = now - 5_000),
            entry("fast-fail.example.com", 0, DnsOutcome.FAILED, atMs = now - 4_000),
            entry("slow.example.com", 900, atMs = now - 3_000),
            entry("slow.example.com", 100, atMs = now - 2_000),
            entry("fail-with-duration.example.com", 500, DnsOutcome.FAILED, atMs = now - 1_000),
        )
        val groups = dnsGroups(queries)
        assertEquals(
            listOf(
                "fast-fail.example.com",
                "slow.example.com",
                "fail-with-duration.example.com",
                "mid.example.com",
            ),
            dnsViewGroups(DnsView.ANOMALY, groups).map { it.host },
        )
    }
}
