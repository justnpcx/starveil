package com.justnpcx.starveil.core.data.diagnostics.doctor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticReportTest {

    private val restart = Remedy(
        id = "restart-core",
        title = "Restart the core",
        kind = RemedyKind.AUTO,
        settleMs = 3_000,
    )
    private val battery = Remedy(
        id = "battery",
        title = "Allow background",
        kind = RemedyKind.SYSTEM,
        reach = RemedyReach.SYSTEM,
    )
    private val advice = Remedy(
        id = "move-closer",
        title = "Move closer to the router",
        kind = RemedyKind.MANUAL,
    )

    @Test
    fun `an empty report says so in words`() {
        val text = DiagnosticReport.of(emptyList(), emptyList()).render(1_700_000_000_000)
        assertTrue(text.contains("No problem found."))
        assertTrue(text.contains("findings=0"))
    }

    @Test
    fun `findings are ordered critical first, then by id`() {
        val report = DiagnosticReport.of(
            listOf(
                Finding("b", Severity.INFO, "info", "cause"),
                Finding("c", Severity.CRITICAL, "critical", "cause"),
                Finding("a", Severity.WARNING, "warning", "cause"),
            ),
            emptyList(),
        )
        assertEquals(listOf("c", "a", "b"), report.ordered.map { it.id })
        val text = report.render(1_700_000_000_000)
        assertTrue(text.indexOf("[CRITICAL]") < text.indexOf("[WARNING]"))
        assertTrue(text.indexOf("[WARNING]") < text.indexOf("[INFO]"))
    }

    @Test
    fun `a finding names its cause and its remedy`() {
        val report = DiagnosticReport.of(
            listOf(Finding("tunnel", Severity.CRITICAL, "Tunnel is up but silent", "no packet left", restart.id)),
            listOf(restart),
        )
        val text = report.render(1_700_000_000_000)
        assertTrue(text.contains("cause: no packet left"))
        assertTrue(text.contains("fix: Restart the core (auto, settles in 3000ms)"))
    }

    @Test
    fun `a system remedy is described as leaving the app`() {
        val report = DiagnosticReport.of(
            listOf(Finding("battery", Severity.WARNING, "Battery optimisation", "the OS may freeze the tunnel", battery.id)),
            listOf(battery),
        )
        assertTrue(report.render().contains("system, system settings"))
    }

    @Test
    fun `the rendered report is redacted`() {
        val report = DiagnosticReport.of(
            listOf(
                Finding(
                    "dns",
                    Severity.WARNING,
                    "DNS failed for node.example.com",
                    "query to 203.0.113.9 timed out",
                ),
            ),
            emptyList(),
        )
        val text = report.render()
        assertFalse(text.contains("node.example.com"))
        assertFalse(text.contains("203.0.113.9"))
    }

    @Test
    fun `exact device secrets are removed even without a recognisable shape`() {
        val report = DiagnosticReport.of(
            listOf(Finding("auth", Severity.CRITICAL, "The node rejected the credentials", "secret-token-abc failed")),
            emptyList(),
        )
        val text = report.render(secrets = listOf("secret-token-abc"))
        assertFalse(text.contains("secret-token-abc"))
        assertTrue(text.contains("[redacted]"))
    }

    @Test
    fun `the auto plan is only auto, in finding order, once each`() {
        val report = DiagnosticReport.of(
            listOf(
                Finding("a", Severity.CRITICAL, "a", "cause", restart.id),
                Finding("b", Severity.WARNING, "b", "cause", battery.id),
                Finding("c", Severity.WARNING, "c", "cause", restart.id),
                Finding("d", Severity.INFO, "d", "cause", advice.id),
            ),
            listOf(restart, battery, advice),
        )
        assertEquals(listOf("restart-core"), report.autoRemedies().map { it.id })
    }

    @Test
    fun `a finding with an unknown remedy still renders`() {
        val report = DiagnosticReport.of(
            listOf(Finding("x", Severity.WARNING, "x", "cause", "missing")),
            emptyList(),
        )
        val text = report.render()
        assertTrue(text.contains("[WARNING] x"))
        assertFalse(text.contains("fix:"))
    }
}
