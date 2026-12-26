package com.justnpcx.starveil.feature.ssh.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justnpcx.starveil.feature.ssh.data.HostDeleteOutcome
import com.justnpcx.starveil.feature.ssh.data.HostSaveRequest
import com.justnpcx.starveil.feature.ssh.data.KeyDeleteOutcome
import com.justnpcx.starveil.feature.ssh.data.SaveOutcome
import com.justnpcx.starveil.feature.ssh.data.SshGroupEntity
import com.justnpcx.starveil.feature.ssh.data.SshHostEntity
import com.justnpcx.starveil.feature.ssh.data.SshKeyEntity
import com.justnpcx.starveil.feature.ssh.data.SshKnownHostEntity
import com.justnpcx.starveil.feature.ssh.data.SshStore
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface SshSyncBadge {
    data object Unset : SshSyncBadge
    data object Paused : SshSyncBadge
    data object Failed : SshSyncBadge
    data object Locked : SshSyncBadge
    data class Synced(val time: Long, val rev: Int) : SshSyncBadge
}

@HiltViewModel
class RemoteToolsViewModel @Inject constructor(
    store: SshStore,
) : ViewModel() {
    val hostCount: StateFlow<Int> = store.observeHosts()
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val activeSessionCount: StateFlow<Int> = store.observeActiveSessionCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** A only has the "未设置" placeholder state; F/G fill the other four. */
    val syncBadge: StateFlow<SshSyncBadge> = store.observeSyncState()
        .map { state ->
            if (state?.pausedHeadRev != null) SshSyncBadge.Paused else SshSyncBadge.Unset
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SshSyncBadge.Unset)
}

@HiltViewModel
class HostListViewModel @Inject constructor(
    private val store: SshStore,
) : ViewModel() {
    val hosts: StateFlow<List<SshHostEntity>> = store.observeHosts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val groups: StateFlow<List<SshGroupEntity>> = store.observeGroups()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val keyCount: StateFlow<Int> = store.observeKeys()
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    suspend fun createGroup(name: String): Result<String> = runCatching { store.createGroup(name) }

    suspend fun renameGroup(uuid: String, name: String): Result<SaveOutcome> =
        runCatching { store.renameGroup(uuid, name) }

    suspend fun deleteGroup(uuid: String): Result<Int> =
        runCatching { store.deleteGroup(uuid).affectedHosts }

    suspend fun deleteHost(uuid: String): Result<HostDeleteOutcome> =
        runCatching { store.deleteHost(uuid) }
}

@HiltViewModel
class HostEditViewModel @Inject constructor(
    private val store: SshStore,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    val hostUuid: String? = savedStateHandle.get<String>("hostUuid")?.takeIf { it.isNotBlank() }

    private val _host = MutableStateFlow<SshHostEntity?>(null)
    val host: StateFlow<SshHostEntity?> = _host

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded

    val groups: StateFlow<List<SshGroupEntity>> = store.observeGroups()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val keys: StateFlow<List<SshKeyEntity>> = store.observeKeys()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val hosts: StateFlow<List<SshHostEntity>> = store.observeHosts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val knownHosts: StateFlow<List<SshKnownHostEntity>> = _host
        .flatMapLatest { h ->
            if (h == null) flowOf(emptyList()) else store.observeKnownHosts(h.address)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            _host.value = hostUuid?.let { store.host(it) }
            _loaded.value = true
        }
    }

    suspend fun save(request: HostSaveRequest): Result<SaveOutcome> =
        runCatching { store.saveHost(request) }

    suspend fun createGroup(name: String): Result<String> = runCatching { store.createGroup(name) }

    suspend fun deleteHost(): Result<HostDeleteOutcome> {
        val uuid = hostUuid ?: return Result.success(HostDeleteOutcome(0, 0))
        return runCatching { store.deleteHost(uuid) }
    }

    suspend fun clearKnownHosts(address: String): Result<Int> =
        runCatching { store.clearKnownHosts(address) }
}

@HiltViewModel
class KeyvaultViewModel @Inject constructor(
    private val store: SshStore,
) : ViewModel() {
    val keys: StateFlow<List<SshKeyEntity>> = store.observeKeys()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val hosts: StateFlow<List<SshHostEntity>> = store.observeHosts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    suspend fun generateKey(name: String): Result<String> =
        runCatching { store.createEd25519Key(name) }

    suspend fun deleteKey(uuid: String): Result<KeyDeleteOutcome> =
        runCatching { store.deleteKey(uuid) }
}
