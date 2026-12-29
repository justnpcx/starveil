package com.justnpcx.starveil.feature.ssh.sftp

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.runBlocking
import org.connectbot.sshlib.SftpAttributes
import org.connectbot.sshlib.SftpClient
import org.connectbot.sshlib.SftpDirectoryEntry
import org.connectbot.sshlib.SftpFileHandle
import org.connectbot.sshlib.SftpOpenFlag
import org.connectbot.sshlib.SftpResult
import org.connectbot.sshlib.SftpStatusCode
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SftpOpsTest {

    private class FakeSftpClient : SftpClient {
        val files = linkedMapOf<String, ByteArray>()
        val dirs = linkedSetOf("/")
        val denied = mutableSetOf<String>()
        var failWriteAt: Long? = null
        private val handles = mutableMapOf<SftpFileHandle, String>()
        private var nextHandle = 0

        fun addFile(path: String, bytes: ByteArray) {
            dirs.add(path.substringBeforeLast('/').ifEmpty { "/" })
            files[path] = bytes
        }

        fun addDir(path: String) {
            var p = ""
            for (seg in path.trim('/').split('/')) {
                p = "$p/$seg"
                dirs.add(p)
            }
        }

        private fun checkDenied(path: String) {
            if (denied.any { path == it || path.startsWith("$it/") }) {
                throw IllegalStateException("denied")
            }
        }

        override val protocolVersion: Int = 3
        override val isOpen: Boolean = true

        override suspend fun open(
            path: String,
            flags: Set<SftpOpenFlag>,
            attrs: SftpAttributes,
        ): SftpResult<SftpFileHandle> {
            if (path in denied) return SftpResult.ServerError(SftpStatusCode.PERMISSION_DENIED, "Permission denied")
            val wantsWrite = SftpOpenFlag.WRITE in flags || SftpOpenFlag.CREATE in flags
            if (!wantsWrite && path !in files) {
                return SftpResult.ServerError(SftpStatusCode.NO_SUCH_FILE, "No such file")
            }
            if (wantsWrite) {
                if (SftpOpenFlag.TRUNCATE in flags || path !in files) files[path] = ByteArray(0)
            }
            val ctor = SftpFileHandle::class.java.getDeclaredConstructor(ByteArray::class.java)
            ctor.isAccessible = true
            val h = ctor.newInstance(byteArrayOf(nextHandle++.toByte()))
            handles[h] = path
            return SftpResult.Success(h)
        }

        override suspend fun close(handle: SftpFileHandle): SftpResult<Unit> {
            handles.remove(handle)
            return SftpResult.Success(Unit)
        }

        override suspend fun read(handle: SftpFileHandle, offset: Long, len: Int): SftpResult<ByteArray> {
            val data = files[handles[handle]] ?: return SftpResult.ServerError(SftpStatusCode.NO_SUCH_FILE, "No such file")
            if (offset >= data.size) {
                val ctor = SftpResult.Success::class.java.getDeclaredConstructor(Any::class.java)
                @Suppress("UNCHECKED_CAST")
                return ctor.newInstance(null) as SftpResult<ByteArray>
            }
            val end = minOf(data.size.toLong(), offset + len).toInt()
            return SftpResult.Success(data.copyOfRange(offset.toInt(), end))
        }

        override suspend fun write(handle: SftpFileHandle, offset: Long, data: ByteArray): SftpResult<Unit> {
            val path = handles[handle] ?: return SftpResult.ServerError(SftpStatusCode.FAILURE, "Failure")
            failWriteAt?.let { limit ->
                if (offset + data.size > limit) {
                    return SftpResult.IoError(IOException("injected write failure"))
                }
            }
            val old = files[path] ?: ByteArray(0)
            val newSize = maxOf(old.size, (offset + data.size).toInt())
            val out = ByteArray(newSize)
            old.copyInto(out)
            data.copyInto(out, offset.toInt())
            files[path] = out
            return SftpResult.Success(Unit)
        }

        override suspend fun stat(path: String): SftpResult<SftpAttributes> {
            if (path in denied) return SftpResult.ServerError(SftpStatusCode.PERMISSION_DENIED, "Permission denied")
            if (path in dirs) return SftpResult.Success(SftpAttributes(permissions = 0x41ED))
            files[path]?.let { return SftpResult.Success(SftpAttributes(size = it.size.toLong(), permissions = 0x81A4)) }
            return SftpResult.ServerError(SftpStatusCode.NO_SUCH_FILE, "No such file")
        }

        override suspend fun lstat(path: String): SftpResult<SftpAttributes> = stat(path)

        override suspend fun fstat(handle: SftpFileHandle): SftpResult<SftpAttributes> =
            SftpResult.ProtocolError("unused")

        override suspend fun setstat(path: String, attrs: SftpAttributes): SftpResult<Unit> =
            SftpResult.ProtocolError("unused")

        override suspend fun fsetstat(handle: SftpFileHandle, attrs: SftpAttributes): SftpResult<Unit> =
            SftpResult.ProtocolError("unused")

        override suspend fun opendir(path: String): SftpResult<SftpFileHandle> =
            SftpResult.ProtocolError("unused")

        override suspend fun readdir(handle: SftpFileHandle): SftpResult<List<SftpDirectoryEntry>> =
            SftpResult.ProtocolError("unused")

        override suspend fun listdir(path: String): SftpResult<List<SftpDirectoryEntry>> {
            if (path in denied) return SftpResult.ServerError(SftpStatusCode.PERMISSION_DENIED, "Permission denied")
            if (path !in dirs) return SftpResult.ServerError(SftpStatusCode.NO_SUCH_FILE, "No such file")
            val out = ArrayList<SftpDirectoryEntry>()
            out.add(SftpDirectoryEntry(".", "drwxr-xr-x .", SftpAttributes(permissions = 0x41ED)))
            out.add(SftpDirectoryEntry("..", "drwxr-xr-x ..", SftpAttributes(permissions = 0x41ED)))
            val prefix = if (path == "/") "/" else "$path/"
            for (d in dirs) {
                if (d != path && d.startsWith(prefix) && !d.removePrefix(prefix).contains('/')) {
                    out.add(SftpDirectoryEntry(d.substringAfterLast('/'), "drwxr-xr-x", SftpAttributes(permissions = 0x41ED)))
                }
            }
            for ((f, data) in files) {
                if (f.startsWith(prefix) && !f.removePrefix(prefix).contains('/')) {
                    out.add(
                        SftpDirectoryEntry(
                            f.substringAfterLast('/'),
                            "-rw-r--r--",
                            SftpAttributes(size = data.size.toLong(), mtime = 1700000000, permissions = 0x81A4),
                        ),
                    )
                }
            }
            return SftpResult.Success(out)
        }

        override suspend fun mkdir(path: String, attrs: SftpAttributes): SftpResult<Unit> {
            if (path in dirs || path in files) return SftpResult.ServerError(SftpStatusCode.FAILURE, "Failure")
            dirs.add(path)
            return SftpResult.Success(Unit)
        }

        override suspend fun rmdir(path: String): SftpResult<Unit> {
            if (path !in dirs) return SftpResult.ServerError(SftpStatusCode.NO_SUCH_FILE, "No such file")
            dirs.remove(path)
            return SftpResult.Success(Unit)
        }

        override suspend fun remove(path: String): SftpResult<Unit> {
            if (path !in files) return SftpResult.ServerError(SftpStatusCode.NO_SUCH_FILE, "No such file")
            files.remove(path)
            return SftpResult.Success(Unit)
        }

        override suspend fun rename(oldPath: String, newPath: String): SftpResult<Unit> {
            if (newPath in files || newPath in dirs) return SftpResult.ServerError(SftpStatusCode.FAILURE, "Failure")
            val bytes = files.remove(oldPath)
            if (bytes != null) {
                files[newPath] = bytes
                return SftpResult.Success(Unit)
            }
            if (oldPath in dirs) {
                dirs.remove(oldPath)
                dirs.add(newPath)
                return SftpResult.Success(Unit)
            }
            return SftpResult.ServerError(SftpStatusCode.NO_SUCH_FILE, "No such file")
        }

        override suspend fun realpath(path: String): SftpResult<String> = SftpResult.Success(SftpPaths.normalize(path))
        override suspend fun readlink(path: String): SftpResult<String> =
            SftpResult.ServerError(SftpStatusCode.FAILURE, "Failure")
        override suspend fun symlink(linkPath: String, targetPath: String): SftpResult<Unit> =
            SftpResult.ProtocolError("unused")
        override fun close() = Unit
    }

    @Test
    fun `list drops dot entries and classifies dirs and files`() = runBlocking {
        val c = FakeSftpClient()
        c.addDir("/dir/sub")
        c.addFile("/dir/a.txt", "hello".toByteArray())
        val entries = SftpOps.list(c, "/dir")
        assertEquals(2, entries.size)
        val dir = entries.first { it.name == "sub" }
        assertTrue(dir.isDirectory)
        val file = entries.first { it.name == "a.txt" }
        assertFalse(file.isDirectory)
        assertEquals(5L, file.size)
        assertEquals(1700000000L, file.mtimeSeconds)
    }

    @Test
    fun `upload writes bytes reports progress and closes handle`() = runBlocking {
        val c = FakeSftpClient()
        val data = ByteArray(100_000) { (it % 251).toByte() }
        val progress = ArrayList<Long>()
        SftpOps.upload(c, "/big.bin", ByteArrayInputStream(data), data.size.toLong()) { done, _ ->
            progress.add(done)
        }
        assertArrayEquals(data, c.files["/big.bin"])
        assertTrue(progress.isNotEmpty())
        assertEquals(data.size.toLong(), progress.last())
        assertEquals(data.size.toLong(), progress.max())
    }

    @Test
    fun `cancelled upload removes partial new file and rethrows`() = runBlocking {
        val c = FakeSftpClient()
        val data = ByteArray(200_000) { 1 }
        try {
            SftpOps.upload(c, "/partial.bin", ByteArrayInputStream(data), data.size.toLong()) { _, _ ->
                throw CancellationException("cancelled")
            }
            fail("expected cancellation")
        } catch (_: CancellationException) {
            // expected
        }
        assertFalse(c.files.containsKey("/partial.bin"))
    }

    @Test
    fun `cooperative cancel stops upload cleanly and keeps client usable`() = runBlocking {
        val c = FakeSftpClient()
        val data = ByteArray(200_000) { 3 }
        var chunks = 0
        try {
            SftpOps.upload(
                c, "/coop.bin", ByteArrayInputStream(data), data.size.toLong(),
                onProgress = { _, _ -> chunks++ },
                shouldCancel = { chunks >= 1 },
            )
            fail("expected cancellation")
        } catch (_: CancellationException) {
            // expected
        }
        assertFalse(c.files.containsKey("/coop.bin"))
        assertTrue(SftpOps.list(c, "/").isEmpty())
    }

    @Test
    fun `failed upload of new file removes partial and reports io error`() = runBlocking {
        val c = FakeSftpClient()
        c.failWriteAt = 40_000L
        val data = ByteArray(100_000) { 2 }
        try {
            SftpOps.upload(c, "/broken.bin", ByteArrayInputStream(data), data.size.toLong())
            fail("expected failure")
        } catch (e: SftpException) {
            assertEquals(SftpErrorKind.IO, e.kind)
        }
        assertFalse(c.files.containsKey("/broken.bin"))
    }

    @Test
    fun `failed overwrite does not silently delete the existing target`() = runBlocking {
        val c = FakeSftpClient()
        c.addFile("/existing.bin", "old".toByteArray())
        c.failWriteAt = 1L
        try {
            SftpOps.upload(c, "/existing.bin", ByteArrayInputStream(ByteArray(10)), 10)
            fail("expected failure")
        } catch (_: SftpException) {
        }
        assertTrue(c.files.containsKey("/existing.bin"))
    }

    @Test
    fun `download reads chunks until eof and reports progress`() = runBlocking {
        val c = FakeSftpClient()
        val data = ByteArray(70_000) { (it % 13).toByte() }
        c.addFile("/src.bin", data)
        val out = ByteArrayOutputStream()
        val progress = ArrayList<Long>()
        SftpOps.download(c, "/src.bin", out, data.size.toLong()) { done, _ -> progress.add(done) }
        assertArrayEquals(data, out.toByteArray())
        assertEquals(data.size.toLong(), progress.last())
    }

    @Test
    fun `mkdir rename delete map server errors explicitly`() = runBlocking {
        val c = FakeSftpClient()
        c.addFile("/a.txt", "x".toByteArray())
        SftpOps.mkdir(c, "/newdir")
        assertTrue("/newdir" in c.dirs)
        try {
            SftpOps.mkdir(c, "/newdir")
            fail("expected already exists")
        } catch (e: SftpException) {
            assertEquals(SftpErrorKind.ALREADY_EXISTS, e.kind)
        }
        SftpOps.rename(c, "/a.txt", "/b.txt")
        assertTrue(c.files.containsKey("/b.txt"))
        assertFalse(c.files.containsKey("/a.txt"))
        c.addFile("/b.txt.bak", "y".toByteArray())
        try {
            SftpOps.rename(c, "/b.txt", "/b.txt.bak")
            fail("expected already exists")
        } catch (e: SftpException) {
            assertEquals(SftpErrorKind.ALREADY_EXISTS, e.kind)
        }
        c.addFile("/newdir/inner.txt", "z".toByteArray())
        val dirEntry = SftpEntry("newdir", isDirectory = true)
        try {
            SftpOps.delete(c, dirEntry, "/newdir")
            fail("expected not empty")
        } catch (e: SftpException) {
            assertEquals(SftpErrorKind.NOT_EMPTY, e.kind)
        }
        c.files.remove("/newdir/inner.txt")
        SftpOps.delete(c, dirEntry, "/newdir")
        assertFalse("/newdir" in c.dirs)
    }

    @Test
    fun `permission denied listing maps to permission kind with path`() = runBlocking {
        val c = FakeSftpClient()
        c.addDir("/private")
        c.denied.add("/private")
        try {
            SftpOps.list(c, "/private")
            fail("expected permission denied")
        } catch (e: SftpException) {
            assertEquals(SftpErrorKind.PERMISSION_DENIED, e.kind)
            assertEquals("/private", e.path)
        }
        assertNull(SftpOps.stat(c, "/missing"))
    }
}
