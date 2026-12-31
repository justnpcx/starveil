package com.justnpcx.starveil.feature.ssh.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justnpcx.starveil.core.model.NodeRef
import com.justnpcx.starveil.core.model.SshProxyContract
import com.justnpcx.starveil.feature.ssh.data.HostDeleteOutcome
import com.justnpcx.starveil.feature.ssh.data.HostSaveRequest
import com.justnpcx.starveil.feature.ssh.data.KeyDeleteOutcome
import com.justnpcx.starveil.feature.ssh.data.KeyImportOutcome
import com.justnpcx.starveil.feature.ssh.data.SaveOutcome
import com.justnpcx.starveil.feature.ssh.data.SshGroupEntity
import com.justnpcx.starveil.feature.ssh.data.SshHostEntity
import com.justnpcx.starveil.feature.ssh.data.SshDeviceEntity
import com.justnpcx.starveil.feature.ssh.data.SshKeyEntity
import com.justnpcx.starveil.feature.ssh.data.SshKnownHostEntity
import com.justnpcx.starveil.feature.ssh.data.SshSnippetEntity
import com.justnpcx.starveil.feature.ssh.data.SshSyncStateEntity
import com.justnpcx.starveil.feature.ssh.data.SshWebdavConfigEntity
import com.justnpcx.starveil.feature.ssh.data.SnippetSaveRequest
import com.justnpcx.starveil.feature.ssh.session.RetainReason
import com.justnpcx.starveil.feature.ssh.data.SshStore
import com.justnpcx.starveil.feature.ssh.prefs.TerminalPrefsStore
import com.justnpcx.starveil.feature.ssh.prefs.TerminalPrefsStore.TerminalPrefs
import com.justnpcx.starveil.feature.ssh.session.Osc52Copy
import com.justnpcx.starveil.feature.ssh.session.PendingInteraction
import com.justnpcx.starveil.feature.ssh.session.SessionUi
import com.justnpcx.starveil.feature.ssh.session.SshConnectionManager
import com.justnpcx.starveil.feature.ssh.sync.SshSyncKeyManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.connectbot.terminal.TerminalEmulator
import org.connectbot.terminal.TerminalEmulatorFactory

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
    keyManager: SshSyncKeyManager,
) : ViewModel() {
    val hostCount: StateFlow<Int> = store.observeHosts()
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val activeSessionCount: StateFlow<Int> = store.observeActiveSessionCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /**
     * Hub subtitle priority (task book §入口钉死):
     * paused warning > failed > locked > last sync time/rev > unset.
     */
    val syncBadge: StateFlow<SshSyncBadge> = combine(
        store.observeSyncState(),
        keyManager.lockState,
        store.observeWebdavConfig(),
        store.observeDevices(),
    ) { state, _, webdav, devices ->
        computeSyncBadge(
            state = state,
            unlocked = keyManager.isUnlocked(),
            webdav = webdav,
            devices = devices,
        )
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SshSyncBadge.Unset)
}

/**
 * Hub subtitle priority (task book §入口钉死):
 * paused warning > failed > locked > last sync time/rev > unset.
 */
internal fun computeSyncBadge(
    state: SshSyncStateEntity?,
    unlocked: Boolean,
    webdav: SshWebdavConfigEntity?,
    devices: List<SshDeviceEntity>,
): SshSyncBadge {
    val configured = state?.wrappedVmkPassphrase != null
    val paused = state?.pausedHeadRev != null
    val failed = webdav?.lastResult?.startsWith("failed") == true
    val locked = configured && !unlocked
    return when {
        paused -> SshSyncBadge.Paused
        failed -> SshSyncBadge.Failed
        !configured -> SshSyncBadge.Unset
        locked -> SshSyncBadge.Locked
        else -> {
            val self = devices.firstOrNull { it.isSelf == 1 }
            SshSyncBadge.Synced(
                time = self?.lastSeenAt ?: 0L,
                rev = state?.maxSeenRev ?: 0,
            )
        }
    }
}

