package com.justnpcx.starveil.feature.ssh.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.SshKsMode
import com.justnpcx.starveil.core.model.SshProxyState
import com.justnpcx.starveil.feature.ssh.data.SshEntityTypes
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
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
class WebdavSyncServiceTest {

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
    fun `G1 full flow uploads ciphertext and second device pulls merge`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        a.store.saveHost(webdavHostReq("boxA", address = "10.1.2.3", username = "alice"))
        assertTrue(a.configure().isSuccess)
        assertTrue(a.webdav.testConnection() is WebdavTestOutcome.Success)
        val first = a.sync()
        assertTrue(first is WebdavSyncOutcome.Synced)
        assertEquals(1, (first as WebdavSyncOutcome.Synced).uploadedRev)
        val head = server.currentHead()!!
        assertEquals(1, head.rev)
        assertNull(head.parentHash)
        val pkg = server.objects[WebdavHead.objectPath(1, head.objectHash)]!!
        assertEquals(head.objectHash, webdavSha256Hex(pkg))
        val headText = String(server.headBytes!!, Charsets.UTF_8)
        assertFalse(headText.contains("boxA"))
        assertFalse(headText.contains("10.1.2.3"))
        assertFalse(headText.contains("alice"))
        val pkgText = String(pkg, Charsets.ISO_8859_1)
        assertFalse(pkgText.contains("boxA"))
        assertFalse(pkgText.contains("10.1.2.3"))
        assertFalse(pkgText.contains("alice"))
        val stateA = a.state()
        assertEquals(1, stateA.webdavHeadRev)
        assertEquals(head.objectHash, stateA.lastHeadHash)
        assertEquals(0, stateA.pendingUpload)

