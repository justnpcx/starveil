package com.justnpcx.starveil.feature.ssh.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justnpcx.starveil.feature.ssh.data.SshStore
import com.justnpcx.starveil.feature.ssh.session.SessionPhase
import com.justnpcx.starveil.feature.ssh.session.SshConnectionManager
import com.justnpcx.starveil.feature.ssh.session.SshSftpProgress
import com.justnpcx.starveil.feature.ssh.sftp.SftpEntry
import com.justnpcx.starveil.feature.ssh.sftp.SftpErrorKind
import com.justnpcx.starveil.feature.ssh.sftp.SftpException
import com.justnpcx.starveil.feature.ssh.sftp.SftpOps
import com.justnpcx.starveil.feature.ssh.sftp.SftpPaths
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.connectbot.sshlib.SftpClient
import org.connectbot.sshlib.SftpResult

data class SftpTransferUi(
    val upload: Boolean,
    val fileName: String,
    val done: Long = 0L,
    val total: Long? = null,
    val percent: Int? = null,
    val fileIndex: Int = 1,
    val fileCount: Int = 1,
)

data class SftpOverwritePrompt(
    val upload: Boolean,
    val remotePath: String,
    val displayName: String,
)

enum class SftpNotice {
    UPLOAD_DONE,
    DOWNLOAD_DONE,
    CANCELLED,
    DELETED,
    RENAMED,
    MKDIR_DONE,
}

data class SftpUiState(
    val hostName: String = "",
    val connected: Boolean = false,
    val path: String = "/",
    val entries: List<SftpEntry> = emptyList(),
    val showHidden: Boolean = false,
    val loading: Boolean = false,
    val listError: SftpException? = null,
    val actionError: SftpException? = null,
    val transfer: SftpTransferUi? = null,
    val overwritePrompt: SftpOverwritePrompt? = null,
    val busy: Boolean = false,
)

