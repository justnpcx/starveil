package com.justnpcx.starveil.feature.ssh.ui

import com.justnpcx.starveil.core.ui.theme.withWeight
import com.justnpcx.starveil.core.ui.components.StarveilDialog

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilGroupHeading
import com.justnpcx.starveil.core.ui.components.StarveilTextAction
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.data.SshDatabaseGate
import com.justnpcx.starveil.feature.ssh.data.SshDeviceEntity
import com.justnpcx.starveil.feature.ssh.data.SshKeyEntity
import com.justnpcx.starveil.feature.ssh.data.SshStore
import com.justnpcx.starveil.feature.ssh.sync.ConflictChoice
import com.justnpcx.starveil.feature.ssh.sync.ConflictKey
import com.justnpcx.starveil.feature.ssh.sync.ConflictKind
import com.justnpcx.starveil.feature.ssh.sync.PassphraseReason
import com.justnpcx.starveil.feature.ssh.sync.PreparedFileExport
import com.justnpcx.starveil.feature.ssh.sync.RevokeOutcome
import com.justnpcx.starveil.feature.ssh.sync.SshEnvelope
import com.justnpcx.starveil.feature.ssh.sync.SshSyncKeyException
import com.justnpcx.starveil.feature.ssh.sync.SshSyncKeyManager
import com.justnpcx.starveil.feature.ssh.sync.SshSyncRejectedException
import com.justnpcx.starveil.feature.ssh.sync.SshSyncService
import com.justnpcx.starveil.feature.ssh.sync.SyncConflict
import com.justnpcx.starveil.feature.ssh.sync.SyncExportReport
import com.justnpcx.starveil.feature.ssh.sync.SyncImportOutcome
import com.justnpcx.starveil.feature.ssh.sync.SyncMergeReport
import com.justnpcx.starveil.feature.ssh.sync.SyncRejectCode
import com.justnpcx.starveil.feature.ssh.sync.WebdavBlockReason
import com.justnpcx.starveil.feature.ssh.sync.WebdavErrorCode
import com.justnpcx.starveil.feature.ssh.sync.WebdavException
import com.justnpcx.starveil.feature.ssh.sync.WebdavRoute
import com.justnpcx.starveil.feature.ssh.sync.WebdavSyncOutcome
import com.justnpcx.starveil.feature.ssh.sync.WebdavSyncService
import com.justnpcx.starveil.feature.ssh.sync.WebdavTestOutcome
import com.justnpcx.starveil.core.model.SshProxyContract
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.ByteArrayOutputStream
import java.text.DateFormat
import java.util.Date
import javax.crypto.Cipher
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class SyncViewModel @Inject constructor(
    private val service: SshSyncService,
    private val keyManager: SshSyncKeyManager,
    private val store: SshStore,
    private val webdavService: WebdavSyncService,
    private val proxy: SshProxyContract,
) : ViewModel() {

    data class UiState(
        val configured: Boolean = false,
        val unlocked: Boolean = false,
        val lastSyncAt: Long? = null,
        val maxSeenRev: Int = 0,
        val pendingUpload: Boolean = false,
        val subscriptionSyncEnabled: Boolean = false,
        val recoveryKeyViewable: Boolean = true,
        val devices: List<SshDeviceEntity> = emptyList(),
        val keys: List<SshKeyEntity> = emptyList(),
        val webdavConfigured: Boolean = false,
        val webdavUrl: String? = null,
        val webdavUsername: String? = null,
        val webdavAutoSync: Boolean = false,
        val webdavLastSyncAt: Long? = null,
        val webdavLastResult: String? = null,
        val webdavHeadRev: Int = 0,
        val pausedHeadRev: Int? = null,
        val pausedHeadHash: String? = null,
        val pausedReason: String? = null,
        val webdavFailed: Boolean = false,
        val webdavRoute: WebdavRoute? = null,
    )

    val ui: StateFlow<UiState> = combine(
        combine(
            store.observeSyncState(),
            keyManager.lockState,
            store.observeDevices(),
            store.observeKeys(),
            store.observeWebdavConfig(),
        ) { state, _, devices, keys, webdav ->
            val configured = state?.wrappedVmkPassphrase != null
            val unlocked = configured && keyManager.isUnlocked()
            val self = devices.firstOrNull { it.isSelf == 1 }
            UiState(
                configured = configured,
                unlocked = unlocked,
                lastSyncAt = self?.lastSeenAt,
                maxSeenRev = state?.maxSeenRev ?: 0,
                pendingUpload = state?.pendingUpload == 1,
                subscriptionSyncEnabled = state?.subscriptionSyncEnabled == 1,
                recoveryKeyViewable = state?.wrappedRecoveryKey != null,
                devices = devices,
                keys = keys,
                webdavConfigured = !webdav?.url.isNullOrBlank(),
                webdavUrl = webdav?.url,
                webdavUsername = webdav?.username,
                webdavAutoSync = webdav?.autoSync == 1,
                webdavLastSyncAt = webdav?.lastSyncAt,
                webdavLastResult = webdav?.lastResult,
                webdavHeadRev = state?.webdavHeadRev ?: 0,
                pausedHeadRev = state?.pausedHeadRev,
                pausedHeadHash = state?.pausedHeadHash,
                pausedReason = state?.pausedReason,
                webdavFailed = webdav?.lastResult?.startsWith("failed") == true,
            )
        },
        proxy.proxyState,
        proxy.ksMode,
    ) { base, _, _ ->
        base.copy(webdavRoute = webdavService.previewRoute())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    init {
        viewModelScope.launch { runCatching { keyManager.refreshLockState() } }
    }

    suspend fun refreshLock() {
        runCatching { keyManager.refreshLockState() }
    }

    suspend fun setupSync(passphrase: String): Result<String> = runCatching {
        val outcome = keyManager.setupSync(passphrase)
        keyManager.refreshLockState()
        outcome.recoveryKeyText
    }

    suspend fun unlockWithPassphrase(passphrase: String): Boolean {
        val ok = keyManager.unlockWithPassphrase(passphrase)
        if (ok) keyManager.refreshLockState()
        return ok
    }

    suspend fun newBiometricUnlockCipher(): Cipher? = runCatching {
        keyManager.newBiometricUnlockCipher()
    }.getOrNull()

    suspend fun completeBiometricUnlock(cipher: Cipher): Boolean {
        val ok = keyManager.completeBiometricUnlock(cipher)
        if (ok) keyManager.refreshLockState()
        return ok
    }

    fun lock() = keyManager.lock()

    suspend fun changePassphrase(newPassphrase: String): Result<Unit> = runCatching {
        keyManager.changePassphrase(newPassphrase)
    }

    suspend fun reenterPassphrase(newPassphrase: String): Result<Unit> = runCatching {
        if (keyManager.isUnlocked()) {
            keyManager.changePassphrase(newPassphrase)
        } else if (!keyManager.unlockWithPassphrase(newPassphrase)) {
            throw SshSyncKeyException("wrong_passphrase")
        } else {
            keyManager.refreshLockState()
        }
    }

    suspend fun viewRecoveryKey(): Result<String?> = runCatching {
        keyManager.viewRecoveryKey()
    }

    suspend fun regenerateRecoveryKey(): Result<String> = runCatching {
        keyManager.regenerateRecoveryKey()
    }

    suspend fun prepareExport(): Result<PreparedFileExport> = runCatching {
        service.prepareFileExport()
    }

    suspend fun completeExport(prepared: PreparedFileExport, writeSucceeded: Boolean) {
        service.completeFileExport(prepared, writeSucceeded)
    }

    suspend fun importBytes(
        bytes: ByteArray,
        passphrase: String? = null,
        newPassphrase: String? = null,
        forceOldRev: Boolean = false,
        decisions: Map<ConflictKey, ConflictChoice> = emptyMap(),
    ): SyncImportOutcome = service.importPackage(
        bytes = bytes,
        passphrase = passphrase,
        newPassphrase = newPassphrase,
        forceOldRev = forceOldRev,
        decisions = decisions,
    )

    suspend fun resolveImport(
        token: String,
        decisions: Map<ConflictKey, ConflictChoice>,
    ): SyncImportOutcome {
        val webdav = service.stagedIsWebdav(token)
        val outcome = service.resolveImport(token, decisions)
        if (webdav) runCatching { webdavService.onImportResolved(outcome) }
        return outcome
    }

    suspend fun cancelImport(token: String): SyncImportOutcome = service.cancelImport(token)

    suspend fun setSubscriptionSyncEnabled(enabled: Boolean): WebdavSyncOutcome? =
        runCatching { webdavService.setSubscriptionSyncEnabled(enabled) }.getOrNull()

    suspend fun saveWebdavConfig(
        url: String,
        username: String,
        password: String?,
        autoSync: Boolean? = null,
    ): Result<Unit> = webdavService.saveConfig(url, username, password, autoSync)

    suspend fun setWebdavAutoSync(enabled: Boolean): Result<Unit> =
        webdavService.setAutoSync(enabled)

    suspend fun testWebdavConnection(): WebdavTestOutcome = webdavService.testConnection()

    suspend fun syncWebdavNow(): WebdavSyncOutcome = webdavService.syncNow()

    suspend fun forcePullPaused(): WebdavSyncOutcome = webdavService.forcePullPaused()

    suspend fun forceUploadPaused(): WebdavSyncOutcome = webdavService.forceUploadPaused()

    suspend fun clearAllOldVersions(): Result<Int> = webdavService.clearAllOldVersions()

    suspend fun cleanupOldVersions(): Result<Int> = webdavService.cleanupOldVersions()

    suspend fun setSyncOptIn(uuid: String, enabled: Boolean): Result<Any> =
        runCatching { store.setSyncOptIn(uuid, enabled) }

    suspend fun revokeDevice(
        deviceId: String,
        newPassphrase: String,
        oldPassphrase: String?,
        webdavAck: Boolean,
    ): Result<RevokeOutcome> = webdavService.revokeDevice(
        deviceId = deviceId,
        newPassphrase = newPassphrase,
        oldPassphrase = oldPassphrase,
        webdavAck = webdavAck,
    )
}

private sealed interface SyncDialog {
    data object Setup : SyncDialog
    data object ChangePassphrase : SyncDialog
    data object ReenterPassphrase : SyncDialog
    data object UnlockPassphrase : SyncDialog
    data class ImportPassphrase(
        val bytes: ByteArray,
        val forceOldRev: Boolean,
        val reason: PassphraseReason?,
    ) : SyncDialog
    data class OldRevConfirm(
        val bytes: ByteArray,
        val incomingRev: Int,
        val maxSeenRev: Int,
    ) : SyncDialog
    data class Conflicts(
        val token: String,
        val conflicts: List<SyncConflict>,
        val bytes: ByteArray?,
    ) : SyncDialog
    data class MergeReport(val report: SyncMergeReport) : SyncDialog
    data class ExportReport(val report: SyncExportReport) : SyncDialog
    data class RecoveryKey(
        val text: String,
        val invalidated: Boolean,
        val canRegenerate: Boolean,
    ) : SyncDialog
    data class Revoke(val device: SshDeviceEntity) : SyncDialog
    data object WebdavConfig : SyncDialog
    data object ForcePullConfirm : SyncDialog
    data object ForceUploadConfirm : SyncDialog
    data object ClearOldConfirm : SyncDialog
}

private const val MAX_ENVELOPE_FILE_BYTES = SshEnvelope.HEADER_LEN + SshEnvelope.MAX_PAYLOAD_LEN

private sealed interface FileReadResult {
    data class Ok(val bytes: ByteArray) : FileReadResult
    data object TooLarge : FileReadResult
    data object Failed : FileReadResult
}

private fun readEnvelopeFile(context: Context, uri: Uri): FileReadResult {
    return try {
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                total += n
                if (total > MAX_ENVELOPE_FILE_BYTES) return FileReadResult.TooLarge
                out.write(buffer, 0, n)
            }
            out.toByteArray()
        } ?: return FileReadResult.Failed
        FileReadResult.Ok(bytes)
    } catch (e: Exception) {
        FileReadResult.Failed
    }
}

