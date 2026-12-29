package com.justnpcx.starveil.feature.ssh.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.io.File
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
    const val SUPPORTED_VERSION = 3
    private val _downgradeDetected = MutableStateFlow(false)
    val downgradeDetected: StateFlow<Boolean> = _downgradeDetected

    private val _migrationFailed = MutableStateFlow(false)
    val migrationFailed: StateFlow<Boolean> = _migrationFailed

    private val _migrationBackupPath = MutableStateFlow<String?>(null)
    val migrationBackupPath: StateFlow<String?> = _migrationBackupPath

    fun markDowngrade(value: Boolean) {
        _downgradeDetected.value = value
    }

    fun markMigrationFailed(backupPath: String?) {
        _migrationBackupPath.value = backupPath
        _migrationFailed.value = true
    }

    fun resetForTest() {
        _downgradeDetected.value = false
        _migrationFailed.value = false
        _migrationBackupPath.value = null
    }
}

/**
 * Explicit 1 -> 2 migration (segment J): adds the remaining jump hops JSON
 * column to ssh_host. Never destructive; no physical foreign keys.
 */
val MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE ssh_host ADD COLUMN jump_chain_json TEXT")
    }
}

/**
 * Explicit 2 -> 3 migration (segment L): adds the per-host port forwarding
 * rule table. Never destructive; no physical foreign keys.
 */
val MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `ssh_forward_rule` (" +
                "`uuid` TEXT NOT NULL, " +
                "`host_uuid` TEXT NOT NULL, " +
                "`type` TEXT NOT NULL, " +
                "`listen_address` TEXT NOT NULL, " +
                "`listen_port` INTEGER NOT NULL, " +
                "`target_address` TEXT, " +
                "`target_port` INTEGER, " +
                "`enabled` INTEGER NOT NULL DEFAULT 1, " +
                "`bind_lan` INTEGER NOT NULL DEFAULT 0, " +
                "`bind_lan_effective` INTEGER NOT NULL DEFAULT 0, " +
                "`lamport` INTEGER NOT NULL, " +
                "`device_id` TEXT NOT NULL, " +
                "`parent_hash` TEXT, " +
                "`ancestor_hashes` TEXT NOT NULL DEFAULT '[]', " +
                "`content_hash` TEXT NOT NULL, " +
                "`updated_at` INTEGER NOT NULL, " +
                "PRIMARY KEY(`uuid`))",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_ssh_forward_rule_host_uuid` " +
                "ON `ssh_forward_rule` (`host_uuid`)",
        )
    }
}

/**
 * The independent SSH database: `starveil-ssh.db`, version 3.
 *
 * RED LINES:
 * - No destructive fallback. A future schema change must ship an explicit
 *   Migration; version 2 adds `ssh_host.jump_chain_json` via MIGRATION_1_2,
 *   version 3 adds `ssh_forward_rule` via MIGRATION_2_3.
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
        SshForwardRuleEntity::class,
        SshSessionEntity::class,
        SshTombstoneEntity::class,
        SshDeviceEntity::class,
        SshSyncStateEntity::class,
        SshSyncBlobEntity::class,
        SshWebdavConfigEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class SshDatabase : RoomDatabase() {
    abstract fun groupDao(): SshGroupDao
    abstract fun hostDao(): SshHostDao
    abstract fun keyDao(): SshKeyDao
    abstract fun knownHostDao(): SshKnownHostDao
    abstract fun snippetDao(): SshSnippetDao
    abstract fun forwardDao(): SshForwardRuleDao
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
        private fun onDiskVersion(context: Context, passphrase: ByteArray): Int? {
            val file = context.getDatabasePath(DATABASE_NAME)
            if (!file.exists() || file.length() == 0L) return null
            return try {
                val db = CipherSQLiteDatabase.openDatabase(
                    file.absolutePath,
                    passphrase,
                    null,
                    CipherSQLiteDatabase.OPEN_READONLY,
                    null,
                )
                try {
                    db.version
                } finally {
                    db.close()
                }
            } catch (e: Exception) {
                null
            }
        }

        /** Copies the encrypted database (and WAL/SHM if present) before migration. */
        private fun backupBeforeMigration(context: Context, oldVersion: Int): String? {
            return try {
                val file = context.getDatabasePath(DATABASE_NAME)
                if (!file.exists()) return null
                val backup = File(file.parentFile, "$DATABASE_NAME.v$oldVersion.bak")
                file.copyTo(backup, overwrite = true)
                for (suffix in listOf("-wal", "-shm")) {
                    val side = File(file.absolutePath + suffix)
                    if (side.exists()) {
                        side.copyTo(File(backup.absolutePath + suffix), overwrite = true)
                    }
                }
                backup.absolutePath
            } catch (e: Exception) {
                null
            }
        }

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
            val oldVersion = onDiskVersion(context, passphrase)
            var backupPath: String? = null
            if (oldVersion != null && oldVersion < SshDatabaseGate.SUPPORTED_VERSION) {
                backupPath = backupBeforeMigration(context, oldVersion)
                if (backupPath == null) {
                    // Cannot secure a backup: do not touch the file.
                    SshDatabaseGate.markMigrationFailed(null)
                    return Room.inMemoryDatabaseBuilder(context, SshDatabase::class.java)
                        .addCallback(seedCallback(deviceName))
                        .build()
                }
            }
            val built = try {
                Room.databaseBuilder(context, SshDatabase::class.java, DATABASE_NAME)
                    .openHelperFactory(SupportOpenHelperFactory(passphrase))
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .addCallback(seedCallback(deviceName, seedBuiltinsOnOpen = true))
                    .build()
            } catch (e: Exception) {
                SshDatabaseGate.markMigrationFailed(backupPath)
                return Room.inMemoryDatabaseBuilder(context, SshDatabase::class.java)
                    .addCallback(seedCallback(deviceName))
                    .build()
            }
            // Force the migration synchronously so a failure lands on the
            // explicit migration-error page instead of a broken screen.
            try {
                built.openHelper.writableDatabase
            } catch (e: Exception) {
                runCatching { built.close() }
                SshDatabaseGate.markMigrationFailed(backupPath)
                return Room.inMemoryDatabaseBuilder(context, SshDatabase::class.java)
                    .addCallback(seedCallback(deviceName))
                    .build()
            }
            return built
        }
    }
}
