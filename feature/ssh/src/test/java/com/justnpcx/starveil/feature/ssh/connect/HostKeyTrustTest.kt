package com.justnpcx.starveil.feature.ssh.connect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

/** [B-4] host key normalisation, deterministic uuid, trust transitions, hardened update/rollback. */
class HostKeyTrustTest {

    private fun ok(raw: String): String = (HostAddressNormalizer.normalize(raw) as HostAddressNormalizer.Result.Ok).normalized
    private fun invalid(raw: String) = HostAddressNormalizer.normalize(raw) as HostAddressNormalizer.Result.Invalid

    @Test
    fun `address normalisation canonicalises case trailing dots ipv6 brackets zones and idna`() {
        assertEquals("example.com", ok("  Example.COM. "))
        assertEquals("xn--bcher-kva.example", ok("Bücher.Example"))
        assertEquals("2001:db8::1", ok("2001:0DB8:0000:0000:0000:0000:0000:0001"))
        assertEquals("2001:db8::1", ok("[2001:db8::1]"))
        assertEquals("fe80::1%eth0", ok("FE80::1%ETH0"))
        assertEquals("127.0.0.1", ok("127.0.0.1"))
        assertEquals("::ffff:c000:201", ok("::FFFF:192.0.2.1"))
    }

    @Test
    fun `address normalisation rejects leading-zero ipv4 controls whitespace and bad forms`() {
        assertEquals("invalid IPv4", invalid("010.0.0.1").reason)
        assertEquals("whitespace", invalid("exa mple.com").reason)
        assertEquals("empty", invalid("   ").reason)
        assertEquals("control character", invalid("host\u0007").reason)
        assertEquals("zone on non-IPv6 address", invalid("example.com%eth0").reason)
        assertEquals("invalid IDNA", invalid("exa_mple!.com").reason)
    }

    @Test
    fun `known-host uuid is deterministic v5 over canonical natural key`() {
        val a = KnownHostId.uuidFor("example.com", 22, "ssh-ed25519")
        val b = KnownHostId.uuidFor("example.com", 22, "ssh-ed25519")
        assertEquals(a, b)
        val uuid = UUID.fromString(a)
        assertEquals(5, uuid.version())
        assertEquals(2, uuid.variant())
        assertEquals(
            "starveil:known-host:v1:[\"example.com\",22,\"ssh-ed25519\"]",
            KnownHostId.canonicalName("example.com", 22, "ssh-ed25519"),
        )
        assertNotEquals(a, KnownHostId.uuidFor("example.com", 2222, "ssh-ed25519"))
        assertNotEquals(a, KnownHostId.uuidFor("example.com", 22, "ssh-rsa"))
        assertNotEquals(a, KnownHostId.uuidFor("EXAMPLE.com", 22, "ssh-ed25519"))
    }

    @Test
    fun `algorithm normalisation and weak algorithm flag`() {
        assertEquals("ssh-ed25519", HostKeyTrust.normalizeAlgorithm(" SSH-ED25519 "))
        assertTrue(HostKeyTrust.isWeakAlgorithm("ssh-rsa"))
        assertFalse(HostKeyTrust.isWeakAlgorithm("rsa-sha2-512"))
        assertFalse(HostKeyTrust.isWeakAlgorithm("ssh-ed25519"))
    }

    @Test
    fun `first use is tofu with weak warning and algorithm change hint`() {
        val tofu = HostKeyTrust.evaluate(emptyList(), "example.com", 22, "SSH-RSA", "SHA256:abc")
        assertTrue(tofu is HostKeyEvaluation.FirstUse)
        tofu as HostKeyEvaluation.FirstUse
        assertTrue(tofu.weakAlgorithm)
        assertFalse(tofu.algorithmChanged)
        assertTrue(tofu.previousAlgorithms.isEmpty())

        val existing = HostKeyTrust.tofuPin("example.com", 22, "ssh-ed25519", "SHA256:abc", 100L)
        val second = HostKeyTrust.evaluate(
            listOf(existing), "example.com", 22, "rsa-sha2-512", "SHA256:def",
        ) as HostKeyEvaluation.FirstUse
        assertFalse(second.weakAlgorithm)
        assertTrue(second.algorithmChanged)
        assertEquals(listOf("ssh-ed25519"), second.previousAlgorithms)
    }

    @Test
    fun `local and sync_confirmed matching pins trust silently while sync asks every time`() {
        val local = HostKeyTrust.tofuPin("example.com", 22, "ssh-ed25519", "SHA256:abc", 100L)
        assertEquals(HostKeyEvaluation.Trusted(local), HostKeyTrust.evaluate(listOf(local), "example.com", 22, "ssh-ed25519", "SHA256:abc"))

        val confirmed = HostKeyTrust.confirmSync(local.copy(trustSource = TrustSource.SYNC), 200L)
        assertEquals(TrustSource.SYNC_CONFIRMED, confirmed.trustSource)
        assertEquals(HostKeyEvaluation.Trusted(confirmed), HostKeyTrust.evaluate(listOf(confirmed), "example.com", 22, "ssh-ed25519", "SHA256:abc"))

        val synced = local.copy(trustSource = TrustSource.SYNC, sourceDevice = "Tablet", trustedAt = 150L)
        val eval = HostKeyTrust.evaluate(listOf(synced), "example.com", 22, "ssh-ed25519", "SHA256:abc")
        assertTrue(eval is HostKeyEvaluation.SyncConfirm)
        eval as HostKeyEvaluation.SyncConfirm
        assertEquals("Tablet", eval.sourceDeviceName)
        assertEquals(150L, eval.trustedAt)
    }