internal fun formatSyncTime(ms: Long): String = DateFormat.getDateTimeInstance(
    DateFormat.SHORT,
    DateFormat.SHORT,
).format(Date(ms))

@Composable
fun SyncScreen(
    onBack: () -> Unit = {},
    onOpenPairing: () -> Unit = {},
    viewModel: SyncViewModel = hiltViewModel(),
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var dialog by remember { mutableStateOf<SyncDialog?>(null) }
    var dialogError by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var busyStage by remember { mutableStateOf<Int?>(null) }
    var reentryNeeded by remember { mutableStateOf(false) }
    val importLimiter = remember { AuthGateLimiter() }
    val unlockLimiter = remember { AuthGateLimiter() }

    fun toast(text: String) {
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }

    fun toastRes(res: Int, vararg args: Any) {
        toast(context.getString(res, *args))
    }

    fun beginBusy(stageRes: Int) {
        busyStage = stageRes
        busy = true
    }

    fun endBusy() {
        busy = false
        busyStage = null
    }

    suspend fun gate(promptRes: Int, cipher: Cipher? = null): AuthGateResult {
        val activity = context.findFragmentActivity() ?: return AuthGateResult.UNAVAILABLE
        return authenticateWithBiometric(
            activity = activity,
            title = context.getString(R.string.ssh_key_gate_title),
            subtitle = context.getString(promptRes),
            cipher = cipher,
        )
    }

    fun showGateResult(result: AuthGateResult) {
        val res = when (result) {
            AuthGateResult.SUCCESS -> return
            AuthGateResult.UNAVAILABLE -> R.string.ssh_key_gate_unavailable
            AuthGateResult.LOCKED -> R.string.ssh_key_gate_locked
            AuthGateResult.CANCELLED -> R.string.ssh_key_gate_cancelled
            AuthGateResult.ERROR -> R.string.ssh_key_gate_failed
        }
        toastRes(res)
    }

    fun clearBytes(d: SyncDialog?) {
        when (d) {
            is SyncDialog.ImportPassphrase -> d.bytes.fill(0)
            is SyncDialog.OldRevConfirm -> d.bytes.fill(0)
            is SyncDialog.Conflicts -> d.bytes?.fill(0)
            else -> Unit
        }
    }

    fun setDialog(next: SyncDialog?) {
        dialogError = null
        dialog = next
    }

    fun rejectedMessage(code: String, message: String): String {
        val base = when (code) {
            SyncRejectCode.UPGRADE_REQUIRED.wire -> context.getString(R.string.ssh_sync_import_rejected, "upgrade_required")
            SyncRejectCode.WRONG_PASSPHRASE.wire -> context.getString(R.string.ssh_sync_wrong_passphrase)
            SyncRejectCode.LOCKED.wire -> context.getString(R.string.ssh_sync_status_locked_title)
            SyncRejectCode.NOT_CONFIGURED.wire -> context.getString(R.string.ssh_sync_status_unconfigured_title)
            SyncRejectCode.OLD_REV.wire -> context.getString(R.string.ssh_sync_import_old_title)
            else -> context.getString(R.string.ssh_sync_import_rejected, if (message.isNotBlank()) message else code)
        }
        return base
    }

    fun webdavFailureText(code: WebdavErrorCode, blockReason: WebdavBlockReason? = null): String {
        if (code == WebdavErrorCode.BLOCKED && blockReason != null) {
            return context.getString(
                if (blockReason == WebdavBlockReason.KS_BLOCKED_NO_PROXY) {
                    R.string.ssh_webdav_route_blocked_ks
                } else {
                    R.string.ssh_webdav_route_blocked_endpoint
                },
            )
        }
        return context.getString(webdavFailureRes(code.wire))
    }

    fun handleWebdavOutcome(outcome: WebdavSyncOutcome, recovery: Boolean = false) {
        when (outcome) {
            is WebdavSyncOutcome.Synced -> {
                val msg = when {
                    outcome.conflictMerged -> context.getString(R.string.ssh_webdav_sync_done_conflict)
                    outcome.uploadedRev != null -> context.getString(
                        R.string.ssh_webdav_sync_done_rev,
                        outcome.uploadedRev,
                    )
                    recovery -> context.getString(R.string.ssh_webdav_force_done)
                    else -> context.getString(R.string.ssh_webdav_sync_done)
                }
                toast(msg)
            }
            is WebdavSyncOutcome.Paused -> toastRes(R.string.ssh_webdav_sync_paused_toast)
            is WebdavSyncOutcome.NeedsDecision ->
                setDialog(SyncDialog.Conflicts(outcome.token, outcome.conflicts, null))
            is WebdavSyncOutcome.NeedsPassphrase -> toastRes(R.string.ssh_webdav_sync_need_passphrase)
            is WebdavSyncOutcome.Cancelled -> toastRes(R.string.ssh_webdav_sync_paused_toast)
            is WebdavSyncOutcome.Failed -> {
                val label = if (outcome.detail == "head_changed") {
                    context.getString(R.string.ssh_webdav_force_conflict_changed)
                } else {
                    context.getString(
                        R.string.ssh_webdav_test_failed,
                        webdavFailureText(outcome.code, outcome.blockReason),
                    )
                }
                toast(label)
            }
            WebdavSyncOutcome.NotConfigured -> toastRes(R.string.ssh_webdav_not_configured)
            WebdavSyncOutcome.NeedsSetup -> toastRes(R.string.ssh_webdav_need_setup)
            WebdavSyncOutcome.Locked -> toastRes(R.string.ssh_webdav_need_unlock)
        }
    }

    suspend fun handleImportOutcome(
        outcome: SyncImportOutcome,
        bytes: ByteArray?,
        forceOldRev: Boolean,
        fromPassphrase: Boolean,
    ) {
        when (outcome) {
            is SyncImportOutcome.Completed -> {
                importLimiter.onSuccess()
                bytes?.fill(0)
                setDialog(SyncDialog.MergeReport(outcome.report))
                toastRes(R.string.ssh_sync_import_done)
            }
            is SyncImportOutcome.NeedsPassphrase -> {
                reentryNeeded = outcome.reason == PassphraseReason.PASS_SLOT_CHANGED ||
                    outcome.reason == PassphraseReason.VMK_CHANGED
                if (bytes != null) {
                    setDialog(SyncDialog.ImportPassphrase(bytes, forceOldRev, outcome.reason))
                } else {
                    toastRes(R.string.ssh_sync_import_failed)
                }
            }
            is SyncImportOutcome.NeedsOldRevConfirm -> {
                if (bytes != null) {
                    setDialog(
                        SyncDialog.OldRevConfirm(
                            bytes,
                            outcome.incomingRev,
                            outcome.maxSeenRev,
                        ),
                    )
                }
            }
            is SyncImportOutcome.NeedsDecision -> {
                if (fromPassphrase && dialog is SyncDialog.ImportPassphrase) {
                    (dialog as SyncDialog.ImportPassphrase).bytes.fill(0)
                }
                setDialog(SyncDialog.Conflicts(outcome.token, outcome.conflicts, null))
            }
            is SyncImportOutcome.Cancelled -> {
                bytes?.fill(0)
                setDialog(null)
            }
            is SyncImportOutcome.Rejected -> {
                if (outcome.code == SyncRejectCode.WRONG_PASSPHRASE.wire) {
                    importLimiter.onFailure()
                    if (fromPassphrase && dialog is SyncDialog.ImportPassphrase) {
                        dialogError = if (!importLimiter.canAttempt()) {
                            context.getString(R.string.ssh_sync_attempts_locked)
                        } else {
                            context.getString(R.string.ssh_sync_wrong_passphrase)
                        }
                    } else {
                        bytes?.fill(0)
                        setDialog(null)
                        toastRes(R.string.ssh_sync_wrong_passphrase)
                    }
                } else if (fromPassphrase && dialog is SyncDialog.ImportPassphrase) {
                    dialogError = rejectedMessage(outcome.code, outcome.message)
                } else {
                    bytes?.fill(0)
                    setDialog(null)
                    toast(rejectedMessage(outcome.code, outcome.message))
                }
            }
        }
    }

    val createDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri: Uri? ->
        if (uri == null) {
            toastRes(R.string.ssh_sync_export_choose_cancel)
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            beginBusy(R.string.ssh_sync_stage_exporting)
            val result = viewModel.prepareExport()
            val prepared = result.getOrNull()
            if (prepared == null) {
                endBusy()
                val e = result.exceptionOrNull()
                if (e is SshSyncRejectedException && e.code == SyncRejectCode.LOCKED) {
                    toastRes(R.string.ssh_sync_export_locked)
                } else {
                    toastRes(R.string.ssh_sync_export_failed)
                }
                return@launch
            }
            val written = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                        out.write(prepared.bytes)
                        out.flush()
                        true
                    } ?: false
                }.getOrDefault(false)
            }
            viewModel.completeExport(prepared, written)
            prepared.bytes.fill(0)
            endBusy()
            if (written) {
                toastRes(R.string.ssh_sync_export_done, prepared.rev)
                setDialog(SyncDialog.ExportReport(prepared.report))
            } else {
                toastRes(R.string.ssh_sync_export_failed)
            }
        }
    }

    val openDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        when (val read = readEnvelopeFile(context, uri)) {
            is FileReadResult.Ok -> {
                scope.launch {
                    beginBusy(R.string.ssh_sync_stage_importing)
                    val outcome = runCatching { viewModel.importBytes(read.bytes) }
                        .getOrElse {
                            read.bytes.fill(0)
                            toastRes(R.string.ssh_sync_import_failed)
                            endBusy()
                            return@launch
                        }
                    endBusy()
                    handleImportOutcome(outcome, read.bytes, forceOldRev = false, fromPassphrase = false)
                }
            }
            FileReadResult.TooLarge -> toastRes(R.string.ssh_sync_file_too_large)
            FileReadResult.Failed -> toastRes(R.string.ssh_sync_file_read_failed)
        }
    }

    fun onExportClick() {
        scope.launch {
            val g = gate(R.string.ssh_sync_export_gate)
            if (g != AuthGateResult.SUCCESS) {
                showGateResult(g)
                return@launch
            }
            if (!ui.unlocked) {
                toastRes(R.string.ssh_sync_export_locked)
                return@launch
            }
            try {
                createDocument.launch("starveil-sync-rev${ui.maxSeenRev + 1}.svs")
            } catch (e: ActivityNotFoundException) {
                toastRes(R.string.ssh_file_picker_unavailable)
            }
        }
    }

    fun onImportClick() {
        scope.launch {
            val g = gate(R.string.ssh_sync_import_gate)
            if (g != AuthGateResult.SUCCESS) {
                showGateResult(g)
                return@launch
            }
            try {
                openDocument.launch(arrayOf("*/*"))
            } catch (e: ActivityNotFoundException) {
                toastRes(R.string.ssh_file_picker_unavailable)
            }
        }
    }

    fun onUnlockClick() {
        scope.launch {
            val cipher = viewModel.newBiometricUnlockCipher()
            if (cipher == null) {
                setDialog(SyncDialog.UnlockPassphrase)
                return@launch
            }
            val g = gate(R.string.ssh_sync_unlock_gate, cipher)
            when (g) {
                AuthGateResult.SUCCESS -> {
                    val ok = viewModel.completeBiometricUnlock(cipher)
                    if (ok) toastRes(R.string.ssh_sync_unlocked)
                    else {
                        toastRes(R.string.ssh_key_gate_failed)
                        setDialog(SyncDialog.UnlockPassphrase)
                    }
                }
                AuthGateResult.UNAVAILABLE -> setDialog(SyncDialog.UnlockPassphrase)
                else -> showGateResult(g)
            }
        }
    }

    fun onViewRecovery() {
        scope.launch {
            val g = gate(R.string.ssh_sync_view_recovery_gate)
            if (g != AuthGateResult.SUCCESS) {
                showGateResult(g)
                return@launch
            }
            val res = viewModel.viewRecoveryKey()
            val text = res.getOrNull()
            if (text != null) {
                setDialog(SyncDialog.RecoveryKey(text, invalidated = false, canRegenerate = true))
            } else if (res.isSuccess) {
                setDialog(SyncDialog.RecoveryKey("", invalidated = true, canRegenerate = true))
            } else {
                toastRes(R.string.ssh_key_gate_failed)
            }
        }
    }

    fun onReenterClick() {
        scope.launch {
            val g = gate(R.string.ssh_sync_reenter_gate)
            if (g != AuthGateResult.SUCCESS) {
                showGateResult(g)
                return@launch
            }
            setDialog(SyncDialog.ReenterPassphrase)
        }
    }

    fun onChangePassphraseClick() {
        scope.launch {
            val g = gate(R.string.ssh_sync_change_gate)
            if (g != AuthGateResult.SUCCESS) {
                showGateResult(g)
                return@launch
            }
            setDialog(SyncDialog.ChangePassphrase)
        }
    }

    fun onRevokeClick(device: SshDeviceEntity) {
        scope.launch {
            val g = gate(R.string.ssh_sync_revoke_gate)
            if (g != AuthGateResult.SUCCESS) {
                showGateResult(g)
                return@launch
            }
            setDialog(SyncDialog.Revoke(device))
        }
    }

    fun onTestWebdav() {
        scope.launch {
            beginBusy(R.string.ssh_sync_stage_testing)
            val outcome = runCatching { viewModel.testWebdavConnection() }.getOrNull()
            endBusy()
            when (outcome) {
                is WebdavTestOutcome.Success -> toastRes(R.string.ssh_webdav_test_ok)
                is WebdavTestOutcome.Failure -> toast(
                    context.getString(
                        R.string.ssh_webdav_test_failed,
                        webdavFailureText(outcome.code, outcome.blockReason),
                    ),
                )
                null -> toastRes(R.string.ssh_webdav_fail_unknown)
            }
        }
    }

    fun onSyncWebdavNow() {
        scope.launch {
            beginBusy(R.string.ssh_sync_stage_syncing)
            val outcome = runCatching { viewModel.syncWebdavNow() }.getOrNull()
            endBusy()
            if (outcome == null) {
                toastRes(R.string.ssh_webdav_fail_unknown)
            } else {
                handleWebdavOutcome(outcome)
            }
        }
    }

    fun onForcePullClick() {
        scope.launch {
            val g = gate(R.string.ssh_webdav_force_pull_gate)
            if (g != AuthGateResult.SUCCESS) {
                showGateResult(g)
                return@launch
            }
            setDialog(null)
            beginBusy(R.string.ssh_sync_stage_force_pull)
            val outcome = runCatching { viewModel.forcePullPaused() }.getOrNull()
            endBusy()
            if (outcome == null) {
                toastRes(R.string.ssh_webdav_fail_unknown)
            } else {
                handleWebdavOutcome(outcome, recovery = true)
            }
        }
    }

    fun onForceUploadClick() {
        scope.launch {
            val g = gate(R.string.ssh_webdav_force_upload_gate)
            if (g != AuthGateResult.SUCCESS) {
                showGateResult(g)
                return@launch
            }
            setDialog(null)
            beginBusy(R.string.ssh_sync_stage_force_upload)
            val outcome = runCatching { viewModel.forceUploadPaused() }.getOrNull()
            endBusy()
            if (outcome == null) {
                toastRes(R.string.ssh_webdav_fail_unknown)
            } else {
                handleWebdavOutcome(outcome, recovery = true)
            }
        }
    }

    fun onClearOldVersions() {
        scope.launch {
            setDialog(null)
            beginBusy(R.string.ssh_sync_stage_clear_old)
            val res = viewModel.clearAllOldVersions()
            endBusy()
            val count = res.getOrNull()
            if (count != null) {
                toastRes(R.string.ssh_webdav_clear_old_done, count)
            } else {
                toastRes(R.string.ssh_webdav_clear_old_failed)
            }
        }
    }

    SyncScreenContent(
        ui = ui,
        busy = busy,
        busyStage = busyStage,
        reentryNeeded = reentryNeeded,
        onBusyTap = { toastRes(R.string.ssh_sync_busy_syncing) },
        onSetup = { setDialog(SyncDialog.Setup) },
        onUnlock = { onUnlockClick() },
        onLock = {
            viewModel.lock()
            toastRes(R.string.ssh_sync_locked_toast)
        },
        onExport = { onExportClick() },
        onImport = { onImportClick() },
        onViewRecovery = { onViewRecovery() },
        onChangePassphrase = { onChangePassphraseClick() },
        onReenter = { onReenterClick() },
        onSubscriptionToggle = { enabled ->
            scope.launch {
                val g = gate(R.string.ssh_sync_subscription_gate)
                if (g != AuthGateResult.SUCCESS) {
                    showGateResult(g)
                    return@launch
                }
                val outcome = viewModel.setSubscriptionSyncEnabled(enabled)
                if (outcome != null) handleWebdavOutcome(outcome)
            }
        },
        onKeySyncToggle = { key, enabled ->
            scope.launch {
                val g = gate(R.string.ssh_key_sync_gate)
                if (g != AuthGateResult.SUCCESS) {
                    showGateResult(g)
                    return@launch
                }
                viewModel.setSyncOptIn(key.uuid, enabled)
            }
        },
        onRevokeDevice = { device -> onRevokeClick(device) },
        onEditWebdav = {
            dialogError = null
            setDialog(SyncDialog.WebdavConfig)
        },
        onTestWebdav = { onTestWebdav() },
        onSyncWebdavNow = { onSyncWebdavNow() },
        onWebdavAutoToggle = { enabled ->
            scope.launch {
                val res = viewModel.setWebdavAutoSync(enabled)
                if (res.isFailure) toastRes(R.string.ssh_webdav_not_configured)
            }
        },
        onForcePull = { setDialog(SyncDialog.ForcePullConfirm) },
        onForceUpload = { setDialog(SyncDialog.ForceUploadConfirm) },
        onClearOldVersions = { setDialog(SyncDialog.ClearOldConfirm) },
        onOpenPairing = onOpenPairing,
    )

    when (val d = dialog) {
        null -> Unit
        SyncDialog.Setup -> SyncPassphraseDialog(
            title = stringResource(R.string.ssh_sync_setup_title),
            body = stringResource(R.string.ssh_sync_setup_body),
            confirmLabel = stringResource(R.string.ssh_sync_setup_confirm),
            onDismiss = { setDialog(null) },
            onConfirm = { pass ->
                scope.launch {
                    beginBusy(R.string.ssh_sync_stage_setup)
                    val res = viewModel.setupSync(pass)
                    endBusy()
                    val text = res.getOrNull()
                    if (text != null) {
                        setDialog(SyncDialog.RecoveryKey(text, invalidated = false, canRegenerate = true))
                    } else {
                        dialogError = context.getString(R.string.ssh_sync_import_failed)
                    }
                }
            },
        )
        SyncDialog.ChangePassphrase -> SyncPassphraseDialog(
            title = stringResource(R.string.ssh_sync_change_title),
            body = stringResource(R.string.ssh_sync_change_body),
            confirmLabel = stringResource(R.string.ssh_sync_change_confirm),
            onDismiss = { setDialog(null) },
            onConfirm = { pass ->
                scope.launch {
                    beginBusy(R.string.ssh_sync_stage_passphrase)
                    val res = viewModel.changePassphrase(pass)
                    endBusy()
                    if (res.isSuccess) {
                        toastRes(R.string.ssh_sync_passphrase_changed)
                        setDialog(null)
                    } else {
                        dialogError = context.getString(R.string.ssh_key_gate_failed)
                    }
                }
            },
        )
        SyncDialog.ReenterPassphrase -> SyncPassphraseDialog(
            title = stringResource(R.string.ssh_sync_reenter_title),
            body = stringResource(R.string.ssh_sync_reenter_body),
            confirmLabel = stringResource(R.string.ssh_sync_reenter_confirm),
            onDismiss = { setDialog(null) },
            onConfirm = { pass ->
                scope.launch {
                    beginBusy(R.string.ssh_sync_stage_passphrase)
                    val res = viewModel.reenterPassphrase(pass)
                    endBusy()
                    if (res.isSuccess) {
                        reentryNeeded = false
                        toastRes(R.string.ssh_sync_reenter_done)
                        setDialog(null)
                    } else {
                        val code = (res.exceptionOrNull() as? SshSyncKeyException)?.code
                        dialogError = if (code == "wrong_passphrase") {
                            context.getString(R.string.ssh_sync_wrong_passphrase)
                        } else {
                            context.getString(R.string.ssh_sync_import_failed)
                        }
                    }
                }
            },
        )
        SyncDialog.UnlockPassphrase -> SyncUnlockDialog(
            error = dialogError,
            limiter = unlockLimiter,
            onDismiss = { setDialog(null) },
            onConfirm = { pass ->
                scope.launch {
                    if (!unlockLimiter.canAttempt()) {
                        dialogError = context.getString(R.string.ssh_sync_attempts_locked)
                        return@launch
                    }
                    val ok = viewModel.unlockWithPassphrase(pass)
                    if (ok) {
                        unlockLimiter.onSuccess()
                        toastRes(R.string.ssh_sync_unlocked)
                        setDialog(null)
                    } else {
                        unlockLimiter.onFailure()
                        dialogError = if (!unlockLimiter.canAttempt()) {
                            context.getString(R.string.ssh_sync_attempts_locked)
                        } else {
                            context.getString(R.string.ssh_sync_wrong_passphrase)
                        }
                    }
                }
            },
        )
        is SyncDialog.ImportPassphrase -> SyncImportPassphraseDialog(
            reason = d.reason,
            error = dialogError,
            onDismiss = {
                d.bytes.fill(0)
                setDialog(null)
            },
            onConfirm = { pass ->
                scope.launch {
                    if (!importLimiter.canAttempt()) {
                        dialogError = context.getString(R.string.ssh_sync_attempts_locked)
                        return@launch
                    }
                    beginBusy(R.string.ssh_sync_stage_importing)
                    val outcome = viewModel.importBytes(
                        bytes = d.bytes,
                        passphrase = pass,
                        newPassphrase = pass,
                        forceOldRev = d.forceOldRev,
                    )
                    endBusy()
                    handleImportOutcome(outcome, d.bytes, d.forceOldRev, fromPassphrase = true)
                }
            },
        )
        is SyncDialog.OldRevConfirm -> SshConfirmDialog(
            title = stringResource(R.string.ssh_sync_import_old_title),
            text = stringResource(R.string.ssh_sync_import_old_body, d.incomingRev, d.maxSeenRev),
            confirmLabel = stringResource(R.string.ssh_sync_import_old_confirm),
            onDismiss = {
                d.bytes.fill(0)
                setDialog(null)
            },
            onConfirm = {
                scope.launch {
                    val g = gate(R.string.ssh_sync_import_old_gate)
                    if (g != AuthGateResult.SUCCESS) {
                        showGateResult(g)
                        return@launch
                    }
                    beginBusy(R.string.ssh_sync_stage_importing)
                    val outcome = viewModel.importBytes(d.bytes, forceOldRev = true)
                    endBusy()
                    handleImportOutcome(outcome, d.bytes, forceOldRev = true, fromPassphrase = false)
                }
            },
        )
        is SyncDialog.Conflicts -> SyncConflictDialog(
            conflicts = d.conflicts,
            error = dialogError,
            onApply = { decisions ->
                scope.launch {
                    beginBusy(R.string.ssh_sync_stage_importing)
                    val outcome = viewModel.resolveImport(d.token, decisions)
                    endBusy()
                    if (outcome is SyncImportOutcome.Completed) {
                        d.bytes?.fill(0)
                        setDialog(SyncDialog.MergeReport(outcome.report))
                    } else if (outcome is SyncImportOutcome.Cancelled) {
                        d.bytes?.fill(0)
                        setDialog(null)
                    } else if (outcome is SyncImportOutcome.Rejected) {
                        dialogError = rejectedMessage(outcome.code, outcome.message)
                    } else if (outcome is SyncImportOutcome.NeedsDecision) {
                        setDialog(SyncDialog.Conflicts(outcome.token, outcome.conflicts, d.bytes))
                        dialogError = context.getString(R.string.ssh_sync_conflict_missing_choice)
                    }
                }
            },
            onCancel = {
                scope.launch {
                    viewModel.cancelImport(d.token)
                    d.bytes?.fill(0)
                    setDialog(null)
                }
            },
        )
        is SyncDialog.MergeReport -> MergeReportDialog(
            report = d.report,
            onClose = { setDialog(null) },
        )
        is SyncDialog.ExportReport -> ExportReportDialog(
            report = d.report,
            onClose = { setDialog(null) },
        )
        is SyncDialog.RecoveryKey -> RecoveryKeyDialog(
            text = d.text,
            invalidated = d.invalidated,
            canRegenerate = d.canRegenerate,
            onDismiss = { setDialog(null) },
            onRegenerate = {
                scope.launch {
                    beginBusy(R.string.ssh_sync_stage_recovery)
                    val res = viewModel.regenerateRecoveryKey()
                    endBusy()
                    val text = res.getOrNull()
                    if (text != null) {
                        toastRes(R.string.ssh_sync_recovery_regenerate_done)
                        setDialog(SyncDialog.RecoveryKey(text, invalidated = false, canRegenerate = true))
                    } else {
                        toastRes(R.string.ssh_key_gate_failed)
                    }
                }
            },
        )
        SyncDialog.WebdavConfig -> WebdavConfigDialog(
            initialUrl = ui.webdavUrl,
            initialUsername = ui.webdavUsername,
            error = dialogError,
            onDismiss = { setDialog(null) },
            onSave = { url, user, pass ->
                scope.launch {
                    val res = viewModel.saveWebdavConfig(url, user, pass)
                    if (res.isSuccess) {
                        toastRes(R.string.ssh_webdav_config_saved)
                        setDialog(null)
                    } else {
                        val e = res.exceptionOrNull()
                        dialogError = if (e is WebdavException) {
                            webdavFailureText(e.code)
                        } else {
                            context.getString(R.string.ssh_webdav_config_invalid)
                        }
                    }
                }
            },
        )
        SyncDialog.ForcePullConfirm -> SshConfirmDialog(
            title = stringResource(R.string.ssh_webdav_force_pull),
            text = stringResource(R.string.ssh_webdav_force_warning),
            confirmLabel = stringResource(R.string.ssh_webdav_force_pull),
            onDismiss = { setDialog(null) },
            onConfirm = { onForcePullClick() },
        )
        SyncDialog.ForceUploadConfirm -> SshConfirmDialog(
            title = stringResource(R.string.ssh_webdav_force_upload),
            text = stringResource(R.string.ssh_webdav_force_warning) + "\n" +
                stringResource(R.string.ssh_webdav_force_upload_sub),
            confirmLabel = stringResource(R.string.ssh_webdav_force_upload),
            onDismiss = { setDialog(null) },
            onConfirm = { onForceUploadClick() },
        )
        SyncDialog.ClearOldConfirm -> SshConfirmDialog(
            title = stringResource(R.string.ssh_webdav_clear_old_confirm_title),
            text = stringResource(R.string.ssh_webdav_clear_old_confirm_body),
            confirmLabel = stringResource(R.string.ssh_webdav_clear_old),
            destructive = true,
            onDismiss = { setDialog(null) },
            onConfirm = { onClearOldVersions() },
        )
        is SyncDialog.Revoke -> RevokeDeviceDialog(
            device = d.device,
            webdavConfigured = ui.webdavConfigured,
            unlocked = ui.unlocked,
            error = dialogError,
            onDismiss = { setDialog(null) },
            onConfirm = { newPass, oldPass, ack ->
                scope.launch {
                    beginBusy(R.string.ssh_sync_stage_revoking)
                    val res = viewModel.revokeDevice(
                        deviceId = d.device.deviceId,
                        newPassphrase = newPass,
                        oldPassphrase = oldPass,
                        webdavAck = ack,
                    )
                    endBusy()
                    val outcome = res.getOrNull()
                    if (outcome?.rotated == true && outcome.newRecoveryKeyText != null) {
                        toastRes(R.string.ssh_sync_revoke_done)
                        setDialog(
                            SyncDialog.RecoveryKey(
                                outcome.newRecoveryKeyText,
                                invalidated = false,
                                canRegenerate = true,
                            ),
                        )
                    } else {
                        val reason = outcome?.incompleteReason ?: "failed"
                        dialogError = when (reason) {
                            "webdav_password_not_confirmed" ->
                                context.getString(R.string.ssh_sync_revoke_webdav_required)
                            "passphrase_too_short" ->
                                context.getString(R.string.ssh_sync_passphrase_too_short)
                            else -> context.getString(R.string.ssh_sync_revoke_incomplete, reason)
                        }
                    }
                }
            },
        )
    }
}

