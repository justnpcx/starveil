package com.justnpcx.starveil.feature.ssh.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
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

/**
 * A-2: real-device verification of the independent SSH database.
 *
 * Robolectric cannot load SQLCipher's native library, so this instrumented
 * test is where the encrypted file, the device seed, the 12-table schema, the
 * logical-reference indexes and the absence of physical foreign keys are
 * proven. Run with:
 *
 *   ./gradlew :feature:ssh:connectedDebugAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class SshDatabaseInstrumentedTest {

    private lateinit var context: Context
    private lateinit var dbName: String
    private var db: SshDatabase? = null
    private val passphrase = "instrumented-ssh-passphrase-32b!".toByteArray()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        System.loadLibrary("sqlcipher")
        dbName = "ssh-test-${System.nanoTime()}.db"
    }

    @After
    fun tearDown() {
        db?.close()
        context.deleteDatabase(dbName)
        context.deleteDatabase(SshDatabase.DATABASE_NAME)
    }

    private fun open(name: String = dbName, pass: ByteArray = passphrase): SshDatabase =
        Room.databaseBuilder(context, SshDatabase::class.java, name)
            .openHelperFactory(SupportOpenHelperFactory(pass))
            .addCallback(SshDatabase.seedCallback("Instrumented", { 1234L }))
            .allowMainThreadQueries()
            .build()

    private fun tableNames(db: SshDatabase): Set<String> {
        val out = mutableSetOf<String>()
        db.openHelper.readableDatabase
            .query("SELECT name FROM sqlite_master WHERE type='table'")
            .use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(0)
                    if (!name.startsWith("sqlite_")) out += name
                }
            }
        return out
    }

    private fun indexNames(db: SshDatabase): Set<String> {
        val out = mutableSetOf<String>()
        db.openHelper.readableDatabase
            .query("SELECT name FROM sqlite_master WHERE type='index' AND sql IS NOT NULL")
            .use { c ->
                while (c.moveToNext()) out += c.getString(0)
            }
        return out
    }

    private fun masterSql(db: SshDatabase): List<String> {
        val out = mutableListOf<String>()
        db.openHelper.readableDatabase
            .query("SELECT sql FROM sqlite_master WHERE sql IS NOT NULL")
            .use { c ->
                while (c.moveToNext()) out += c.getString(0)
            }
        return out
    }

    @Test
    fun creates_all_twelve_tables_and_seeds_device_and_sync_state() = runBlocking {
        val opened = open()
        db = opened
        assertEquals("starveil-ssh.db", SshDatabase.DATABASE_NAME)

        val expected = setOf(
            "ssh_group",
            "ssh_host",
            "ssh_key",
            "ssh_known_host",
            "ssh_known_host_history",
            "ssh_snippet",
            "ssh_session",
            "ssh_tombstone",
            "ssh_device",
            "ssh_sync_state",
            "ssh_sync_blob",
            "ssh_webdav_config",
        )
        assertEquals(expected, tableNames(opened))

        val self = opened.deviceDao().getSelf()
        assertNotNull("self device row is seeded", self)
        assertEquals("Instrumented", self!!.name)
        assertEquals(1, self.isSelf)
        assertEquals(1234L, self.firstSeenAt)
        assertEquals(1, opened.deviceDao().getAll().size)

        val state = opened.syncStateDao().get()
        assertNotNull("sync state row is seeded", state)
        assertEquals(1, state!!.id)
        assertEquals(0, state.rev)
        assertEquals(0, state.localChangeCounter)
        assertEquals(0, state.lamportCounter)
    }

    @Test
    fun schema_has_no_physical_foreign_keys_and_all_logical_reference_indexes() {
        val opened = open()
        db = opened

        val sql = masterSql(opened)
        assertTrue(
            "no CREATE TABLE may declare a FOREIGN KEY",
            sql.none { it.contains("FOREIGN KEY", ignoreCase = true) },
        )

        val indices = indexNames(opened)
        val expected = setOf(
            "index_ssh_host_group_uuid",
            "index_ssh_host_key_uuid",
            "index_ssh_host_jump_host_uuid",
            "index_ssh_host_last_connected_at",
            "index_ssh_known_host_address_port_algorithm",
            "index_ssh_known_host_history_known_host_uuid",
            "index_ssh_snippet_host_uuid",
            "index_ssh_session_host_uuid",
        )
        assertTrue(
            "missing indexes: ${expected - indices}",
            indices.containsAll(expected),
        )

        // The known-host lookup index is unique.
        opened.openHelper.readableDatabase
            .query("PRAGMA index_list('ssh_known_host')")
            .use { c ->
                var found = false
                while (c.moveToNext()) {
                    val name = c.getString(1)
                    val unique = c.getInt(2)
                    if (name == "index_ssh_known_host_address_port_algorithm") {
                        found = true
                        assertEquals("known-host index must be unique", 1, unique)
                    }
                }
                assertTrue("known-host unique index present", found)
            }
    }

    @Test
    fun database_file_is_sqlcipher_encrypted_and_wrong_passphrase_fails() {
        val opened = open()
        db = opened
        // Touch the file so it is flushed to disk.
        runBlocking { opened.deviceDao().getSelf() }
        opened.close()
        db = null

        val file = context.getDatabasePath(dbName)
        assertTrue("database file exists", file.exists())
        val header = ByteArray(16)
        file.inputStream().use { input ->
            var read = 0
            while (read < header.size) {
                val n = input.read(header, read, header.size - read)
                if (n < 0) break
                read += n
            }
        }
        val plainHeader = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
        assertFalse(
            "database file must not start with the plaintext SQLite header",
            header.contentEquals(plainHeader),
        )

        val wrong = Room.databaseBuilder(context, SshDatabase::class.java, dbName)
            .openHelperFactory(SupportOpenHelperFactory("wrong-passphrase".toByteArray()))
            .allowMainThreadQueries()
            .build()
        val failed = runCatching { wrong.openHelper.writableDatabase }
        wrong.close()
        assertTrue("wrong passphrase must not open the database", failed.isFailure)
    }

    @Test
    fun all_tables_round_trip_through_daos() = runBlocking {
        val opened = open()
        db = opened

        opened.groupDao().upsert(SshGroupEntity(uuid = "g1", name = "Work", sortOrder = 2))
        assertEquals("Work", opened.groupDao().getByUuid("g1")!!.name)

        opened.keyDao().upsert(
            SshKeyEntity(
                uuid = "k1",
                name = "laptop",
                algorithm = "ed25519",
                publicKey = "ssh-ed25519 AAAATest",
                fingerprint = "SHA256:test",
                privateCiphertext = byteArrayOf(1, 2, 3),
                privateEncrypted = 1,
                createdAt = 10,
            ),
        )
        assertArrayEquals(byteArrayOf(1, 2, 3), opened.keyDao().getByUuid("k1")!!.privateCiphertext)

        opened.hostDao().upsert(
            SshHostEntity(
                uuid = "h1",
                groupUuid = "g1",
                jumpHostUuid = "jump-1",
                jumpChainJson = "[\"jump-2\"]",
                name = "prod",
                address = "prod.example.com",
                username = "ops",
                keyUuid = "k1",
                passwordCiphertext = byteArrayOf(9, 8),
                passwordSaveIntent = 1,
                passwordSync = 1,
                passwordSyncEffective = 1,
                secretRev = "r1",
                secretRevLocal = "r1",
                lastConnectedAt = 500,
            ),
        )
        val host = opened.hostDao().getByUuid("h1")!!
        assertEquals("g1", host.groupUuid)
        assertEquals("jump-1", host.jumpHostUuid)
        assertEquals("[\"jump-2\"]", host.jumpChainJson)
        assertEquals("k1", host.keyUuid)
        assertEquals(1, opened.hostDao().getByGroup("g1").size)
        assertEquals(1, opened.hostDao().getByKey("k1").size)
        assertArrayEquals(byteArrayOf(9, 8), host.passwordCiphertext)

        opened.knownHostDao().upsert(
            SshKnownHostEntity(
                uuid = "kh1",
                address = "prod.example.com",
                port = 22,
                algorithm = "ssh-ed25519",
                fingerprint = "SHA256:kh",
                trustSource = "local",
                trustedAt = 600,
            ),
        )
        assertEquals(1, opened.knownHostDao().getByAddress("prod.example.com").size)
        opened.knownHostDao().insertHistory(
            SshKnownHostHistoryEntity(
                knownHostUuid = "kh1",
                oldFingerprint = "SHA256:old",
                replacedAt = 700,
                reason = "user_update",
            ),
        )
        assertEquals(1, opened.knownHostDao().getHistory("kh1").size)

        opened.snippetDao().upsert(
            SshSnippetEntity(
                uuid = "s1",
                name = "tail",
                command = "tail -f /var/log/syslog",
                scope = "host",
                hostUuid = "h1",
            ),
        )
        assertEquals(1, opened.snippetDao().getHostSnippets("h1").size)

        opened.sessionDao().upsert(
            SshSessionEntity(
                uuid = "ses1",
                hostUuid = "h1",
                tmuxName = "starveil",
                ordinal = 0,
                state = "connected",
                isCurrent = 1,
                hostNameSnapshot = "prod",
                hostAddressSnapshot = "prod.example.com",
                routeSnapshot = "direct",
                createdAt = 800,
                lastActiveAt = 900,
            ),
        )
        assertEquals(1, opened.sessionDao().activeCount())
        assertEquals(1, opened.sessionDao().getByHost("h1").size)

        opened.tombstoneDao().upsert(
            SshTombstoneEntity(
                entityType = "host",
                uuid = "gone",
                lamport = 7,
                deviceId = "dev",
                parentHash = "parent",
                deletedAt = 1000,
            ),
        )
        assertEquals("host", opened.tombstoneDao().get("host", "gone")!!.entityType)

        opened.deviceDao().rename(opened.deviceDao().getSelf()!!.deviceId, "Renamed")
        assertEquals("Renamed", opened.deviceDao().getSelf()!!.name)

        opened.syncStateDao().upsert(
            SshSyncStateEntity(
                id = 1,
                rev = 3,
                pendingUpload = 1,
                localChangeCounter = 12,
                lamportCounter = 9,
                kdfSalt = byteArrayOf(4, 5, 6),
                kdfParams = "{\"m\":65536}",
            ),
        )
        val state = opened.syncStateDao().get()!!
        assertEquals(3, state.rev)
        assertEquals(1, state.pendingUpload)
        assertArrayEquals(byteArrayOf(4, 5, 6), state.kdfSalt)
        opened.syncStateDao().clearPendingUpload()
        assertEquals(0, opened.syncStateDao().get()!!.pendingUpload)

        opened.syncBlobDao().upsert(
            SshSyncBlobEntity(kind = "vault", lamport = 2, deviceId = "dev", contentHash = "abc"),
        )
        assertEquals("abc", opened.syncBlobDao().get("vault")!!.contentHash)

        opened.webdavDao().upsert(
            SshWebdavConfigEntity(
                id = 1,
                url = "https://dav.example.com/starveil",
                username = "u",
                passwordCiphertext = byteArrayOf(7, 7),
                autoSync = 1,
                lastSyncAt = 1100,
                lastResult = "ok",
            ),
        )
        val dav = opened.webdavDao().get()!!
        assertEquals("https://dav.example.com/starveil", dav.url)
        assertArrayEquals(byteArrayOf(7, 7), dav.passwordCiphertext)
    }

    @Test
    fun production_builder_opens_the_named_encrypted_database_with_seed() = runBlocking {
        val opened = SshDatabase.build(context, passphrase, "Pixel")
        db = opened
        val file = File(context.getDatabasePath(SshDatabase.DATABASE_NAME).absolutePath)
        assertTrue("starveil-ssh.db created on disk", file.exists())
        val self = opened.deviceDao().getSelf()
        assertNotNull(self)
        assertEquals("Pixel", self!!.name)
        assertNotNull(opened.syncStateDao().get())
        assertNull(opened.hostDao().getByUuid("missing"))
    }
}
