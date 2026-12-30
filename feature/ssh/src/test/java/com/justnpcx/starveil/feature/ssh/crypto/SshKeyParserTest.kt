package com.justnpcx.starveil.feature.ssh.crypto

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.security.KeyFactorySpi
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.Provider
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Security
import java.security.spec.ECGenParameterSpec
import java.security.spec.KeySpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import java.util.Base64
import org.connectbot.sshlib.SshKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class SshKeyParserTest {

    companion object {
        private val ed25519: KeyPair by lazy { generateEd25519() }
        private val ec256: KeyPair by lazy { generateEc("secp256r1") }
        private val ec384: KeyPair by lazy { generateEc("secp384r1") }
        private val ec521: KeyPair by lazy { generateEc("secp521r1") }
        private val rsa1024: KeyPair by lazy { generateRsa(1024) }
        private val rsa2048: KeyPair by lazy { generateRsa(2048) }
        private val rsa3072: KeyPair by lazy { generateRsa(3072) }
        private val rsa4096: KeyPair by lazy { generateRsa(4096) }

        @BeforeClass
        @JvmStatic
        fun setUp() {
            SshKeys.ensureEd25519Support()
        }

        private fun generateEd25519(): KeyPair {
            SshKeys.ensureEd25519Support()
            return KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
        }

        private fun generateEc(curve: String): KeyPair =
            KeyPairGenerator.getInstance("EC").apply {
                initialize(ECGenParameterSpec(curve), SecureRandom())
            }.generateKeyPair()

        private fun generateRsa(bits: Int): KeyPair =
            KeyPairGenerator.getInstance("RSA").apply {
                initialize(bits, SecureRandom())
            }.generateKeyPair()
    }

    private fun openSsh(pair: KeyPair, passphrase: String? = null): ByteArray =
        SshKeys.encodeOpenSshPrivateKey(pair, passphrase).toByteArray(Charsets.UTF_8)

    private fun pem(pair: KeyPair, passphrase: String? = null): ByteArray =
        SshKeys.encodePemPrivateKey(pair, passphrase).toByteArray(Charsets.UTF_8)

    private fun pkcs8Pem(der: ByteArray, header: String = "PRIVATE KEY"): ByteArray {
        val body = Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(der)
        return "-----BEGIN $header-----\n$body\n-----END $header-----\n"
            .toByteArray(Charsets.UTF_8)
    }

    private fun success(result: SshKeyImportResult): SshKeyImportResult.Success {
        assertTrue("expected success, got $result", result is SshKeyImportResult.Success)
        return result as SshKeyImportResult.Success
    }

    private fun failure(result: SshKeyImportResult): SshKeyImportError {
        assertTrue("expected failure, got $result", result is SshKeyImportResult.Failure)
        return (result as SshKeyImportResult.Failure).error
    }

    private fun fingerprintOfPublicKey(publicKey: String): String {
        val blob = Base64.getDecoder().decode(publicKey.substringAfter(' '))
        return SshKeyParser.fingerprint(blob)
    }

    private fun derTlv(tag: Int, content: ByteArray): ByteArray {
        val length = if (content.size < 0x80) {
            byteArrayOf(content.size.toByte())
        } else if (content.size < 0x100) {
            byteArrayOf(0x81.toByte(), content.size.toByte())
        } else {
            byteArrayOf(0x82.toByte(), (content.size shr 8).toByte(), content.size.toByte())
        }
        return byteArrayOf(tag.toByte()) + length + content
    }

    private fun derSeq(vararg parts: ByteArray): ByteArray =
        derTlv(0x30, parts.reduceOrNull { a, b -> a + b } ?: ByteArray(0))

    private fun derInt(value: Int): ByteArray {
        val bytes = java.math.BigInteger.valueOf(value.toLong()).toByteArray()
        return derTlv(0x02, bytes)
    }

    private fun derOctet(bytes: ByteArray): ByteArray = derTlv(0x04, bytes)

    private fun derOid(bytes: ByteArray): ByteArray = derTlv(0x06, bytes)

    private fun encryptedPkcs8Pem(
        plainDer: ByteArray,
        passphrase: String,
        iterations: Int = 2048,
    ): ByteArray {
        val salt = ByteArray(16) { (it + 1).toByte() }
        val iv = ByteArray(16) { (it + 17).toByte() }
        val derived = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(passphrase.toCharArray(), salt, iterations, 256))
            .encoded
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(derived, "AES"), IvParameterSpec(iv))
        val encrypted = cipher.doFinal(plainDer)
        val pbkdf2 = derSeq(
            derOid(byteArrayOf(0x2a, 0x86.toByte(), 0x48, 0x86.toByte(), 0xf7.toByte(), 0x0d, 0x01, 0x05, 0x0c)),
            derSeq(
                derOctet(salt),
                derInt(iterations),
                derInt(32),
                derSeq(
                    derOid(byteArrayOf(0x2a, 0x86.toByte(), 0x48, 0x86.toByte(), 0xf7.toByte(), 0x0d, 0x02, 0x09)),
                    derTlv(0x05, ByteArray(0)),
                ),
            ),
        )
        val aes = derSeq(
            derOid(byteArrayOf(0x60, 0x86.toByte(), 0x48, 0x01, 0x65, 0x03, 0x04, 0x01, 0x2a)),
            derOctet(iv),
        )
        val pbes2Params = derSeq(pbkdf2, aes)
        val algorithmIdentifier = derSeq(
            derOid(byteArrayOf(0x2a, 0x86.toByte(), 0x48, 0x86.toByte(), 0xf7.toByte(), 0x0d, 0x01, 0x05, 0x0d)),
            pbes2Params,
        )
        val encryptedInfo = derSeq(algorithmIdentifier, derOctet(encrypted))
        return pkcs8Pem(encryptedInfo, "ENCRYPTED PRIVATE KEY")
    }

    @Test
    fun `generates ed25519 key and parses its pkcs8 pem back`() {
        val generated = SshKeyParser.generate(SshKeyAlgorithm.ED25519)
        assertEquals("ed25519", generated.algorithm)
        assertTrue(generated.publicKey.startsWith("ssh-ed25519 "))
        assertTrue(generated.fingerprint.startsWith("SHA256:"))
        assertTrue(generated.privateKeyPkcs8.isNotEmpty())

        val parsed = success(
            SshKeyParser.parsePrivateKey(SshKeyParser.privatePem(generated.privateKeyPkcs8).toByteArray()),
        )
        assertEquals("ed25519", parsed.algorithm)
        assertEquals(generated.publicKey, parsed.publicKey)
        assertEquals(generated.fingerprint, parsed.fingerprint)
        assertFalse(parsed.privateEncrypted)
    }

    @Test
    fun `generates ecdsa p256 key and parses its pkcs8 pem back`() {
        val generated = SshKeyParser.generate(SshKeyAlgorithm.ECDSA_P256)
        assertEquals("ecdsa-p256", generated.algorithm)
        assertTrue(generated.publicKey.startsWith("ecdsa-sha2-nistp256 "))
        assertEquals(generated.fingerprint, fingerprintOfPublicKey(generated.publicKey))

        val parsed = success(
            SshKeyParser.parsePrivateKey(SshKeyParser.privatePem(generated.privateKeyPkcs8).toByteArray()),
        )
        assertEquals("ecdsa-p256", parsed.algorithm)
        assertEquals(generated.publicKey, parsed.publicKey)
        assertEquals(generated.fingerprint, parsed.fingerprint)
        assertFalse(parsed.privateEncrypted)
    }

    @Test
    fun `rsa generation is not offered`() {
        assertThrows(IllegalArgumentException::class.java) {
            SshKeyParser.generate(SshKeyAlgorithm.RSA)
        }
    }

    @Test
    fun `imports unencrypted openssh keys for ed25519 ecdsa and rsa`() {
        val cases = listOf(
            Triple(ed25519, "ed25519", "ssh-ed25519"),
            Triple(ec256, "ecdsa-p256", "ecdsa-sha2-nistp256"),
            Triple(rsa2048, "rsa", "ssh-rsa"),
            Triple(rsa3072, "rsa", "ssh-rsa"),
            Triple(rsa4096, "rsa", "ssh-rsa"),
        )
        for ((pair, algorithm, keyType) in cases) {
            val blob = openSsh(pair)
            val parsed = success(SshKeyParser.parsePrivateKey(blob))
            assertEquals(algorithm, parsed.algorithm)
            assertTrue(parsed.publicKey.startsWith("$keyType "))
            assertTrue(parsed.fingerprint.startsWith("SHA256:"))
            assertEquals(parsed.fingerprint, fingerprintOfPublicKey(parsed.publicKey))
            assertFalse(parsed.privateEncrypted)
            assertTrue(parsed.privateBlob.contentEquals(blob))
        }
    }

    @Test
    fun `rsa public key is presented in ssh-rsa format regardless of signature algorithm`() {
        val parsed = success(SshKeyParser.parsePrivateKey(openSsh(rsa2048)))
        assertTrue(parsed.publicKey.startsWith("ssh-rsa "))
        assertFalse(parsed.publicKey.contains("rsa-sha2"))
    }

    @Test
    fun `imports unencrypted pem pkcs1 sec1 and pkcs8 keys`() {
        val rsaPkcs1 = pem(rsa2048)
        assertTrue(String(rsaPkcs1).startsWith("-----BEGIN RSA PRIVATE KEY-----"))
        assertEquals("rsa", success(SshKeyParser.parsePrivateKey(rsaPkcs1)).algorithm)

        val ecSec1 = pem(ec256)
        assertTrue(String(ecSec1).startsWith("-----BEGIN EC PRIVATE KEY-----"))
        assertEquals("ecdsa-p256", success(SshKeyParser.parsePrivateKey(ecSec1)).algorithm)

        val edPkcs8 = pem(ed25519)
        assertTrue(String(edPkcs8).startsWith("-----BEGIN PRIVATE KEY-----"))
        assertEquals("ed25519", success(SshKeyParser.parsePrivateKey(edPkcs8)).algorithm)

        val rsaPkcs8 = pkcs8Pem(rsa2048.private.encoded)
        val parsedRsa = success(SshKeyParser.parsePrivateKey(rsaPkcs8))
        assertEquals("rsa", parsedRsa.algorithm)
        assertTrue(parsedRsa.publicKey.startsWith("ssh-rsa "))

        val ecPkcs8 = pkcs8Pem(ec256.private.encoded)
        val parsedEc = success(SshKeyParser.parsePrivateKey(ecPkcs8))
        assertEquals("ecdsa-p256", parsedEc.algorithm)
        assertTrue(parsedEc.publicKey.startsWith("ecdsa-sha2-nistp256 "))
    }

    @Test
    fun `imports encrypted openssh key and keeps the original encrypted blob`() {
        val blob = openSsh(ed25519, "open-pass")
        assertEquals(
            SshKeyImportError.PassphraseRequired,
            failure(SshKeyParser.parsePrivateKey(blob)),
        )
        assertEquals(
            SshKeyImportError.WrongPassphrase,
            failure(SshKeyParser.parsePrivateKey(blob, "wrong-pass")),
        )

        val parsed = success(SshKeyParser.parsePrivateKey(blob, "open-pass"))
        assertEquals("ed25519", parsed.algorithm)
        assertTrue(parsed.privateEncrypted)
        assertTrue(parsed.privateBlob.contentEquals(blob))
        assertFalse(String(parsed.privateBlob, Charsets.UTF_8).contains("BEGIN PRIVATE KEY"))
    }

    @Test
    fun `imports encrypted rsa and ecdsa openssh keys`() {
        val rsaBlob = openSsh(rsa2048, "rsa-pass")
        val rsa = success(SshKeyParser.parsePrivateKey(rsaBlob, "rsa-pass"))
        assertEquals("rsa", rsa.algorithm)
        assertTrue(rsa.publicKey.startsWith("ssh-rsa "))
        assertTrue(rsa.privateEncrypted)
        assertTrue(rsa.privateBlob.contentEquals(rsaBlob))

        val ecBlob = openSsh(ec256, "ec-pass")
        val ec = success(SshKeyParser.parsePrivateKey(ecBlob, "ec-pass"))
        assertEquals("ecdsa-p256", ec.algorithm)
        assertTrue(ec.privateEncrypted)
        assertTrue(ec.privateBlob.contentEquals(ecBlob))
    }

    @Test
    fun `imports legacy encrypted pem and encrypted pkcs8`() {
        val legacyRsa = pem(rsa2048, "legacy-pass")
        assertTrue(String(legacyRsa).contains("Proc-Type: 4,ENCRYPTED"))
        assertEquals(
            SshKeyImportError.PassphraseRequired,
            failure(SshKeyParser.parsePrivateKey(legacyRsa)),
        )
        assertEquals(
            SshKeyImportError.WrongPassphrase,
            failure(SshKeyParser.parsePrivateKey(legacyRsa, "wrong")),
        )
        val legacyParsed = success(SshKeyParser.parsePrivateKey(legacyRsa, "legacy-pass"))
        assertEquals("rsa", legacyParsed.algorithm)
        assertTrue(legacyParsed.privateEncrypted)
        assertTrue(legacyParsed.privateBlob.contentEquals(legacyRsa))

        val legacyEc = pem(ec256, "legacy-ec")
        assertEquals(
            "ecdsa-p256",
            success(SshKeyParser.parsePrivateKey(legacyEc, "legacy-ec")).algorithm,
        )

        val encryptedEd = pem(ed25519, "ed-pass")
        assertTrue(String(encryptedEd).startsWith("-----BEGIN ENCRYPTED PRIVATE KEY-----"))
        assertEquals(
            SshKeyImportError.PassphraseRequired,
            failure(SshKeyParser.parsePrivateKey(encryptedEd)),
        )
        assertEquals(
            SshKeyImportError.WrongPassphrase,
            failure(SshKeyParser.parsePrivateKey(encryptedEd, "wrong")),
        )
        val edParsed = success(SshKeyParser.parsePrivateKey(encryptedEd, "ed-pass"))
        assertEquals("ed25519", edParsed.algorithm)
        assertTrue(edParsed.privateEncrypted)
        assertTrue(edParsed.privateBlob.contentEquals(encryptedEd))
    }

    @Test
    fun `rejects rsa keys smaller than 2048 bits explicitly`() {
        val opensshError = failure(SshKeyParser.parsePrivateKey(openSsh(rsa1024)))
        assertEquals(SshKeyImportError.RsaTooSmall(1024), opensshError)

        val pemError = failure(SshKeyParser.parsePrivateKey(pem(rsa1024)))
        assertEquals(SshKeyImportError.RsaTooSmall(1024), pemError)
    }

    @Test
    fun `rejects ecdsa p384 and p521 explicitly instead of downgrading`() {
        assertEquals(
            SshKeyImportError.UnsupportedEcdsaCurve("nistp384"),
            failure(SshKeyParser.parsePrivateKey(openSsh(ec384))),
        )
        assertEquals(
            SshKeyImportError.UnsupportedEcdsaCurve("nistp521"),
            failure(SshKeyParser.parsePrivateKey(openSsh(ec521))),
        )
        assertEquals(
            SshKeyImportError.UnsupportedEcdsaCurve("nistp384"),
            failure(SshKeyParser.parsePrivateKey(pem(ec384))),
        )
    }

    @Test
    fun `rejects certificate keys and certificate pem explicitly`() {
        val certLine = "ssh-ed25519-cert-v01@openssh.com AAAAC3NzaC1lZDI1NTE5AAAAITestCert user@example"
        val certError = failure(SshKeyParser.parsePrivateKey(certLine.toByteArray()))
        assertEquals(
            SshKeyImportError.UnsupportedCertificate("ssh-ed25519-cert-v01@openssh.com"),
            certError,
        )

        val rsaCert = "ssh-rsa-cert-v01@openssh.com AAAAB3NzaC1yc2EAAAADAQABAAAA user@example"
        assertEquals(
            SshKeyImportError.UnsupportedCertificate("ssh-rsa-cert-v01@openssh.com"),
            failure(SshKeyParser.parsePrivateKey(rsaCert.toByteArray())),
        )

        val pemCert = "-----BEGIN CERTIFICATE-----\nAAAA\n-----END CERTIFICATE-----\n"
        assertEquals(
            SshKeyImportError.UnsupportedCertificate(null),
            failure(SshKeyParser.parsePrivateKey(pemCert.toByteArray())),
        )
    }

    @Test
    fun `rejects empty and non-private-key input`() {
        assertEquals(
            SshKeyImportError.Empty,
            failure(SshKeyParser.parsePrivateKey(ByteArray(0))),
        )
        assertEquals(
            SshKeyImportError.Empty,
            failure(SshKeyParser.parsePrivateKey("  \n\t ".toByteArray())),
        )
        assertEquals(
            SshKeyImportError.NotPrivateKey,
            failure(SshKeyParser.parsePrivateKey("not a key".toByteArray())),
        )
        val publicOnly = "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAITestKeyMaterial user@example"
        assertEquals(
            SshKeyImportError.NotPrivateKey,
            failure(SshKeyParser.parsePrivateKey(publicOnly.toByteArray())),
        )
        val corrupt = "-----BEGIN OPENSSH PRIVATE KEY-----\nAAAA\n-----END OPENSSH PRIVATE KEY-----\n"
        assertTrue(SshKeyParser.parsePrivateKey(corrupt.toByteArray()) is SshKeyImportResult.Failure)
    }

    @Test
    fun `reencrypts unencrypted and encrypted keys to openssh with a new passphrase`() {
        val source = openSsh(ec256)
        val exported = SshKeyParser.reEncryptToOpenSsh(source, null, "export-pass")
        assertTrue(exported.startsWith("-----BEGIN OPENSSH PRIVATE KEY-----"))
        assertEquals(
            SshKeyImportError.PassphraseRequired,
            failure(SshKeyParser.parsePrivateKey(exported.toByteArray())),
        )
        val original = success(SshKeyParser.parsePrivateKey(source))
        val reParsed = success(SshKeyParser.parsePrivateKey(exported.toByteArray(), "export-pass"))
        assertEquals(original.algorithm, reParsed.algorithm)
        assertEquals(original.publicKey, reParsed.publicKey)
        assertEquals(original.fingerprint, reParsed.fingerprint)
        assertTrue(reParsed.privateEncrypted)

        val encryptedSource = openSsh(ed25519, "old-pass")
        val reExported = SshKeyParser.reEncryptToOpenSsh(encryptedSource, "old-pass", "new-pass")
        assertFalse(reExported.toByteArray().contentEquals(encryptedSource))
        val fromNew = success(SshKeyParser.parsePrivateKey(reExported.toByteArray(), "new-pass"))
        assertEquals("ed25519", fromNew.algorithm)
        assertEquals(
            SshKeyImportError.WrongPassphrase,
            failure(SshKeyParser.parsePrivateKey(reExported.toByteArray(), "old-pass")),
        )

        val wrong = assertThrows(SshKeyParseException::class.java) {
            SshKeyParser.reEncryptToOpenSsh(encryptedSource, "wrong-pass", "new-pass")
        }
        assertEquals(SshKeyImportError.WrongPassphrase, wrong.error)

        assertThrows(IllegalArgumentException::class.java) {
            SshKeyParser.reEncryptToOpenSsh(source, null, "")
        }
    }

    @Test
    fun `authorized_keys line appends a trimmed comment`() {
        val key = "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAITestKeyMaterial"
        assertEquals(key, SshKeyParser.authorizedKeysLine(" $key ", null))
        assertEquals(key, SshKeyParser.authorizedKeysLine(key, "   "))
        assertEquals("$key laptop", SshKeyParser.authorizedKeysLine(key, " laptop "))
    }

    @Test
    fun `strips utf8 bom when parsing and storing`() {
        val source = "\uFEFF" + SshKeys.encodeOpenSshPrivateKey(ed25519, null)
        val parsed = success(SshKeyParser.parsePrivateKey(source.toByteArray(Charsets.UTF_8)))
        assertEquals("ed25519", parsed.algorithm)
        assertNotNull(parsed.publicKey)
        assertFalse(parsed.privateBlob.contentEquals(source.toByteArray(Charsets.UTF_8)))
        assertFalse(
            parsed.privateBlob.copyOfRange(0, 3).contentEquals(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())),
        )
    }

    @Test
    fun `imports and exports rsa pkcs8 with encrypted pkcs8 support`() {
        val rsaPkcs8 = pkcs8Pem(rsa2048.private.encoded)
        val original = success(SshKeyParser.parsePrivateKey(rsaPkcs8))
        assertEquals("rsa", original.algorithm)

        val encrypted = encryptedPkcs8Pem(rsa2048.private.encoded, "pkcs8-rsa-pass")
        assertEquals(
            SshKeyImportError.PassphraseRequired,
            failure(SshKeyParser.parsePrivateKey(encrypted)),
        )
        assertEquals(
            SshKeyImportError.WrongPassphrase,
            failure(SshKeyParser.parsePrivateKey(encrypted, "wrong")),
        )
        val parsedEncrypted = success(SshKeyParser.parsePrivateKey(encrypted, "pkcs8-rsa-pass"))
        assertEquals("rsa", parsedEncrypted.algorithm)
        assertEquals(original.publicKey, parsedEncrypted.publicKey)
        assertEquals(original.fingerprint, parsedEncrypted.fingerprint)
        assertTrue(parsedEncrypted.privateEncrypted)
        assertTrue(parsedEncrypted.privateBlob.contentEquals(encrypted))

        val exported = SshKeyParser.reEncryptToOpenSsh(rsaPkcs8, null, "rsa-export-pass")
        val reParsed = success(SshKeyParser.parsePrivateKey(exported.toByteArray(), "rsa-export-pass"))
        assertEquals("rsa", reParsed.algorithm)
        assertEquals(original.publicKey, reParsed.publicKey)
        assertEquals(original.fingerprint, reParsed.fingerprint)
        assertTrue(reParsed.privateEncrypted)
    }

    @Test
    fun `legacy 32-byte ed25519 seed still parses after pkcs8 wrapping`() {
        val seed = ByteArray(32) { (it + 3).toByte() }
        val pem = Ed25519Keys.privatePem(seed).toByteArray(Charsets.UTF_8)
        val parsed = success(SshKeyParser.parsePrivateKey(pem))
        assertEquals("ed25519", parsed.algorithm)
        assertTrue(parsed.publicKey.startsWith("ssh-ed25519 "))
    }

    @Test
    fun `imports ed25519 pkcs8 when provider reports oid algorithm name`() {
        val pemBytes = pem(ed25519)
        assertTrue(String(pemBytes).startsWith("-----BEGIN PRIVATE KEY-----"))
        val expected = success(SshKeyParser.parsePrivateKey(pemBytes))

        val provider = OidNamedEd25519Provider()
        Security.insertProviderAt(provider, 1)
        try {
            val parsed = success(SshKeyParser.parsePrivateKey(pemBytes))
            assertEquals("ed25519", parsed.algorithm)
            assertEquals(expected.publicKey, parsed.publicKey)
            assertEquals(expected.fingerprint, parsed.fingerprint)
            assertFalse(parsed.privateEncrypted)
            assertTrue(parsed.privateBlob.contentEquals(pemBytes))
        } finally {
            Security.removeProvider(provider.name)
        }
    }

    @Test
    fun `known key oids display algorithm names in import errors`() {
        assertEquals("Ed25519", SshKeyParser.displayKeyTypeName("1.3.101.112"))
        assertEquals("Ed25519", SshKeyParser.displayKeyTypeName("OID.1.3.101.112"))
        assertEquals("X25519", SshKeyParser.displayKeyTypeName("1.3.101.110"))
        assertEquals("RSA", SshKeyParser.displayKeyTypeName("1.2.840.113549.1.1.1"))
        assertEquals("unknown-type", SshKeyParser.displayKeyTypeName("unknown-type"))
        assertEquals(
            SshKeyImportError.UnsupportedKeyType("X25519"),
            SshKeyParser.classifyUnsupportedKeyType("1.3.101.110"),
        )
        assertEquals(
            SshKeyImportError.UnsupportedKeyType("Ed25519"),
            SshKeyParser.classifyUnsupportedKeyType("1.3.101.112"),
        )
    }
}

