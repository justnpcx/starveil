package com.justnpcx.starveil.feature.editor

import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.SecurityMode
import com.justnpcx.starveil.core.model.TransportType
import com.justnpcx.starveil.core.model.TuicCongestionControl
import com.justnpcx.starveil.core.model.TuicUdpRelayMode
import com.justnpcx.starveil.core.model.XhttpMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The editor's contract: whatever the user types has to survive a trip through
 * the model, the database, and back into the form — otherwise editing a node
 * silently rewrites it.
 */
class EditorFormTest {

    /**
     * Every field carries a NON-DEFAULT value on purpose. With defaults, a
     * round-trip that silently drops a field still produces an equal profile
     * and the test passes — which is exactly how a broken refill would slip
     * through. (Learned by breaking the refill and watching this pass.)
     */
    private fun validForm(type: ProfileType) = EditorForm(
        type = type,
        name = "node",
        server = "h.example",
        port = "8443",
        security = SecurityMode.TLS,
        sni = "h.example",
        fingerprint = "chrome",
        allowInsecure = true,
        transport = TransportType.WS,
        transportPath = "/ws",
        transportHost = "cdn.example",
        transportServiceName = "svc",
        uuid = "11111111-2222-3333-4444-555555555555",
        password = "pw",
        flow = "xtls-rprx-vision",
        alterId = "64",
        vmessSecurity = "aes-128-gcm",
        ssMethod = "chacha20-ietf-poly1305",
        obfsType = "salamander",
        obfsPassword = "opw",
        upMbps = "100",
        downMbps = "200",
        tuicCongestion = TuicCongestionControl.BBR,
        tuicUdpRelay = TuicUdpRelayMode.NATIVE,
        wgPrivateKey = "priv",
        wgAddress = "10.0.0.2/32",
        wgPeerPublicKey = "pub",
        wgPeerEndpoint = "wg.example",
        wgPeerPort = "51820",
        wgAllowedIps = "0.0.0.0/0",
        wgMtu = "1420",
        wgDns = "2001:db8::53, 2001:db8:1::53",
        wgPreSharedKey = "psk-value",
        wgPersistentKeepalive = "15",
        wgListenPort = "51821",
    )

    private val allTypes = listOf(
        ProfileType.VLESS,
        ProfileType.VMESS,
        ProfileType.TROJAN,
        ProfileType.SHADOWSOCKS,
        ProfileType.HYSTERIA2,
        ProfileType.TUIC,
        ProfileType.WIREGUARD,
    )

    /**
     * The editor's own round trip: what you type becomes a profile, and
     * reopening that profile refills the form with the same thing.
     *
     * The database leg is a separate concern and is already covered for all
     * seven protocols by `ProfileRoundTripTest` in :core:data, which drives the
     * real settings codec through a fake DAO.
     */
    @Test
    fun `every protocol refills the form it was built from`() {
        for (type in allTypes) {
            val form = validForm(type)
            val profile = form.toProfile()
            assertNotNull("$type produced no profile", profile)
            profile!!

            val refilled = EditorForm.from(profile)

            assertEquals("$type did not round-trip through the form", profile, refilled.toProfile())
        }
    }

    @Test
    fun `vless with xhttp and reality keeps the transport and the host`() {
        val form = validForm(ProfileType.VLESS).copy(
            security = SecurityMode.REALITY,
            realityPublicKey = "PBK",
            realityShortId = "ab12",
            realityMlKem = true,
            transport = TransportType.XHTTP,
            transportPath = "/x",
            transportHost = "cdn.example",
            transportMode = XhttpMode.STREAM_UP,
        )

        val settings = form.toProfile()!!.settings as com.justnpcx.starveil.core.model.VlessSettings

        assertEquals(TransportType.XHTTP, settings.transport.type)
        assertEquals("/x", settings.transport.path)
        // xhttp has no `host` field in sing-box; the host travels in the header,
        // which is the emitter's job — the form's job is to keep it at all.
        assertEquals("cdn.example", settings.transport.host)
        assertEquals(XhttpMode.STREAM_UP, settings.transport.mode)
        assertEquals(SecurityMode.REALITY, settings.tls.security)
        assertTrue(settings.tls.reality!!.mlKem)
    }

    @Test
    fun `an empty server is rejected`() {
        val errors = validForm(ProfileType.VLESS).copy(server = "  ").validate()
        assertEquals(EditorError.REQUIRED, errors[EditorField.SERVER])
        assertNull(validForm(ProfileType.VLESS).copy(server = "  ").toProfile())
    }

