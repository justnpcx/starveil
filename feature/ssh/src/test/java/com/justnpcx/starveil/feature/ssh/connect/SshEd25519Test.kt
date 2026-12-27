package com.justnpcx.starveil.feature.ssh.connect

import com.google.crypto.tink.subtle.Ed25519Sign
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Security
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec

/**
 * Android 11 (API 30) has no platform Ed25519 Signature, while sshlib's
 * bundled provider only supplies KeyFactory/KeyPairGenerator. The Tink-backed
 * provider must register and round-trip sign/verify with DER-encoded keys.
 */
class SshEd25519Test {

    private fun derPublicKey(raw: ByteArray): ByteArray =
        byteArrayOf(0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70, 0x03, 0x21, 0x00) + raw

    private fun derPrivateKey(raw: ByteArray): ByteArray =
        byteArrayOf(
            0x30, 0x2e, 0x02, 0x01, 0x00, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70,
            0x04, 0x22, 0x04, 0x20,
        ) + raw

    @Test
    fun `ensureProvider registers Signature Ed25519 once`() {
        SshEd25519.ensureProvider()
        SshEd25519.ensureProvider()
        assertNotNull(Security.getProvider(SshEd25519.PROVIDER_NAME))
        val sig = Signature.getInstance("Ed25519")
        assertEquals(SshEd25519.PROVIDER_NAME, sig.provider.name)
    }

    @Test
    fun `tink backed signature signs and verifies`() {
        SshEd25519.ensureProvider()
        val pair = Ed25519Sign.KeyPair.newKeyPair()
        val factory = KeyFactory.getInstance("Ed25519")
        val pub = factory.generatePublic(X509EncodedKeySpec(derPublicKey(pair.publicKey)))
        val priv = factory.generatePrivate(PKCS8EncodedKeySpec(derPrivateKey(pair.privateKey)))
        val message = "starveil-ssh-ed25519".toByteArray()

        val signer = Signature.getInstance("Ed25519", SshEd25519.PROVIDER_NAME)
        signer.initSign(priv)
        message.forEach { signer.update(it) }
        val signature = signer.sign()
        assertEquals(64, signature.size)

        val verifier = Signature.getInstance("Ed25519", SshEd25519.PROVIDER_NAME)
        verifier.initVerify(pub)
        verifier.update(message)
        assertTrue(verifier.verify(signature))

        verifier.initVerify(pub)
        verifier.update("tampered".toByteArray())
        assertFalse(verifier.verify(signature))

        val flipped = signature.copyOf().also { it[0] = (it[0].toInt() xor 1).toByte() }
        verifier.initVerify(pub)
        verifier.update(message)
        assertFalse(verifier.verify(flipped))
    }

    @Test(expected = java.security.InvalidKeyException::class)
    fun `rejects key encoding shorter than raw key`() {
        SshEd25519.ensureProvider()
        val shortKey = object : PublicKey {
            override fun getAlgorithm(): String = "Ed25519"
            override fun getFormat(): String = "X.509"
            override fun getEncoded(): ByteArray = ByteArray(16)
        }
        Signature.getInstance("Ed25519", SshEd25519.PROVIDER_NAME).initVerify(shortKey)
    }
}
