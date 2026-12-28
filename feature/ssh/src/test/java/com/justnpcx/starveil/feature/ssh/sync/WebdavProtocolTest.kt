package com.justnpcx.starveil.feature.ssh.sync

import com.justnpcx.starveil.core.model.SshInEndpoint
import com.justnpcx.starveil.core.model.SshKsMode
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class WebdavProtocolTest {

    private val uuid = "11111111-2222-3333-4444-555555555555"
    private val hash = "a".repeat(64)

    @Test
    fun `https url validation rejects http and normalizes base path`() {
        try {
            WebdavUrls.validate("http://dav.example.com/dav")
            fail("http must be rejected")
        } catch (e: WebdavException) {
            assertEquals(WebdavErrorCode.INSECURE_HTTP, e.code)
        }
        val url = WebdavUrls.validate("https://DAV.Example.com:8443/root/dav/")
        assertEquals("dav.example.com", url.host)
        assertEquals(8443, url.port)
        assertEquals("/root/dav", url.basePath)
        assertEquals("https://dav.example.com:8443/root/dav", url.baseUrl())
        assertEquals("/root/dav/starveil-sync/v1/head.json", url.absolutePath(WebdavHead.HEAD_FILE))
        assertEquals("https://dav.example.com", WebdavUrls.validate("https://dav.example.com/").baseUrl())

        for (bad in listOf("", "ftp://x/y", "https://user:pass@x/y", "https://x/y?q=1", "https://x/y#f")) {
            try {
                WebdavUrls.validate(bad)
                fail("expected invalid url: $bad")
            } catch (e: WebdavException) {
                assertTrue(
                    e.code == WebdavErrorCode.INVALID_URL || e.code == WebdavErrorCode.INSECURE_HTTP,
                )
            }
        }
    }

    @Test
    fun `redirects follow same-host https only and reject cross-host and downgrade`() {
        val base = WebdavUrls.validate("https://dav.example.com:8443/dav")
        assertEquals(
            "/dav/starveil-sync/v1/head.json",
            WebdavUrls.resolveRedirect(base, "/dav/old", "https://dav.example.com:8443/dav/starveil-sync/v1/head.json"),
        )
        assertEquals("/dav/new", WebdavUrls.resolveRedirect(base, "/dav/old", "new"))
        try {
            WebdavUrls.resolveRedirect(base, "/dav/old", "https://evil.example.com/dav/x")
            fail("cross host must be rejected")
        } catch (e: WebdavException) {
            assertEquals(WebdavErrorCode.CROSS_HOST_REDIRECT, e.code)
        }
        try {
            WebdavUrls.resolveRedirect(base, "/dav/old", "http://dav.example.com/dav/x")
            fail("downgrade must be rejected")
        } catch (e: WebdavException) {
            assertEquals(WebdavErrorCode.REDIRECT_DOWNGRADE, e.code)
        }
        try {
            WebdavUrls.resolveRedirect(base, "/dav/old", "https://dav.example.com:9443/dav/x")
            fail("port change is cross host")
        } catch (e: WebdavException) {
            assertEquals(WebdavErrorCode.CROSS_HOST_REDIRECT, e.code)
        }
    }

    @Test
    fun `head canonical json exact field set and validation`() {
        val head = WebdavHead.build(
            rev = 3,
            deviceId = uuid,
            objectHash = hash,
            parentHash = "b".repeat(64),
            updatedAt = 1_700_000_000L,
        )
        val expected = "{\"device_id\":\"$uuid\",\"object_hash\":\"$hash\"," +
            "\"object_name\":\"objects/3-$hash.bin\",\"parent_hash\":\"${"b".repeat(64)}\"," +
            "\"rev\":3,\"schema_ver\":1,\"updated_at\":1700000000}"
        assertEquals(expected, head.canonicalJson())
        val parsed = WebdavHead.parse(head.bytes())
        assertNotNull(parsed)
        assertEquals(head, parsed)
        assertEquals("objects/3-$hash.bin", head.objectName)

        val genesis = WebdavHead.build(1, uuid, hash, null, 5L)
        assertTrue(genesis.canonicalJson().contains("\"parent_hash\":null"))
        assertNotNull(WebdavHead.parse(genesis.bytes()))

        // Non-canonical whitespace / key order / extra field / missing field.
        assertNull(WebdavHead.parse(expected.replace(",\"rev\":3", ", \"rev\":3").toByteArray()))
        val reordered = "{\"rev\":3,\"device_id\":\"$uuid\",\"object_hash\":\"$hash\"," +
            "\"object_name\":\"objects/3-$hash.bin\",\"parent_hash\":null,\"schema_ver\":1,\"updated_at\":5}"
        assertNull(WebdavHead.parse(reordered.toByteArray()))
        assertNull(WebdavHead.parse((expected.dropLast(1) + ",\"extra\":1}").toByteArray()))
        assertNull(WebdavHead.parse(expected.replace(",\"schema_ver\":1", "").toByteArray()))
        // schema_ver != 1
        assertNull(WebdavHead.parse(expected.replace("\"schema_ver\":1", "\"schema_ver\":2").toByteArray()))
        // object_name pattern / rev-hash mismatch
        assertNull(WebdavHead.parse(expected.replace("objects/3-$hash.bin", "objects/4-$hash.bin").toByteArray()))
        assertNull(WebdavHead.parse(expected.replace("objects/3-$hash.bin", "3-$hash.bin").toByteArray()))
        assertNull(WebdavHead.parse(expected.replace(hash, "A".repeat(64)).toByteArray()))
        // parent self loop
        assertNull(WebdavHead.parse(expected.replace("\"parent_hash\":\"${"b".repeat(64)}\"", "\"parent_hash\":\"$hash\"").toByteArray()))
        // bad device id
        assertNull(WebdavHead.parse(expected.replace(uuid, "not-a-uuid").toByteArray()))
        // updated_at negative
        assertNull(WebdavHead.parse(expected.replace("1700000000", "-1").toByteArray()))
        // rev 0
        assertNull(WebdavHead.parse(expected.replace("\"rev\":3", "\"rev\":0").replace("objects/3-", "objects/0-").toByteArray()))
    }

    @Test
    fun `sha256 hex is lowercase over envelope bytes`() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            webdavSha256Hex("abc".toByteArray()),
        )
    }

    @Test
    fun `router implements six KS matrix cells`() {
        val endpoint = SshInEndpoint("127.0.0.1", 1080, "ssh-split", "secret")
        for (ks in SshKsMode.entries) {
            val viaProxy = WebdavRouter.decide(ks, proxyRunning = true, endpoint = endpoint)
            assertTrue(viaProxy is WebdavRoute.ViaProxy)
            assertEquals("proxy", viaProxy.wire)
            val missingEndpoint = WebdavRouter.decide(ks, proxyRunning = true, endpoint = null)
            assertTrue(missingEndpoint is WebdavRoute.Blocked)
            assertEquals(WebdavBlockReason.PROXY_ENDPOINT_UNAVAILABLE, (missingEndpoint as WebdavRoute.Blocked).reason)
        }
        assertEquals(WebdavRoute.Direct, WebdavRouter.decide(SshKsMode.Off, proxyRunning = false, endpoint = endpoint))
        for (ks in listOf(SshKsMode.BlockWhenDisconnected, SshKsMode.AlwaysBlock)) {
            val blocked = WebdavRouter.decide(ks, proxyRunning = false, endpoint = endpoint)
            assertTrue(blocked is WebdavRoute.Blocked)
            assertEquals(WebdavBlockReason.KS_BLOCKED_NO_PROXY, (blocked as WebdavRoute.Blocked).reason)
        }
    }

    @Test
    fun `result strings round trip route and kind`() {
        val proxy = WebdavRoute.ViaProxy(SshInEndpoint("127.0.0.1", 1080, "ssh-split", "p"))
        val ok = WebdavResultStrings.ok(proxy)
        assertEquals("ok@proxy", ok)
        assertEquals("proxy", WebdavResultStrings.routeOf(ok))
        assertEquals("ok", WebdavResultStrings.kindOf(ok))
        val conflict = WebdavResultStrings.ok(WebdavRoute.Direct, conflictMerged = true)
        assertEquals("conflict_merged@direct", conflict)
        assertTrue(WebdavResultStrings.isConflictMerged(conflict))
        val failed = WebdavResultStrings.failed(WebdavErrorCode.AUTH, proxy, "401")
        assertEquals("failed:auth:401@proxy", failed)
        assertTrue(WebdavResultStrings.isFailed(failed))
        assertEquals("failed", WebdavResultStrings.kindOf(failed))
        val paused = WebdavResultStrings.paused("rollback", WebdavRoute.Direct)
        assertEquals("paused:rollback@direct", paused)
        assertTrue(WebdavResultStrings.isPaused(paused))
        assertEquals("direct", WebdavResultStrings.routeOf(paused))
        assertEquals(uuid, UUID.fromString(uuid).toString())
    }
}
