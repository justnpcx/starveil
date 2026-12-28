package com.justnpcx.starveil.feature.ssh.crypto

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Minimal Keystore AES-256-GCM boundary used by [EnvelopeKeyMaterialCipher].
 * Production uses [AndroidKeystoreAesGcm]; tests substitute an in-memory JCA
 * implementation so envelope/rewrap logic is exercised without AndroidKeyStore.
 */
interface KeystoreAesGcm {
    /** Wrap [plain] with the non-auth key at [alias]; output is `iv(12) || ct+tag`. */
    fun wrap(alias: String, plain: ByteArray): ByteArray

    /** Unwrap an `iv(12) || ct+tag` blob with the existing key at [alias]. */
    fun unwrap(alias: String, blob: ByteArray): ByteArray

    /**
     * Initialize a Cipher with the key at [alias]. Encrypt mode creates the
     * key (with per-use auth when [requireAuth]) if missing; decrypt mode uses
     * the existing key and the supplied [iv].
     */
    fun newCipher(alias: String, encrypt: Boolean, requireAuth: Boolean, iv: ByteArray?): Cipher

    fun delete(alias: String)
}

/**
 * Per-key DEK envelope:
 *
 * `magic("STVDEK01", 8) | flags(1) | wrappedDekLen(2 BE) | wrappedDek | payloadIv(12) | payloadCt+tag`
 *
 * - `flags & 1`: wrappedDek is protected by an auth-required Keystore key.
 * - `wrappedDek`: `iv(12) || ct+tag` of the random 32-byte DEK under a
 *   per-key Keystore AES-256-GCM key.
 * - `payloadCt`: the stored private-key material encrypted with the DEK.
 *
 * Rewrap keeps the payload bytes unchanged and only replaces `wrappedDek` +
 * flags, so toggling "verify every connection" never re-encrypts the key.
 */
