package com.justnpcx.starveil.feature.ssh.crypto

import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** In-memory JCA stand-in for AndroidKeyStore AES-256-GCM (plain JVM tests). */
internal class InMemoryKeystoreAesGcm : KeystoreAesGcm {
    val keys = mutableMapOf<String, SecretKey>()
    val authAliases = mutableSetOf<String>()

    private fun newKey(): SecretKey =
        KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    override fun wrap(alias: String, plain: ByteArray): ByteArray {
        val key = keys.getOrPut(alias) { newKey() }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return cipher.iv + cipher.doFinal(plain)
    }

    override fun unwrap(alias: String, blob: ByteArray): ByteArray {
        val key = keys[alias] ?: error("missing keystore alias $alias")
        require(blob.size > 12) { "wrapped secret is truncated" }
        val iv = blob.copyOfRange(0, 12)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return cipher.doFinal(blob.copyOfRange(12, blob.size))
    }

    override fun newCipher(
        alias: String,
        encrypt: Boolean,
        requireAuth: Boolean,
        iv: ByteArray?,
    ): Cipher {
        val key = if (encrypt) {
            keys.getOrPut(alias) {
                if (requireAuth) authAliases += alias
                newKey()
            }
        } else {
            keys[alias] ?: error("missing keystore alias $alias")
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        if (encrypt) {
            cipher.init(Cipher.ENCRYPT_MODE, key)
        } else {
            require(iv != null && iv.size == 12) { "auth decrypt requires 12-byte IV" }
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        }
        return cipher
    }

    override fun delete(alias: String) {
        keys.remove(alias)
        authAliases.remove(alias)
    }
}

class EnvelopeKeyMaterialCipherTest {

    private val keystore = InMemoryKeystoreAesGcm()
    private val cipher = EnvelopeKeyMaterialCipher(keystore)

    private fun payloadOf(blob: ByteArray): ByteArray {
        val wrappedLen = ((blob[9].toInt() and 0xFF) shl 8) or (blob[10].toInt() and 0xFF)
        return blob.copyOfRange(11 + wrappedLen, blob.size)
    }

    private fun encryptHandle(uuid: String): KeyAuthCipher {
        val c = cipher.newAuthCipher(uuid, encrypt = true)
        return JcaKeyAuthCipher(c, encrypt = true)
    }

    private fun decryptHandle(uuid: String, blob: ByteArray): KeyAuthCipher {
        val c = cipher.newAuthCipher(uuid, encrypt = false, existingBlob = blob)
        return JcaKeyAuthCipher(c, encrypt = false)
    }

    @Test
    fun `wrap unwrap roundtrip uses per-key aliases and ciphertext envelope`() {
        val plain = "private key material".toByteArray()
        val blobA = cipher.wrap("key-a", plain)
        val blobB = cipher.wrap("key-b", plain)

        assertTrue(cipher.isEnvelope(blobA))
        assertFalse(cipher.isAuthBound(blobA))
        assertEquals("STVDEK01", String(blobA, 0, 8, Charsets.US_ASCII))
        assertFalse(String(blobA, Charsets.UTF_8).contains("private key material"))
        assertFalse(blobA.contentEquals(blobB))
        assertFalse(payloadOf(blobA).contentEquals(payloadOf(blobB)))

        assertTrue(keystore.keys.containsKey("starveil.ssh.dek.key-a"))
        assertTrue(keystore.keys.containsKey("starveil.ssh.dek.key-b"))
        assertTrue(keystore.authAliases.isEmpty())

        assertArrayEquals(plain, cipher.unwrap("key-a", blobA))
        assertArrayEquals(plain, cipher.unwrap("key-b", blobB))
    }