@HiltViewModel
class HostListViewModel @Inject constructor(
    private val store: SshStore,
    private val connectionManager: SshConnectionManager,
) : ViewModel() {
    val hosts: StateFlow<List<SshHostEntity>> = store.observeHosts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val groups: StateFlow<List<SshGroupEntity>> = store.observeGroups()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val keyCount: StateFlow<Int> = store.observeKeys()
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Rows left over from before the process died (task book §进程死后恢复). */
    val restoredSessions: StateFlow<List<SessionUi>> = connectionManager.sessions
        .map { list -> list.filter { it.restored } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    suspend fun restoreSession(uuid: String) = connectionManager.restoreSession(uuid)

    suspend fun abandonSession(uuid: String) = connectionManager.abandonSession(uuid)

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
    private val connectionManager: SshConnectionManager,
    private val proxy: SshProxyContract,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    val hostUuid: String? = savedStateHandle.get<String>("hostUuid")?.takeIf { it.isNotBlank() }

    /** Current available nodes for the specific-node picker (definition identity). */
    fun nodes(): List<NodeRef> = proxy.nodes()

    private val _host = MutableStateFlow<SshHostEntity?>(null)
    val host: StateFlow<SshHostEntity?> = _host

    /** Draft survives navigating to the key vault and back. */
    private var formDraft: HostEditFormState? = null

    internal fun formState(host: SshHostEntity?): HostEditFormState =
        formDraft ?: HostEditFormState(HostForm.from(host)).also { formDraft = it }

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

    /** Drop the cached tmux/screen probe so the next connection probes again. */
    fun clearMultiplexerProbe() {
        hostUuid?.let { connectionManager.clearMultiplexerProbe(it) }
    }
}

@HiltViewModel
class KeyvaultViewModel @Inject constructor(
    private val store: SshStore,
) : ViewModel() {
    val keys: StateFlow<List<SshKeyEntity>> = store.observeKeys()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val hosts: StateFlow<List<SshHostEntity>> = store.observeHosts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    suspend fun generateKey(
        name: String,
        algorithm: com.justnpcx.starveil.feature.ssh.crypto.SshKeyAlgorithm =
            com.justnpcx.starveil.feature.ssh.crypto.SshKeyAlgorithm.ED25519,
    ): Result<String> = runCatching { store.createKey(name, algorithm) }

    suspend fun importKey(
        name: String,
        input: ByteArray,
        passphrase: String?,
    ): Result<KeyImportOutcome> = runCatching { store.importKey(name, input, passphrase) }

    suspend fun renameKey(uuid: String, name: String): Result<SaveOutcome> =
        runCatching { store.renameKey(uuid, name) }

    suspend fun setSyncOptIn(uuid: String, enabled: Boolean): Result<SaveOutcome> =
        runCatching { store.setSyncOptIn(uuid, enabled) }

    suspend fun deleteKey(uuid: String): Result<KeyDeleteOutcome> =
        runCatching { store.deleteKey(uuid) }

    suspend fun exportKey(
        key: SshKeyEntity,
        originalPassphrase: String?,
        exportPassphrase: String,
        authCipher: com.justnpcx.starveil.feature.ssh.crypto.KeyAuthCipher? = null,
    ): Result<String> = runCatching {
        store.exportPrivateKeyOpenSsh(key, originalPassphrase, exportPassphrase, authCipher)
    }

    fun keyMaterialRequiresAuth(key: SshKeyEntity): Boolean =
        store.keyMaterialRequiresAuth(key)

    fun newAuthCipher(key: SshKeyEntity, encrypt: Boolean): javax.crypto.Cipher? =
        store.newKeyAuthCipher(key, encrypt)

    suspend fun setRequireAuthEachConnect(
        uuid: String,
        enabled: Boolean,
        authCipher: com.justnpcx.starveil.feature.ssh.crypto.KeyAuthCipher?,
    ): Result<SaveOutcome> = runCatching {
        store.setRequireAuthEachConnect(uuid, enabled, authCipher)
    }
}

/** Resolves the terminal color scheme for help / keep-alive pages. */
@HiltViewModel
class TerminalThemeViewModel @Inject constructor(
    store: SshStore,
    prefsStore: TerminalPrefsStore,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val hostUuid: String? = savedStateHandle.get<String>("hostUuid")

    val scheme: StateFlow<String> = combine(
        hostUuid?.let { uuid ->
            store.observeHosts().map { list -> list.firstOrNull { it.uuid == uuid }?.colorScheme }
        } ?: flowOf(null),
        prefsStore.observe().map { it.colorScheme },
    ) { hostScheme, global -> hostScheme ?: global }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TerminalPrefsStore.DEFAULT_COLOR)
}

