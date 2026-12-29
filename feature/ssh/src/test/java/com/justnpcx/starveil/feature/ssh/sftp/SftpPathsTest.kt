package com.justnpcx.starveil.feature.ssh.sftp

import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SftpPathsTest {

    @Test
    fun `normalize collapses slashes dots and parent segments`() {
        assertEquals("/", SftpPaths.normalize(""))
        assertEquals("/", SftpPaths.normalize("/"))
        assertEquals("/a/b", SftpPaths.normalize("//a/./b/"))
        assertEquals("/a", SftpPaths.normalize("/a/b/.."))
        assertEquals("/", SftpPaths.normalize("/.."))
        assertEquals("/a/c", SftpPaths.normalize("a/b/../c"))
    }

    @Test
    fun `join parent and name handle root and nested paths`() {
        assertEquals("/file", SftpPaths.join("/", "file"))
        assertEquals("/dir/file", SftpPaths.join("/dir/", "file"))
        assertNull(SftpPaths.parent("/"))
        assertEquals("/", SftpPaths.parent("/dir"))
        assertEquals("/dir", SftpPaths.parent("/dir/file"))
        assertEquals("/", SftpPaths.name("/"))
        assertEquals("file", SftpPaths.name("/dir/file"))
    }

    @Test
    fun `breadcrumbs start at root and accumulate paths`() {
        assertEquals(
            listOf(SftpBreadcrumb("/", "/")),
            SftpPaths.breadcrumbs("/"),
        )
        assertEquals(
            listOf(
                SftpBreadcrumb("/", "/"),
                SftpBreadcrumb("a", "/a"),
                SftpBreadcrumb("b", "/a/b"),
            ),
            SftpPaths.breadcrumbs("/a/b/"),
        )
    }

    @Test
    fun `entry names reject separators dot segments blanks and control bytes`() {
        assertTrue(SftpPaths.isValidName("readme.txt"))
        assertTrue(SftpPaths.isValidName("中文 文件.txt"))
        assertFalse(SftpPaths.isValidName(""))
        assertFalse(SftpPaths.isValidName(" "))
        assertFalse(SftpPaths.isValidName("."))
        assertFalse(SftpPaths.isValidName(".."))
        assertFalse(SftpPaths.isValidName("a/b"))
        assertFalse(SftpPaths.isValidName(" leading"))
        assertFalse(SftpPaths.isValidName("trailing "))
        assertFalse(SftpPaths.isValidName("a\u0000b"))
        assertFalse(SftpPaths.isValidName("x".repeat(256)))
    }

    @Test
    fun `visible entries hide dotfiles and sort directories first then name`() {
        val entries = listOf(
            SftpEntry("z.txt", false, size = 1),
            SftpEntry(".hidden", false, size = 2),
            SftpEntry("bdir", true),
            SftpEntry("Adir", true),
            SftpEntry("a.txt", false, size = 3),
        )
        val visible = SftpPaths.visibleEntries(entries, showHidden = false)
        assertEquals(listOf("Adir", "bdir", "a.txt", "z.txt"), visible.map { it.name })
        val all = SftpPaths.visibleEntries(entries, showHidden = true)
        assertEquals(listOf("Adir", "bdir", ".hidden", "a.txt", "z.txt"), all.map { it.name })
    }

    @Test
    fun `byte formatting uses binary units and stable precision`() {
        assertEquals("0 B", SftpPaths.formatBytes(0))
        assertEquals("512 B", SftpPaths.formatBytes(512))
        assertEquals("1.0 KB", SftpPaths.formatBytes(1024))
        assertEquals("1.5 KB", SftpPaths.formatBytes(1536))
        assertEquals("2.0 MB", SftpPaths.formatBytes(2L * 1024 * 1024))
        assertEquals("100 KB", SftpPaths.formatBytes(100L * 1024))
        assertEquals("1.0 GB", SftpPaths.formatBytes(1024L * 1024 * 1024))
    }

    @Test
    fun `percent clamps and is null without a positive total`() {
        assertNull(SftpPaths.percent(10, null))
        assertNull(SftpPaths.percent(10, 0))
        assertEquals(0, SftpPaths.percent(0, 100))
        assertEquals(50, SftpPaths.percent(50, 100))
        assertEquals(100, SftpPaths.percent(200, 100))
        assertEquals(33, SftpPaths.percent(1, 3))
    }

    @Test
    fun `mtime formats in the given zone and blank on missing values`() {
        val zone = ZoneOffset.ofHours(8)
        assertEquals("2023-11-15 06:13", SftpPaths.formatMtime(1700000000L, zone))
        assertEquals("2026-12-29 12:34", SftpPaths.formatMtime(1798518840L, zone))
        assertEquals("", SftpPaths.formatMtime(null, zone))
        assertEquals("", SftpPaths.formatMtime(0L, ZoneId.of("UTC")))
    }
}
