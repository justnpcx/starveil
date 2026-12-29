package com.justnpcx.starveil.feature.ssh.pairing

import com.justnpcx.starveil.core.model.json.Json
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Base64

/** Pairing transport mode; both share the same X25519/SAS/sealed-box tail. */
enum class PairingMode(val wire: String) {
    QR("qr"),
    MANUAL("manual"),
}

enum class PairingError(val wire: String) {
    NOT_CONFIGURED("not_configured"),
    SYNC_NOT_CONFIGURED("sync_not_configured"),
    LOCKED("locked"),
    ALREADY_CONFIGURED("already_configured"),
    BLOCKED("blocked"),
    WEBDAV("webdav"),
    DECRYPT_FAILED("decrypt_failed"),
    EXPIRED("expired"),
    OFFER_INVALID("offer_invalid"),
    OFFER_MISMATCH("offer_mismatch"),
    RESPONSE_INVALID("response_invalid"),
    ALREADY_RESPONDED("already_responded"),
    NOT_READY("not_ready"),
    REJECTED("rejected"),
    CLOSED("closed"),
    TOO_MANY_ATTEMPTS("too_many_attempts"),
    SEALED_INVALID("sealed_invalid"),
    SYNC_FAILED("sync_failed"),
}

class PairingException(
    val error: PairingError,
    val detail: String? = null,
) : Exception(if (detail == null) error.wire else "${error.wire}:$detail")

/** Result of the host-side (old device) precondition check. */
enum class HostPrecondition {
    READY,
    NO_WEBDAV,
    NO_SYNC,
    LOCKED,
}

/** Result of the joiner-side (new device) precondition check. */
enum class JoinerPrecondition {
    READY,
    ALREADY_CONFIGURED,
}

object PairingLimits {
    const val OFFER_TTL_MS: Long = 5 * 60 * 1000L
    const val HOST_POLL_MS: Long = 3_000L
    const val JOIN_POLL_MS: Long = 2_000L
    const val MAX_MANUAL_FAILURES: Int = 5
    const val MANUAL_LOCKOUT_MS: Long = 60_000L
    const val MAX_DEVICE_NAME_LEN: Int = 64
    const val NONCE_LEN: Int = 16
    const val KEY_LEN: Int = 32
    const val OBJECT_ID_LEN: Int = 16
    const val MANUAL_CODE_BYTES: Int = 16
}

object PairingBase64 {
    private val encoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder: Base64.Decoder = Base64.getUrlDecoder()

    fun encode(bytes: ByteArray): String = encoder.encodeToString(bytes)

    fun decode(text: String): ByteArray? = try {
        decoder.decode(text)
    } catch (e: Exception) {
        null
    }
}

internal fun pairingHex(bytes: ByteArray): String {
    val chars = "0123456789abcdef"
    val sb = StringBuilder(bytes.size * 2)
    for (b in bytes) {
        sb.append(chars[(b.toInt() ushr 4) and 0x0f])
        sb.append(chars[b.toInt() and 0x0f])
    }
    return sb.toString()
}

internal fun pairingJsonString(value: String): String = buildString {
    append('"')
    for (c in value) {
        when (c) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (c.code < 0x20) {
                append("\\u")
                append(c.code.toString(16).padStart(4, '0'))
            } else {
                append(c)
            }
        }
    }
    append('"')
}

/**
 * QR payload: `starveil-pair://v1?u=<webdav url>&o=<object id>&k=<ephemeral
 * pubkey>&n=<nonce>&d=<device name>&e=<expiresAtMs>`.
 *
 * Deliberately carries no WebDAV username/password, no sync passphrase and no
 * VMK — only the server address, object id, ephemeral public key, nonce,
 * device name and expiry.
 */
data class PairingQrPayload(
    val webdavUrl: String,
    val objectId: String,
    val hostPublicKey: ByteArray,
    val nonce: ByteArray,
    val deviceName: String,
    val expiresAt: Long,
) {
    fun encode(): String = buildString {
        append(PREFIX)
        append("u=").append(URLEncoder.encode(webdavUrl, "UTF-8"))
        append("&o=").append(objectId)
        append("&k=").append(PairingBase64.encode(hostPublicKey))
        append("&n=").append(PairingBase64.encode(nonce))
        append("&d=").append(URLEncoder.encode(deviceName, "UTF-8"))
        append("&e=").append(expiresAt)
    }

    companion object {
        const val PREFIX = "starveil-pair://v1?"
        private val OBJECT_ID = Regex("^[0-9a-f]{32}$")
        private val KEYS = setOf("u", "o", "k", "n", "d", "e")

        fun parse(raw: String): PairingQrPayload? {
            val text = raw.trim()
            if (!text.startsWith(PREFIX)) return null
            val query = text.substring(PREFIX.length)
            if (query.isEmpty()) return null
            val parts = query.split('&')
            val map = LinkedHashMap<String, String>()
            for (part in parts) {
                val eq = part.indexOf('=')
                if (eq <= 0) return null
                val key = part.substring(0, eq)
                val value = part.substring(eq + 1)
                if (key in map) return null
                map[key] = value
            }
            if (map.keys != KEYS) return null
            val url = try {
                URLDecoder.decode(map.getValue("u"), "UTF-8")
            } catch (e: Exception) {
                return null
            }
            val name = try {
                URLDecoder.decode(map.getValue("d"), "UTF-8")
            } catch (e: Exception) {
                return null
            }
            val objectId = map.getValue("o")
            if (!OBJECT_ID.matches(objectId)) return null
            val pub = PairingBase64.decode(map.getValue("k")) ?: return null
            if (pub.size != PairingLimits.KEY_LEN) return null
            val nonce = PairingBase64.decode(map.getValue("n")) ?: return null
            if (nonce.size != PairingLimits.NONCE_LEN) return null
            if (name.isBlank() || name.length > PairingLimits.MAX_DEVICE_NAME_LEN) return null
            val expiresAt = map.getValue("e").toLongOrNull() ?: return null
            if (expiresAt <= 0L) return null
            // Validate the address early (https only, no userinfo/query/fragment).
            val validated = try {
                com.justnpcx.starveil.feature.ssh.sync.WebdavUrls.validate(url)
            } catch (e: Exception) {
                return null
            }
            return PairingQrPayload(
                webdavUrl = validated.baseUrl(),
                objectId = objectId,
                hostPublicKey = pub,
                nonce = nonce,
                deviceName = name,
                expiresAt = expiresAt,
            )
        }
    }
}

