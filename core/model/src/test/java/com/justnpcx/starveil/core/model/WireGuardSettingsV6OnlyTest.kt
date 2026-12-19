package com.justnpcx.starveil.core.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Whether a WireGuard profile is IPv6-only drives the Q-round tun/DNS path. */
class WireGuardSettingsV6OnlyTest {

    private fun wg(address: List<String>, allowedIps: List<String>) = WireGuardSettings(
        privateKey = "placeholder-private-key",
        address = address,
        peers = listOf(
            WireGuardPeer(
                publicKey = "placeholder-public-key",
                endpointAddress = "198.51.100.10",
                endpointPort = 51820,
                allowedIps = allowedIps,
            ),
        ),
    )

    @Test
    fun `pure IPv6 address and allowed IPs is v6-only`() {
        val settings = wg(
            address = listOf("2001:db8:1:2::3/64"),
            allowedIps = listOf("::/1", "8000::/1"),
        )
        assertTrue(settings.isV6Only())
    }

    @Test
    fun `dual stack is not v6-only`() {
        val settings = wg(
            address = listOf("2001:db8:1:2::3/64", "10.7.0.2/32"),
            allowedIps = listOf("::/1", "8000::/1"),
        )
        assertFalse(settings.isV6Only())

        val v4Allowed = wg(
            address = listOf("2001:db8:1:2::3/64"),
            allowedIps = listOf("::/1", "8000::/1", "0.0.0.0/0"),
        )
        assertFalse(v4Allowed.isV6Only())
    }

    @Test
    fun `pure IPv4 is not v6-only`() {
        val settings = wg(
            address = listOf("10.7.0.2/32"),
            allowedIps = listOf("0.0.0.0/0"),
        )
        assertFalse(settings.isV6Only())
    }

    @Test
    fun `no address or allowed IPs at all is not v6-only`() {
        assertFalse(wg(emptyList(), emptyList()).isV6Only())
    }
}
