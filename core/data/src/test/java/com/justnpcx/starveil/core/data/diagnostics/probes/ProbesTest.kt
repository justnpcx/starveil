package com.justnpcx.starveil.core.data.diagnostics.probes

import com.justnpcx.starveil.core.data.diagnostics.doctor.Severity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProbesTest {

    // ---- clock ------------------------------------------------------------

    @Test
    fun `a clock within the threshold is fine`() {
        val result = ClockProbe.classify(serverEpochMs = 1_000_000, deviceEpochMs = 1_000_000)
        assertEquals(ClockVerdict.OK, result.verdict)
        assertEquals(0L, result.skewMs)
        assertNull(ProbeFindings.clock(result))
    }

    @Test
    fun `just inside and just outside the threshold`() {
        assertEquals(
            ClockVerdict.OK,
            ClockProbe.classify(1_000_000 + 119_000, 1_000_000).verdict,
        )
        assertEquals(
            ClockVerdict.SKEWED,
            ClockProbe.classify(1_000_000 + 121_000, 1_000_000).verdict,
        )
        assertEquals(
            ClockVerdict.SKEWED,
            ClockProbe.classify(1_000_000 - 121_000, 1_000_000).verdict,
        )
    }

    @Test
    fun `a skewed clock is a critical finding that names the direction`() {
        val finding = ProbeFindings.clock(
            ClockProbe.classify(1_000_000 + 300_000, 1_000_000),
        )
        assertNotNull(finding)
        assertEquals(Severity.CRITICAL, finding!!.severity)
        assertEquals(ProbeFindings.REMEDY_OPEN_DATE, finding.remedyId)
        assertTrue(finding.cause.contains("5 min behind"))
        assertEquals(listOf("5", "behind"), finding.args)
    }

    @Test
    fun `a device ahead of the server says ahead`() {
        val finding = ProbeFindings.clock(
            ClockProbe.classify(1_000_000 - 300_000, 1_000_000),
        )
        assertTrue(finding!!.cause.contains("5 min ahead"))
        assertEquals(listOf("5", "ahead"), finding.args)
    }

    @Test
    fun `an unread clock is not a finding`() {
        assertNull(ProbeFindings.clock(ClockResult(ClockVerdict.UNKNOWN)))
    }

    // ---- portal -----------------------------------------------------------

    @Test
    fun `only 204 is open`() {
        assertEquals(PortalVerdict.OPEN, PortalProbe.classify(204))
        assertEquals(PortalVerdict.PORTAL, PortalProbe.classify(200))
        assertEquals(PortalVerdict.PORTAL, PortalProbe.classify(302))
        assertEquals(PortalVerdict.PORTAL, PortalProbe.classify(511))
        assertEquals(PortalVerdict.FAILED, PortalProbe.classify(500))
    }

    @Test
    fun `a portal is a critical finding with a manual remedy`() {
        val finding = ProbeFindings.portal(PortalResult(PortalVerdict.PORTAL, 200))
        assertEquals(Severity.CRITICAL, finding!!.severity)
        assertEquals(ProbeFindings.REMEDY_SIGN_IN, finding.remedyId)
        assertTrue(finding.cause.contains("200"))
        assertEquals(listOf("200"), finding.args)
    }

    @Test
    fun `an open or failed portal check is not a finding`() {
        assertNull(ProbeFindings.portal(PortalResult(PortalVerdict.OPEN, 204)))
        assertNull(ProbeFindings.portal(PortalResult(PortalVerdict.FAILED)))
    }

    // ---- path -------------------------------------------------------------

    @Test
    fun `a verified path is not a finding`() {
        assertNull(ProbeFindings.path(PathResult(verified = true)))
    }

    @Test
    fun `a broken path offers the core restart`() {
        val finding = ProbeFindings.path(PathResult(verified = false, reason = "i/o timeout"))
        assertEquals(Severity.CRITICAL, finding!!.severity)
        assertEquals(ProbeFindings.REMEDY_RESTART_CORE, finding.remedyId)
        assertEquals("i/o timeout", finding.cause)
    }

    @Test
    fun `a broken path without a reason still says something`() {
        val finding = ProbeFindings.path(PathResult(verified = false))
        assertTrue(finding!!.cause.isNotBlank())
    }

    // ---- environment ------------------------------------------------------

    @Test
    fun `a clean environment has no findings`() {
        assertTrue(EnvironmentRules.evaluate(EnvironmentSignals()).isEmpty())
    }

    @Test
    fun `an active vpn is informational, not an alarm`() {
        val findings = EnvironmentRules.evaluate(EnvironmentSignals(vpnActive = true))
        assertEquals(1, findings.size)
        assertEquals(Severity.INFO, findings.single().severity)
        assertEquals(ProbeFindings.REMEDY_OPEN_VPN, findings.single().remedyId)
    }

    @Test
    fun `our own tunnel is not reported as another vpn`() {
        val findings = EnvironmentRules.evaluate(
            EnvironmentSignals(vpnActive = true, ownTunnelActive = true),
        )
        assertTrue(findings.isEmpty())
    }

    @Test
    fun `private dns, hosts and battery are warnings with a way out`() {
        val findings = EnvironmentRules.evaluate(
            EnvironmentSignals(
                privateDnsHost = "dns.example.net",
                hostsEntries = 3,
                batteryOptimized = true,
            ),
        )
        assertEquals(3, findings.size)
        assertTrue(findings.all { it.severity == Severity.WARNING })
        assertEquals(
            ProbeFindings.REMEDY_OPEN_NETWORK,
            findings.first { it.id == "env-private-dns" }.remedyId,
        )
        assertEquals(
            ProbeFindings.REMEDY_REVIEW_HOSTS,
            findings.first { it.id == "env-hosts" }.remedyId,
        )
        assertEquals(
            ProbeFindings.REMEDY_OPEN_BATTERY,
            findings.first { it.id == "env-battery" }.remedyId,
        )
        assertTrue(findings.first { it.id == "env-hosts" }.title.contains("3"))
        assertEquals(
            listOf("dns.example.net"),
            findings.first { it.id == "env-private-dns" }.args,
        )
        assertEquals(listOf("3"), findings.first { it.id == "env-hosts" }.args)
    }

    @Test
    fun `an opportunistic private dns is not a finding`() {
        assertTrue(EnvironmentRules.evaluate(EnvironmentSignals(privateDnsHost = null)).isEmpty())
        assertTrue(EnvironmentRules.evaluate(EnvironmentSignals(privateDnsHost = "")).isEmpty())
    }

    // ---- kernel -----------------------------------------------------------

    @Test
    fun `kernel reasons map to the small set`() {
        assertEquals(KernelFailure.SERVER_DNS, KernelFailure.fromReason("lookup node: no such host"))
        assertEquals(KernelFailure.REFUSED, KernelFailure.fromReason("dial tcp: connection refused"))
        assertEquals(KernelFailure.TIMEOUT, KernelFailure.fromReason("i/o timeout"))
        assertEquals(KernelFailure.RESET, KernelFailure.fromReason("read: connection reset by peer"))
        assertEquals(
            KernelFailure.TLS_HANDSHAKE,
            KernelFailure.fromReason("tls: failed to verify certificate"),
        )
        assertEquals(KernelFailure.AUTH_REJECTED, KernelFailure.fromReason("authentication failed"))
        assertEquals(KernelFailure.UDP_BLOCKED, KernelFailure.fromReason("udp is blocked"))
        assertEquals(KernelFailure.NO_UPSTREAM, KernelFailure.fromReason("no upstream available"))
        assertEquals(KernelFailure.PORT_TAKEN, KernelFailure.fromReason("bind: address already in use"))
        assertEquals(KernelFailure.CORE_BLOCKED, KernelFailure.fromReason("operation not permitted"))
        assertEquals(KernelFailure.UNKNOWN, KernelFailure.fromReason(null))
        assertEquals(KernelFailure.UNKNOWN, KernelFailure.fromReason("something else"))
    }

    @Test
    fun `a dns failure asks for the network, a tunnel failure for a restart`() {
        assertEquals(
            ProbeFindings.REMEDY_CHECK_NETWORK,
            ProbeFindings.kernel(KernelFailure.SERVER_DNS, null).remedyId,
        )
        assertEquals(
            ProbeFindings.REMEDY_RESTART_CORE,
            ProbeFindings.kernel(KernelFailure.TUNNEL_TAKEN, null).remedyId,
        )
        assertEquals(
            ProbeFindings.REMEDY_EDIT_NODE,
            ProbeFindings.kernel(KernelFailure.AUTH_REJECTED, null).remedyId,
        )
    }

    @Test
    fun `an unknown kernel failure is a warning, not a critical`() {
        val finding = ProbeFindings.kernel(KernelFailure.UNKNOWN, "mystery")
        assertEquals(Severity.WARNING, finding.severity)
        assertEquals("mystery", finding.cause)
    }
}
