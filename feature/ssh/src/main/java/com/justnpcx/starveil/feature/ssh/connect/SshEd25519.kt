package com.justnpcx.starveil.feature.ssh.connect

import com.google.crypto.tink.subtle.Ed25519Sign
import com.google.crypto.tink.subtle.Ed25519Verify
import java.io.ByteArrayOutputStream
import java.security.GeneralSecurityException
import java.security.InvalidKeyException
import java.security.PrivateKey
import java.security.Provider
import java.security.PublicKey
import java.security.Security
import java.security.SignatureException
import java.security.SignatureSpi

/**
 * JCE `Signature.Ed25519` backed by Tink's pure-Java Ed25519.
 *
 * sshlib 0.4.0 calls `Signature.getInstance("Ed25519")` for host-key
 * verification and Ed25519 user-key signing, and its bundled provider only
 * supplies KeyFactory/KeyPairGenerator. Android 11 (API 30) has no platform
 * Ed25519 Signature either, so the handshake fails with
 * `NoSuchAlgorithmException: Ed25519 Signature not available`. Tink is
 * already on the classpath as an sshlib dependency.
 */
object SshEd25519 {
    const val PROVIDER_NAME = "StarveilEd25519"

    fun ensureProvider() {
        if (Security.getProvider(PROVIDER_NAME) == null) {
            Security.insertProviderAt(Ed25519SignatureProvider(), 1)
        }
    }
}

class Ed25519SignatureProvider : Provider(
    SshEd25519.PROVIDER_NAME,
    1.0,
    "Ed25519 Signature via Tink pure Java",
) {
    init {
        put("Signature.Ed25519", TinkEd25519Signature::class.java.name)
    }
}

class TinkEd25519Signature : SignatureSpi() {
    private var verifier: Ed25519Verify? = null
    private var signer: Ed25519Sign? = null
    private val buffer = ByteArrayOutputStream()

    override fun engineInitVerify(publicKey: PublicKey) {
        verifier = Ed25519Verify(rawKey(publicKey.encoded))
        signer = null
        buffer.reset()
    }

    override fun engineInitSign(privateKey: PrivateKey) {
        signer = Ed25519Sign(rawKey(privateKey.encoded))
        verifier = null
        buffer.reset()
    }

    override fun engineUpdate(b: Byte) {
        buffer.write(b.toInt())
    }

    override fun engineUpdate(b: ByteArray, off: Int, len: Int) {
        buffer.write(b, off, len)
    }

    override fun engineSign(): ByteArray {
        val s = signer ?: throw SignatureException("not initialised for signing")
        return try {
            s.sign(buffer.toByteArray())
        } catch (e: GeneralSecurityException) {
            throw SignatureException(e)
        }
    }

    override fun engineVerify(sigBytes: ByteArray): Boolean {
        val v = verifier ?: throw SignatureException("not initialised for verification")
        return try {
            v.verify(sigBytes, buffer.toByteArray())
            true
        } catch (e: GeneralSecurityException) {
            false
        } catch (e: RuntimeException) {
            false
        }
    }

    @Deprecated("Not supported")
    override fun engineSetParameter(param: String?, value: Any?) {
        throw UnsupportedOperationException("Ed25519 does not take parameters")
    }

    @Deprecated("Not supported")
    override fun engineGetParameter(param: String?): Any? {
        throw UnsupportedOperationException("Ed25519 does not take parameters")
    }

    /** X.509 / PKCS#8 DER ends with the raw 32-byte Ed25519 key material. */
    private fun rawKey(encoded: ByteArray?): ByteArray {
        if (encoded == null || encoded.size < KEY_BYTES) {
            throw InvalidKeyException("Unsupported Ed25519 key encoding")
        }
        return encoded.copyOfRange(encoded.size - KEY_BYTES, encoded.size)
    }

    private companion object {
        const val KEY_BYTES = 32
    }
}
