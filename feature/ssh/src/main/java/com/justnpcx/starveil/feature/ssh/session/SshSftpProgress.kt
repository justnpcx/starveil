package com.justnpcx.starveil.feature.ssh.session

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Progress surfaced in the SSH foreground-service notification (K segment). */
data class SftpTransferStatus(
    val active: Boolean = false,
    val upload: Boolean = true,
    val fileName: String = "",
    val done: Long = 0L,
    val total: Long? = null,
    val percent: Int? = null,
    val fileIndex: Int = 0,
    val fileCount: Int = 0,
)

object SshSftpProgress {
    private val _state = MutableStateFlow(SftpTransferStatus())
    val state: StateFlow<SftpTransferStatus> = _state

    fun start(upload: Boolean, fileName: String, total: Long?, fileIndex: Int, fileCount: Int) {
        _state.value = SftpTransferStatus(
            active = true,
            upload = upload,
            fileName = fileName,
            done = 0L,
            total = total,
            percent = 0,
            fileIndex = fileIndex,
            fileCount = fileCount,
        )
    }

    fun update(done: Long, total: Long?, percent: Int?) {
        val current = _state.value
        if (!current.active) return
        _state.value = current.copy(
            done = done,
            total = total ?: current.total,
            percent = percent,
        )
    }

    fun clear() {
        _state.value = SftpTransferStatus()
    }
}
