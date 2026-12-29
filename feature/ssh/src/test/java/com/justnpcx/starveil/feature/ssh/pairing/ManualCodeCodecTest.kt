package com.justnpcx.starveil.feature.ssh.pairing

import java.security.SecureRandom
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualCodeCodecTest {
    private val random = SecureRandom()

    @Test
    fun `encodes 128 bits as 26 crockford chars plus 1 checksum grouped`() {
        repeat(20) {
            val code = ByteArray(16).also { random.nextBytes(it) }
            val text = ManualCodeCodec.encode(code)
            val compact = text.replace("-", "")
            assertEquals(27, compact.length)
            assertEquals("6-6-6-6-3", text.split("-").joinToString("-") { it.length.toString() })
            assertTrue(compact.matches(Regex("^[0-9A-HJKMNP-TV-Z]{27}$")))
            assertArrayEquals(code, ManualCodeCodec.decode(text))
            assertArrayEquals(code, ManualCodeCodec.decode(text.lowercase()))
            assertArrayEquals(code, ManualCodeCodec.decode(compact))
        }
    }

    @Test
    fun `checksum rejects a single character typo`() {
        val code = ByteArray(16) { it.toByte() }
        val text = ManualCodeCodec.encode(code)
        val compact = text.replace("-", "")
        val alphabet = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
        var rejected = 0
        for (pos in 0 until 26) {
            val current = compact[pos]
            val replacement = alphabet[(alphabet.indexOf(current) + 1) % alphabet.length]
            val broken = compact.substring(0, pos) + replacement + compact.substring(pos + 1)
            // A body change alters the checksum; the original checksum no longer matches.
            // The checksum is one Crockford character (5 bits), so a fixed code can have a
            // 1/32 false-accept at some position; this fixed code collides at position 14.
            if (ManualCodeCodec.decode(broken) == null) rejected++
        }
        assertTrue("expected almost all single-character typos to fail, got $rejected", rejected >= 25)
        val brokenFirst = compact.substring(0, 0) +
            alphabet[(alphabet.indexOf(compact[0]) + 1) % alphabet.length] +
            compact.substring(1)
        assertNull("position 0 should fail checksum", ManualCodeCodec.decode(brokenFirst))
        val badCheck = compact.substring(0, 26) + alphabet[(alphabet.indexOf(compact[26]) + 1) % 32]
        assertNull(ManualCodeCodec.decode(badCheck))
    }

    @Test
    fun `accepts crockford aliases and whitespace but rejects invalid input`() {
        val code = ByteArray(16) { (it * 7 + 3).toByte() }
        val text = ManualCodeCodec.encode(code)
        val compact = text.replace("-", "")
        val alias = compact.replace('0', 'O').replace('1', 'I')
        assertArrayEquals(code, ManualCodeCodec.decode(alias))
        assertArrayEquals(code, ManualCodeCodec.decode(text.replace("-", " ")))
        assertNull(ManualCodeCodec.decode(""))
        assertNull(ManualCodeCodec.decode("short"))
        assertNull(ManualCodeCodec.decode(compact.dropLast(1)))
        assertNull(ManualCodeCodec.decode(compact + "0"))
        assertNull(ManualCodeCodec.decode("U" + compact.substring(1)))
        assertNotNull(ManualCodeCodec.normalize(text))
        assertEquals(text, ManualCodeCodec.normalize(alias))
    }

    @Test
    fun `object ids and keys are domain separated and contain no code plaintext`() {
        val code = ByteArray(16) { (it * 11 + 1).toByte() }
        val offerId = PairingCrypto.manualOfferObjectId(code)
        val responseId = PairingCrypto.manualResponseObjectId(code)
        val sealedId = PairingCrypto.manualSealedObjectId(code)
        assertEquals(32, offerId.length)
        assertTrue(offerId.matches(Regex("^[0-9a-f]{32}$")))
        assertTrue(responseId != offerId)
        assertTrue(sealedId != offerId && sealedId != responseId)
        val codeText = ManualCodeCodec.encode(code).replace("-", "")
        for (id in listOf(offerId, responseId, sealedId)) {
            assertTrue(!id.contains(codeText))
            assertTrue(!id.contains(codeText.lowercase()))
        }
        assertTrue(
            !PairingCrypto.manualOfferKey(code).contentEquals(PairingCrypto.manualResponseKey(code)),
        )
    }
}
