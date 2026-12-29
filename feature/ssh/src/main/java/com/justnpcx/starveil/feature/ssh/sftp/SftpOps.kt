package com.justnpcx.starveil.feature.ssh.sftp

import java.io.InputStream
import java.io.OutputStream
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.connectbot.sshlib.SftpAttributes
import org.connectbot.sshlib.SftpClient
import org.connectbot.sshlib.SftpDirectoryEntry
import org.connectbot.sshlib.SftpFileHandle
import org.connectbot.sshlib.SftpOpenFlag
import org.connectbot.sshlib.SftpResult
import org.connectbot.sshlib.SftpStatusCode

/**
 * SFTP operations over an already-authenticated channel (task book K segment).
 * Transfers are forward-only: a failure or cancellation never pretends to
 * resume; callers surface the failure explicitly (no resume in this segment).
 */
object SftpOps {
    const val CHUNK_SIZE = 32 * 1024

    suspend fun list(client: SftpClient, path: String): List<SftpEntry> {
        val result = client.listdir(path)
        val raw = result.unwrap(path)
        return raw.mapNotNull { entry -> toEntry(entry) }
    }

    suspend fun stat(client: SftpClient, path: String): SftpEntry? {
        return when (val result = client.stat(path)) {
            is SftpResult.Success -> entryFromAttrs(SftpPaths.name(path), result.value)
            is SftpResult.ServerError -> {
                if (result.statusCode == SftpStatusCode.NO_SUCH_FILE) null
                else throw result.toException(path)
            }
            is SftpResult.ProtocolError -> throw SftpException(SftpErrorKind.PROTOCOL, path, result.message)
            is SftpResult.IoError -> throw SftpException(SftpErrorKind.IO, path, result.cause.message, result.cause)
        }
    }

    suspend fun exists(client: SftpClient, path: String): Boolean = stat(client, path) != null

    suspend fun mkdir(client: SftpClient, path: String) {
        if (exists(client, path)) throw SftpException(SftpErrorKind.ALREADY_EXISTS, path)
        client.mkdir(path, SftpAttributes()).unwrap(path)
    }

    suspend fun rename(client: SftpClient, from: String, to: String) {
        if (exists(client, to)) throw SftpException(SftpErrorKind.ALREADY_EXISTS, to)
        client.rename(from, to).unwrap(from)
    }

    suspend fun delete(client: SftpClient, entry: SftpEntry, path: String) {
        if (entry.isDirectory) {
            val children = list(client, path)
            if (children.isNotEmpty()) throw SftpException(SftpErrorKind.NOT_EMPTY, path)
            client.rmdir(path).unwrap(path)
        } else {
            client.remove(path).unwrap(path)
        }
    }

    /**
     * Uploads [input] to [remotePath]. On failure/cancel the partial file is
     * removed only when the target did not exist before (an overwritten file
     * is never deleted silently). Progress is reported after every chunk.
     */
    suspend fun upload(
        client: SftpClient,
        remotePath: String,
        input: InputStream,
        totalSize: Long?,
        shouldCancel: () -> Boolean = { false },
        onProgress: (done: Long, total: Long?) -> Unit = { _, _ -> },
    ) {
        val existed = exists(client, remotePath)
        var handle: SftpFileHandle? = null
        try {
            val opened = client.open(
                remotePath,
                setOf(SftpOpenFlag.WRITE, SftpOpenFlag.CREATE, SftpOpenFlag.TRUNCATE),
                SftpAttributes(),
            ).unwrap(remotePath)
            handle = opened
            val buffer = ByteArray(CHUNK_SIZE)
            var offset = 0L
            while (true) {
                coroutineContext.ensureActive()
                if (shouldCancel()) throw CancellationException("transfer-cancelled")
                val read = input.read(buffer)
                if (read < 0) break
                if (read == 0) continue
                val chunk = if (read == buffer.size) buffer else buffer.copyOf(read)
                client.write(opened, offset, chunk).unwrap(remotePath)
                coroutineContext.ensureActive()
                offset += read
                onProgress(offset, totalSize)
            }
            coroutineContext.ensureActive()
            client.close(opened).unwrap(remotePath)
            handle = null
            onProgress(offset, totalSize ?: offset)
        } catch (e: CancellationException) {
            cleanupUpload(client, handle, remotePath, existed)
            throw e
        } catch (e: Throwable) {
            cleanupUpload(client, handle, remotePath, existed)
            if (!coroutineContext.isActive) throw CancellationException("cancelled", e)
            throw e
        }
    }

    private suspend fun cleanupUpload(
        client: SftpClient,
        handle: SftpFileHandle?,
        remotePath: String,
        existed: Boolean,
    ) {
        withContext(NonCancellable) {
            if (handle != null) {
                runCatching { client.close(handle) }
            }
            if (!existed) {
                runCatching { client.remove(remotePath) }
            }
        }
    }

