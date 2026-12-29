package com.justnpcx.starveil.feature.ssh.pairing

import java.security.SecureRandom
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PairingCryptoTest {
    private val random = SecureRandom()

    @Test
    fun `x25519 agreement matches on both sides and rejects short keys`() {
        val host = PairingCrypto.generateKeyPair(random)
        val joiner = PairingCrypto.generateKeyPair(random)
        val a = PairingCrypto.agree(host.privateKey, joiner.publicKey)
        val b = PairingCrypto.agree(joiner.privateKey, host.publicKey)
        assertArrayEquals(a, b)
        assertTrue(a.any { it != 0.toByte() })
        try {
            PairingCrypto.agree(ByteArray(16), host.publicKey)
            throw AssertionError("expected failure")
        } catch (e: PairingException) {
            assertEquals(PairingError.OFFER_INVALID, e.error)
        }
    }

    @Test
    fun `hkdf derivations are deterministic and domain separated`() {
        val code = ByteArray(16) { it.toByte() }
        val offerKey1 = PairingCrypto.manualOfferKey(code)
        val offerKey2 = PairingCrypto.manualOfferKey(code)
        assertArrayEquals(offerKey1, offerKey2)
        assertEquals(32, offerKey1.size)
        assertFalse(offerKey1.contentEquals(PairingCrypto.manualResponseKey(code)))
        assertEquals(
            PairingCrypto.manualOfferObjectId(code),
            PairingCrypto.manualObjectId(code, ""),
        )
        assertFalse(
            PairingCrypto.manualOfferObjectId(code) ==
                PairingCrypto.manualResponseObjectId(code),
        )
    }

    @Test
    fun `aead seal open roundtrip and rejects tamper or wrong ad`() {
        val key = ByteArray(32) { (it * 3 + 5).toByte() }
        val ad = "starveil-pairing-offer|abc".toByteArray()
        val plain = "{\"v\":1}".toByteArray()
        val sealed = PairingCrypto.sealWithKey(key, plain, ad, random)
        assertArrayEquals(plain, PairingCrypto.openWithKey(key, sealed, ad))
        assertNull(PairingCrypto.openWithKey(key, sealed, "other".toByteArray()))
        val tampered = sealed.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
        assertNull(PairingCrypto.openWithKey(key, tampered, ad))
        assertNull(PairingCrypto.openWithKey(key, sealed.copyOf(4), ad))
        val otherKey = key.copyOf().also { it[0] = (it[0].toInt() xor 1).toByte() }
        assertNull(PairingCrypto.openWithKey(otherKey, sealed, ad))
    }

    @Test
    fun `sas is six digits identical on both sides and bound to keys and nonce`() {
        val host = PairingCrypto.generateKeyPair(random)
        val joiner = PairingCrypto.generateKeyPair(random)
        val nonce = ByteArray(16) { (it + 1).toByte() }
        val sharedHost = PairingCrypto.agree(host.privateKey, joiner.publicKey)
        val sharedJoiner = PairingCrypto.agree(joiner.privateKey, host.publicKey)
        val sasHost = PairingCrypto.sas(sharedHost, host.publicKey, joiner.publicKey, nonce)
        val sasJoiner = PairingCrypto.sas(sharedJoiner, host.publicKey, joiner.publicKey, nonce)
        assertEquals(sasHost, sasJoiner)
        assertTrue(sasHost.matches(Regex("^[0-9]{6}$")))
        val otherNonce = nonce.copyOf().also { it[0] = (it[0].toInt() xor 1).toByte() }
        assertFalse(sasHost == PairingCrypto.sas(sharedHost, host.publicKey, joiner.publicKey, otherNonce))
        val otherJoiner = PairingCrypto.generateKeyPair(random)
        assertFalse(sasHost == PairingCrypto.sas(sharedHost, host.publicKey, otherJoiner.publicKey, nonce))
    }

    @Test
    fun `sealed box opens only with matching ephemeral key and ad`() {
        val host = PairingCrypto.generateKeyPair(random)
        val joiner = PairingCrypto.generateKeyPair(random)
        val nonce = ByteArray(16) { 9 }
        val vmk = ByteArray(32) { (it * 2).toByte() }
        val shared = PairingCrypto.agree(host.privateKey, joiner.publicKey)
        val box = PairingCrypto.sealedBoxSeal(shared, host.publicKey, joiner.publicKey, nonce, vmk, random)
        val encoded = box.encode()
        val parsed = PairingSealedBox.parse(encoded)
        assertNotNull(parsed)
        val sharedJoiner = PairingCrypto.agree(joiner.privateKey, host.publicKey)
        val opened = PairingCrypto.sealedBoxOpen(
            sharedJoiner,
            host.publicKey,
            joiner.publicKey,
            nonce,
            parsed!!,
        )
        assertNotNull(opened)
        assertArrayEquals(vmk, opened)
        // Wrong nonce changes both key and AD -> rejected.
        assertNull(
            PairingCrypto.sealedBoxOpen(
                sharedJoiner,
                host.publicKey,
                joiner.publicKey,
                nonce.copyOf().also { it[0] = 7 },
                parsed,
            ),
        )
        val attacker = PairingCrypto.generateKeyPair(random)
        val wrongShared = PairingCrypto.agree(attacker.privateKey, host.publicKey)
        assertNull(PairingCrypto.sealedBoxOpen(wrongShared, host.publicKey, joiner.publicKey, nonce, parsed))
    }

    @Test
    fun `qr payload roundtrip and rejects malformed or insecure input`() {
        val pub = ByteArray(32) { (it + 3).toByte() }
        val nonce = ByteArray(16) { (it + 5).toByte() }
        val payload = PairingQrPayload(
            webdavUrl = "https://dav.example.com/dav",
            objectId = "0123456789abcdef0123456789abcdef",
            hostPublicKey = pub,
            nonce = nonce,
            deviceName = "Living Room TV",
            expiresAt = 1_800_000_000_000L,
        )
        val text = payload.encode()
        assertFalse(text.contains("pass"))
        val parsed = PairingQrPayload.parse(text)
        assertNotNull(parsed)
        assertEquals(payload.webdavUrl, parsed!!.webdavUrl)
        assertEquals(payload.objectId, parsed.objectId)
        assertArrayEquals(pub, parsed.hostPublicKey)
        assertArrayEquals(nonce, parsed.nonce)
        assertEquals(payload.deviceName, parsed.deviceName)
        assertEquals(payload.expiresAt, parsed.expiresAt)
        assertNull(PairingQrPayload.parse("not-a-qr"))
        assertNull(PairingQrPayload.parse(text.replace("https%3A%2F%2F", "http%3A%2F%2F")))
        assertNull(PairingQrPayload.parse(text.replace("&e=", "&x=")))
        assertNull(PairingQrPayload.parse(text.replace("&o=", "&o=zz")))
        assertNull(PairingQrPayload.parse(text + "&extra=1"))
    }
}
