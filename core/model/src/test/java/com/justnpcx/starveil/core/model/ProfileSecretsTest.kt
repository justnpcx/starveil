package com.justnpcx.starveil.core.model

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The redaction list a profile contributes, by protocol.
 *
 * A bundle is published, so every credential a settings type can hold must be
 * on this list — the call site only knows "the node's secrets", not each
 * protocol's fields.
 */
class ProfileSecretsTest {

    private fun profile(settings: ProfileSettings) = Profile(
        id = 1L,
        name = "n",
        type = ProfileType.VLESS,
        server = "node.example",
        port = 443,
        settings = settings,
    )

    @Test
    fun `a vless node contributes its uuid`() {
        val secrets = profile(VlessSettings(uuid = "11111111-2222-3333-4444-555555555555"))
            .secretValues()
        assertTrue(secrets.contains("11111111-2222-3333-4444-555555555555"))
        assertTrue(secrets.contains("node.example"))
    }

    @Test
    fun `a trojan node contributes its password`() {
        val secrets = profile(TrojanSettings(password = "hunter2-but-longer")).secretValues()
        assertTrue(secrets.contains("hunter2-but-longer"))
    }

    @Test
    fun `a wireguard node contributes its private and peer keys`() {
        val secrets = profile(
            WireGuardSettings(
                privateKey = "priv-key-value",
                address = listOf("10.0.0.2/32"),
                peers = listOf(
                    WireGuardPeer(
                        publicKey = "peer-public-key",
                        preSharedKey = "peer-psk",
                        endpointAddress = "wg.example",
                        endpointPort = 51820,
                        allowedIps = listOf("0.0.0.0/0"),
                    ),
                ),
            ),
        ).secretValues()
        assertTrue(secrets.contains("priv-key-value"))
        assertTrue(secrets.contains("peer-public-key"))
        assertTrue(secrets.contains("peer-psk"))
    }
}