@Composable
internal fun SyncScreenContent(
    ui: SyncViewModel.UiState,
    busy: Boolean = false,
    busyStage: Int? = null,
    reentryNeeded: Boolean = false,
    onBusyTap: () -> Unit = {},
    onSetup: () -> Unit = {},
    onUnlock: () -> Unit = {},
    onLock: () -> Unit = {},
    onExport: () -> Unit = {},
    onImport: () -> Unit = {},
    onViewRecovery: () -> Unit = {},
    onChangePassphrase: () -> Unit = {},
    onReenter: () -> Unit = {},
    onSubscriptionToggle: (Boolean) -> Unit = {},
    onKeySyncToggle: (SshKeyEntity, Boolean) -> Unit = { _, _ -> },
    onRevokeDevice: (SshDeviceEntity) -> Unit = {},
    onEditWebdav: () -> Unit = {},
    onTestWebdav: () -> Unit = {},
    onSyncWebdavNow: () -> Unit = {},
    onWebdavAutoToggle: (Boolean) -> Unit = {},
    onForcePull: () -> Unit = {},
    onForceUpload: () -> Unit = {},
    onClearOldVersions: () -> Unit = {},
    onOpenPairing: () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = StarveilSpacing.pageMargin)
            .testTag("ssh-sync-screen"),
    ) {
        Spacer(modifier = Modifier.height(StarveilSpacing.secondaryTitleToContent))

        // ---- Status -------------------------------------------------------
        StarveilCard(
            shape = StarveilShapes.sshCard,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ssh-sync-status-card"),
        ) {
            Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
                when {
                    !ui.configured -> {
                        Text(
                            text = stringResource(R.string.ssh_sync_status_unconfigured_title),
                            style = StarveilType.rowTitle,
                            color = StarveilColors.ink,
                        )
                        Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                        Text(
                            text = stringResource(R.string.ssh_sync_status_unconfigured_body),
                            style = StarveilType.rowSub,
                            color = StarveilColors.ink2,
                        )
                        Spacer(modifier = Modifier.height(StarveilSpacing.md))
                        StarveilButton(
                            text = stringResource(R.string.ssh_sync_setup_button),
                            onClick = onSetup,
                            confirm = true,
                            wide = true,
                            shape = StarveilShapes.sshButton,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = StarveilSpacing.buttonHeight)
                                .testTag("ssh-sync-setup"),
                        )
                    }
                    !ui.unlocked -> {
                        Text(
                            text = stringResource(R.string.ssh_sync_status_locked_title),
                            style = StarveilType.rowTitle,
                            color = StarveilColors.ink,
                            modifier = Modifier.testTag("ssh-sync-locked-title"),
                        )
                        Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                        Text(
                            text = stringResource(R.string.ssh_sync_status_locked_body),
                            style = StarveilType.rowSub,
                            color = StarveilColors.ink2,
                        )
                        Spacer(modifier = Modifier.height(StarveilSpacing.md))
                        StarveilButton(
                            text = stringResource(R.string.ssh_sync_unlock_button),
                            onClick = onUnlock,
                            confirm = true,
                            wide = true,
                            shape = StarveilShapes.sshButton,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = StarveilSpacing.buttonHeight)
                                .testTag("ssh-sync-unlock"),
                        )
                    }
                    else -> {
                        Text(
                            text = when {
                                ui.pausedHeadRev != null -> stringResource(R.string.ssh_sync_status_paused)
                                ui.webdavFailed -> stringResource(R.string.ssh_sync_status_failed)
                                ui.maxSeenRev > 0 -> stringResource(
                                    R.string.ssh_sync_status_last,
                                    formatSyncTime(ui.lastSyncAt ?: 0L),
                                    ui.maxSeenRev,
                                )
                                else -> stringResource(R.string.ssh_sync_status_ready)
                            },
                            style = StarveilType.rowTitle,
                            color = StarveilColors.ink,
                            modifier = Modifier.testTag("ssh-sync-status-text"),
                        )
                        if (ui.pendingUpload) {
                            Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                            Text(
                                text = stringResource(R.string.ssh_sync_status_pending),
                                style = StarveilType.rowSub,
                                color = StarveilColors.ink2,
                                modifier = Modifier.testTag("ssh-sync-pending"),
                            )
                        }
                        if (reentryNeeded) {
                            Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                            Text(
                                text = stringResource(R.string.ssh_sync_status_reentry),
                                style = StarveilType.rowSub,
                                color = sshErrorColor(),
                                modifier = Modifier.testTag("ssh-sync-reentry-banner"),
                            )
                        }
                        Spacer(modifier = Modifier.height(StarveilSpacing.md))
                        StarveilButton(
                            text = stringResource(R.string.ssh_sync_lock_button),
                            onClick = onLock,
                            secondary = true,
                            wide = true,
                            shape = StarveilShapes.sshButton,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = StarveilSpacing.buttonHeight)
                                .testTag("ssh-sync-lock"),
                        )
                    }
                }
            }
        }

        if (busy) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = StarveilSpacing.sm)
                    .testTag("ssh-sync-progress"),
            ) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(StarveilSpacing.xs)
                        .clip(StarveilShapes.chip),
                    color = StarveilColors.accent,
                    trackColor = StarveilColors.line,
                )
                if (busyStage != null) {
                    Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                    Text(
                        text = stringResource(busyStage),
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink2,
                        modifier = Modifier.testTag("ssh-sync-progress-stage"),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(StarveilSpacing.groupGap))
        WebdavSection(
            ui = ui,
            busy = busy,
            onBusyTap = onBusyTap,
            onEditConfig = onEditWebdav,
            onTest = onTestWebdav,
            onSyncNow = onSyncWebdavNow,
            onAutoSyncToggle = onWebdavAutoToggle,
            onForcePull = onForcePull,
            onForceUpload = onForceUpload,
            onClearOld = onClearOldVersions,
        )
        StarveilGroupHeading(name = stringResource(R.string.ssh_sync_section_backup), countText = "", a11y = stringResource(R.string.ssh_sync_section_backup))
        Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
        StarveilCard(
            shape = StarveilShapes.sshCard,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ssh-sync-backup-group"),
        ) {
            SshValueRow(
                title = stringResource(R.string.ssh_sync_export_title),
                subtitle = stringResource(R.string.ssh_sync_export_sub),
                value = null,
                onClick = if (busy) onBusyTap else if (ui.configured) onExport else null,
                modifier = Modifier.testTag("ssh-sync-export"),
            )
            SshCardDivider()
            SshValueRow(
                title = stringResource(R.string.ssh_sync_import_title),
                subtitle = stringResource(R.string.ssh_sync_import_sub),
                value = null,
                onClick = if (busy) onBusyTap else onImport,
                modifier = Modifier.testTag("ssh-sync-import"),
            )
            SshCardDivider()
            SshValueRow(
                title = stringResource(R.string.ssh_sync_view_recovery),
                subtitle = stringResource(R.string.ssh_sync_view_recovery_sub),
                value = null,
                onClick = if (busy) onBusyTap else if (ui.configured) onViewRecovery else null,
                modifier = Modifier.testTag("ssh-sync-view-recovery"),
            )
            if (ui.configured) {
                SshCardDivider()
                SshValueRow(
                    title = stringResource(R.string.ssh_sync_change_passphrase),
                    subtitle = stringResource(R.string.ssh_sync_change_passphrase_sub),
                    value = null,
                    onClick = if (busy) onBusyTap else onChangePassphrase,
                    modifier = Modifier.testTag("ssh-sync-change-passphrase"),
                )
                SshCardDivider()
                SshValueRow(
                    title = stringResource(R.string.ssh_sync_reenter_button),
                    value = null,
                    onClick = if (busy) onBusyTap else onReenter,
                    modifier = Modifier.testTag("ssh-sync-reenter"),
                )
            }
        }

        Spacer(modifier = Modifier.height(StarveilSpacing.groupGap))
        StarveilGroupHeading(name = stringResource(R.string.ssh_sync_section_default), countText = "", a11y = stringResource(R.string.ssh_sync_section_default))
        Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
        StarveilCard(
            shape = StarveilShapes.sshCard,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ssh-sync-default-group"),
        ) {
            SshValueRow(
                title = stringResource(R.string.ssh_sync_default_title),
                subtitle = stringResource(R.string.ssh_sync_default_sub),
                value = null,
                onClick = null,
            )
        }

        Spacer(modifier = Modifier.height(StarveilSpacing.groupGap))
        StarveilGroupHeading(name = stringResource(R.string.ssh_sync_section_optin), countText = "", a11y = stringResource(R.string.ssh_sync_section_optin))
        Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
        StarveilCard(
            shape = StarveilShapes.sshCard,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ssh-sync-optin-group"),
        ) {
            SshSwitchRow(
                title = stringResource(R.string.ssh_sync_subscription_title),
                subtitle = stringResource(
                    if (ui.subscriptionSyncEnabled) R.string.ssh_sync_subscription_sub_on
                    else R.string.ssh_sync_subscription_sub_off,
                ),
                checked = ui.subscriptionSyncEnabled,
                onCheckedChange = onSubscriptionToggle,
                testTag = "ssh-sync-subscription-switch",
            )
            val importedKeys = ui.keys.filter { it.source == "imported" }
            importedKeys.forEach { key ->
                SshCardDivider()
                val on = key.syncOptInEffective == 1
                val pending = key.syncOptIn == 1 && key.syncOptInEffective == 0
                SshSwitchRow(
                    title = key.name,
                    subtitle = stringResource(
                        when {
                            on -> R.string.ssh_sync_key_sub_on
                            pending -> R.string.ssh_key_sync_switch_pending_sub
                            else -> R.string.ssh_sync_key_sub_off
                        },
                    ),
                    checked = on,
                    onCheckedChange = { next -> onKeySyncToggle(key, next) },
                    testTag = "ssh-sync-key-switch-${key.uuid}",
                )
            }
            if (ui.keys.any { it.source != "imported" }) {
                SshCardDivider()
                Text(
                    text = stringResource(R.string.ssh_sync_key_generated_note),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                    modifier = Modifier.padding(
                        horizontal = StarveilSpacing.cardInset,
                        vertical = StarveilSpacing.md,
                    ),
                )
            }
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        Text(
            text = stringResource(R.string.ssh_sync_footnote),
            style = StarveilType.rowSub,
            color = StarveilColors.ink2,
            modifier = Modifier
                .padding(horizontal = StarveilSpacing.xs)
                .testTag("ssh-sync-footnote"),
        )

        Spacer(modifier = Modifier.height(StarveilSpacing.groupGap))
        StarveilGroupHeading(name = stringResource(R.string.ssh_sync_section_devices), countText = "", a11y = stringResource(R.string.ssh_sync_section_devices))
        Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
        StarveilCard(
            shape = StarveilShapes.sshCard,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ssh-sync-devices-group"),
        ) {
            val self = ui.devices.firstOrNull { it.isSelf == 1 }
            val others = ui.devices.filter { it.isSelf != 1 }
            if (self != null) {
                SshValueRow(
                    title = self.name,
                    subtitle = stringResource(R.string.ssh_sync_device_self),
                    value = null,
                    onClick = null,
                    modifier = Modifier.testTag("ssh-sync-device-self"),
                )
            }
            if (others.isEmpty()) {
                if (self != null) SshCardDivider()
                Text(
                    text = stringResource(R.string.ssh_sync_devices_empty),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                    modifier = Modifier.padding(
                        horizontal = StarveilSpacing.cardInset,
                        vertical = StarveilSpacing.md,
                    ),
                )
            } else {
                others.forEach { device ->
                    if (self != null) SshCardDivider()
                    val revoked = device.revokedAt != null
                    SshValueRow(
                        title = device.name,
                        subtitle = stringResource(
                            if (revoked) R.string.ssh_sync_device_revoked
                            else R.string.ssh_sync_device_tap_revoke,
                        ),
                        value = null,
                        onClick = if (revoked || !ui.configured) null else ({ onRevokeDevice(device) }),
                        modifier = Modifier.testTag("ssh-sync-device-${device.deviceId}"),
                    )
                }
            }
            if (self != null || others.isNotEmpty()) SshCardDivider()
            SshValueRow(
                title = stringResource(R.string.ssh_pair_title),
                subtitle = stringResource(
                    if (!ui.webdavConfigured) R.string.ssh_pair_host_block_webdav
                    else R.string.ssh_pair_join_sub,
                ),
                value = null,
                onClick = onOpenPairing,
                modifier = Modifier.testTag("ssh-sync-pairing"),
            )
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.xxl))
    }
}

