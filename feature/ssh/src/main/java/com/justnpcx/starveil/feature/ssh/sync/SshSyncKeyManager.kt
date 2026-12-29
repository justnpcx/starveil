package com.justnpcx.starveil.feature.ssh.sync

import androidx.room.withTransaction
import com.justnpcx.starveil.feature.ssh.crypto.KeystoreAesGcm
import com.justnpcx.starveil.feature.ssh.data.SshDatabase
import com.justnpcx.starveil.feature.ssh.data.SshSyncStateEntity
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class SyncLockState { UNCONFIGURED, LOCKED, UNLOCKED }

class SshSyncKeyException(val code: String, message: String = code) : Exception(message)

/**
 * Local VMK / slot lifecycle (task book F segment).
 *
 * - The VMK exists in memory only while unlocked; process start is locked.
 * - `wrapped_vmk_passphrase`, `wrapped_vmk_recovery`, `wrapped_vmk_biometric`
 *   are 60-byte blobs `nonce(12) || wrapped(48)`.
 * - Salts and KDF params are persisted with the pass slot and reused verbatim
 *   when exporting envelopes (no re-derivation or re-wrapping per export).
 * - No automatic rotation: the VMK changes only in the explicit revocation
 *   rotation flow, which rebuilds both slots in one transaction.
 */
