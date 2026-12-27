package com.justnpcx.starveil.feature.ssh.connect

import java.net.IDN
import java.security.MessageDigest
import java.util.UUID

/**
 * Normalisation of a host address for known-host identity (task book §自然键
 * 确定性 uuid / F 段公式). Stored, looked up and imported all use this exact
 * form so casing, trailing dots, IPv6 spellings and IDNA variants cannot
 * bypass an existing pin and start a fresh TOFU.
 */
object HostAddressNormalizer {

    sealed interface Result {
        data class Ok(val normalized: String) : Result
        data class Invalid(val reason: String) : Result
    }

    private val IPV4_LIKE = Regex("^[0-9.]+$")

    fun normalize(raw: String): Result {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return Result.Invalid("empty")
        if (trimmed.any { it.code < 0x20 || it.code == 0x7F }) {
            return Result.Invalid("control character")
        }
        if (trimmed.any { it.isWhitespace() }) return Result.Invalid("whitespace")

        // Strip IPv6 brackets: [2001:db8::1] → 2001:db8::1.
        var host = if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
            trimmed.substring(1, trimmed.length - 1)
        } else {
            trimmed
        }
        if (host.isEmpty()) return Result.Invalid("empty")

        // IPv6 zone suffix: keep, lowercased. Split before parsing the address.
        var zone: String? = null
        val percent = host.indexOf('%')
        if (percent >= 0) {
            val base = host.substring(0, percent)
            val rawZone = host.substring(percent + 1)
            if (rawZone.isEmpty()) return Result.Invalid("empty zone")
            if (!base.contains(':')) return Result.Invalid("zone on non-IPv6 address")
            zone = rawZone.lowercase()
            host = base
        }

        if (host.contains(':')) {
            val bytes = parseIpv6(host) ?: return Result.Invalid("invalid IPv6")
            val formatted = formatIpv6(bytes)
            return Result.Ok(if (zone != null) "$formatted%$zone" else formatted)
        }

        if (IPV4_LIKE.matches(host)) {
            val normalized = normalizeIpv4(host) ?: return Result.Invalid("invalid IPv4")
            return Result.Ok(normalized)
        }

        if (host.contains('%')) return Result.Invalid("zone on hostname")