/** Offer uploaded to the WebDAV pairing object (plain for QR, AEAD-sealed for manual code). */
data class PairingOffer(
    val publicKey: ByteArray,
    val deviceName: String,
    val nonce: ByteArray,
    val expiresAt: Long,
) {
    fun encode(): ByteArray = buildString {
        append("{\"v\":1,\"pub\":").append(pairingJsonString(PairingBase64.encode(publicKey)))
        append(",\"name\":").append(pairingJsonString(deviceName))
        append(",\"nonce\":").append(pairingJsonString(PairingBase64.encode(nonce)))
        append(",\"expires_at\":").append(expiresAt)
        append('}')
    }.toByteArray(Charsets.UTF_8)

    companion object {
        private val KEYS = setOf("v", "pub", "name", "nonce", "expires_at")

        fun parse(bytes: ByteArray): PairingOffer? {
            val map = try {
                Json.parseObject(String(bytes, Charsets.UTF_8))
            } catch (e: Exception) {
                return null
            }
            if (map.keys != KEYS) return null
            if ((map["v"] as? Number)?.toInt() != 1) return null
            val pub = (map["pub"] as? String)?.let(PairingBase64::decode) ?: return null
            if (pub.size != PairingLimits.KEY_LEN) return null
            val name = map["name"] as? String ?: return null
            if (name.isBlank() || name.length > PairingLimits.MAX_DEVICE_NAME_LEN) return null
            val nonce = (map["nonce"] as? String)?.let(PairingBase64::decode) ?: return null
            if (nonce.size != PairingLimits.NONCE_LEN) return null
            val expiresAt = (map["expires_at"] as? Number)?.toLong() ?: return null
            if (expiresAt <= 0L) return null
            return PairingOffer(pub, name, nonce, expiresAt)
        }
    }
}

/**
 * Response written back by the joining device.
 *
 * QR mode: plaintext JSON with a DH-key AEAD `proof` binding object id,
 * device id/name and nonce to the host's ephemeral public key.
 * Manual mode: the whole JSON is AEAD-sealed under the code-derived response
 * key and `proof` is null.
 */
data class PairingResponse(
    val publicKey: ByteArray,
    val deviceId: String,
    val deviceName: String,
    val nonce: ByteArray,
    val expiresAt: Long,
    val proof: ByteArray? = null,
) {
    fun encode(): ByteArray = buildString {
        append("{\"v\":1,\"pub\":").append(pairingJsonString(PairingBase64.encode(publicKey)))
        append(",\"device_id\":").append(pairingJsonString(deviceId))
        append(",\"name\":").append(pairingJsonString(deviceName))
        append(",\"nonce\":").append(pairingJsonString(PairingBase64.encode(nonce)))
        append(",\"expires_at\":").append(expiresAt)
        if (proof != null) {
            append(",\"proof\":").append(pairingJsonString(PairingBase64.encode(proof)))
        }
        append('}')
    }.toByteArray(Charsets.UTF_8)

    companion object {
        private val KEYS_BASE = setOf("v", "pub", "device_id", "name", "nonce", "expires_at")
        private val KEYS_PROOF = KEYS_BASE + "proof"

        fun parse(bytes: ByteArray): PairingResponse? {
            val map = try {
                Json.parseObject(String(bytes, Charsets.UTF_8))
            } catch (e: Exception) {
                return null
            }
            if (map.keys != KEYS_BASE && map.keys != KEYS_PROOF) return null
            if ((map["v"] as? Number)?.toInt() != 1) return null
            val pub = (map["pub"] as? String)?.let(PairingBase64::decode) ?: return null
            if (pub.size != PairingLimits.KEY_LEN) return null
            val deviceId = map["device_id"] as? String ?: return null
            if (runCatching { java.util.UUID.fromString(deviceId) }.isFailure) return null
            val name = map["name"] as? String ?: return null
            if (name.isBlank() || name.length > PairingLimits.MAX_DEVICE_NAME_LEN) return null
            val nonce = (map["nonce"] as? String)?.let(PairingBase64::decode) ?: return null
            if (nonce.size != PairingLimits.NONCE_LEN) return null
            val expiresAt = (map["expires_at"] as? Number)?.toLong() ?: return null
            if (expiresAt <= 0L) return null
            val proof = (map["proof"] as? String)?.let(PairingBase64::decode)
            if (map.keys == KEYS_PROOF && proof == null) return null
            return PairingResponse(pub, deviceId, name, nonce, expiresAt, proof)
        }
    }
}

