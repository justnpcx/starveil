package com.justnpcx.starveil.feature.ssh.sync

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.bouncycastle.crypto.InvalidCipherTextException
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.modes.ChaCha20Poly1305
import org.bouncycastle.crypto.params.AEADParameters
import org.bouncycastle.crypto.params.Argon2Parameters
import org.bouncycastle.crypto.params.KeyParameter

/**
 * SVS1 encrypted backup envelope (task book F segment).
 *
 * Layout (all integers big-endian, fixed order, header_len == 223):
 *
 * magic "SVS1" 4 | format_ver u16 | header_len u32 |
 * kdf_id u8 | argon_m_kib u32 | argon_t u8 | argon_p u8 | kdf_salt 16 |
 * wrap_alg u8 | pass_wrap_nonce 12 | pass_wrapped_vmk 48 |
 * recovery_salt 16 | recovery_wrap_nonce 12 | recovery_wrapped_vmk 48 |
 * rev u64 | device_id 16 | created_at u64 |
 * payload_alg u8 | payload_nonce 12 | payload_len u64
 *
 * The header is plaintext but AEAD-authenticated: the payload AD is every
 * header byte; the pass slot AD binds format/kdf params/salt; the recovery
 * slot AD binds format/wrap alg/recovery salt only.
 */
object SshEnvelope {
    const val MAGIC = "SVS1"
    const val FORMAT_VERSION = 1
    const val HEADER_LEN = 223
    const val KDF_ID_ARGON2ID = 1
    const val WRAP_ALG_CHACHA20_POLY1305 = 1
    const val PAYLOAD_ALG_CHACHA20_POLY1305 = 1
    const val SALT_LEN = 16
    const val NONCE_LEN = 12
    const val TAG_LEN = 16
    const val VMK_LEN = 32
    const val WRAPPED_LEN = VMK_LEN + TAG_LEN
    const val SLOT_LEN = NONCE_LEN + WRAPPED_LEN
    const val DEVICE_ID_LEN = 16
    const val RECOVERY_KEY_LEN = 32

    const val MIN_PAYLOAD_LEN = 1 + TAG_LEN // 1-byte plaintext minimum + tag
    const val MAX_PAYLOAD_PLAIN_LEN = 16 * 1024 * 1024
    const val MAX_PAYLOAD_LEN = MAX_PAYLOAD_PLAIN_LEN + TAG_LEN

    const val ARGON_MIN_M_KIB = 8 * 1024 // 8 MiB
    const val ARGON_MAX_M_KIB = 256 * 1024 // 256 MiB
    const val ARGON_MIN_T = 1
    const val ARGON_MAX_T = 10
    const val ARGON_MIN_P = 1
    const val ARGON_MAX_P = 4

    const val PASS_WRAP_INFO = "SVS1-pass-wrap"
    const val RECOVERY_WRAP_INFO = "SVS1-recovery-wrap"
    const val RECOVERY_HKDF_INFO = "starveil-recovery-wrap"

    data class KdfParams(
        val kdfId: Int = KDF_ID_ARGON2ID,
        val mKiB: Int = 64 * 1024,
        val t: Int = 3,
        val p: Int = 1,
    ) {
        fun validateForImport() {
            if (kdfId != KDF_ID_ARGON2ID) {
                if (kdfId > KDF_ID_ARGON2ID) throw SshEnvelopeException(EnvelopeError.UPGRADE_REQUIRED)
                throw SshEnvelopeException(EnvelopeError.INVALID_FORMAT)
            }
            if (mKiB !in ARGON_MIN_M_KIB..ARGON_MAX_M_KIB ||
                t !in ARGON_MIN_T..ARGON_MAX_T ||
                p !in ARGON_MIN_P..ARGON_MAX_P
            ) {
                throw SshEnvelopeException(EnvelopeError.BAD_PARAMS)
            }
        }

        fun toJson(): String =
            "{\"kdf_id\":$kdfId,\"argon_m_kib\":$mKiB,\"argon_t\":$t,\"argon_p\":$p}"

        companion object {
            /** Default retained from S0 gate 5: m=64 MiB, t=3, p=1. */
            val DEFAULT = KdfParams()

            fun parseJson(text: String?): KdfParams {
                if (text == null) return DEFAULT
                return try {
                    val obj = com.justnpcx.starveil.core.model.json.Json.parseObject(text)
                    KdfParams(
                        kdfId = (obj["kdf_id"] as? Number)?.toInt() ?: KDF_ID_ARGON2ID,
                        mKiB = (obj["argon_m_kib"] as? Number)?.toInt()
                            ?: throw IllegalArgumentException("missing argon_m_kib"),
                        t = (obj["argon_t"] as? Number)?.toInt()
                            ?: throw IllegalArgumentException("missing argon_t"),
                        p = (obj["argon_p"] as? Number)?.toInt()
                            ?: throw IllegalArgumentException("missing argon_p"),
                    )
                } catch (e: Exception) {
                    throw SshEnvelopeException(EnvelopeError.INVALID_FORMAT)
                }
            }
        }
    }

