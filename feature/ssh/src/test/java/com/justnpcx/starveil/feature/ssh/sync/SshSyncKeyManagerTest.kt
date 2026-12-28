package com.justnpcx.starveil.feature.ssh.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.feature.ssh.crypto.InMemoryKeystoreAesGcm
import com.justnpcx.starveil.feature.ssh.data.SshDatabase
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class SshSyncKeyManagerTest {

    private lateinit var context: Context
    private lateinit var db: SshDatabase
    private lateinit var keystore: InMemoryKeystoreAesGcm
    private lateinit var manager: SshSyncKeyManager
    private var now = 5_000L
    private val fast = SshEnvelope.KdfParams(mKiB = 8 * 1024, t = 1, p = 1)
    private val extraDbs = mutableListOf<SshDatabase>()

    private fun newDb(name: String): SshDatabase =
        Room.inMemoryDatabaseBuilder(context, SshDatabase::class.java)
            .addCallback(SshDatabase.seedCallback(name, { 1_000L }))
            .allowMainThreadQueries()
            .build()
            .also { extraDbs += it }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = newDb("TestPhone")
        keystore = InMemoryKeystoreAesGcm()
        manager = SshSyncKeyManager(db, keystore, clock = { now }, autoLockMillis = 30 * 60 * 1000L)
    }

    @After
    fun tearDown() {
        runCatching { db.close() }
        extraDbs.forEach { runCatching { it.close() } }
        extraDbs.clear()
    }

    private suspend fun state() = db.syncStateDao().get()!!

    @Test
    fun `setup creates both slots salts and recovery key and commits unlocked`() = runBlocking {
        assertEquals(SyncLockState.UNCONFIGURED, manager.lockState.value)
        manager.refreshLockState()
        assertEquals(SyncLockState.UNCONFIGURED, manager.lockState.value)

        val outcome = manager.setupSync("passphrase123", fast, now)
        assertNotNull(SshEnvelope.RecoveryKeyCodec.decode(outcome.recoveryKeyText))
        val s = state()
        assertEquals(SshEnvelope.SLOT_LEN, s.wrappedVmkPassphrase!!.size)
        assertEquals(SshEnvelope.SLOT_LEN, s.wrappedVmkRecovery!!.size)
        assertEquals(SshEnvelope.SALT_LEN, s.kdfSalt!!.size)
        assertEquals(SshEnvelope.SALT_LEN, s.recoverySalt!!.size)
        assertEquals(fast.toJson(), s.kdfParams)
        assertNotNull(s.wrappedRecoveryKey)
        assertNull(s.wrappedVmkBiometric)
        assertEquals(SyncLockState.UNLOCKED, manager.lockState.value)
        assertTrue(manager.isUnlocked())
        assertEquals(SshEnvelope.VMK_LEN, manager.currentVmk()!!.size)
        assertEquals(outcome.recoveryKeyText, manager.viewRecoveryKey())

        val again = runCatching { manager.setupSync("passphrase123", fast, now) }.exceptionOrNull() as SshSyncKeyException
        assertEquals("already_configured", again.code)
    }

    @Test
    fun `setup rejects short passphrase without touching slots`() = runBlocking {
        val err = runCatching { manager.setupSync("short", fast, now) }.exceptionOrNull() as SshSyncKeyException
        assertEquals("passphrase_too_short", err.code)
        assertNull(state().wrappedVmkPassphrase)
        assertEquals(SyncLockState.UNCONFIGURED, manager.lockState.value)
    }

    @Test
    fun `unlock passphrase and recovery key wrong values fail`() = runBlocking {
        val recoveryText = manager.setupSync("passphrase123", fast, now).recoveryKeyText
        val vmkBefore = manager.currentVmk()!!
        manager.lock()
        assertEquals(SyncLockState.LOCKED, manager.lockState.value)

        assertFalse(manager.unlockWithPassphrase("wrongpass123", now))
        assertTrue(manager.isUnlocked().not())
        assertTrue(manager.unlockWithPassphrase("passphrase123", now))
        assertArrayEquals(vmkBefore, manager.currentVmk())

        manager.lock()
        assertFalse(manager.unlockWithRecoveryKey("BAD-KEY-0000", now))
        assertTrue(manager.unlockWithRecoveryKey(recoveryText, now))
        assertArrayEquals(vmkBefore, manager.currentVmk())
    }

    @Test
    fun `change passphrase re wraps only pass slot and keeps recovery slot and vmk`() = runBlocking {
        val recoveryText = manager.setupSync("passphrase123", fast, now).recoveryKeyText
        val vmkBefore = manager.currentVmk()!!
        val before = state()

        manager.changePassphrase("newpassphrase1", params = fast, now = now)
        val after = state()
        assertArrayEquals(before.wrappedVmkRecovery, after.wrappedVmkRecovery)
        assertArrayEquals(before.recoverySalt, after.recoverySalt)
        assertArrayEquals(before.wrappedRecoveryKey, after.wrappedRecoveryKey)
        assertFalse(before.wrappedVmkPassphrase!!.contentEquals(after.wrappedVmkPassphrase!!))
        assertArrayEquals(vmkBefore, manager.currentVmk())

        manager.lock()
        assertFalse(manager.unlockWithPassphrase("passphrase123", now))
        assertTrue(manager.unlockWithPassphrase("newpassphrase1", now))
        assertArrayEquals(vmkBefore, manager.currentVmk())
        manager.lock()
        assertTrue(manager.unlockWithRecoveryKey(recoveryText, now))
    }

    @Test
    fun `change passphrase when locked requires current passphrase`() = runBlocking {
        manager.setupSync("passphrase123", fast, now)
        manager.lock()
        val wrong = runCatching {
            manager.changePassphrase("newpassphrase1", currentPassphrase = "wrongpass123", params = fast, now = now)
        }.exceptionOrNull() as SshSyncKeyException
        assertEquals("wrong_passphrase", wrong.code)

        manager.changePassphrase("newpassphrase1", currentPassphrase = "passphrase123", params = fast, now = now)
        assertTrue(manager.isUnlocked())
        manager.lock()
        assertTrue(manager.unlockWithPassphrase("newpassphrase1", now))
    }

    @Test
    fun `regenerate recovery key invalidates old and updates local wrapped copy`() = runBlocking {
        val oldText = manager.setupSync("passphrase123", fast, now).recoveryKeyText
        val before = state()
        val newText = manager.regenerateRecoveryKey(now)
        val after = state()

        assertNotEquals(oldText, newText)
        assertFalse(before.recoverySalt!!.contentEquals(after.recoverySalt!!))
        assertFalse(before.wrappedVmkRecovery!!.contentEquals(after.wrappedVmkRecovery!!))
        assertArrayEquals(before.wrappedVmkPassphrase, after.wrappedVmkPassphrase)
        assertArrayEquals(before.kdfSalt, after.kdfSalt)
        assertFalse(before.wrappedRecoveryKey!!.contentEquals(after.wrappedRecoveryKey!!))
        assertEquals(newText, manager.viewRecoveryKey())

        manager.lock()
        assertFalse(manager.unlockWithRecoveryKey(oldText, now))
        assertTrue(manager.unlockWithRecoveryKey(newText, now))
        manager.lock()
        assertTrue(manager.unlockWithPassphrase("passphrase123", now))
    }

    @Test
    fun `rotate vmk rebuilds both slots and invalidates old credentials`() = runBlocking {
        val oldRecovery = manager.setupSync("passphrase123", fast, now).recoveryKeyText
        val oldVmk = manager.currentVmk()!!
        val before = state()

        val outcome = manager.rotateVmk("rotatedpass123", oldPassphrase = null, params = fast, now = now)
        val newVmk = manager.currentVmk()!!
        val after = state()
        assertFalse(oldVmk.contentEquals(newVmk))
        assertFalse(before.wrappedVmkPassphrase!!.contentEquals(after.wrappedVmkPassphrase!!))
        assertFalse(before.wrappedVmkRecovery!!.contentEquals(after.wrappedVmkRecovery!!))
        assertFalse(before.kdfSalt!!.contentEquals(after.kdfSalt!!))
        assertFalse(before.recoverySalt!!.contentEquals(after.recoverySalt!!))
        assertNotEquals(oldRecovery, outcome.recoveryKeyText)
        assertEquals(outcome.recoveryKeyText, manager.viewRecoveryKey())

        manager.lock()
        assertFalse(manager.unlockWithPassphrase("passphrase123", now))
        assertFalse(manager.unlockWithRecoveryKey(oldRecovery, now))
        assertTrue(manager.unlockWithPassphrase("rotatedpass123", now))
        assertArrayEquals(newVmk, manager.currentVmk())
        manager.lock()
        assertTrue(manager.unlockWithRecoveryKey(outcome.recoveryKeyText, now))

        // Rotation while locked requires the old passphrase.
        manager.lock()
        val wrong = runCatching {
            manager.rotateVmk("anotherpass123", oldPassphrase = "wrongpass123", params = fast, now = now)
        }.exceptionOrNull() as SshSyncKeyException
        assertEquals("wrong_passphrase", wrong.code)
        manager.rotateVmk("anotherpass123", oldPassphrase = "rotatedpass123", params = fast, now = now)
        manager.lock()
        assertTrue(manager.unlockWithPassphrase("anotherpass123", now))

        val short = runCatching {
            manager.rotateVmk("short", oldPassphrase = null, params = fast, now = now)
        }.exceptionOrNull() as SshSyncKeyException
        assertEquals("passphrase_too_short", short.code)
    }

    @Test
    fun `biometric slot setup unlock and rotation rewrap or clear`() = runBlocking {
        val enroll = manager.newBiometricEnrollCipher()
        manager.setupSync("passphrase123", fast, now, biometricCipher = enroll)
        assertNotNull(state().wrappedVmkBiometric)
        assertEquals(SshEnvelope.SLOT_LEN, state().wrappedVmkBiometric!!.size)
        assertTrue(keystore.authAliases.contains(SshSyncKeyManager.BIOMETRIC_ALIAS))

        val vmk1 = manager.currentVmk()!!
        manager.lock()
        val unlockCipher = manager.newBiometricUnlockCipher()
        assertNotNull(unlockCipher)
        assertTrue(manager.completeBiometricUnlock(unlockCipher!!, now))
        assertArrayEquals(vmk1, manager.currentVmk())

        val rotated = manager.rotateVmk(
            "rotatedpass123",
            oldPassphrase = null,
            params = fast,
            biometricCipher = manager.newBiometricEnrollCipher(),
            now = now,
        )
        assertNotNull(state().wrappedVmkBiometric)
        val vmk2 = manager.currentVmk()!!
        assertFalse(vmk1.contentEquals(vmk2))
        manager.lock()
        val unlockCipher2 = manager.newBiometricUnlockCipher()
        assertNotNull(unlockCipher2)
        assertTrue(manager.completeBiometricUnlock(unlockCipher2!!, now))
        assertArrayEquals(vmk2, manager.currentVmk())
        assertNotNull(SshEnvelope.RecoveryKeyCodec.decode(rotated.recoveryKeyText))

        // Rotating without a biometric cipher clears the old (stale) slot.
        manager.rotateVmk("thirdpass1234", oldPassphrase = null, params = fast, biometricCipher = null, now = now)
        assertNull(state().wrappedVmkBiometric)
        assertNull(manager.newBiometricUnlockCipher())
    }

    @Test
    fun `auto lock after idle and mark sync operation resets timer`() = runBlocking {
        manager.setupSync("passphrase123", fast, now)
        val idle = 30 * 60 * 1000L
        now += idle - 1_000L
        assertTrue(manager.isUnlocked())
        manager.markSyncOperation()
        now += idle - 1_000L
        assertTrue(manager.isUnlocked())
        now += 2_000L
        assertNull(manager.currentVmk())
        assertEquals(SyncLockState.LOCKED, manager.lockState.value)
        manager.refreshLockState()
        assertEquals(SyncLockState.LOCKED, manager.lockState.value)
    }

    @Test
    fun `new manager process start is locked and refresh reports state`() = runBlocking {
        manager.setupSync("passphrase123", fast, now)
        val fresh = SshSyncKeyManager(db, keystore, clock = { now }, autoLockMillis = 30 * 60 * 1000L)
        fresh.refreshLockState()
        assertEquals(SyncLockState.LOCKED, fresh.lockState.value)
        assertFalse(fresh.isUnlocked())
        assertTrue(fresh.unlockWithPassphrase("passphrase123", now))
        assertEquals(SyncLockState.UNLOCKED, fresh.lockState.value)

        val emptyDb = newDb("Other")
        val unconfigured = SshSyncKeyManager(emptyDb, InMemoryKeystoreAesGcm(), clock = { now })
        unconfigured.refreshLockState()
        assertEquals(SyncLockState.UNCONFIGURED, unconfigured.lockState.value)
    }

    @Test
    fun `adopt state updates slots salts kdf params and recovery invalidation`() = runBlocking {
        val recoveryText = manager.setupSync("passphrase123", fast, now).recoveryKeyText
        val vmk = manager.currentVmk()!!
        val stateA = state()
        val header = SshEnvelope.parse(
            SshEnvelope.seal(
                rev = 2,
                deviceId = UUID.randomUUID(),
                createdAt = now,
                payloadPlaintext = "{}".toByteArray(),
                vmk = vmk,
                passSlotBlob = stateA.wrappedVmkPassphrase!!,
                recoverySlotBlob = stateA.wrappedVmkRecovery!!,
                kdfSalt = stateA.kdfSalt!!,
                recoverySalt = stateA.recoverySalt!!,
                kdfParams = fast,
                aead = SshEnvelope.BcChaCha20Poly1305,
            ),
        ).header

        val dbB = newDb("DeviceB")
        val managerB = SshSyncKeyManager(dbB, InMemoryKeystoreAesGcm(), clock = { now })
        val baseB = dbB.syncStateDao().get()!!
        val adopted = managerB.adoptState(baseB, header, vmk, vmkChanged = true, biometricCipher = null)
        assertArrayEquals(stateA.wrappedVmkPassphrase, adopted.wrappedVmkPassphrase)
        assertArrayEquals(stateA.wrappedVmkRecovery, adopted.wrappedVmkRecovery)
        assertArrayEquals(stateA.kdfSalt, adopted.kdfSalt)
        assertArrayEquals(stateA.recoverySalt, adopted.recoverySalt)
        assertEquals(fast.toJson(), adopted.kdfParams)
        assertNull(adopted.wrappedRecoveryKey)
        assertNull(adopted.wrappedVmkBiometric)

        // Unchanged recovery slot keeps the local wrapped copy and biometric slot.
        val withLocal = baseB.copy(
            wrappedVmkRecovery = header.recoverySlotBlob,
            recoverySalt = header.recoverySalt,
            wrappedRecoveryKey = byteArrayOf(1, 2, 3),
            wrappedVmkBiometric = byteArrayOf(4, 5, 6),
        )
        val keep = managerB.adoptState(withLocal, header, vmk, vmkChanged = false)
        assertArrayEquals(byteArrayOf(1, 2, 3), keep.wrappedRecoveryKey)
        assertArrayEquals(byteArrayOf(4, 5, 6), keep.wrappedVmkBiometric)
        val rewrapped = managerB.adoptState(
            withLocal,
            header,
            vmk,
            vmkChanged = true,
            biometricCipher = managerB.newBiometricEnrollCipher(),
        )
        assertNotNull(rewrapped.wrappedVmkBiometric)
        assertFalse(withLocal.wrappedVmkBiometric!!.contentEquals(rewrapped.wrappedVmkBiometric!!))
        val cleared = managerB.adoptState(withLocal, header, vmk, vmkChanged = true, biometricCipher = null)
        assertNull(cleared.wrappedVmkBiometric)
        // Recovery slot bytes unchanged, so the local wrapped copy stays; the
        // null-on-change path is covered by `adopted` above.
        assertArrayEquals(byteArrayOf(1, 2, 3), cleared.wrappedRecoveryKey)

        // After adoption the new device unlocks with the adopted VMK and slots.
        dbB.syncStateDao().upsert(adopted)
        managerB.unlockAfterAdoption(vmk, now)
        assertTrue(managerB.isUnlocked())
        assertArrayEquals(vmk, managerB.currentVmk())
        managerB.lock()
        assertTrue(managerB.unlockWithPassphrase("passphrase123", now))
        managerB.lock()
        assertTrue(managerB.unlockWithRecoveryKey(recoveryText, now))
        assertNull(managerB.viewRecoveryKey())
    }

    @Test
    fun `view recovery key returns null when local copy missing and regenerate restores`() = runBlocking {
        manager.setupSync("passphrase123", fast, now)
        val s = state()
        db.syncStateDao().upsert(s.copy(wrappedRecoveryKey = null))
        assertNull(manager.viewRecoveryKey())
        val regenerated = manager.regenerateRecoveryKey(now)
        assertEquals(regenerated, manager.viewRecoveryKey())
    }
}
