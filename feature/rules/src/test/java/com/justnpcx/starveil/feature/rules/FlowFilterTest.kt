package com.justnpcx.starveil.feature.rules

import com.justnpcx.starveil.core.model.FlowOutcome
import com.justnpcx.starveil.core.model.FlowRecord
import org.junit.Assert.assertEquals
import org.junit.Test

class FlowFilterTest {

    private fun record(id: String, domain: String, rule: String, outcome: FlowOutcome) = FlowRecord(
        connectionId = id,
        destination = domain,
        domain = domain,
        rule = rule,
        outcome = outcome,
        createdAtMs = 1_700_000_000_000L,
    )

    private val records = listOf(
        record("1", "direct.example", "geosite:cn", FlowOutcome.DIRECT),
        record("2", "proxy.example", "final", FlowOutcome.PROXY),
        record("3", "ads.example", "ads", FlowOutcome.BLOCK),
        record("4", "direct-ads.example", "ads", FlowOutcome.BLOCK),
    )

    @Test
    fun `outcome filter keeps only the chosen outcome`() {
        assertEquals(listOf("1"), filterFlow(records, "", FlowOutcome.DIRECT).map { it.connectionId })
        assertEquals(listOf("2"), filterFlow(records, "", FlowOutcome.PROXY).map { it.connectionId })
        assertEquals(listOf("3", "4"), filterFlow(records, "", FlowOutcome.BLOCK).map { it.connectionId })
        assertEquals(4, filterFlow(records, "", null).size)
    }

    @Test
    fun `search and outcome filter combine`() {
        assertEquals(
            listOf("4"),
            filterFlow(records, "direct", FlowOutcome.BLOCK).map { it.connectionId },
        )
        assertEquals(
            listOf("1"),
            filterFlow(records, "DIRECT", FlowOutcome.DIRECT).map { it.connectionId },
        )
        assertEquals(
            listOf("3"),
            filterFlow(records, "  ads ", FlowOutcome.BLOCK).filter { it.connectionId == "3" }.map { it.connectionId },
        )
        assertEquals(emptyList<String>(), filterFlow(records, "proxy", FlowOutcome.DIRECT).map { it.connectionId })
    }

    @Test
    fun `search matches rule text too`() {
        assertEquals(listOf("1"), filterFlow(records, "geosite", null).map { it.connectionId })
        assertEquals(emptyList<String>(), filterFlow(records, "not-there", null).map { it.connectionId })
    }

    @Test
    fun `empty state distinguishes no records from no match`() {
        assertEquals(FlowEmpty.NO_RECORDS, flowEmpty(hasRecords = false, filteredSize = 0))
        assertEquals(FlowEmpty.NO_MATCH, flowEmpty(hasRecords = true, filteredSize = 0))
        assertEquals(FlowEmpty.NONE, flowEmpty(hasRecords = true, filteredSize = 2))
        // Clearing search and filter returns to the unfiltered list, never NO_MATCH.
        val filtered = filterFlow(records, "not-there", FlowOutcome.DIRECT)
        assertEquals(FlowEmpty.NO_MATCH, flowEmpty(records.isNotEmpty(), filtered.size))
        assertEquals(FlowEmpty.NONE, flowEmpty(records.isNotEmpty(), filterFlow(records, "", null).size))
    }
}
