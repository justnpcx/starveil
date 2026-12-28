package com.justnpcx.starveil.feature.ssh.sync

import java.security.SecureRandom
import java.util.UUID
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SshEnvelopeTest {

    private val fast = SshEnvelope.KdfParams(mKiB = 8 * 1024, t = 1, p = 1)
    private val random = SecureRandom()
    private val passphrase = "correct-horse-battery"

    private data class Fixture(
        val vmk: ByteArray,
        val kdfSalt: ByteArray,
        val recoverySalt: ByteArray,
        val passNonce: ByteArray,
        val passWrapped: ByteArray,
        val recoveryNonce: ByteArray,
        val recoveryWrapped: ByteArray,
        val recoveryKey: ByteArray,
    )

    private fun fixture(): Fixture {
        val vmk = SshEnvelope.randomBytes(32, random)
        val kdfSalt = SshEnvelope.randomBytes(16, random)
        val recoverySalt = SshEnvelope.randomBytes(16, random)
        val passNonce = SshEnvelope.randomBytes(12, random)
        val recoveryNonce = SshEnvelope.randomBytes(12, random)
        val recoveryKey = SshEnvelope.randomBytes(32, random)
        return Fixture(
            vmk = vmk,
            kdfSalt = kdfSalt,
            recoverySalt = recoverySalt,
            passNonce = passNonce,
            passWrapped = SshEnvelope.sealPassSlot(vmk, passphrase, kdfSalt, passNonce, fast),
            recoveryNonce = recoveryNonce,
            recoveryWrapped = SshEnvelope.sealRecoverySlot(vmk, recoveryKey, recoverySalt, recoveryNonce),
            recoveryKey = recoveryKey,
        )
    }

    private fun seal(f: Fixture, payload: ByteArray = "hello payload".toByteArray(), rev: Long = 7): ByteArray =
        SshEnvelope.seal(
            rev = rev,
            deviceId = UUID.fromString("11111111-2222-3333-4444-555555555555"),
            createdAt = 1_700_000_000L,
            payloadPlaintext = payload,
            vmk = f.vmk,
            passSlotBlob = f.passNonce + f.passWrapped,
            recoverySlotBlob = f.recoveryNonce + f.recoveryWrapped,
            kdfSalt = f.kdfSalt,
            recoverySalt = f.recoverySalt,
            kdfParams = fast,
        )

    @Test
    fun `round trip with fresh slot state opens with passphrase and recovery key`() {
        val f = fixture()
        val bytes = seal(f)
        val parsed = SshEnvelope.parse(bytes)
        assertEquals(SshEnvelope.HEADER_LEN, parsed.headerBytes.size)
        assertEquals(7L, parsed.header.rev)
        assertEquals(UUID.fromString("11111111-2222-3333-4444-555555555555"), parsed.header.deviceId)
        assertEquals(223, parsed.headerBytes.size)

        val opened = SshEnvelope.openPassSlot(
            f.passWrapped, passphrase, f.kdfSalt, f.passNonce, fast,
        )
        assertNotNull(opened)
        assertArrayEquals(f.vmk, opened)
        val plain = SshEnvelope.openPayload(parsed, opened!!)
        assertEquals("hello payload", String(plain))

        val viaRecovery = SshEnvelope.openRecoverySlot(
            f.recoveryWrapped, f.recoveryKey, f.recoverySalt, f.recoveryNonce,
        )
        assertNotNull(viaRecovery)
        assertArrayEquals(f.vmk, viaRecovery)
        assertArrayEquals(plain, SshEnvelope.openPayload(parsed, viaRecovery!!))
    }

    @Test
    fun `rejection classes wrong passphrase tamper header tamper ciphertext`() {
        val f = fixture()
        val bytes = seal(f)

        assertNull(
            SshEnvelope.openPassSlot(f.passWrapped, "wrong-passphrase", f.kdfSalt, f.passNonce, fast),
        )

        // Tamper every header byte: parse or payload open must reject each one.
        for (index in 0 until SshEnvelope.HEADER_LEN) {
            val tamperedHeader = bytes.copyOf()
            tamperedHeader[index] = (tamperedHeader[index].toInt() xor 0x01).toByte()
            val rejected = try {
                val parsedTampered = SshEnvelope.parse(tamperedHeader)
                SshEnvelope.openPayload(parsedTampered, f.vmk)
                false
            } catch (expected: SshEnvelope.SshEnvelopeException) {
                true
            }
            assertTrue("tampered header byte $index must be rejected", rejected)
        }

        val tamperedCipher = bytes.copyOf()
        tamperedCipher[bytes.size - 1] = (tamperedCipher[bytes.size - 1].toInt() xor 0x01).toByte()
        val parsedCipher = SshEnvelope.parse(tamperedCipher)
        try {
            SshEnvelope.openPayload(parsedCipher, f.vmk)
            fail("tampered ciphertext must fail")
        } catch (expected: SshEnvelope.SshEnvelopeException) {
            assertEquals(SshEnvelope.EnvelopeError.TAMPERED, expected.error)
        }
    }

    @Test
    fun `over clamp params unknown version length mismatch and trailing bytes are rejected before kdf`() {
        val f = fixture()
        val bytes = seal(f)

        // format_ver = 2 → upgrade required.
        val format2 = bytes.copyOf()
        format2[5] = 2
        assertEnvelopeError(SshEnvelope.EnvelopeError.UPGRADE_REQUIRED) { SshEnvelope.parse(format2) }

        // kdf_id = 2 → upgrade required.
        val kdf2 = bytes.copyOf()
        kdf2[10] = 2
        assertEnvelopeError(SshEnvelope.EnvelopeError.UPGRADE_REQUIRED) { SshEnvelope.parse(kdf2) }

        // wrap_alg = 2 → upgrade required.
        val wrap2 = bytes.copyOf()
        wrap2[10 + 1 + 4 + 1 + 1 + 16] = 2
        assertEnvelopeError(SshEnvelope.EnvelopeError.UPGRADE_REQUIRED) { SshEnvelope.parse(wrap2) }

        // argon_m_kib over 256 MiB → BAD_PARAMS; must return immediately (no derivation).
        val overMem = bytes.copyOf()
        overMem[11] = 0x40
        overMem[12] = 0x00
        overMem[13] = 0x00
        overMem[14] = 0x00 // 1 GiB
        val started = System.nanoTime()
        assertEnvelopeError(SshEnvelope.EnvelopeError.BAD_PARAMS) { SshEnvelope.parse(overMem) }
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        assertTrue("clamp rejection took ${elapsedMs}ms", elapsedMs < 500)

        // argon_t = 0 / p = 5 → BAD_PARAMS.
        val t0 = bytes.copyOf()
        t0[15] = 0
        assertEnvelopeError(SshEnvelope.EnvelopeError.BAD_PARAMS) { SshEnvelope.parse(t0) }
        val p5 = bytes.copyOf()
        p5[16] = 5
        assertEnvelopeError(SshEnvelope.EnvelopeError.BAD_PARAMS) { SshEnvelope.parse(p5) }

        // Trailing byte and truncation → LENGTH_MISMATCH.
        assertEnvelopeError(SshEnvelope.EnvelopeError.LENGTH_MISMATCH) {
            SshEnvelope.parse(bytes + byteArrayOf(0))
        }
        assertEnvelopeError(SshEnvelope.EnvelopeError.LENGTH_MISMATCH) {
            SshEnvelope.parse(bytes.copyOf(bytes.size - 1))
        }
    }

    @Test
    fun `recovery slot ad survives passphrase change and argon param change while swapped slots fail`() {
        val f = fixture()
        val newParams = SshEnvelope.KdfParams(mKiB = 16 * 1024, t = 2, p = 1)
        val newSalt = SshEnvelope.randomBytes(16, random)
        val newNonce = SshEnvelope.randomBytes(12, random)
        val newPassWrapped = SshEnvelope.sealPassSlot(
            f.vmk, "new-passphrase-1234", newSalt, newNonce, newParams,
        )
        // Recovery slot bytes unchanged: old recovery key still opens VMK.
        val opened = SshEnvelope.openRecoverySlot(
            f.recoveryWrapped, f.recoveryKey, f.recoverySalt, f.recoveryNonce,
        )
        assertArrayEquals(f.vmk, opened)

        // Swapping the two slots' ciphertext must fail their distinct ADs.
        assertNull(
            SshEnvelope.openPassSlot(f.recoveryWrapped, passphrase, f.kdfSalt, f.passNonce, fast),
        )
        assertNull(
            SshEnvelope.openRecoverySlot(
                f.passWrapped, f.recoveryKey, f.recoverySalt, f.recoveryNonce,
            ),
        )

        // Tampering argon params changes the pass slot AD → auth fails.
        val tamperedParams = fast.copy(t = 2)
        assertNull(
            SshEnvelope.openPassSlot(f.passWrapped, passphrase, f.kdfSalt, f.passNonce, tamperedParams),
        )

        // New pass slot opens with the new passphrase and params.
        val newOpened = SshEnvelope.openPassSlot(
            newPassWrapped, "new-passphrase-1234", newSalt, newNonce, newParams,
        )
        assertArrayEquals(f.vmk, newOpened)
    }

    @Test
    fun `exporting repeatedly does not rotate vmk or slots`() {
        val f = fixture()
        val passSlot = f.passNonce + f.passWrapped
        val recoverySlot = f.recoveryNonce + f.recoveryWrapped
        val first = seal(f, "payload".toByteArray(), rev = 1)
        val firstParsed = SshEnvelope.parse(first)
        var last = first
        repeat(10_000) { i ->
            last = seal(f, "payload".toByteArray(), rev = (i + 2).toLong())
        }
        val lastParsed = SshEnvelope.parse(last)
        assertArrayEquals(passSlot, lastParsed.header.passSlotBlob)
        assertArrayEquals(recoverySlot, lastParsed.header.recoverySlotBlob)
        assertArrayEquals(firstParsed.header.kdfSalt, lastParsed.header.kdfSalt)
        assertArrayEquals(firstParsed.header.recoverySalt, lastParsed.header.recoverySalt)
        assertArrayEquals(firstParsed.header.passWrappedVmk, lastParsed.header.passWrappedVmk)
        assertArrayEquals(firstParsed.header.recoveryWrappedVmk, lastParsed.header.recoveryWrappedVmk)
        // Payload nonce is random per export, not reused.
        assertFalse(firstParsed.header.payloadNonce.contentEquals(lastParsed.header.payloadNonce))
        assertArrayEquals(f.vmk, SshEnvelope.openRecoverySlot(
            f.recoveryWrapped, f.recoveryKey, f.recoverySalt, f.recoveryNonce,
        ))
    }

    @Test
    fun `bc and jce chacha20 poly1305 implementations interoperate`() {
        val f = fixture()
        val plain = "interop payload".toByteArray()
        val nonce = SshEnvelope.randomBytes(12, random)
        val ad = "associated data".toByteArray()

        val bcSealed = SshEnvelope.BcChaCha20Poly1305.seal(f.vmk, nonce, plain, ad)
        assertArrayEquals(plain, SshEnvelope.JceChaCha20Poly1305.open(f.vmk, nonce, bcSealed, ad))

        val jceSealed = SshEnvelope.JceChaCha20Poly1305.seal(f.vmk, nonce, plain, ad)
        assertArrayEquals(plain, SshEnvelope.BcChaCha20Poly1305.open(f.vmk, nonce, jceSealed, ad))
        assertNull(SshEnvelope.JceChaCha20Poly1305.open(f.vmk, nonce, jceSealed, "other".toByteArray()))

        val sealedWithJce = SshEnvelope.seal(
            rev = 9,
            deviceId = UUID.randomUUID(),
            createdAt = 123L,
            payloadPlaintext = plain,
            vmk = f.vmk,
            passSlotBlob = f.passNonce + f.passWrapped,
            recoverySlotBlob = f.recoveryNonce + f.recoveryWrapped,
            kdfSalt = f.kdfSalt,
            recoverySalt = f.recoverySalt,
            kdfParams = fast,
            aead = SshEnvelope.JceChaCha20Poly1305,
        )
        val parsed = SshEnvelope.parse(sealedWithJce)
        assertArrayEquals(plain, SshEnvelope.openPayload(parsed, f.vmk, SshEnvelope.BcChaCha20Poly1305))
        val bcSealedEnvelope = seal(f, plain)
        assertArrayEquals(
            plain,
            SshEnvelope.openPayload(
                SshEnvelope.parse(bcSealedEnvelope),
                f.vmk,
                SshEnvelope.JceChaCha20Poly1305,
            ),
        )
    }

    @Test
    fun `recovery key codec round trips with crockford aliases and checksum`() {
        val key = SshEnvelope.randomBytes(32, random)
        val text = SshEnvelope.RecoveryKeyCodec.encode(key)
        assertTrue(text.contains('-'))
        assertArrayEquals(key, SshEnvelope.RecoveryKeyCodec.decode(text))
        assertArrayEquals(key, SshEnvelope.RecoveryKeyCodec.decode(text.lowercase().replace("-", " ")))
        // Checksum tampering rejected.
        val chars = text.toCharArray()
        val last = chars.lastIndex
        chars[last] = if (chars[last] == '0') '1' else '0'
        assertNull(SshEnvelope.RecoveryKeyCodec.decode(String(chars)))
        assertNull(SshEnvelope.RecoveryKeyCodec.decode("not-a-key"))
    }

    private fun assertEnvelopeError(
        expected: SshEnvelope.EnvelopeError,
        block: () -> Unit,
    ) {
        try {
            block()
            fail("expected $expected")
        } catch (e: SshEnvelope.SshEnvelopeException) {
            assertEquals(expected, e.error)
        }
    }
}