@Composable
internal fun SyncPassphraseDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var pass by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    SecureScreenEffect()

    fun strengthHint(value: String): String {
        val hasLetter = value.any { it.isLetter() }
        val hasDigit = value.any { it.isDigit() }
        val hasSymbol = value.any { !it.isLetterOrDigit() }
        return when {
            value.length < SshSyncKeyManager.MIN_PASSPHRASE_LEN -> "short"
            value.length >= 14 && hasLetter && hasDigit && hasSymbol -> "strong"
            hasLetter && hasDigit -> "medium"
            else -> "medium"
        }
    }

    StarveilDialog(
        onDismissRequest = onDismiss,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        title = { Text(title, style = StarveilType.dialogTitle, color = StarveilColors.ink) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(body, style = StarveilType.rowSub, color = StarveilColors.ink2)
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                SshPasswordField(
                    value = pass,
                    onValueChange = {
                        pass = it
                        error = null
                    },
                    label = stringResource(R.string.ssh_sync_passphrase_label),
                    visible = visible,
                    onToggleVisible = { visible = !visible },
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                val hint = when (strengthHint(pass)) {
                    "short" -> stringResource(R.string.ssh_sync_passphrase_hint_short)
                    "strong" -> stringResource(R.string.ssh_sync_passphrase_hint_strong)
                    else -> stringResource(R.string.ssh_sync_passphrase_hint_medium)
                }
                Text(
                    text = hint,
                    style = StarveilType.rowSub,
                    color = if (pass.length < SshSyncKeyManager.MIN_PASSPHRASE_LEN) {
                        sshErrorColor()
                    } else {
                        StarveilColors.ink2
                    },
                    modifier = Modifier.testTag("ssh-sync-passphrase-hint"),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                SshPasswordField(
                    value = confirm,
                    onValueChange = {
                        confirm = it
                        error = null
                    },
                    label = stringResource(R.string.ssh_sync_passphrase_confirm_label),
                    visible = visible,
                    onToggleVisible = { visible = !visible },
                )
                error?.let {
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    Text(
                        text = it,
                        style = StarveilType.rowSub,
                        color = sshErrorColor(),
                        modifier = Modifier.testTag("ssh-sync-dialog-error"),
                    )
                }
            }
        },
        confirmButton = {
            StarveilButton(
                text = confirmLabel,
                onClick = {
                    when {
                        pass.length < SshSyncKeyManager.MIN_PASSPHRASE_LEN -> {
                            error = context.getString(R.string.ssh_sync_passphrase_too_short)
                        }
                        pass != confirm -> {
                            error = context.getString(R.string.ssh_sync_passphrase_mismatch)
                        }
                        else -> onConfirm(pass)
                    }
                },
                confirm = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-sync-passphrase-confirm"),
            )
        },
        dismissButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_cancel),
                onClick = onDismiss,
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight),
            )
        },
    )
}