class SshSyncKeyManager(
    private val db: SshDatabase,
    private val keystore: KeystoreAesGcm,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val random: SecureRandom = SecureRandom(),
    private val autoLockMillis: Long = 30 * 60 * 1000L,
) {
    private val stateDao = db.syncStateDao()
    private val lock = Any()
    private var vmk: ByteArray? = null
    private var lastSyncOperationAt: Long = 0L
    private val _lockState = MutableStateFlow(SyncLockState.UNCONFIGURED)
    val lockState: StateFlow<SyncLockState> = _lockState

    data class SetupOutcome(
        val recoveryKeyText: String,
    )

    data class RotationOutcome(
        val recoveryKeyText: String,
    )

    private fun splitSlot(blob: ByteArray): Pair<ByteArray, ByteArray> {
        if (blob.size != SshEnvelope.SLOT_LEN) {
            throw SshSyncKeyException("invalid_slot")
        }
        return blob.copyOfRange(0, SshEnvelope.NONCE_LEN) to
            blob.copyOfRange(SshEnvelope.NONCE_LEN, SshEnvelope.SLOT_LEN)
    }

    private fun setUnlocked(newVmk: ByteArray, now: Long) {
        synchronized(lock) {
            vmk?.fill(0)
            vmk = newVmk.copyOf()
            lastSyncOperationAt = now
            _lockState.value = SyncLockState.UNLOCKED
        }
    }

    fun lock() {
        synchronized(lock) {
            vmk?.fill(0)
            vmk = null
            if (_lockState.value == SyncLockState.UNLOCKED) {
                _lockState.value = SyncLockState.LOCKED
            }
        }
    }

    /** Returns a copy of the VMK, or null when locked / expired. */
    fun currentVmk(): ByteArray? {
        synchronized(lock) {
            val current = vmk ?: return null
            if (clock() - lastSyncOperationAt > autoLockMillis) {
                current.fill(0)
                vmk = null
                _lockState.value = SyncLockState.LOCKED
                return null
            }
            return current.copyOf()
        }
    }

    fun isUnlocked(): Boolean = currentVmk() != null

    /** Marks a sync operation so the 30-minute idle lock timer restarts. */
    fun markSyncOperation() {
        synchronized(lock) {
            if (vmk != null) lastSyncOperationAt = clock()
        }
    }

    suspend fun refreshLockState() {
        val state = stateDao.get()
        if (state?.wrappedVmkPassphrase == null) {
            synchronized(lock) {
                vmk?.fill(0)
                vmk = null
                _lockState.value = SyncLockState.UNCONFIGURED
            }
            return
        }
        synchronized(lock) {
            val current = vmk
            if (current != null && clock() - lastSyncOperationAt > autoLockMillis) {
                current.fill(0)
                vmk = null
            }
            _lockState.value = if (vmk != null) SyncLockState.UNLOCKED else SyncLockState.LOCKED
        }
    }

    /**
     * First sync setup: generates VMK, both salts, both slots, KDF params and
     * the Keystore-wrapped local recovery key in memory, then commits all of
     * them in one transaction. The recovery key is returned only after the
     * commit succeeds; a crash before commit leaves no slot at all.
     */
    suspend fun setupSync(
        passphrase: String,
        params: SshEnvelope.KdfParams = SshEnvelope.KdfParams.DEFAULT,
        now: Long = clock(),
        biometricCipher: Cipher? = null,
    ): SetupOutcome {
        if (passphrase.length < MIN_PASSPHRASE_LEN) {
            throw SshSyncKeyException("passphrase_too_short")
        }
        val state = stateDao.get() ?: error("ssh sync state seed missing")
        if (state.wrappedVmkPassphrase != null) {
            throw SshSyncKeyException("already_configured")
        }
        params.validateForImport()
        val newVmk = SshEnvelope.randomBytes(SshEnvelope.VMK_LEN, random)
        val kdfSalt = SshEnvelope.randomBytes(SshEnvelope.SALT_LEN, random)
        val recoverySalt = SshEnvelope.randomBytes(SshEnvelope.SALT_LEN, random)
        val passNonce = SshEnvelope.randomBytes(SshEnvelope.NONCE_LEN, random)
        val recoveryNonce = SshEnvelope.randomBytes(SshEnvelope.NONCE_LEN, random)
        val recoveryKey = SshEnvelope.randomBytes(SshEnvelope.RECOVERY_KEY_LEN, random)
        val passWrapped = SshEnvelope.sealPassSlot(
            newVmk, passphrase, kdfSalt, passNonce, params,
        )
        val recoveryWrapped = SshEnvelope.sealRecoverySlot(
            newVmk, recoveryKey, recoverySalt, recoveryNonce,
        )
        val wrappedRecoveryKey = keystore.wrap(RECOVERY_KEY_ALIAS, recoveryKey)
        val recoveryText = SshEnvelope.RecoveryKeyCodec.encode(recoveryKey)
        val biometricBlob = biometricCipher?.let { createBiometricSlotBlob(newVmk, it) }
        val updated = state.copy(
            wrappedVmkPassphrase = passNonce + passWrapped,
            wrappedVmkRecovery = recoveryNonce + recoveryWrapped,
            wrappedVmkBiometric = biometricBlob,
            kdfSalt = kdfSalt,
            recoverySalt = recoverySalt,
            wrappedRecoveryKey = wrappedRecoveryKey,
            kdfParams = params.toJson(),
        )
        try {
            db.withTransaction {
                stateDao.upsert(updated)
            }
        } finally {
            newVmk.fill(0)
            recoveryKey.fill(0)
        }
        // Re-read the VMK from the just-committed pass slot so the in-memory
        // copy is only kept after a successful commit.
        val committedVmk = SshEnvelope.openPassSlot(
            passWrapped, passphrase, kdfSalt, passNonce, params,
        ) ?: throw SshSyncKeyException("setup_commit_failed")
        setUnlocked(committedVmk, now)
        committedVmk.fill(0)
        return SetupOutcome(recoveryText)
    }

    suspend fun unlockWithPassphrase(passphrase: String, now: Long = clock()): Boolean {
        val state = stateDao.get() ?: return false
        val slot = state.wrappedVmkPassphrase ?: return false
        val salt = state.kdfSalt ?: return false
        val params = SshEnvelope.KdfParams.parseJson(state.kdfParams)
        val (nonce, wrapped) = splitSlot(slot)
        val opened = try {
            SshEnvelope.openPassSlot(wrapped, passphrase, salt, nonce, params)
        } catch (e: SshEnvelope.SshEnvelopeException) {
            null
        } ?: return false
        setUnlocked(opened, now)
        opened.fill(0)
        return true
    }

    suspend fun unlockWithRecoveryKey(recoveryKeyText: String, now: Long = clock()): Boolean {
        val recoveryKey = SshEnvelope.RecoveryKeyCodec.decode(recoveryKeyText) ?: return false
        try {
            val state = stateDao.get() ?: return false
            val slot = state.wrappedVmkRecovery ?: return false
            val salt = state.recoverySalt ?: return false
            val (nonce, wrapped) = splitSlot(slot)
            val opened = SshEnvelope.openRecoverySlot(wrapped, recoveryKey, salt, nonce) ?: return false
            setUnlocked(opened, now)
            opened.fill(0)
            return true
        } finally {
            recoveryKey.fill(0)
        }
    }

    /** Cipher for BiometricPrompt.CryptoObject decrypt of the biometric slot. */
    suspend fun newBiometricUnlockCipher(): Cipher? {
        val state = stateDao.get() ?: return null
        val blob = state.wrappedVmkBiometric ?: return null
        val (nonce, _) = splitSlot(blob)
        return keystore.newCipher(BIOMETRIC_ALIAS, encrypt = false, requireAuth = true, iv = nonce)
    }

    /** Cipher for enrolling/rewrapping the biometric slot (encrypt mode). */
    fun newBiometricEnrollCipher(): Cipher =
        keystore.newCipher(BIOMETRIC_ALIAS, encrypt = true, requireAuth = true, iv = null)

    suspend fun completeBiometricUnlock(cipher: Cipher, now: Long = clock()): Boolean {
        val state = stateDao.get() ?: return false
        val blob = state.wrappedVmkBiometric ?: return false
        val (_, wrapped) = splitSlot(blob)
        val opened = try {
            cipher.doFinal(wrapped)
        } catch (e: Exception) {
            null
        } ?: return false
        if (opened.size != SshEnvelope.VMK_LEN) return false
        setUnlocked(opened, now)
        opened.fill(0)
        return true
    }

    private fun createBiometricSlotBlob(vmk: ByteArray, cipher: Cipher): ByteArray {
        val iv = cipher.iv ?: throw SshSyncKeyException("biometric_iv_missing")
        if (iv.size != SshEnvelope.NONCE_LEN) throw SshSyncKeyException("biometric_iv_bad")
        val wrapped = cipher.doFinal(vmk)
        if (wrapped.size != SshEnvelope.WRAPPED_LEN) throw SshSyncKeyException("biometric_wrap_bad")
        return iv + wrapped
    }

    /**
     * Change sync passphrase: unwraps the same VMK and rewraps only the pass
     * slot (new salt + params + nonce). Recovery slot bytes stay untouched.
     */
    suspend fun changePassphrase(
        newPassphrase: String,
        currentPassphrase: String? = null,
        params: SshEnvelope.KdfParams? = null,
        now: Long = clock(),
    ) {
        if (newPassphrase.length < MIN_PASSPHRASE_LEN) {
            throw SshSyncKeyException("passphrase_too_short")
        }
        val state = stateDao.get() ?: error("ssh sync state seed missing")
        if (state.wrappedVmkPassphrase == null) throw SshSyncKeyException("not_configured")
        if (currentVmk() == null && currentPassphrase != null) {
            if (!unlockWithPassphrase(currentPassphrase, now)) {
                throw SshSyncKeyException("wrong_passphrase")
            }
        }
        val current = currentVmk() ?: throw SshSyncKeyException("locked")
        try {
            val effectiveParams = params ?: SshEnvelope.KdfParams.parseJson(state.kdfParams)
            effectiveParams.validateForImport()
            val newSalt = SshEnvelope.randomBytes(SshEnvelope.SALT_LEN, random)
            val newNonce = SshEnvelope.randomBytes(SshEnvelope.NONCE_LEN, random)
            val wrapped = SshEnvelope.sealPassSlot(
                current, newPassphrase, newSalt, newNonce, effectiveParams,
            )
            db.withTransaction {
                val latest = stateDao.get() ?: error("ssh sync state seed missing")
                stateDao.upsert(
                    latest.copy(
                        wrappedVmkPassphrase = newNonce + wrapped,
                        kdfSalt = newSalt,
                        kdfParams = effectiveParams.toJson(),
                    ),
                )
            }
            markSyncOperation()
        } finally {
            current.fill(0)
        }
    }

    /** Regenerate recovery key: replaces salt, slot and local wrapped copy. */
    suspend fun regenerateRecoveryKey(now: Long = clock()): String {
        val state = stateDao.get() ?: error("ssh sync state seed missing")
        if (state.wrappedVmkPassphrase == null) throw SshSyncKeyException("not_configured")
        val current = currentVmk() ?: throw SshSyncKeyException("locked")
        val recoveryKey = SshEnvelope.randomBytes(SshEnvelope.RECOVERY_KEY_LEN, random)
        try {
            val newSalt = SshEnvelope.randomBytes(SshEnvelope.SALT_LEN, random)
            val newNonce = SshEnvelope.randomBytes(SshEnvelope.NONCE_LEN, random)
            val wrapped = SshEnvelope.sealRecoverySlot(
                current, recoveryKey, newSalt, newNonce,
            )
            val localCopy = keystore.wrap(RECOVERY_KEY_ALIAS, recoveryKey)
            db.withTransaction {
                val latest = stateDao.get() ?: error("ssh sync state seed missing")
                stateDao.upsert(
                    latest.copy(
                        recoverySalt = newSalt,
                        wrappedVmkRecovery = newNonce + wrapped,
                        wrappedRecoveryKey = localCopy,
                    ),
                )
            }
            markSyncOperation()
            return SshEnvelope.RecoveryKeyCodec.encode(recoveryKey)
        } finally {
            current.fill(0)
            recoveryKey.fill(0)
        }
    }

    /**
     * Revocation rotation: new VMK + new passphrase + new recovery key, both
     * slots rebuilt in one transaction. Refuses to rotate if either slot
     * cannot be rebuilt (new passphrase / recovery key generated on the spot).
     */
    suspend fun rotateVmk(
        newPassphrase: String,
        oldPassphrase: String? = null,
        params: SshEnvelope.KdfParams = SshEnvelope.KdfParams.DEFAULT,
        biometricCipher: Cipher? = null,
        now: Long = clock(),
    ): RotationOutcome {
        if (newPassphrase.length < MIN_PASSPHRASE_LEN) {
            throw SshSyncKeyException("passphrase_too_short")
        }
        params.validateForImport()
        val state = stateDao.get() ?: error("ssh sync state seed missing")
        if (currentVmk() == null && oldPassphrase != null) {
            if (!unlockWithPassphrase(oldPassphrase, now)) {
                throw SshSyncKeyException("wrong_passphrase")
            }
        }
        val oldVmk = currentVmk() ?: throw SshSyncKeyException("locked")
        oldVmk.fill(0)
        val newVmk = SshEnvelope.randomBytes(SshEnvelope.VMK_LEN, random)
        val recoveryKey = SshEnvelope.randomBytes(SshEnvelope.RECOVERY_KEY_LEN, random)
        try {
            val kdfSalt = SshEnvelope.randomBytes(SshEnvelope.SALT_LEN, random)
            val recoverySalt = SshEnvelope.randomBytes(SshEnvelope.SALT_LEN, random)
            val passNonce = SshEnvelope.randomBytes(SshEnvelope.NONCE_LEN, random)
            val recoveryNonce = SshEnvelope.randomBytes(SshEnvelope.NONCE_LEN, random)
            val passWrapped = SshEnvelope.sealPassSlot(newVmk, newPassphrase, kdfSalt, passNonce, params)
            val recoveryWrapped = SshEnvelope.sealRecoverySlot(
                newVmk, recoveryKey, recoverySalt, recoveryNonce,
            )
            val localCopy = keystore.wrap(RECOVERY_KEY_ALIAS, recoveryKey)
            val hadBiometric = state.wrappedVmkBiometric != null
            val newBiometric = if (hadBiometric && biometricCipher != null) {
                createBiometricSlotBlob(newVmk, biometricCipher)
            } else {
                null
            }
            db.withTransaction {
                val latest = stateDao.get() ?: error("ssh sync state seed missing")
                stateDao.upsert(
                    latest.copy(
                        wrappedVmkPassphrase = passNonce + passWrapped,
                        wrappedVmkRecovery = recoveryNonce + recoveryWrapped,
                        wrappedVmkBiometric = newBiometric,
                        kdfSalt = kdfSalt,
                        recoverySalt = recoverySalt,
                        wrappedRecoveryKey = localCopy,
                        kdfParams = params.toJson(),
                    ),
                )
            }
            setUnlocked(newVmk, now)
            return RotationOutcome(SshEnvelope.RecoveryKeyCodec.encode(recoveryKey))
        } finally {
            newVmk.fill(0)
            recoveryKey.fill(0)
        }
    }

    /** View source is the local Keystore-wrapped copy; null means regenerate only. */
    suspend fun viewRecoveryKey(): String? {
        val state = stateDao.get() ?: return null
        val blob = state.wrappedRecoveryKey ?: return null
        val plain = try {
            keystore.unwrap(RECOVERY_KEY_ALIAS, blob)
        } catch (e: Exception) {
            return null
        }
        if (plain.size != SshEnvelope.RECOVERY_KEY_LEN) return null
        return SshEnvelope.RecoveryKeyCodec.encode(plain)
    }

    /**
     * Computes the state update for slot adoption inside the caller's merge
     * transaction (all-or-nothing with record merge + max_seen_rev advance).
     */
    fun adoptState(
        current: SshSyncStateEntity,
        header: SshEnvelope.Header,
        newVmk: ByteArray,
        vmkChanged: Boolean,
        biometricCipher: Cipher? = null,
    ): SshSyncStateEntity {
        val passSlot = header.passSlotBlob
        val recoverySlot = header.recoverySlotBlob
        val recoverySlotChanged = current.recoverySalt?.contentEquals(header.recoverySalt) != true ||
            current.wrappedVmkRecovery?.contentEquals(recoverySlot) != true
        val newWrappedRecovery = if (recoverySlotChanged) null else current.wrappedRecoveryKey
        val newBiometric = if (!vmkChanged) {
            current.wrappedVmkBiometric
        } else {
            if (current.wrappedVmkBiometric != null && biometricCipher != null) {
                createBiometricSlotBlob(newVmk, biometricCipher)
            } else {
                null
            }
        }
        return current.copy(
            wrappedVmkPassphrase = passSlot,
            wrappedVmkRecovery = recoverySlot,
            wrappedVmkBiometric = newBiometric,
            kdfSalt = header.kdfSalt,
            recoverySalt = header.recoverySalt,
            wrappedRecoveryKey = newWrappedRecovery,
            kdfParams = header.kdfParams.toJson(),
        )
    }

    fun unlockAfterAdoption(vmk: ByteArray, now: Long = clock()) {
        setUnlocked(vmk, now)
    }

    /**
     * New-device pairing adoption: installs the head envelope's slots into the
     * local sync state (no passphrase re-entry) and unlocks the VMK received
     * through the pairing sealed box. Refuses to overwrite an existing setup.
     */
    suspend fun adoptPairedVmk(
        vmk: ByteArray,
        header: SshEnvelope.Header,
        now: Long = clock(),
    ) {
        if (vmk.size != SshEnvelope.VMK_LEN) throw SshSyncKeyException("invalid_vmk")
        val state = stateDao.get() ?: error("ssh sync state seed missing")
        if (state.wrappedVmkPassphrase != null) throw SshSyncKeyException("already_configured")
        val updated = state.copy(
            wrappedVmkPassphrase = header.passSlotBlob,
            wrappedVmkRecovery = header.recoverySlotBlob,
            wrappedVmkBiometric = null,
            kdfSalt = header.kdfSalt,
            recoverySalt = header.recoverySalt,
            wrappedRecoveryKey = null,
            kdfParams = header.kdfParams.toJson(),
        )
        db.withTransaction { stateDao.upsert(updated) }
        setUnlocked(vmk, now)
    }

    companion object {
        const val MIN_PASSPHRASE_LEN = 10
        const val RECOVERY_KEY_ALIAS = "starveil.ssh.sync.recovery"
        const val BIOMETRIC_ALIAS = "starveil.ssh.sync.vmk.biometric"
    }
}
