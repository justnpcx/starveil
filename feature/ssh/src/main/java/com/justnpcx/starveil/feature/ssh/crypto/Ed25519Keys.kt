package com.justnpcx.starveil.feature.ssh.crypto

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters

/** OpenSSH-format Ed25519 public key + fingerprint, and PKCS#8 private material. */
data class GeneratedEd25519Key(
    val publicKey: String,
    val fingerprint: String,
    /** PKCS#8 bytes; wrapped by SecretCipher before it touches the database. */
    val privateKeyPkcs8: ByteArray,
)

object Ed25519Keys {

    fun generate(): GeneratedEd25519Key {
        val privateParams = Ed25519PrivateKeyParameters(SecureRandom())
        val publicParams = privateParams.generatePublicKey()
        val rawPublic = publicParams.encoded
        val blob = sshString("ssh-ed25519".toByteArray(Charsets.US_ASCII)) + sshString(rawPublic)
        val publicKey = "ssh-ed25519 " + Base64.getEncoder().encodeToString(blob)
        val digest = MessageDigest.getInstance("SHA-256").digest(blob)
        val fingerprint = "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(digest)
        return GeneratedEd25519Key(
            publicKey = publicKey,
            fingerprint = fingerprint,
            privateKeyPkcs8 = pkcs8FromSeed(privateParams.encoded),
        )
    }

    fun privatePem(pkcs8: ByteArray): String {
        // Keys generated before the E segment stored the raw 32-byte seed;
        // wrapping it as PKCS#8 keeps those blobs decryptable.
        val der = if (pkcs8.size == SEED_BYTES) pkcs8FromSeed(pkcs8) else pkcs8
        val body = Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(der)
        return "-----BEGIN PRIVATE KEY-----\n$body\n-----END PRIVATE KEY-----\n"
    }

    /** RFC 8410 PKCS#8 wrapper around the raw 32-byte Ed25519 seed. */
    private fun pkcs8FromSeed(seed: ByteArray): ByteArray {
        require(seed.size == SEED_BYTES) { "Ed25519 seed must be $SEED_BYTES bytes" }
        return PKCS8_PREFIX + seed
    }

    private val PKCS8_PREFIX = byteArrayOf(
        0x30, 0x2e, 0x02, 0x01, 0x00, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70,
        0x04, 0x22, 0x04, 0x20,
    )
    private const val SEED_BYTES = 32

    private fun sshString(bytes: ByteArray): ByteArray {
        val len = bytes.size
        return byteArrayOf(
            (len ushr 24).toByte(),
            (len ushr 16).toByte(),
            (len ushr 8).toByte(),
            len.toByte(),
        ) + bytes
    }
}
