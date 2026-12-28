package com.justnpcx.starveil.feature.ssh.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import net.zetetic.database.sqlcipher.SQLiteDatabase as CipherSQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

/**
 * Process-wide flag for a downgraded install: the on-disk SSH database has a
 * version newer than this build supports. The file is never migrated or wiped;
 * the UI shows an upgrade-required error page instead.
 */
object SshDatabaseGate {
    const val SUPPORTED_VERSION = 1
    private val _downgradeDetected = MutableStateFlow(false)
    val downgradeDetected: StateFlow<Boolean> = _downgradeDetected

    fun markDowngrade(value: Boolean) {
        _downgradeDetected.value = value
    }
}

/**
 * The independent SSH database: `starveil-ssh.db`, version 1.
 *
 * RED LINES:
 * - No destructive fallback. A future schema change must ship an explicit
 *   Migration; version 1 already contains every table from the task book.
 * - No physical FOREIGN KEY: references are logical and indexed only.
 * - The device seed (device_id + self ssh_device row + ssh_sync_state row) is
 *   written in the same transaction as database creation.
 */
@Database(
    entities = [
        SshGroupEntity::class,
        SshHostEntity::class,
        SshKeyEntity::class,
        SshKnownHostEntity::class,
        SshKnownHostHistoryEntity::class,
        SshSnippetEntity::class,
        SshSessionEntity::class,
        SshTombstoneEntity::class,
        SshDeviceEntity::class,
        SshSyncStateEntity::class,
        SshSyncBlobEntity::class,
        SshWebdavConfigEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class SshDatabase : RoomDatabase() {
    abstract fun groupDao(): SshGroupDao
    abstract fun hostDao(): SshHostDao
    abstract fun keyDao(): SshKeyDao
    abstract fun knownHostDao(): SshKnownHostDao
    abstract fun snippetDao(): SshSnippetDao
    abstract fun sessionDao(): SshSessionDao
    abstract fun tombstoneDao(): SshTombstoneDao
    abstract fun deviceDao(): SshDeviceDao
    abstract fun syncStateDao(): SshSyncStateDao
    abstract fun syncBlobDao(): SshSyncBlobDao
    abstract fun webdavDao(): SshWebdavDao

    companion object {
        const val DATABASE_NAME = "starveil-ssh.db"

        /**
         * Device seed callback. Runs inside SQLiteOpenHelper's creation
         * transaction, so a crash before commit leaves no half-seeded database.
         */
        fun seedCallback(
            deviceName: String,
            now: () -> Long = { System.currentTimeMillis() },
            seedBuiltinsOnOpen: Boolean = false,
        ) = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                val ts = now()
                val deviceId = UUID.randomUUID().toString()
                val name = deviceName.trim().ifEmpty { "Android" }
                db.execSQL(
                    "INSERT INTO ssh_device (device_id, name, first_seen_at, last_seen_at, is_self, ack_rev, revoked_at) " +
                        "VALUES (?, ?, ?, ?, 1, 0, NULL)",
                    arrayOf<Any>(deviceId, name, ts, ts),
                )
                db.execSQL(
                    "INSERT INTO ssh_sync_state (id, rev, max_seen_rev, webdav_head_rev, " +
                        "subscription_sync_enabled, pending_upload, local_change_counter, " +
                        "builtin_seed_version, lamport_counter) VALUES (1, 0, 0, 0, 0, 0, 0, 0, 0)",
                )
            }

            override fun onOpen(db: SupportSQLiteDatabase) {
                if (seedBuiltinsOnOpen) {
                    SshBuiltins.seedRaw(db, now())
                }
            }
        }

        /**
         * Checks the on-disk user_version without creating or modifying the
         * database. Any failure is treated as "not a downgrade" and left to
         * Room's normal open path.
         */
        private fun isDowngrade(context: Context, passphrase: ByteArray): Boolean {
            val file = context.getDatabasePath(DATABASE_NAME)
            if (!file.exists() || file.length() == 0L) return false
            return try {
                val db = CipherSQLiteDatabase.openDatabase(
                    file.absolutePath,
                    passphrase,
                    null,
                    CipherSQLiteDatabase.OPEN_READONLY,
                    null,
                )
                try {
                    db.version > SshDatabaseGate.SUPPORTED_VERSION
                } finally {
                    db.close()
                }
            } catch (e: Exception) {
                false
            }
        }

        /** Production builder: SQLCipher + Keystore-wrapped passphrase, no destructive fallback. */
        fun build(
            context: Context,
            passphrase: ByteArray,
            deviceName: String,
        ): SshDatabase {
            if (isDowngrade(context, passphrase)) {
                SshDatabaseGate.markDowngrade(true)
                // Never touch the newer on-disk file. Return an empty in-memory
                // database so DI can construct; the UI blocks all SSH pages.
                return Room.inMemoryDatabaseBuilder(context, SshDatabase::class.java)
                    .addCallback(seedCallback(deviceName))
                    .build()
            }
            return Room.databaseBuilder(context, SshDatabase::class.java, DATABASE_NAME)
                .openHelperFactory(SupportOpenHelperFactory(passphrase))
                .addCallback(seedCallback(deviceName, seedBuiltinsOnOpen = true))
                .build()
        }
    }
}
