package com.justnpcx.starveil.feature.ssh.ui

import com.justnpcx.starveil.feature.ssh.data.SshDeviceEntity
import com.justnpcx.starveil.feature.ssh.data.SshSyncStateEntity
import com.justnpcx.starveil.feature.ssh.data.SshWebdavConfigEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncBadgeTest {

    private fun state(
        configured: Boolean = true,
        pausedRev: Int? = null,
        maxSeenRev: Int = 7,
    ) = SshSyncStateEntity(
        wrappedVmkPassphrase = if (configured) byteArrayOf(1, 2, 3) else null,
        pausedHeadRev = pausedRev,
        maxSeenRev = maxSeenRev,
    )

    private fun devices() = listOf(
        SshDeviceEntity("other", "Tablet", 1L, 2L, isSelf = 0),
        SshDeviceEntity("self", "Phone", 1L, 1_700_000_000_000L, isSelf = 1),
    )

    @Test
    fun `priority paused over failed locked and synced`() {
        val failed = SshWebdavConfigEntity(lastResult = "failed_auth")
        assertEquals(
            SshSyncBadge.Paused,
            computeSyncBadge(state(pausedRev = 5), unlocked = false, webdav = failed, devices = devices()),
        )
    }

    @Test
    fun `failed wins over locked and synced`() {
        val failed = SshWebdavConfigEntity(lastResult = "failed_network")
        assertEquals(
            SshSyncBadge.Failed,
            computeSyncBadge(state(), unlocked = false, webdav = failed, devices = devices()),
        )
        assertEquals(
            SshSyncBadge.Failed,
            computeSyncBadge(state(), unlocked = true, webdav = failed, devices = devices()),
        )
    }

    @Test
    fun `unconfigured is unset when not failed and failed still wins`() {
        assertEquals(
            SshSyncBadge.Unset,
            computeSyncBadge(state(configured = false), unlocked = false, webdav = null, devices = devices()),
        )
        assertEquals(
            SshSyncBadge.Failed,
            computeSyncBadge(
                state(configured = false),
                unlocked = false,
                webdav = SshWebdavConfigEntity(lastResult = "failed_x"),
                devices = devices(),
            ),
        )
    }

    @Test
    fun `configured locked shows locked`() {
        assertEquals(
            SshSyncBadge.Locked,
            computeSyncBadge(state(), unlocked = false, webdav = null, devices = devices()),
        )
    }

    @Test
    fun `configured unlocked shows self last seen and max seen rev`() {
        assertEquals(
            SshSyncBadge.Synced(time = 1_700_000_000_000L, rev = 7),
            computeSyncBadge(state(maxSeenRev = 7), unlocked = true, webdav = null, devices = devices()),
        )
        assertEquals(
            SshSyncBadge.Synced(time = 0L, rev = 0),
            computeSyncBadge(
                state(maxSeenRev = 0),
                unlocked = true,
                webdav = SshWebdavConfigEntity(lastResult = "ok"),
                devices = emptyList(),
            ),
        )
    }
}