    @Test
    fun `rewrap binds and unbinds DEK without touching payload bytes`() {
        val uuid = "key-auth"
        val plain = "secret material".toByteArray()
        val normal = cipher.wrap(uuid, plain)
        val normalPayload = payloadOf(normal)

        val auth = cipher.rewrap(uuid, normal, KeyAuthMode.BIOMETRIC, encryptHandle(uuid))
        assertTrue(cipher.isEnvelope(auth))
        assertTrue(cipher.isAuthBound(auth))
        assertTrue(normalPayload.contentEquals(payloadOf(auth)))
        assertTrue(keystore.authAliases.contains("starveil.ssh.dek.auth.$uuid"))

        // Auth-bound blob cannot be unwrapped without an authorized cipher.
        assertThrows(KeyMaterialAuthRequiredException::class.java) {
            cipher.unwrap(uuid, auth)
        }
        assertArrayEquals(plain, cipher.unwrap(uuid, auth, decryptHandle(uuid, auth)))

        // Rewrapping back to NONE needs the decrypt handle and restores plain access.
        val back = cipher.rewrap(uuid, auth, KeyAuthMode.NONE, decryptHandle(uuid, auth))
        assertFalse(cipher.isAuthBound(back))
        assertTrue(normalPayload.contentEquals(payloadOf(back)))
        assertArrayEquals(plain, cipher.unwrap(uuid, back))
    }

    @Test
    fun `auth wrap requires authorized encrypt cipher and delete removes both aliases`() {
        val uuid = "key-delete"
        assertThrows(KeyMaterialAuthRequiredException::class.java) {
            cipher.wrap(uuid, "x".toByteArray(), KeyAuthMode.BIOMETRIC, null)
        }
        cipher.wrap(uuid, "x".toByteArray(), KeyAuthMode.BIOMETRIC, encryptHandle(uuid))
        assertTrue(keystore.keys.containsKey("starveil.ssh.dek.auth.$uuid"))
        // Normal alias is not created for an auth-only wrap.
        assertFalse(keystore.keys.containsKey("starveil.ssh.dek.$uuid"))

        cipher.wrap(uuid, "y".toByteArray())
        assertTrue(keystore.keys.containsKey("starveil.ssh.dek.$uuid"))
        cipher.deleteKey(uuid)
        assertFalse(keystore.keys.containsKey("starveil.ssh.dek.$uuid"))
        assertFalse(keystore.keys.containsKey("starveil.ssh.dek.auth.$uuid"))
        assertTrue(keystore.authAliases.isEmpty())
    }

    @Test
    fun `deleteAlias removes only the selected mode`() {
        val uuid = "key-mode"
        cipher.wrap(uuid, "plain".toByteArray())
        cipher.rewrap(uuid, cipher.wrap(uuid, "plain".toByteArray()), KeyAuthMode.BIOMETRIC, encryptHandle(uuid))
        assertTrue(keystore.keys.containsKey("starveil.ssh.dek.$uuid"))
        assertTrue(keystore.keys.containsKey("starveil.ssh.dek.auth.$uuid"))
        cipher.deleteAlias(uuid, KeyAuthMode.NONE)
        assertFalse(keystore.keys.containsKey("starveil.ssh.dek.$uuid"))
        assertTrue(keystore.keys.containsKey("starveil.ssh.dek.auth.$uuid"))
    }

    @Test
    fun `legacy adapter delegates to secret cipher and refuses auth`() {
        val legacyCipher = object : SecretCipher {
            override fun wrap(plain: ByteArray): ByteArray = byteArrayOf(7) + plain
            override fun unwrap(blob: ByteArray): ByteArray = blob.copyOfRange(1, blob.size)
        }
        val legacy = LegacyKeyMaterialCipher(legacyCipher)
        assertFalse(legacy.supportsEnvelope)
        val wrapped = legacy.wrap("k", "abc".toByteArray(), KeyAuthMode.NONE, null)
        assertFalse(legacy.isEnvelope(wrapped))
        assertArrayEquals("abc".toByteArray(), legacy.unwrap("k", wrapped, null))
        assertThrows(IllegalArgumentException::class.java) {
            legacy.wrap("k", "abc".toByteArray(), KeyAuthMode.BIOMETRIC, null)
        }
    }
}