    enum class EnvelopeError(val wire: String) {
        UPGRADE_REQUIRED("upgrade_required"),
        INVALID_FORMAT("invalid_format"),
        BAD_PARAMS("bad_params"),
        LENGTH_MISMATCH("length_mismatch"),
        WRONG_PASSPHRASE("wrong_passphrase"),
        RECOVERY_KEY_INVALID("recovery_key_invalid"),
        TAMPERED("tampered"),
        HEADER_PAYLOAD_MISMATCH("header_payload_mismatch"),
    }

    class SshEnvelopeException(
        val error: EnvelopeError,
        message: String = error.wire,
    ) : Exception(message)

    /** AEAD implementation boundary so BC and JCE candidates can interop. */
    interface AeadCipher {
        fun seal(key: ByteArray, nonce: ByteArray, plaintext: ByteArray, ad: ByteArray): ByteArray

        /** Returns null when authentication fails. */
        fun open(key: ByteArray, nonce: ByteArray, ciphertext: ByteArray, ad: ByteArray): ByteArray?
    }

    object BcChaCha20Poly1305 : AeadCipher {
        override fun seal(
            key: ByteArray,
            nonce: ByteArray,
            plaintext: ByteArray,
            ad: ByteArray,
        ): ByteArray {
            val cipher = ChaCha20Poly1305()
            cipher.init(true, AEADParameters(KeyParameter(key), 128, nonce, ad))
            val out = ByteArray(cipher.getOutputSize(plaintext.size))
            var len = cipher.processBytes(plaintext, 0, plaintext.size, out, 0)
            len += cipher.doFinal(out, len)
            return out.copyOf(len)
        }

        override fun open(
            key: ByteArray,
            nonce: ByteArray,
            ciphertext: ByteArray,
            ad: ByteArray,
        ): ByteArray? {
            if (ciphertext.size < TAG_LEN) return null
            return try {
                val cipher = ChaCha20Poly1305()
                cipher.init(false, AEADParameters(KeyParameter(key), 128, nonce, ad))
                val out = ByteArray(cipher.getOutputSize(ciphertext.size))
                var len = cipher.processBytes(ciphertext, 0, ciphertext.size, out, 0)
                len += cipher.doFinal(out, len)
                out.copyOf(len)
            } catch (e: InvalidCipherTextException) {
                null
            } catch (e: RuntimeException) {
                null
            }
        }
    }

    /** Platform JCE ChaCha20-Poly1305 (Conscrypt on Android, SunJCE on JVM). */
    object JceChaCha20Poly1305 : AeadCipher {
        override fun seal(
            key: ByteArray,
            nonce: ByteArray,
            plaintext: ByteArray,
            ad: ByteArray,
        ): ByteArray {
            val cipher = Cipher.getInstance("ChaCha20-Poly1305")
            cipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(key, "ChaCha20"),
                IvParameterSpec(nonce),
            )
            cipher.updateAAD(ad)
            return cipher.doFinal(plaintext)
        }

