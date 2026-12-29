package com.justnpcx.starveil.feature.ssh.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justnpcx.starveil.feature.ssh.pairing.HostPairingSession
import com.justnpcx.starveil.feature.ssh.pairing.HostPollResult
import com.justnpcx.starveil.feature.ssh.pairing.HostPrecondition
import com.justnpcx.starveil.feature.ssh.pairing.JoinPollResult
import com.justnpcx.starveil.feature.ssh.pairing.JoinSession
import com.justnpcx.starveil.feature.ssh.pairing.JoinerPrecondition
import com.justnpcx.starveil.feature.ssh.pairing.PairingCredentials
import com.justnpcx.starveil.feature.ssh.pairing.PairingError
import com.justnpcx.starveil.feature.ssh.pairing.PairingException
import com.justnpcx.starveil.feature.ssh.pairing.PairingMode
import com.justnpcx.starveil.feature.ssh.pairing.PairingQrPayload
import com.justnpcx.starveil.feature.ssh.pairing.SshPairingService
import com.justnpcx.starveil.feature.ssh.sync.WebdavBlockReason
import com.justnpcx.starveil.feature.ssh.sync.WebdavErrorCode
import com.justnpcx.starveil.feature.ssh.sync.WebdavSyncOutcome
import com.justnpcx.starveil.feature.ssh.sync.WebdavTestOutcome
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface PairingUiError {
    data class Pairing(val error: PairingError) : PairingUiError
    data class WebdavTest(
        val code: WebdavErrorCode,
        val blockReason: WebdavBlockReason? = null,
    ) : PairingUiError
}

enum class HostStage { IDLE, WAITING, APPROVAL, EXPIRED, DONE, REJECTED }
enum class JoinStage { CHOOSE, SCAN, QR_CREDENTIALS, MANUAL, WAITING, DONE }

data class PairingUiState(
    val hostPrecondition: HostPrecondition = HostPrecondition.READY,
    val joinerPrecondition: JoinerPrecondition = JoinerPrecondition.READY,
    val hostStage: HostStage = HostStage.IDLE,
    val hostMode: PairingMode? = null,
    val hostQrPayload: String? = null,
    val hostManualCode: String? = null,
    val hostExpiresAt: Long = 0L,
    val hostDeviceName: String? = null,
    val hostApprovalName: String? = null,
    val hostSas: String? = null,
    val hostError: PairingUiError? = null,
    val hostBusy: Boolean = false,
    val joinStage: JoinStage = JoinStage.CHOOSE,
    val joinMode: PairingMode? = null,
    val joinQrRaw: String? = null,
    val joinUrl: String = "",
    val joinUsername: String = "",
    val joinPassword: String = "",
    val joinManualCode: String = "",
    val joinTested: Boolean = false,
    val joinTesting: Boolean = false,
    val joinTestMessage: String? = null,
    val joinError: PairingUiError? = null,
    val joinSas: String? = null,
    val joinHostName: String? = null,
    val joinExpiresAt: Long = 0L,
    val joinBusy: Boolean = false,
    val joinSyncedRev: Int? = null,
)

