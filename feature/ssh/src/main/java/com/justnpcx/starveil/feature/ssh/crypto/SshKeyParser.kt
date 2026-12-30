package com.justnpcx.starveil.feature.ssh.crypto

import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.nio.ByteBuffer
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.interfaces.RSAPrivateCrtKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPrivateKeySpec
import java.security.spec.ECPublicKeySpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import org.bouncycastle.crypto.ec.CustomNamedCurves
import org.bouncycastle.crypto.generators.BCrypt
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.connectbot.sshlib.SshKeys

/** Algorithms the key vault stores. RSA is import-only. */
enum class SshKeyAlgorithm(val id: String, val keyType: String) {
    ED25519("ed25519", "ssh-ed25519"),
    ECDSA_P256("ecdsa-p256", "ecdsa-sha2-nistp256"),
    RSA("rsa", "ssh-rsa"),
    ;

    companion object {
        fun fromId(id: String): SshKeyAlgorithm? = entries.firstOrNull { it.id == id }
    }
}

/** Freshly generated key material; [privateKeyPkcs8] must be wrapped before storage. */
data class GeneratedSshKey(
    val algorithm: String,
    val publicKey: String,
    val fingerprint: String,
    val privateKeyPkcs8: ByteArray,
)

/** Why an imported private key was refused. UI maps these to explicit messages. */
sealed interface SshKeyImportError {
    data object Empty : SshKeyImportError
    data object NotPrivateKey : SshKeyImportError
    data object PassphraseRequired : SshKeyImportError
    data object WrongPassphrase : SshKeyImportError
    data class UnsupportedCertificate(val keyType: String? = null) : SshKeyImportError
    data class UnsupportedEcdsaCurve(val curve: String) : SshKeyImportError
    data class RsaTooSmall(val bits: Int) : SshKeyImportError
    data class UnsupportedRsaSize(val bits: Int) : SshKeyImportError
    data class UnsupportedKeyType(val keyType: String) : SshKeyImportError
    data class InvalidKey(val detail: String? = null) : SshKeyImportError
}

sealed interface SshKeyImportResult {
    data class Success(
        /** `ed25519`, `ecdsa-p256` or `rsa`. */
        val algorithm: String,
        /** OpenSSH public key line (`<key-type> <base64>`), no comment. */
        val publicKey: String,
        val fingerprint: String,
        /** True when the stored blob is still passphrase-encrypted. */
        val privateEncrypted: Boolean,
        /** Original imported bytes (the original encrypted blob when encrypted). */
        val privateBlob: ByteArray,
    ) : SshKeyImportResult

    data class Failure(val error: SshKeyImportError) : SshKeyImportResult
}

class SshKeyParseException(val error: SshKeyImportError) :
    Exception("ssh key import failed: $error")

/**
 * Key parsing/generation codec for the SSH key vault.
 *
 * Rules:
 * - Generate Ed25519 and ECDSA P-256 only (RSA is import-only).
 * - Import OpenSSH and PEM (PKCS#1 RSA, SEC1 EC, PKCS#8) keys, encrypted or not.
 * - RSA accepts 2048/3072/4096 only; smaller sizes are rejected explicitly.
 * - Certificate keys (`*-cert-v01@openssh.com`) and ECDSA P-384/P-521 are
 *   rejected explicitly instead of being silently downgraded.
 * - Encrypted imports keep the original encrypted blob byte-for-byte; the
 *   passphrase is only used to verify the key is decryptable and is never
 *   returned or stored here.
 *
 * Only sshlib's public [SshKeys] entry points are used; public-key wire
 * encoding is done here so the module does not depend on sshlib internals.
 */
object SshKeyParser {

    private const val OPENSSH_HEADER = "-----BEGIN OPENSSH PRIVATE KEY-----"
    private const val OPENSSH_FOOTER = "-----END OPENSSH PRIVATE KEY-----"
    private const val OPENSSH_MAGIC = "openssh-key-v1\u0000"
    private val ED25519_RAW_BYTES = 32
    private val ED25519_OID = byteArrayOf(0x2b, 0x65, 0x70)
    private val ED25519_X509_PREFIX = byteArrayOf(
        0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70, 0x03, 0x21, 0x00,
    )
    private val ED25519_PKCS8_PREFIX = byteArrayOf(
        0x30, 0x2e, 0x02, 0x01, 0x00, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70,
        0x04, 0x22, 0x04, 0x20,
    )
    private val CERT_KEY_TYPE = Regex("""[A-Za-z0-9@._-]+-cert-v01@openssh\.com""")
    private val CERT_PEM_HEADER = Regex(
        """-----BEGIN (?:X509 |TRUSTED )?CERTIFICATE-----""",
    )
    private val ACCEPTED_RSA_BITS = setOf(2048, 3072, 4096)
    private val RSA_OID = byteArrayOf(
        0x2a, 0x86.toByte(), 0x48, 0x86.toByte(), 0xf7.toByte(), 0x0d, 0x01, 0x01, 0x01,
    )
    private val PBES2_OID = byteArrayOf(
        0x2a, 0x86.toByte(), 0x48, 0x86.toByte(), 0xf7.toByte(), 0x0d, 0x01, 0x05, 0x0d,
    )
    private val PBKDF2_OID = byteArrayOf(
        0x2a, 0x86.toByte(), 0x48, 0x86.toByte(), 0xf7.toByte(), 0x0d, 0x01, 0x05, 0x0c,
    )
    private val HMAC_SHA1_OID = byteArrayOf(
        0x2a, 0x86.toByte(), 0x48, 0x86.toByte(), 0xf7.toByte(), 0x0d, 0x02, 0x07,
    )
    private val HMAC_SHA256_OID = byteArrayOf(
        0x2a, 0x86.toByte(), 0x48, 0x86.toByte(), 0xf7.toByte(), 0x0d, 0x02, 0x09,
    )
    private val AES256_CBC_OID = byteArrayOf(
        0x60, 0x86.toByte(), 0x48, 0x01, 0x65, 0x03, 0x04, 0x01, 0x2a,
    )
    private val EC_OID = byteArrayOf(
        0x2a, 0x86.toByte(), 0x48, 0xce.toByte(), 0x3d, 0x02, 0x01,
    )
    private val SECP256R1_OID = byteArrayOf(
        0x2a, 0x86.toByte(), 0x48, 0xce.toByte(), 0x3d, 0x03, 0x01, 0x07,
    )
    private val SECP384R1_OID = byteArrayOf(
        0x2b, 0x81.toByte(), 0x04, 0x00, 0x22,
    )
    private val SECP521R1_OID = byteArrayOf(
        0x2b, 0x81.toByte(), 0x04, 0x00, 0x23,
    )
    private val PEM_LABEL = Regex("""^-----BEGIN ([A-Z0-9 ]+)-----""")
    private val KNOWN_KEY_OIDS = mapOf(
        "1.3.101.112" to "Ed25519",
        "1.3.101.113" to "Ed448",
        "1.3.101.110" to "X25519",
        "1.3.101.111" to "X448",
        "1.2.840.113549.1.1.1" to "RSA",
        "1.2.840.10045.2.1" to "ECDSA",
    )

