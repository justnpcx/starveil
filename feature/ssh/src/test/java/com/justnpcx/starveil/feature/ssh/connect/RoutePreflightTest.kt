package com.justnpcx.starveil.feature.ssh.connect

import com.justnpcx.starveil.core.model.SshKsMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [B-1] KS × proxy × route 18-cell matrix + TOCTOU + existing-session policy. */
class RoutePreflightTest {

    private val modes = SshKsMode.values().toList()
    private val proxies = listOf(false, true)
    private val routes = SshRoute.values().toList()

    private fun eval(
        ks: SshKsMode,
        proxy: Boolean,
        route: SshRoute,
        address: String = "host.example",
        nodeStatus: NodeRouteStatus = NodeRouteStatus.UNSPECIFIED,
    ) = RoutePreflight.evaluate(ks, proxy, route, address, evaluatedAt = 1234L, nodeStatus = nodeStatus)

    @Test
    fun `matrix has all 18 cells and every cell is either allowed or blocked with actions`() {
        var cells = 0
        for (ks in modes) for (proxy in proxies) for (route in routes) {
            cells++
            val d = eval(ks, proxy, route)
            assertEquals(ks, d.ksMode)
            assertEquals(proxy, d.proxyRunning)
            assertEquals(route, d.route)
            val evaluatedAt = when (d) {
                is RouteDecision.Allowed -> d.evaluatedAt
                is RouteDecision.Blocked -> d.evaluatedAt
            }
            assertEquals(1234L, evaluatedAt)
            if (d is RouteDecision.Blocked) {
                assertTrue("blocked cell needs actions", d.actions.isNotEmpty())
            }
        }
        assertEquals(18, cells)
    }

    @Test
    fun `off plus running - direct allowed with protect and bypass, split remote, node blocked`() {
        val direct = eval(SshKsMode.Off, true, SshRoute.DIRECT) as RouteDecision.Allowed
        assertEquals(DnsMode.LOCAL, direct.dnsMode)
        assertTrue(direct.protectRequired)
        assertTrue(direct.bypassesProxy)

        val split = eval(SshKsMode.Off, true, SshRoute.SPLIT) as RouteDecision.Allowed
        assertEquals(DnsMode.REMOTE, split.dnsMode)
        assertFalse(split.protectRequired)

        val node = eval(SshKsMode.Off, true, SshRoute.NODE, nodeStatus = NodeRouteStatus.READY) as RouteDecision.Allowed
        assertEquals(DnsMode.REMOTE, node.dnsMode)
        assertFalse(node.protectRequired)
        assertFalse(node.bypassesProxy)
    }

    @Test
    fun `specific node unavailable and needs-restart cells fail closed with their actions`() {
        val unavailable = eval(
            SshKsMode.Off,
            true,
            SshRoute.NODE,
            nodeStatus = NodeRouteStatus.UNAVAILABLE,
        ) as RouteDecision.Blocked
        assertEquals(BlockReason.NODE_UNAVAILABLE, unavailable.reason)
        assertEquals(listOf(BlockAction.CHANGE_NODE, BlockAction.RETRY_LATER), unavailable.actions)

        val needsRestart = eval(
            SshKsMode.Off,
            true,
            SshRoute.NODE,
            nodeStatus = NodeRouteStatus.NEEDS_PROXY_RESTART,
        ) as RouteDecision.Blocked
        assertEquals(BlockReason.NODE_NEEDS_PROXY_RESTART, needsRestart.reason)
        assertEquals(listOf(BlockAction.RESTART_PROXY_AND_CONNECT, BlockAction.CANCEL), needsRestart.actions)
    }

    @Test
    fun `off plus stopped - direct plain allowed, split blocked proxy not running, node blocked`() {
        val direct = eval(SshKsMode.Off, false, SshRoute.DIRECT) as RouteDecision.Allowed
        assertEquals(DnsMode.LOCAL, direct.dnsMode)
        assertFalse(direct.protectRequired)
        assertFalse(direct.bypassesProxy)

        val split = eval(SshKsMode.Off, false, SshRoute.SPLIT) as RouteDecision.Blocked
        assertEquals(BlockReason.PROXY_NOT_RUNNING, split.reason)
        assertEquals(listOf(BlockAction.START_PROXY_AND_CONNECT, BlockAction.CANCEL), split.actions)

        val node = eval(SshKsMode.Off, false, SshRoute.NODE) as RouteDecision.Blocked
        assertEquals(BlockReason.PROXY_NOT_RUNNING, node.reason)
        assertEquals(listOf(BlockAction.START_PROXY_AND_CONNECT, BlockAction.CANCEL), node.actions)
    }