@Composable
internal fun SyncUnlockDialog(
    error: String?,
    limiter: AuthGateLimiter,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var pass by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    SecureScreenEffect()
    StarveilDialog(
        onDismissRequest = onDismiss,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        title = {
            Text(
                stringResource(R.string.ssh_sync_unlock_title),
                style = StarveilType.dialogTitle,
                color = StarveilColors.ink,
            )
        },
        text = {
            Column {
                Text(
                    stringResource(R.string.ssh_sync_unlock_passphrase_hint),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                SshPasswordField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = stringResource(R.string.ssh_sync_unlock_passphrase_prompt),
                    visible = visible,
                    onToggleVisible = { visible = !visible },
                )
                error?.let {
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    Text(
                        text = it,
                        style = StarveilType.rowSub,
                        color = sshErrorColor(),
                        modifier = Modifier.testTag("ssh-sync-dialog-error"),
                    )
                }
            }
        },
        confirmButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_sync_unlock_confirm),
                onClick = { onConfirm(pass) },
                enabled = limiter.canAttempt(),
                confirm = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-sync-unlock-confirm"),
            )
        },
        dismissButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_cancel),
                onClick = onDismiss,
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight),
            )
        },
    )
}

@Composable
internal fun SyncImportPassphraseDialog(
    reason: PassphraseReason?,
    error: String?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var pass by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    SecureScreenEffect()
    val body = when (reason) {
        PassphraseReason.PASS_SLOT_CHANGED, PassphraseReason.VMK_CHANGED ->
            stringResource(R.string.ssh_sync_reenter_body)
        else -> stringResource(R.string.ssh_sync_import_passphrase_body)
    }
    StarveilDialog(
        onDismissRequest = onDismiss,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        title = {
            Text(
                stringResource(R.string.ssh_sync_import_passphrase_title),
                style = StarveilType.dialogTitle,
                color = StarveilColors.ink,
            )
        },
        text = {
            Column {
                if (reason == PassphraseReason.PASS_SLOT_CHANGED || reason == PassphraseReason.VMK_CHANGED) {
                    Text(
                        stringResource(R.string.ssh_sync_status_reentry),
                        style = StarveilType.rowSub,
                        color = sshErrorColor(),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                }
                Text(body, style = StarveilType.rowSub, color = StarveilColors.ink2)
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                SshPasswordField(
                    value = pass,
                    onValueChange = {
                        pass = it
                        localError = null
                    },
                    label = stringResource(R.string.ssh_sync_passphrase_label),
                    visible = visible,
                    onToggleVisible = { visible = !visible },
                )
                (error ?: localError)?.let {
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    Text(
                        text = it,
                        style = StarveilType.rowSub,
                        color = sshErrorColor(),
                        modifier = Modifier.testTag("ssh-sync-dialog-error"),
                    )
                }
            }
        },
        confirmButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_sync_import_passphrase_confirm),
                onClick = {
                    if (pass.isEmpty()) {
                        localError = context.getString(R.string.ssh_sync_wrong_passphrase)
                    } else {
                        onConfirm(pass)
                    }
                },
                confirm = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-sync-import-passphrase-confirm"),
            )
        },
        dismissButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_cancel),
                onClick = onDismiss,
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight),
            )
        },
    )
}