    fun generate(algorithm: SshKeyAlgorithm): GeneratedSshKey = when (algorithm) {
        SshKeyAlgorithm.ED25519 -> {
            SshKeys.ensureEd25519Support()
            val generated = Ed25519Keys.generate()
            GeneratedSshKey(
                algorithm = algorithm.id,
                publicKey = generated.publicKey,
                fingerprint = generated.fingerprint,
                privateKeyPkcs8 = generated.privateKeyPkcs8,
            )
        }
        SshKeyAlgorithm.ECDSA_P256 -> {
            val generator = KeyPairGenerator.getInstance("EC")
            generator.initialize(ECGenParameterSpec("secp256r1"), SecureRandom())
            val pair = generator.generateKeyPair()
            val blob = encodePublicBlob(pair, algorithm)
            GeneratedSshKey(
                algorithm = algorithm.id,
                publicKey = publicKeyLine(algorithm.keyType, blob),
                fingerprint = fingerprint(blob),
                privateKeyPkcs8 = pair.private.encoded,
            )
        }
        SshKeyAlgorithm.RSA ->
            throw IllegalArgumentException("RSA key generation is not supported")
    }

    /**
     * Parse an imported private key. When [passphrase] is supplied for an
     * encrypted key it is only used to verify decryption; the returned
     * [SshKeyImportResult.Success.privateBlob] is always the original input.
     */
    fun parsePrivateKey(input: ByteArray, passphrase: String? = null): SshKeyImportResult =
        try {
            val parsed = parseOrThrow(input, passphrase)
            SshKeyImportResult.Success(
                algorithm = parsed.algorithm.id,
                publicKey = parsed.publicKey,
                fingerprint = parsed.fingerprint,
                privateEncrypted = parsed.encrypted,
                privateBlob = parsed.storedBlob,
            )
        } catch (e: SshKeyParseException) {
            SshKeyImportResult.Failure(e.error)
        }

    /** Decode the private key to a JCA pair; throws [SshKeyParseException] on failure. */
    fun decodeKeyPair(input: ByteArray, passphrase: String? = null): KeyPair =
        parseOrThrow(input, passphrase).keyPair

    /**
     * Decrypt [input] in memory (using [inputPassphrase] when it is encrypted)
     * and re-encrypt it as an OpenSSH private key protected by a new
     * [exportPassphrase]. The old passphrase-protected form is never passed
     * through.
     */
    fun reEncryptToOpenSsh(
        input: ByteArray,
        inputPassphrase: String?,
        exportPassphrase: String,
    ): String {
        require(exportPassphrase.isNotEmpty()) { "export passphrase must not be empty" }
        val parsed = parseOrThrow(input, inputPassphrase)
        return encodeOpenSshKeyPair(parsed.keyPair, exportPassphrase)
    }

    /** Encode an already-decoded pair as an encrypted OpenSSH private key. */
    fun encodeOpenSshPrivateKey(keyPair: KeyPair, exportPassphrase: String): String {
        require(exportPassphrase.isNotEmpty()) { "export passphrase must not be empty" }
        return encodeOpenSshKeyPair(keyPair, exportPassphrase)
    }

    /**
     * In-memory OpenSSH encoding used to hand a key to sshlib's reader on
     * API < 33 (sshlib's PKCS#8 reader references the missing
     * `java.security.interfaces.EdECPrivateKey` class on Android 11).
     * Never write this unencrypted form to disk or clipboard.
     */
    internal fun encodeOpenSshPrivateKeyForAuth(keyPair: KeyPair): String =
        encodeOpenSshKeyPair(keyPair, passphrase = null)

    /** PKCS#8 PEM used for locally generated keys (Ed25519 and ECDSA P-256). */
    fun privatePem(pkcs8: ByteArray): String {
        val body = Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(pkcs8)
        return "-----BEGIN PRIVATE KEY-----\n$body\n-----END PRIVATE KEY-----\n"
    }

    /** One-line authorized_keys entry: `<public key>[ <comment>]`. */
    fun authorizedKeysLine(publicKey: String, comment: String? = null): String {
        val key = publicKey.trim()
        val name = comment?.trim().orEmpty()
        return if (name.isEmpty()) key else "$key $name"
    }

    fun publicKeyLine(keyType: String, blob: ByteArray): String =
        "$keyType ${Base64.getEncoder().encodeToString(blob)}"

    fun fingerprint(blob: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(blob)
        return "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(digest)
    }

    private data class ParsedKey(
        val keyPair: KeyPair,
        val algorithm: SshKeyAlgorithm,
        val publicKey: String,
        val fingerprint: String,
        val encrypted: Boolean,
        val storedBlob: ByteArray,
    )

    private fun parseOrThrow(input: ByteArray, passphrase: String?): ParsedKey {
        val text = String(input, Charsets.UTF_8)
        val hasBom = text.startsWith("\uFEFF")
        val normalized = text.removePrefix("\uFEFF").trim()
        if (normalized.isEmpty()) throw SshKeyParseException(SshKeyImportError.Empty)

        val certKeyType = CERT_KEY_TYPE.find(normalized)?.value
        if (certKeyType != null || CERT_PEM_HEADER.containsMatchIn(normalized)) {
            throw SshKeyParseException(SshKeyImportError.UnsupportedCertificate(certKeyType))
        }

        val encrypted = isEncryptedInput(normalized)
        if (encrypted && passphrase.isNullOrEmpty()) {
            throw SshKeyParseException(SshKeyImportError.PassphraseRequired)
        }

        SshKeys.ensureEd25519Support()
        val keyPair = decodeKeyPairText(normalized, encrypted, passphrase)

        val algorithm = classifyKeyPair(keyPair)
        val blob = encodePublicBlob(keyPair, algorithm)
        // Strip a UTF-8 BOM only; every other byte of the original blob is
        // preserved so encrypted imports stay byte-for-byte original.
        val storedBlob = if (hasBom) normalized.toByteArray(Charsets.UTF_8) else input.copyOf()
        return ParsedKey(
            keyPair = keyPair,
            algorithm = algorithm,
            publicKey = publicKeyLine(algorithm.keyType, blob),
            fingerprint = fingerprint(blob),
            encrypted = encrypted,
            storedBlob = storedBlob,
        )
    }