        override fun open(
            key: ByteArray,
            nonce: ByteArray,
            ciphertext: ByteArray,
            ad: ByteArray,
        ): ByteArray? {
            if (ciphertext.size < TAG_LEN) return null
            return try {
                val cipher = Cipher.getInstance("ChaCha20-Poly1305")
                cipher.init(
                    Cipher.DECRYPT_MODE,
                    SecretKeySpec(key, "ChaCha20"),
                    IvParameterSpec(nonce),
                )
                cipher.updateAAD(ad)
                cipher.doFinal(ciphertext)
            } catch (e: Exception) {
                null
            }
        }
    }

    data class Header(
        val formatVer: Int,
        val kdfId: Int,
        val argonMKib: Int,
        val argonT: Int,
        val argonP: Int,
        val kdfSalt: ByteArray,
        val wrapAlg: Int,
        val passWrapNonce: ByteArray,
        val passWrappedVmk: ByteArray,
        val recoverySalt: ByteArray,
        val recoveryWrapNonce: ByteArray,
        val recoveryWrappedVmk: ByteArray,
        val rev: Long,
        val deviceId: UUID,
        val createdAt: Long,
        val payloadAlg: Int,
        val payloadNonce: ByteArray,
        val payloadLen: Long,
    ) {
        val kdfParams: KdfParams get() = KdfParams(kdfId, argonMKib, argonT, argonP)

        /** Local slot storage shape: nonce(12) || wrapped(48). */
        val passSlotBlob: ByteArray get() = passWrapNonce + passWrappedVmk
        val recoverySlotBlob: ByteArray get() = recoveryWrapNonce + recoveryWrappedVmk

        override fun equals(other: Any?): Boolean = this === other
        override fun hashCode(): Int = System.identityHashCode(this)
    }

    data class ParsedEnvelope(
        val header: Header,
        val headerBytes: ByteArray,
        val payloadCiphertext: ByteArray,
    )

    // ---------------------------------------------------------------- AD / KDF

    fun passWrapAd(
        formatVer: Int,
        kdfId: Int,
        mKiB: Int,
        t: Int,
        p: Int,
        kdfSalt: ByteArray,
        wrapAlg: Int,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(PASS_WRAP_INFO.toByteArray(Charsets.US_ASCII))
        out.write(u16(formatVer))
        out.write(kdfId and 0xFF)
        out.write(u32(mKiB))
        out.write(t and 0xFF)
        out.write(p and 0xFF)
        out.write(kdfSalt)
        out.write(wrapAlg and 0xFF)
        return out.toByteArray()
    }

    fun recoveryWrapAd(formatVer: Int, wrapAlg: Int, recoverySalt: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(RECOVERY_WRAP_INFO.toByteArray(Charsets.US_ASCII))
        out.write(u16(formatVer))
        out.write(wrapAlg and 0xFF)
        out.write(recoverySalt)
        return out.toByteArray()
    }

    fun deriveArgon2id(passphrase: String, salt: ByteArray, params: KdfParams): ByteArray {
        require(salt.size == SALT_LEN) { "salt must be $SALT_LEN bytes" }
        params.validateForImport()
        val generator = Argon2BytesGenerator()
        val parameters = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withSalt(salt)
            .withIterations(params.t)
            .withMemoryAsKB(params.mKiB)
            .withParallelism(params.p)
            .build()
        generator.init(parameters)
        val out = ByteArray(VMK_LEN)
        generator.generateBytes(passphrase.toByteArray(Charsets.UTF_8), out)
        return out
    }

    fun deriveRecoveryKek(recoveryKey: ByteArray, recoverySalt: ByteArray): ByteArray {
        require(recoveryKey.size == RECOVERY_KEY_LEN) { "recovery key must be $RECOVERY_KEY_LEN bytes" }
        require(recoverySalt.size == SALT_LEN) { "recovery salt must be $SALT_LEN bytes" }
        return hkdfSha256(
            ikm = recoveryKey,
            salt = recoverySalt,
            info = RECOVERY_HKDF_INFO.toByteArray(Charsets.US_ASCII),
            length = 32,
        )
    }

    fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        val actualSalt = if (salt.isEmpty()) ByteArray(32) else salt
        mac.init(SecretKeySpec(actualSalt, "HmacSHA256"))
        val prk = mac.doFinal(ikm)
        val out = ByteArray(length)
        var offset = 0
        var counter = 1
        var previous = ByteArray(0)
        while (offset < length) {
            mac.init(SecretKeySpec(prk, "HmacSHA256"))
            mac.update(previous)
            mac.update(info)
            mac.update(counter.toByte())
            previous = mac.doFinal()
            val take = minOf(previous.size, length - offset)
            System.arraycopy(previous, 0, out, offset, take)
            offset += take
            counter++
        }
        return out
    }

    // ----------------------------------------------------------------- slots

    fun sealPassSlot(
        vmk: ByteArray,
        passphrase: String,
        salt: ByteArray,
        nonce: ByteArray,
        params: KdfParams,
        formatVer: Int = FORMAT_VERSION,
        wrapAlg: Int = WRAP_ALG_CHACHA20_POLY1305,
        aead: AeadCipher = BcChaCha20Poly1305,
    ): ByteArray {
        require(vmk.size == VMK_LEN) { "VMK must be $VMK_LEN bytes" }
        require(salt.size == SALT_LEN) { "salt must be $SALT_LEN bytes" }
        require(nonce.size == NONCE_LEN) { "nonce must be $NONCE_LEN bytes" }
        val kek = deriveArgon2id(passphrase, salt, params)
        try {
            val ad = passWrapAd(formatVer, params.kdfId, params.mKiB, params.t, params.p, salt, wrapAlg)
            val wrapped = aead.seal(kek, nonce, vmk, ad)
            check(wrapped.size == WRAPPED_LEN) { "unexpected wrapped VMK size" }
            return wrapped
        } finally {
            kek.fill(0)
        }
    }

    fun openPassSlot(
        wrapped: ByteArray,
        passphrase: String,
        salt: ByteArray,
        nonce: ByteArray,
        params: KdfParams,
        formatVer: Int = FORMAT_VERSION,
        wrapAlg: Int = WRAP_ALG_CHACHA20_POLY1305,
        aead: AeadCipher = BcChaCha20Poly1305,
    ): ByteArray? {
        if (wrapped.size != WRAPPED_LEN || salt.size != SALT_LEN || nonce.size != NONCE_LEN) {
            throw SshEnvelopeException(EnvelopeError.INVALID_FORMAT)
        }
        params.validateForImport()
        val kek = deriveArgon2id(passphrase, salt, params)
        try {
            val ad = passWrapAd(formatVer, params.kdfId, params.mKiB, params.t, params.p, salt, wrapAlg)
            val vmk = aead.open(kek, nonce, wrapped, ad) ?: return null
            return if (vmk.size == VMK_LEN) vmk else null
        } finally {
            kek.fill(0)
        }
    }

    fun sealRecoverySlot(
        vmk: ByteArray,
        recoveryKey: ByteArray,
        recoverySalt: ByteArray,
        nonce: ByteArray,
        formatVer: Int = FORMAT_VERSION,
        wrapAlg: Int = WRAP_ALG_CHACHA20_POLY1305,
        aead: AeadCipher = BcChaCha20Poly1305,
    ): ByteArray {
        require(vmk.size == VMK_LEN) { "VMK must be $VMK_LEN bytes" }
        require(recoverySalt.size == SALT_LEN) { "recovery salt must be $SALT_LEN bytes" }
        require(nonce.size == NONCE_LEN) { "nonce must be $NONCE_LEN bytes" }
        val kek = deriveRecoveryKek(recoveryKey, recoverySalt)
        try {
            val ad = recoveryWrapAd(formatVer, wrapAlg, recoverySalt)
            val wrapped = aead.seal(kek, nonce, vmk, ad)
            check(wrapped.size == WRAPPED_LEN) { "unexpected wrapped VMK size" }
            return wrapped
        } finally {
            kek.fill(0)
        }
    }

    fun openRecoverySlot(
        wrapped: ByteArray,
        recoveryKey: ByteArray,
        recoverySalt: ByteArray,
        nonce: ByteArray,
        formatVer: Int = FORMAT_VERSION,
        wrapAlg: Int = WRAP_ALG_CHACHA20_POLY1305,
        aead: AeadCipher = BcChaCha20Poly1305,
    ): ByteArray? {
        if (wrapped.size != WRAPPED_LEN || recoverySalt.size != SALT_LEN || nonce.size != NONCE_LEN) {
            throw SshEnvelopeException(EnvelopeError.INVALID_FORMAT)
        }
        val kek = deriveRecoveryKek(recoveryKey, recoverySalt)
        try {
            val ad = recoveryWrapAd(formatVer, wrapAlg, recoverySalt)
            val vmk = aead.open(kek, nonce, wrapped, ad) ?: return null
            return if (vmk.size == VMK_LEN) vmk else null
        } finally {
            kek.fill(0)
        }
    }

    // ---------------------------------------------------------------- header

    fun encodeHeader(header: Header): ByteArray {
        val buf = ByteBuffer.allocate(HEADER_LEN).order(ByteOrder.BIG_ENDIAN)
        buf.put(MAGIC.toByteArray(Charsets.US_ASCII))
        buf.putShort(header.formatVer.toShort())
        buf.putInt(HEADER_LEN)
        buf.put(header.kdfId.toByte())
        buf.putInt(header.argonMKib)
        buf.put(header.argonT.toByte())
        buf.put(header.argonP.toByte())
        buf.put(header.kdfSalt)
        buf.put(header.wrapAlg.toByte())
        buf.put(header.passWrapNonce)
        buf.put(header.passWrappedVmk)
        buf.put(header.recoverySalt)
        buf.put(header.recoveryWrapNonce)
        buf.put(header.recoveryWrappedVmk)
        buf.putLong(header.rev)
        buf.putLong(header.deviceId.mostSignificantBits)
        buf.putLong(header.deviceId.leastSignificantBits)
        buf.putLong(header.createdAt)
        buf.put(header.payloadAlg.toByte())
        buf.put(header.payloadNonce)
        buf.putLong(header.payloadLen)
        check(buf.position() == HEADER_LEN)
        return buf.array()
    }

    fun parse(bytes: ByteArray): ParsedEnvelope {
        if (bytes.size < HEADER_LEN) {
            throw SshEnvelopeException(EnvelopeError.INVALID_FORMAT)
        }
        val buf = ByteBuffer.wrap(bytes, 0, HEADER_LEN).order(ByteOrder.BIG_ENDIAN)
        val magic = ByteArray(4).also { buf.get(it) }
        if (String(magic, Charsets.US_ASCII) != MAGIC) {
            throw SshEnvelopeException(EnvelopeError.INVALID_FORMAT)
        }
        val formatVer = buf.short.toInt() and 0xFFFF
        if (formatVer != FORMAT_VERSION) {
            if (formatVer > FORMAT_VERSION) throw SshEnvelopeException(EnvelopeError.UPGRADE_REQUIRED)
            throw SshEnvelopeException(EnvelopeError.INVALID_FORMAT)
        }
        val headerLen = buf.int
        if (headerLen != HEADER_LEN) throw SshEnvelopeException(EnvelopeError.INVALID_FORMAT)
        val kdfId = buf.get().toInt() and 0xFF
        if (kdfId != KDF_ID_ARGON2ID) {
            if (kdfId > KDF_ID_ARGON2ID) throw SshEnvelopeException(EnvelopeError.UPGRADE_REQUIRED)
            throw SshEnvelopeException(EnvelopeError.INVALID_FORMAT)
        }
        val mKiB = buf.int
        val t = buf.get().toInt() and 0xFF
        val p = buf.get().toInt() and 0xFF
        val kdfSalt = ByteArray(SALT_LEN).also { buf.get(it) }
        val wrapAlg = buf.get().toInt() and 0xFF
        if (wrapAlg != WRAP_ALG_CHACHA20_POLY1305) {
            if (wrapAlg > WRAP_ALG_CHACHA20_POLY1305) throw SshEnvelopeException(EnvelopeError.UPGRADE_REQUIRED)
            throw SshEnvelopeException(EnvelopeError.INVALID_FORMAT)
        }
        val passNonce = ByteArray(NONCE_LEN).also { buf.get(it) }
        val passWrapped = ByteArray(WRAPPED_LEN).also { buf.get(it) }
        val recoverySalt = ByteArray(SALT_LEN).also { buf.get(it) }
        val recoveryNonce = ByteArray(NONCE_LEN).also { buf.get(it) }
        val recoveryWrapped = ByteArray(WRAPPED_LEN).also { buf.get(it) }
        val rev = buf.long
        val devMsb = buf.long
        val devLsb = buf.long
        val createdAt = buf.long
        val payloadAlg = buf.get().toInt() and 0xFF
        if (payloadAlg != PAYLOAD_ALG_CHACHA20_POLY1305) {
            if (payloadAlg > PAYLOAD_ALG_CHACHA20_POLY1305) {
                throw SshEnvelopeException(EnvelopeError.UPGRADE_REQUIRED)
            }
            throw SshEnvelopeException(EnvelopeError.INVALID_FORMAT)
        }
        val payloadNonce = ByteArray(NONCE_LEN).also { buf.get(it) }
        val payloadLen = buf.long

        // Clamp BEFORE any KDF derivation: a malicious header must never make
        // us allocate hundreds of MiB in Argon2.
        KdfParams(kdfId, mKiB, t, p).validateForImport()
        if (payloadLen < MIN_PAYLOAD_LEN || payloadLen > MAX_PAYLOAD_LEN) {
            throw SshEnvelopeException(EnvelopeError.BAD_PARAMS)
        }
        if (bytes.size.toLong() != HEADER_LEN.toLong() + payloadLen) {
            throw SshEnvelopeException(EnvelopeError.LENGTH_MISMATCH)
        }
        if (rev < 0) throw SshEnvelopeException(EnvelopeError.INVALID_FORMAT)

        val header = Header(
            formatVer = formatVer,
            kdfId = kdfId,
            argonMKib = mKiB,
            argonT = t,
            argonP = p,
            kdfSalt = kdfSalt,
            wrapAlg = wrapAlg,
            passWrapNonce = passNonce,
            passWrappedVmk = passWrapped,
            recoverySalt = recoverySalt,
            recoveryWrapNonce = recoveryNonce,
            recoveryWrappedVmk = recoveryWrapped,
            rev = rev,
            deviceId = UUID(devMsb, devLsb),
            createdAt = createdAt,
            payloadAlg = payloadAlg,
            payloadNonce = payloadNonce,
            payloadLen = payloadLen,
        )
        return ParsedEnvelope(
            header = header,
            headerBytes = bytes.copyOfRange(0, HEADER_LEN),
            payloadCiphertext = bytes.copyOfRange(HEADER_LEN, bytes.size),
        )
    }

    // ------------------------------------------------------------- seal / open

    /**
     * Builds an envelope reusing the local slot blobs, salts and KDF params
     * exactly as stored (no re-derivation or re-wrapping on each export).
     */
    fun seal(
        rev: Long,
        deviceId: UUID,
        createdAt: Long,
        payloadPlaintext: ByteArray,
        vmk: ByteArray,
        passSlotBlob: ByteArray,
        recoverySlotBlob: ByteArray,
        kdfSalt: ByteArray,
        recoverySalt: ByteArray,
        kdfParams: KdfParams,
        payloadNonce: ByteArray = randomBytes(NONCE_LEN),
        aead: AeadCipher = BcChaCha20Poly1305,
    ): ByteArray {
        require(vmk.size == VMK_LEN) { "VMK must be $VMK_LEN bytes" }
        require(passSlotBlob.size == SLOT_LEN) { "pass slot blob must be $SLOT_LEN bytes" }
        require(recoverySlotBlob.size == SLOT_LEN) { "recovery slot blob must be $SLOT_LEN bytes" }
        require(kdfSalt.size == SALT_LEN) { "kdf salt must be $SALT_LEN bytes" }
        require(recoverySalt.size == SALT_LEN) { "recovery salt must be $SALT_LEN bytes" }
        require(payloadNonce.size == NONCE_LEN) { "payload nonce must be $NONCE_LEN bytes" }
        require(payloadPlaintext.size <= MAX_PAYLOAD_PLAIN_LEN) { "payload too large" }
        // The ciphertext length is plaintext + tag, known before sealing, so
        // the header (and thus the payload AD) can be built in one pass.
        val header = Header(
            formatVer = FORMAT_VERSION,
            kdfId = kdfParams.kdfId,
            argonMKib = kdfParams.mKiB,
            argonT = kdfParams.t,
            argonP = kdfParams.p,
            kdfSalt = kdfSalt,
            wrapAlg = WRAP_ALG_CHACHA20_POLY1305,
            passWrapNonce = passSlotBlob.copyOfRange(0, NONCE_LEN),
            passWrappedVmk = passSlotBlob.copyOfRange(NONCE_LEN, SLOT_LEN),
            recoverySalt = recoverySalt,
            recoveryWrapNonce = recoverySlotBlob.copyOfRange(0, NONCE_LEN),
            recoveryWrappedVmk = recoverySlotBlob.copyOfRange(NONCE_LEN, SLOT_LEN),
            rev = rev,
            deviceId = deviceId,
            createdAt = createdAt,
            payloadAlg = PAYLOAD_ALG_CHACHA20_POLY1305,
            payloadNonce = payloadNonce,
            payloadLen = payloadPlaintext.size.toLong() + TAG_LEN,
        )
        val headerBytes = encodeHeader(header)
        val ciphertext = aead.seal(vmk, payloadNonce, payloadPlaintext, headerBytes)
        check(ciphertext.size == payloadPlaintext.size + TAG_LEN)
        return headerBytes + ciphertext
    }

    fun openPayload(
        parsed: ParsedEnvelope,
        vmk: ByteArray,
        aead: AeadCipher = BcChaCha20Poly1305,
    ): ByteArray {
        if (vmk.size != VMK_LEN) throw SshEnvelopeException(EnvelopeError.TAMPERED)
        val plain = aead.open(vmk, parsed.header.payloadNonce, parsed.payloadCiphertext, parsed.headerBytes)
            ?: throw SshEnvelopeException(EnvelopeError.TAMPERED)
        if (plain.size > MAX_PAYLOAD_PLAIN_LEN) throw SshEnvelopeException(EnvelopeError.BAD_PARAMS)
        return plain
    }

    fun randomBytes(size: Int, random: SecureRandom = SecureRandom()): ByteArray =
        ByteArray(size).also { random.nextBytes(it) }

    private fun u16(v: Int): ByteArray =
        byteArrayOf((v ushr 8).toByte(), v.toByte())

    private fun u32(v: Int): ByteArray =
        byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte())

    // ---------------------------------------------------------- recovery key

    /**
     * 256-bit recovery key as Crockford base32: 52 key characters + 2 checksum
     * characters (first 10 bits of SHA-256(key)), grouped 4 with '-'.
     */
    object RecoveryKeyCodec {
        private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
        private const val KEY_CHARS = 52
        private const val CHECK_CHARS = 2
        private const val TOTAL_CHARS = KEY_CHARS + CHECK_CHARS

        fun encode(key: ByteArray): String {
            require(key.size == RECOVERY_KEY_LEN) { "recovery key must be $RECOVERY_KEY_LEN bytes" }
            val body = encodeBits(key)
            val check = checksum(key)
            return (body + check).chunked(4).joinToString("-")
        }

        /** Accepts dashes/spaces/case aliases; returns null when invalid. */
        fun decode(text: String): ByteArray? {
            val cleaned = buildString {
                for (c in text) {
                    if (c == '-' || c.isWhitespace()) continue
                    val u = c.uppercaseChar()
                    append(
                        when (u) {
                            'O' -> '0'
                            'I', 'L' -> '1'
                            else -> u
                        },
                    )
                }
            }
            if (cleaned.length != TOTAL_CHARS) return null
            val body = cleaned.substring(0, KEY_CHARS)
            val check = cleaned.substring(KEY_CHARS)
            val key = decodeBits(body) ?: return null
            if (checksum(key) != check) return null
            return key
        }

        private fun checksum(key: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(key)
            val bits = ((digest[0].toInt() and 0xFF) shl 2) or ((digest[1].toInt() and 0xFF) ushr 6)
            return "" + ALPHABET[(bits ushr 5) and 31] + ALPHABET[bits and 31]
        }

        private fun encodeBits(key: ByteArray): String {
            val sb = StringBuilder(KEY_CHARS)
            var buffer = 0
            var bits = 0
            for (b in key) {
                buffer = (buffer shl 8) or (b.toInt() and 0xFF)
                bits += 8
                while (bits >= 5) {
                    bits -= 5
                    sb.append(ALPHABET[(buffer ushr bits) and 31])
                }
            }
            if (bits > 0) {
                sb.append(ALPHABET[(buffer shl (5 - bits)) and 31])
            }
            while (sb.length < KEY_CHARS) sb.append('0')
            return sb.toString()
        }

        private fun decodeBits(text: String): ByteArray? {
            val out = ByteArray(RECOVERY_KEY_LEN)
            var buffer = 0
            var bits = 0
            var index = 0
            for (c in text) {
                val v = ALPHABET.indexOf(c)
                if (v < 0) return null
                buffer = (buffer shl 5) or v
                bits += 5
                while (bits >= 8) {
                    bits -= 8
                    if (index < out.size) {
                        out[index++] = ((buffer ushr bits) and 0xFF).toByte()
                    } else if (((buffer ushr bits) and 0xFF) != 0) {
                        return null
                    }
                }
            }
            if (index != out.size) return null
            // The 4 remaining padding bits must be zero.
            if (bits > 0 && (buffer and ((1 shl bits) - 1)) != 0) return null
            return out
        }
    }
}
