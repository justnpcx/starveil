package com.justnpcx.starveil.feature.ssh.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class WebdavAutoSyncTest {

    private lateinit var context: Context
    private val devices = mutableListOf<WebdavTestDevice>()
    private val scopes = mutableListOf<CoroutineScope>()
    private val fast = SshEnvelope.KdfParams(mKiB = 8 * 1024, t = 1, p = 1)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
        scopes.clear()
        devices.forEach { runCatching { it.close() } }
        devices.clear()
    }

    private fun device(name: String, server: FakeWebdavServer): WebdavTestDevice =
        WebdavTestDevice(context, name, server, fast).also { devices += it }

    private fun scope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }

    private suspend fun waitUntil(timeoutMs: Long = 5_000, condition: suspend () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            delay(20)
        }
        assertTrue("condition not met within ${timeoutMs}ms", condition())
    }

    @Test
    fun `auto sync off never uploads and enabling it while foreground syncs immediately`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        a.store.saveHost(webdavHostReq("boxA"))
        assertTrue(a.configure(autoSync = false).isSuccess)
        val fg = MutableStateFlow(false)
        val auto = WebdavAutoSync(a.webdav, a.db, a.keyManager)
        auto.foreground = fg
        auto.debounceMs = 50
        auto.testScope = scope()
        auto.start()
        fg.value = true
        delay(400)
        assertEquals(0, server.headPutCalls)
        assertNull(server.currentHead())
        assertNull(a.webdav.config()!!.lastResult)

        assertTrue(a.webdav.setAutoSync(true).isSuccess)
        waitUntil { server.currentHead() != null }
        assertEquals(1, server.currentHead()!!.rev)
        assertEquals(listOf("boxA"), a.hostNames())
        assertEquals(0, a.state().pendingUpload)
    }

    @Test
    fun `foreground return uploads immediately and later changes debounce thirty seconds`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        a.store.saveHost(webdavHostReq("boxA"))
        assertTrue(a.configure(autoSync = true).isSuccess)
        val fg = MutableStateFlow(false)
        val auto = WebdavAutoSync(a.webdav, a.db, a.keyManager)
        auto.foreground = fg
        auto.debounceMs = 400
        auto.testScope = scope()
        auto.start()
        delay(200)
        assertNull(server.currentHead())

        fg.value = true
        waitUntil { server.currentHead()?.rev == 1 }
        assertEquals(1, server.headPutCalls)

        a.store.saveHost(webdavHostReq("boxB"))
        delay(150)
        assertEquals(1, server.currentHead()!!.rev)
        a.store.saveHost(webdavHostReq("boxC"))
        delay(150)
        assertEquals(1, server.currentHead()!!.rev)
        assertEquals(1, server.headPutCalls)

        waitUntil { server.currentHead()?.rev == 2 }
        assertEquals(2, server.headPutCalls)
        assertEquals(listOf("boxA", "boxB", "boxC"), a.hostNames())
        delay(500)
        assertEquals(2, server.headPutCalls)
        assertEquals(2, server.currentHead()!!.rev)
    }

    @Test
    fun `pending upload left in background resumes on next foreground`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        a.store.saveHost(webdavHostReq("boxA"))
        assertTrue(a.configure(autoSync = true).isSuccess)
        val fg = MutableStateFlow(false)
        val auto = WebdavAutoSync(a.webdav, a.db, a.keyManager)
        auto.foreground = fg
        auto.debounceMs = 50
        auto.testScope = scope()
        auto.start()
        delay(200)

        a.store.saveHost(webdavHostReq("boxB"))
        delay(250)
        assertNull(server.currentHead())
        assertEquals(1, a.state().pendingUpload)

        fg.value = true
        waitUntil { server.currentHead()?.rev == 1 }
        assertEquals(listOf("boxA", "boxB"), a.hostNames())
        assertEquals(0, a.state().pendingUpload)
    }

    @Test
    fun `locked vault does not auto sync`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        a.store.saveHost(webdavHostReq("boxA"))
        assertTrue(a.configure(autoSync = true).isSuccess)
        a.keyManager.lock()
        val fg = MutableStateFlow(false)
        val auto = WebdavAutoSync(a.webdav, a.db, a.keyManager)
        auto.foreground = fg
        auto.debounceMs = 50
        auto.testScope = scope()
        auto.start()
        delay(150)
        fg.value = true
        delay(400)
        assertEquals(0, server.headPutCalls)
        assertNull(server.currentHead())
    }

    @Test
    fun `paused auto sync only re-reads head and never uploads`() = runBlocking {
        val server = FakeWebdavServer()
        val a = device("PhoneA", server)
        a.setup()
        a.store.saveHost(webdavHostReq("boxA"))
        assertTrue(a.configure(autoSync = true).isSuccess)
        val fg = MutableStateFlow(false)
        val auto = WebdavAutoSync(a.webdav, a.db, a.keyManager)
        auto.foreground = fg
        auto.debounceMs = 50
        auto.testScope = scope()
        auto.start()
        delay(150)
        fg.value = true
        waitUntil { server.currentHead()?.rev == 1 }
        assertEquals(1, server.headPutCalls)
        assertEquals(1, server.objectPutCalls)
        val putsBefore = server.requests.count { it.method == "PUT" }

        // Server head becomes a same-rev fork while the app is backgrounded.
        fg.value = false
        delay(150)
        val forkHash = "e".repeat(64)
        server.objects[WebdavHead.objectPath(1, forkHash)] = "fork".toByteArray()
        server.setHeadOnly(
            WebdavHead.build(
                rev = 1,
                deviceId = a.store.selfDevice().deviceId,
                objectHash = forkHash,
                parentHash = null,
                updatedAt = 200L,
            ),
        )
        fg.value = true
        waitUntil { a.state().pausedReason != null }
        assertEquals("fork", a.state().pausedReason)
        assertEquals(1, a.state().pausedHeadRev)
        assertEquals(1, server.headPutCalls)
        assertEquals(1, server.objectPutCalls)
        assertEquals(putsBefore, server.requests.count { it.method == "PUT" })
        assertNotNull(a.webdav.config()!!.lastResult)
    }
}