    private fun decodeKeyPairText(text: String, encrypted: Boolean, passphrase: String?): KeyPair {
        val label = PEM_LABEL.find(text)?.groupValues?.get(1)
        if (label == "OPENSSH PRIVATE KEY") {
            // sshlib 0.4.0's ECDSA point decoder calls the Java 9
            // BigInteger(int, byte[], int, int) constructor, which is
            // missing on Android 11. Parse OpenSSH ECDSA keys locally.
            decodeOpenSshEcKeyPair(text, passphrase)?.let { return it }
        }
        if (label == "EC PRIVATE KEY") {
            val der = if (encrypted) {
                decryptLegacyPem(text, passphrase ?: throw SshKeyParseException(
                    SshKeyImportError.PassphraseRequired,
                ))
            } else {
                pemDer(text)
            }
            return try {
                decodeSec1EcKeyPair(der, null)
            } catch (e: SshKeyParseException) {
                throw e
            } catch (e: Exception) {
                throw SshKeyParseException(classifyException(e, encrypted))
            }
        }
        if (label == "PRIVATE KEY" || label == "ENCRYPTED PRIVATE KEY") {
            val der = try {
                pemDer(text)
            } catch (e: IllegalArgumentException) {
                throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed PEM"))
            }
            val plainDer = if (label == "ENCRYPTED PRIVATE KEY") {
                decryptPkcs8(der, passphrase ?: throw SshKeyParseException(
                    SshKeyImportError.PassphraseRequired,
                ))
            } else {
                der
            }
            val (algorithmOid, innerKey) = parsePkcs8(plainDer)
            if (algorithmOid.contentEquals(EC_OID)) {
                return decodeEcPkcs8(plainDer)
            }
            if (algorithmOid.contentEquals(ED25519_OID)) {
                // Android 11 has no EdECPrivateKey interface, so sshlib's
                // PKCS#8 reader crashes; parse the RFC 8410 seed here instead.
                val seed = ed25519SeedFromPkcs8(innerKey)
                return ed25519KeyPair(seed, plainDer)
            }
            if (algorithmOid.contentEquals(RSA_OID)) {
                // sshlib's PKCS#8 RSA path casts the parsed private key to
                // RSAPrivateCrtKey, which some Conscrypt builds do not return.
                // Handing it the inner PKCS#1 avoids that cast.
                val pkcs1Pem = derPem(innerKey, "RSA PRIVATE KEY")
                return try {
                    SshKeys.decodePemPrivateKey(pkcs1Pem, null)
                } catch (e: Exception) {
                    throw SshKeyParseException(classifyException(e, encrypted = false))
                }
            }
            val pem = if (label == "ENCRYPTED PRIVATE KEY") derPem(plainDer, "PRIVATE KEY") else text
            return try {
                SshKeys.decodePemPrivateKey(pem, null)
            } catch (e: Exception) {
                throw SshKeyParseException(classifyException(e, encrypted = false))
            }
        }
        return try {
            SshKeys.decodePemPrivateKey(text, if (encrypted) passphrase else null)
        } catch (e: Exception) {
            throw SshKeyParseException(classifyException(e, encrypted))
        }
    }

    private data class DerTlv(val tag: Int, val value: ByteArray, val next: Int)