    @Test
    fun `a port outside the allowed range is rejected`() {
        for (bad in listOf("0", "65536", "70000", "-1", "", "abc")) {
            val errors = validForm(ProfileType.VLESS).copy(port = bad).validate()
            assertEquals("port '$bad' should be rejected", EditorError.INVALID_NUMBER, errors[EditorField.PORT])
        }
        // The boundaries themselves are fine.
        assertTrue(validForm(ProfileType.VLESS).copy(port = "1").validate().isEmpty())
        assertTrue(validForm(ProfileType.VLESS).copy(port = "65535").validate().isEmpty())
    }

    @Test
    fun `reality without a public key is rejected`() {
        val form = validForm(ProfileType.VLESS).copy(
            security = SecurityMode.REALITY,
            realityPublicKey = "",
        )
        assertEquals(EditorError.REQUIRED, form.validate()[EditorField.REALITY_PUBLIC_KEY])
        assertNull(form.toProfile())
    }

    @Test
    fun `protocol credentials are required where they matter`() {
        assertNotNull(validForm(ProfileType.VLESS).copy(uuid = "").validate()[EditorField.UUID])
        assertNotNull(validForm(ProfileType.VMESS).copy(uuid = "").validate()[EditorField.UUID])
        assertNotNull(validForm(ProfileType.TROJAN).copy(password = "").validate()[EditorField.PASSWORD])
        assertNotNull(validForm(ProfileType.SHADOWSOCKS).copy(password = "").validate()[EditorField.PASSWORD])
        assertNotNull(validForm(ProfileType.SHADOWSOCKS).copy(ssMethod = "").validate()[EditorField.METHOD])
        assertNotNull(validForm(ProfileType.HYSTERIA2).copy(password = "").validate()[EditorField.PASSWORD])
        assertNotNull(validForm(ProfileType.TUIC).copy(uuid = "").validate()[EditorField.UUID])
        assertNotNull(validForm(ProfileType.TUIC).copy(password = "").validate()[EditorField.PASSWORD])

        // WireGuard's endpoint is part of its identity, not optional dressing.
        assertNotNull(validForm(ProfileType.WIREGUARD).copy(wgPrivateKey = "").validate()[EditorField.WG_PRIVATE_KEY])
        assertNotNull(validForm(ProfileType.WIREGUARD).copy(wgPeerPublicKey = "").validate()[EditorField.WG_PEER_PUBLIC_KEY])
        assertNotNull(validForm(ProfileType.WIREGUARD).copy(wgPeerEndpoint = "").validate()[EditorField.WG_PEER_ENDPOINT])
        assertNotNull(validForm(ProfileType.WIREGUARD).copy(wgPeerPort = "0").validate()[EditorField.WG_PEER_PORT])
    }

    @Test
    fun `editing keeps the id, group and latency`() {
        val existing = validForm(ProfileType.VLESS).copy(
            id = 42L,
            groupId = 7L,
            latencyMs = 165L,
            frontNodeKey = "VLESS|front.example|443|front",
        ).toProfile()!!

        val refilled = EditorForm.from(existing)

        assertEquals(42L, refilled.id)
        assertEquals(7L, refilled.groupId)
        assertEquals(165L, refilled.latencyMs)
        assertEquals("VLESS|front.example|443|front", refilled.frontNodeKey)
        assertEquals(existing, refilled.toProfile())
    }

    @Test
    fun `a blank name falls back to the server`() {
        val profile = validForm(ProfileType.VLESS).copy(name = "   ").toProfile()!!
        assertEquals("h.example", profile.name)
    }

    @Test
    fun `quic protocols never end up without tls`() {
        // Hysteria2 and TUIC are QUIC: TLS is not optional, so a form that has
        // not chosen a security mode must still build one.
        for (type in listOf(ProfileType.HYSTERIA2, ProfileType.TUIC)) {
            val form = validForm(type).copy(security = SecurityMode.NONE)
            assertTrue("$type should not allow no security", !form.allowsNoSecurity)
            assertEquals(
                SecurityMode.TLS,
                EditorForm.from(form.toProfile()!!).security,
            )
        }
    }

    @Test
    fun `hysteria2 keeps its bandwidth hints and obfs`() {
        val form = validForm(ProfileType.HYSTERIA2).copy(
            obfsType = "salamander",
            obfsPassword = "opw",
            upMbps = "100",
            downMbps = "200",
        )

        val settings = form.toProfile()!!.settings as com.justnpcx.starveil.core.model.Hysteria2Settings

        assertEquals("salamander", settings.obfs?.type)
        assertEquals("opw", settings.obfs?.password)
        assertEquals(100, settings.upMbps)
        assertEquals(200, settings.downMbps)
    }

    @Test
    fun `a half-filled obfs block is an error, not a silent drop`() {
        // Both obfs types require a password. The form used to drop the block
        // and build a profile anyway, which read as "the setting did nothing";
        // it is a field error now, so the form cannot save it at all.
        val form = validForm(ProfileType.HYSTERIA2)
            .copy(obfsType = "salamander", obfsPassword = "")

        assertEquals(EditorError.REQUIRED, form.validate()[EditorField.OBFS_PASSWORD])
        assertNull(form.toProfile())
    }

