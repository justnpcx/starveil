package com.justnpcx.starveil.feature.ssh.data

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class SshMigrationTest {

    @Test
    fun `migration 1 to 2 adds jump_chain_json and keeps existing hosts`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-test-${System.nanoTime()}.db"
        context.deleteDatabase(name)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(name)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE ssh_host (uuid TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, " +
                                "jump_host_uuid TEXT)",
                        )
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )
        try {
            val db = helper.writableDatabase
            db.execSQL("INSERT INTO ssh_host (uuid, name, jump_host_uuid) VALUES ('h1', 'prod', NULL)")
            MIGRATION_1_2.migrate(db)
            db.version = 2

            val columns = mutableSetOf<String>()
            db.query("PRAGMA table_info(ssh_host)").use { c ->
                while (c.moveToNext()) columns += c.getString(1)
            }
            assertTrue(columns.contains("jump_chain_json"))
            assertTrue(columns.contains("jump_host_uuid"))
            db.query("SELECT name, jump_chain_json FROM ssh_host WHERE uuid = 'h1'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("prod", c.getString(0))
                assertTrue(c.isNull(1))
            }
        } finally {
            helper.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun `migration 2 to 3 creates ssh_forward_rule with local effective column and index`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-2-3-test-${System.nanoTime()}.db"
        context.deleteDatabase(name)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(name)
                .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE ssh_host (uuid TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL)",
                        )
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )
        try {
            val db = helper.writableDatabase
            db.execSQL("INSERT INTO ssh_host (uuid, name) VALUES ('h1', 'prod')")
            MIGRATION_2_3.migrate(db)
            db.version = 3

            val columns = mutableSetOf<String>()
            db.query("PRAGMA table_info(ssh_forward_rule)").use { c ->
                while (c.moveToNext()) columns += c.getString(1)
            }
            listOf(
                "uuid", "host_uuid", "type", "listen_address", "listen_port",
                "target_address", "target_port", "enabled", "bind_lan",
                "bind_lan_effective", "lamport", "device_id", "parent_hash",
                "ancestor_hashes", "content_hash", "updated_at",
            ).forEach { assertTrue("missing column $it", columns.contains(it)) }
            db.execSQL(
                "INSERT INTO ssh_forward_rule (uuid, host_uuid, type, listen_address, " +
                    "listen_port, enabled, bind_lan, bind_lan_effective, lamport, device_id, " +
                    "parent_hash, ancestor_hashes, content_hash, updated_at) VALUES " +
                    "('r1', 'h1', 'local', '127.0.0.1', 8080, 1, 0, 0, 1, 'd1', NULL, '[]', 'hash', 1)",
            )
            db.query("SELECT enabled, bind_lan, bind_lan_effective FROM ssh_forward_rule WHERE uuid = 'r1'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1, c.getInt(0))
                assertEquals(0, c.getInt(1))
                assertEquals(0, c.getInt(2))
            }
            db.query("SELECT name FROM ssh_host WHERE uuid = 'h1'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("prod", c.getString(0))
            }
        } finally {
            helper.close()
            context.deleteDatabase(name)
        }
    }
}
