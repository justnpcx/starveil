package com.justnpcx.starveil.feature.ssh.sftp

/** One remote directory entry (task book K segment). */
data class SftpEntry(
    val name: String,
    val isDirectory: Boolean,
    val isSymlink: Boolean = false,
    val size: Long? = null,
    val mtimeSeconds: Long? = null,
    val permissions: Int? = null,
)

data class SftpBreadcrumb(
    val label: String,
    val path: String,
)

enum class SftpErrorKind {
    PERMISSION_DENIED,
    NO_SUCH_FILE,
    NOT_A_DIRECTORY,
    ALREADY_EXISTS,
    NOT_EMPTY,
    INVALID_NAME,
    CONNECTION_LOST,
    DISCONNECTED,
    PROTOCOL,
    IO,
    UNSUPPORTED,
    UNKNOWN,
}

class SftpException(
    val kind: SftpErrorKind,
    val path: String? = null,
    val detail: String? = null,
    cause: Throwable? = null,
) : Exception(detail ?: kind.name, cause)