    @Test
    fun `an unknown obfs type is rejected, not written back`() {
        val form = validForm(ProfileType.HYSTERIA2)
            .copy(obfsType = "plain", obfsPassword = "opw")

        assertEquals(EditorError.INVALID_FORMAT, form.validate()[EditorField.OBFS_TYPE])
        assertNull(form.toProfile())
    }

    @Test
    fun `tls and transport fields are trimmed before they are saved`() {
        val form = validForm(ProfileType.VLESS).copy(
            sni = " example.com ",
            fingerprint = " chrome ",
            transport = TransportType.WS,
            transportPath = " /ws ",
            transportHost = " cdn.example.com ",
        )

        val settings = form.toProfile()!!.settings as com.justnpcx.starveil.core.model.VlessSettings

        assertEquals("example.com", settings.tls?.sni)
        assertEquals("chrome", settings.tls?.fingerprint)
        assertEquals("/ws", settings.transport.path)
        assertEquals("cdn.example.com", settings.transport.host)
    }

    @Test
    fun `tuic keeps its two enums`() {
        val form = validForm(ProfileType.TUIC).copy(
            tuicCongestion = TuicCongestionControl.BBR,
            tuicUdpRelay = TuicUdpRelayMode.NATIVE,
        )

        val settings = form.toProfile()!!.settings as com.justnpcx.starveil.core.model.TuicSettings

        assertEquals(TuicCongestionControl.BBR, settings.congestionControl)
        assertEquals(TuicUdpRelayMode.NATIVE, settings.udpRelayMode)
        assertEquals(settings, EditorForm.from(form.toProfile()!!).toProfile()!!.settings)
    }

    @Test
    fun `wireguard splits its comma separated lists`() {
        val form = validForm(ProfileType.WIREGUARD).copy(
            wgAddress = "10.0.0.2/32, fd00::2/128",
            wgAllowedIps = "0.0.0.0/0, ::/0",
        )

        val settings = form.toProfile()!!.settings as com.justnpcx.starveil.core.model.WireGuardSettings

        assertEquals(listOf("10.0.0.2/32", "fd00::2/128"), settings.address)
        assertEquals(listOf("0.0.0.0/0", "::/0"), settings.peers.single().allowedIps)
    }


    @Test
    fun `wireguard dns accepts a comma separated IP list and keeps order`() {
        val form = validForm(ProfileType.WIREGUARD).copy(
            wgDns = "2001:db8::53, 1.1.1.1 , 2001:db8:1::53",
        )
        val settings = form.toProfile()!!.settings as com.justnpcx.starveil.core.model.WireGuardSettings
        assertEquals(
            listOf("2001:db8::53", "1.1.1.1", "2001:db8:1::53"),
            settings.dns,
        )
        assertEquals(settings, EditorForm.from(form.toProfile()!!).toProfile()!!.settings)
    }

    @Test
    fun `wireguard dns rejects a non-IP value at field level`() {
        for (bad in listOf("dns.example.com", "2001:db8::53, nope", "1.1.1.1/32", "999.1.1.1")) {
            val form = validForm(ProfileType.WIREGUARD).copy(wgDns = bad)
            assertEquals(
                "dns '$bad' should be rejected",
                EditorError.INVALID_FORMAT,
                form.validate()[EditorField.WG_DNS],
            )
            assertNull(form.toProfile())
        }
    }

    @Test
    fun `wireguard dns can be cleared`() {
        val form = validForm(ProfileType.WIREGUARD).copy(wgDns = "")
        val settings = form.toProfile()!!.settings as com.justnpcx.starveil.core.model.WireGuardSettings
        assertTrue(settings.dns.isEmpty())
        assertEquals("", EditorForm.from(form.toProfile()!!).wgDns)
    }

    @Test
    fun `wireguard edit round trip preserves dns, psk, keepalive and listen port`() {
        val form = validForm(ProfileType.WIREGUARD)
        val settings = form.toProfile()!!.settings as com.justnpcx.starveil.core.model.WireGuardSettings
        assertEquals(
            listOf("2001:db8::53", "2001:db8:1::53"),
            settings.dns,
        )
        assertEquals("psk-value", settings.peers.single().preSharedKey)
        assertEquals(15, settings.peers.single().persistentKeepalive)
        assertEquals(51821, settings.listenPort)

        val refilled = EditorForm.from(form.toProfile()!!)
        assertEquals("2001:db8::53, 2001:db8:1::53", refilled.wgDns)
        assertEquals("psk-value", refilled.wgPreSharedKey)
        assertEquals("15", refilled.wgPersistentKeepalive)
        assertEquals("51821", refilled.wgListenPort)
        assertEquals(settings, refilled.toProfile()!!.settings)
    }
}
