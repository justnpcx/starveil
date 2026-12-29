package com.justnpcx.starveil.feature.ssh.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justnpcx.starveil.feature.ssh.data.ForwardRuleSaveRequest
import com.justnpcx.starveil.feature.ssh.data.SshForwardRuleEntity
import com.justnpcx.starveil.feature.ssh.data.SshStore
import com.justnpcx.starveil.feature.ssh.data.SshValidationException
import com.justnpcx.starveil.feature.ssh.forward.ForwardRuleStatus
import com.justnpcx.starveil.feature.ssh.session.SessionPhase
import com.justnpcx.starveil.feature.ssh.session.SshConnectionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ForwardRuleUi(
    val rule: SshForwardRuleEntity,
    val status: ForwardRuleStatus?,
)

data class ForwardUiState(
    val hostName: String = "",
    val connected: Boolean = false,
    val rules: List<ForwardRuleUi> = emptyList(),
    val busy: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class ForwardViewModel @Inject constructor(
    private val store: SshStore,
    private val manager: SshConnectionManager,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    val hostUuid: String = savedStateHandle.get<String>("hostUuid").orEmpty()
    private val sessionUuidArg: String? = savedStateHandle.get<String>("sessionUuid")

    private val _state = MutableStateFlow(ForwardUiState())
    val state: StateFlow<ForwardUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                store.observeHosts(),
                store.observeForwardRules(hostUuid),
                manager.forwardStatuses,
                manager.sessions,
            ) { hosts, rules, statuses, sessions ->
                val session = sessions.firstOrNull { it.uuid == sessionUuidArg }
                    ?: sessions.firstOrNull {
                        it.hostUuid == hostUuid && it.phase == SessionPhase.CONNECTED
                    }
                    ?: sessions.firstOrNull { it.hostUuid == hostUuid }
                val connected = session?.phase == SessionPhase.CONNECTED && !session.restored
                ForwardUiState(
                    hostName = hosts.firstOrNull { it.uuid == hostUuid }?.name ?: "",
                    connected = connected,
                    rules = rules.map { ForwardRuleUi(it, statuses[it.uuid]) },
                )
            }.collect { next ->
                _state.update { prev ->
                    next.copy(busy = prev.busy, error = prev.error)
                }
            }
        }
    }

    fun saveRule(req: ForwardRuleSaveRequest) {
        mutate { store.saveForwardRule(req) }
    }

    fun setEnabled(uuid: String, enabled: Boolean) {
        mutate { store.setForwardRuleEnabled(uuid, enabled) }
    }

    fun setBindLan(uuid: String, enabled: Boolean) {
        mutate { store.setForwardRuleBindLan(uuid, enabled) }
    }

    fun deleteRule(uuid: String) {
        mutate { store.deleteForwardRule(uuid) }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    private fun mutate(block: suspend () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            val result = runCatching { block() }
            result.exceptionOrNull()?.let { e ->
                val message = if (e is SshValidationException) e.message else e.javaClass.simpleName
                _state.update { it.copy(error = message) }
            }
            runCatching { manager.reconcileForwarding(hostUuid) }
            _state.update { it.copy(busy = false) }
        }
    }
}
