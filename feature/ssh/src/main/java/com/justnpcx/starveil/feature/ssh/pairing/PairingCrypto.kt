package com.justnpcx.starveil.feature.ssh.pairing

import com.justnpcx.starveil.feature.ssh.sync.SshEnvelope
import java.security.MessageDigest
import java.security.SecureRandom
import org.bouncycastle.crypto.agreement.X25519Agreement
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import org.bouncycastle.crypto.params.X25519PublicKeyParameters

/**
 * Manual pairing code: 128 random bits as Crockford base32 (26 characters) plus
 * one checksum character (first 5 bits of SHA-256(code)), grouped 6-6-6-6-3.
 * Decoding ignores dashes/spaces, accepts case and Crockford O/I/L aliases.
 */
object ManualCodeCodec {
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    const val DATA_CHARS = 26
    const val CHECK_CHARS = 1
    const val TOTAL_CHARS = DATA_CHARS + CHECK_CHARS

    fun encode(code: ByteArray): String {
        require(code.size == PairingLimits.MANUAL_CODE_BYTES) {
            "manual code must be ${PairingLimits.MANUAL_CODE_BYTES} bytes"
        }
        val body = encodeBits(code)
        val check = checksumChar(code)
        return (body + check).chunked(6).joinToString("-")
    }

    /** Accepts grouping/case aliases; returns null on invalid length, alphabet, padding or checksum. */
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
        val body = cleaned.substring(0, DATA_CHARS)
        val check = cleaned.substring(DATA_CHARS)
        val code = decodeBits(body) ?: return null
        if (checksumChar(code) != check) return null
        return code
    }

    fun normalize(text: String): String? {
        val code = decode(text) ?: return null
        return encode(code)
    }

    private fun checksumChar(code: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(code)
        return ALPHABET[(digest[0].toInt() and 0xFF) ushr 3].toString()
    }

    private fun encodeBits(code: ByteArray): String {
        val sb = StringBuilder(DATA_CHARS)
        var buffer = 0
        var bits = 0
        for (b in code) {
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
        while (sb.length < DATA_CHARS) sb.append('0')
        return sb.toString()
    }

    private fun decodeBits(text: String): ByteArray? {
        val out = ByteArray(PairingLimits.MANUAL_CODE_BYTES)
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
                val byte = (buffer ushr bits) and 0xFF
                if (index < out.size) {
                    out[index++] = byte.toByte()
                } else if (byte != 0) {
                    return null
                }
            }
        }
        if (index != out.size) return null
        // 26 base32 chars = 130 bits: 2 leftover data bits + 3 zero padding bits.
        if (bits > 0 && (buffer and ((1 shl bits) - 1)) != 0) return null
        return out
    }
}

data class X25519KeyPair(
    val privateKey: ByteArray,
    val publicKey: ByteArray,
)

/**
 * Pairing cryptography: X25519 ephemeral keys, HKDF-SHA256 derivations with
 * the task-book info strings, ChaCha20-Poly1305 AEAD, 6-digit SAS and the
 * sealed box that delivers the VMK.
 */
object PairingCrypto {
    const val OFFER_KEY_INFO = "starveil-pairing-offer"
    const val OBJECT_ID_INFO = "starveil-pairing-object"
    const val RESPONSE_DOMAIN = "response"
    const val SEALED_DOMAIN = "sealed"
    const val RESPONSE_DH_INFO = "starveil-pairing-response"
    const val SEALED_DH_INFO = "starveil-pairing-sealed"
    const val SAS_INFO = "starveil-pairing-sas"
    const val AEAD_NONCE_LEN = 12

    private val aead = SshEnvelope.BcChaCha20Poly1305

    fun generateKeyPair(random: SecureRandom = SecureRandom()): X25519KeyPair {
        val priv = ByteArray(32).also { random.nextBytes(it) }
        val privParams = X25519PrivateKeyParameters(priv, 0)
        val pub = privParams.generatePublicKey().encoded
        return X25519KeyPair(privParams.encoded, pub)
    }

    /** Raw X25519 shared secret; rejects all-zero output. */
    fun agree(privateKey: ByteArray, peerPublicKey: ByteArray): ByteArray {
        if (privateKey.size != 32 || peerPublicKey.size != 32) {
            throw PairingException(PairingError.OFFER_INVALID, "key_length")
        }
        val agreement = X25519Agreement()
        agreement.init(X25519PrivateKeyParameters(privateKey, 0))
        val out = ByteArray(agreement.agreementSize)
        try {
            agreement.calculateAgreement(X25519PublicKeyParameters(peerPublicKey, 0), out, 0)
        } catch (e: Exception) {
            throw PairingException(PairingError.OFFER_INVALID, "dh")
        }
        if (out.all { it == 0.toByte() }) {
            throw PairingException(PairingError.OFFER_INVALID, "dh_zero")
        }
        return out
    }

    // ---------------------------------------------------------- manual code

    /** HKDF-SHA256(ikm=manual code, salt=empty, info="starveil-pairing-offer"). */
    fun manualOfferKey(code: ByteArray): ByteArray =
        SshEnvelope.hkdfSha256(code, ByteArray(0), OFFER_KEY_INFO.toByteArray(Charsets.US_ASCII), 32)

    /** Response key uses the same info string with "response" domain separation as salt. */
    fun manualResponseKey(code: ByteArray): ByteArray =
        SshEnvelope.hkdfSha256(
            code,
            RESPONSE_DOMAIN.toByteArray(Charsets.US_ASCII),
            OFFER_KEY_INFO.toByteArray(Charsets.US_ASCII),
            32,
        )