/** Sealed box carrying the VMK: `{"v":1,"nonce":"<b64>","ct":"<b64>"}`. */
data class PairingSealedBox(
    val nonce: ByteArray,
    val ciphertext: ByteArray,
) {
    fun encode(): ByteArray = buildString {
        append("{\"v\":1,\"nonce\":").append(pairingJsonString(PairingBase64.encode(nonce)))
        append(",\"ct\":").append(pairingJsonString(PairingBase64.encode(ciphertext)))
        append('}')
    }.toByteArray(Charsets.UTF_8)

    companion object {
        private val KEYS = setOf("v", "nonce", "ct")

        fun parse(bytes: ByteArray): PairingSealedBox? {
            val map = try {
                Json.parseObject(String(bytes, Charsets.UTF_8))
            } catch (e: Exception) {
                return null
            }
            if (map.keys != KEYS) return null
            if ((map["v"] as? Number)?.toInt() != 1) return null
            val nonce = (map["nonce"] as? String)?.let(PairingBase64::decode) ?: return null
            if (nonce.size != 12) return null
            val ct = (map["ct"] as? String)?.let(PairingBase64::decode) ?: return null
            if (ct.isEmpty()) return null
            return PairingSealedBox(nonce, ct)
        }
    }
}

/** WebDAV object paths for pairing objects (independent of the sync root). */
object PairingPaths {
    const val ROOT = "starveil-pairing/v1"

    fun qrOffer(objectId: String): String = "$ROOT/q/$objectId/offer"
    fun qrResponse(objectId: String): String = "$ROOT/q/$objectId/response"
    fun qrSealed(objectId: String): String = "$ROOT/q/$objectId/sealed"

    fun manualOffer(offerId: String): String = "$ROOT/m/offer-$offerId"
    fun manualResponse(responseId: String): String = "$ROOT/m/response-$responseId"
    fun manualSealed(sealedId: String): String = "$ROOT/m/sealed-$sealedId"
}

/** Host-side pairing session; the ephemeral private key is wiped on close. */
class HostPairingSession internal constructor(
    val mode: PairingMode,
    val deviceName: String,
    val nonce: ByteArray,
    val expiresAt: Long,
    val hostPublicKey: ByteArray,
    internal val hostPrivateKey: ByteArray,
    val qrPayload: String?,
    val manualCode: String?,
    internal val codeBytes: ByteArray?,
    internal val offerPath: String,
    internal val responsePath: String,
    internal val sealedPath: String,
    internal val qrObjectId: String? = null,
) {
    internal var response: PairingResponse? = null
    internal var responsePublicKey: ByteArray? = null
    internal var sas: String? = null
    internal var approved: Boolean = false
    internal var closed: Boolean = false
    internal var sealedUploaded: Boolean = false

    fun isClosed(): Boolean = closed

    internal fun wipe() {
        hostPrivateKey.fill(0)
        codeBytes?.fill(0)
    }
}

/** Joiner-side session after the response object has been uploaded. */
class JoinSession internal constructor(
    val mode: PairingMode,
    val expiresAt: Long,
    val sas: String,
    val hostDeviceName: String,
    val hostPublicKey: ByteArray,
    internal val joinerPublicKey: ByteArray,
    internal val joinerPrivateKey: ByteArray,
    internal val nonce: ByteArray,
    internal val codeBytes: ByteArray?,
    internal val offerPath: String,
    internal val responsePath: String,
    internal val sealedPath: String,
) {
    internal var closed: Boolean = false

    fun isClosed(): Boolean = closed

    internal fun wipe() {
        joinerPrivateKey.fill(0)
        codeBytes?.fill(0)
    }
}

sealed interface HostPollResult {
    data object Waiting : HostPollResult
    data class AwaitingApproval(
        val deviceId: String,
        val deviceName: String,
        val sas: String,
    ) : HostPollResult

    data object Expired : HostPollResult
    data object InvalidResponse : HostPollResult
}

data class HostApproval(
    val deviceId: String,
    val deviceName: String,
    val sas: String,
)

sealed interface JoinPollResult {
    data object Waiting : JoinPollResult
    data class Completed(val syncOutcome: com.justnpcx.starveil.feature.ssh.sync.WebdavSyncOutcome) : JoinPollResult
    data object Expired : JoinPollResult
    data object Rejected : JoinPollResult
    data class Failed(val error: PairingError, val detail: String? = null) : JoinPollResult
}