@Composable
internal fun SyncConflictDialog(
    conflicts: List<SyncConflict>,
    error: String?,
    onApply: (Map<ConflictKey, ConflictChoice>) -> Unit,
    onCancel: () -> Unit,
) {
    val choices = remember(conflicts) { mutableStateMapOf<ConflictKey, ConflictChoice>() }
    var localError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    StarveilDialog(
        onDismissRequest = {},
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        title = {
            Text(
                stringResource(R.string.ssh_sync_conflict_title),
                style = StarveilType.dialogTitle,
                color = StarveilColors.ink,
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    stringResource(R.string.ssh_sync_conflict_body),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
                conflicts.forEach { conflict ->
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    StarveilCard(
                        shape = StarveilShapes.sshCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ssh-sync-conflict-${conflict.key.uuid}"),
                    ) {
                        Column(modifier = Modifier.padding(StarveilSpacing.md)) {
                            if (conflict.redFrame) {
                                Text(
                                    text = stringResource(R.string.ssh_sync_conflict_red_title),
                                    style = StarveilType.rowTitle,
                                    color = sshErrorColor(),
                                )
                            }
                            if (conflict.localDeleted || conflict.incomingDeleted) {
                                Text(
                                    text = stringResource(R.string.ssh_sync_conflict_deleted_other),
                                    style = StarveilType.rowTitle,
                                    color = sshErrorColor(),
                                )
                            }
                            Text(
                                text = conflict.key.entityType + " · " + conflict.key.uuid.take(8),
                                style = SshLabelStyle,
                                color = StarveilColors.ink2,
                            )
                            if (conflict.localSummary.isNotBlank()) {
                                Text(
                                    text = stringResource(
                                        R.string.ssh_sync_conflict_local_summary,
                                        conflict.localSummary,
                                    ),
                                    style = StarveilType.rowSub,
                                    color = StarveilColors.ink,
                                )
                            }
                            if (conflict.incomingSummary.isNotBlank()) {
                                Text(
                                    text = stringResource(
                                        R.string.ssh_sync_conflict_incoming_summary,
                                        conflict.incomingSummary,
                                    ),
                                    style = StarveilType.rowSub,
                                    color = StarveilColors.ink,
                                )
                            }
                            conflict.localUpdatedAt?.let { ts ->
                                Text(
                                    text = stringResource(
                                        R.string.ssh_sync_conflict_local_updated,
                                        formatSyncTime(ts),
                                    ),
                                    style = StarveilType.rowSub,
                                    color = StarveilColors.ink2,
                                )
                            }
                            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                            val selected = choices[conflict.key]
                            if (conflict.redFrame) {
                                Row(horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm)) {
                                    StarveilButton(
                                        text = stringResource(R.string.ssh_sync_conflict_red_keep),
                                        onClick = { choices[conflict.key] = ConflictChoice.KEEP_LOCAL },
                                        secondary = selected != ConflictChoice.KEEP_LOCAL,
                                        wide = true,
                                        shape = StarveilShapes.sshButton,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = StarveilSpacing.buttonHeight)
                                            .testTag("ssh-sync-conflict-keep-local-${conflict.key.uuid}"),
                                    )
                                    StarveilButton(
                                        text = stringResource(R.string.ssh_sync_conflict_cancel_import),
                                        onClick = { choices[conflict.key] = ConflictChoice.CANCEL_IMPORT },
                                        secondary = selected != ConflictChoice.CANCEL_IMPORT,
                                        wide = true,
                                        shape = StarveilShapes.sshButton,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = StarveilSpacing.buttonHeight)
                                            .testTag("ssh-sync-conflict-cancel-${conflict.key.uuid}"),
                                    )
                                }
                            } else if (conflict.kind == ConflictKind.RECORD_FORK) {
                                Row(horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm)) {
                                    StarveilButton(
                                        text = stringResource(R.string.ssh_sync_conflict_keep_local),
                                        onClick = { choices[conflict.key] = ConflictChoice.KEEP_LOCAL },
                                        secondary = selected != ConflictChoice.KEEP_LOCAL,
                                        wide = true,
                                        shape = StarveilShapes.sshButton,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = StarveilSpacing.buttonHeight)
                                            .testTag("ssh-sync-conflict-keep-local-${conflict.key.uuid}"),
                                    )
                                    StarveilButton(
                                        text = stringResource(R.string.ssh_sync_conflict_use_incoming),
                                        onClick = { choices[conflict.key] = ConflictChoice.USE_INCOMING },
                                        secondary = selected != ConflictChoice.USE_INCOMING,
                                        wide = true,
                                        shape = StarveilShapes.sshButton,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = StarveilSpacing.buttonHeight)
                                            .testTag("ssh-sync-conflict-use-incoming-${conflict.key.uuid}"),
                                    )
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm)) {
                                    StarveilButton(
                                        text = stringResource(R.string.ssh_sync_conflict_delete),
                                        onClick = { choices[conflict.key] = ConflictChoice.DELETE },
                                        secondary = selected != ConflictChoice.DELETE,
                                        wide = true,
                                        shape = StarveilShapes.sshButton,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = StarveilSpacing.buttonHeight)
                                            .testTag("ssh-sync-conflict-delete-${conflict.key.uuid}"),
                                    )
                                    StarveilButton(
                                        text = stringResource(R.string.ssh_sync_conflict_keep_mine),
                                        onClick = { choices[conflict.key] = ConflictChoice.KEEP },
                                        secondary = selected != ConflictChoice.KEEP,
                                        wide = true,
                                        shape = StarveilShapes.sshButton,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = StarveilSpacing.buttonHeight)
                                            .testTag("ssh-sync-conflict-keep-${conflict.key.uuid}"),
                                    )
                                }
                            }
                        }
                    }
                }
                (error ?: localError)?.let {
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    Text(
                        text = it,
                        style = StarveilType.rowSub,
                        color = sshErrorColor(),
                        modifier = Modifier.testTag("ssh-sync-dialog-error"),
                    )
                }
            }
        },
        confirmButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_sync_conflict_apply),
                onClick = {
                    if (conflicts.any { it.key !in choices }) {
                        localError = context.getString(R.string.ssh_sync_conflict_missing_choice)
                    } else {
                        onApply(choices.toMap())
                    }
                },
                confirm = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-sync-conflict-apply"),
            )
        },
        dismissButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_sync_conflict_cancel_import),
                onClick = onCancel,
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight),
            )
        },
    )
}