        // Second device onboards via the encrypted package, then syncs WebDAV.
        val exported = a.exportFile()
        val b = device("PhoneB", server)
        assertTrue(b.importFile(exported.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        assertEquals(listOf("boxA"), b.hostNames())
        assertTrue(b.configure().isSuccess)
        val bPull = b.sync()
        assertTrue(bPull is WebdavSyncOutcome.Synced)
        val stateB = b.state()
        assertEquals(1, stateB.webdavHeadRev)
        assertEquals(head.objectHash, stateB.lastHeadHash)
        assertEquals(listOf("boxA"), b.hostNames())

        // A adds a record and uploads a new rev; B adds a record, pulls and uploads.
        a.store.saveHost(webdavHostReq("boxB", address = "10.1.2.4"))
        val aSecond = a.sync()
        assertTrue(aSecond is WebdavSyncOutcome.Synced)
        val revA2 = (aSecond as WebdavSyncOutcome.Synced).uploadedRev!!
        assertTrue(revA2 > 1)
        val head2 = server.currentHead()!!
        assertEquals(revA2, head2.rev)
        assertEquals(head.objectHash, head2.parentHash)

        b.store.saveHost(webdavHostReq("boxC", address = "10.1.2.5"))
        val bMerge = b.sync()
        assertTrue(bMerge is WebdavSyncOutcome.Synced)
        assertEquals(listOf("boxA", "boxB", "boxC"), b.hostNames())
        val stateB2 = b.state()
        assertEquals(server.currentHead()!!.rev, stateB2.webdavHeadRev)
        assertEquals(server.currentHead()!!.objectHash, stateB2.lastHeadHash)
        assertEquals(0, stateB2.pendingUpload)

        val aMerge = a.sync()
        assertTrue(aMerge is WebdavSyncOutcome.Synced)
        assertEquals(listOf("boxA", "boxB", "boxC"), a.hostNames())
        assertEquals(server.currentHead()!!.rev, a.state().webdavHeadRev)
    }

    @Test
    fun `G3 route matrix six cells and blocked explicit`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        a.store.saveHost(webdavHostReq("boxA"))
        a.configure()
        val endpoint = a.dial.endpoint!!

        // KS Off + stopped -> Direct.
        a.proxy.ks.value = SshKsMode.Off
        a.proxy.state.value = SshProxyState.Stopped
        val directTest = a.webdav.testConnection()
        assertTrue(directTest is WebdavTestOutcome.Success)
        assertEquals(WebdavRoute.Direct, (directTest as WebdavTestOutcome.Success).route)
        val directSync = a.sync()
        assertTrue(directSync is WebdavSyncOutcome.Synced)
        assertEquals(WebdavRoute.Direct, (directSync as WebdavSyncOutcome.Synced).route)
        assertEquals(WebdavRoute.Direct, server.routes.last())

        // Proxy running -> ViaProxy for all three KS modes.
        a.proxy.state.value = SshProxyState.Running
        for (ks in SshKsMode.entries) {
            a.proxy.ks.value = ks
            val outcome = a.webdav.testConnection()
            assertTrue(outcome is WebdavTestOutcome.Success)
            val route = (outcome as WebdavTestOutcome.Success).route
            assertTrue(route is WebdavRoute.ViaProxy)
            assertEquals("proxy", route.wire)
        }
        // Missing endpoint while running -> blocked endpoint.
        a.dial.endpoint = null
        val missing = a.webdav.testConnection()
        assertTrue(missing is WebdavTestOutcome.Failure)
        assertEquals(WebdavErrorCode.BLOCKED, (missing as WebdavTestOutcome.Failure).code)
        assertEquals(WebdavBlockReason.PROXY_ENDPOINT_UNAVAILABLE, missing.blockReason)
        a.dial.endpoint = endpoint

        // Proxy stopped with blocking KS -> blocked, no request leaves the device.
        a.proxy.state.value = SshProxyState.Stopped
        for (ks in listOf(SshKsMode.BlockWhenDisconnected, SshKsMode.AlwaysBlock)) {
            a.proxy.ks.value = ks
            val before = server.requests.size
            val test = a.webdav.testConnection()
            assertTrue(test is WebdavTestOutcome.Failure)
            assertEquals(WebdavErrorCode.BLOCKED, (test as WebdavTestOutcome.Failure).code)
            assertEquals(WebdavBlockReason.KS_BLOCKED_NO_PROXY, test.blockReason)
            a.store.saveHost(webdavHostReq("pending-$ks"))
            val sync = a.sync()
            assertTrue(sync is WebdavSyncOutcome.Failed)
            assertEquals(WebdavErrorCode.BLOCKED, (sync as WebdavSyncOutcome.Failed).code)
            assertEquals(WebdavBlockReason.KS_BLOCKED_NO_PROXY, sync.blockReason)
            assertEquals(before, server.requests.size)
            assertTrue(a.webdav.config()!!.lastResult!!.startsWith("failed:blocked"))
        }
    }