        // Hostname: lowercase, strip trailing dots, IDNA ToASCII.
        var name = host.lowercase()
        while (name.endsWith(".")) name = name.dropLast(1)
        if (name.isEmpty()) return Result.Invalid("empty hostname")
        val ascii = try {
            IDN.toASCII(name, IDN.USE_STD3_ASCII_RULES).lowercase()
        } catch (e: IllegalArgumentException) {
            return Result.Invalid("invalid IDNA")
        }
        if (ascii.isEmpty() || ascii.length > 253) return Result.Invalid("hostname length")
        val labels = ascii.split('.')
        if (labels.any { it.isEmpty() || it.length > 63 }) return Result.Invalid("invalid label")
        if (ascii.any { it.code < 0x21 || it.code > 0x7E }) return Result.Invalid("non-ASCII hostname")
        return Result.Ok(ascii)
    }

    /** Strict dotted quad: no leading zeros ("010.0.0.1" is rejected, not guessed). */
    internal fun parseIpv4Literal(text: String): ByteArray? {
        val parts = text.split('.')
        if (parts.size != 4) return null
        val out = ByteArray(4)
        for ((i, p) in parts.withIndex()) {
            if (p.isEmpty() || p.length > 3) return null
            if (p.length > 1 && p.startsWith("0")) return null
            val v = p.toIntOrNull() ?: return null
            if (v !in 0..255) return null
            out[i] = v.toByte()
        }
        return out
    }

    /** Strict dotted quad: no leading zeros ("010.0.0.1" is rejected, not guessed). */
    private fun normalizeIpv4(text: String): String? {
        val bytes = parseIpv4Literal(text) ?: return null
        return bytes.joinToString(".") { (it.toInt() and 0xff).toString() }
    }

    /** Parses an IPv6 literal (no zone, no brackets) into 16 bytes; null when invalid. */
    internal fun parseIpv6(text: String): ByteArray? {
        if (text.isEmpty()) return null
        val doubleColon = text.indexOf("::")
        if (doubleColon >= 0 && text.indexOf("::", doubleColon + 1) >= 0) return null
        val headGroups: List<String>
        val tailGroups: List<String>
        if (doubleColon >= 0) {
            val head = text.substring(0, doubleColon)
            val tail = text.substring(doubleColon + 2)
            headGroups = if (head.isEmpty()) emptyList() else head.split(':')
            tailGroups = if (tail.isEmpty()) emptyList() else tail.split(':')
            if (headGroups.size + tailGroups.size > 7) return null
        } else {
            headGroups = text.split(':')
            tailGroups = emptyList()
            if (headGroups.size != 8) return null
        }

        fun parseGroups(groups: List<String>): List<Int>? {
            val out = ArrayList<Int>(groups.size)
            for ((i, g) in groups.withIndex()) {
                if (g.contains('.')) {
                    // Embedded IPv4 must be the final group.
                    if (i != groups.lastIndex) return null
                    val v4 = parseV4Bytes(g) ?: return null
                    out += ((v4[0].toInt() and 0xff) shl 8) or (v4[1].toInt() and 0xff)
                    out += ((v4[2].toInt() and 0xff) shl 8) or (v4[3].toInt() and 0xff)
                } else {
                    if (g.isEmpty() || g.length > 4) return null
                    if (!g.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
                    out += g.toInt(16)
                }
            }
            return out
        }

        val head = parseGroups(headGroups) ?: return null
        val tail = parseGroups(tailGroups) ?: return null
        val total = head.size + tail.size
        if (doubleColon >= 0) {
            if (total > 7) return null
        } else if (total != 8) {
            return null
        }
        val groups = ArrayList<Int>(8)
        groups += head
        repeat(8 - total) { groups += 0 }
        groups += tail
        if (groups.size != 8) return null
        val bytes = ByteArray(16)
        for (i in 0 until 8) {
            val g = groups[i]
            bytes[i * 2] = (g ushr 8).toByte()
            bytes[i * 2 + 1] = g.toByte()
        }
        return bytes
    }

    private fun parseV4Bytes(text: String): ByteArray? {
        val parts = text.split('.')
        if (parts.size != 4) return null
        val out = ByteArray(4)
        for ((i, p) in parts.withIndex()) {
            if (p.isEmpty() || p.length > 3) return null
            if (p.length > 1 && p.startsWith("0")) return null
            val v = p.toIntOrNull() ?: return null
            if (v !in 0..255) return null
            out[i] = v.toByte()
        }
        return out
    }

    /** RFC 5952: lowercase, leading zeros stripped, longest zero run (>=2) → "::". */
    internal fun formatIpv6(bytes: ByteArray): String {
        val groups = IntArray(8) {
            ((bytes[it * 2].toInt() and 0xff) shl 8) or (bytes[it * 2 + 1].toInt() and 0xff)
        }
        var bestStart = -1
        var bestLen = 0
        var i = 0
        while (i < 8) {
            if (groups[i] == 0) {
                var j = i
                while (j < 8 && groups[j] == 0) j++
                val len = j - i
                if (len >= 2 && len > bestLen) {
                    bestStart = i
                    bestLen = len
                }
                i = j
            } else {
                i++
            }
        }
        val sb = StringBuilder()
        i = 0
        while (i < 8) {
            if (i == bestStart) {
                sb.append("::")
                i += bestLen
                if (i >= 8) break
            } else {
                if (sb.isNotEmpty() && !sb.endsWith(":")) sb.append(':')
                sb.append(groups[i].toString(16))
                i++
            }
        }
        return sb.toString()
    }
}

/** Deterministic known-host uuid (UUIDv5 over the canonical natural key). */
object KnownHostId {
    val DNS_NAMESPACE: UUID = UUID.fromString("6ba7b810-9dad-11d1-80b4-00c04fd430c8")

    fun canonicalName(address: String, port: Int, algorithm: String): String =
        "starveil:known-host:v1:" +
            com.justnpcx.starveil.core.model.json.Json.write(listOf(address, port, algorithm))

    fun uuidFor(address: String, port: Int, algorithm: String): String {
        val name = canonicalName(address, port, algorithm)
        val sha1 = MessageDigest.getInstance("SHA-1")
        sha1.update(uuidBytes(DNS_NAMESPACE))
        sha1.update(name.toByteArray(Charsets.UTF_8))
        val hash = sha1.digest()
        val out = hash.copyOfRange(0, 16)
        out[6] = ((out[6].toInt() and 0x0f) or 0x50).toByte() // version 5
        out[8] = ((out[8].toInt() and 0x3f) or 0x80).toByte() // RFC 4122 variant
        var msb = 0L
        var lsb = 0L
        for (i in 0 until 8) msb = (msb shl 8) or (out[i].toLong() and 0xff)
        for (i in 0 until 8) lsb = (lsb shl 8) or (out[8 + i].toLong() and 0xff)
        return UUID(msb, lsb).toString()
    }

