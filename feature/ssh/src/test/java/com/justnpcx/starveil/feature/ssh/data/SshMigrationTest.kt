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
}