@Composable
internal fun MergeReportDialog(
    report: SyncMergeReport,
    onClose: () -> Unit,
) {
    StarveilDialog(
        onDismissRequest = onClose,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        title = {
            Text(
                stringResource(R.string.ssh_sync_report_title),
                style = StarveilType.dialogTitle,
                color = StarveilColors.ink,
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                ReportLine(
                    stringResource(
                        R.string.ssh_sync_report_counts,
                        report.added,
                        report.updated,
                        report.deleted,
                        report.skipped,
                        report.conflictsResolved,
                    ),
                )
                if (report.rejectedRecords.isNotEmpty() || report.rejectedTombstones.isNotEmpty()) {
                    ReportLine(
                        stringResource(
                            R.string.ssh_sync_report_rejected,
                            report.rejectedRecords.size,
                            report.rejectedTombstones.size,
                        ),
                    )
                }
                if (report.secretApplied > 0 || report.secretFilled > 0 || report.secretDiscarded > 0) {
                    ReportLine(
                        stringResource(
                            R.string.ssh_sync_report_secrets,
                            report.secretApplied,
                            report.secretFilled,
                            report.secretDiscarded,
                        ),
                    )
                }
                if (report.securityPending.isNotEmpty()) {
                    ReportLine(
                        stringResource(
                            R.string.ssh_sync_report_security_pending,
                            report.securityPending.size,
                        ),
                    )
                }
                if (report.danglingSnippets > 0 || report.danglingHostsGroup > 0 || report.danglingHostsKey > 0) {
                    ReportLine(
                        stringResource(
                            R.string.ssh_sync_report_dangling,
                            report.danglingHostsGroup,
                            report.danglingHostsKey,
                            report.danglingSnippets,
                        ),
                    )
                }
                if (report.directHostCount > 0) {
                    ReportLine(stringResource(R.string.ssh_sync_report_direct, report.directHostCount))
                }
                if (report.skippedSubscription) {
                    ReportLine(stringResource(R.string.ssh_sync_report_skipped_subscription))
                }
                if (report.slotAdopted) {
                    ReportLine(stringResource(R.string.ssh_sync_report_slots_adopted))
                }
                if (report.oldPackageSlotsNotAdopted) {
                    ReportLine(stringResource(R.string.ssh_sync_report_old_slots))
                }
                if (report.recoveryKeyInvalidated) {
                    ReportLine(
                        stringResource(R.string.ssh_sync_report_recovery_invalidated),
                        color = sshErrorColor(),
                    )
                }
                if (report.liveSessionsAffected > 0) {
                    ReportLine(
                        stringResource(
                            R.string.ssh_sync_report_live_sessions,
                            report.liveSessionsAffected,
                        ),
                    )
                }
                if (report.duplicateHostTripleGroups.isNotEmpty()) {
                    ReportLine(
                        stringResource(
                            R.string.ssh_sync_report_duplicate,
                            report.duplicateHostTripleGroups.size,
                        ),
                    )
                }
            }
        },
        confirmButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_sync_report_close),
                onClick = onClose,
                confirm = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-sync-report-close"),
            )
        },
    )
}