    private fun readDerTlv(data: ByteArray, offset: Int): DerTlv {
        if (offset + 2 > data.size) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("truncated DER"))
        }
        val tag = data[offset].toInt() and 0xFF
        var pos = offset + 1
        val first = data[pos++].toInt() and 0xFF
        val length = if (first < 0x80) {
            first
        } else {
            val count = first and 0x7F
            if (count == 0 || count > 4 || pos + count > data.size) {
                throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed DER length"))
            }
            var value = 0
            repeat(count) {
                value = (value shl 8) or (data[pos++].toInt() and 0xFF)
            }
            value
        }
        if (length < 0 || pos + length > data.size) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("truncated DER value"))
        }
        return DerTlv(tag, data.copyOfRange(pos, pos + length), pos + length)
    }

    private fun derChildren(value: ByteArray): List<DerTlv> {
        val out = ArrayList<DerTlv>()
        var offset = 0
        while (offset < value.size) {
            val tlv = readDerTlv(value, offset)
            out += tlv
            offset = tlv.next
        }
        return out
    }

    private fun parsePkcs8(der: ByteArray): Pair<ByteArray, ByteArray> {
        val outer = readDerTlv(der, 0)
        if (outer.tag != 0x30 || outer.next != der.size) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed PKCS#8"))
        }
        val fields = derChildren(outer.value)
        if (fields.size < 3 || fields[0].tag != 0x02 ||
            fields[1].tag != 0x30 || fields[2].tag != 0x04
        ) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed PKCS#8"))
        }
        val algFields = derChildren(fields[1].value)
        if (algFields.isEmpty() || algFields[0].tag != 0x06) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed PKCS#8 algorithm"))
        }
        return algFields[0].value to fields[2].value
    }

    private fun decryptPkcs8(der: ByteArray, passphrase: String): ByteArray {
        val outer = readDerTlv(der, 0)
        if (outer.tag != 0x30 || outer.next != der.size) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed encrypted PKCS#8"))
        }
        val fields = derChildren(outer.value)
        if (fields.size < 2 || fields[0].tag != 0x30 || fields[1].tag != 0x04) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed encrypted PKCS#8"))
        }
        val algFields = derChildren(fields[0].value)
        if (algFields.size < 2 || algFields[0].tag != 0x06 ||
            !algFields[0].value.contentEquals(PBES2_OID) || algFields[1].tag != 0x30
        ) {
            throw SshKeyParseException(
                SshKeyImportError.InvalidKey("unsupported PKCS#8 encryption"),
            )
        }
        val pbes2 = derChildren(algFields[1].value)
        if (pbes2.size < 2 || pbes2[0].tag != 0x30 || pbes2[1].tag != 0x30) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed PBES2 parameters"))
        }
        val kdf = derChildren(pbes2[0].value)
        if (kdf.size < 2 || kdf[0].tag != 0x06 ||
            !kdf[0].value.contentEquals(PBKDF2_OID) || kdf[1].tag != 0x30
        ) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("unsupported PBKDF2 parameters"))
        }
        val kdfParams = derChildren(kdf[1].value)
        if (kdfParams.size < 2 || kdfParams[0].tag != 0x04 || kdfParams[1].tag != 0x02) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed PBKDF2 parameters"))
        }
        val salt = kdfParams[0].value
        val iterations = BigInteger(1, kdfParams[1].value).toInt()
        if (iterations <= 0) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("invalid PBKDF2 iterations"))
        }
        var index = 2
        var keyLengthBytes = 32
        if (index < kdfParams.size && kdfParams[index].tag == 0x02) {
            keyLengthBytes = BigInteger(1, kdfParams[index].value).toInt()
            index++
        }
        var prf = "PBKDF2WithHmacSHA1"
        if (index < kdfParams.size && kdfParams[index].tag == 0x30) {
            val prfOid = derChildren(kdfParams[index].value).firstOrNull()?.value
            prf = when {
                prfOid == null -> throw SshKeyParseException(
                    SshKeyImportError.InvalidKey("malformed PBKDF2 PRF"),
                )
                prfOid.contentEquals(HMAC_SHA256_OID) -> "PBKDF2WithHmacSHA256"
                prfOid.contentEquals(HMAC_SHA1_OID) -> "PBKDF2WithHmacSHA1"
                else -> throw SshKeyParseException(
                    SshKeyImportError.InvalidKey("unsupported PBKDF2 PRF"),
                )
            }
        }
        if (keyLengthBytes !in 16..64) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("invalid PBES2 key length"))
        }
        val encFields = derChildren(pbes2[1].value)
        if (encFields.size < 2 || encFields[0].tag != 0x06 || encFields[1].tag != 0x04 ||
            !encFields[0].value.contentEquals(AES256_CBC_OID)
        ) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("unsupported PBES2 cipher"))
        }
        val iv = encFields[1].value
        if (iv.size != 16) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("invalid PBES2 IV"))
        }
        val encryptedData = fields[1].value
        return try {
            val keySpec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, keyLengthBytes * 8)
            val derived = SecretKeyFactory.getInstance(prf).generateSecret(keySpec).encoded
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(derived, "AES"),
                IvParameterSpec(iv),
            )
            cipher.doFinal(encryptedData)
        } catch (e: Exception) {
            throw SshKeyParseException(SshKeyImportError.WrongPassphrase)
        }
    }

    private fun pemDer(text: String): ByteArray {
        val match = Regex(
            """-----BEGIN [A-Z0-9 ]+-----(.*?)-----END [A-Z0-9 ]+-----""",
            RegexOption.DOT_MATCHES_ALL,
        ).find(text) ?: throw IllegalArgumentException("missing PEM body")
        val base64 = match.groupValues[1].filterNot { it.isWhitespace() }
        return Base64.getDecoder().decode(base64)
    }

    private fun derPem(der: ByteArray, label: String): String {
        val body = Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(der)
        return "-----BEGIN $label-----\n$body\n-----END $label-----\n"
    }

    private fun ed25519KeyPair(seed: ByteArray, pkcs8: ByteArray): KeyPair {
        require(seed.size == ED25519_RAW_BYTES) { "Ed25519 seed must be 32 bytes" }
        SshKeys.ensureEd25519Support()
        val publicRaw = Ed25519PrivateKeyParameters(seed, 0).generatePublicKey().encoded
        val factory = KeyFactory.getInstance("Ed25519")
        val privateKey = factory.generatePrivate(PKCS8EncodedKeySpec(pkcs8))
        val publicKey = factory.generatePublic(
            X509EncodedKeySpec(ED25519_X509_PREFIX + publicRaw),
        )
        return KeyPair(publicKey, privateKey)
    }

    private fun ed25519SeedFromPkcs8(innerKey: ByteArray): ByteArray {
        if (innerKey.size == ED25519_RAW_BYTES) return innerKey
        val tlv = try {
            readDerTlv(innerKey, 0)
        } catch (e: Exception) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed Ed25519 private key"))
        }
        if (tlv.tag != 0x04 || tlv.next != innerKey.size || tlv.value.size != ED25519_RAW_BYTES) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed Ed25519 private key"))
        }
        return tlv.value
    }

    private fun rawEd25519Public(publicKey: java.security.PublicKey): ByteArray {
        val encoded = publicKey.encoded
            ?: throw SshKeyParseException(SshKeyImportError.InvalidKey("Ed25519 public key has no encoding"))
        if (encoded.size < ED25519_RAW_BYTES) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("Ed25519 public key encoding is too short"))
        }
        return encoded.copyOfRange(encoded.size - ED25519_RAW_BYTES, encoded.size)
    }

    private fun rawEd25519Seed(privateKey: java.security.PrivateKey): ByteArray {
        val encoded = privateKey.encoded
            ?: throw SshKeyParseException(SshKeyImportError.InvalidKey("Ed25519 private key has no encoding"))
        if (encoded.size == ED25519_RAW_BYTES) return encoded
        try {
            val (oid, inner) = parsePkcs8(encoded)
            if (oid.contentEquals(ED25519_OID)) {
                if (inner.size == ED25519_RAW_BYTES) return inner
                val tlv = readDerTlv(inner, 0)
                if (tlv.tag == 0x04 && tlv.value.size == ED25519_RAW_BYTES) return tlv.value
            }
        } catch (_: Exception) {
        }
        if (encoded.size > ED25519_RAW_BYTES) {
            return encoded.copyOfRange(encoded.size - ED25519_RAW_BYTES, encoded.size)
        }
        throw SshKeyParseException(SshKeyImportError.InvalidKey("Ed25519 private key has no seed"))
    }

    private data class RsaCrtParts(
        val modulus: BigInteger?,
        val publicExponent: BigInteger?,
        val privateExponent: BigInteger,
        val crtCoefficient: BigInteger,
        val primeP: BigInteger,
        val primeQ: BigInteger,
    )

    private fun rsaCrtParts(privateKey: java.security.PrivateKey): RsaCrtParts {
        if (privateKey is RSAPrivateCrtKey) {
            return RsaCrtParts(
                modulus = privateKey.modulus,
                publicExponent = privateKey.publicExponent,
                privateExponent = privateKey.privateExponent,
                crtCoefficient = privateKey.crtCoefficient,
                primeP = privateKey.primeP,
                primeQ = privateKey.primeQ,
            )
        }
        val encoded = privateKey.encoded
            ?: throw SshKeyParseException(SshKeyImportError.InvalidKey("RSA private key has no encoding"))
        val pkcs1 = runCatching {
            val (oid, inner) = parsePkcs8(encoded)
            if (oid.contentEquals(RSA_OID)) inner else null
        }.getOrNull() ?: encoded
        val outer = readDerTlv(pkcs1, 0)
        if (outer.tag != 0x30 || outer.next != pkcs1.size) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed RSA private key"))
        }
        val fields = derChildren(outer.value)
        if (fields.size < 9 || fields.take(9).any { it.tag != 0x02 }) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed RSA private key"))
        }
        return RsaCrtParts(
            modulus = BigInteger(1, fields[1].value),
            publicExponent = BigInteger(1, fields[2].value),
            privateExponent = BigInteger(1, fields[3].value),
            crtCoefficient = BigInteger(1, fields[8].value),
            primeP = BigInteger(1, fields[4].value),
            primeQ = BigInteger(1, fields[5].value),
        )
    }

    private fun curveNameFromOid(oid: ByteArray): String = when {
        oid.contentEquals(SECP256R1_OID) -> "secp256r1"
        oid.contentEquals(SECP384R1_OID) -> throw SshKeyParseException(
            SshKeyImportError.UnsupportedEcdsaCurve("nistp384"),
        )
        oid.contentEquals(SECP521R1_OID) -> throw SshKeyParseException(
            SshKeyImportError.UnsupportedEcdsaCurve("nistp521"),
        )
        else -> throw SshKeyParseException(
            SshKeyImportError.UnsupportedEcdsaCurve("unknown"),
        )
    }

    private fun ecParameterSpec(curveName: String): ECParameterSpec {
        val parameters = AlgorithmParameters.getInstance("EC")
        parameters.init(ECGenParameterSpec(curveName))
        return parameters.getParameterSpec(ECParameterSpec::class.java)
    }

    private fun decodeEcPoint(encoded: ByteArray): ECPoint {
        val x9 = CustomNamedCurves.getByName("secp256r1")
            ?: throw SshKeyParseException(SshKeyImportError.InvalidKey("secp256r1 unavailable"))
        val point = try {
            x9.curve.decodePoint(encoded).normalize()
        } catch (e: Exception) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed EC point"))
        }
        return ECPoint(point.affineXCoord.toBigInteger(), point.affineYCoord.toBigInteger())
    }

    private fun deriveEcPoint(privateScalar: BigInteger): ECPoint {
        val x9 = CustomNamedCurves.getByName("secp256r1")
            ?: throw SshKeyParseException(SshKeyImportError.InvalidKey("secp256r1 unavailable"))
        val point = x9.g.multiply(privateScalar).normalize()
        return ECPoint(point.affineXCoord.toBigInteger(), point.affineYCoord.toBigInteger())
    }

    private fun ecKeyPair(privateScalar: BigInteger, point: ECPoint): KeyPair {
        val params = ecParameterSpec("secp256r1")
        val factory = KeyFactory.getInstance("EC")
        val privateKey = factory.generatePrivate(ECPrivateKeySpec(privateScalar, params))
        val publicKey = factory.generatePublic(ECPublicKeySpec(point, params))
        return KeyPair(publicKey, privateKey)
    }

    private fun decodeEcPkcs8(der: ByteArray): KeyPair {
        val outer = readDerTlv(der, 0)
        if (outer.tag != 0x30 || outer.next != der.size) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed PKCS#8"))
        }
        val fields = derChildren(outer.value)
        if (fields.size < 3 || fields[1].tag != 0x30 || fields[2].tag != 0x04) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed PKCS#8"))
        }
        val algFields = derChildren(fields[1].value)
        if (algFields.size < 2 || algFields[0].tag != 0x06 || algFields[1].tag != 0x06) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("missing EC curve parameters"))
        }
        val curveName = curveNameFromOid(algFields[1].value)
        return decodeSec1EcKeyPair(fields[2].value, curveName)
    }

    private fun decodeSec1EcKeyPair(der: ByteArray, curveHint: String?): KeyPair {
        val outer = readDerTlv(der, 0)
        if (outer.tag != 0x30 || outer.next != der.size) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed EC private key"))
        }
        val fields = derChildren(outer.value)
        if (fields.size < 2 || fields[0].tag != 0x02 || fields[1].tag != 0x04) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed EC private key"))
        }
        var curveName = curveHint
        var pointBytes: ByteArray? = null
        for (field in fields.drop(2)) {
            when (field.tag) {
                0xA0 -> {
                    val inner = readDerTlv(field.value, 0)
                    if (inner.tag != 0x06 || inner.next != field.value.size) {
                        throw SshKeyParseException(
                            SshKeyImportError.InvalidKey("unsupported EC parameters"),
                        )
                    }
                    curveName = curveNameFromOid(inner.value)
                }
                0xA1 -> {
                    val bitString = readDerTlv(field.value, 0)
                    if (bitString.tag != 0x03 || bitString.value.isEmpty() ||
                        bitString.value[0].toInt() != 0
                    ) {
                        throw SshKeyParseException(
                            SshKeyImportError.InvalidKey("malformed EC public key"),
                        )
                    }
                    pointBytes = bitString.value.copyOfRange(1, bitString.value.size)
                }
            }
        }
        if (curveName != "secp256r1") {
            val curve = curveName ?: throw SshKeyParseException(
                SshKeyImportError.InvalidKey("missing EC curve parameters"),
            )
            throw SshKeyParseException(SshKeyImportError.UnsupportedEcdsaCurve(curve))
        }
        val scalarBytes = fields[1].value
        if (scalarBytes.isEmpty()) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("empty EC private scalar"))
        }
        val scalar = BigInteger(1, scalarBytes)
        val point = pointBytes?.let { decodeEcPoint(it) } ?: deriveEcPoint(scalar)
        return ecKeyPair(scalar, point)
    }

    private fun decodeOpenSshEcKeyPair(text: String, passphrase: String?): KeyPair? {
        val start = text.indexOf(OPENSSH_HEADER)
        val end = text.indexOf(OPENSSH_FOOTER, startIndex = start + OPENSSH_HEADER.length)
        if (start < 0 || end < 0) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed OpenSSH key"))
        }
        val base64 = text.substring(start + OPENSSH_HEADER.length, end)
            .filterNot { it.isWhitespace() }
        val data = try {
            Base64.getDecoder().decode(base64)
        } catch (e: IllegalArgumentException) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed OpenSSH key"))
        }
        val buffer = ByteBuffer.wrap(data)
        val magic = ByteArray(OPENSSH_MAGIC.length)
        if (data.size < magic.size + 8) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed OpenSSH key"))
        }
        buffer.get(magic)
        if (!magic.contentEquals(OPENSSH_MAGIC.toByteArray(Charsets.US_ASCII))) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed OpenSSH key"))
        }
        val cipherName = String(readSshBytes(buffer), Charsets.US_ASCII)
        val kdfName = String(readSshBytes(buffer), Charsets.US_ASCII)
        val kdfOptions = readSshBytes(buffer)
        if (buffer.remaining() < 4) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed OpenSSH key"))
        }
        val keyCount = buffer.int
        if (keyCount != 1) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("unsupported OpenSSH key count"))
        }
        val publicBlob = readSshBytes(buffer)
        val privateSection = readSshBytes(buffer)
        val publicType = String(readSshBytes(ByteBuffer.wrap(publicBlob)), Charsets.US_ASCII)
        if (!publicType.startsWith("ecdsa-sha2-")) return null
        val curveFromType = publicType.removePrefix("ecdsa-sha2-")
        when (curveFromType) {
            "nistp256" -> Unit
            "nistp384" -> throw SshKeyParseException(
                SshKeyImportError.UnsupportedEcdsaCurve("nistp384"),
            )
            "nistp521" -> throw SshKeyParseException(
                SshKeyImportError.UnsupportedEcdsaCurve("nistp521"),
            )
            else -> throw SshKeyParseException(
                SshKeyImportError.UnsupportedEcdsaCurve(curveFromType),
            )
        }
        val plainSection = if (cipherName == "none") {
            privateSection
        } else {
            decryptOpenSshSection(
                cipherName,
                kdfName,
                kdfOptions,
                privateSection,
                passphrase ?: throw SshKeyParseException(SshKeyImportError.PassphraseRequired),
            )
        }
        val section = ByteBuffer.wrap(plainSection)
        if (section.remaining() < 8) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed OpenSSH key"))
        }
        val check1 = section.int
        val check2 = section.int
        if (check1 != check2) {
            throw SshKeyParseException(
                if (cipherName != "none") {
                    SshKeyImportError.WrongPassphrase
                } else {
                    SshKeyImportError.InvalidKey("malformed OpenSSH key")
                },
            )
        }
        val keyType = String(readSshBytes(section), Charsets.US_ASCII)
        if (keyType != publicType) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed OpenSSH key"))
        }
        val curve = String(readSshBytes(section), Charsets.US_ASCII)
        if (curve != "nistp256") {
            throw SshKeyParseException(SshKeyImportError.UnsupportedEcdsaCurve(curve))
        }
        val pointBytes = readSshBytes(section)
        val scalarBytes = readSshBytes(section)
        if (scalarBytes.isEmpty()) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("empty EC private scalar"))
        }
        readSshBytes(section) // comment
        val scalar = BigInteger(1, scalarBytes)
        val point = decodeEcPoint(pointBytes)
        return ecKeyPair(scalar, point)
    }

    private fun decryptOpenSshSection(
        cipherName: String,
        kdfName: String,
        kdfOptions: ByteArray,
        privateSection: ByteArray,
        passphrase: String,
    ): ByteArray {
        if (kdfName != "bcrypt") {
            throw SshKeyParseException(
                SshKeyImportError.InvalidKey("unsupported OpenSSH KDF: $kdfName"),
            )
        }
        val options = ByteBuffer.wrap(kdfOptions)
        val salt = readSshBytes(options)
        if (options.remaining() < 4) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed OpenSSH KDF options"))
        }
        val rounds = options.int
        if (rounds <= 0) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("invalid OpenSSH KDF rounds"))
        }
        val (transformation, keyLength) = when (cipherName.lowercase()) {
            "aes256-ctr" -> "AES/CTR/NoPadding" to 32
            "aes128-ctr" -> "AES/CTR/NoPadding" to 16
            "aes256-cbc" -> "AES/CBC/NoPadding" to 32
            "aes128-cbc" -> "AES/CBC/NoPadding" to 16
            else -> throw SshKeyParseException(
                SshKeyImportError.InvalidKey("unsupported OpenSSH cipher: $cipherName"),
            )
        }
        val derived = BCrypt.pbkdfGenerate(
            passphrase.toByteArray(Charsets.UTF_8),
            salt,
            rounds,
            keyLength + 16,
        )
        val cipher = Cipher.getInstance(transformation)
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(derived, 0, keyLength, "AES"),
            IvParameterSpec(derived, keyLength, 16),
        )
        return try {
            cipher.doFinal(privateSection)
        } catch (e: Exception) {
            throw SshKeyParseException(SshKeyImportError.WrongPassphrase)
        }
    }

    private fun decryptLegacyPem(text: String, passphrase: String): ByteArray {
        var cipherName: String? = null
        var ivHex: String? = null
        val body = StringBuilder()
        var inBody = false
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.startsWith("-----BEGIN ")) {
                inBody = true
                continue
            }
            if (line.startsWith("-----END ")) break
            if (!inBody || line.isEmpty()) continue
            if (line.contains(":")) {
                if (line.startsWith("DEK-Info:", ignoreCase = true)) {
                    val parts = line.substringAfter("DEK-Info:").trim().split(",")
                    if (parts.size == 2) {
                        cipherName = parts[0].trim()
                        ivHex = parts[1].trim()
                    }
                }
                continue
            }
            body.append(line)
        }
        val cipherText = try {
            Base64.getDecoder().decode(body.toString())
        } catch (e: IllegalArgumentException) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed PEM"))
        }
        val iv = try {
            hexToBytes(ivHex ?: throw SshKeyParseException(
                SshKeyImportError.InvalidKey("missing PEM DEK-Info"),
            ))
        } catch (e: SshKeyParseException) {
            throw e
        } catch (e: Exception) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed PEM DEK-Info"))
        }
        val (transformation, keyLength) = when ((cipherName ?: "").uppercase()) {
            "AES-128-CBC" -> "AES/CBC/NoPadding" to 16
            "AES-192-CBC" -> "AES/CBC/NoPadding" to 24
            "AES-256-CBC" -> "AES/CBC/NoPadding" to 32
            else -> throw SshKeyParseException(
                SshKeyImportError.InvalidKey("unsupported PEM cipher: ${cipherName.orEmpty()}"),
            )
        }
        if (iv.size != 16) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("invalid PEM IV"))
        }
        val key = evpBytesToKeyMd5(
            passphrase.toByteArray(Charsets.UTF_8),
            iv.copyOfRange(0, 8),
            keyLength,
        )
        val cipher = Cipher.getInstance(transformation)
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(key, "AES"),
            IvParameterSpec(iv),
        )
        val padded = try {
            cipher.doFinal(cipherText)
        } catch (e: Exception) {
            throw SshKeyParseException(SshKeyImportError.WrongPassphrase)
        }
        val pad = padded.lastOrNull()?.toInt()?.and(0xFF)
            ?: throw SshKeyParseException(SshKeyImportError.WrongPassphrase)
        if (pad < 1 || pad > 16 || pad > padded.size) {
            throw SshKeyParseException(SshKeyImportError.WrongPassphrase)
        }
        return padded.copyOfRange(0, padded.size - pad)
    }

    private fun evpBytesToKeyMd5(password: ByteArray, salt: ByteArray, keyLength: Int): ByteArray {
        val digest = MessageDigest.getInstance("MD5")
        var previous = ByteArray(0)
        val out = ByteArrayOutputStream()
        while (out.size() < keyLength) {
            digest.reset()
            digest.update(previous)
            digest.update(password)
            digest.update(salt)
            previous = digest.digest()
            out.write(previous)
        }
        return out.toByteArray().copyOf(keyLength)
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        if (clean.length % 2 != 0) throw IllegalArgumentException("odd hex")
        return ByteArray(clean.length / 2) { index ->
            clean.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
    }

    private fun readSshBytes(buffer: ByteBuffer): ByteArray {
        if (buffer.remaining() < 4) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed OpenSSH key"))
        }
        val length = buffer.int
        if (length < 0 || length > buffer.remaining()) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed OpenSSH key"))
        }
        val bytes = ByteArray(length)
        buffer.get(bytes)
        return bytes
    }

    /**
     * OpenSSH private-key writer implemented locally because sshlib 0.4.0's
     * writer references `java.security.interfaces.EdECPrivateKey` (missing on
     * Android 11) and casts RSA keys to RSAPrivateCrtKey (Conscrypt does not
     * always implement it).
     */
    private fun encodeOpenSshKeyPair(keyPair: KeyPair, passphrase: String?): String {
        val algorithm = classifyKeyPair(keyPair)
        val publicBlob = encodePublicBlob(keyPair, algorithm)
        val encrypted = passphrase != null
        val blockSize = if (encrypted) 16 else 8
        val privatePlain = buildOpenSshPrivateSection(keyPair, algorithm, blockSize)
        val cipherName: String
        val kdfName: String
        val kdfOptions: ByteArray
        val privateSection: ByteArray
        if (passphrase != null) {
            cipherName = "aes256-ctr"
            kdfName = "bcrypt"
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val rounds = 16
            val derived = BCrypt.pbkdfGenerate(
                passphrase.toByteArray(Charsets.UTF_8),
                salt,
                rounds,
                48,
            )
            val cipher = Cipher.getInstance("AES/CTR/NoPadding")
            cipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(derived, 0, 32, "AES"),
                IvParameterSpec(derived, 32, 16),
            )
            privateSection = cipher.doFinal(privatePlain)
            kdfOptions = sshString(salt) + uint32(rounds)
        } else {
            cipherName = "none"
            kdfName = "none"
            kdfOptions = ByteArray(0)
            privateSection = privatePlain
        }
        val out = ByteArrayOutputStream()
        out.write(OPENSSH_MAGIC.toByteArray(Charsets.US_ASCII))
        out.write(sshString(cipherName.toByteArray(Charsets.US_ASCII)))
        out.write(sshString(kdfName.toByteArray(Charsets.US_ASCII)))
        out.write(sshString(kdfOptions))
        out.write(uint32(1))
        out.write(sshString(publicBlob))
        out.write(sshString(privateSection))
        val body = Base64.getMimeEncoder(70, "\n".toByteArray()).encodeToString(out.toByteArray())
        return "$OPENSSH_HEADER\n$body\n$OPENSSH_FOOTER\n"
    }

    private fun buildOpenSshPrivateSection(
        keyPair: KeyPair,
        algorithm: SshKeyAlgorithm,
        blockSize: Int,
    ): ByteArray {
        val checkInt = SecureRandom().nextInt()
        val out = ByteArrayOutputStream()
        out.write(uint32(checkInt))
        out.write(uint32(checkInt))
        out.write(sshString(algorithm.keyType.toByteArray(Charsets.US_ASCII)))
        when (algorithm) {
            SshKeyAlgorithm.ED25519 -> {
                val publicRaw = rawEd25519Public(keyPair.public)
                val seed = rawEd25519Seed(keyPair.private)
                out.write(sshString(publicRaw))
                out.write(sshString(seed + publicRaw))
            }
            SshKeyAlgorithm.ECDSA_P256 -> {
                val ecPublic = keyPair.public as? ECPublicKey
                    ?: throw SshKeyParseException(
                        SshKeyImportError.InvalidKey("ECDSA public key expected"),
                    )
                val ecPrivate = keyPair.private as? ECPrivateKey
                    ?: throw SshKeyParseException(
                        SshKeyImportError.InvalidKey("ECDSA private key expected"),
                    )
                out.write(sshString("nistp256".toByteArray(Charsets.US_ASCII)))
                out.write(sshString(ecPoint(ecPublic, 32)))
                out.write(sshMpint(ecPrivate.s))
            }
            SshKeyAlgorithm.RSA -> {
                val rsaPublic = keyPair.public as? RSAPublicKey
                    ?: throw SshKeyParseException(
                        SshKeyImportError.InvalidKey("RSA public key expected"),
                    )
                val crt = rsaCrtParts(keyPair.private)
                out.write(sshMpint(crt.modulus ?: rsaPublic.modulus))
                out.write(sshMpint(crt.publicExponent ?: rsaPublic.publicExponent))
                out.write(sshMpint(crt.privateExponent))
                out.write(sshMpint(crt.crtCoefficient))
                out.write(sshMpint(crt.primeP))
                out.write(sshMpint(crt.primeQ))
            }
        }
        out.write(sshString(ByteArray(0)))
        val pad = (blockSize - (out.size() % blockSize)) % blockSize
        for (i in 1..pad) out.write(i and 0xFF)
        return out.toByteArray()
    }

    private fun sshMpint(value: BigInteger): ByteArray =
        if (value.signum() == 0) {
            sshString(ByteArray(0))
        } else {
            sshString(value.toByteArray())
        }

    private fun uint32(value: Int): ByteArray = byteArrayOf(
        (value ushr 24).toByte(),
        (value ushr 16).toByte(),
        (value ushr 8).toByte(),
        value.toByte(),
    )

    private fun classifyKeyPair(keyPair: KeyPair): SshKeyAlgorithm {
        val publicKey = keyPair.public
        return when (publicKey) {
            is RSAPublicKey -> {
                val bits = publicKey.modulus.bitLength()
                if (bits < 2048) {
                    throw SshKeyParseException(SshKeyImportError.RsaTooSmall(bits))
                }
                if (bits !in ACCEPTED_RSA_BITS) {
                    throw SshKeyParseException(SshKeyImportError.UnsupportedRsaSize(bits))
                }
                SshKeyAlgorithm.RSA
            }
            is ECPublicKey -> {
                val bits = publicKey.params.order.bitLength()
                when (bits) {
                    256 -> SshKeyAlgorithm.ECDSA_P256
                    384 -> throw SshKeyParseException(
                        SshKeyImportError.UnsupportedEcdsaCurve("nistp384"),
                    )
                    521 -> throw SshKeyParseException(
                        SshKeyImportError.UnsupportedEcdsaCurve("nistp521"),
                    )
                    else -> throw SshKeyParseException(
                        SshKeyImportError.UnsupportedEcdsaCurve("ec$bits"),
                    )
                }
            }
            else -> {
                val name = publicKey.algorithm.orEmpty()
                if (isEd25519PublicKey(publicKey)) {
                    SshKeyAlgorithm.ED25519
                } else {
                    throw SshKeyParseException(
                        SshKeyImportError.UnsupportedKeyType(displayKeyTypeName(name)),
                    )
                }
            }
        }
    }

    /**
     * Providers disagree on Ed25519's [java.security.PublicKey.getAlgorithm]
     * name: the JVM returns "Ed25519"/"EdDSA", while BouncyCastle on Android
     * returns the OID string "1.3.101.112". Identify Ed25519 by the X.509
     * SubjectPublicKeyInfo prefix first so classification never depends on the
     * provider's naming, then fall back to the accepted names/OID.
     */
    private fun isEd25519PublicKey(publicKey: java.security.PublicKey): Boolean {
        val encoded = publicKey.encoded
        if (encoded != null && encoded.size >= ED25519_X509_PREFIX.size &&
            encoded.copyOfRange(0, ED25519_X509_PREFIX.size).contentEquals(ED25519_X509_PREFIX)
        ) {
            return true
        }
        val normalized = displayKeyTypeName(publicKey.algorithm.orEmpty())
        return normalized.equals("Ed25519", ignoreCase = true) ||
            normalized.equals("EdDSA", ignoreCase = true)
    }

    /** Replace a known algorithm OID string (optionally "OID."-prefixed) with its name. */
    internal fun displayKeyTypeName(keyType: String): String {
        val trimmed = keyType.trim()
        val oid = if (trimmed.startsWith("OID.", ignoreCase = true)) {
            trimmed.substring(4)
        } else {
            trimmed
        }
        return KNOWN_KEY_OIDS[oid] ?: trimmed
    }

    private fun encodePublicBlob(keyPair: KeyPair, algorithm: SshKeyAlgorithm): ByteArray {
        val publicKey = keyPair.public
        return when (algorithm) {
            SshKeyAlgorithm.ED25519 -> {
                val encoded = publicKey.encoded
                    ?: throw SshKeyParseException(
                        SshKeyImportError.InvalidKey("Ed25519 public key has no encoding"),
                    )
                if (encoded.size < ED25519_RAW_BYTES) {
                    throw SshKeyParseException(
                        SshKeyImportError.InvalidKey("Ed25519 public key encoding is too short"),
                    )
                }
                val raw = encoded.copyOfRange(encoded.size - ED25519_RAW_BYTES, encoded.size)
                sshString(algorithm.keyType.toByteArray(Charsets.US_ASCII)) + sshString(raw)
            }
            SshKeyAlgorithm.ECDSA_P256 -> {
                val ec = publicKey as? ECPublicKey
                    ?: throw SshKeyParseException(
                        SshKeyImportError.InvalidKey("ECDSA public key expected"),
                    )
                val point = ecPoint(ec, 32)
                sshString(algorithm.keyType.toByteArray(Charsets.US_ASCII)) +
                    sshString("nistp256".toByteArray(Charsets.US_ASCII)) +
                    sshString(point)
            }
            SshKeyAlgorithm.RSA -> {
                val rsa = publicKey as? RSAPublicKey
                    ?: throw SshKeyParseException(
                        SshKeyImportError.InvalidKey("RSA public key expected"),
                    )
                sshString(algorithm.keyType.toByteArray(Charsets.US_ASCII)) +
                    sshString(rsa.publicExponent.toByteArray()) +
                    sshString(rsa.modulus.toByteArray())
            }
        }
    }

    private fun ecPoint(key: ECPublicKey, coordinateBytes: Int): ByteArray {
        val x = fixedUnsigned(key.w.affineX, coordinateBytes)
        val y = fixedUnsigned(key.w.affineY, coordinateBytes)
        return byteArrayOf(0x04) + x + y
    }

    private fun fixedUnsigned(value: BigInteger, length: Int): ByteArray {
        val bytes = value.toByteArray()
        val unsigned = if (bytes.size > 1 && bytes[0] == 0.toByte()) {
            bytes.copyOfRange(1, bytes.size)
        } else {
            bytes
        }
        if (unsigned.size > length) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("EC coordinate too large"))
        }
        val out = ByteArray(length)
        unsigned.copyInto(out, length - unsigned.size)
        return out
    }

    private fun sshString(bytes: ByteArray): ByteArray {
        val length = bytes.size
        return byteArrayOf(
            (length ushr 24).toByte(),
            (length ushr 16).toByte(),
            (length ushr 8).toByte(),
            length.toByte(),
        ) + bytes
    }

    private fun isEncryptedInput(normalized: String): Boolean = when {
        normalized.startsWith(OPENSSH_HEADER) -> openSshCipherName(normalized) != "none"
        normalized.startsWith("-----BEGIN ENCRYPTED PRIVATE KEY-----") -> true
        normalized.startsWith("-----BEGIN RSA PRIVATE KEY-----") ||
            normalized.startsWith("-----BEGIN EC PRIVATE KEY-----") -> legacyPemEncrypted(normalized)
        normalized.startsWith("-----BEGIN PRIVATE KEY-----") -> false
        else -> throw SshKeyParseException(SshKeyImportError.NotPrivateKey)
    }

    private fun legacyPemEncrypted(text: String): Boolean =
        text.lineSequence()
            .take(10)
            .any { line ->
                val trimmed = line.trim()
                trimmed.startsWith("Proc-Type:", ignoreCase = true) &&
                    trimmed.contains("ENCRYPTED", ignoreCase = true)
            }

    private fun openSshCipherName(text: String): String {
        val start = text.indexOf(OPENSSH_HEADER)
        val end = text.indexOf(OPENSSH_FOOTER, startIndex = start + OPENSSH_HEADER.length)
        if (start < 0 || end < 0) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed OpenSSH key"))
        }
        val base64 = text.substring(start + OPENSSH_HEADER.length, end)
            .filterNot { it.isWhitespace() }
        val data = try {
            Base64.getDecoder().decode(base64)
        } catch (e: IllegalArgumentException) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed OpenSSH key"))
        }
        val buffer = ByteBuffer.wrap(data)
        val magic = ByteArray(OPENSSH_MAGIC.length)
        if (data.size < magic.size + 8) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed OpenSSH key"))
        }
        buffer.get(magic)
        if (!magic.contentEquals(OPENSSH_MAGIC.toByteArray(Charsets.US_ASCII))) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed OpenSSH key"))
        }
        val cipherName = readSshString(buffer)
        readSshString(buffer) // kdf name
        return cipherName
    }

    private fun readSshString(buffer: ByteBuffer): String {
        if (buffer.remaining() < 4) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed OpenSSH key"))
        }
        val length = buffer.int
        if (length < 0 || length > buffer.remaining()) {
            throw SshKeyParseException(SshKeyImportError.InvalidKey("malformed OpenSSH key"))
        }
        val bytes = ByteArray(length)
        buffer.get(bytes)
        return String(bytes, Charsets.US_ASCII)
    }

    private fun classifyException(e: Throwable, encrypted: Boolean): SshKeyImportError {
        val message = e.message.orEmpty()
        CERT_KEY_TYPE.find(message)?.value?.let {
            return SshKeyImportError.UnsupportedCertificate(it)
        }
        if (message.contains("Unsupported key type", ignoreCase = true)) {
            val keyType = message.substringAfter("Unsupported key type")
                .trim()
                .trim(':', ' ', '\'', '"')
            return classifyUnsupportedKeyType(keyType)
        }
        if (message.contains("ecdsa-sha2-nistp384", ignoreCase = true)) {
            return SshKeyImportError.UnsupportedEcdsaCurve("nistp384")
        }
        if (message.contains("ecdsa-sha2-nistp521", ignoreCase = true)) {
            return SshKeyImportError.UnsupportedEcdsaCurve("nistp521")
        }
        if (encrypted) {
            if (message.contains("Unsupported", ignoreCase = true)) {
                return SshKeyImportError.InvalidKey(message.ifBlank { null })
            }
            return SshKeyImportError.WrongPassphrase
        }
        if (message.contains("Unrecognized private key format", ignoreCase = true)) {
            return SshKeyImportError.NotPrivateKey
        }
        if (message.contains("encrypted", ignoreCase = true) &&
            message.contains("passphrase", ignoreCase = true)
        ) {
            return SshKeyImportError.PassphraseRequired
        }
        return SshKeyImportError.InvalidKey(message.ifBlank { null })
    }

    internal fun classifyUnsupportedKeyType(keyType: String): SshKeyImportError = when {
        keyType.endsWith("-cert-v01@openssh.com") ->
            SshKeyImportError.UnsupportedCertificate(keyType)
        keyType.startsWith("ecdsa-sha2-") ->
            SshKeyImportError.UnsupportedEcdsaCurve(keyType.removePrefix("ecdsa-sha2-"))
        else -> SshKeyImportError.UnsupportedKeyType(displayKeyTypeName(keyType))
    }
}
