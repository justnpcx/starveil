package com.justnpcx.starveil.feature.ssh.sync

import com.justnpcx.starveil.feature.ssh.data.SshDatabase
import com.justnpcx.starveil.feature.ssh.session.SshAppForeground
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Phase-1 WebDAV auto sync (task book G segment):
 *
 * - Runs only while the app is in the foreground. There is no WorkManager or
 *   background scheduler.
 * - On returning to the foreground (and after unlocking / enabling auto sync)
 *   it runs one sync immediately, which resumes a `pending_upload` flag left
 *   by a process kill and also pulls a newer server head.
 * - Local data changes while the foreground is active are debounced for 30
 *   seconds before one upload/sync runs. Further changes reset the timer.
 * - Paused syncs still classify only the head (the service guarantees no
 *   download or upload while paused).
 */
@Singleton
class WebdavAutoSync @Inject constructor(
    private val webdavService: WebdavSyncService,
    private val db: SshDatabase,
    private val keyManager: SshSyncKeyManager,
) {
    /** Test seams; production uses the defaults. */
    internal var debounceMs: Long = 30_000L
    internal var foreground: StateFlow<Boolean> = SshAppForeground.foreground
    internal var testScope: CoroutineScope? = null

    private val started = AtomicBoolean(false)
    private val syncing = AtomicBoolean(false)

    @Volatile
    private var debounceJob: Job? = null

    @Volatile
    private var current: Snapshot? = null

    private data class Snapshot(
        val foreground: Boolean,
        val autoSync: Boolean,
        val configured: Boolean,
        val vmkConfigured: Boolean,
        val unlocked: Boolean,
        val pending: Boolean,
        val counter: Long,
    ) {
        val eligible: Boolean
            get() = foreground && autoSync && configured && vmkConfigured && unlocked
    }

    fun start() {
        if (!started.compareAndSet(false, true)) return
        val scope = testScope ?: CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope.launch {
            combine(
                foreground,
                db.webdavDao().observe(),
                db.syncStateDao().observe(),
                keyManager.lockState,
            ) { fg, webdav, state, lock ->
                Snapshot(
                    foreground = fg,
                    autoSync = webdav?.autoSync == 1,
                    configured = !webdav?.url.isNullOrBlank(),
                    vmkConfigured = state?.wrappedVmkPassphrase != null,
                    unlocked = lock == SyncLockState.UNLOCKED,
                    pending = state?.pendingUpload == 1,
                    counter = state?.localChangeCounter ?: 0L,
                )
            }.collect { snap ->
                val prev = current
                current = snap
                onSnapshot(scope, prev, snap)
            }
        }
    }

    private fun onSnapshot(scope: CoroutineScope, prev: Snapshot?, snap: Snapshot) {
        if (!snap.eligible) {
            debounceJob?.cancel()
            debounceJob = null
            return
        }
        val prevEligible = prev?.eligible == true
        if (!prevEligible) {
            debounceJob?.cancel()
            debounceJob = null
            scope.launch { runSync() }
            return
        }
        val counterChanged = prev != null && snap.counter != prev.counter
        val pendingBecame = prev != null && !prev.pending && snap.pending
        if (counterChanged || pendingBecame) {
            debounceJob?.cancel()
            debounceJob = scope.launch {
                delay(debounceMs)
                if (current?.eligible == true) runSync()
            }
        }
    }

    private suspend fun runSync() {
        if (!syncing.compareAndSet(false, true)) return
        try {
            webdavService.syncNow()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Outcomes are persisted by the service (last_result); auto sync
            // never crashes the app or retries in a loop.
        } finally {
            syncing.set(false)
        }
    }
}
