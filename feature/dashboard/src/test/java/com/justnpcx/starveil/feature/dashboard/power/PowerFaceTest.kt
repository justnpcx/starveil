package com.justnpcx.starveil.feature.dashboard.power

import com.justnpcx.starveil.core.ui.components.ConnectionState
import com.justnpcx.starveil.feature.dashboard.DashboardNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerFaceTest {

    private val base = PowerInputs(
        hasTarget = true,
        hasAnyNode = true,
        vpnPermissionGranted = true,
        networkAvailable = true,
    )

    @Test
    fun `a connect attempt is starting and does nothing on tap`() {
        val face = resolvePowerFace(base.copy(connection = ConnectionState.CONNECTING))
        assertEquals(PowerState.STARTING, face.state)
        assertEquals(PowerAction.WAIT, face.primary)
        assertNull(face.repair)
    }

    @Test
    fun `a connected tunnel with a measured exit is verified`() {
        val face = resolvePowerFace(
            base.copy(connection = ConnectionState.CONNECTED, exitMeasured = true),
        )
        assertEquals(PowerState.ON, face.state)
        assertTrue(face.verified)
        assertEquals(PowerAction.DISCONNECT, face.primary)
    }

    @Test
    fun `a connected tunnel without a measurement is still verifying`() {
        val face = resolvePowerFace(base.copy(connection = ConnectionState.CONNECTED))
        assertEquals(PowerState.VERIFYING, face.state)
        assertEquals(PowerAction.DISCONNECT, face.primary)
        assertEquals(false, face.verified)
    }

    @Test
    fun `a warning or a failed probe is broken and offers retry`() {
        val warning = resolvePowerFace(base.copy(connection = ConnectionState.WARNING))
        assertEquals(PowerState.BROKEN, warning.state)
        assertEquals(PowerAction.RETRY, warning.repair)
        assertEquals(PowerAction.OPEN_DIAGNOSTICS, warning.secondary)

        val failed = resolvePowerFace(
            base.copy(connection = ConnectionState.CONNECTED, exitProbeFailed = true),
        )
        assertEquals(PowerState.BROKEN, failed.state)
    }

    @Test
    fun `a connected tunnel with no network is waiting for it`() {
        val face = resolvePowerFace(
            base.copy(connection = ConnectionState.CONNECTED, networkAvailable = false),
        )
        assertEquals(PowerState.WAITING_NETWORK, face.state)
        assertEquals(PowerAction.WAIT, face.primary)
    }

    @Test
    fun `a direct preset is a state of its own`() {
        val connected = resolvePowerFace(
            base.copy(connection = ConnectionState.CONNECTED, presetDirect = true),
        )
        assertEquals(PowerState.DIRECT, connected.state)

        // A stopped tunnel is stopped, whatever the preset says: DIRECT is
        // the state of a tunnel that is up and forwarding nothing.
        val stopped = resolvePowerFace(base.copy(presetDirect = true))
        assertEquals(PowerState.OFF, stopped.state)
        assertEquals(PowerAction.CONNECT, stopped.primary)
    }

    @Test
    fun `no nodes beats no target`() {
        val face = resolvePowerFace(base.copy(hasAnyNode = false, hasTarget = false))
        assertEquals(PowerState.NO_SERVERS, face.state)
        assertEquals(PowerAction.OPEN_NODES, face.primary)
    }

    @Test
    fun `nothing selected asks for a node`() {
        val face = resolvePowerFace(base.copy(hasTarget = false))
        assertEquals(PowerState.NO_TARGET, face.state)
        assertEquals(PowerAction.OPEN_NODES, face.primary)
    }

    @Test
    fun `quota and expiry come before the environment`() {
        val quota = resolvePowerFace(base.copy(quotaExhausted = true, networkAvailable = false))
        assertEquals(PowerState.QUOTA_EXHAUSTED, quota.state)

        val expired = resolvePowerFace(base.copy(subscriptionExpired = true))
        assertEquals(PowerState.EXPIRED, expired.state)
    }

    @Test
    fun `a taken tunnel points at the system VPN settings`() {
        val face = resolvePowerFace(base.copy(vpnTaken = true))
        assertEquals(PowerState.VPN_TAKEN, face.state)
        assertEquals(PowerAction.OPEN_VPN_SETTINGS, face.primary)
    }

    @Test
    fun `offline, portal and clock are distinct waiting states`() {
        assertEquals(
            PowerState.OFFLINE,
            resolvePowerFace(base.copy(networkAvailable = false)).state,
        )
        assertEquals(
            PowerState.PORTAL,
            resolvePowerFace(base.copy(portalSuspected = true)).state,
        )
        assertEquals(
            PowerState.CLOCK_SKEW,
            resolvePowerFace(base.copy(clockSkewed = true)).state,
        )
    }

    @Test
    fun `a reconnect in flight is recovering, not off`() {
        val face = resolvePowerFace(
            base.copy(notice = DashboardNotice.TunnelReconnecting),
        )
        assertEquals(PowerState.RECOVERING, face.state)
        assertEquals(PowerAction.WAIT, face.primary)
    }

    @Test
    fun `a blocked tunnel is lost and offers retry`() {
        val face = resolvePowerFace(base.copy(connection = ConnectionState.BLOCKED))
        assertEquals(PowerState.VPN_LOST, face.state)
        assertEquals(PowerAction.RETRY, face.primary)
    }

    @Test
    fun `a missing permission asks for it`() {
        val face = resolvePowerFace(base.copy(vpnPermissionGranted = false))
        assertEquals(PowerState.VPN_DENIED, face.state)
        assertEquals(PowerAction.CONNECT, face.primary)
    }

    @Test
    fun `a busy stopped tunnel is ending`() {
        val face = resolvePowerFace(base.copy(busy = true))
        assertEquals(PowerState.ENDING, face.state)
    }

    @Test
    fun `the plain case is off and connects`() {
        val face = resolvePowerFace(base)
        assertEquals(PowerState.OFF, face.state)
        assertEquals(PowerAction.CONNECT, face.primary)
        assertEquals(false, face.verified)
    }

    @Test
    fun `every state has a phase`() {
        val expected = mapOf(
            PowerState.ON to ConnectionPhase.VERIFIED,
            PowerState.VERIFYING to ConnectionPhase.UNKNOWN,
            PowerState.STARTING to ConnectionPhase.CONNECTING,
            PowerState.RECOVERING to ConnectionPhase.RECOVERING,
            PowerState.BROKEN to ConnectionPhase.BROKEN,
            PowerState.OFFLINE to ConnectionPhase.WAITING_NETWORK,
            PowerState.OFF to ConnectionPhase.IDLE,
        )
        for ((state, phase) in expected) {
            assertEquals(state.name, phase, state.phase())
        }
        // Every entry is mapped, including the ones the T2/T4 probes will feed.
        for (state in PowerState.entries) {
            state.phase()
        }
    }

    @Test
    fun `the heal ladder is three rungs and then spent`() {
        assertEquals(HealStep.RESET_CONNECTIONS, nextHealStep(0))
        assertEquals(HealStep.RESTART_CORE, nextHealStep(1))
        assertEquals(HealStep.RESTART_TUNNEL, nextHealStep(2))
        assertNull(nextHealStep(3))
        assertEquals(3, HEAL_LADDER.size)
    }
}