@HiltViewModel
class TerminalViewModel @Inject constructor(
    private val manager: SshConnectionManager,
    private val store: SshStore,
    private val prefsStore: TerminalPrefsStore,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    val hostUuid: String? = savedStateHandle.get<String>("hostUuid")

    val sessions: StateFlow<List<SessionUi>> = manager.sessions
    val interactions: StateFlow<Map<String, PendingInteraction>> = manager.interactions
    val rawOutput: SharedFlow<com.justnpcx.starveil.feature.ssh.session.RawOutput> = manager.rawOutput

    val host: StateFlow<SshHostEntity?> = (hostUuid?.let { uuid ->
        store.observeHosts().map { list -> list.firstOrNull { it.uuid == uuid } }
    } ?: flowOf(null)).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _prefs = MutableStateFlow(TerminalPrefs())
    val prefs: StateFlow<TerminalPrefs> = _prefs

    val snippets: StateFlow<List<SshSnippetEntity>> = store.observeSnippets()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _prefsLoaded = MutableStateFlow(false)
    val prefsLoaded: StateFlow<Boolean> = _prefsLoaded

    private val _osc52Copy = MutableSharedFlow<Osc52Copy>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val osc52Copy: SharedFlow<Osc52Copy> = _osc52Copy.asSharedFlow()

    private val emulators = mutableMapOf<String, TerminalEmulator>()

    /** Host-side hook that turns emulator keyboard output into session input. */
    @Volatile
    var keyboardInputHandler: ((String, ByteArray) -> Unit)? = null

    private val _limitError = MutableStateFlow<String?>(null)
    val limitError: StateFlow<String?> = _limitError

    /** Key-bar anchor (first visible key) and key order kept across settings visits. */
    var keybarAnchorKey: com.justnpcx.starveil.feature.ssh.ui.terminal.KeyId? = null
    var keybarPreviousIds: List<com.justnpcx.starveil.feature.ssh.ui.terminal.KeyId>? = null

    init {
        viewModelScope.launch { runCatching { store.seedBuiltins() } }
        viewModelScope.launch {
            prefsStore.observe().collect { prefs ->
                _prefs.value = prefs
                _prefsLoaded.value = true
            }
        }
        viewModelScope.launch {
            manager.rawOutput.collect { out ->
                val emulator = emulatorFor(out.sessionUuid)
                emulator.writeInput(out.bytes, 0, out.bytes.size)
            }
        }
    }

    /** Returns (creating on first use) the terminal emulator for a session. */
    fun emulatorFor(sessionUuid: String): TerminalEmulator {
        synchronized(emulators) {
            emulators[sessionUuid]?.let { return it }
            val emulator = TerminalEmulatorFactory.create(
                onKeyboardInput = { bytes ->
                    val handler = keyboardInputHandler
                    if (handler != null) {
                        handler(sessionUuid, bytes)
                    } else {
                        viewModelScope.launch { manager.sendInput(sessionUuid, bytes) }
                    }
                },
                onClipboardCopy = { data ->
                    _osc52Copy.tryEmit(Osc52Copy(sessionUuid, data))
                },
                onResize = { dims ->
                    viewModelScope.launch { manager.resize(sessionUuid, dims.columns, dims.rows) }
                },
                autoDetectUrls = true,
                boldAsBright = true,
                maxScrollbackLines = 10_000,
                suppressQueryResponses = true,
            )
            emulators[sessionUuid] = emulator
            return emulator
        }
    }

    fun savePrefs(next: TerminalPrefs) {
        viewModelScope.launch {
            prefsStore.write(next)
            _prefs.value = next
        }
    }

    fun updatePrefs(transform: (TerminalPrefs) -> TerminalPrefs) {
        savePrefs(transform(_prefs.value))
    }

    fun setGlobalFontSize(dp: Double?) {
        updatePrefs { it.copy(fontSizeDp = dp) }
    }

    fun setGlobalColorScheme(scheme: String) {
        updatePrefs { it.copy(colorScheme = scheme) }
    }

    fun setGlobalFontFamily(family: String) {
        updatePrefs { it.copy(fontFamily = family) }
    }

    fun setHostFontSize(hostUuid: String, dp: Double?) {
        val h = host.value
        viewModelScope.launch {
            store.updateHostDisplayPrefs(hostUuid, dp, h?.fontFamily, h?.colorScheme)
        }
    }

    fun setHostFontFamily(hostUuid: String, family: String?) {
        val h = host.value
        viewModelScope.launch {
            store.updateHostDisplayPrefs(hostUuid, h?.fontSizeDp, family, h?.colorScheme)
        }
    }

    fun setHostColorScheme(hostUuid: String, scheme: String?) {
        val h = host.value
        viewModelScope.launch {
            store.updateHostDisplayPrefs(hostUuid, h?.fontSizeDp, h?.fontFamily, scheme)
        }
    }

    fun setHostOsc52(hostUuid: String, enabled: Boolean) {
        viewModelScope.launch { store.setHostOsc52(hostUuid, enabled) }
    }

    fun sendInput(uuid: String, bytes: ByteArray) {
        if (bytes.isEmpty()) return
        viewModelScope.launch { manager.sendInput(uuid, bytes) }
    }

    fun connect() {
        val uuid = hostUuid ?: return
        viewModelScope.launch { manager.connect(uuid) }
    }

    fun newSession() {
        val uuid = hostUuid ?: return
        viewModelScope.launch {
            val result = manager.newSession(uuid)
            result.exceptionOrNull()?.let { e ->
                _limitError.value = e.message ?: "session-limit"
            }
        }
    }

    fun clearLimitError() {
        _limitError.value = null
    }

    fun switchSession(uuid: String) {
        viewModelScope.launch { manager.switchSession(uuid) }
    }

    fun restoreSession(uuid: String) {
        viewModelScope.launch { manager.restoreSession(uuid) }
    }

    fun abandonSession(uuid: String) {
        viewModelScope.launch { manager.abandonSession(uuid) }
    }

    fun showInteraction(uuid: String) = manager.showInteraction(uuid)

    fun dismissInteraction(uuid: String) = manager.dismissInteraction(uuid)

    fun resolveInteraction(
        uuid: String,
        response: com.justnpcx.starveil.feature.ssh.session.InteractionResponse,
    ) = manager.resolveInteraction(uuid, response)

    fun cancelReconnect(uuid: String) {
        viewModelScope.launch { manager.cancelReconnect(uuid) }
    }

    fun immediateReconnect(uuid: String) {
        viewModelScope.launch { manager.immediateReconnect(uuid) }
    }

    fun manualRetry(uuid: String) {
        viewModelScope.launch { manager.manualRetry(uuid) }
    }

    fun retrySession(uuid: String) {
        viewModelScope.launch { manager.retrySession(uuid) }
    }

    fun disconnectSession(uuid: String, reason: RetainReason = RetainReason.USER_DISCONNECT) {
        viewModelScope.launch { manager.disconnectSession(uuid, reason) }
    }

    fun endSession(uuid: String) {
        viewModelScope.launch { manager.endSession(uuid) }
    }

    fun sendLine(uuid: String, text: String) {
        viewModelScope.launch { manager.sendLine(uuid, text) }
    }

    fun saveSnippet(request: SnippetSaveRequest) {
        viewModelScope.launch { runCatching { store.saveSnippet(request) } }
    }

    fun setSnippetEnabled(uuid: String, enabled: Boolean) {
        viewModelScope.launch { runCatching { store.setSnippetEnabled(uuid, enabled) } }
    }

    fun deleteSnippet(uuid: String) {
        viewModelScope.launch { runCatching { store.deleteSnippet(uuid) } }
    }

    /** Sends a pre-encoded byte sequence from the key bar or an action menu. */
    fun sendKey(uuid: String, bytes: ByteArray) = sendInput(uuid, bytes)

    fun resize(uuid: String, cols: Int, rows: Int) {
        viewModelScope.launch { manager.resize(uuid, cols, rows) }
    }
}
