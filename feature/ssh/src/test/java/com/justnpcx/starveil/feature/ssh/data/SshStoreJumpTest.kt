package com.justnpcx.starveil.feature.ssh.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.feature.ssh.connect.JumpChain
import com.justnpcx.starveil.feature.ssh.connect.JumpReason
import com.justnpcx.starveil.feature.ssh.connect.JumpResolution
import com.justnpcx.starveil.feature.ssh.crypto.SecretCipher
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private class PlainCipherJ : SecretCipher {
    override fun wrap(plain: ByteArray): ByteArray = plain
    override fun unwrap(blob: ByteArray): ByteArray = blob
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class SshStoreJumpTest {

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
        store = SshStore(db, PlainCipherJ(), clock = { now })
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun addHost(
        name: String,
        address: String = "10.0.0.$name",
        jumpHostUuid: String? = null,
        jumpChainJson: String? = null,
    ): String = store.saveHost(
        HostSaveRequest(
            name = name,
            address = address,
            port = 22,
            username = "u",
            authMethod = "password",
            jumpHostUuid = jumpHostUuid,
            jumpChainJson = jumpChainJson,
        ),
    ).uuid

    private suspend fun expectJump(code: String, block: suspend () -> Unit) {
        try {
            block()
            throw AssertionError("expected jump/$code")
        } catch (e: SshValidationException) {
            assertEquals("jump", e.field)
            assertEquals(code, e.code)
        }
    }

    @Test
    fun `save stores first hop and remaining chain and changes content hash`() = runBlocking {
        val a = addHost("a")
        val b = addHost("b")
        val c = addHost("c")
        val target = addHost("target", jumpHostUuid = a, jumpChainJson = "[\"$b\",\"$c\"]")
        val saved = store.host(target)!!
        assertEquals(a, saved.jumpHostUuid)
        assertEquals("[\"$b\",\"$c\"]", saved.jumpChainJson)
        assertEquals(listOf(a, b, c), JumpChain.chainUuids(saved))

        val beforeHash = saved.sync.contentHash
        val changed = store.saveHost(
            HostSaveRequest(
                uuid = target,
                name = "target",
                address = "10.0.0.target",
                port = 22,
                username = "u",
                authMethod = "password",
                jumpHostUuid = a,
                jumpChainJson = "[\"$b\"]",
            ),
        )
        assertTrue(changed.versioned)
        val updated = store.host(target)!!
        assertNotEquals(beforeHash, updated.sync.contentHash)
        assertEquals("[\"$b\"]", updated.jumpChainJson)
    }

    @Test
    fun `save rejects self cycle duplicate too long and missing jump hosts`() = runBlocking {
        val a = addHost("a")
        val b = addHost("b")
        val c = addHost("c")
        val d = addHost("d")
        expectJump("self") {
            store.saveHost(
                HostSaveRequest(
                    uuid = a,
                    name = "a",
                    address = "10.0.0.a",
                    port = 22,
                    username = "u",
                    authMethod = "password",
                    jumpHostUuid = a,
                ),
            )
        }
        // a -> b, then b -> a is a cycle.
        store.saveHost(
            HostSaveRequest(
                uuid = a,
                name = "a",
                address = "10.0.0.a",
                port = 22,
                username = "u",
                authMethod = "password",
                jumpHostUuid = b,
            ),
        )
        expectJump("cycle") {
            store.saveHost(
                HostSaveRequest(
                    uuid = b,
                    name = "b",
                    address = "10.0.0.b",
                    port = 22,
                    username = "u",
                    authMethod = "password",
                    jumpHostUuid = a,
                ),
            )
        }
        expectJump("duplicate") {
            store.saveHost(
                HostSaveRequest(
                    name = "dup",
                    address = "10.0.0.dup",
                    port = 22,
                    username = "u",
                    authMethod = "password",
                    jumpHostUuid = c,
                    jumpChainJson = "[\"$c\"]",
                ),
            )
        }
        expectJump("too_long") {
            store.saveHost(
                HostSaveRequest(
                    name = "long",
                    address = "10.0.0.long",
                    port = 22,
                    username = "u",
                    authMethod = "password",
                    jumpHostUuid = a,
                    jumpChainJson = "[\"$b\",\"$c\",\"$d\"]",
                ),
            )
        }
        expectJump("missing") {
            store.saveHost(
                HostSaveRequest(
                    name = "missing",
                    address = "10.0.0.missing",
                    port = 22,
                    username = "u",
                    authMethod = "password",
                    jumpHostUuid = "ffffffff-ffff-4fff-8fff-ffffffffffff",
                ),
            )
        }
        expectJump("invalid") {
            store.saveHost(
                HostSaveRequest(
                    name = "invalid",
                    address = "10.0.0.invalid",
                    port = 22,
                    username = "u",
                    authMethod = "password",
                    jumpHostUuid = a,
                    jumpChainJson = "[\"not-a-uuid\"]",
                ),
            )
        }
    }

    @Test
    fun `deleting a jump host leaves the reference and resolve blocks with missing`() = runBlocking {
        val a = addHost("a")
        val target = addHost("target", jumpHostUuid = a)
        store.deleteHost(a)
        val saved = store.host(target)!!
        assertEquals(a, saved.jumpHostUuid)
        val res = JumpChain.resolve(saved, store.hosts())
        assertTrue(res is JumpResolution.Blocked)
        res as JumpResolution.Blocked
        assertEquals(JumpReason.MISSING, res.reason)
        assertEquals(1, res.hopIndex)
        assertEquals(a, res.missingUuid)
        assertNotNull(store.host(target))
        assertNull(store.host(a))
    }
}
