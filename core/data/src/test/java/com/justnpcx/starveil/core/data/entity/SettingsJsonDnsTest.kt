package com.justnpcx.starveil.core.data.entity

import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.WireGuardSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** WireGuard settings JSON: dns field round-trip and old-blob compatibility. */
class SettingsJsonDnsTest {

    private val wg = WireGuardSettings(
        privateKey = "placeholder-private-key",
        address = listOf("2001:db8:1:2::3/64"),
        peers = listOf(
            com.justnpcx.starveil.core.model.WireGuardPeer(
                publicKey = "placeholder-public-key",
                endpointAddress = "198.51.100.10",
                endpointPort = 51820,
                allowedIps = listOf("::/1", "8000::/1"),
                preSharedKey = "placeholder-psk",
                persistentKeepalive = 15,
            ),
        ),
        mtu = 1280,
        listenPort = 51821,
        dns = listOf("2001:db8::53", "2001:db8:1::53", "2001:db8:2::53", "2001:db8:3::53"),
    )

    @Test
    fun `dns and preserved peer fields survive encode decode`() {
        val decoded = SettingsJson.decode(SettingsJson.encode(wg), ProfileType.WIREGUARD)
        assertEquals(wg, decoded)
    }

    @Test
    fun `old JSON without dns decodes to an empty list`() {
        val oldJson = """
            {"kind":"wireguard","privateKey":"placeholder-private-key",
             "address":["10.7.0.2/32"],
             "peers":[{"publicKey":"placeholder-public-key",
                       "endpointAddress":"198.51.100.10","endpointPort":51820,
                       "allowedIps":["0.0.0.0/0"]}],
             "mtu":1420,"listenPort":51820}
        """.trimIndent()
        val decoded = SettingsJson.decode(oldJson, ProfileType.WIREGUARD) as WireGuardSettings
        assertTrue(decoded.dns.isEmpty())
        assertEquals(51820, decoded.listenPort)
        assertEquals(1, decoded.peers.size)
    }

    @Test
    fun `empty dns round-trips as an empty list`() {
        val json = SettingsJson.encode(wg.copy(dns = emptyList()))
        val decoded = SettingsJson.decode(json, ProfileType.WIREGUARD) as WireGuardSettings
        assertTrue(decoded.dns.isEmpty())
    }
}
