package com.justnpcx.starveil.feature.ssh.crypto

import javax.crypto.Cipher

/** Whether a key's data key is protected by an ordinary or per-use-auth Keystore key. */
enum class KeyAuthMode {
    /** Unlocks without user interaction; used for default keys. */
    NONE,

    /** Data key is wrapped by a Keystore key requiring biometric/device credential per use. */
    BIOMETRIC,
}

/**
 * A Cipher already authorized by BiometricPrompt (or an equivalent test
 * double). [iv] is non-null only for encrypt-mode handles; decrypt-mode
 * callers receive the IV from the stored wrapped DEK instead.
 */
interface KeyAuthCipher {
    val iv: ByteArray?
    fun doFinal(input: ByteArray): ByteArray
}

class JcaKeyAuthCipher(
    private val cipher: Cipher,
    private val encrypt: Boolean,
) : KeyAuthCipher {
    override val iv: ByteArray?
        get() = if (encrypt) cipher.iv else null

    override fun doFinal(input: ByteArray): ByteArray = cipher.doFinal(input)
}

class KeyMaterialAuthRequiredException :
    Exception("biometric or device credential authentication is required")

/**
 * Storage-layer protection for SSH private key material.
 *
 * Each key has its own random 256-bit data encryption key (DEK) that encrypts
 * the stored private-key blob. The DEK itself is wrapped by an AES-256-GCM
 * Keystore key (per-key alias) — never stored in the clear. Blobs produced by
 * this format are self-describing (`STVDEK01` magic + flags + wrapped DEK +
 * payload IV/ciphertext); legacy single-alias blobs stay readable through
 * [LegacyKeyMaterialCipher] and are migrated lazily by SshStore.
 */
interface KeyMaterialCipher {
    /** False for the test/back-compat adapter that writes legacy single-alias blobs. */
    val supportsEnvelope: Boolean

    fun isEnvelope(blob: ByteArray): Boolean

    fun isAuthBound(blob: ByteArray): Boolean

    fun wrap(
        keyUuid: String,
        plain: ByteArray,
        auth: KeyAuthMode = KeyAuthMode.NONE,
        authCipher: KeyAuthCipher? = null,
    ): ByteArray

    fun unwrap(
        keyUuid: String,
        blob: ByteArray,
        authCipher: KeyAuthCipher? = null,
    ): ByteArray

    /**
     * Change only the DEK wrapping mode, keeping the encrypted payload intact.
     * [authCipher] is an encrypt handle when moving to [KeyAuthMode.BIOMETRIC]
     * and a decrypt handle when moving away from it.
     */
    fun rewrap(
        keyUuid: String,
        blob: ByteArray,
        toAuth: KeyAuthMode,
        authCipher: KeyAuthCipher? = null,
    ): ByteArray

    /**
     * Prepare an auth-bound Keystore Cipher for BiometricPrompt.CryptoObject.
     * For encrypt, a fresh auth key is created if needed and the returned
     * cipher's IV must be read after init. For decrypt, [existingBlob] supplies
     * the wrapped DEK IV.
     */
    fun newAuthCipher(
        keyUuid: String,
        encrypt: Boolean,
        existingBlob: ByteArray? = null,
    ): Cipher

    fun deleteAlias(keyUuid: String, auth: KeyAuthMode)

    fun deleteKey(keyUuid: String)
}

/**
 * Backwards-compatible adapter used when no envelope cipher is injected
 * (existing unit tests and pre-E databases). Production DI always supplies
 * the envelope cipher; SshStore migrates legacy blobs lazily on read.
 */
class LegacyKeyMaterialCipher(
    private val cipher: SecretCipher,
) : KeyMaterialCipher {
    override val supportsEnvelope: Boolean = false

    override fun isEnvelope(blob: ByteArray): Boolean = false

    override fun isAuthBound(blob: ByteArray): Boolean = false

    override fun wrap(
        keyUuid: String,
        plain: ByteArray,
        auth: KeyAuthMode,
        authCipher: KeyAuthCipher?,
    ): ByteArray {
        require(auth == KeyAuthMode.NONE) { "legacy key cipher cannot bind auth" }
        return cipher.wrap(plain)
    }

    override fun unwrap(
        keyUuid: String,
        blob: ByteArray,
        authCipher: KeyAuthCipher?,
    ): ByteArray = cipher.unwrap(blob)

    override fun rewrap(
        keyUuid: String,
        blob: ByteArray,
        toAuth: KeyAuthMode,
        authCipher: KeyAuthCipher?,
    ): ByteArray = throw UnsupportedOperationException("legacy key cipher cannot rewrap")

    override fun newAuthCipher(
        keyUuid: String,
        encrypt: Boolean,
        existingBlob: ByteArray?,
    ): Cipher = throw UnsupportedOperationException("legacy key cipher has no auth key")

    override fun deleteAlias(keyUuid: String, auth: KeyAuthMode) = Unit

    override fun deleteKey(keyUuid: String) = Unit
}