class OidNamedEd25519Provider : Provider(
    "OidNamedEd25519Test",
    1.0,
    "Test provider that reports Ed25519 algorithm as its OID string",
) {
    init {
        put("KeyFactory.Ed25519", OidNamedEd25519KeyFactory::class.java.name)
    }
}

class OidNamedEd25519KeyFactory : KeyFactorySpi() {
    override fun engineGeneratePublic(keySpec: KeySpec): PublicKey {
        val encoded = (keySpec as? X509EncodedKeySpec)?.encoded
            ?: throw java.security.spec.InvalidKeySpecException("X509EncodedKeySpec required")
        return object : PublicKey {
            override fun getAlgorithm(): String = "1.3.101.112"
            override fun getFormat(): String = "X.509"
            override fun getEncoded(): ByteArray = encoded
        }
    }

    override fun engineGeneratePrivate(keySpec: KeySpec): PrivateKey {
        val encoded = (keySpec as? PKCS8EncodedKeySpec)?.encoded
            ?: throw java.security.spec.InvalidKeySpecException("PKCS8EncodedKeySpec required")
        return object : PrivateKey {
            override fun getAlgorithm(): String = "1.3.101.112"
            override fun getFormat(): String = "PKCS#8"
            override fun getEncoded(): ByteArray = encoded
        }
    }

    override fun <T : KeySpec> engineGetKeySpec(key: java.security.Key, keySpec: Class<T>): T =
        throw UnsupportedOperationException("test provider")

    override fun engineTranslateKey(key: java.security.Key): java.security.Key =
        throw UnsupportedOperationException("test provider")
}