@HiltViewModel
class PairingViewModel @Inject constructor(
    private val service: SshPairingService,
) : ViewModel() {

    private val _state = MutableStateFlow(PairingUiState())
    val state: StateFlow<PairingUiState> = _state.asStateFlow()

    private var hostSession: HostPairingSession? = null
    private var joinSession: JoinSession? = null

    init {
        refreshPreconditions()
    }

    fun refreshPreconditions() {
        viewModelScope.launch {
            val host = runCatching { service.hostPrecondition() }.getOrDefault(HostPrecondition.READY)
            val joiner = runCatching { service.joinerPrecondition() }.getOrDefault(JoinerPrecondition.READY)
            _state.update { it.copy(hostPrecondition = host, joinerPrecondition = joiner) }
        }
    }

    // ------------------------------------------------------------ host actions

    fun startQrSession() = startHost(PairingMode.QR)

    fun startManualSession() = startHost(PairingMode.MANUAL)

    private fun startHost(mode: PairingMode) {
        viewModelScope.launch {
            val previous = hostSession
            if (previous != null && !previous.isClosed()) {
                runCatching { service.cancelHostSession(previous) }
            }
            hostSession = null
            _state.update {
                it.copy(
                    hostBusy = true,
                    hostError = null,
                    hostStage = HostStage.IDLE,
                    hostMode = mode,
                    hostQrPayload = null,
                    hostManualCode = null,
                    hostApprovalName = null,
                    hostSas = null,
                )
            }
            try {
                val session = if (mode == PairingMode.QR) {
                    service.startQrSession()
                } else {
                    service.startManualSession()
                }
                hostSession = session
                _state.update {
                    it.copy(
                        hostBusy = false,
                        hostStage = HostStage.WAITING,
                        hostMode = mode,
                        hostQrPayload = session.qrPayload,
                        hostManualCode = session.manualCode,
                        hostExpiresAt = session.expiresAt,
                        hostDeviceName = session.deviceName,
                    )
                }
            } catch (e: PairingException) {
                _state.update {
                    it.copy(hostBusy = false, hostError = PairingUiError.Pairing(e.error))
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        hostBusy = false,
                        hostError = PairingUiError.Pairing(PairingError.WEBDAV),
                    )
                }
            }
        }
    }

    fun refreshHostSession() {
        val mode = _state.value.hostMode ?: return
        startHost(mode)
    }

    fun pollHost() {
        val session = hostSession ?: return
        if (session.isClosed()) return
        viewModelScope.launch {
            try {
                when (val result = service.pollHostSession(session)) {
                    HostPollResult.Waiting -> Unit
                    is HostPollResult.AwaitingApproval -> _state.update {
                        it.copy(
                            hostStage = HostStage.APPROVAL,
                            hostApprovalName = result.deviceName,
                            hostSas = result.sas,
                            hostError = null,
                        )
                    }
                    HostPollResult.Expired -> {
                        hostSession = null
                        _state.update { it.copy(hostStage = HostStage.EXPIRED) }
                    }
                    HostPollResult.InvalidResponse -> _state.update {
                        it.copy(hostError = PairingUiError.Pairing(PairingError.RESPONSE_INVALID))
                    }
                }
            } catch (e: PairingException) {
                if (e.error == PairingError.CLOSED) return@launch
                _state.update {
                    it.copy(hostError = PairingUiError.Pairing(e.error))
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(hostError = PairingUiError.Pairing(PairingError.WEBDAV))
                }
            }
        }
    }

    fun approveHost() {
        val session = hostSession ?: return
        viewModelScope.launch {
            _state.update { it.copy(hostBusy = true, hostError = null) }
            try {
                val approval = service.approveHostSession(session)
                hostSession = null
                _state.update {
                    it.copy(
                        hostBusy = false,
                        hostStage = HostStage.DONE,
                        hostApprovalName = approval.deviceName,
                        hostSas = approval.sas,
                    )
                }
            } catch (e: PairingException) {
                _state.update {
                    it.copy(hostBusy = false, hostError = PairingUiError.Pairing(e.error))
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        hostBusy = false,
                        hostError = PairingUiError.Pairing(PairingError.WEBDAV),
                    )
                }
            }
        }
    }

    fun rejectHost() {
        val session = hostSession ?: return
        viewModelScope.launch {
            runCatching { service.rejectHostSession(session) }
            hostSession = null
            _state.update {
                it.copy(
                    hostStage = HostStage.REJECTED,
                    hostApprovalName = null,
                    hostSas = null,
                    hostError = null,
                )
            }
        }
    }

    fun cancelHost() {
        val session = hostSession
        viewModelScope.launch {
            if (session != null) runCatching { service.cancelHostSession(session) }
            hostSession = null
            _state.update {
                it.copy(
                    hostStage = HostStage.IDLE,
                    hostQrPayload = null,
                    hostManualCode = null,
                    hostApprovalName = null,
                    hostSas = null,
                    hostError = null,
                    hostExpiresAt = 0L,
                )
            }
        }
    }

    // ---------------------------------------------------------- joiner actions

    fun openScanner() {
        _state.update {
            it.copy(
                joinStage = JoinStage.SCAN,
                joinError = null,
                joinTestMessage = null,
                joinTested = false,
            )
        }
    }

    fun onQrScanned(raw: String) {
        val payload = PairingQrPayload.parse(raw)
        if (payload == null) {
            _state.update {
                it.copy(
                    joinStage = JoinStage.QR_CREDENTIALS,
                    joinError = PairingUiError.Pairing(PairingError.OFFER_INVALID),
                    joinMode = PairingMode.QR,
                )
            }
            return
        }
        _state.update {
            it.copy(
                joinStage = JoinStage.QR_CREDENTIALS,
                joinMode = PairingMode.QR,
                joinQrRaw = raw,
                joinUrl = payload.webdavUrl,
                joinUsername = "",
                joinPassword = "",
                joinTested = false,
                joinTestMessage = null,
                joinError = null,
            )
        }
    }

    fun cancelScanner() {
        _state.update { it.copy(joinStage = JoinStage.CHOOSE, joinError = null) }
    }

    fun openManualForm() {
        _state.update {
            it.copy(
                joinStage = JoinStage.MANUAL,
                joinMode = PairingMode.MANUAL,
                joinQrRaw = null,
                joinUrl = "",
                joinUsername = "",
                joinPassword = "",
                joinManualCode = "",
                joinTested = false,
                joinTestMessage = null,
                joinError = null,
            )
        }
    }

    fun updateJoinUrl(value: String) {
        _state.update { it.copy(joinUrl = value, joinTested = false, joinTestMessage = null) }
    }

    fun updateJoinUsername(value: String) {
        _state.update { it.copy(joinUsername = value, joinTested = false, joinTestMessage = null) }
    }

    fun updateJoinPassword(value: String) {
        _state.update { it.copy(joinPassword = value, joinTested = false, joinTestMessage = null) }
    }

    fun updateManualCode(value: String) {
        _state.update { it.copy(joinManualCode = value, joinError = null) }
    }

    fun testConnection() {
        val s = _state.value
        viewModelScope.launch {
            _state.update {
                it.copy(joinTesting = true, joinTested = false, joinTestMessage = null, joinError = null)
            }
            val outcome = runCatching {
                service.testCredentials(s.joinUrl, s.joinUsername, s.joinPassword)
            }.getOrNull()
            when (outcome) {
                is WebdavTestOutcome.Success -> _state.update {
                    it.copy(joinTesting = false, joinTested = true, joinTestMessage = "ok")
                }
                is WebdavTestOutcome.Failure -> _state.update {
                    it.copy(
                        joinTesting = false,
                        joinTested = false,
                        joinTestMessage = null,
                        joinError = PairingUiError.WebdavTest(outcome.code, outcome.blockReason),
                    )
                }
                null -> _state.update {
                    it.copy(
                        joinTesting = false,
                        joinError = PairingUiError.Pairing(PairingError.WEBDAV),
                    )
                }
            }
        }
    }

    fun continueJoin() {
        val s = _state.value
        if (!s.joinTested) {
            _state.update {
                it.copy(joinError = PairingUiError.Pairing(PairingError.WEBDAV))
            }
            return
        }
        val creds = PairingCredentials(s.joinUrl, s.joinUsername, s.joinPassword)
        viewModelScope.launch {
            _state.update { it.copy(joinBusy = true, joinError = null) }
            try {
                val session = when (s.joinMode) {
                    PairingMode.QR -> service.startQrJoin(s.joinQrRaw.orEmpty(), creds)
                    PairingMode.MANUAL -> service.startManualJoin(s.joinManualCode, creds)
                    null -> throw PairingException(PairingError.OFFER_INVALID)
                }
                joinSession = session
                _state.update {
                    it.copy(
                        joinBusy = false,
                        joinStage = JoinStage.WAITING,
                        joinSas = session.sas,
                        joinHostName = session.hostDeviceName,
                        joinExpiresAt = session.expiresAt,
                    )
                }
            } catch (e: PairingException) {
                _state.update {
                    it.copy(
                        joinBusy = false,
                        joinError = PairingUiError.Pairing(e.error),
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        joinBusy = false,
                        joinError = PairingUiError.Pairing(PairingError.WEBDAV),
                    )
                }
            }
        }
    }

    fun pollJoin() {
        val session = joinSession ?: return
        if (session.isClosed()) return
        viewModelScope.launch {
            try {
                when (val result = service.pollJoin(session)) {
                    JoinPollResult.Waiting -> Unit
                    is JoinPollResult.Completed -> {
                        joinSession = null
                        val rev = (result.syncOutcome as? WebdavSyncOutcome.Synced)
                            ?.let { it.uploadedRev ?: it.mergedRev }
                        _state.update {
                            it.copy(
                                joinStage = JoinStage.DONE,
                                joinSyncedRev = rev,
                                joinError = null,
                            )
                        }
                    }
                    JoinPollResult.Expired -> {
                        joinSession = null
                        _state.update {
                            it.copy(
                                joinStage = JoinStage.CHOOSE,
                                joinError = PairingUiError.Pairing(PairingError.EXPIRED),
                            )
                        }
                    }
                    JoinPollResult.Rejected -> {
                        joinSession = null
                        _state.update {
                            it.copy(
                                joinStage = JoinStage.CHOOSE,
                                joinError = PairingUiError.Pairing(PairingError.REJECTED),
                            )
                        }
                    }
                    is JoinPollResult.Failed -> {
                        joinSession = null
                        _state.update {
                            it.copy(
                                joinStage = JoinStage.CHOOSE,
                                joinError = PairingUiError.Pairing(result.error),
                            )
                        }
                    }
                }
            } catch (e: PairingException) {
                if (e.error == PairingError.CLOSED) return@launch
                _state.update {
                    it.copy(joinError = PairingUiError.Pairing(e.error))
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(joinError = PairingUiError.Pairing(PairingError.WEBDAV))
                }
            }
        }
    }

    fun cancelJoin() {
        val session = joinSession
        viewModelScope.launch {
            if (session != null) runCatching { service.cancelJoin(session) }
            joinSession = null
            _state.update {
                it.copy(
                    joinStage = JoinStage.CHOOSE,
                    joinSas = null,
                    joinHostName = null,
                    joinSyncedRev = null,
                    joinError = null,
                    joinBusy = false,
                )
            }
        }
    }

    fun finishJoin() {
        joinSession = null
        _state.update {
            it.copy(
                joinStage = JoinStage.CHOOSE,
                joinMode = null,
                joinQrRaw = null,
                joinUrl = "",
                joinUsername = "",
                joinPassword = "",
                joinManualCode = "",
                joinTested = false,
                joinTestMessage = null,
                joinError = null,
                joinSas = null,
                joinHostName = null,
                joinSyncedRev = null,
            )
        }
        refreshPreconditions()
    }

    fun backToChoose() {
        if (_state.value.joinStage == JoinStage.WAITING) return
        if (_state.value.joinStage == JoinStage.QR_CREDENTIALS || _state.value.joinStage == JoinStage.MANUAL) {
            _state.update {
                it.copy(joinStage = JoinStage.CHOOSE, joinError = null, joinTestMessage = null)
            }
        }
    }

    /** Cancels an active host/join session and cleans up its WebDAV objects. */
    fun leave() {
        val host = hostSession
        val join = joinSession
        hostSession = null
        joinSession = null
        if ((host != null && !host.isClosed()) || (join != null && !join.isClosed())) {
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                if (host != null && !host.isClosed()) runCatching { service.cancelHostSession(host) }
                if (join != null && !join.isClosed()) runCatching { service.cancelJoin(join) }
            }
        }
    }

    override fun onCleared() {
        leave()
        super.onCleared()
    }
}