    @Test
    fun `mismatch returns old pin and presented fingerprint and never trusts`() {
        val pin = HostKeyTrust.tofuPin("example.com", 22, "ssh-ed25519", "SHA256:old", 100L)
        val eval = HostKeyTrust.evaluate(listOf(pin), "example.com", 22, "ssh-ed25519", "SHA256:new")
        assertTrue(eval is HostKeyEvaluation.Mismatch)
        eval as HostKeyEvaluation.Mismatch
        assertEquals(pin, eval.pin)
        assertEquals("SHA256:new", eval.presentedFingerprint)
    }

    @Test
    fun `multiple algorithms store and evaluate independently`() {
        val ed = HostKeyTrust.tofuPin("example.com", 22, "ssh-ed25519", "SHA256:ed", 100L)
        val rsa = HostKeyTrust.tofuPin("example.com", 22, "rsa-sha2-256", "SHA256:rsa", 101L)
        assertNotEquals(ed.uuid, rsa.uuid)
        assertEquals(HostKeyEvaluation.Trusted(ed), HostKeyTrust.evaluate(listOf(ed, rsa), "example.com", 22, "ssh-ed25519", "SHA256:ed"))
        assertEquals(HostKeyEvaluation.Trusted(rsa), HostKeyTrust.evaluate(listOf(ed, rsa), "example.com", 22, "rsa-sha2-256", "SHA256:rsa"))
        assertTrue(HostKeyTrust.evaluate(listOf(ed, rsa), "example.com", 22, "rsa-sha2-512", "SHA256:x") is HostKeyEvaluation.FirstUse)
    }

    @Test
    fun `fingerprint last four is case-insensitive and accepts prefix and padding`() {
        val fp = "SHA256:AbCdEfGhIjKlMnOpQrStUvWxYz0123="
        assertEquals("0123", HostKeyTrust.fingerprintSuffix(fp))
        assertTrue(HostKeyTrust.lastFourMatches(fp, "0123"))
        assertTrue(HostKeyTrust.lastFourMatches(fp, " 0123 "))
        assertTrue(HostKeyTrust.lastFourMatches("SHA256:xyzZ", "xyzz"))
        assertFalse(HostKeyTrust.lastFourMatches(fp, "012"))
        assertFalse(HostKeyTrust.lastFourMatches(fp, "1234"))
    }

    @Test
    fun `hardened update requires all three proofs and then moves old pin to history with local source`() {
        val pin = HostKeyTrust.tofuPin("example.com", 22, "ssh-ed25519", "SHA256:old", 100L)
        val rejected = HostKeyTrust.applyUpdate(pin, "SHA256:newWXYZ", false, "1234", false, 200L)
        assertTrue(rejected is HardenedUpdateResult.Rejected)
        assertEquals(
            setOf(HardenedRequirement.EXTERNAL_VERIFIED, HardenedRequirement.LAST_FOUR, HardenedRequirement.CREDENTIAL),
            (rejected as HardenedUpdateResult.Rejected).missing,
        )
        assertEquals(
            setOf(HardenedRequirement.CREDENTIAL),
            HostKeyTrust.canApplyHardened("SHA256:newWXYZ", true, "WXYZ", false),
        )
        assertTrue(HostKeyTrust.canApplyHardened("SHA256:newWXYZ", true, "wxyz", true).isEmpty())

        val applied = HostKeyTrust.applyUpdate(pin, "SHA256:newWXYZ", true, "wxyz", true, 300L) as HardenedUpdateResult.Applied
        assertEquals("SHA256:newWXYZ", applied.newPin.fingerprint)
        assertEquals(TrustSource.LOCAL, applied.newPin.trustSource)
        assertEquals(300L, applied.newPin.trustedAt)
        assertEquals(pin.uuid, applied.newPin.uuid)
        assertEquals("SHA256:old", applied.historyFingerprint)
        assertEquals("user_update", applied.reason)
    }

    @Test
    fun `rollback uses the same hardened flow and writes rollback history`() {
        val pin = HostKeyTrust.tofuPin("example.com", 22, "ssh-ed25519", "SHA256:current", 100L)
        val rejected = HostKeyTrust.applyRollback(pin, "SHA256:older", true, "xxxx", true, 400L)
        assertTrue(rejected is HardenedUpdateResult.Rejected)
        val applied = HostKeyTrust.applyRollback(pin, "SHA256:olderABCD", true, "ABCD", true, 400L) as HardenedUpdateResult.Applied
        assertEquals("SHA256:olderABCD", applied.newPin.fingerprint)
        assertEquals(TrustSource.LOCAL, applied.newPin.trustSource)
        assertEquals("SHA256:current", applied.historyFingerprint)
        assertEquals("rollback", applied.reason)
    }

    @Test
    fun `trust source storage round-trips with local fallback`() {
        assertEquals(TrustSource.LOCAL, TrustSource.fromStorage("local"))
        assertEquals(TrustSource.SYNC, TrustSource.fromStorage("sync"))
        assertEquals(TrustSource.SYNC_CONFIRMED, TrustSource.fromStorage("sync_confirmed"))
        assertEquals(TrustSource.LOCAL, TrustSource.fromStorage("garbage"))
    }
}
