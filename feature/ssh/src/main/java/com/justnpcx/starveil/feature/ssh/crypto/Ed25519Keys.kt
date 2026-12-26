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
            privateKeyPkcs8 = privateParams.encoded,
        )
    }

    fun privatePem(pkcs8: ByteArray): String {
        val body = Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(pkcs8)
        return "-----BEGIN PRIVATE KEY-----\n$body\n-----END PRIVATE KEY-----\n"
    }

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