    private fun uuidBytes(uuid: UUID): ByteArray {
        val out = ByteArray(16)
        val msb = uuid.mostSignificantBits
        val lsb = uuid.leastSignificantBits
        for (i in 0 until 8) out[i] = (msb ushr (56 - 8 * i)).toByte()
        for (i in 0 until 8) out[8 + i] = (lsb ushr (56 - 8 * i)).toByte()
        return out
    }
}

/** Trust source values of `ssh_known_host.trust_source`. */
enum class TrustSource(val storage: String) {
    LOCAL("local"),
    SYNC("sync"),
    SYNC_CONFIRMED("sync_confirmed");

    companion object {
        fun fromStorage(raw: String?): TrustSource = when (raw) {
            "sync" -> SYNC
            "sync_confirmed" -> SYNC_CONFIRMED
            else -> LOCAL
        }
    }
}

/** A pin row as the trust decision needs it. */
data class HostKeyPin(
    val uuid: String,
    val address: String,
    val port: Int,
    val algorithm: String,
    val fingerprint: String,
    val trustSource: TrustSource,
    val trustedAt: Long,
    val sourceDevice: String? = null,
)

/** Result of evaluating the server's presented host key against stored pins. */
sealed interface HostKeyEvaluation {
    /** local / sync_confirmed and fingerprint matches: proceed silently. */
    data class Trusted(val pin: HostKeyPin) : HostKeyEvaluation

    /** No pin for this algorithm: TOFU dialog (never auto-accept). */
    data class FirstUse(
        val weakAlgorithm: Boolean,
        /** Another algorithm was pinned for the same address:port before. */
        val algorithmChanged: Boolean,
        val previousAlgorithms: List<String>,
    ) : HostKeyEvaluation

    /** Pin came from sync and was never verified here: show every connect. */
    data class SyncConfirm(
        val pin: HostKeyPin,
        val sourceDeviceName: String?,
        val trustedAt: Long,
    ) : HostKeyEvaluation

    /** Fingerprint differs from the pin: red full-page block, no shortcut. */
    data class Mismatch(
        val pin: HostKeyPin,
        val presentedFingerprint: String,
    ) : HostKeyEvaluation
}

/** Result of a hardened trust update / rollback. */
sealed interface HardenedUpdateResult {
    data class Applied(val newPin: HostKeyPin, val historyFingerprint: String, val reason: String) :
        HardenedUpdateResult

    data class Rejected(val missing: Set<HardenedRequirement>) : HardenedUpdateResult
}

enum class HardenedRequirement { EXTERNAL_VERIFIED, LAST_FOUR, CREDENTIAL }

/**
 * Pure host-key trust rules (task book §host key 信任 / B-4).
 */
object HostKeyTrust {

    /** Weak host key algorithm: RSA with SHA-1 signature. */
    fun isWeakAlgorithm(algorithm: String): Boolean = algorithm.equals("ssh-rsa", ignoreCase = true)

    /** Normalises the algorithm name (lowercase, as stored in known_host). */
    fun normalizeAlgorithm(algorithm: String): String = algorithm.trim().lowercase()

    /**
     * The 4-character tail of a SHA256 fingerprint, used for the hardened
     * update confirmation. Accepts an optional `SHA256:` prefix and padding.
     */
    fun fingerprintSuffix(fingerprint: String, length: Int = 4): String {
        val body = fingerprint.trim().removePrefix("SHA256:").trimEnd('=')
        return body.takeLast(length)
    }

    fun lastFourMatches(fingerprint: String, input: String): Boolean {
        val typed = input.trim().removePrefix("SHA256:").trimEnd('=')
        if (typed.length != 4) return false
        return typed.equals(fingerprintSuffix(fingerprint), ignoreCase = true)
    }