@HiltViewModel
class SftpViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val manager: SshConnectionManager,
    private val store: SshStore,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    val hostUuid: String? = savedStateHandle.get<String>("hostUuid")
    private val sessionUuidArg: String? = savedStateHandle.get<String>("sessionUuid")

    private val _state = MutableStateFlow(SftpUiState())
    val state: StateFlow<SftpUiState> = _state.asStateFlow()

    private val _notices = MutableSharedFlow<SftpNotice>(extraBufferCapacity = 8)
    val notices: SharedFlow<SftpNotice> = _notices.asSharedFlow()

    private var client: SftpClient? = null
    private var resolvedSessionUuid: String? = null
    private var rawEntries: List<SftpEntry> = emptyList()
    private var opened = false
    private var openInFlight = false
    private var transferJob: Job? = null
    private val transferScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    @Volatile
    private var cancelRequested = false
    private var overwriteDeferred: CompletableDeferred<Boolean>? = null
    private var lastProgressAt = 0L

    init {
        viewModelScope.launch {
            val hosts = store.observeHosts()
            hosts.collect { list ->
                val name = list.firstOrNull { it.uuid == hostUuid }?.name ?: ""
                _state.update { it.copy(hostName = name) }
            }
        }
        viewModelScope.launch {
            manager.sessions.collect { sessions ->
                val session = sessions.firstOrNull { it.uuid == sessionUuidArg }
                    ?: sessions.firstOrNull { it.hostUuid == hostUuid && it.phase == SessionPhase.CONNECTED }
                    ?: sessions.firstOrNull { it.hostUuid == hostUuid }
                val connected = session?.phase == SessionPhase.CONNECTED && !session.restored
                resolvedSessionUuid = session?.uuid
                val wasConnected = _state.value.connected
                _state.update { it.copy(connected = connected) }
                if (connected) {
                    if (!opened && !openInFlight && client == null) openSftp()
                } else if (wasConnected || client != null) {
                    // Session dropped: fail the transfer explicitly (no resume).
                    val hadTransfer = _state.value.transfer != null
                    cancelTransferInternal(disconnect = true)
                    closeClient()
                    opened = false
                    _state.update {
                        it.copy(
                            listError = SftpException(SftpErrorKind.DISCONNECTED),
                            actionError = if (hadTransfer) SftpException(SftpErrorKind.DISCONNECTED) else it.actionError,
                            loading = false,
                        )
                    }
                }
            }
        }
    }

    private fun openSftp() {
        val sessionUuid = resolvedSessionUuid ?: return
        openInFlight = true
        viewModelScope.launch {
            val result = runCatching { manager.openSftp(sessionUuid) }.getOrElse { SftpResult.IoError(it) }
            openInFlight = false
            when (result) {
                is SftpResult.Success -> {
                    client = result.value
                    opened = true
                    _state.update { it.copy(listError = null, connected = true) }
                    loadDir(_state.value.path)
                }
                is SftpResult.ServerError -> {
                    opened = false
                    _state.update {
                        it.copy(
                            listError = SftpException(
                                SftpErrorKind.PROTOCOL,
                                detail = "${result.statusCode}: ${result.message}",
                            ),
                            loading = false,
                        )
                    }
                }
                is SftpResult.ProtocolError -> {
                    opened = false
                    val kind = if (result.message.startsWith("session-")) {
                        SftpErrorKind.DISCONNECTED
                    } else {
                        SftpErrorKind.PROTOCOL
                    }
                    _state.update {
                        it.copy(listError = SftpException(kind, detail = result.message), loading = false)
                    }
                }
                is SftpResult.IoError -> {
                    opened = false
                    _state.update {
                        it.copy(
                            listError = SftpException(
                                SftpErrorKind.IO,
                                detail = result.cause.message,
                                cause = result.cause,
                            ),
                            loading = false,
                        )
                    }
                }
            }
        }
    }

    private fun closeClient() {
        val c = client ?: return
        client = null
        val sessionUuid = resolvedSessionUuid
        if (sessionUuid != null) manager.closeSftp(sessionUuid, c) else runCatching { c.close() }
    }

    fun retry() {
        val c = client
        if (c != null && c.isOpen) {
            loadDir(_state.value.path)
        } else {
            closeClient()
            opened = false
            openSftp()
        }
    }

    fun refresh() = loadDir(_state.value.path)

    fun enter(entry: SftpEntry) {
        if (!entry.isDirectory) return
        loadDir(SftpPaths.join(_state.value.path, entry.name))
    }

    fun navigateTo(path: String) = loadDir(SftpPaths.normalize(path))

    fun up() {
        val parent = SftpPaths.parent(_state.value.path) ?: return
        loadDir(parent)
    }

    fun toggleHidden() {
        val show = !_state.value.showHidden
        _state.update {
            it.copy(
                showHidden = show,
                entries = SftpPaths.visibleEntries(rawEntries, show),
            )
        }
    }

    private fun loadDir(path: String) {
        val c = client
        val normalized = SftpPaths.normalize(path)
        if (c == null) {
            _state.update { it.copy(listError = SftpException(SftpErrorKind.DISCONNECTED)) }
            return
        }
        _state.update { it.copy(loading = true, listError = null) }
        viewModelScope.launch {
            try {
                val entries = withContext(Dispatchers.IO) { SftpOps.list(c, normalized) }
                rawEntries = entries
                _state.update {
                    it.copy(
                        path = normalized,
                        entries = SftpPaths.visibleEntries(entries, it.showHidden),
                        loading = false,
                        listError = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _state.update {
                    it.copy(
                        loading = false,
                        listError = e.toSftpException(normalized),
                    )
                }
            }
        }
    }

    fun dismissActionError() {
        _state.update { it.copy(actionError = null) }
    }

    fun confirmOverwrite(overwrite: Boolean) {
        val prompt = _state.value.overwritePrompt ?: return
        _state.update { it.copy(overwritePrompt = null) }
        overwriteDeferred?.complete(overwrite)
        overwriteDeferred = null
    }

    fun upload(uris: List<Uri>) {
        if (uris.isEmpty()) return
        if (client == null) {
            _state.update { it.copy(actionError = SftpException(SftpErrorKind.DISCONNECTED)) }
            return
        }
        if (transferJob?.isActive == true) return
        val c = client ?: return
        cancelRequested = false
        manager.ensureForegroundService()
        transferJob = transferScope.launch {
            var uploadedAny = false
            var failed = false
            try {
                uris.forEachIndexed { index, uri ->
                    val name = resolveDisplayName(uri)
                    val size = resolveSize(uri)
                    if (!SftpPaths.isValidName(name)) {
                        _state.update { it.copy(actionError = SftpException(SftpErrorKind.INVALID_NAME, name)) }
                        failed = true
                        return@forEachIndexed
                    }
                    val dir = _state.value.path
                    val target = SftpPaths.join(dir, name)
                    val exists = withContext(Dispatchers.IO) { runCatching { SftpOps.exists(c, target) }.getOrDefault(false) }
                    if (exists) {
                        val proceed = askOverwrite(
                            SftpOverwritePrompt(upload = true, remotePath = target, displayName = name),
                        )
                        if (!proceed) {
                            _notices.tryEmit(SftpNotice.CANCELLED)
                            return@forEachIndexed
                        }
                    }
                    startTransfer(upload = true, fileName = name, total = size, index = index, count = uris.size)
                    try {
                        withContext(Dispatchers.IO) {
                            val input = context.contentResolver.openInputStream(uri)
                                ?: throw IOException("open-input-failed")
                            input.use { stream ->
                                SftpOps.upload(
                                    c, target, stream, size,
                                    onProgress = { done, total -> reportProgress(done, total) },
                                    shouldCancel = { cancelRequested },
                                )
                            }
                        }
                        uploadedAny = true
                    } finally {
                        endTransfer()
                    }
                }
                if (uploadedAny && !failed) _notices.tryEmit(SftpNotice.UPLOAD_DONE)
            } catch (e: CancellationException) {
                endTransfer()
                if (e !is DisconnectCancellation) _notices.tryEmit(SftpNotice.CANCELLED)
            } catch (e: Throwable) {
                endTransfer()
                if (!currentCoroutineContext().isActive) {
                    _notices.tryEmit(SftpNotice.CANCELLED)
                } else {
                    _state.update { it.copy(actionError = e.toSftpException(_state.value.path)) }
                }
            } finally {
                endTransfer()
                transferJob = null
                if (_state.value.connected) refresh()
            }
        }
    }

    fun downloadTo(uri: Uri, entry: SftpEntry) {
        val c = client ?: run {
            _state.update { it.copy(actionError = SftpException(SftpErrorKind.DISCONNECTED)) }
            return
        }
        if (transferJob?.isActive == true) return
        cancelRequested = false
        manager.ensureForegroundService()
        val remotePath = SftpPaths.join(_state.value.path, entry.name)
        transferJob = transferScope.launch {
            try {
                val size = entry.size
                startTransfer(upload = false, fileName = entry.name, total = size, index = 1, count = 1)
                try {
                    withContext(Dispatchers.IO) {
                        val output = context.contentResolver.openOutputStream(uri, "wt")
                            ?: throw IOException("open-output-failed")
                        output.use { stream ->
                            SftpOps.download(
                                c, remotePath, stream, size,
                                onProgress = { done, total -> reportProgress(done, total) },
                                shouldCancel = { cancelRequested },
                            )
                        }
                    }
                } finally {
                    endTransfer()
                }
                _notices.tryEmit(SftpNotice.DOWNLOAD_DONE)
            } catch (e: CancellationException) {
                endTransfer()
                runCatching { context.contentResolver.delete(uri, null, null) }
                if (e !is DisconnectCancellation) _notices.tryEmit(SftpNotice.CANCELLED)
            } catch (e: Throwable) {
                endTransfer()
                runCatching { context.contentResolver.delete(uri, null, null) }
                if (!currentCoroutineContext().isActive) {
                    _notices.tryEmit(SftpNotice.CANCELLED)
                } else {
                    _state.update { it.copy(actionError = e.toSftpException(remotePath)) }
                }
            } finally {
                endTransfer()
                transferJob = null
                if (_state.value.connected) refresh()
            }
        }
    }

    fun mkdir(name: String) {
        val c = client ?: return
        if (!SftpPaths.isValidName(name)) {
            _state.update { it.copy(actionError = SftpException(SftpErrorKind.INVALID_NAME, name)) }
            return
        }
        val target = SftpPaths.join(_state.value.path, name)
        runOp(target) {
            SftpOps.mkdir(c, target)
            _notices.tryEmit(SftpNotice.MKDIR_DONE)
        }
    }

    fun rename(entry: SftpEntry, newName: String) {
        val c = client ?: return
        if (!SftpPaths.isValidName(newName)) {
            _state.update { it.copy(actionError = SftpException(SftpErrorKind.INVALID_NAME, newName)) }
            return
        }
        val from = SftpPaths.join(_state.value.path, entry.name)
        val to = SftpPaths.join(_state.value.path, newName)
        if (from == to) return
        runOp(to) {
            SftpOps.rename(c, from, to)
            _notices.tryEmit(SftpNotice.RENAMED)
        }
    }

    fun delete(entry: SftpEntry) {
        val c = client ?: return
        val target = SftpPaths.join(_state.value.path, entry.name)
        runOp(target) {
            SftpOps.delete(c, entry, target)
            _notices.tryEmit(SftpNotice.DELETED)
        }
    }

    private fun runOp(path: String, block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, actionError = null) }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { block() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _state.update { it.copy(actionError = e.toSftpException(path)) }
            } finally {
                _state.update { it.copy(busy = false) }
                if (_state.value.connected) refresh()
            }
        }
    }

    fun cancelTransfer() {
        // Cooperative cancel: the loop checks this flag between SFTP chunks so
        // the channel is never cancelled mid-packet (sshlib 0.4.0 corrupts the
        // SSH transport if a request coroutine is cancelled in flight).
        cancelRequested = true
    }

    private fun cancelTransferInternal(disconnect: Boolean) {
        cancelRequested = true
        val job = transferJob
        if (disconnect && job?.isActive == true) {
            job.cancel(DisconnectCancellation(true))
        }
        overwriteDeferred?.complete(false)
        overwriteDeferred = null
        _state.update { it.copy(overwritePrompt = null, transfer = null) }
        SshSftpProgress.clear()
    }

    private suspend fun askOverwrite(prompt: SftpOverwritePrompt): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        overwriteDeferred = deferred
        _state.update { it.copy(overwritePrompt = prompt) }
        return deferred.await()
    }

    private fun startTransfer(upload: Boolean, fileName: String, total: Long?, index: Int, count: Int) {
        lastProgressAt = 0L
        SshSftpProgress.start(upload, fileName, total, index, count)
        _state.update {
            it.copy(
                transfer = SftpTransferUi(
                    upload = upload,
                    fileName = fileName,
                    done = 0L,
                    total = total,
                    percent = SftpPaths.percent(0L, total),
                    fileIndex = index,
                    fileCount = count,
                ),
            )
        }
    }

    private fun reportProgress(done: Long, total: Long?) {
        val now = System.currentTimeMillis()
        val percent = SftpPaths.percent(done, total)
        val finalChunk = total != null && done >= total
        if (!finalChunk && now - lastProgressAt < 80L) return
        lastProgressAt = now
        SshSftpProgress.update(done, total, percent)
        _state.update { s ->
            val t = s.transfer ?: return@update s
            s.copy(transfer = t.copy(done = done, total = total ?: t.total, percent = percent))
        }
    }

    private fun endTransfer() {
        SshSftpProgress.clear()
        _state.update { it.copy(transfer = null) }
    }

    private fun resolveDisplayName(uri: Uri): String {
        var name: String? = null
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) name = c.getString(idx)
                }
            }
        }
        return name ?: uri.lastPathSegment?.substringAfterLast('/') ?: "file"
    }

    private fun resolveSize(uri: Uri): Long? {
        var size: Long? = null
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !c.isNull(idx)) size = c.getLong(idx)
                }
            }
        }
        return size?.takeIf { it >= 0L }
    }

    private fun Throwable.toSftpException(path: String?): SftpException = when (this) {
        is SftpException -> this
        else -> SftpException(SftpErrorKind.IO, path, message, this)
    }

    override fun onCleared() {
        cancelRequested = true
        overwriteDeferred?.complete(false)
        overwriteDeferred = null
        val job = transferJob
        if (job != null && job.isActive) {
            // Let the cooperative cancel finish its cleanup before closing the
            // SFTP channel; viewModelScope is cancelled by the framework.
            transferScope.launch {
                job.join()
                closeClient()
                transferScope.cancel()
            }
        } else {
            closeClient()
            transferScope.cancel()
        }
        opened = false
        super.onCleared()
    }
}

private class DisconnectCancellation(val disconnect: Boolean) : CancellationException("session-disconnected")
