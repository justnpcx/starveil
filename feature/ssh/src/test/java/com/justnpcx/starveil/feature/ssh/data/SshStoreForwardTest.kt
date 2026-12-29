package com.justnpcx.starveil.feature.ssh.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.feature.ssh.crypto.SecretCipher
import com.justnpcx.starveil.feature.ssh.forward.ForwardRules
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private class ForwardTestCipher : SecretCipher {
    override fun wrap(plain: ByteArray): ByteArray =
        byteArrayOf(0x42) + plain.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()

    override fun unwrap(blob: ByteArray): ByteArray {
        require(blob.isNotEmpty() && blob[0] == 0x42.toByte()) { "bad blob" }
        return blob.drop(1).map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class SshStoreForwardTest {

    private lateinit var db: SshDatabase
    private lateinit var store: SshStore
    private var now = 10_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SshDatabase::class.java)
            .addCallback(SshDatabase.seedCallback("TestPhone", { 1_000L }))
            .allowMainThreadQueries()
            .build()
        store = SshStore(db, ForwardTestCipher(), clock = { now })
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun host(name: String = "box"): String = store.saveHost(
        HostSaveRequest(
            name = name,
            address = "10.0.0.1",
            port = 22,
            username = "root",
            authMethod = "password",
        ),
    ).uuid

    @Test
    fun `rules save list ordered by type then port and default loopback`() = runBlocking {
        val hostId = host()
        val local = store.saveForwardRule(
            ForwardRuleSaveRequest(
                hostUuid = hostId,
                type = ForwardRules.LOCAL,
                listenPort = 8081,
                targetAddress = "10.0.0.5",
                targetPort = 80,
            ),
        ).uuid
        val dynamic = store.saveForwardRule(
            ForwardRuleSaveRequest(
                hostUuid = hostId,
                type = ForwardRules.DYNAMIC,
                listenPort = 1080,
            ),
        ).uuid
        val remote = store.saveForwardRule(
            ForwardRuleSaveRequest(
                hostUuid = hostId,
                type = ForwardRules.REMOTE,
                listenPort = 9000,
                targetAddress = "127.0.0.1",
                targetPort = 3000,
            ),
        ).uuid
        val list = store.forwardRules(hostId)
        assertEquals(listOf(local, remote, dynamic), list.map { it.uuid })
        val localRow = list.first { it.uuid == local }
        assertEquals("127.0.0.1", localRow.listenAddress)
        assertEquals(1, localRow.enabled)
        assertEquals(0, localRow.bindLan)
        assertEquals(0, localRow.bindLanEffective)
        val dynamicRow = list.first { it.uuid == dynamic }
        assertNull(dynamicRow.targetAddress)
        assertNull(dynamicRow.targetPort)
        assertNotEquals("", store.forwardRule(local)!!.sync.contentHash)
    }

    @Test
    fun `validation rejects bad ports bad targets and missing host`() = runBlocking {
        val hostId = host()
        suspend fun expectFail(field: String, req: ForwardRuleSaveRequest) {
            val e = runCatching { store.saveForwardRule(req) }.exceptionOrNull()
            assertTrue("expected SshValidationException but was $e", e is SshValidationException)
            assertEquals(field, (e as SshValidationException).field)
        }
        expectFail(
            "listen_port",
            ForwardRuleSaveRequest(hostUuid = hostId, type = ForwardRules.LOCAL, listenPort = 0, targetAddress = "a", targetPort = 1),
        )
        expectFail(
            "target_address",
            ForwardRuleSaveRequest(hostUuid = hostId, type = ForwardRules.LOCAL, listenPort = 8080, targetAddress = "", targetPort = 1),
        )
        expectFail(
            "target_port",
            ForwardRuleSaveRequest(hostUuid = hostId, type = ForwardRules.LOCAL, listenPort = 8080, targetAddress = "a", targetPort = 70000),
        )
        expectFail(
            "target",
            ForwardRuleSaveRequest(hostUuid = hostId, type = ForwardRules.DYNAMIC, listenPort = 1080, targetAddress = "a", targetPort = 1),
        )
        expectFail(
            "host",
            ForwardRuleSaveRequest(hostUuid = "missing", type = ForwardRules.DYNAMIC, listenPort = 1080),
        )
        expectFail(
            "listen_address",
            ForwardRuleSaveRequest(
                hostUuid = hostId,
                type = ForwardRules.LOCAL,
                listenPort = 8080,
                targetAddress = "a",
                targetPort = 1,
                bindLanIntent = true,
                listenAddress = "bad address",
            ),
        )
    }

    @Test
    fun `degraded lan intent only confirms locally and off resets to loopback with version`() = runBlocking {
        val hostId = host()
        // Simulates a rule imported from sync: intent on, effective off, address 0.0.0.0.
        val uuid = store.saveForwardRule(
            ForwardRuleSaveRequest(
                hostUuid = hostId,
                type = ForwardRules.LOCAL,
                listenAddress = "0.0.0.0",
                listenPort = 8080,
                targetAddress = "10.0.0.5",
                targetPort = 80,
                bindLanIntent = true,
                bindLanEffective = false,
            ),
        ).uuid
        val degraded = store.forwardRule(uuid)!!
        assertEquals(1, degraded.bindLan)
        assertEquals(0, degraded.bindLanEffective)
        assertEquals("127.0.0.1", ForwardRules.effectiveListenHost(degraded))
        val lamportBefore = degraded.sync.lamport
        val hashBefore = degraded.sync.contentHash

        // Local confirm: effective flips, no new version, hash unchanged.
        val confirm = store.setForwardRuleBindLan(uuid, true)
        assertEquals(false, confirm.versioned)
        val confirmed = store.forwardRule(uuid)!!
        assertEquals(1, confirmed.bindLanEffective)
        assertEquals("0.0.0.0", ForwardRules.effectiveListenHost(confirmed))
        assertEquals(lamportBefore, confirmed.sync.lamport)
        assertEquals(hashBefore, confirmed.sync.contentHash)

        // Turning off clears intent + effective, resets loopback, produces a version.
        now = 20_000L
        val off = store.setForwardRuleBindLan(uuid, false)
        assertEquals(true, off.versioned)
        val loop = store.forwardRule(uuid)!!
        assertEquals(0, loop.bindLan)
        assertEquals(0, loop.bindLanEffective)
        assertEquals("127.0.0.1", loop.listenAddress)
        assertTrue(loop.sync.lamport > lamportBefore)
        assertNotEquals(hashBefore, loop.sync.contentHash)
    }

    @Test
    fun `enabled toggle delete and host delete write tombstones`() = runBlocking {
        val hostId = host()
        val uuid = store.saveForwardRule(
            ForwardRuleSaveRequest(
                hostUuid = hostId,
                type = ForwardRules.DYNAMIC,
                listenPort = 1080,
            ),
        ).uuid
        val off = store.setForwardRuleEnabled(uuid, false)
        assertTrue(off.versioned)
        assertEquals(0, store.forwardRule(uuid)!!.enabled)
        assertEquals(1, store.forwardRules(hostId).size)

        store.deleteForwardRule(uuid)
        assertNull(store.forwardRule(uuid))
        val tomb = db.tombstoneDao().getAll().firstOrNull {
            it.entityType == SshEntityTypes.FORWARD_RULE && it.uuid == uuid
        }
        assertTrue(tomb != null)

        val second = store.saveForwardRule(
            ForwardRuleSaveRequest(
                hostUuid = hostId,
                type = ForwardRules.LOCAL,
                listenPort = 8080,
                targetAddress = "10.0.0.5",
                targetPort = 80,
            ),
        ).uuid
        val outcome = store.deleteHost(hostId)
        assertEquals(1, outcome.tombstonedForwardRules)
        assertNull(store.forwardRule(second))
        assertTrue(
            db.tombstoneDao().getAll().any {
                it.entityType == SshEntityTypes.FORWARD_RULE && it.uuid == second
            },
        )
    }
}
