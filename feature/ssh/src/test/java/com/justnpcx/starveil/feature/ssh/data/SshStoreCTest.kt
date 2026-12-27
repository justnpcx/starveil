package com.justnpcx.starveil.feature.ssh.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.feature.ssh.crypto.SecretCipher
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private class FakeCipherC : SecretCipher {
    override fun wrap(plain: ByteArray): ByteArray = plain
    override fun unwrap(blob: ByteArray): ByteArray = blob
}

/** C-stage per-host display overrides and OSC 52 switch persistence. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class SshStoreCTest {

    private lateinit var db: SshDatabase
    private lateinit var store: SshStore
    private var now = 20_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SshDatabase::class.java)
            .addCallback(SshDatabase.seedCallback("TestPhone", { 1_000L }))
            .allowMainThreadQueries()
            .build()
        store = SshStore(db, FakeCipherC(), clock = { now })
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun saveHost(): String = store.saveHost(
        HostSaveRequest(
            name = "Box",
            address = "10.0.0.1",
            port = 22,
            username = "root",
            authMethod = "password",
        ),
    ).uuid

    @Test
    fun `display prefs round trip and bump version only on real change`() = runBlocking {
        val uuid = saveHost()
        val before = store.host(uuid)!!

        store.updateHostDisplayPrefs(uuid, 14.5, "jetbrains-mono", "light")
        val updated = store.host(uuid)!!
        assertEquals(14.5, updated.fontSizeDp!!, 0.0001)
        assertEquals("jetbrains-mono", updated.fontFamily)
        assertEquals("light", updated.colorScheme)
        assertEquals(before.sync.lamport + 1, updated.sync.lamport)

        store.updateHostDisplayPrefs(uuid, 14.5, "jetbrains-mono", "light")
        assertEquals(updated.sync.lamport, store.host(uuid)!!.sync.lamport)

        store.updateHostDisplayPrefs(uuid, null, "jetbrains-mono", "dark")
        val cleared = store.host(uuid)!!
        assertNull(cleared.fontSizeDp)
        assertEquals("dark", cleared.colorScheme)
        assertEquals(updated.sync.lamport + 1, cleared.sync.lamport)
    }

    @Test
    fun `osc 52 switch writes intent and effective together`() = runBlocking {
        val uuid = saveHost()
        val before = store.host(uuid)!!
        assertEquals(0, before.osc52Enabled)
        assertEquals(0, before.osc52Effective)

        store.setHostOsc52(uuid, true)
        val on = store.host(uuid)!!
        assertEquals(1, on.osc52Enabled)
        assertEquals(1, on.osc52Effective)
        assertEquals(before.sync.lamport + 1, on.sync.lamport)

        store.setHostOsc52(uuid, true)
        assertEquals(on.sync.lamport, store.host(uuid)!!.sync.lamport)

        store.setHostOsc52(uuid, false)
        val off = store.host(uuid)!!
        assertEquals(0, off.osc52Enabled)
        assertEquals(0, off.osc52Effective)
        assertEquals(on.sync.lamport + 1, off.sync.lamport)
    }
}