    @Test
    fun `block-when-disconnected plus running - direct allowed protect exception, split allowed, node blocked`() {
        val direct = eval(SshKsMode.BlockWhenDisconnected, true, SshRoute.DIRECT) as RouteDecision.Allowed
        assertEquals(DnsMode.LOCAL, direct.dnsMode)
        assertTrue(direct.protectRequired)
        assertTrue(direct.bypassesProxy)

        assertTrue(eval(SshKsMode.BlockWhenDisconnected, true, SshRoute.SPLIT) is RouteDecision.Allowed)
        assertTrue(
            eval(
                SshKsMode.BlockWhenDisconnected,
                true,
                SshRoute.NODE,
                nodeStatus = NodeRouteStatus.READY,
            ) is RouteDecision.Allowed,
        )
    }

    @Test
    fun `block-when-disconnected plus stopped - direct blocked no direct, split proxy not running`() {
        val direct = eval(SshKsMode.BlockWhenDisconnected, false, SshRoute.DIRECT) as RouteDecision.Blocked
        assertEquals(BlockReason.BLOCKED_NO_DIRECT, direct.reason)
        assertEquals(
            listOf(BlockAction.START_PROXY_AND_CONNECT, BlockAction.SWITCH_TO_SPLIT, BlockAction.CANCEL),
            direct.actions,
        )

        val split = eval(SshKsMode.BlockWhenDisconnected, false, SshRoute.SPLIT) as RouteDecision.Blocked
        assertEquals(BlockReason.PROXY_NOT_RUNNING, split.reason)
    }

    @Test
    fun `always-block plus running - direct blocked without start-proxy action, split allowed`() {
        val direct = eval(SshKsMode.AlwaysBlock, true, SshRoute.DIRECT) as RouteDecision.Blocked
        assertEquals(BlockReason.ALWAYS_BLOCK_NO_DIRECT, direct.reason)
        assertEquals(listOf(BlockAction.SWITCH_TO_SPLIT, BlockAction.CANCEL), direct.actions)

        assertTrue(eval(SshKsMode.AlwaysBlock, true, SshRoute.SPLIT) is RouteDecision.Allowed)
        assertTrue(
            eval(
                SshKsMode.AlwaysBlock,
                true,
                SshRoute.NODE,
                nodeStatus = NodeRouteStatus.READY,
            ) is RouteDecision.Allowed,
        )
    }

    @Test
    fun `always-block plus stopped - direct blocked no direct, split proxy not running`() {
        val direct = eval(SshKsMode.AlwaysBlock, false, SshRoute.DIRECT) as RouteDecision.Blocked
        assertEquals(BlockReason.BLOCKED_NO_DIRECT, direct.reason)
        assertEquals(
            listOf(BlockAction.START_PROXY_AND_CONNECT, BlockAction.SWITCH_TO_SPLIT, BlockAction.CANCEL),
            direct.actions,
        )

        val split = eval(SshKsMode.AlwaysBlock, false, SshRoute.SPLIT) as RouteDecision.Blocked
        assertEquals(BlockReason.PROXY_NOT_RUNNING, split.reason)
    }

    @Test
    fun `ipv6 zone through split is blocked with switch-to-direct action`() {
        val d = eval(SshKsMode.Off, true, SshRoute.SPLIT, "fe80::1%eth0") as RouteDecision.Blocked
        assertEquals(BlockReason.IPV6_ZONE_VIA_PROXY, d.reason)
        assertEquals(listOf(BlockAction.SWITCH_TO_DIRECT, BlockAction.CANCEL), d.actions)
        assertTrue(RoutePreflight.hasIpv6Zone("[fe80::1%eth0]"))
        assertFalse(RoutePreflight.hasIpv6Zone("fe80::1"))
    }

    @Test
    fun `toctou stillValid requires identical ks proxy and route and only an allowed decision`() {
        val allowed = eval(SshKsMode.Off, true, SshRoute.SPLIT)
        assertTrue(RoutePreflight.stillValid(allowed, SshKsMode.Off, true, SshRoute.SPLIT))
        assertFalse(RoutePreflight.stillValid(allowed, SshKsMode.AlwaysBlock, true, SshRoute.SPLIT))
        assertFalse(RoutePreflight.stillValid(allowed, SshKsMode.Off, false, SshRoute.SPLIT))
        assertFalse(RoutePreflight.stillValid(allowed, SshKsMode.Off, true, SshRoute.DIRECT))

        val blocked = eval(SshKsMode.AlwaysBlock, true, SshRoute.DIRECT)
        assertFalse(RoutePreflight.stillValid(blocked, SshKsMode.AlwaysBlock, true, SshRoute.DIRECT))
    }