@Composable
internal fun ExportReportDialog(
    report: SyncExportReport,
    onClose: () -> Unit,
) {
    StarveilDialog(
        onDismissRequest = onClose,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        title = {
            Text(
                stringResource(R.string.ssh_sync_export_report_title),
                style = StarveilType.dialogTitle,
                color = StarveilColors.ink,
            )
        },
        text = {
            Column {
                ReportLine(
                    stringResource(
                        R.string.ssh_sync_export_report_counts,
                        report.newRev,
                        report.recordCount,
                        report.tombstoneCount,
                    ),
                )
                if (report.secretSkippedEffectiveOff > 0) {
                    ReportLine(
                        stringResource(
                            R.string.ssh_sync_export_report_skipped,
                            report.secretSkippedEffectiveOff,
                        ),
                    )
                }
                if (report.secretVersionMismatch > 0) {
                    ReportLine(
                        stringResource(
                            R.string.ssh_sync_export_report_mismatch,
                            report.secretVersionMismatch,
                        ),
                    )
                }
                if (report.securityPending.isNotEmpty()) {
                    ReportLine(
                        stringResource(
                            R.string.ssh_sync_export_report_security_pending,
                            report.securityPending.size,
                        ),
                    )
                }
                if (report.directHostCount > 0) {
                    ReportLine(
                        stringResource(R.string.ssh_sync_export_report_direct, report.directHostCount),
                    )
                }
            }
        },
        confirmButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_sync_report_close),
                onClick = onClose,
                confirm = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight),
            )
        },
    )
}

@Composable
private fun ReportLine(text: String, color: androidx.compose.ui.graphics.Color = StarveilColors.ink) {
    Text(
        text = text,
        style = StarveilType.rowSub,
        color = color,
        modifier = Modifier.padding(vertical = StarveilSpacing.xxs),
    )
}

@Composable
internal fun RecoveryKeyDialog(
    text: String,
    invalidated: Boolean,
    canRegenerate: Boolean,
    onDismiss: () -> Unit,
    onRegenerate: () -> Unit,
) {
    var confirmRegenerate by remember { mutableStateOf(false) }
    SecureScreenEffect()
    if (confirmRegenerate) {
        SshConfirmDialog(
            title = stringResource(R.string.ssh_sync_recovery_regenerate),
            text = stringResource(R.string.ssh_sync_recovery_regenerate_confirm),
            confirmLabel = stringResource(R.string.ssh_sync_recovery_regenerate),
            onConfirm = {
                confirmRegenerate = false
                onRegenerate()
            },
            onDismiss = { confirmRegenerate = false },
            destructive = true,
        )
        return
    }
    StarveilDialog(
        onDismissRequest = onDismiss,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        modifier = Modifier.testTag("ssh-sync-recovery-dialog"),
        title = {
            Text(
                stringResource(R.string.ssh_sync_recovery_title),
                style = StarveilType.dialogTitle,
                color = StarveilColors.ink,
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (invalidated) {
                    Text(
                        text = stringResource(R.string.ssh_sync_recovery_invalidated),
                        style = StarveilType.rowSub,
                        color = sshErrorColor(),
                        modifier = Modifier.testTag("ssh-sync-recovery-invalidated"),
                    )
                } else {
                    Text(
                        text = stringResource(R.string.ssh_sync_recovery_warning),
                        style = StarveilType.rowSub,
                        color = sshErrorColor(),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    Text(
                        text = text,
                        style = StarveilType.body.withWeight(FontWeight(600)),
                        color = StarveilColors.ink,
                        modifier = Modifier.testTag("ssh-sync-recovery-key"),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    Text(
                        text = stringResource(R.string.ssh_sync_recovery_once),
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink2,
                    )
                }
                if (canRegenerate) {
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    StarveilTextAction(
                        text = stringResource(R.string.ssh_sync_recovery_regenerate),
                        onClick = { confirmRegenerate = true },
                        modifier = Modifier.testTag("ssh-sync-recovery-regenerate"),
                    )
                }
            }
        },
        confirmButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_sync_recovery_done),
                onClick = onDismiss,
                confirm = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-sync-recovery-close"),
            )
        },
    )
}

@Composable
internal fun RevokeDeviceDialog(
    device: SshDeviceEntity,
    webdavConfigured: Boolean,
    unlocked: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onConfirm: (newPass: String, oldPass: String?, webdavAck: Boolean) -> Unit,
) {
    var newPass by remember { mutableStateOf("") }
    var oldPass by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var webdavAck by remember { mutableStateOf(!webdavConfigured) }
    var localError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    SecureScreenEffect()
    StarveilDialog(
        onDismissRequest = onDismiss,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        title = {
            Text(
                stringResource(R.string.ssh_sync_revoke_title),
                style = StarveilType.dialogTitle,
                color = StarveilColors.ink,
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    device.name,
                    style = StarveilType.rowTitle,
                    color = StarveilColors.ink,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                Text(
                    stringResource(R.string.ssh_sync_revoke_body),
                    style = StarveilType.rowSub,
                    color = sshErrorColor(),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                Text(
                    "• " + stringResource(R.string.ssh_sync_revoke_check_passphrase),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink,
                )
                Text(
                    "• " + stringResource(R.string.ssh_sync_revoke_check_recovery),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink,
                )
                if (webdavConfigured) {
                    Text(
                        "• " + stringResource(R.string.ssh_sync_revoke_check_webdav),
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink,
                    )
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                if (!unlocked) {
                    SshPasswordField(
                        value = oldPass,
                        onValueChange = {
                            oldPass = it
                            localError = null
                        },
                        label = stringResource(R.string.ssh_sync_revoke_old_pass_label),
                        visible = visible,
                        onToggleVisible = { visible = !visible },
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                }
                SshPasswordField(
                    value = newPass,
                    onValueChange = {
                        newPass = it
                        localError = null
                    },
                    label = stringResource(R.string.ssh_sync_revoke_new_pass_label),
                    visible = visible,
                    onToggleVisible = { visible = !visible },
                )
                if (webdavConfigured) {
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    SshSwitchRow(
                        title = stringResource(R.string.ssh_sync_revoke_webdav_ack),
                        subtitle = stringResource(R.string.ssh_sync_revoke_check_webdav),
                        checked = webdavAck,
                        onCheckedChange = { webdavAck = it },
                        modifier = Modifier.testTag("ssh-sync-revoke-webdav-ack"),
                    )
                }
                (error ?: localError)?.let {
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    Text(
                        text = it,
                        style = StarveilType.rowSub,
                        color = sshErrorColor(),
                        modifier = Modifier.testTag("ssh-sync-dialog-error"),
                    )
                }
            }
        },
        confirmButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_sync_revoke_confirm),
                onClick = {
                    when {
                        newPass.length < SshSyncKeyManager.MIN_PASSPHRASE_LEN -> {
                            localError = context.getString(R.string.ssh_sync_passphrase_too_short)
                        }
                        webdavConfigured && !webdavAck -> {
                            localError = context.getString(R.string.ssh_sync_revoke_webdav_required)
                        }
                        !unlocked && oldPass.isEmpty() -> {
                            localError = context.getString(R.string.ssh_sync_wrong_passphrase)
                        }
                        else -> onConfirm(newPass, oldPass.takeIf { it.isNotEmpty() }, webdavAck)
                    }
                },
                destructive = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-sync-revoke-confirm"),
            )
        },
        dismissButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_cancel),
                onClick = onDismiss,
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight),
            )
        },
    )
}

@Composable
fun SshDbGuard(onBack: () -> Unit, content: @Composable () -> Unit) {
    val downgrade by SshDatabaseGate.downgradeDetected.collectAsState()
    val migrationFailed by SshDatabaseGate.migrationFailed.collectAsState()
    val backupPath by SshDatabaseGate.migrationBackupPath.collectAsState()
    when {
        downgrade -> SshDbUpgradeScreen(onBack = onBack)
        migrationFailed -> SshDbMigrationFailedScreen(backupPath = backupPath, onBack = onBack)
        else -> content()
    }
}

@Composable
fun SshDbMigrationFailedScreen(backupPath: String?, onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = StarveilSpacing.pageMargin)
            .testTag("ssh-db-migration-failed-screen"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.height(StarveilSpacing.secondaryTitleToContent))
        Spacer(modifier = Modifier.height(StarveilSpacing.xxl))
        Text(
            text = stringResource(R.string.ssh_db_migration_failed_title),
            style = StarveilType.rowTitle,
            color = StarveilColors.ink,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        Text(
            text = if (backupPath != null) {
                stringResource(R.string.ssh_db_migration_failed_body, backupPath)
            } else {
                stringResource(R.string.ssh_db_migration_failed_body_nobackup)
            },
            style = StarveilType.rowSub,
            color = StarveilColors.ink2,
            modifier = Modifier.testTag("ssh-db-migration-failed-body"),
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.xl))
        StarveilButton(
            text = stringResource(R.string.ssh_db_migration_failed_close),
            onClick = onBack,
            secondary = true,
            wide = true,
            shape = StarveilShapes.sshButton,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.buttonHeight)
                .testTag("ssh-db-migration-failed-back"),
        )
    }
}

@Composable
fun SshDbUpgradeScreen(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = StarveilSpacing.pageMargin)
            .testTag("ssh-db-upgrade-screen"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.height(StarveilSpacing.secondaryTitleToContent))
        Spacer(modifier = Modifier.height(StarveilSpacing.xxl))
        Text(
            text = stringResource(R.string.ssh_db_upgrade_title),
            style = StarveilType.rowTitle,
            color = StarveilColors.ink,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        Text(
            text = stringResource(R.string.ssh_db_upgrade_body),
            style = StarveilType.rowSub,
            color = StarveilColors.ink2,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.xl))
        StarveilButton(
            text = stringResource(R.string.ssh_db_upgrade_close),
            onClick = onBack,
            secondary = true,
            wide = true,
            shape = StarveilShapes.sshButton,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.buttonHeight)
                .testTag("ssh-db-upgrade-back"),
        )
    }
}