    /**
     * Evaluate the presented host key against all pins for its (address, port).
     * [pins] are the rows for the normalised address and port (any algorithm).
     */
    fun evaluate(
        pins: List<HostKeyPin>,
        address: String,
        port: Int,
        algorithm: String,
        fingerprint: String,
    ): HostKeyEvaluation {
        val algo = normalizeAlgorithm(algorithm)
        val sameAlgo = pins.firstOrNull {
            it.address == address && it.port == port && normalizeAlgorithm(it.algorithm) == algo
        }
        if (sameAlgo == null) {
            val others = pins.filter { it.address == address && it.port == port }
                .map { normalizeAlgorithm(it.algorithm) }
                .distinct()
                .sorted()
            return HostKeyEvaluation.FirstUse(
                weakAlgorithm = isWeakAlgorithm(algo),
                algorithmChanged = others.isNotEmpty(),
                previousAlgorithms = others,
            )
        }
        if (sameAlgo.fingerprint == fingerprint) {
            return when (sameAlgo.trustSource) {
                TrustSource.LOCAL, TrustSource.SYNC_CONFIRMED -> HostKeyEvaluation.Trusted(sameAlgo)
                TrustSource.SYNC -> HostKeyEvaluation.SyncConfirm(
                    pin = sameAlgo,
                    sourceDeviceName = sameAlgo.sourceDevice,
                    trustedAt = sameAlgo.trustedAt,
                )
            }
        }
        return HostKeyEvaluation.Mismatch(pin = sameAlgo, presentedFingerprint = fingerprint)
    }

    /** First trust ("一致，信任"): local pin with deterministic uuid. */
    fun tofuPin(address: String, port: Int, algorithm: String, fingerprint: String, now: Long): HostKeyPin {
        val algo = normalizeAlgorithm(algorithm)
        return HostKeyPin(
            uuid = KnownHostId.uuidFor(address, port, algo),
            address = address,
            port = port,
            algorithm = algo,
            fingerprint = fingerprint,
            trustSource = TrustSource.LOCAL,
            trustedAt = now,
        )
    }

    /** "Fingerprint came from sync" confirmed: becomes sync_confirmed, never asked again. */
    fun confirmSync(pin: HostKeyPin, now: Long): HostKeyPin =
        pin.copy(trustSource = TrustSource.SYNC_CONFIRMED, trustedAt = now)

    fun canApplyHardened(
        fingerprint: String,
        externalVerified: Boolean,
        lastFourInput: String,
        credentialVerified: Boolean,
    ): Set<HardenedRequirement> = buildSet {
        if (!externalVerified) add(HardenedRequirement.EXTERNAL_VERIFIED)
        if (!lastFourMatches(fingerprint, lastFourInput)) add(HardenedRequirement.LAST_FOUR)
        if (!credentialVerified) add(HardenedRequirement.CREDENTIAL)
    }

    /**
     * Hardened trust update after a mismatch: external check + last-4 of the
     * new fingerprint + biometric/device credential. Old fingerprint goes to
     * history (reason user_update), trust_source becomes local.
     */
    fun applyUpdate(
        pin: HostKeyPin,
        newFingerprint: String,
        externalVerified: Boolean,
        lastFourInput: String,
        credentialVerified: Boolean,
        now: Long,
    ): HardenedUpdateResult {
        val missing = canApplyHardened(newFingerprint, externalVerified, lastFourInput, credentialVerified)
        if (missing.isNotEmpty()) return HardenedUpdateResult.Rejected(missing)
        val updated = pin.copy(
            fingerprint = newFingerprint,
            trustSource = TrustSource.LOCAL,
            trustedAt = now,
            sourceDevice = null,
        )
        return HardenedUpdateResult.Applied(updated, pin.fingerprint, "user_update")
    }

    /** Rollback to a historical fingerprint through the same hardened flow. */
    fun applyRollback(
        pin: HostKeyPin,
        targetFingerprint: String,
        externalVerified: Boolean,
        lastFourInput: String,
        credentialVerified: Boolean,
        now: Long,
    ): HardenedUpdateResult {
        val missing = canApplyHardened(targetFingerprint, externalVerified, lastFourInput, credentialVerified)
        if (missing.isNotEmpty()) return HardenedUpdateResult.Rejected(missing)
        val updated = pin.copy(
            fingerprint = targetFingerprint,
            trustSource = TrustSource.LOCAL,
            trustedAt = now,
            sourceDevice = null,
        )
        return HardenedUpdateResult.Applied(updated, pin.fingerprint, "rollback")
    }
}