    @Test
    fun `G3 http rejected and config password wrapped`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        val bad = a.configure(url = "http://dav.example.com/dav")
        assertTrue(bad.isFailure)
        assertEquals(WebdavErrorCode.INSECURE_HTTP, (bad.exceptionOrNull() as WebdavException).code)
        assertNull(a.webdav.config())
        assertTrue(a.configure(url = "https://dav.example.com/dav", password = "secret").isSuccess)
        val cfg = a.webdav.config()!!
        assertEquals("https://dav.example.com/dav", cfg.url)
        assertEquals("user", cfg.username)
        assertFalse(String(cfg.passwordCiphertext!!, Charsets.ISO_8859_1).contains("secret"))
        // Keeps stored password when omitted.
        assertTrue(a.configure(password = null).isSuccess)
        assertEquals(cfg.passwordCiphertext!!.toList(), a.webdav.config()!!.passwordCiphertext!!.toList())
    }

    @Test
    fun `G2 object written head failure retry skips consumed rev`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        a.store.saveHost(webdavHostReq("boxA"))
        a.configure()
        assertTrue(a.sync() is WebdavSyncOutcome.Synced)
        val h1 = server.currentHead()!!
        a.store.saveHost(webdavHostReq("boxB"))
        server.failHeadPutOnceStatus = 500
        val failed = a.sync()
        assertTrue(failed is WebdavSyncOutcome.Failed)
        assertEquals(WebdavErrorCode.HTTP_ERROR, (failed as WebdavSyncOutcome.Failed).code)
        assertEquals("head_500", failed.detail)
        val afterFail = a.state()
        assertEquals(1, afterFail.webdavHeadRev)
        assertEquals(h1.objectHash, afterFail.lastHeadHash)
        assertEquals(1, afterFail.pendingUpload)
        assertNull(afterFail.inflightRev)
        assertNull(afterFail.inflightObjectHash)
        assertEquals(2, afterFail.rev)
        assertEquals(1, server.objects.keys.count { it.contains("objects/2-") })
        assertEquals(h1.objectHash, server.currentHead()!!.objectHash)

        val retry = a.sync()
        assertTrue(retry is WebdavSyncOutcome.Synced)
        assertEquals(3, (retry as WebdavSyncOutcome.Synced).uploadedRev)
        val h3 = server.currentHead()!!
        assertEquals(3, h3.rev)
        assertEquals(h1.objectHash, h3.parentHash)
        assertTrue(server.objects.keys.any { it.contains("objects/2-") })
        assertTrue(server.objects.keys.any { it.contains("objects/3-") })
        val done = a.state()
        assertEquals(3, done.webdavHeadRev)
        assertEquals(h3.objectHash, done.lastHeadHash)
        assertEquals(0, done.pendingUpload)
    }

    @Test
    fun `G2 head success then process kill reconciles without reupload or self merge`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        a.store.saveHost(webdavHostReq("boxA"))
        a.configure()
        assertTrue(a.sync() is WebdavSyncOutcome.Synced)
        val h1 = server.currentHead()!!
        a.store.saveHost(webdavHostReq("boxB"))
        a.webdavFault = { tag -> if (tag == "webdav:after-head-put") throw IllegalStateException("kill") }
        assertTrue(runCatching { a.sync() }.isFailure)
        a.webdavFault = null
        val killed = a.state()
        assertEquals(2, killed.inflightRev)
        assertNotNull(killed.inflightObjectHash)
        assertEquals(1, killed.webdavHeadRev)
        assertEquals(1, killed.pendingUpload)
        val h2 = server.currentHead()!!
        assertEquals(2, h2.rev)
        assertEquals(killed.inflightObjectHash, h2.objectHash)
        assertEquals(listOf("boxA", "boxB"), a.hostNames())

        server.resetCounters()
        val reconciled = a.sync()
        assertTrue(reconciled is WebdavSyncOutcome.Synced)
        assertEquals(0, server.objectPutCalls)
        assertEquals(0, server.headPutCalls)
        val done = a.state()
        assertEquals(2, done.webdavHeadRev)
        assertEquals(h2.objectHash, done.lastHeadHash)
        assertEquals(0, done.pendingUpload)
        assertNull(done.inflightRev)
        assertNull(done.inflightObjectHash)
        assertEquals(listOf("boxA", "boxB"), a.hostNames())
        assertEquals(2, server.objects.size)
    }

    @Test
    fun `G2 head protocol validation failures pause without merge`() = runBlocking {
        val cases = listOf(
            "canonical",
            "object_name",
            "object_hash",
            "envelope_rev",
            "parent_self",
        )
        for (kind in cases) {
            val server = FakeWebdavServer()
            val a = device("Phone-$kind", server)
            a.setup()
            a.store.saveHost(webdavHostReq("boxA"))
            a.configure()
            assertTrue(a.sync() is WebdavSyncOutcome.Synced)
            val h1 = server.currentHead()!!
            val pkg1 = server.objects[WebdavHead.objectPath(1, h1.objectHash)]!!
            val devId = a.store.selfDevice().deviceId
            a.store.saveHost(webdavHostReq("localPending"))
            server.resetCounters()
            when (kind) {
                "canonical" -> {
                    val head = WebdavHead.build(2, devId, "c".repeat(64), h1.objectHash, 100L)
                    server.headBytes = head.canonicalJson().replace(",\"rev\":2", ", \"rev\":2").toByteArray()
                }
                "object_name" -> {
                    val head = WebdavHead.build(2, devId, "c".repeat(64), h1.objectHash, 100L)
                    server.headBytes = head.canonicalJson()
                        .replace("objects/2-", "objects/9-")
                        .toByteArray()
                }
                "object_hash" -> {
                    val head = WebdavHead.build(2, devId, "c".repeat(64), h1.objectHash, 100L)
                    server.headBytes = head.bytes()
                    server.objects[WebdavHead.objectPath(2, "c".repeat(64))] = "not-matching-hash".toByteArray()
                }
                "envelope_rev" -> {
                    val hash = webdavSha256Hex(pkg1)
                    server.objects[WebdavHead.objectPath(2, hash)] = pkg1
                    val head = WebdavHead.build(2, devId, hash, h1.objectHash, 100L)
                    server.headBytes = head.bytes()
                }
                "parent_self" -> {
                    val hash = "d".repeat(64)
                    val head = WebdavHead(
                        deviceId = devId,
                        objectHash = hash,
                        objectName = WebdavHead.objectName(2, hash),
                        parentHash = hash,
                        rev = 2,
                        updatedAt = 100L,
                    )
                    server.headBytes = head.canonicalJson().toByteArray()
                }
            }
            val out = a.sync()
            assertTrue("$kind should pause, got $out", out is WebdavSyncOutcome.Paused)
            assertEquals("head_mismatch", (out as WebdavSyncOutcome.Paused).reason)
            val state = a.state()
            assertEquals(1, state.webdavHeadRev)
            assertEquals(h1.objectHash, state.lastHeadHash)
            assertEquals(1, state.pendingUpload)
            assertEquals(2, state.pausedHeadRev)
            assertNotNull(state.pausedHeadHash)
            assertEquals("head_mismatch", state.pausedReason)
            assertFalse(a.hostNames().contains("mergedFromInvalid"))
            assertEquals(0, server.objectPutCalls)
            assertEquals(0, server.headPutCalls)
            assertTrue(server.requests.none { it.method == "PUT" })
        }
    }

    @Test
    fun `G2 unread head does not allocate rev`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        a.store.saveHost(webdavHostReq("boxA"))
        a.configure()
        assertTrue(a.sync() is WebdavSyncOutcome.Synced)
        a.store.saveHost(webdavHostReq("boxB"))
        val revBefore = a.state().rev
        server.failGetHeadStatus = 500
        server.resetCounters()
        val out = a.sync()
        assertTrue(out is WebdavSyncOutcome.Failed)
        assertEquals(WebdavErrorCode.HTTP_ERROR, (out as WebdavSyncOutcome.Failed).code)
        assertEquals("head_500", out.detail)
        assertEquals(revBefore, a.state().rev)
        assertEquals(0, server.objectPutCalls)
        assertEquals(0, server.headPutCalls)
        assertTrue(server.requests.none { it.method == "PUT" })
        server.failGetHeadStatus = null
    }

    @Test
    fun `G2 ETag supported conflict merges then retries with new rev`() = runBlocking {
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

        a.store.saveHost(webdavHostReq("boxA2"))
        val aPkg = a.sealCurrentAs(3)
        val aHash = webdavSha256Hex(aPkg)
        server.objects[WebdavHead.objectPath(3, aHash)] = aPkg
        val aHead = WebdavHead.build(
            rev = 3,
            deviceId = a.store.selfDevice().deviceId,
            objectHash = aHash,
            parentHash = h1.objectHash,
            updatedAt = 100L,
        )
        b.store.saveHost(webdavHostReq("boxB2"))
        var raced = false
        server.onBeforeHeadPut = {
            if (!raced) {
                raced = true
                server.headBytes = aHead.bytes()
            }
        }
        server.resetCounters()
        val out = b.sync()
        assertTrue(out is WebdavSyncOutcome.Synced)
        val synced = out as WebdavSyncOutcome.Synced
        assertEquals(4, synced.uploadedRev)
        val head = server.currentHead()!!
        assertEquals(4, head.rev)
        assertEquals(aHead.objectHash, head.parentHash)
        assertTrue(server.requests.filter { it.method == "PUT" && it.relativePath == WebdavHead.HEAD_FILE }
            .any { it.headers.keys.any { k -> k.equals("If-Match", true) } })
        val state = b.state()
        assertEquals(4, state.webdavHeadRev)
        assertEquals(head.objectHash, state.lastHeadHash)
        assertEquals(0, state.pendingUpload)
        assertNull(state.pausedHeadRev)
        // A later pull gets B's new rev and both edits.
        val aSync = a.sync()
        assertTrue(aSync is WebdavSyncOutcome.Synced)
        assertEquals(listOf("boxA", "boxA2", "boxB2"), a.hostNames())
    }

    @Test
    fun `G2 unsupported If-Match write overwritten merges and retransmits no loss`() = runBlocking {
        val server = FakeWebdavServer()
        server.etagEnabled = false
        server.ifMatchEnabled = false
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

        a.store.saveHost(webdavHostReq("boxA2"))
        val aPkg = a.sealCurrentAs(3)
        val aHash = webdavSha256Hex(aPkg)
        server.objects[WebdavHead.objectPath(3, aHash)] = aPkg
        val aHead = WebdavHead.build(
            rev = 3,
            deviceId = a.store.selfDevice().deviceId,
            objectHash = aHash,
            parentHash = h1.objectHash,
            updatedAt = 100L,
        )
        b.store.saveHost(webdavHostReq("boxB2"))
        var raced = false
        server.onAfterHeadPut = {
            if (!raced) {
                raced = true
                // Another device overwrote head right after our PUT; no If-Match
                // support means the server accepted ours then the other write.
                server.headBytes = aHead.bytes()
            }
        }
        server.resetCounters()
        val out = b.sync()
        assertTrue(out is WebdavSyncOutcome.Synced)
        val synced = out as WebdavSyncOutcome.Synced
        assertEquals(4, synced.uploadedRev)
        val head = server.currentHead()!!
        assertEquals(4, head.rev)
        assertEquals(aHead.objectHash, head.parentHash)
        val state = b.state()
        assertEquals(4, state.webdavHeadRev)
        assertEquals(head.objectHash, state.lastHeadHash)
        assertEquals(0, state.pendingUpload)
        assertNull(state.pausedHeadRev)
        assertTrue(server.requests.none { it.headers.keys.any { k -> k.equals("If-Match", true) } })
        assertTrue(server.objects.keys.any { it.contains("objects/2-") })
        assertTrue(server.objects.keys.any { it.contains("objects/4-") })
        // Local pending and remote edits both survive.
        val merged = b.hostNames()
        assertEquals(listOf("boxA", "boxA2", "boxB2"), merged)
        // Server head is valid and carries both.
        val finalPkg = server.objects[WebdavHead.objectPath(4, head.objectHash)]!!
        assertTrue(b.unpack(finalPkg).contains("boxB2"))
    }

    @Test
    fun `G2 reread old fork head stops retry and pauses without auto merge`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        a.store.saveHost(webdavHostReq("boxA"))
        a.configure()
        assertTrue(a.sync() is WebdavSyncOutcome.Synced)
        val h1 = server.currentHead()!!
        val forkPkg = a.sealCurrentAs(1)
        val forkHash = webdavSha256Hex(forkPkg)
        server.objects[WebdavHead.objectPath(1, forkHash)] = forkPkg
        val forkHead = WebdavHead.build(
            rev = 1,
            deviceId = a.store.selfDevice().deviceId,
            objectHash = forkHash,
            parentHash = null,
            updatedAt = 100L,
        )
        a.store.saveHost(webdavHostReq("boxA2"))
        var raced = false
        server.onBeforeHeadPut = {
            if (!raced) {
                raced = true
                server.headBytes = forkHead.bytes()
            }
        }
        server.resetCounters()
        val out = a.sync()
        assertTrue(out is WebdavSyncOutcome.Paused)
        val paused = out as WebdavSyncOutcome.Paused
        assertEquals(1, paused.headRev)
        assertEquals(forkHash, paused.headHash)
        assertEquals("fork", paused.reason)
        val state = a.state()
        assertEquals(1, state.webdavHeadRev)
        assertEquals(h1.objectHash, state.lastHeadHash)
        assertEquals(1, state.pendingUpload)
        assertEquals(1, state.pausedHeadRev)
        assertEquals(forkHash, state.pausedHeadHash)
        assertEquals("fork", state.pausedReason)
        assertEquals(forkHead.canonicalJson(), String(server.headBytes!!, Charsets.UTF_8))
        assertEquals(1, server.headPutCalls)
        assertTrue(server.requests.none {
            it.method == "GET" && it.relativePath.startsWith(WebdavHead.OBJECTS_PREFIX)
        })
    }

    @Test
    fun `G2 retry limit stops after three retries`() = runBlocking {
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

        // Prebuild valid higher heads that a racing writer keeps installing.
        val queue = ArrayDeque<ByteArray>()
        for (rev in listOf(3, 5, 7, 9)) {
            val pkg = a.sealCurrentAs(rev)
            val hash = webdavSha256Hex(pkg)
            server.objects[WebdavHead.objectPath(rev, hash)] = pkg
            queue.addLast(
                WebdavHead.build(
                    rev = rev,
                    deviceId = a.store.selfDevice().deviceId,
                    objectHash = hash,
                    parentHash = null,
                    updatedAt = 100L,
                ).bytes(),
            )
        }
        b.store.saveHost(webdavHostReq("boxB2"))
        server.onAfterHeadPut = {
            val next = queue.removeFirstOrNull()
            if (next != null) server.headBytes = next
        }
        server.resetCounters()
        val out = b.sync()
        assertTrue(out is WebdavSyncOutcome.Failed)
        val failed = out as WebdavSyncOutcome.Failed
        assertEquals(WebdavErrorCode.CONFLICT, failed.code)
        assertEquals("retry_limit", failed.detail)
        assertEquals(4, server.headPutCalls)
        assertEquals(1, b.state().pendingUpload)
        assertNull(b.state().inflightRev)
        assertTrue(server.headPutCalls <= 4)
    }

    @Test
    fun `G5 inflight head not updated clears inflight and redoes with new rev`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        a.store.saveHost(webdavHostReq("boxA"))
        a.configure()
        assertTrue(a.sync() is WebdavSyncOutcome.Synced)
        a.store.saveHost(webdavHostReq("boxB"))
        a.webdavFault = { tag -> if (tag == "webdav:after-object") throw IllegalStateException("kill") }
        assertTrue(runCatching { a.sync() }.isFailure)
        a.webdavFault = null
        val mid = a.state()
        assertEquals(2, mid.inflightRev)
        assertNotNull(mid.inflightObjectHash)
        assertEquals(1, mid.webdavHeadRev)
        val headAfterKill = server.currentHead()!!
        assertEquals(1, headAfterKill.rev)
        val out = a.sync()
        assertTrue(out is WebdavSyncOutcome.Synced)
        assertEquals(3, (out as WebdavSyncOutcome.Synced).uploadedRev)
        val done = a.state()
        assertEquals(3, done.webdavHeadRev)
        assertNull(done.inflightRev)
        assertNull(done.inflightObjectHash)
        assertEquals(0, done.pendingUpload)
        assertEquals(3, server.currentHead()!!.rev)
        assertEquals(listOf("boxA", "boxB"), a.hostNames())
        assertTrue(server.objects.keys.any { it.contains("objects/2-") })
        assertTrue(server.objects.keys.any { it.contains("objects/3-") })
    }

    @Test
    fun `G5 inflight head changed to another value reclassifies`() = runBlocking {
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
        b.store.saveHost(webdavHostReq("boxB2"))
        assertTrue(b.sync() is WebdavSyncOutcome.Synced)
        assertEquals(2, server.currentHead()!!.rev)

        a.store.saveHost(webdavHostReq("boxA2"))
        a.webdavFault = { tag -> if (tag == "webdav:after-object") throw IllegalStateException("kill") }
        assertTrue(runCatching { a.sync() }.isFailure)
        a.webdavFault = null
        assertEquals(3, a.state().inflightRev)
        // Other device uploads a different object at head rev 3 while A is down.
        b.store.saveHost(webdavHostReq("boxB3"))
        assertTrue(b.sync() is WebdavSyncOutcome.Synced)
        val headB = server.currentHead()!!
        assertEquals(3, headB.rev)
        val out = a.sync()
        assertTrue(out is WebdavSyncOutcome.Synced)
        assertEquals(4, (out as WebdavSyncOutcome.Synced).uploadedRev)
        val state = a.state()
        assertEquals(4, state.webdavHeadRev)
        assertNull(state.inflightRev)
        assertNull(state.inflightObjectHash)
        assertEquals(0, state.pendingUpload)
        assertEquals(listOf("boxA", "boxA2", "boxB2", "boxB3"), a.hostNames())
    }

    @Test
    fun `G5 local change during upload keeps pending`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        a.store.saveHost(webdavHostReq("boxA"))
        a.configure()
        val prepared = a.service.prepareWebdavPublish(parentHash = null, readHeadRev = 0, now = a.now)
        a.service.registerInflight(prepared)
        val state = a.state()
        a.db.syncStateDao().upsert(
            state.copy(
                localChangeCounter = state.localChangeCounter + 1,
                pendingUpload = 1,
            ),
        )
        a.service.completeWebdavPublish(prepared, a.now)
        assertEquals(1, a.state().pendingUpload)
        assertNull(a.state().inflightRev)
        assertEquals(prepared.rev, a.state().webdavHeadRev)
    }

    @Test
    fun `G5 file export raises max seen then lower WebDAV head merges normally`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        a.store.saveHost(webdavHostReq("boxA"))
        a.configure()
        assertTrue(a.sync() is WebdavSyncOutcome.Synced)
        val h1 = server.currentHead()!!
        val pkg1 = server.objects[WebdavHead.objectPath(1, h1.objectHash)]!!
        // File exports push max_seen_rev to 3 while webdav_head_rev stays 1.
        a.exportFile()
        a.exportFile()
        assertEquals(3, a.state().maxSeenRev)
        assertEquals(1, a.state().webdavHeadRev)

        val c = device("PhoneC", server)
        assertTrue(c.importFile(pkg1, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        c.configure()
        c.store.saveHost(webdavHostReq("boxC"))
        val cOut = c.sync()
        assertTrue(cOut is WebdavSyncOutcome.Synced)
        assertEquals(2, (cOut as WebdavSyncOutcome.Synced).uploadedRev)
        assertEquals(2, server.currentHead()!!.rev)

        val aOut = a.sync()
        assertTrue(aOut is WebdavSyncOutcome.Synced)
        assertEquals(2, (aOut as WebdavSyncOutcome.Synced).mergedRev)
        val state = a.state()
        assertNull(state.pausedHeadRev)
        assertNull(state.pausedHeadHash)
        assertEquals(2, state.webdavHeadRev)
        assertEquals(server.currentHead()!!.objectHash, state.lastHeadHash)
        assertTrue(state.maxSeenRev >= 3)
        assertEquals(listOf("boxA", "boxC"), a.hostNames())
    }

    @Test
    fun `G5 tombstone propagates via WebDAV and stays after ack`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        val hostId = a.store.saveHost(webdavHostReq("boxA")).uuid
        a.configure()
        assertTrue(a.sync() is WebdavSyncOutcome.Synced)
        val h1 = server.currentHead()!!
        val pkg1 = server.objects[WebdavHead.objectPath(1, h1.objectHash)]!!
        val b = device("PhoneB", server)
        assertTrue(b.importFile(pkg1, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        b.configure()
        assertTrue(b.sync() is WebdavSyncOutcome.Synced)
        assertEquals(listOf("boxA"), b.hostNames())

        a.store.deleteHost(hostId)
        val out = a.sync()
        assertTrue(out is WebdavSyncOutcome.Synced)
        val headRev = server.currentHead()!!.rev
        assertTrue(headRev > 1)
        val tombA = a.store.tombstones().single()
        assertEquals(headRev, tombA.rev)
        assertTrue(a.unpack(server.objects[WebdavHead.objectPath(headRev, server.currentHead()!!.objectHash)]!!)
            .contains("\"rev\":$headRev"))

        val bOut = b.sync()
        assertTrue(bOut is WebdavSyncOutcome.Synced)
        assertEquals(emptyList<String>(), b.hostNames())
        val tombB = b.store.tombstones().single()
        assertEquals(SshEntityTypes.HOST, tombB.entityType)
        assertEquals(hostId, tombB.uuid)
        assertEquals(headRev, tombB.rev)
        // Ack watermark advanced, tombstone not GC'd by ack.
        val stateB = b.state()
        assertEquals(headRev, stateB.webdavHeadRev)
        assertTrue(b.store.tombstones().isNotEmpty())
    }

    @Test
    fun `G5 T2 off to on forces re-pull current head to restore subscription record`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        a.sub.blob = "{\"v\":1,\"subscriptions\":[{\"name\":\"S\",\"url\":\"http://127.0.0.1:1/base\"}]}"
            .toByteArray()
        a.service.setSubscriptionSyncEnabled(true, a.now)
        a.store.saveHost(webdavHostReq("boxA"))
        a.configure()
        assertTrue(a.sync() is WebdavSyncOutcome.Synced)
        val h1 = server.currentHead()!!
        val pkg1 = server.objects[WebdavHead.objectPath(1, h1.objectHash)]!!

        val b = device("PhoneB", server)
        // T2 is off on B: file import skips the subscription record.
        assertTrue(b.importFile(pkg1, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        assertNull(b.sub.blob)
        assertEquals(0, b.state().subscriptionSyncEnabled)
        b.configure()
        assertTrue(b.sync() is WebdavSyncOutcome.Synced)
        assertNull(b.sub.blob)
        assertEquals(1, b.state().webdavHeadRev)
        assertEquals(h1.objectHash, b.state().lastHeadHash)

        server.resetCounters()
        val out = b.webdav.setSubscriptionSyncEnabled(true, b.now)
        assertNotNull(out)
        assertTrue(out is WebdavSyncOutcome.Synced)
        assertTrue(String(b.sub.blob!!).contains("/base"))
        assertEquals(1, b.state().subscriptionSyncEnabled)
        assertEquals(1, b.state().webdavHeadRev)
        assertEquals(h1.objectHash, b.state().lastHeadHash)
        assertEquals(0, server.objectPutCalls)
        assertEquals(0, server.headPutCalls)
        assertEquals(listOf("boxA"), b.hostNames())
    }
}