    /** Downloads [remotePath] to [output]; EOF ends the stream, failure is explicit. */
    suspend fun download(
        client: SftpClient,
        remotePath: String,
        output: OutputStream,
        totalSize: Long?,
        shouldCancel: () -> Boolean = { false },
        onProgress: (done: Long, total: Long?) -> Unit = { _, _ -> },
    ) {
        var handle: SftpFileHandle? = null
        try {
            val opened = client.open(remotePath, setOf(SftpOpenFlag.READ), SftpAttributes()).unwrap(remotePath)
            handle = opened
            var offset = 0L
            while (true) {
                coroutineContext.ensureActive()
                if (shouldCancel()) throw CancellationException("transfer-cancelled")
                val result = client.read(opened, offset, CHUNK_SIZE)
                val data: ByteArray? = when (result) {
                    is SftpResult.Success -> result.value
                    is SftpResult.ServerError -> throw result.toException(remotePath)
                    is SftpResult.ProtocolError ->
                        throw SftpException(SftpErrorKind.PROTOCOL, remotePath, result.message)
                    is SftpResult.IoError ->
                        throw SftpException(SftpErrorKind.IO, remotePath, result.cause.message, result.cause)
                }
                coroutineContext.ensureActive()
                if (data == null || data.isEmpty()) break
                output.write(data)
                offset += data.size
                onProgress(offset, totalSize)
            }
            coroutineContext.ensureActive()
            client.close(opened).unwrap(remotePath)
            handle = null
            onProgress(offset, totalSize ?: offset)
        } catch (e: CancellationException) {
            closeDownloadHandle(client, handle)
            throw e
        } catch (e: Throwable) {
            closeDownloadHandle(client, handle)
            if (!coroutineContext.isActive) throw CancellationException("cancelled", e)
            throw e
        }
    }

    private suspend fun closeDownloadHandle(client: SftpClient, handle: SftpFileHandle?) {
        if (handle == null) return
        withContext(NonCancellable) { runCatching { client.close(handle) } }
    }

    internal fun toEntry(entry: SftpDirectoryEntry): SftpEntry? {
        val name = entry.filename
        if (name.isEmpty() || name == "." || name == "..") return null
        val attrs = entry.attrs
        val perms = attrs.permissions
        val type = perms?.and(0xF000)
        val isDir = when (type) {
            0x4000 -> true
            0xA000 -> false
            null -> entry.longname.startsWith("d")
            else -> false
        }
        val isLink = type == 0xA000 || (type == null && entry.longname.startsWith("l"))
        return SftpEntry(
            name = name,
            isDirectory = isDir,
            isSymlink = isLink,
            size = attrs.size,
            mtimeSeconds = attrs.mtime?.toLong(),
            permissions = perms,
        )
    }

    internal fun entryFromAttrs(name: String, attrs: SftpAttributes): SftpEntry {
        val perms = attrs.permissions
        val type = perms?.and(0xF000)
        return SftpEntry(
            name = name,
            isDirectory = type == 0x4000,
            isSymlink = type == 0xA000,
            size = attrs.size,
            mtimeSeconds = attrs.mtime?.toLong(),
            permissions = perms,
        )
    }

    internal fun <T> SftpResult<T>.unwrap(path: String?): T = when (this) {
        is SftpResult.Success -> value
        is SftpResult.ServerError -> throw toException(path)
        is SftpResult.ProtocolError -> throw SftpException(SftpErrorKind.PROTOCOL, path, message)
        is SftpResult.IoError -> throw SftpException(SftpErrorKind.IO, path, cause.message, cause)
    }

    internal fun SftpResult.ServerError.toException(path: String?): SftpException {
        val detail = message
        val lower = detail.lowercase()
        val kind = when (statusCode) {
            SftpStatusCode.PERMISSION_DENIED -> SftpErrorKind.PERMISSION_DENIED
            SftpStatusCode.NO_SUCH_FILE -> SftpErrorKind.NO_SUCH_FILE
            SftpStatusCode.NO_CONNECTION, SftpStatusCode.CONNECTION_LOST -> SftpErrorKind.CONNECTION_LOST
            SftpStatusCode.OP_UNSUPPORTED -> SftpErrorKind.UNSUPPORTED
            SftpStatusCode.BAD_MESSAGE -> SftpErrorKind.PROTOCOL
            else -> when {
                lower.contains("exist") -> SftpErrorKind.ALREADY_EXISTS
                lower.contains("not empty") -> SftpErrorKind.NOT_EMPTY
                lower.contains("not a directory") -> SftpErrorKind.NOT_A_DIRECTORY
                lower.contains("permission") || lower.contains("denied") -> SftpErrorKind.PERMISSION_DENIED
                lower.contains("no such") -> SftpErrorKind.NO_SUCH_FILE
                else -> SftpErrorKind.UNKNOWN
            }
        }
        return SftpException(kind, path, detail)
    }
}