class EnvelopeKeyMaterialCipher(
    private val keystore: KeystoreAesGcm,
    private val random: SecureRandom = SecureRandom(),
) : KeyMaterialCipher {

    override val supportsEnvelope: Boolean = true

    override fun isEnvelope(blob: ByteArray): Boolean = parseOrNull(blob) != null

    override fun isAuthBound(blob: ByteArray): Boolean = parseOrNull(blob)?.authBound == true

    override fun wrap(
        keyUuid: String,
        plain: ByteArray,
        auth: KeyAuthMode,
        authCipher: KeyAuthCipher?,
    ): ByteArray {
        val dek = ByteArray(DEK_BYTES).also { random.nextBytes(it) }
        try {
            val payloadCipher = Cipher.getInstance(PAYLOAD_TRANSFORMATION)
            payloadCipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(dek, "AES"))
            val payloadIv = payloadCipher.iv
            val payloadCt = payloadCipher.doFinal(plain)
            return when (auth) {
                KeyAuthMode.NONE -> buildBlob(
                    flags = 0,
                    wrappedDek = keystore.wrap(normalAlias(keyUuid), dek),
                    payloadIv = payloadIv,
                    payloadCt = payloadCt,
                )
                KeyAuthMode.BIOMETRIC -> {
                    val handle = authCipher ?: throw KeyMaterialAuthRequiredException()
                    val iv = handle.iv ?: throw IllegalArgumentException(
                        "auth encrypt cipher has no IV",
                    )
                    require(iv.size == IV_LEN) { "auth encrypt IV must be $IV_LEN bytes" }
                    buildBlob(
                        flags = FLAG_AUTH,
                        wrappedDek = iv + handle.doFinal(dek),
                        payloadIv = payloadIv,
                        payloadCt = payloadCt,
                    )
                }
            }
        } finally {
            dek.fill(0)
        }
    }

    override fun unwrap(
        keyUuid: String,
        blob: ByteArray,
        authCipher: KeyAuthCipher?,
    ): ByteArray {
        val parsed = parse(blob)
        val dek = if (parsed.authBound) {
            val handle = authCipher ?: throw KeyMaterialAuthRequiredException()
            handle.doFinal(splitWrappedDek(parsed.wrappedDek))
        } else {
            keystore.unwrap(normalAlias(keyUuid), parsed.wrappedDek)
        }
        require(dek.size == DEK_BYTES) { "unexpected DEK length" }
        try {
            val cipher = Cipher.getInstance(PAYLOAD_TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(dek, "AES"),
                GCMParameterSpec(TAG_BITS, parsed.payloadIv),
            )
            return cipher.doFinal(parsed.payloadCt)
        } finally {
            dek.fill(0)
        }
    }

    override fun rewrap(
        keyUuid: String,
        blob: ByteArray,
        toAuth: KeyAuthMode,
        authCipher: KeyAuthCipher?,
    ): ByteArray {
        val parsed = parse(blob)
        val targetAuth = toAuth == KeyAuthMode.BIOMETRIC
        if (parsed.authBound == targetAuth) return blob.copyOf()
        val dek = if (parsed.authBound) {
            val handle = authCipher ?: throw KeyMaterialAuthRequiredException()
            handle.doFinal(splitWrappedDek(parsed.wrappedDek))
        } else {
            keystore.unwrap(normalAlias(keyUuid), parsed.wrappedDek)
        }
        require(dek.size == DEK_BYTES) { "unexpected DEK length" }
        try {
            val wrapped = if (targetAuth) {
                val handle = authCipher ?: throw KeyMaterialAuthRequiredException()
                val iv = handle.iv ?: throw IllegalArgumentException(
                    "auth encrypt cipher has no IV",
                )
                require(iv.size == IV_LEN) { "auth encrypt IV must be $IV_LEN bytes" }
                iv + handle.doFinal(dek)
            } else {
                keystore.wrap(normalAlias(keyUuid), dek)
            }
            return buildBlob(
                flags = if (targetAuth) FLAG_AUTH else 0,
                wrappedDek = wrapped,
                payloadIv = parsed.payloadIv,
                payloadCt = parsed.payloadCt,
            )
        } finally {
            dek.fill(0)
        }
    }

    override fun newAuthCipher(
        keyUuid: String,
        encrypt: Boolean,
        existingBlob: ByteArray?,
    ): Cipher {
        val alias = authAlias(keyUuid)
        return if (encrypt) {
            keystore.newCipher(alias, encrypt = true, requireAuth = true, iv = null)
        } else {
            val blob = existingBlob ?: throw IllegalArgumentException(
                "existing blob is required for auth decrypt",
            )
            val parsed = parse(blob)
            require(parsed.authBound) { "blob is not auth-bound" }
            val iv = parsed.wrappedDek.copyOfRange(0, IV_LEN)
            keystore.newCipher(alias, encrypt = false, requireAuth = true, iv = iv)
        }
    }

    override fun deleteAlias(keyUuid: String, auth: KeyAuthMode) {
        keystore.delete(if (auth == KeyAuthMode.BIOMETRIC) authAlias(keyUuid) else normalAlias(keyUuid))
    }

    override fun deleteKey(keyUuid: String) {
        keystore.delete(normalAlias(keyUuid))
        keystore.delete(authAlias(keyUuid))
    }

    private data class ParsedEnvelope(
        val authBound: Boolean,
        val wrappedDek: ByteArray,
        val payloadIv: ByteArray,
        val payloadCt: ByteArray,
    )

    private fun parseOrNull(blob: ByteArray): ParsedEnvelope? {
        if (blob.size < HEADER_LEN + IV_LEN + TAG_BYTES) return null
        for (i in MAGIC.indices) {
            if (blob[i] != MAGIC[i]) return null
        }
        val flags = blob[MAGIC.size].toInt() and 0xFF
        if (flags and FLAG_AUTH.inv() != 0) return null
        val wrappedLen = ((blob[MAGIC.size + 1].toInt() and 0xFF) shl 8) or
            (blob[MAGIC.size + 2].toInt() and 0xFF)
        if (wrappedLen <= IV_LEN) return null
        val wrappedStart = HEADER_LEN
        val payloadIvStart = wrappedStart + wrappedLen
        val payloadCtStart = payloadIvStart + IV_LEN
        if (payloadCtStart + TAG_BYTES > blob.size) return null
        return ParsedEnvelope(
            authBound = flags and FLAG_AUTH != 0,
            wrappedDek = blob.copyOfRange(wrappedStart, payloadIvStart),
            payloadIv = blob.copyOfRange(payloadIvStart, payloadCtStart),
            payloadCt = blob.copyOfRange(payloadCtStart, blob.size),
        )
    }

    private fun parse(blob: ByteArray): ParsedEnvelope =
        parseOrNull(blob) ?: throw IllegalArgumentException("not a key material envelope")

    private fun splitWrappedDek(wrappedDek: ByteArray): ByteArray =
        wrappedDek.copyOfRange(IV_LEN, wrappedDek.size)

    private fun buildBlob(
        flags: Int,
        wrappedDek: ByteArray,
        payloadIv: ByteArray,
        payloadCt: ByteArray,
    ): ByteArray {
        require(wrappedDek.size <= 0xFFFF) { "wrapped DEK is too large" }
        require(payloadIv.size == IV_LEN) { "payload IV must be $IV_LEN bytes" }
        val out = ByteArray(HEADER_LEN + wrappedDek.size + payloadIv.size + payloadCt.size)
        MAGIC.copyInto(out, 0)
        out[MAGIC.size] = flags.toByte()
        out[MAGIC.size + 1] = ((wrappedDek.size ushr 8) and 0xFF).toByte()
        out[MAGIC.size + 2] = (wrappedDek.size and 0xFF).toByte()
        wrappedDek.copyInto(out, HEADER_LEN)
        payloadIv.copyInto(out, HEADER_LEN + wrappedDek.size)
        payloadCt.copyInto(out, HEADER_LEN + wrappedDek.size + payloadIv.size)
        return out
    }

    private fun normalAlias(keyUuid: String): String = "$NORMAL_ALIAS_PREFIX$keyUuid"

    private fun authAlias(keyUuid: String): String = "$AUTH_ALIAS_PREFIX$keyUuid"

    private companion object {
        val MAGIC = "STVDEK01".toByteArray(Charsets.US_ASCII)
        const val FLAG_AUTH = 1
        const val HEADER_LEN = 8 + 1 + 2
        const val DEK_BYTES = 32
        const val IV_LEN = 12
        const val TAG_BITS = 128
        const val TAG_BYTES = 16
        const val PAYLOAD_TRANSFORMATION = "AES/GCM/NoPadding"
        const val NORMAL_ALIAS_PREFIX = "starveil.ssh.dek."
        const val AUTH_ALIAS_PREFIX = "starveil.ssh.dek.auth."
    }
}