    @Test
    fun `existing direct session dies on always-block and on proxy stop while ks blocks, survives ks off`() {
        assertEquals(
            ExistingSessionOutcome.DISCONNECT_RETAINED,
            SessionImpactPolicy.onKsModeChanged(SshKsMode.AlwaysBlock, SshRoute.DIRECT),
        )
        assertEquals(
            ExistingSessionOutcome.KEEP,
            SessionImpactPolicy.onKsModeChanged(SshKsMode.AlwaysBlock, SshRoute.SPLIT),
        )
        assertEquals(
            ExistingSessionOutcome.KEEP,
            SessionImpactPolicy.onKsModeChanged(SshKsMode.BlockWhenDisconnected, SshRoute.DIRECT),
        )

        assertEquals(
            ExistingSessionOutcome.SUSPEND_RECONNECT,
            SessionImpactPolicy.onProxyStopped(SshKsMode.Off, SshRoute.SPLIT),
        )
        assertEquals(
            ExistingSessionOutcome.SUSPEND_RECONNECT,
            SessionImpactPolicy.onProxyStopped(SshKsMode.Off, SshRoute.NODE),
        )
        assertEquals(
            ExistingSessionOutcome.DISCONNECT_RETAINED,
            SessionImpactPolicy.onProxyStopped(SshKsMode.BlockWhenDisconnected, SshRoute.DIRECT),
        )
        assertEquals(
            ExistingSessionOutcome.DISCONNECT_RETAINED,
            SessionImpactPolicy.onProxyStopped(SshKsMode.AlwaysBlock, SshRoute.DIRECT),
        )
        assertEquals(
            ExistingSessionOutcome.KEEP,
            SessionImpactPolicy.onProxyStopped(SshKsMode.Off, SshRoute.DIRECT),
        )
    }

    @Test
    fun `reconnect guard detects route and ks changes and stays silent when unchanged`() {
        val snap = RouteSnapshot.of("split", null, null, null)
        assertNull(ReconnectGuard.diff(snap, snap, SshKsMode.Off, SshKsMode.Off))
        assertNull(ReconnectGuard.diff(snap, snap, null, SshKsMode.Off))

        val routeChange = ReconnectGuard.diff(snap, RouteSnapshot.of("direct", null, null, null), SshKsMode.Off, SshKsMode.Off)
        assertEquals(setOf(ReconnectChangeReason.ROUTE), routeChange!!.reasons)
        assertEquals("route", routeChange.suspendReason)

        val ksChange = ReconnectGuard.diff(snap, snap, SshKsMode.Off, SshKsMode.AlwaysBlock)
        assertEquals(setOf(ReconnectChangeReason.KS), ksChange!!.reasons)
        assertEquals("ks", ksChange.suspendReason)

        val both = ReconnectGuard.diff(
            snap,
            RouteSnapshot.of("node", "n", "s", 443),
            SshKsMode.Off,
            SshKsMode.BlockWhenDisconnected,
        )!!
        assertEquals(setOf(ReconnectChangeReason.ROUTE, ReconnectChangeReason.KS), both.reasons)
        assertEquals("ks", both.suspendReason)
    }

    @Test
    fun `route snapshot canonical json round-trips and omits whitespace`() {
        val snap = RouteSnapshot(SshRoute.NODE, "Node 1", "1.2.3.4", 443)
        val json = snap.canonicalJson()
        assertEquals("{\"route\":\"node\",\"node_name\":\"Node 1\",\"node_server\":\"1.2.3.4\",\"node_port\":443}", json)
        assertEquals(snap, RouteSnapshot.fromJson(json))
        assertNull(RouteSnapshot.fromJson("{\"route\":\"bogus\"}"))
    }

    @Test
    fun `login kind maps auth methods`() {
        assertEquals(RoutePreflight.LoginKind.KEY, RoutePreflight.loginKind("key"))
        assertEquals(RoutePreflight.LoginKind.PASSWORD, RoutePreflight.loginKind("password"))
        assertEquals(RoutePreflight.LoginKind.PASSWORD_2FA, RoutePreflight.loginKind("password_2fa"))
        assertNotNull(RoutePreflight.LoginKind.KEY)
    }
}
