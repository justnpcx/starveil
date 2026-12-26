package com.justnpcx.starveil.feature.ssh.crypto

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Supplies the SQLCipher passphrase for `starveil-ssh.db`.
 *
 * Same form as the main database's store, kept inside :feature:ssh so the
 * feature never references core:data internals. 32 random bytes, wrapped with
 * an AES-256-GCM AndroidKeyStore key, stored as ciphertext in app-private
 * files. Verify-first: an existing blob must decrypt before it is returned; a
 * corrupt blob throws rather than silently replacing the key (which would
 * orphan the database).
 */
class SshKeystoreSecretStore(
    private val context: Context,
    private val alias: String = KEY_ALIAS,
    private val file: File = File(context.filesDir, FILE_NAME),
) {
    @Synchronized
    fun getOrCreatePassphrase(): ByteArray {
        if (file.exists()) {
            return unwrap(file.readBytes())
        }
        val fresh = ByteArray(PASSPHRASE_LEN).also { SecureRandom().nextBytes(it) }
        file.writeBytes(wrap(fresh))
        return fresh
    }

    @Synchronized
    fun reset() {
        file.delete()
    }

    private fun wrap(secret: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKeystoreKey())
        return cipher.iv + cipher.doFinal(secret)
    }

    private fun unwrap(blob: ByteArray): ByteArray {
        require(blob.size > IV_LEN) { "wrapped ssh passphrase is truncated" }
        val iv = blob.copyOfRange(0, IV_LEN)
        val ciphertext = blob.copyOfRange(IV_LEN, blob.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKeystoreKey(), GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(ciphertext)
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_ALIAS = "starveil.ssh.db.passphrase.key"
        const val FILE_NAME = "starveil.ssh.db.passphrase"
        const val PASSPHRASE_LEN = 32
        const val IV_LEN = 12
        const val TAG_BITS = 128
    }
}