    /**
     * Pairing object id = hex(HKDF-SHA256(ikm=manual code, salt=domain,
     * info="starveil-pairing-object", len=16)). Offer uses an empty domain,
     * response uses "response", sealed uses "sealed".
     */
    fun manualObjectId(code: ByteArray, domain: String): String {
        val salt = domain.toByteArray(Charsets.US_ASCII)
        val bytes = SshEnvelope.hkdfSha256(
            code,
            salt,
            OBJECT_ID_INFO.toByteArray(Charsets.US_ASCII),
            PairingLimits.OBJECT_ID_LEN,
        )
        return pairingHex(bytes)
    }

    fun manualOfferObjectId(code: ByteArray): String = manualObjectId(code, "")
    fun manualResponseObjectId(code: ByteArray): String = manualObjectId(code, RESPONSE_DOMAIN)
    fun manualSealedObjectId(code: ByteArray): String = manualObjectId(code, SEALED_DOMAIN)

    // ------------------------------------------------------------------ AEAD

    fun sealWithKey(key: ByteArray, plaintext: ByteArray, ad: ByteArray, random: SecureRandom): ByteArray {
        val nonce = ByteArray(AEAD_NONCE_LEN).also { random.nextBytes(it) }
        return nonce + aead.seal(key, nonce, plaintext, ad)
    }

    fun openWithKey(key: ByteArray, blob: ByteArray, ad: ByteArray): ByteArray? {
        if (blob.size <= AEAD_NONCE_LEN) return null
        val nonce = blob.copyOfRange(0, AEAD_NONCE_LEN)
        val ct = blob.copyOfRange(AEAD_NONCE_LEN, blob.size)
        return aead.open(key, nonce, ct, ad)
    }

    fun manualOfferAd(offerObjectId: String): ByteArray =
        "starveil-pairing-offer|$offerObjectId".toByteArray(Charsets.US_ASCII)

    fun manualResponseAd(responseObjectId: String): ByteArray =
        "starveil-pairing-response|$responseObjectId".toByteArray(Charsets.US_ASCII)

    // --------------------------------------------------------------- DH/SAS

    fun responseDhKey(shared: ByteArray, nonce: ByteArray): ByteArray =
        SshEnvelope.hkdfSha256(shared, nonce, RESPONSE_DH_INFO.toByteArray(Charsets.US_ASCII), 32)

    fun sealedDhKey(shared: ByteArray, nonce: ByteArray): ByteArray =
        SshEnvelope.hkdfSha256(shared, nonce, SEALED_DH_INFO.toByteArray(Charsets.US_ASCII), 32)

    fun qrResponseProofAd(hostPub: ByteArray, joinerPub: ByteArray, objectId: String): ByteArray =
        ("starveil-pairing-response|${pairingHex(hostPub)}|${pairingHex(joinerPub)}|$objectId")
            .toByteArray(Charsets.US_ASCII)

    fun qrResponseProofPlaintext(objectId: String, response: PairingResponse): ByteArray =
        ("starveil-pairing-response|$objectId|${response.deviceId}|${response.deviceName}|" +
            PairingBase64.encode(response.nonce)).toByteArray(Charsets.UTF_8)

    fun sealedAd(hostPub: ByteArray, joinerPub: ByteArray, nonce: ByteArray): ByteArray =
        ("starveil-pairing-sealed|${pairingHex(hostPub)}|${pairingHex(joinerPub)}|" +
            PairingBase64.encode(nonce)).toByteArray(Charsets.US_ASCII)

    /**
     * 6-digit SAS derived from the X25519 shared secret and both public keys +
     * nonce. Both devices compute the same value (host pub first, joiner pub
     * second) so the user can compare the two screens before approving.
     */
    fun sas(shared: ByteArray, hostPub: ByteArray, joinerPub: ByteArray, nonce: ByteArray): String {
        val info = ("$SAS_INFO|${pairingHex(hostPub)}|${pairingHex(joinerPub)}")
            .toByteArray(Charsets.US_ASCII)
        val digest = SshEnvelope.hkdfSha256(shared, nonce, info, 8)
        var value = 0L
        for (b in digest) {
            value = (value shl 8) or (b.toLong() and 0xFF)
        }
        val code = (value and Long.MAX_VALUE) % 1_000_000L
        return code.toString().padStart(6, '0')
    }

    fun sealedBoxSeal(
        shared: ByteArray,
        hostPub: ByteArray,
        joinerPub: ByteArray,
        nonce: ByteArray,
        vmk: ByteArray,
        random: SecureRandom,
    ): PairingSealedBox {
        val key = sealedDhKey(shared, nonce)
        val boxNonce = ByteArray(AEAD_NONCE_LEN).also { random.nextBytes(it) }
        val ad = sealedAd(hostPub, joinerPub, nonce)
        val ct = aead.seal(key, boxNonce, vmk, ad)
        return PairingSealedBox(boxNonce, ct)
    }

    fun sealedBoxOpen(
        shared: ByteArray,
        hostPub: ByteArray,
        joinerPub: ByteArray,
        nonce: ByteArray,
        box: PairingSealedBox,
    ): ByteArray? {
        val key = sealedDhKey(shared, nonce)
        val ad = sealedAd(hostPub, joinerPub, nonce)
        return aead.open(key, box.nonce, box.ciphertext, ad)
    }
}
