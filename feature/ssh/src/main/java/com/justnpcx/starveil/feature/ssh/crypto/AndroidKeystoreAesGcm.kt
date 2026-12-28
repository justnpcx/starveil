package com.justnpcx.starveil.feature.ssh.crypto

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * AndroidKeyStore-backed AES-256-GCM operations for [EnvelopeKeyMaterialCipher].
 * Each key UUID has its own alias; aliases under `starveil.ssh.dek.auth.` are
 * generated with per-use user authentication (biometric or device credential).
 */
class AndroidKeystoreAesGcm : KeystoreAesGcm {

    override fun wrap(alias: String, plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey(alias, requireAuth = false))
        return cipher.iv + cipher.doFinal(plain)
    }

    override fun unwrap(alias: String, blob: ByteArray): ByteArray {
        require(blob.size > IV_LEN) { "wrapped secret is truncated" }
        val iv = blob.copyOfRange(0, IV_LEN)
        val ciphertext = blob.copyOfRange(IV_LEN, blob.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            getExistingKey(alias),
            GCMParameterSpec(TAG_BITS, iv),
        )
        return cipher.doFinal(ciphertext)
    }

    override fun newCipher(
        alias: String,
        encrypt: Boolean,
        requireAuth: Boolean,
        iv: ByteArray?,
    ): Cipher {
        val key = if (encrypt) {
            getOrCreateKey(alias, requireAuth)
        } else {
            getExistingKey(alias)
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        if (encrypt) {
            cipher.init(Cipher.ENCRYPT_MODE, key)
        } else {
            require(iv != null && iv.size == IV_LEN) { "auth decrypt requires a $IV_LEN-byte IV" }
            cipher.init(
                Cipher.DECRYPT_MODE,
                key,
                GCMParameterSpec(TAG_BITS, iv),
            )
        }
        return cipher
    }

    override fun delete(alias: String) {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (keyStore.containsAlias(alias)) {
            keyStore.deleteEntry(alias)
        }
    }

    private fun getExistingKey(alias: String): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return keyStore.getKey(alias, null) as? SecretKey
            ?: error("missing AndroidKeyStore key")
    }

    private fun getOrCreateKey(alias: String, requireAuth: Boolean): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE,
        )
        val builder = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_BITS)
        if (requireAuth) {
            builder.setUserAuthenticationRequired(true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setUserAuthenticationParameters(
                    0,
                    KeyProperties.AUTH_BIOMETRIC_STRONG or
                        KeyProperties.AUTH_DEVICE_CREDENTIAL,
                )
            } else {
                builder.setUserAuthenticationValidityDurationSeconds(-1)
            }
        }
        generator.init(builder.build())
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_BITS = 256
        const val IV_LEN = 12
        const val TAG_BITS = 128
    }
}
