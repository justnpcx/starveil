package com.justnpcx.starveil.feature.ssh.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.feature.ssh.data.SshEntityTypes
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class WebdavPausedRetentionTest {

    private lateinit var context: Context
    private val devices = mutableListOf<WebdavTestDevice>()
    private val fast = SshEnvelope.KdfParams(mKiB = 8 * 1024, t = 1, p = 1)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        devices.forEach { runCatching { it.close() } }
        devices.clear()
    }

    private fun device(name: String, server: FakeWebdavServer): WebdavTestDevice =
        WebdavTestDevice(context, name, server, fast).also { devices += it }

    @Test
    fun `G4 rollback and fork pause persist across restart without auto merge`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        a.store.saveHost(webdavHostReq("boxA"))
        a.configure()
        assertTrue(a.sync() is WebdavSyncOutcome.Synced)
        val head1Bytes = server.headBytes!!.copyOf()
        val h1 = server.currentHead()!!

        a.store.saveHost(webdavHostReq("box2"))
        assertTrue(a.sync() is WebdavSyncOutcome.Synced)
        val h2 = server.currentHead()!!
        assertEquals(2, h2.rev)
        a.store.saveHost(webdavHostReq("box3"))
        assertEquals(1, a.state().pendingUpload)

        // Rollback: head rev 1 < webdav_head_rev 2.
        server.headBytes = head1Bytes
        server.resetCounters()
        val rollback = a.sync()
        assertTrue(rollback is WebdavSyncOutcome.Paused)
        assertEquals("rollback", (rollback as WebdavSyncOutcome.Paused).reason)
        assertEquals(1, rollback.headRev)
        assertEquals(h1.objectHash, rollback.headHash)
        val pausedState = a.state()
        assertEquals(1, pausedState.pausedHeadRev)
        assertEquals(h1.objectHash, pausedState.pausedHeadHash)
        assertEquals("rollback", pausedState.pausedReason)
        assertEquals(2, pausedState.webdavHeadRev)
        assertEquals(h2.objectHash, pausedState.lastHeadHash)
        assertEquals(1, pausedState.pendingUpload)
        assertEquals(listOf("box2", "box3", "boxA"), a.hostNames())
        assertTrue(server.requests.none { it.method == "GET" && it.relativePath.startsWith(WebdavHead.OBJECTS_PREFIX) })
        assertEquals(0, server.objectPutCalls)
        assertEquals(0, server.headPutCalls)

        // While paused auto sync only re-reads head.
        server.resetCounters()
        val again = a.sync()
        assertTrue(again is WebdavSyncOutcome.Paused)
        assertEquals(listOf("GET"), server.requests.map { it.method })
        assertEquals(1, server.requests.size)

        // Persisted state survives a new service instance (process kill).
        a.webdav = a.newWebdavService()
        assertEquals(1, a.state().pausedHeadRev)
        assertEquals("rollback", a.state().pausedReason)
        server.resetCounters()
        assertTrue(a.sync() is WebdavSyncOutcome.Paused)
        assertEquals(0, server.objectPutCalls)
        assertEquals(0, server.headPutCalls)

        // Same rev, different hash -> fork pause.
        val forkPkg = a.sealCurrentAs(2)
        val forkHash = webdavSha256Hex(forkPkg)
        server.objects[WebdavHead.objectPath(2, forkHash)] = forkPkg
        val forkHead = WebdavHead.build(
            rev = 2,
            deviceId = a.store.selfDevice().deviceId,
            objectHash = forkHash,
            parentHash = h1.objectHash,
            updatedAt = 100L,
        )
        server.headBytes = forkHead.bytes()
        server.resetCounters()
        val fork = a.sync()
        assertTrue(fork is WebdavSyncOutcome.Paused)
        assertEquals("fork", (fork as WebdavSyncOutcome.Paused).reason)
        assertEquals(forkHash, fork.headHash)
        val forkState = a.state()
        assertEquals(2, forkState.pausedHeadRev)
        assertEquals(forkHash, forkState.pausedHeadHash)
        assertEquals("fork", forkState.pausedReason)
        assertEquals(2, forkState.webdavHeadRev)
        assertEquals(h2.objectHash, forkState.lastHeadHash)
        assertEquals(1, forkState.pendingUpload)
        assertTrue(server.requests.none { it.method == "GET" && it.relativePath.startsWith(WebdavHead.OBJECTS_PREFIX) })
        assertEquals(0, server.objectPutCalls)
        assertEquals(0, server.headPutCalls)
    }

    @Test
    fun `G4 forced pull old head merges sets pending and keeps slots`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        a.store.saveHost(webdavHostReq("boxA"))
        a.configure()
        assertTrue(a.sync() is WebdavSyncOutcome.Synced)
        val head1Bytes = server.headBytes!!.copyOf()
        val h1 = server.currentHead()!!
        a.store.saveHost(webdavHostReq("box2"))
        assertTrue(a.sync() is WebdavSyncOutcome.Synced)
        a.store.saveHost(webdavHostReq("box3"))
        val before = a.state()
        val slotsBefore = before.wrappedVmkPassphrase!!.copyOf()
        val recoveryBefore = before.wrappedVmkRecovery!!.copyOf()
        val biometricBefore = before.wrappedVmkBiometric?.copyOf()
        val kdfSaltBefore = before.kdfSalt!!.copyOf()
        val recoverySaltBefore = before.recoverySalt!!.copyOf()
        val kdfParamsBefore = before.kdfParams

        server.headBytes = head1Bytes
        assertTrue(a.sync() is WebdavSyncOutcome.Paused)
        val forced = a.webdav.forcePullPaused()
        assertTrue(forced is WebdavSyncOutcome.Synced)
        assertEquals(1, (forced as WebdavSyncOutcome.Synced).mergedRev)
        val after = a.state()
        assertNull(after.pausedHeadRev)
        assertNull(after.pausedHeadHash)
        assertNull(after.pausedReason)
        assertEquals(h1.objectHash, after.lastHeadHash)
        assertEquals(2, after.webdavHeadRev)
        assertTrue(after.maxSeenRev >= 2)
        assertEquals(1, after.pendingUpload)
        assertArrayEquals(slotsBefore, after.wrappedVmkPassphrase)
        assertArrayEquals(recoveryBefore, after.wrappedVmkRecovery)
        if (biometricBefore == null) assertNull(after.wrappedVmkBiometric)
        else assertArrayEquals(biometricBefore, after.wrappedVmkBiometric)
        assertArrayEquals(kdfSaltBefore, after.kdfSalt)
        assertArrayEquals(recoverySaltBefore, after.recoverySalt)
        assertEquals(kdfParamsBefore, after.kdfParams)
        assertEquals(listOf("box2", "box3", "boxA"), a.hostNames())

        // Accepted old head exception: next sync uploads with a new rev and parent = old head.
        val upload = a.sync()
        assertTrue(upload is WebdavSyncOutcome.Synced)
        val rev = (upload as WebdavSyncOutcome.Synced).uploadedRev!!
        assertTrue(rev > 2)
        val head = server.currentHead()!!
        assertEquals(rev, head.rev)
        assertEquals(h1.objectHash, head.parentHash)
        val done = a.state()
        assertEquals(rev, done.webdavHeadRev)
        assertEquals(head.objectHash, done.lastHeadHash)
        assertEquals(0, done.pendingUpload)
        assertNull(done.pausedHeadRev)
        assertEquals(listOf("box2", "box3", "boxA"), a.hostNames())
    }

    @Test
    fun `G4 local wins forced upload updates watermarks and keeps old objects`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        a.store.saveHost(webdavHostReq("boxA"))
        a.configure()
        assertTrue(a.sync() is WebdavSyncOutcome.Synced)
        val h1 = server.currentHead()!!
        a.store.saveHost(webdavHostReq("box2"))
        assertTrue(a.sync() is WebdavSyncOutcome.Synced)
        a.store.saveHost(webdavHostReq("box3"))
        val forkPkg = a.sealCurrentAs(2)
        val forkHash = webdavSha256Hex(forkPkg)
        val forkPath = WebdavHead.objectPath(2, forkHash)
        server.objects[forkPath] = forkPkg
        val forkHead = WebdavHead.build(
            rev = 2,
            deviceId = a.store.selfDevice().deviceId,
            objectHash = forkHash,
            parentHash = h1.objectHash,
            updatedAt = 100L,
        )
        server.headBytes = forkHead.bytes()
        assertTrue(a.sync() is WebdavSyncOutcome.Paused)

        val out = a.webdav.forceUploadPaused()
        assertTrue(out is WebdavSyncOutcome.Synced)
        val rev = (out as WebdavSyncOutcome.Synced).uploadedRev!!
        assertTrue(rev > 2)
        val head = server.currentHead()!!
        assertEquals(rev, head.rev)
        assertEquals(forkHash, head.parentHash)
        val state = a.state()
        assertNull(state.pausedHeadRev)
        assertNull(state.pausedHeadHash)
        assertNull(state.pausedReason)
        assertEquals(rev, state.webdavHeadRev)
        assertEquals(head.objectHash, state.lastHeadHash)
        assertTrue(state.maxSeenRev >= rev)
        assertEquals(0, state.pendingUpload)
        assertNull(state.inflightRev)
        // Old head objects were not deleted by the local-wins upload.
        assertTrue(server.objects.containsKey(forkPath))
        assertEquals(listOf("box2", "box3", "boxA"), a.hostNames())
        // Auto sync resumes normally after handling.
        val after = a.sync()
        assertTrue(after is WebdavSyncOutcome.Synced)
        assertNull(a.state().pausedHeadRev)
    }

    @Test
    fun `G4 forced pull conflict cancel keeps paused and resolve commits then uploads`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        val hostId = a.store.saveHost(webdavHostReq("base")).uuid
        a.configure()
        assertTrue(a.sync() is WebdavSyncOutcome.Synced)
        val h1 = server.currentHead()!!
        val pkg1 = server.objects[WebdavHead.objectPath(1, h1.objectHash)]!!

        val b = device("PhoneB", server)
        assertTrue(b.importFile(pkg1, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        b.configure()
        assertTrue(b.sync() is WebdavSyncOutcome.Synced)
        b.store.saveHost(webdavHostReq("B-edit").copy(uuid = hostId))
        val forkPkg = b.sealCurrentAs(1, deviceId = b.store.selfDevice().deviceId)
        val forkHash = webdavSha256Hex(forkPkg)
        server.objects[WebdavHead.objectPath(1, forkHash)] = forkPkg
        val forkHead = WebdavHead.build(
            rev = 1,
            deviceId = b.store.selfDevice().deviceId,
            objectHash = forkHash,
            parentHash = null,
            updatedAt = 100L,
        )
        server.headBytes = forkHead.bytes()

        a.store.saveHost(webdavHostReq("A-edit").copy(uuid = hostId))
        val paused = a.sync()
        assertTrue(paused is WebdavSyncOutcome.Paused)
        assertEquals("fork", (paused as WebdavSyncOutcome.Paused).reason)

        val first = a.webdav.forcePullPaused()
        assertTrue(first is WebdavSyncOutcome.NeedsDecision)
        val token = (first as WebdavSyncOutcome.NeedsDecision).token
        // Undecided / cancelled: paused snapshot and last_head_hash untouched.
        assertEquals(forkHash, a.state().pausedHeadHash)
        assertEquals(h1.objectHash, a.state().lastHeadHash)
        assertEquals(1, a.state().webdavHeadRev)
        assertTrue(a.service.cancelImport(token) is SyncImportOutcome.Cancelled)
        assertEquals(forkHash, a.state().pausedHeadHash)
        assertEquals("fork", a.state().pausedReason)
        assertEquals(h1.objectHash, a.state().lastHeadHash)
        assertEquals(1, a.state().webdavHeadRev)
        assertTrue(a.hostNames().contains("A-edit"))

        val retry = a.webdav.forcePullPaused()
        assertTrue(retry is WebdavSyncOutcome.NeedsDecision)
        val resolved = a.service.resolveImport(
            (retry as WebdavSyncOutcome.NeedsDecision).token,
            mapOf(ConflictKey(SshEntityTypes.HOST, hostId) to ConflictChoice.KEEP_LOCAL),
            null,
            a.now,
        )
        assertTrue(resolved is SyncImportOutcome.Completed)
        a.webdav.onImportResolved(resolved, a.now)
        val afterResolve = a.state()
        assertNull(afterResolve.pausedHeadRev)
        assertNull(afterResolve.pausedHeadHash)
        assertEquals(forkHash, afterResolve.lastHeadHash)
        assertEquals(1, afterResolve.webdavHeadRev)
        assertEquals(1, afterResolve.pendingUpload)
        assertTrue(a.hostNames().contains("A-edit"))

        val upload = a.sync()
        assertTrue(upload is WebdavSyncOutcome.Synced)
        val rev = (upload as WebdavSyncOutcome.Synced).uploadedRev!!
        assertTrue(rev > 1)
        val head = server.currentHead()!!
        assertEquals(rev, head.rev)
        assertEquals(forkHash, head.parentHash)
        assertEquals(rev, a.state().webdavHeadRev)
        assertEquals(head.objectHash, a.state().lastHeadHash)
        assertNull(a.state().pausedHeadRev)
    }

    @Test
    fun `G4 pre-handling head change aborts reclassifies without allocating rev`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        a.store.saveHost(webdavHostReq("boxA"))
        a.configure()
        assertTrue(a.sync() is WebdavSyncOutcome.Synced)
        val head1Bytes = server.headBytes!!.copyOf()
        a.store.saveHost(webdavHostReq("box2"))
        assertTrue(a.sync() is WebdavSyncOutcome.Synced)
        val head2Bytes = server.headBytes!!.copyOf()
        val h2 = server.currentHead()!!

        server.headBytes = head1Bytes
        assertTrue(a.sync() is WebdavSyncOutcome.Paused)
        assertEquals("rollback", a.state().pausedReason)
        val revBefore = a.state().rev
        // Head changed to the synced head before handling starts.
        server.headBytes = head2Bytes
        server.resetCounters()
        val out = a.webdav.forceUploadPaused()
        assertTrue(out is WebdavSyncOutcome.Synced)
        val state = a.state()
        assertNull(state.pausedHeadRev)
        assertNull(state.pausedHeadHash)
        assertEquals(revBefore, state.rev)
        assertEquals(2, state.webdavHeadRev)
        assertEquals(h2.objectHash, state.lastHeadHash)
        assertEquals(0, server.objectPutCalls)
        assertEquals(0, server.headPutCalls)

        // Same for force pull: head changed back to rollback then to synced.
        server.headBytes = head1Bytes
        assertTrue(a.sync() is WebdavSyncOutcome.Paused)
        server.headBytes = head2Bytes
        server.resetCounters()
        val pullOut = a.webdav.forcePullPaused()
        assertTrue(pullOut is WebdavSyncOutcome.Synced)
        assertNull(a.state().pausedHeadRev)
        assertEquals(revBefore, a.state().rev)
        assertEquals(0, server.objectPutCalls)
        assertEquals(0, server.headPutCalls)
    }

    @Test
    fun `G4 object missing makes forced pull unavailable and forced upload works`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        a.store.saveHost(webdavHostReq("boxA"))
        a.configure()
        assertTrue(a.sync() is WebdavSyncOutcome.Synced)
        val head1Bytes = server.headBytes!!.copyOf()
        val h1 = server.currentHead()!!
        a.store.saveHost(webdavHostReq("box2"))
        assertTrue(a.sync() is WebdavSyncOutcome.Synced)
        val h2 = server.currentHead()!!
        a.store.saveHost(webdavHostReq("box3"))

        server.objects.remove(WebdavHead.objectPath(1, h1.objectHash))
        server.headBytes = head1Bytes
        val paused = a.sync()
        assertTrue(paused is WebdavSyncOutcome.Paused)
        assertEquals("object_missing", (paused as WebdavSyncOutcome.Paused).reason)
        assertEquals("object_missing", a.state().pausedReason)
        assertEquals(1, a.state().pendingUpload)

        val forcedPull = a.webdav.forcePullPaused()
        assertTrue(forcedPull is WebdavSyncOutcome.Paused)
        assertEquals("object_missing", (forcedPull as WebdavSyncOutcome.Paused).reason)
        assertEquals("object_missing", a.state().pausedReason)
        assertEquals(2, a.state().webdavHeadRev)
        assertEquals(h2.objectHash, a.state().lastHeadHash)
        assertEquals(1, a.state().pendingUpload)
        assertEquals(listOf("box2", "box3", "boxA"), a.hostNames())

        val forcedUpload = a.webdav.forceUploadPaused()
        assertTrue(forcedUpload is WebdavSyncOutcome.Synced)
        val rev = (forcedUpload as WebdavSyncOutcome.Synced).uploadedRev!!
        assertTrue(rev > 2)
        val head = server.currentHead()!!
        assertEquals(rev, head.rev)
        assertEquals(h1.objectHash, head.parentHash)
        assertNull(a.state().pausedHeadRev)
        assertEquals(0, a.state().pendingUpload)
        assertEquals(rev, a.state().webdavHeadRev)
    }

    @Test
    fun `G4 forced upload unknown result reconciles before retry`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        a.store.saveHost(webdavHostReq("boxA"))
        a.configure()
        assertTrue(a.sync() is WebdavSyncOutcome.Synced)
        val h1 = server.currentHead()!!
        a.store.saveHost(webdavHostReq("box2"))
        assertTrue(a.sync() is WebdavSyncOutcome.Synced)
        a.store.saveHost(webdavHostReq("box3"))
        val forkPkg = a.sealCurrentAs(2)
        val forkHash = webdavSha256Hex(forkPkg)
        server.objects[WebdavHead.objectPath(2, forkHash)] = forkPkg
        server.headBytes = WebdavHead.build(
            rev = 2,
            deviceId = a.store.selfDevice().deviceId,
            objectHash = forkHash,
            parentHash = h1.objectHash,
            updatedAt = 100L,
        ).bytes()
        assertTrue(a.sync() is WebdavSyncOutcome.Paused)

        a.webdavFault = { tag -> if (tag == "webdav:after-head-put") throw IllegalStateException("kill") }
        assertTrue(runCatching { a.webdav.forceUploadPaused() }.isFailure)
        a.webdavFault = null
        val mid = a.state()
        assertEquals("fork", mid.pausedReason)
        assertNotNull(mid.inflightRev)
        assertNotNull(mid.inflightObjectHash)
        val forcedHead = server.currentHead()!!
        assertEquals(mid.inflightRev, forcedHead.rev)
        assertEquals(mid.inflightObjectHash, forcedHead.objectHash)
        assertEquals(1, mid.pendingUpload)

        server.resetCounters()
        val reconciled = a.sync()
        assertTrue(reconciled is WebdavSyncOutcome.Synced)
        assertEquals(0, server.objectPutCalls)
        assertEquals(0, server.headPutCalls)
        val done = a.state()
        assertNull(done.pausedHeadRev)
        assertNull(done.pausedHeadHash)
        assertNull(done.pausedReason)
        assertNull(done.inflightRev)
        assertEquals(forcedHead.rev, done.webdavHeadRev)
        assertEquals(forcedHead.objectHash, done.lastHeadHash)
        assertEquals(0, done.pendingUpload)

        // Explicit failure stays paused, clears inflight, consumes rev, retry skips rev.
        val server2 = FakeWebdavServer()
        val c = device("PhoneC", server2)
        c.setup()
        c.store.saveHost(webdavHostReq("boxA"))
        c.configure()
        assertTrue(c.sync() is WebdavSyncOutcome.Synced)
        val c1 = server2.currentHead()!!
        c.store.saveHost(webdavHostReq("box2"))
        assertTrue(c.sync() is WebdavSyncOutcome.Synced)
        c.store.saveHost(webdavHostReq("box3"))
        val cForkPkg = c.sealCurrentAs(2)
        val cForkHash = webdavSha256Hex(cForkPkg)
        server2.objects[WebdavHead.objectPath(2, cForkHash)] = cForkPkg
        server2.headBytes = WebdavHead.build(
            rev = 2,
            deviceId = c.store.selfDevice().deviceId,
            objectHash = cForkHash,
            parentHash = c1.objectHash,
            updatedAt = 100L,
        ).bytes()
        assertTrue(c.sync() is WebdavSyncOutcome.Paused)
        val revBeforeForce = c.state().rev
        server2.failHeadPutStatus = 500
        val failed = c.webdav.forceUploadPaused()
        assertTrue(failed is WebdavSyncOutcome.Failed)
        assertEquals(WebdavErrorCode.HTTP_ERROR, (failed as WebdavSyncOutcome.Failed).code)
        val afterFail = c.state()
        assertEquals("fork", afterFail.pausedReason)
        assertNull(afterFail.inflightRev)
        assertNull(afterFail.inflightObjectHash)
        assertEquals(revBeforeForce + 1, afterFail.rev)
        server2.failHeadPutStatus = null
        val retry = c.webdav.forceUploadPaused()
        assertTrue(retry is WebdavSyncOutcome.Synced)
        assertEquals(revBeforeForce + 2, (retry as WebdavSyncOutcome.Synced).uploadedRev)
        assertNull(c.state().pausedHeadRev)
        assertEquals(revBeforeForce + 2, server2.currentHead()!!.rev)
    }

    @Test
    fun `G4 retention keeps five protected objects and clear all keeps only head`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        a.store.saveHost(webdavHostReq("box0"))
        a.configure()
        assertTrue(a.sync() is WebdavSyncOutcome.Synced)
        val head1Hash = server.currentHead()!!.objectHash
        server.propfindSupported = false
        for (i in 1..6) {
            a.store.saveHost(webdavHostReq("box$i"))
            assertTrue(a.sync() is WebdavSyncOutcome.Synced)
        }
        assertEquals(7, server.objects.size)
        val head7 = server.currentHead()!!
        assertEquals(7, head7.rev)

        // Protect an old paused head object beyond the latest five.
        a.service.markPaused(1, head1Hash, "rollback")
        server.propfindSupported = true
        val cleaned = a.webdav.cleanupOldVersions().getOrThrow()
        assertEquals(1, cleaned)
        assertEquals(6, server.objects.size)
        assertTrue(server.objects.keys.any { it.contains(head1Hash) })
        assertTrue(server.objects.keys.none { it.contains("objects/2-") })
        assertTrue(server.objects.containsKey(WebdavHead.objectPath(7, head7.objectHash)))

        val cleared = a.webdav.clearAllOldVersions().getOrThrow()
        assertEquals(5, cleared)
        assertEquals(1, server.objects.size)
        assertTrue(server.objects.containsKey(WebdavHead.objectPath(7, head7.objectHash)))
        assertEquals(0, a.webdav.clearAllOldVersions().getOrThrow())
    }

    @Test
    fun `G4 revocation makes new object undecryptable with old passphrase and vice versa`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        a.store.saveHost(webdavHostReq("boxA"))
        a.configure()
        assertTrue(a.sync() is WebdavSyncOutcome.Synced)
        val h1 = server.currentHead()!!
        val pkg1 = server.objects[WebdavHead.objectPath(1, h1.objectHash)]!!

        val b = device("PhoneB", server)
        assertTrue(b.importFile(pkg1, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        b.configure()
        assertTrue(b.sync() is WebdavSyncOutcome.Synced)
        b.store.saveHost(webdavHostReq("boxB"))
        assertTrue(b.sync() is WebdavSyncOutcome.Synced)
        assertTrue(a.sync() is WebdavSyncOutcome.Synced)
        assertEquals(listOf("boxA", "boxB"), a.hostNames())
        val bDevice = a.store.selfDevice().let { self ->
            a.db.deviceDao().getAll().first { it.deviceId != self.deviceId }
        }
        assertEquals(2, a.db.deviceDao().getAll().size)

        val revoked = a.webdav.revokeDevice(
            deviceId = bDevice.deviceId,
            newPassphrase = "newpassphrase123",
            oldPassphrase = "passphrase123",
            webdavAck = true,
        ).getOrThrow()
        assertTrue(revoked.rotated)
        assertEquals(1, a.state().pendingUpload)
        assertNotNull(a.db.deviceDao().getByDeviceId(bDevice.deviceId)!!.revokedAt)

        val rotatedOut = a.sync()
        assertTrue(rotatedOut is WebdavSyncOutcome.Synced)
        val newHead = server.currentHead()!!
        assertTrue(newHead.rev > 2)
        val newPkg = server.objects[WebdavHead.objectPath(newHead.rev, newHead.objectHash)]!!
        // Old object still decrypts with old passphrase.
        assertTrue(a.unpack(pkg1, "passphrase123").contains("boxA"))
        // New object decrypts with new passphrase only.
        assertTrue(a.unpack(newPkg, "newpassphrase123").contains("boxB"))
        assertTrue(runCatching { a.unpack(newPkg, "passphrase123") }.isFailure)
        assertTrue(runCatching { a.unpack(pkg1, "newpassphrase123") }.isFailure)
        // Old device cannot decrypt the new head with its old VMK.
        val oldDeviceOut = b.sync()
        assertTrue(oldDeviceOut is WebdavSyncOutcome.NeedsPassphrase)
        assertEquals(PassphraseReason.VMK_CHANGED, (oldDeviceOut as WebdavSyncOutcome.NeedsPassphrase).reason)
        assertEquals(listOf("boxA", "boxB"), b.hostNames())
    }
}
