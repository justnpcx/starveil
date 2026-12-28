package com.justnpcx.starveil.feature.ssh.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.feature.ssh.crypto.SecretCipher
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private class DFakeCipher : SecretCipher {
    override fun wrap(plain: ByteArray): ByteArray = plain
    override fun unwrap(blob: ByteArray): ByteArray = blob
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class SshStoreDTest {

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
        store = SshStore(db, DFakeCipher(), clock = { now })
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun state() = db.syncStateDao().get()!!
    private suspend fun selfId() = db.deviceDao().getSelf()!!.deviceId

    @Test
    fun `builtin uuids use RFC 9562 UUIDv5 deterministic vectors`() {
        assertEquals("f9ec327e-75b9-5d02-9f21-a4a186d5d4aa", SshBuiltins.uuidFor("list_files"))
        assertEquals("9ad7cd6e-5641-59ae-ad57-42cc315f68d7", SshBuiltins.uuidFor("disk_usage"))
        assertEquals("4614b462-2cc2-5d68-abe8-530015e5e5ba", SshBuiltins.uuidFor("memory_usage"))
        assertEquals("f6b1fee7-bb77-54a9-95c1-87cab8277fa4", SshBuiltins.uuidFor("docker_ps"))
        assertEquals("9a784eaf-5550-5107-9aa6-8ffcbff1804f", SshBuiltins.uuidFor("uptime"))
        assertEquals("36ed8e79-d499-5739-8eb1-e440e049b2c6", SshBuiltins.uuidFor("listening_ports"))
        assertEquals(
            "starveil:builtin-snippet:v1:list_files",
            SshBuiltins.canonicalName("list_files"),
        )
    }

    @Test
    fun `seedBuiltins inserts six builtins without pending or change counter`() = runBlocking {
        store.seedBuiltins()
        val rows = store.snippets()
        assertEquals(6, rows.size)
        assertEquals(
            listOf("ls -la", "df -h", "free -h", "docker ps", "uptime", "ss -tlnp"),
            rows.sortedBy { it.sync.lamport }.map { it.command },
        )
        val deviceId = selfId()
        rows.sortedBy { it.sync.lamport }.forEachIndexed { index, row ->
            assertEquals(index + 1L, row.sync.lamport)
            assertEquals(deviceId, row.sync.deviceId)
            assertNull(row.sync.parentHash)
            assertEquals("[]", row.sync.ancestorHashes)
            assertEquals("builtin", row.origin)
            assertEquals(1, row.enabled)
            assertEquals("global", row.scope)
            assertNull(row.hostUuid)
            assertNotNull(row.builtinKey)
            assertEquals(SshContentHash.snippet(row), row.sync.contentHash)
            assertEquals(SshBuiltins.uuidFor(row.builtinKey!!), row.uuid)
        }
        val s = state()
        assertEquals(1, s.builtinSeedVersion)
        assertEquals(6L, s.lamportCounter)
        assertEquals(0, s.pendingUpload)
        assertEquals(0L, s.localChangeCounter)
    }

    @Test
    fun `seedBuiltins is idempotent and two devices produce same uuid and hash`() = runBlocking {
        store.seedBuiltins()
        val before = state()
        store.seedBuiltins()
        assertEquals(before.lamportCounter, state().lamportCounter)
        assertEquals(before.builtinSeedVersion, state().builtinSeedVersion)
        assertEquals(6, store.snippets().size)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val db2 = Room.inMemoryDatabaseBuilder(context, SshDatabase::class.java)
            .addCallback(SshDatabase.seedCallback("OtherPhone", { 5_000L }))
            .allowMainThreadQueries()
            .build()
        try {
            val store2 = SshStore(db2, DFakeCipher(), clock = { 5_000L })
            store2.seedBuiltins()
            val a = store.snippets().associate { it.uuid to it.sync.contentHash }
            val b = store2.snippets().associate { it.uuid to it.sync.contentHash }
            assertEquals(6, a.size)
            assertEquals(a, b)
        } finally {
            db2.close()
        }
    }

    @Test
    fun `seedRaw on open seeds builtins and advances watermark once`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val opened = Room.inMemoryDatabaseBuilder(context, SshDatabase::class.java)
            .addCallback(
                SshDatabase.seedCallback("RawPhone", { 1_000L }, seedBuiltinsOnOpen = true),
            )
            .allowMainThreadQueries()
            .build()
        try {
            val rows = opened.snippetDao().getAll()
            assertEquals(6, rows.size)
            val s = opened.syncStateDao().get()!!
            assertEquals(1, s.builtinSeedVersion)
            assertEquals(6L, s.lamportCounter)
            assertEquals(0, s.pendingUpload)
            assertEquals(0L, s.localChangeCounter)
        } finally {
            opened.close()
        }
    }

    @Test
    fun `deleted builtin stays dead via tombstone and watermark`() = runBlocking {
        store.seedBuiltins()
        val victim = store.snippets().first { it.builtinKey == "uptime" }
        store.deleteSnippet(victim.uuid)
        assertNull(db.snippetDao().getByUuid(victim.uuid))
        assertNotNull(db.tombstoneDao().get(SshEntityTypes.SNIPPET, victim.uuid))
        val afterDelete = state()
        assertEquals(1, afterDelete.pendingUpload)
        assertEquals(1L, afterDelete.localChangeCounter)
        // Restart / reopen: watermark already 1 blocks reseeding.
        store.seedBuiltins()
        assertNull(db.snippetDao().getByUuid(victim.uuid))
        assertEquals(5, store.snippets().size)
        // Even if the watermark were reset, the tombstone still blocks it.
        db.syncStateDao().upsert(afterDelete.copy(builtinSeedVersion = 0))
        store.seedBuiltins()
        assertNull(db.snippetDao().getByUuid(victim.uuid))
        assertEquals(5, store.snippets().size)
        // And a watermark alone (no tombstone row) also blocks a re-seed.
        db.openHelper.writableDatabase.execSQL(
            "DELETE FROM ssh_tombstone WHERE entity_type = 'snippet' AND uuid = ?",
            arrayOf<Any>(victim.uuid),
        )
        store.seedBuiltins()
        assertNull(db.snippetDao().getByUuid(victim.uuid))
        assertEquals(5, store.snippets().size)
    }

    @Test
    fun `edited and disabled builtins are never overwritten by seed`() = runBlocking {
        store.seedBuiltins()
        val original = store.snippets().first { it.builtinKey == "disk_usage" }
        val outcome = store.saveSnippet(
            SnippetSaveRequest(
                uuid = original.uuid,
                name = "磁盘用量",
                command = "df -hT",
                scope = "global",
            ),
        )
        assertTrue(outcome.versioned)
        val edited = db.snippetDao().getByUuid(original.uuid)!!
        assertEquals("user", edited.origin)
        assertEquals("disk_usage", edited.builtinKey)
        assertEquals(original.sync.contentHash, edited.sync.parentHash)
        assertEquals(listOf(original.sync.contentHash), AncestorChain.decode(edited.sync.ancestorHashes))
        assertEquals(7L, edited.sync.lamport)
        assertTrue(edited.sync.lamport > original.sync.lamport)

        val disableTarget = store.snippets().first { it.builtinKey == "list_files" }
        store.setSnippetEnabled(disableTarget.uuid, false)
        val disabled = db.snippetDao().getByUuid(disableTarget.uuid)!!
        assertEquals(0, disabled.enabled)
        assertEquals("builtin", disabled.origin)

        db.syncStateDao().upsert(state().copy(builtinSeedVersion = 0))
        store.seedBuiltins()
        assertEquals("磁盘用量", db.snippetDao().getByUuid(original.uuid)!!.name)
        assertEquals("df -hT", db.snippetDao().getByUuid(original.uuid)!!.command)
        assertEquals("user", db.snippetDao().getByUuid(original.uuid)!!.origin)
        assertEquals(0, db.snippetDao().getByUuid(disableTarget.uuid)!!.enabled)
    }

    @Test
    fun `edited builtin on one device carries the seed hash so the untouched peer fast-forwards`() = runBlocking {
        store.seedBuiltins()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db2 = Room.inMemoryDatabaseBuilder(context, SshDatabase::class.java)
            .addCallback(SshDatabase.seedCallback("OtherPhone", { 5_000L }))
            .allowMainThreadQueries()
            .build()
        try {
            val store2 = SshStore(db2, DFakeCipher(), clock = { 5_000L })
            store2.seedBuiltins()
            val seed = store.snippets().first { it.builtinKey == "uptime" }
            val peerSeed = store2.snippets().first { it.builtinKey == "uptime" }
            assertEquals(seed.uuid, peerSeed.uuid)
            assertEquals(seed.sync.contentHash, peerSeed.sync.contentHash)

            val outcome = store.saveSnippet(
                SnippetSaveRequest(
                    uuid = seed.uuid,
                    name = "运行时长",
                    command = "uptime -p",
                    scope = "global",
                ),
            )
            assertTrue(outcome.versioned)
            val edited = db.snippetDao().getByUuid(seed.uuid)!!
            assertEquals("user", edited.origin)
            assertEquals(peerSeed.sync.contentHash, edited.sync.parentHash)
            assertTrue(peerSeed.sync.contentHash in AncestorChain.decode(edited.sync.ancestorHashes))
            assertFalse(edited.sync.contentHash == peerSeed.sync.contentHash)

            // The untouched peer keeps its seed row (same deterministic uuid/hash),
            // so the edited version is a fast-forward over a known ancestor.
            store2.seedBuiltins()
            assertEquals(6, store2.snippets().size)
            assertEquals(
                peerSeed.sync.contentHash,
                db2.snippetDao().getByUuid(seed.uuid)!!.sync.contentHash,
            )
        } finally {
            db2.close()
        }
    }

    @Test
    fun `seed failure rolls back rows and watermark then retries cleanly`() = runBlocking {
        val failing = SshStore(
            db,
            DFakeCipher(),
            clock = { now },
            fault = { stage ->
                if (stage == "seedBuiltins:before-commit") error("simulated process death")
            },
        )
        val failure = runCatching { failing.seedBuiltins() }
        assertTrue(failure.isFailure)
        assertEquals(0, store.snippets().size)
        assertEquals(0, state().builtinSeedVersion)
        assertEquals(0L, state().lamportCounter)
        assertEquals(0, state().pendingUpload)
        // Next open retries the whole batch.
        store.seedBuiltins()
        assertEquals(6, store.snippets().size)
        assertEquals(1, state().builtinSeedVersion)
        assertEquals(6L, state().lamportCounter)
    }

    @Test
    fun `record or tombstone arriving before seed blocks builtin resurrection`() = runBlocking {
        val uuid = SshBuiltins.uuidFor("uptime")
        val existing = SshSnippetEntity(
            uuid = uuid,
            name = "导入的 uptime",
            command = "uptime -p",
            scope = "global",
            origin = "user",
            builtinKey = "uptime",
            sync = SyncColumns(
                lamport = 50,
                deviceId = "remote",
                contentHash = "remote-hash",
                updatedAt = 1_000L,
            ),
        )
        db.snippetDao().upsert(existing)
        store.seedBuiltins()
        // The pre-existing uptime row is kept; the other five builtins are seeded.
        assertEquals(6, store.snippets().size)
        assertEquals("导入的 uptime", db.snippetDao().getByUuid(uuid)!!.name)
        assertEquals("remote-hash", db.snippetDao().getByUuid(uuid)!!.sync.contentHash)

        val other = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            SshDatabase::class.java,
        )
            .addCallback(SshDatabase.seedCallback("TombPhone", { 1_000L }))
            .allowMainThreadQueries()
            .build()
        try {
            val otherStore = SshStore(other, DFakeCipher(), clock = { 1_000L })
            other.tombstoneDao().upsert(
                SshTombstoneEntity(
                    entityType = SshEntityTypes.SNIPPET,
                    uuid = SshBuiltins.uuidFor("docker_ps"),
                    lamport = 9,
                    deviceId = "remote",
                    parentHash = "remote-parent",
                    ancestorHashes = "[\"remote-parent\"]",
                    deletedAt = 900L,
                ),
            )
            otherStore.seedBuiltins()
            assertEquals(5, otherStore.snippets().size)
            assertNull(other.snippetDao().getByUuid(SshBuiltins.uuidFor("docker_ps")))
        } finally {
            other.close()
        }
    }

    @Test
    fun `user snippets create update toggle delete with validation and tombstones`() = runBlocking {
        val hostId = store.saveHost(
            HostSaveRequest(
                name = "Box",
                address = "10.0.0.1",
                port = 22,
                username = "root",
                authMethod = "password",
            ),
        ).uuid
        val baselineCounter = state().localChangeCounter
        val created = store.saveSnippet(
            SnippetSaveRequest(name = "  logs  ", command = "tail -n 50 /var/log/syslog", scope = "global"),
        )
        assertTrue(created.versioned)
        val row = db.snippetDao().getByUuid(created.uuid)!!
        assertEquals("logs", row.name)
        assertEquals("user", row.origin)
        assertNull(row.builtinKey)
        assertEquals(1, row.enabled)
        assertNull(row.sync.parentHash)
        assertEquals("[]", row.sync.ancestorHashes)
        assertEquals(baselineCounter + 1, state().localChangeCounter)

        val same = store.saveSnippet(
            SnippetSaveRequest(uuid = created.uuid, name = "logs", command = "tail -n 50 /var/log/syslog"),
        )
        assertFalse(same.versioned)
        assertEquals(baselineCounter + 1, state().localChangeCounter)

        val updated = store.saveSnippet(
            SnippetSaveRequest(
                uuid = created.uuid,
                name = "logs",
                command = "tail -n 100 /var/log/syslog",
                scope = "host",
                hostUuid = hostId,
            ),
        )
        assertTrue(updated.versioned)
        val hostRow = db.snippetDao().getByUuid(created.uuid)!!
        assertEquals("host", hostRow.scope)
        assertEquals(hostId, hostRow.hostUuid)
        assertEquals(row.sync.contentHash, hostRow.sync.parentHash)

        val off = store.setSnippetEnabled(created.uuid, false)
        assertTrue(off.versioned)
        assertEquals(0, db.snippetDao().getByUuid(created.uuid)!!.enabled)
        val on = store.setSnippetEnabled(created.uuid, true)
        assertTrue(on.versioned)
        assertEquals(1, db.snippetDao().getByUuid(created.uuid)!!.enabled)

        store.deleteSnippet(created.uuid)
        assertNull(db.snippetDao().getByUuid(created.uuid))
        val tomb = db.tombstoneDao().get(SshEntityTypes.SNIPPET, created.uuid)
        assertNotNull(tomb)
        assertEquals("snippet", tomb!!.entityType)
        assertEquals(on.uuid, tomb.uuid)
    }

    @Test
    fun `snippet validation rejects empty fields and control characters`() = runBlocking {
        suspend fun expect(field: String, code: String, block: suspend () -> Unit) {
            val err = runCatching { block() }.exceptionOrNull()
            assertTrue("expected SshValidationException, got $err", err is SshValidationException)
            assertEquals(field, (err as SshValidationException).field)
            assertEquals(code, err.code)
        }
        expect("snippet_name", "required") {
            store.saveSnippet(SnippetSaveRequest(name = "  ", command = "ls"))
        }
        expect("snippet_command", "required") {
            store.saveSnippet(SnippetSaveRequest(name = "n", command = " \t "))
        }
        expect("snippet_command", "control_chars") {
            store.saveSnippet(SnippetSaveRequest(name = "n", command = "echo \u001b[31mred"))
        }
        expect("snippet_command", "control_chars") {
            store.saveSnippet(SnippetSaveRequest(name = "n", command = "echo a\u0007b"))
        }
        expect("snippet_command", "control_chars") {
            store.saveSnippet(SnippetSaveRequest(name = "n", command = "echo \u009b1m"))
        }
        expect("snippet_scope", "host_required") {
            store.saveSnippet(SnippetSaveRequest(name = "n", command = "ls", scope = "host"))
        }
        expect("snippet_host", "missing") {
            store.saveSnippet(
                SnippetSaveRequest(name = "n", command = "ls", scope = "host", hostUuid = "missing"),
            )
        }
        // Tab and newline are allowed (multiline commands follow paste rules).
        val multiline = store.saveSnippet(
            SnippetSaveRequest(name = "multi", command = "cd /tmp\nls -la"),
        )
        assertTrue(multiline.versioned)
    }
}
