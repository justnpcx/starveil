package com.justnpcx.starveil.feature.ssh.session

import kotlinx.coroutines.cancel
import com.justnpcx.starveil.core.model.SshInEndpoint
import com.justnpcx.starveil.core.model.SshInSession
import com.justnpcx.starveil.core.model.SshKsMode
import com.justnpcx.starveil.core.model.SshProxyContract
import com.justnpcx.starveil.core.model.SshProxyState
import com.justnpcx.starveil.core.model.SshDialContract
import com.justnpcx.starveil.feature.ssh.connect.AuthFailure
import com.justnpcx.starveil.feature.ssh.connect.AuthPreflight
import com.justnpcx.starveil.feature.ssh.connect.AuthAttemptTracker
import com.justnpcx.starveil.feature.ssh.connect.BlockAction
import com.justnpcx.starveil.feature.ssh.connect.BlockReason
import com.justnpcx.starveil.feature.ssh.connect.HostAddressNormalizer
import com.justnpcx.starveil.feature.ssh.connect.HostKeyEvaluation
import com.justnpcx.starveil.feature.ssh.connect.HostKeyPin
import com.justnpcx.starveil.feature.ssh.connect.HostKeyTrust
import com.justnpcx.starveil.feature.ssh.connect.HardenedUpdateResult
import com.justnpcx.starveil.feature.ssh.connect.InteractionNeed
import com.justnpcx.starveil.feature.ssh.connect.JumpChain
import com.justnpcx.starveil.feature.ssh.connect.JumpResolution
import com.justnpcx.starveil.feature.ssh.connect.KbdAnswer
import com.justnpcx.starveil.feature.ssh.connect.KbdPrompt
import com.justnpcx.starveil.feature.ssh.connect.KbdRound
import com.justnpcx.starveil.feature.ssh.connect.KeyPreflight
import com.justnpcx.starveil.feature.ssh.connect.KeyboardInteractiveDriver
import com.justnpcx.starveil.feature.ssh.connect.KeepAliveConfig
import com.justnpcx.starveil.feature.ssh.connect.KeepAliveDecision
import com.justnpcx.starveil.feature.ssh.connect.KeepAliveOutcome
import com.justnpcx.starveil.feature.ssh.connect.KeepAliveTracker
import com.justnpcx.starveil.feature.ssh.connect.Multiplexer
import com.justnpcx.starveil.feature.ssh.connect.NodeResolution
import com.justnpcx.starveil.feature.ssh.connect.NodeResolver
import com.justnpcx.starveil.feature.ssh.connect.NodeRouteStatus
import com.justnpcx.starveil.feature.ssh.connect.MultiplexerPolicy
import com.justnpcx.starveil.feature.ssh.connect.MultiplexerProbeCache
import com.justnpcx.starveil.feature.ssh.connect.PassphraseCache
import com.justnpcx.starveil.feature.ssh.connect.ProbeResult
import com.justnpcx.starveil.feature.ssh.connect.ReconnectChangeReason
import com.justnpcx.starveil.feature.ssh.connect.ReconnectGuard
import com.justnpcx.starveil.feature.ssh.connect.ReconnectInteractionPolicy
import com.justnpcx.starveil.feature.ssh.connect.ReconnectMachine
import com.justnpcx.starveil.feature.ssh.connect.ReconnectState
import com.justnpcx.starveil.feature.ssh.connect.RouteDecision
import com.justnpcx.starveil.feature.ssh.connect.RoutePreflight
import com.justnpcx.starveil.feature.ssh.connect.RouteSnapshot
import com.justnpcx.starveil.feature.ssh.connect.SessionImpactPolicy
import com.justnpcx.starveil.feature.ssh.connect.SessionPasswordMemory
import com.justnpcx.starveil.feature.ssh.connect.SshAlgorithms
import com.justnpcx.starveil.feature.ssh.connect.SshAuthMethod
import com.justnpcx.starveil.feature.ssh.connect.SshDialException
import com.justnpcx.starveil.feature.ssh.connect.SshRoute
import com.justnpcx.starveil.feature.ssh.connect.SshSocketDialer
import com.justnpcx.starveil.feature.ssh.connect.SocketTransport
import com.justnpcx.starveil.feature.ssh.connect.SuspendReason
import com.justnpcx.starveil.feature.ssh.crypto.JcaKeyAuthCipher
import com.justnpcx.starveil.feature.ssh.crypto.KeyAuthCipher
import com.justnpcx.starveil.feature.ssh.crypto.SshKeyParser
import com.justnpcx.starveil.feature.ssh.data.SshForwardRuleEntity
import com.justnpcx.starveil.feature.ssh.data.SshHostEntity
import com.justnpcx.starveil.feature.ssh.data.SshKeyEntity
import com.justnpcx.starveil.feature.ssh.data.SshKnownHostEntity
import com.justnpcx.starveil.feature.ssh.data.SshSessionEntity
import com.justnpcx.starveil.feature.ssh.data.SshStore
import com.justnpcx.starveil.feature.ssh.sync.SshSyncSessionNotifier
import com.justnpcx.starveil.feature.ssh.data.SshValidationException
import com.justnpcx.starveil.feature.ssh.forward.ForwardErrors
import com.justnpcx.starveil.feature.ssh.forward.ForwardRuleStatus
import com.justnpcx.starveil.feature.ssh.forward.DynamicSocksForwarder
import com.justnpcx.starveil.feature.ssh.forward.ForwardRules
import com.justnpcx.starveil.feature.ssh.forward.ForwardRunState
import java.net.BindException
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.connectbot.sshlib.AuthHandler
import org.connectbot.sshlib.AuthPublicKey
import org.connectbot.sshlib.AuthResult
import org.connectbot.sshlib.ConnectResult
import org.connectbot.sshlib.HostKeyVerifier
import org.connectbot.sshlib.KeyFingerprint
import org.connectbot.sshlib.KeyboardInteractiveCallback
import org.connectbot.sshlib.PingResult
import org.connectbot.sshlib.PortForwarder
import org.connectbot.sshlib.PublicKey
import org.connectbot.sshlib.SshClient
import org.connectbot.sshlib.SshClientConfig
import org.connectbot.sshlib.SshKeys
import org.connectbot.sshlib.SshSigning
import org.connectbot.sshlib.SftpClient
import org.connectbot.sshlib.SftpResult
import org.connectbot.sshlib.SshSession
import org.connectbot.sshlib.transport.Transport
import org.connectbot.sshlib.transport.TransportFactory

/**
 * The single connection-layer owner for SSH sessions (task book B segment):
 * route preflight (fail-closed), socks5h/direct dial, host key trust,
 * four auth methods, keepalive, reconnect backoff/suspension, multiplexer
 * attach, local-only session rows and process-death restore.
 */
@Singleton
class SshConnectionManager @Inject constructor(
    private val store: SshStore,
    private val proxy: SshProxyContract,
    private val dial: SshDialContract,
    private val platform: SshSessionPlatform,
    private val sshInSession: SshInSession = SshInSession(),
) : SshSyncSessionNotifier {
    internal var clock: () -> Long = { System.currentTimeMillis() }
    internal var jitter: () -> Double = { Random.nextDouble() }
    internal var delayFn: suspend (Long) -> Unit = { delay(it) }
    internal var dialer: SshSocketDialer = SshSocketDialer()
    internal var keepAliveConfig: KeepAliveConfig = KeepAliveConfig()
    /** Test hook: override negotiated ciphers; production keeps the sshlib default list. */
    internal var encryptionAlgorithms: String? = null
    internal val passphraseCache: PassphraseCache = PassphraseCache()
    internal val probeCache: MultiplexerProbeCache = MultiplexerProbeCache()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val runtimes = ConcurrentHashMap<String, Runtime>()
    private val stateLock = Any()

    private val _sessions = MutableStateFlow<List<SessionUi>>(emptyList())
    val sessions: StateFlow<List<SessionUi>> = _sessions.asStateFlow()

    private val _interactions = MutableStateFlow<Map<String, PendingInteraction>>(emptyMap())
    val interactions: StateFlow<Map<String, PendingInteraction>> = _interactions.asStateFlow()

    private val _forwardStatuses = MutableStateFlow<Map<String, ForwardRuleStatus>>(emptyMap())
    val forwardStatuses: StateFlow<Map<String, ForwardRuleStatus>> = _forwardStatuses.asStateFlow()

    // Raw PTY bytes for the terminal emulator (the text outputBuffer above stays
    // for B-segment tests and notifications).
    private val _rawOutput = MutableSharedFlow<RawOutput>(
        extraBufferCapacity = 1024,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val rawOutput: SharedFlow<RawOutput> = _rawOutput.asSharedFlow()

    @Volatile
    private var restoredLoaded = false

    init {
        runCatching {
            SshKeys.ensureEd25519Support()
            // sshlib only supplies KeyFactory/KeyPairGenerator; Android 11 has
            // no Ed25519 Signature, so register Tink-backed Signature.Ed25519.
            com.justnpcx.starveil.feature.ssh.connect.SshEd25519.ensureProvider()
        }
        scope.launch { restoreFromDb() }
        scope.launch {
            proxy.ksMode.collectLatest { newMode ->
                for (rt in runtimes.values) {
                    if (rt.phase != SessionPhase.CONNECTED) continue
                    val route = rt.route
                    when (SessionImpactPolicy.onKsModeChanged(newMode, route)) {
                        com.justnpcx.starveil.feature.ssh.connect.ExistingSessionOutcome.DISCONNECT_RETAINED -> {
                            disconnectSessionInternal(rt, RetainReason.KS_ALWAYS_BLOCK)
                        }
                        com.justnpcx.starveil.feature.ssh.connect.ExistingSessionOutcome.SUSPEND_RECONNECT -> {
                            // Split/node sessions only care about proxy stop; KS change keeps them.
                        }
                        com.justnpcx.starveil.feature.ssh.connect.ExistingSessionOutcome.KEEP -> Unit
                    }
                }
            }
        }
        scope.launch {
            proxy.proxyState.collectLatest { state ->
                if (state != SshProxyState.Stopped) return@collectLatest
                val ks = proxy.ksMode.value
                for (rt in runtimes.values) {
                    if (rt.phase != SessionPhase.CONNECTED) continue
                    when (SessionImpactPolicy.onProxyStopped(ks, rt.route)) {
                        com.justnpcx.starveil.feature.ssh.connect.ExistingSessionOutcome.DISCONNECT_RETAINED ->
                            disconnectSessionInternal(rt, RetainReason.PROXY_STOPPED)
                        com.justnpcx.starveil.feature.ssh.connect.ExistingSessionOutcome.SUSPEND_RECONNECT ->
                            suspendProxyStopped(rt)
                        com.justnpcx.starveil.feature.ssh.connect.ExistingSessionOutcome.KEEP -> Unit
                    }
                }
            }
        }
        scope.launch {
            SshAppForeground.foreground.collectLatest { fg ->
                if (fg) {
                    // Returning from the background drops expired passphrase
                    // cache entries (15-minute tier); already-connected
                    // terminals are not re-verified.
                    passphraseCache.clearExpired()
                } else {
                    for (rt in runtimes.values) {
                        if (rt.phase == SessionPhase.CONNECTED) {
                            runCatching { touchLastActive(rt, force = true) }
                        }
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------- public API

    /**
     * Connect to a host from a user tap. Reuses an existing row for the host
     * (making it current) unless [newSession] is true; enforces the 8/4 caps.
     */
    suspend fun connect(hostUuid: String, newSession: Boolean = false): Result<String> {
        val host = store.host(hostUuid)
            ?: return Result.failure(SshValidationException("host", "missing"))
        if (!newSession) {
            val existing = runtimes.values
                .filter { it.hostUuid == hostUuid && !it.ended }
                .maxByOrNull { it.createdAt }
            if (existing != null) {
                switchSession(existing.uuid)
                // A process-death row waits for the user's restore action.
                if (!existing.restored && existing.loopJob?.isActive != true) {
                    startLoop(existing, userInitiated = true)
                }
                return Result.success(existing.uuid)
            }
        }
        val entity = try {
            store.createSession(host, clock())
        } catch (e: SshValidationException) {
            return Result.failure(e)
        }
        val rt = Runtime(entity, host)
        rt.username = host.username
        rt.authMethod = host.authMethod
        rt.hostName = host.name
        rt.hostAddress = host.address
        rt.routeSnapshot = RouteSnapshot.of(host)
        rt.route = rt.routeSnapshot.route
        // C-6: createSession clears is_current for the other rows in the DB,
        // so mirror that on the in-memory runtimes too; otherwise two sessions
        // claim "Current" and the terminal screen keeps showing the old one.
        for (r in runtimes.values) {
            r.isCurrent = false
            if (r.entity.isCurrent != 0) {
                r.entity = r.entity.copy(isCurrent = 0)
            }
        }
        runtimes[entity.uuid] = rt
        publishAll()
        startLoop(rt, userInitiated = true)
        return Result.success(entity.uuid)
    }

    /** "新开一个会话" from the session sheet. */
    suspend fun newSession(hostUuid: String): Result<String> = connect(hostUuid, newSession = true)

    /** Switch the current session without reconnecting anything. */
    suspend fun switchSession(uuid: String) {
        val rt = runtimes[uuid] ?: return
        store.setCurrentSession(uuid)
        for (r in runtimes.values) {
            r.isCurrent = r.uuid == uuid
            if (r.entity.isCurrent != (if (r.isCurrent) 1 else 0)) {
                r.entity = r.entity.copy(isCurrent = if (r.isCurrent) 1 else 0)
            }
        }
        publishAll()
    }

    /** Restore a process-death row (user tap on the recovery banner). */
    suspend fun restoreSession(uuid: String) {
        val rt = runtimes[uuid] ?: return
        if (!rt.restored) return
        rt.restored = false
        switchSession(uuid)
        startLoop(rt, userInitiated = true)
    }

    /** Abandon a restored row (delete it). */
    suspend fun abandonSession(uuid: String) {
        val rt = runtimes[uuid] ?: return
        rt.ended = true
        rt.loopJob?.cancel()
        closeConnection(rt)
        runCatching { store.deleteSession(uuid) }
        runtimes.remove(uuid)
        publishAll()
    }

    /** Show the pending dialog for a suspended session (only once per tap). */
    fun showInteraction(uuid: String) {
        val rt = runtimes[uuid] ?: return
        val pending = rt.pending ?: return
        rt.pending = pending.copy(visible = true)
        publish(rt)
        publishInteractions()
    }

    /**
     * Dismiss a dialog. On a suspended automatic reconnect the session stays
     * suspended (deferred is NOT completed); on an initial connect it aborts.
     */
    fun dismissInteraction(uuid: String) {
        val rt = runtimes[uuid] ?: return
        val pending = rt.pending ?: return
        if (rt.phase == SessionPhase.SUSPENDED && rt.established) {
            rt.pending = pending.copy(visible = false)
            publish(rt)
            publishInteractions()
        } else {
            resolveInteraction(uuid, InteractionResponse.Cancelled)
        }
    }

    /** Submit the dialog answer. */
    fun resolveInteraction(uuid: String, response: InteractionResponse) {
        val rt = runtimes[uuid] ?: return
        // Cancel/timeout/close on a suspended automatic reconnect keeps the
        // session suspended: no failure counted, no one-time code consumed.
        if (rt.phase == SessionPhase.SUSPENDED && rt.established && response is InteractionResponse.Cancelled) {
            rt.pending = rt.pending?.copy(visible = false)
            publish(rt)
            publishInteractions()
            return
        }
        val deferred = rt.pendingDeferred
        rt.pending = null
        rt.pendingDeferred = null
        rt.pendingInteractionVisible(false)
        publishInteractions()
        if (deferred != null && !deferred.isCompleted) deferred.complete(response)
        if (rt.loopJob?.isActive != true && rt.established && response is InteractionResponse.Confirm && response.value) {
            // Proxy-stop suspension cancelled the loop; a confirmed dialog resumes it.
            startLoop(rt, userInitiated = true)
        }
        publish(rt)
    }

    /** "取消重连": stop retry, keep the tmux task, row becomes retained. */
    suspend fun cancelReconnect(uuid: String) {
        val rt = runtimes[uuid] ?: return
        if (!rt.established) {
            abortInitial(rt)
            return
        }
        cancelReconnectInternal(rt)
    }

    /** "立即重连": skip the remaining backoff delay; tier unchanged. */
    suspend fun immediateReconnect(uuid: String) {
        val rt = runtimes[uuid] ?: return
        if (rt.phase != SessionPhase.RECONNECTING) return
        val now = clock()
        rt.reconnectState = ReconnectMachine.onImmediateReconnect(rt.reconnectState, now)
        rt.nextRetryAt = now
        rt.wakeSignal?.complete(Unit)
        runCatching {
            store.updateSessionState(
                uuid = rt.uuid,
                state = "reconnecting",
                reconnectAttempt = rt.reconnectAttempt,
                nextRetryAt = now,
            )
        }
        publish(rt)
    }

    /** "我确认无误，手动重试": reset the auth failure counter and dial now. */
    suspend fun manualRetry(uuid: String) {
        val rt = runtimes[uuid] ?: return
        rt.authTracker.manualRetry()
        rt.permanent = false
        rt.error = null
        rt.passwordMemory.clear()
        startLoop(rt, userInitiated = true)
    }

    /** Retry a failed initial connect / resume a retained session. */
    suspend fun retrySession(uuid: String) {
        val rt = runtimes[uuid] ?: return
        startLoop(rt, userInitiated = true)
    }

    /** Top-bar / menu disconnect: keep tmux, row becomes retained. */
    suspend fun disconnectSession(uuid: String, reason: RetainReason = RetainReason.USER_DISCONNECT) {
        val rt = runtimes[uuid] ?: return
        if (!rt.established && rt.phase == SessionPhase.CONNECTING) {
            abortInitial(rt)
            return
        }
        disconnectSessionInternal(rt, reason)
    }

    /**
     * End session with real semantics: tmux -> kill-session, screen -> quit,
     * no multiplexer -> disconnect only. Deletes the row.
     */
    suspend fun endSession(uuid: String) {
        val rt = runtimes[uuid] ?: return
        val mux = rt.multiplexer
        if (rt.phase == SessionPhase.CONNECTED && rt.channel != null && mux != null) {
            runCatching { endMultiplexerSession(rt, mux) }
        }
        rt.ended = true
        rt.closing = true
        rt.loopJob?.cancel()
        closeConnection(rt)
        runCatching { store.deleteSession(uuid) }
        runtimes.remove(uuid)
        publishAll()
    }

    /** "全部断开" from the FGS notification: disconnect all, keep rows/tmux. */
    suspend fun disconnectAll() {
        for (rt in runtimes.values.toList()) {
            if (rt.phase == SessionPhase.CONNECTED || rt.phase == SessionPhase.RECONNECTING || rt.phase == SessionPhase.CONNECTING || rt.phase == SessionPhase.SUSPENDED) {
                disconnectSessionInternal(rt, RetainReason.USER_DISCONNECT)
            }
        }
    }

    suspend fun sendInput(uuid: String, bytes: ByteArray) {
        if (bytes.isEmpty()) return
        val rt = runtimes[uuid] ?: return
        val wrote = rt.inputMutex.withLock {
            if (rt.phase != SessionPhase.CONNECTED) return@withLock false
            val channel = rt.channel ?: return@withLock false
            runCatching { channel.write(bytes) }
            true
        }
        if (wrote) touchLastActive(rt, force = false)
    }

    suspend fun sendLine(uuid: String, text: String) {
        sendInput(uuid, (text + "\n").toByteArray(Charsets.UTF_8))
    }

    suspend fun resize(uuid: String, cols: Int, rows: Int) {
        val rt = runtimes[uuid] ?: return
        runCatching { rt.channel?.resizeTerminal(cols, rows, 0, 0) }
    }

    /**
     * Opens an SFTP channel on the existing authenticated target connection
     * without re-authenticating (task book K segment). The channel is closed
     * with the session or via [closeSftp].
     */
    suspend fun openSftp(sessionUuid: String): SftpResult<SftpClient> {
        val rt = runtimes[sessionUuid] ?: return SftpResult.ProtocolError("session-not-found")
        if (rt.phase != SessionPhase.CONNECTED || rt.closing || rt.ended) {
            return SftpResult.ProtocolError("session-not-connected")
        }
        val client = rt.client ?: return SftpResult.ProtocolError("session-not-connected")
        val result = try {
            withContext(Dispatchers.IO) { client.openSftp() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SftpResult.IoError(e)
        }
        if (result is SftpResult.Success) {
            synchronized(rt.sftpClients) { rt.sftpClients.add(result.value) }
        }
        return result
    }

    /** Keeps the specialUse FGS alive while a foreground SFTP transfer runs. */
    fun ensureForegroundService() {
        runCatching { platform.startForegroundService() }
    }

    /** Closes an SFTP channel opened via [openSftp]. */
    fun closeSftp(sessionUuid: String, client: SftpClient) {
        runCatching { client.close() }
        runtimes[sessionUuid]?.let { rt ->
            synchronized(rt.sftpClients) { rt.sftpClients.remove(client) }
        }
    }

    fun clearMultiplexerProbe(hostUuid: String) {
        probeCache.clear(hostUuid)
    }

    /** Test hook: expose current pending response types without Compose. */
    internal fun runtimeForTest(uuid: String): Any? = runtimes[uuid]

    /** Test hook: publish a session row without dialling a real host. */
    internal fun seedSessionForTest(ui: SessionUi) {
        _sessions.value = _sessions.value.filterNot { it.uuid == ui.uuid } + ui
    }

    /** Test hook: attach a connected runtime with a fake shell channel. */
    internal fun attachChannelForTest(uuid: String, channel: SshSession) {
        val entity = SshSessionEntity(
            uuid = uuid,
            hostUuid = "test-host",
            tmuxName = "test",
            ordinal = 0,
            state = "connected",
            hostNameSnapshot = "test",
            hostAddressSnapshot = "127.0.0.1",
            routeSnapshot = "{}",
            createdAt = 0L,
            lastActiveAt = 0L,
        )
        val rt = Runtime(entity, null)
        rt.phase = SessionPhase.CONNECTED
        rt.channel = channel
        runtimes[uuid] = rt
    }

    /** Test hook: simulate a transport drop on a connected session. */
    internal suspend fun dropConnectionForTest(uuid: String) {
        val rt = runtimes[uuid] ?: return
        repeat(100) {
            val lost = rt.lostSignal
            if (lost != null) {
                lost.complete(Unit)
                return
            }
            if (rt.phase != SessionPhase.CONNECTED) return
            delay(10)
        }
    }

    /** Test hook: feed terminal output without a live channel (throttling tests). */
    internal suspend fun appendOutputForTest(uuid: String, text: String) {
        runtimes[uuid]?.let { appendOutput(it, text.toByteArray(Charsets.UTF_8)) }
    }

    /** Test hook: stop background collectors before the test database closes. */
    internal fun shutdownForTest() {
        scope.cancel()
    }

    internal suspend fun awaitRestoredForTest() {
        repeat(100) {
            if (restoredLoaded) return
            delayFn(10)
        }
    }

    // --------------------------------------------------------------- restore

    private suspend fun restoreFromDb() {
        val rows = runCatching { store.sessions() }.getOrDefault(emptyList())
        for (row in rows) {
            if (runtimes.containsKey(row.uuid)) continue
            val host = runCatching { store.host(row.hostUuid) }.getOrNull()
            val rt = Runtime(row, host)
            rt.hostName = row.hostNameSnapshot
            rt.hostAddress = row.hostAddressSnapshot
            rt.username = host?.username ?: ""
            rt.authMethod = host?.authMethod ?: "key"
            rt.routeSnapshot = RouteSnapshot.fromJson(row.routeSnapshot) ?: RouteSnapshot(SshRoute.DIRECT)
            rt.route = rt.routeSnapshot.route
            rt.restored = true
            rt.reconnectAttempt = row.reconnectAttempt
            rt.nextRetryAt = row.nextRetryAt
            rt.suspendReason = SuspendReason.fromStorage(row.suspendReason)
            rt.phase = when (row.state) {
                "connected", "reconnecting" -> SessionPhase.RESTORED
                "suspended" -> SessionPhase.SUSPENDED
                else -> SessionPhase.RETAINED
            }
            // putIfAbsent: a connect() racing with startup restore must keep
            // its live runtime; never overwrite it with a restored row.
            if (runtimes.putIfAbsent(row.uuid, rt) != null) continue
            publish(rt)
        }
        restoredLoaded = true
    }

    // ------------------------------------------------------------- core loop

    private fun startLoop(rt: Runtime, userInitiated: Boolean) {
        // C-6: every user-initiated loop (connect, restore, Retry, manual
        // retry) needs the keep-alive FGS; previously only connect() started
        // it, so a retry that succeeded ran without the notification/keepalive.
        if (userInitiated) platform.startForegroundService()
        rt.userInitiated = userInitiated
        rt.closing = false
        rt.ended = false
        rt.restored = false
        if (rt.phase == SessionPhase.FAILED || rt.phase == SessionPhase.RETAINED || rt.phase == SessionPhase.RESTORED || rt.phase == SessionPhase.SUSPENDED) {
            rt.phase = SessionPhase.CONNECTING
            rt.error = null
            rt.permanent = false
            rt.suspendReason = null
            rt.pending = null
            rt.pendingDeferred = null
        }
        rt.loopJob?.cancel()
        rt.loopJob = scope.launch { runLoop(rt) }
        publish(rt)
        publishInteractions()
    }

    private suspend fun runLoop(rt: Runtime) {
        try {
            runLoop@ while (kotlinx.coroutines.currentCoroutineContext().isActive && !rt.ended && !rt.closing) {
                // Backoff wait for reconnect attempts (skipped on the very first dial).
                if (rt.established && rt.phase == SessionPhase.RECONNECTING && rt.reconnectState.nextRetryAtMs != null) {
                    val delayMs = (rt.reconnectState.nextRetryAtMs!! - clock()).coerceAtLeast(0L)
                    waitForRetry(rt, delayMs)
                    rt.userInitiated = false
                    rt.reconnectState = rt.reconnectState.copy(nextRetryAtMs = null)
                    rt.nextRetryAt = null
                    persistState(rt, "reconnecting", reconnectAttempt = rt.reconnectAttempt, nextRetryAt = null)
                    publish(rt)
                }

                val host = store.host(rt.hostUuid)
                if (host == null) {
                    if (rt.syncDeletedHost) {
                        retainHostDeletedBySync(rt)
                        return
                    }
                    failPermanent(rt, SessionError.HostMissing)
                    return
                }
                rt.hostName = host.name
                rt.hostAddress = host.address
                rt.username = host.username
                rt.authMethod = host.authMethod
                // Resolve the jump chain before any dial: missing/deleted,
                // self/cycle, duplicate or >3 hops fail closed with zero dial.
                val jumpResolution = JumpChain.resolve(host, store.hosts())
                if (jumpResolution is JumpResolution.Blocked) {
                    rt.error = SessionError.JumpBlocked(
                        reason = jumpResolution.reason,
                        hopIndex = jumpResolution.hopIndex,
                        hopName = jumpResolution.hopName,
                        missingUuid = jumpResolution.missingUuid,
                    )
                    rt.phase = SessionPhase.FAILED
                    rt.step = null
                    rt.permanent = true
                    runCatching {
                        persistState(rt, "retained_disconnected", reconnectAttempt = 0, nextRetryAt = null)
                    }
                    publish(rt)
                    return
                }
                val jumpHops = (jumpResolution as JumpResolution.Ready).hops
                val routeHost = jumpHops.firstOrNull() ?: host
                val jumpChainUuids = jumpHops.map { it.uuid }
                val newRouteSnap = RouteSnapshot(
                    route = SshRoute.fromStorage(routeHost.route),
                    nodeName = routeHost.nodeName,
                    nodeServer = routeHost.nodeServer,
                    nodePort = routeHost.nodePort,
                    jumpChain = jumpChainUuids,
                )
                rt.routeSnapshot = newRouteSnap
                rt.route = newRouteSnap.route
                rt.jumpHostNames = jumpHops.map { it.name }
                rt.hopRoute = if (jumpHops.isNotEmpty()) {
                    RouteSnapshot(
                        route = SshRoute.fromStorage(routeHost.route),
                        nodeName = routeHost.nodeName,
                        nodeServer = routeHost.nodeServer,
                        nodePort = routeHost.nodePort,
                    )
                } else {
                    null
                }
                val ks = proxy.ksMode.value
                val proxyRunning = proxy.proxyState.value == SshProxyState.Running

                // Reconnect guard: route/node or KS changed since connection -> zero dial until confirmed.
                if (rt.established) {
                    val oldSnap = rt.connectedRouteSnapshot ?: newRouteSnap
                    val change = ReconnectGuard.diff(oldSnap, newRouteSnap, rt.lastKsMode, ks)
                    if (change != null) {
                        val need = if (ReconnectChangeReason.KS in change.reasons) {
                            InteractionNeed.KS_CHANGED
                        } else {
                            InteractionNeed.ROUTE_CHANGED
                        }
                        val resp = ask(rt, need) { id ->
                            InteractionRequest.RouteOrKsChanged(
                                id = id,
                                sessionUuid = rt.uuid,
                                hostName = host.name,
                                reasons = change.reasons,
                                oldRoute = oldSnap,
                                newRoute = newRouteSnap,
                                oldKs = rt.lastKsMode,
                                newKs = ks,
                            )
                        }
                        if (resp is InteractionResponse.Confirm && resp.value) {
                            rt.connectedRouteSnapshot = newRouteSnap
                            rt.lastKsMode = ks
                            runCatching { store.updateSessionRouteSnapshot(rt.uuid, newRouteSnap) }
                        } else {
                            cancelReconnectInternal(rt)
                            return
                        }
                    }
                }

                // Route preflight (18-cell matrix). For a node route the host's
                // stored definition must resolve uniquely against the current
                // node list and be present in the running kernel snapshot.
                setStep(rt, ConnectStep.PREFLIGHT)
                val nodeResolution = if (newRouteSnap.route == SshRoute.NODE) {
                    NodeResolver.resolve(routeHost.nodeName, routeHost.nodeServer, routeHost.nodePort, proxy.nodes())
                } else {
                    null
                }
                val nodeStatus = when (nodeResolution) {
                    is NodeResolution.Available ->
                        if (sshInSession.hasNodeInSnapshot(nodeResolution.node.definitionId)) {
                            NodeRouteStatus.READY
                        } else {
                            NodeRouteStatus.NEEDS_PROXY_RESTART
                        }
                    null -> NodeRouteStatus.UNSPECIFIED
                    else -> NodeRouteStatus.UNAVAILABLE
                }
                val decision = RoutePreflight.evaluate(
                    ksMode = ks,
                    proxyRunning = proxyRunning,
                    route = newRouteSnap.route,
                    address = routeHost.address,
                    evaluatedAt = clock(),
                    nodeStatus = nodeStatus,
                )
                if (decision is RouteDecision.Blocked) {
                    rt.error = SessionError.RouteBlocked(decision)
                    val need = when (decision.reason) {
                        BlockReason.ALWAYS_BLOCK_NO_DIRECT,
                        BlockReason.BLOCKED_NO_DIRECT,
                        -> InteractionNeed.KS_CHANGED

                        else -> InteractionNeed.ROUTE_CHANGED
                    }
                    val firstHopIndex = if (jumpHops.isNotEmpty()) 1 else null
                    val firstHopName = if (jumpHops.isNotEmpty()) routeHost.name else null
                    val resp = ask(rt, need) { id ->
                        InteractionRequest.RouteBlocked(
                            id = id,
                            sessionUuid = rt.uuid,
                            hostUuid = routeHost.uuid,
                            hostName = routeHost.name,
                            hostAddress = routeHost.address,
                            username = routeHost.username,
                            decision = decision,
                            route = newRouteSnap.route,
                            loginKind = routeHost.authMethod,
                            nodeName = routeHost.nodeName,
                            nodeServer = routeHost.nodeServer,
                            hopIndex = firstHopIndex,
                            hopName = firstHopName,
                        )
                    }
                    rt.error = null
                    if (resp is InteractionResponse.Block) {
                        when (resp.action) {
                            BlockAction.START_PROXY_AND_CONNECT -> {
                                proxy.requestStartProxy()
                                continue
                            }
                            BlockAction.RESTART_PROXY_AND_CONNECT -> {
                                // Rebuild the running kernel config so its node
                                // snapshot includes the newly added node.
                                if (!proxy.requestStartProxy()) {
                                    if (rt.established) cancelReconnectInternal(rt) else abortInitial(rt)
                                    return
                                }
                                continue
                            }
                            BlockAction.SWITCH_TO_SPLIT -> {
                                updateHostRoute(routeHost, "split")
                                continue
                            }
                            BlockAction.SWITCH_TO_DIRECT -> {
                                updateHostRoute(routeHost, "direct")
                                continue
                            }
                            BlockAction.CHANGE_NODE,
                            BlockAction.RETRY_LATER,
                            BlockAction.SWITCH_TO_ROUTE,
                            BlockAction.CANCEL,
                            -> {
                                if (rt.established) cancelReconnectInternal(rt) else abortInitial(rt)
                                return
                            }
                        }
                    }
                    if (rt.established) cancelReconnectInternal(rt) else abortInitial(rt)
                    return
                }
                val allowed = decision as RouteDecision.Allowed

                val hopsToConnect = jumpHops + host
                val hasJumps = jumpHops.isNotEmpty()
                var prevClient: SshClient? = null
                var baseTransport: SocketTransport? = null
                var targetClient: SshClient? = null
                for ((hopIdx, hopHost) in hopsToConnect.withIndex()) {
                    val hopNumber = if (hasJumps) hopIdx + 1 else null
                    val hopLabel = if (hasJumps) hopHost.name else null
                    // Normalise the address for known_host + socks5h / direct-tcpip.
                    val normalized = when (val n = HostAddressNormalizer.normalize(hopHost.address)) {
                        is HostAddressNormalizer.Result.Ok -> n.normalized
                        is HostAddressNormalizer.Result.Invalid -> {
                            closeConnection(rt)
                            failPermanent(
                                rt,
                                wrapHop(
                                    SessionError.AddressInvalid(n.reason),
                                    hopNumber,
                                    hopLabel,
                                    ConnectStep.PREFLIGHT,
                                ),
                            )
                            return
                        }
                    }

                    // Per-hop auth preflight + pre-dial interactions (zero dial
                    // while suspended). Each hop dialog names its hop.
                    val prep = prepareHopAuth(rt, hopHost, hopNumber, hopLabel)
                    val keyPreflight: KeyPreflight?
                    val passwordPlan: com.justnpcx.starveil.feature.ssh.connect.PasswordPlan
                    when (prep) {
                        is HopPrepResult.Blocked -> {
                            closeConnection(rt)
                            failPermanent(rt, prep.error)
                            return
                        }
                        HopPrepResult.Aborted -> {
                            closeConnection(rt)
                            if (rt.established) cancelReconnectInternal(rt) else abortInitial(rt)
                            return
                        }
                        is HopPrepResult.Ready -> {
                            keyPreflight = prep.keyPreflight
                            passwordPlan = prep.passwordPlan
                        }
                    }

                    val transportFactory: TransportFactory
                    if (hopIdx == 0) {
                        // TOCTOU: re-check KS/proxy/route immediately before TCP connect.
                        val currentKs = proxy.ksMode.value
                        val currentProxy = proxy.proxyState.value == SshProxyState.Running
                        val currentRouteHost = store.host(routeHost.uuid)
                        val currentRoute = currentRouteHost?.let { SshRoute.fromStorage(it.route) } ?: newRouteSnap.route
                        if (!RoutePreflight.stillValid(allowed, currentKs, currentProxy, currentRoute)) {
                            closeConnection(rt)
                            continue@runLoop
                        }
                        val allowedNodeId = (nodeResolution as? NodeResolution.Available)?.node?.definitionId
                        if (allowed.route == SshRoute.NODE) {
                            val recheck = currentRouteHost?.let {
                                NodeResolver.resolve(it.nodeName, it.nodeServer, it.nodePort, proxy.nodes())
                            } as? NodeResolution.Available
                            if (recheck == null ||
                                recheck.node.definitionId != allowedNodeId ||
                                !sshInSession.hasNodeInSnapshot(recheck.node.definitionId)
                            ) {
                                closeConnection(rt)
                                continue@runLoop
                            }
                        }
                        // Dial first hop. Node intent uses the ssh-node-<hash>
                        // username from the running snapshot; split uses ssh-split.
                        setStep(rt, ConnectStep.DIAL)
                        val endpoint: SshInEndpoint? = if (allowed.route == SshRoute.NODE) {
                            allowedNodeId?.let { sshInSession.endpointForNode(it) }
                        } else {
                            dial.sshInEndpoint()
                        }
                        val socket = try {
                            dialer.dial(allowed, normalized, hopHost.port, endpoint) { s -> proxy.protectSocket(s) }
                        } catch (e: SshDialException) {
                            closeConnection(rt)
                            handleDialFailure(rt, e, hopNumber, hopLabel)
                            if (!rt.established || rt.phase == SessionPhase.FAILED) return
                            continue@runLoop
                        }
                        val transport = SocketTransport(socket)
                        baseTransport = transport
                        rt.transports.add(transport)
                        transportFactory = TransportFactory { transport }
                    } else {
                        // Later hops (and the target behind them) run inside the
                        // previous hop's tunnel via direct-tcpip; no device route.
                        setStep(rt, ConnectStep.DIAL)
                        val parent = prevClient!!
                        transportFactory = try {
                            parent.openDirectTcpipTransport(hopHost.address.trim(), hopHost.port)
                                ?: throw java.io.IOException("jump-channel-null")
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            closeConnection(rt)
                            val err = wrapHop(
                                SessionError.Protocol("jump-channel-failed"),
                                hopNumber,
                                hopLabel,
                                ConnectStep.DIAL,
                            )
                            if (rt.established) {
                                handleReconnectFailure(rt, err, permanent = false)
                                if (rt.phase == SessionPhase.FAILED) return
                                continue@runLoop
                            } else {
                                failInitial(rt, err)
                                return
                            }
                        }
                    }

                    val verifier = ManagerHostKeyVerifier(rt, hopHost, normalized, hopNumber, hopLabel)
                    val client = SshClient(
                        SshClientConfig {
                            this.host = normalized
                            this.port = hopHost.port
                            hostKeyVerifier = verifier
                            this.transportFactory = transportFactory
                            hostKeyAlgorithms = SshAlgorithms.HOST_KEY_ALGORITHMS
                            this@SshConnectionManager.encryptionAlgorithms?.let { encryptionAlgorithms = it }
                            obscureKeystrokeTimingIntervalMs = 0
                        },
                    )
                    rt.clients.add(client)
                    rt.client = client
                    rt.hostKeyMismatch = null
                    setStep(rt, ConnectStep.HOST_KEY)
                    val connectResult = try {
                        client.connect()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        ConnectResult.TransportError(e)
                    }
                    if (connectResult !is ConnectResult.Success) {
                        closeConnection(rt)
                        if (connectResult is ConnectResult.HostKeyRejected) {
                            val mismatch = rt.hostKeyMismatch
                            if (mismatch != null) {
                                failPermanent(
                                    rt,
                                    wrapHop(
                                        SessionError.Fingerprint(mismatch.first, mismatch.second),
                                        hopNumber,
                                        hopLabel,
                                        ConnectStep.HOST_KEY,
                                    ),
                                )
                            } else {
                                // Cancelled host key dialog: initial aborts, reconnect stays suspended.
                                if (!rt.established) abortInitial(rt)
                            }
                            return
                        }
                        val failStep = if (hopIdx > 0 && connectResult is ConnectResult.TransportError) {
                            ConnectStep.DIAL
                        } else {
                            ConnectStep.HOST_KEY
                        }
                        val mapped = wrapHop(
                            mapConnectError(connectResult),
                            hopNumber,
                            hopLabel,
                            failStep,
                        )
                        if (rt.established) {
                            handleReconnectFailure(rt, mapped, permanent = isPermanentError(mapped))
                            if (rt.phase == SessionPhase.FAILED) return
                            continue@runLoop
                        } else {
                            failInitial(rt, mapped)
                            return
                        }
                    }

                    // Authenticate this hop (per-hop host key already verified).
                    setStep(rt, ConnectStep.AUTH)
                    val authOutcome = performAuth(rt, hopHost, keyPreflight, passwordPlan, client, hopNumber, hopLabel)
                    rt.attemptPassphrase = null
                    rt.attemptAuthCipher = null
                    when (authOutcome) {
                        AuthOutcome.Success -> {
                            rt.authTracker.recordSuccess()
                            rt.passwordMemory.clear(hopHost.uuid)
                        }
                        AuthOutcome.Aborted -> {
                            closeConnection(rt)
                            if (rt.established) cancelReconnectInternal(rt) else abortInitial(rt)
                            return
                        }
                        is AuthOutcome.Failure -> {
                            closeConnection(rt)
                            rt.authTracker.recordFailure()
                            val error = wrapHop(
                                SessionError.Auth(authOutcome.failure),
                                hopNumber,
                                hopLabel,
                                ConnectStep.AUTH,
                            )
                            if (rt.authTracker.isStopped()) {
                                failPermanent(rt, error)
                                return
                            }
                            if (rt.established) {
                                handleReconnectFailure(rt, error, permanent = false)
                                if (rt.phase == SessionPhase.FAILED) return
                                continue@runLoop
                            } else {
                                failInitial(rt, error)
                                return
                            }
                        }
                    }
                    prevClient = client
                    if (hopIdx == hopsToConnect.lastIndex) targetClient = client
                }
                val client = targetClient!!
                rt.client = client
                rt.transport = baseTransport

                // Shell first, then multiplexer probe on an exec channel.
                // sshlib 0.4.0 cannot open a new session channel after a closed
                // exec channel on the same connection, so the probe runs while
                // the shell channel is alive (proven by the S0 spike).
                setStep(rt, ConnectStep.SESSION_RESTORE)
                val channel = try {
                    openShell(client)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
                if (channel == null) {
                    closeConnection(rt)
                    val error = SessionError.Protocol("shell-open-failed")
                    if (rt.established) {
                        handleReconnectFailure(rt, error, permanent = true)
                        if (rt.phase == SessionPhase.FAILED) return
                        continue
                    } else {
                        failInitial(rt, error)
                        return
                    }
                }
                rt.channel = channel
                // Probe on the shell channel (no exec channel): sshlib 0.4.0's
                // multi-channel lifecycle is unreliable when a channel is closed
                // while another stays open. Probe output is consumed and dropped.
                val mux = probeMultiplexer(rt, host, channel)
                rt.multiplexer = mux
                rt.banner = if (mux == Multiplexer.NONE && host.tmuxEnabled != 0) {
                    SessionBanner.NoMultiplexer
                } else {
                    null
                }
                val command = if (host.tmuxEnabled != 0) {
                    MultiplexerPolicy.attachCommand(mux, rt.entity.tmuxName, host.tmuxExclusive != 0)
                } else {
                    null
                }
                rt.attachCommand = command
                if (command != null) {
                    rt.inputMutex.withLock {
                        runCatching { channel.write((command + "\n").toByteArray(Charsets.UTF_8)) }
                    }
                }
                rt.established = true
                rt.userInitiated = false
                rt.reconnectState = ReconnectMachine.onConnected(rt.reconnectState)
                rt.reconnectAttempt = 0
                rt.nextRetryAt = null
                rt.lastKsMode = ks
                rt.connectedRouteSnapshot = newRouteSnap
                rt.phase = SessionPhase.CONNECTED
                rt.step = null
                rt.error = null
                rt.permanent = false
                rt.suspendReason = null
                rt.lastActiveWriteAt = clock()
                persistState(rt, "connected", reconnectAttempt = 0, nextRetryAt = null, lastActiveAt = clock())
                runCatching { store.touchLastConnected(host.uuid, clock()) }
                publish(rt)
                runCatching { startForwarding(rt, client) }

                monitorConnected(rt, client, channel, baseTransport!!)
                closeConnection(rt)
                if (rt.closing || rt.ended) return
                if (rt.syncDeletedHost) {
                    retainHostDeletedBySync(rt)
                    return
                }

                // Connection dropped: reconnect with backoff.
                val now = clock()
                rt.phase = SessionPhase.RECONNECTING
                rt.userInitiated = false
                rt.step = null
                rt.reconnectState = ReconnectMachine.onDialFailed(
                    ReconnectState(attempt = 0),
                    now,
                    jitter(),
                )
                rt.reconnectAttempt = rt.reconnectState.attempt
                rt.nextRetryAt = rt.reconnectState.nextRetryAtMs
                persistState(
                    rt,
                    "reconnecting",
                    reconnectAttempt = rt.reconnectAttempt,
                    nextRetryAt = rt.nextRetryAt,
                    lastActiveAt = now,
                )
                publish(rt)
            }
        } catch (e: CancellationException) {
            // Intentional cancel/end/disconnect.
        } finally {
            withContext(NonCancellable) { cleanupRuntime(rt) }
        }
    }

    private suspend fun monitorConnected(
        rt: Runtime,
        client: SshClient,
        channel: SshSession,
        transport: Transport,
    ) {
        val lost = CompletableDeferred<Unit>()
        rt.lostSignal = lost
        startKeepAlive(rt, client, transport, lost)
        val outJob = scope.launch {
            while (true) {
                val r = channel.stdout.receiveCatching()
                if (r.isClosed) break
                val chunk = r.getOrNull() ?: break
                appendOutput(rt, chunk)
            }
            if (!rt.closing && rt.channel === channel) lost.complete(Unit)
        }
        val errJob = scope.launch {
            while (true) {
                val r = channel.stderr.receiveCatching()
                if (r.isClosed) break
                val chunk = r.getOrNull() ?: break
                appendOutput(rt, chunk)
            }
        }
        val discJob = scope.launch {
            runCatching {
                client.disconnectedFlow.first()
                if (!rt.closing && rt.client === client) lost.complete(Unit)
            }
        }
        try {
            lost.await()
        } finally {
            outJob.cancel()
            errJob.cancel()
            discJob.cancel()
            rt.lostSignal = null
        }
    }

    private fun startKeepAlive(
        rt: Runtime,
        client: SshClient,
        transport: Transport,
        lost: CompletableDeferred<Unit>,
    ) {
        rt.keepAliveJob?.cancel()
        rt.keepAliveJob = scope.launch {
            val tracker = KeepAliveTracker(
                config = keepAliveConfig,
                fallbackAlive = { transport.isConnected && client.isAuthenticated },
            )
            while (isActive && !rt.closing && rt.client === client) {
                val interval = keepAliveConfig.intervalMs(SshAppForeground.foreground.value)
                delay(interval)
                if (rt.closing || rt.client !== client) break
                val outcome = when (val ping = runCatching { client.ping() }.getOrNull()) {
                    is PingResult.Success -> KeepAliveOutcome.ALIVE
                    is PingResult.NotSupported -> KeepAliveOutcome.NOT_SUPPORTED
                    else -> KeepAliveOutcome.FAILED
                }
                if (tracker.onResult(outcome) == KeepAliveDecision.DEAD) {
                    if (!rt.closing) lost.complete(Unit)
                    break
                }
            }
        }
    }

    private suspend fun waitForRetry(rt: Runtime, delayMs: Long) {
        val wake = CompletableDeferred<Unit>()
        rt.wakeSignal = wake
        try {
            coroutineScope {
                val timer = launch {
                    delayFn(delayMs)
                    wake.complete(Unit)
                }
                wake.await()
                timer.cancel()
            }
        } finally {
            rt.wakeSignal = null
        }
        platform.awaitNetworkAvailable()
    }

    // ------------------------------------------------------------------ auth

    private suspend fun obtainPassphrase(
        rt: Runtime,
        key: SshKeyEntity,
        hopIndex: Int? = null,
        hopName: String? = null,
    ): String? {
        val authCipher = rt.attemptAuthCipher?.let { JcaKeyAuthCipher(it, encrypt = false) }
        var wrong = false
        while (true) {
            val cached = passphraseCache.get(key.uuid)
            val candidate: String
            var tier: com.justnpcx.starveil.feature.ssh.connect.PassphraseCacheTier? = null
            if (cached != null) {
                candidate = cached
            } else {
                val resp = ask(rt, InteractionNeed.PASSPHRASE_UNLOCK) { id ->
                    InteractionRequest.PassphraseUnlock(
                        id = id,
                        sessionUuid = rt.uuid,
                        keyName = key.name,
                        algorithm = key.algorithm,
                        wrongPassphrase = wrong,
                        hopIndex = hopIndex,
                        hopName = hopName,
                    )
                }
                if (resp !is InteractionResponse.Passphrase) return null
                candidate = resp.value
                tier = resp.tier
            }
            val pem = runCatching { store.decryptPrivateKeyPem(key, authCipher) }.getOrNull() ?: return null
            val ok = runCatching {
                SshKeys.ensureEd25519Support()
                SshKeyParser.decodeKeyPair(pem.toByteArray(Charsets.UTF_8), candidate)
            }.isSuccess
            if (!ok) {
                if (cached != null) passphraseCache.remove(key.uuid)
                wrong = true
                continue
            }
            if (tier != null) passphraseCache.put(key.uuid, candidate, tier)
            return candidate
        }
    }

    private suspend fun performAuth(
        rt: Runtime,
        host: SshHostEntity,
        keyPreflight: KeyPreflight?,
        passwordPlan: com.justnpcx.starveil.feature.ssh.connect.PasswordPlan,
        client: SshClient,
        hopIndex: Int? = null,
        hopName: String? = null,
    ): AuthOutcome {
        return when (SshAuthMethod.fromStorage(host.authMethod)) {
            SshAuthMethod.KEY -> {
                val key = (keyPreflight as? KeyPreflight.Ok)?.key
                    ?: return AuthOutcome.Failure(AuthFailure.ServerRejected)
                val authCipher: KeyAuthCipher? = rt.attemptAuthCipher?.let {
                    JcaKeyAuthCipher(it, encrypt = false)
                }
                val pem = runCatching { store.decryptPrivateKeyPem(key, authCipher) }.getOrNull()
                    ?: return AuthOutcome.Failure(AuthFailure.ServerRejected)
                val passphrase = if (key.privateEncrypted != 0) rt.attemptPassphrase else null
                // Decode with the local parser and sign with the JCA KeyPair:
                // sshlib's private-key readers reference the Java 9
                // BigInteger(int, byte[], int, int) constructor for ECDSA and
                // the API 33 EdECPrivateKey interface for Ed25519 PKCS#8, both
                // missing on Android 11.
                val keyPair = try {
                    SshKeyParser.decodeKeyPair(
                        pem.toByteArray(Charsets.UTF_8),
                        passphrase,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (passphrase != null) {
                        return AuthOutcome.Failure(AuthFailure.PrivateKeyPassphraseWrong)
                    }
                    return AuthOutcome.Failure(AuthFailure.ServerRejected)
                }
                val result = try {
                    client.authenticate(host.username, KeyPairAuthHandler(keyPair, key.publicKey))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AuthResult.Error(e.message ?: "error", e)
                }
                mapPublicKeyResult(key, result, passphrase != null)
            }

            SshAuthMethod.PASSWORD, SshAuthMethod.PASSWORD_2FA -> {
                val method = SshAuthMethod.fromStorage(host.authMethod)
                var password = rt.passwordMemory.peek(host.uuid)
                if (password == null && passwordPlan.canAutoUseStored) {
                    password = store.decryptPassword(host)
                }
                if (password == null) {
                    val resp = ask(rt, InteractionNeed.MANUAL_PASSWORD) { id ->
                        InteractionRequest.ManualPassword(
                            id = id,
                            sessionUuid = rt.uuid,
                            hostName = host.name,
                            username = host.username,
                            reason = passwordPlan.manualReason,
                            hopIndex = hopIndex,
                            hopName = hopName,
                        )
                    }
                    if (resp !is InteractionResponse.Password || resp.value.isEmpty()) {
                        return AuthOutcome.Aborted
                    }
                    password = resp.value
                    rt.passwordMemory.set(host.uuid, password)
                }
                var result = try {
                    client.authenticatePassword(host.username, password)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AuthResult.Error(e.message ?: "error", e)
                }
                if (method == SshAuthMethod.PASSWORD_2FA && result !is AuthResult.Success) {
                    when (val kbd = runKeyboardInteractive(rt, host, client, hopIndex, hopName)) {
                        is AuthOutcome.Aborted -> return AuthOutcome.Aborted
                        is AuthOutcome.Failure -> return kbd
                        AuthOutcome.Success -> result = AuthResult.Success
                    }
                }
                // Stale local password rejected: manual dialog, never overwrite ciphertext/secret_rev.
                if (result !is AuthResult.Success && passwordPlan.canAutoUseStored && passwordPlan.localStale) {
                    val reason = AuthPreflight.manualReasonAfterRejection(passwordPlan)
                    val resp = ask(rt, InteractionNeed.MANUAL_PASSWORD) { id ->
                        InteractionRequest.ManualPassword(
                            id = id,
                            sessionUuid = rt.uuid,
                            hostName = host.name,
                            username = host.username,
                            reason = reason,
                            wrongPassword = true,
                            hopIndex = hopIndex,
                            hopName = hopName,
                        )
                    }
                    if (resp !is InteractionResponse.Password || resp.value.isEmpty()) {
                        rt.passwordMemory.clear(host.uuid)
                        return AuthOutcome.Aborted
                    }
                    rt.passwordMemory.set(host.uuid, resp.value)
                    result = try {
                        client.authenticatePassword(host.username, resp.value)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        AuthResult.Error(e.message ?: "error", e)
                    }
                    if (method == SshAuthMethod.PASSWORD_2FA && result !is AuthResult.Success) {
                        when (val kbd = runKeyboardInteractive(rt, host, client, hopIndex, hopName)) {
                            is AuthOutcome.Aborted -> {
                                rt.passwordMemory.clear(host.uuid)
                                return AuthOutcome.Aborted
                            }
                            is AuthOutcome.Failure -> {
                                rt.passwordMemory.clear(host.uuid)
                                return kbd
                            }
                            AuthOutcome.Success -> result = AuthResult.Success
                        }
                    }
                }
                // Manual passwords are session-only and cleared after the attempt.
                if (!passwordPlan.canAutoUseStored) rt.passwordMemory.clear(host.uuid)
                mapPasswordResult(result)
            }
        }
    }

    private suspend fun runKeyboardInteractive(
        rt: Runtime,
        host: SshHostEntity,
        client: SshClient,
        hopIndex: Int? = null,
        hopName: String? = null,
    ): AuthOutcome {
        val driver = KeyboardInteractiveDriver { round ->
            val resp = ask(rt, InteractionNeed.KEYBOARD_INTERACTIVE) { id ->
                InteractionRequest.KeyboardInteractive(
                    id = id,
                    sessionUuid = rt.uuid,
                    hostName = host.name,
                    round = round,
                    hopIndex = hopIndex,
                    hopName = hopName,
                )
            }
            when (resp) {
                is InteractionResponse.Kbd -> resp.answer
                else -> KbdAnswer.Cancelled
            }
        }
        var cancelled = false
        val result = try {
            client.authenticateKeyboardInteractive(
                host.username,
                object : KeyboardInteractiveCallback {
                    override suspend fun onInfoRequest(
                        name: String,
                        instruction: String,
                        promptList: List<KeyboardInteractiveCallback.Prompt>,
                        respond: suspend (List<String>) -> Unit,
                    ) {
                        val round = KbdRound(
                            name = name,
                            instruction = instruction,
                            prompts = promptList.map { KbdPrompt(it.text, it.echo) },
                        )
                        val answers = driver.onRound(round)
                        if (answers == null) {
                            cancelled = true
                            // Do not replay any answer; close the auth attempt.
                            runCatching { respond(emptyList()) }
                            throw CancellationException("kbd-cancelled")
                        }
                        respond(answers)
                    }
                },
            )
        } catch (e: CancellationException) {
            if (cancelled) return AuthOutcome.Aborted
            throw e
        } catch (e: Exception) {
            AuthResult.Error(e.message ?: "error", e)
        }
        // sshlib converts a callback exception into AuthResult.Error; a user
        // cancel is not an auth failure and must not count toward fail2ban.
        if (cancelled) return AuthOutcome.Aborted
        return when (result) {
            is AuthResult.Success -> AuthOutcome.Success
            is AuthResult.Failure -> AuthOutcome.Failure(AuthFailure.ServerRejected)
            is AuthResult.Error -> AuthOutcome.Failure(AuthFailure.ServerRejected)
            else -> AuthOutcome.Failure(AuthFailure.ServerRejected)
        }
    }

    private fun mapPublicKeyResult(
        key: SshKeyEntity,
        result: AuthResult,
        passphraseUsed: Boolean,
    ): AuthOutcome = when (result) {
        is AuthResult.Success -> AuthOutcome.Success
        is AuthResult.Failure -> {
            // sshlib negotiates rsa-sha2-512/256 only (hostKeyAlgorithms has no
            // ssh-rsa). A Failure(publickey) for an RSA key with only the
            // publickey method left is the SHA-1-only / no-sha2 case: report
            // it explicitly and never downgrade.
            if (key.algorithm.equals("rsa", ignoreCase = true) &&
                result.allowedMethods == setOf("publickey")
            ) {
                AuthOutcome.Failure(AuthFailure.RsaSha1Only)
            } else {
                AuthOutcome.Failure(AuthFailure.ServerRejected)
            }
        }
        is AuthResult.Error -> {
            if (passphraseUsed) {
                AuthOutcome.Failure(AuthFailure.PrivateKeyPassphraseWrong)
            } else {
                AuthOutcome.Failure(AuthFailure.ServerRejected)
            }
        }
        else -> AuthOutcome.Failure(AuthFailure.ServerRejected)
    }

    private fun mapPasswordResult(result: AuthResult): AuthOutcome = when (result) {
        is AuthResult.Success -> AuthOutcome.Success
        is AuthResult.Failure -> AuthOutcome.Failure(AuthFailure.ServerRejected)
        is AuthResult.Error -> AuthOutcome.Failure(AuthFailure.ServerRejected)
        else -> AuthOutcome.Failure(AuthFailure.ServerRejected)
    }

    // ----------------------------------------------------------- host key

    private inner class ManagerHostKeyVerifier(
        private val rt: Runtime,
        private val host: SshHostEntity,
        private val normalizedAddress: String,
        private val hopIndex: Int? = null,
        private val hopName: String? = null,
    ) : HostKeyVerifier {
        override suspend fun verify(key: PublicKey): Boolean {
            val algorithm = HostKeyTrust.normalizeAlgorithm(key.type)
            val fingerprint = KeyFingerprint.sha256(key.encoded)
            val pins = store.knownHosts(normalizedAddress)
                .filter { it.port == host.port }
                .map { it.toPin() }
            return when (
                val evaluation = HostKeyTrust.evaluate(
                    pins = pins,
                    address = normalizedAddress,
                    port = host.port,
                    algorithm = algorithm,
                    fingerprint = fingerprint,
                )
            ) {
                is HostKeyEvaluation.Trusted -> true

                is HostKeyEvaluation.SyncConfirm -> {
                    val resp = ask(rt, InteractionNeed.HOST_KEY_SYNC_CONFIRM) { id ->
                        InteractionRequest.HostKeySyncConfirm(
                            id = id,
                            sessionUuid = rt.uuid,
                            hostName = host.name,
                            address = normalizedAddress,
                            port = host.port,
                            algorithm = algorithm,
                            fingerprint = fingerprint,
                            sourceDeviceName = evaluation.sourceDeviceName,
                            trustedAt = evaluation.trustedAt,
                            hopIndex = hopIndex,
                            hopName = hopName,
                        )
                    }
                    if (resp is InteractionResponse.Confirm && resp.value) {
                        store.confirmKnownHostSync(evaluation.pin.uuid, clock())
                        true
                    } else {
                        false
                    }
                }

                is HostKeyEvaluation.FirstUse -> {
                    val resp = ask(rt, InteractionNeed.HOST_KEY_FIRST_USE) { id ->
                        InteractionRequest.HostKeyFirstUse(
                            id = id,
                            sessionUuid = rt.uuid,
                            hostName = host.name,
                            address = normalizedAddress,
                            port = host.port,
                            algorithm = algorithm,
                            fingerprint = fingerprint,
                            weakAlgorithm = evaluation.weakAlgorithm,
                            algorithmChanged = evaluation.algorithmChanged,
                            previousAlgorithms = evaluation.previousAlgorithms,
                            hopIndex = hopIndex,
                            hopName = hopName,
                        )
                    }
                    if (resp is InteractionResponse.Confirm && resp.value) {
                        store.upsertKnownHostPin(
                            address = normalizedAddress,
                            port = host.port,
                            algorithm = algorithm,
                            fingerprint = fingerprint,
                            trustSource = "local",
                            trustedAt = clock(),
                        )
                        true
                    } else {
                        false
                    }
                }

                is HostKeyEvaluation.Mismatch -> {
                    rt.hostKeyMismatch = evaluation.pin to evaluation.presentedFingerprint
                    val history = store.knownHostHistory(evaluation.pin.uuid)
                    val resp = ask(rt, InteractionNeed.HOST_KEY_MISMATCH) { id ->
                        InteractionRequest.HostKeyMismatch(
                            id = id,
                            sessionUuid = rt.uuid,
                            hostName = host.name,
                            address = normalizedAddress,
                            port = host.port,
                            algorithm = algorithm,
                            oldPin = evaluation.pin,
                            presentedFingerprint = fingerprint,
                            history = history,
                            hopIndex = hopIndex,
                            hopName = hopName,
                        )
                    }
                    when (resp) {
                        is InteractionResponse.HostKeyUpdate -> {
                            val applied = HostKeyTrust.applyUpdate(
                                pin = evaluation.pin,
                                newFingerprint = fingerprint,
                                externalVerified = resp.externalVerified,
                                lastFourInput = resp.lastFour,
                                credentialVerified = resp.credentialVerified,
                                now = clock(),
                            )
                            if (applied is HardenedUpdateResult.Applied) {
                                store.upsertKnownHostPin(
                                    address = normalizedAddress,
                                    port = host.port,
                                    algorithm = algorithm,
                                    fingerprint = fingerprint,
                                    trustSource = "local",
                                    trustedAt = clock(),
                                    historyReason = applied.reason,
                                )
                                rt.hostKeyMismatch = null
                                true
                            } else {
                                false
                            }
                        }

                        is InteractionResponse.HostKeyRollback -> {
                            val applied = HostKeyTrust.applyRollback(
                                pin = evaluation.pin,
                                targetFingerprint = resp.targetFingerprint,
                                externalVerified = resp.externalVerified,
                                lastFourInput = resp.lastFour,
                                credentialVerified = resp.credentialVerified,
                                now = clock(),
                            )
                            if (applied is HardenedUpdateResult.Applied) {
                                store.upsertKnownHostPin(
                                    address = normalizedAddress,
                                    port = host.port,
                                    algorithm = algorithm,
                                    fingerprint = resp.targetFingerprint,
                                    trustSource = "local",
                                    trustedAt = clock(),
                                    historyReason = applied.reason,
                                )
                                rt.hostKeyMismatch = null
                                true
                            } else {
                                false
                            }
                        }

                        else -> false
                    }
                }
            }
        }
    }

    private fun SshKnownHostEntity.toPin(): HostKeyPin = HostKeyPin(
        uuid = uuid,
        address = address,
        port = port,
        algorithm = algorithm,
        fingerprint = fingerprint,
        trustSource = com.justnpcx.starveil.feature.ssh.connect.TrustSource.fromStorage(trustSource),
        trustedAt = trustedAt,
        sourceDevice = sourceDevice,
    )

    // ------------------------------------------------------------- multiplexer

    private suspend fun probeMultiplexer(
        rt: Runtime,
        host: SshHostEntity,
        channel: SshSession,
    ): Multiplexer {
        if (host.tmuxEnabled == 0) return Multiplexer.NONE
        probeCache.get(host.uuid)?.let { cached ->
            return when (cached) {
                is ProbeResult.Detected -> cached.multiplexer
                is ProbeResult.Failed -> Multiplexer.NONE
            }
        }
        val now = clock()
        val result = probeOnShell(rt, channel, now)
        probeCache.put(host.uuid, result)
        return when (result) {
            is ProbeResult.Detected -> result.multiplexer
            is ProbeResult.Failed -> Multiplexer.NONE
        }
    }

    /**
     * Runs the tmux/screen probe as a shell command on the existing channel.
     * The echoed command line cannot contain the begin marker (built with
     * printf %s), so only real output matches; the consumed probe output is
     * discarded so the user's terminal starts clean.
     */
    private suspend fun probeOnShell(rt: Runtime, channel: SshSession, now: Long): ProbeResult {
        val begin = "__SV_MUXB__"
        val end = "__SV_MUXE__"
        val cmd = "printf '\\n__SV_%s__%s|%s__SV_%s__\\n' MUXB \"\$(command -v tmux 2>/dev/null)\" \"\$(command -v screen 2>/dev/null)\" MUXE\n"
        rt.inputMutex.withLock {
            runCatching { channel.write(cmd.toByteArray(Charsets.UTF_8)) }
        }
        val sb = StringBuilder()
        val deadline = clock() + MultiplexerPolicy.PROBE_TIMEOUT_MS
        val collected = withTimeoutOrNull(MultiplexerPolicy.PROBE_TIMEOUT_MS) {
            while (true) {
                val remaining = (deadline - clock()).coerceAtLeast(1L)
                val r = withTimeoutOrNull(remaining) { channel.stdout.receiveCatching() } ?: return@withTimeoutOrNull false
                if (r.isClosed) return@withTimeoutOrNull false
                val chunk = r.getOrNull() ?: return@withTimeoutOrNull false
                sb.append(String(chunk, Charsets.UTF_8))
                val text = sb.toString()
                val b = text.indexOf(begin)
                val e = text.indexOf(end, b + begin.length)
                if (b >= 0 && e > b) {
                    val payload = text.substring(b + begin.length, e)
                    return@withTimeoutOrNull parseProbePayload(payload, now)
                }
            }
            @Suppress("UNREACHABLE_CODE")
            false
        }
        if (collected is ProbeResult) return collected
        return ProbeResult.Failed("timeout", now)
    }

    private fun parseProbePayload(payload: String, now: Long): ProbeResult {
        val parts = payload.split('|', limit = 2)
        val tmuxPath = parts.getOrNull(0)?.trim().orEmpty()
        val screenPath = parts.getOrNull(1)?.trim().orEmpty()
        return when {
            tmuxPath.isNotEmpty() -> ProbeResult.Detected(Multiplexer.TMUX, now)
            screenPath.isNotEmpty() -> ProbeResult.Detected(Multiplexer.SCREEN, now)
            else -> ProbeResult.Detected(Multiplexer.NONE, now)
        }
    }

    /**
     * Ends the remote multiplexer session through the live shell channel using
     * the multiplexer command prompt (no second channel needed).
     */
    private suspend fun endMultiplexerSession(rt: Runtime, mux: Multiplexer) {
        val channel = rt.channel ?: return
        val action = MultiplexerPolicy.endAction(mux, rt.entity.tmuxName)
        val name = MultiplexerPolicy.sanitizeSessionName(rt.entity.tmuxName)
        when (action) {
            is MultiplexerPolicy.EndAction.KillTmux -> {
                // Detach (Ctrl-b d), then run the kill command in the shell.
                rt.inputMutex.withLock {
                    runCatching { channel.write(byteArrayOf(0x02) + "d".toByteArray(Charsets.US_ASCII)) }
                }
                delay(400)
                rt.inputMutex.withLock {
                    runCatching { channel.write((action.command + "\n").toByteArray(Charsets.UTF_8)) }
                }
                delay(300)
            }
            is MultiplexerPolicy.EndAction.ScreenQuit -> {
                // Detach (Ctrl-a d), then run screen's quit command.
                rt.inputMutex.withLock {
                    runCatching { channel.write(byteArrayOf(0x01) + "d".toByteArray(Charsets.US_ASCII)) }
                }
                delay(400)
                rt.inputMutex.withLock {
                    runCatching { channel.write((action.command + "\n").toByteArray(Charsets.UTF_8)) }
                }
                delay(300)
            }
            MultiplexerPolicy.EndAction.DisconnectOnly -> Unit
        }
    }

    private suspend fun openShell(client: SshClient): SshSession? {
        val session = client.openSession() ?: return null
        if (!session.requestPty("xterm-256color", 24, 80, 0, 0, ByteArray(0))) {
            runCatching { session.close() }
            return null
        }
        if (!session.requestShell()) {
            runCatching { session.close() }
            return null
        }
        return session
    }

    // ------------------------------------------------------------- interactions

    private suspend fun ask(
        rt: Runtime,
        need: InteractionNeed,
        request: (String) -> InteractionRequest,
    ): InteractionResponse {
        val id = UUID.randomUUID().toString()
        val req = request(id)
        val deferred = CompletableDeferred<InteractionResponse>()
        val suspendNow = rt.established && !rt.userInitiated
        rt.pendingDeferred = deferred
        rt.pending = PendingInteraction(req, visible = !suspendNow)
        if (suspendNow) {
            val reason = ReconnectInteractionPolicy.reasonFor(need)
            rt.suspendReason = reason
            rt.phase = SessionPhase.SUSPENDED
            rt.step = null
            rt.reconnectState = ReconnectMachine.onInteractionNeeded(rt.reconnectState, reason)
            rt.nextRetryAt = null
            persistState(rt, "suspended", suspendReason = reason.storage, reconnectAttempt = rt.reconnectAttempt, nextRetryAt = null)
            platform.startForegroundService()
        }
        publish(rt)
        publishInteractions()
        val resp = try {
            deferred.await()
        } finally {
            rt.pending = null
            rt.pendingDeferred = null
            rt.pendingInteractionVisible(false)
            if (rt.phase == SessionPhase.SUSPENDED) {
                rt.suspendReason = null
                rt.phase = SessionPhase.RECONNECTING
                runCatching {
                    persistState(
                        rt,
                        "reconnecting",
                        reconnectAttempt = rt.reconnectAttempt,
                        nextRetryAt = null,
                    )
                }
            }
            publishInteractions()
            publish(rt)
        }
        return resp
    }

    // --------------------------------------------------------------- jump auth

    private sealed interface HopPrepResult {
        data class Ready(
            val keyPreflight: KeyPreflight?,
            val passwordPlan: com.justnpcx.starveil.feature.ssh.connect.PasswordPlan,
        ) : HopPrepResult

        data object Aborted : HopPrepResult
        data class Blocked(val error: SessionError) : HopPrepResult
    }

    private fun wrapHop(
        error: SessionError,
        hopIndex: Int?,
        hopName: String?,
        step: ConnectStep,
    ): SessionError =
        if (hopIndex == null) error else SessionError.HopFailure(hopIndex, hopName ?: "", step, error)

    private fun isPermanentError(error: SessionError): Boolean = when (error) {
        is SessionError.Protocol -> true
        is SessionError.HopFailure -> isPermanentError(error.cause)
        else -> false
    }

    /** Auth preflight + pre-dial interactions for one hop (jump or target). */
    private suspend fun prepareHopAuth(
        rt: Runtime,
        hopHost: SshHostEntity,
        hopIndex: Int?,
        hopName: String?,
    ): HopPrepResult {
        val keyPreflight = if (SshAuthMethod.fromStorage(hopHost.authMethod) == SshAuthMethod.KEY) {
            AuthPreflight.evaluateKey(hopHost, hopHost.keyUuid?.let { store.key(it) })
        } else {
            null
        }
        if (keyPreflight is KeyPreflight.Blocked) {
            return HopPrepResult.Blocked(
                wrapHop(SessionError.KeyBlocked(keyPreflight.reason), hopIndex, hopName, ConnectStep.PREFLIGHT),
            )
        }
        val passwordPlan = AuthPreflight.evaluatePassword(hopHost)
        if (SshAuthMethod.fromStorage(hopHost.authMethod) != SshAuthMethod.KEY) {
            if (passwordPlan.needsManualInput && rt.passwordMemory.peek(hopHost.uuid) == null) {
                val resp = ask(rt, InteractionNeed.MANUAL_PASSWORD) { id ->
                    InteractionRequest.ManualPassword(
                        id = id,
                        sessionUuid = rt.uuid,
                        hostName = hopHost.name,
                        username = hopHost.username,
                        reason = passwordPlan.manualReason,
                        hopIndex = hopIndex,
                        hopName = hopName,
                    )
                }
                if (resp !is InteractionResponse.Password || resp.value.isEmpty()) {
                    return HopPrepResult.Aborted
                }
                rt.passwordMemory.set(hopHost.uuid, resp.value)
            }
        } else if (keyPreflight is KeyPreflight.Ok) {
            if (store.keyMaterialRequiresAuth(keyPreflight.key)) {
                val cipher = store.newKeyAuthCipher(keyPreflight.key, encrypt = false)
                    ?: return HopPrepResult.Aborted
                val resp = ask(rt, InteractionNeed.PER_KEY_BIOMETRIC) { id ->
                    InteractionRequest.KeyBiometric(
                        id = id,
                        sessionUuid = rt.uuid,
                        keyName = keyPreflight.key.name,
                        algorithm = keyPreflight.key.algorithm,
                        cipher = cipher,
                        hopIndex = hopIndex,
                        hopName = hopName,
                    )
                }
                if (resp !is InteractionResponse.BiometricUnlocked) return HopPrepResult.Aborted
                rt.attemptAuthCipher = cipher
            } else {
                rt.attemptAuthCipher = null
            }
            if (keyPreflight.encrypted) {
                val pass = obtainPassphrase(rt, keyPreflight.key, hopIndex, hopName)
                if (pass == null) {
                    rt.attemptAuthCipher = null
                    return HopPrepResult.Aborted
                }
                rt.attemptPassphrase = pass
            }
        }
        return HopPrepResult.Ready(keyPreflight, passwordPlan)
    }

    // --------------------------------------------------------------- failures

    private suspend fun handleDialFailure(
        rt: Runtime,
        e: SshDialException,
        hopIndex: Int? = null,
        hopName: String? = null,
    ) {
        val rawError = when (e) {
            is SshDialException.DnsResolution -> SessionError.Dns
            is SshDialException.Timeout, is SshDialException.ConnectRefused -> SessionError.TimeoutOrPort
            is SshDialException.ProtectFailed -> SessionError.ProtectFailed
            is SshDialException.ProxyUnavailable -> SessionError.RouteBlocked(
                RoutePreflight.evaluate(
                    ksMode = proxy.ksMode.value,
                    proxyRunning = false,
                    route = rt.route,
                    address = rt.hostAddress,
                    evaluatedAt = clock(),
                ) as? RouteDecision.Blocked
                    ?: RouteDecision.Blocked(
                        rt.route,
                        proxy.ksMode.value,
                        false,
                        BlockReason.PROXY_NOT_RUNNING,
                        listOf(BlockAction.START_PROXY_AND_CONNECT, BlockAction.CANCEL),
                        clock(),
                    ),
            )
            is SshDialException.SocksAuthRejected -> if (rt.route == SshRoute.NODE) {
                SessionError.RouteBlocked(
                    RouteDecision.Blocked(
                        route = rt.route,
                        ksMode = proxy.ksMode.value,
                        proxyRunning = proxy.proxyState.value == SshProxyState.Running,
                        reason = BlockReason.NODE_NEEDS_PROXY_RESTART,
                        actions = listOf(BlockAction.RESTART_PROXY_AND_CONNECT, BlockAction.CANCEL),
                        evaluatedAt = clock(),
                    ),
                )
            } else {
                SessionError.Protocol("socks-rejected")
            }
            is SshDialException.SocksRejected -> SessionError.Protocol("socks-rejected")
            is SshDialException.InvalidTarget -> SessionError.AddressInvalid(e.message ?: "invalid")
            is SshDialException.PreflightChanged -> SessionError.Protocol("preflight-changed")
        }
        val error = wrapHop(rawError, hopIndex, hopName, ConnectStep.DIAL)
        if (rt.established) {
            handleReconnectFailure(
                rt,
                error,
                permanent = isPermanentError(error) || rawError is SessionError.ProtectFailed || rawError is SessionError.AddressInvalid,
            )
        } else {
            if (isPermanentError(error) || rawError is SessionError.ProtectFailed) {
                failPermanent(rt, error)
            } else {
                failInitial(rt, error)
            }
        }
    }

    private fun mapConnectError(result: ConnectResult): SessionError = when (result) {
        is ConnectResult.TransportError -> {
            val cause = result.cause
            when (cause) {
                is SshDialException.DnsResolution -> SessionError.Dns
                is SshDialException.ProtectFailed -> SessionError.ProtectFailed
                is SshDialException.Timeout, is SshDialException.ConnectRefused -> SessionError.TimeoutOrPort
                else -> SessionError.TimeoutOrPort
            }
        }
        is ConnectResult.AlgorithmMismatch -> SessionError.Protocol("algorithm-mismatch")
        is ConnectResult.ProtocolError -> SessionError.Protocol(result.message)
        else -> SessionError.Protocol("connect-failed")
    }

    private suspend fun handleReconnectFailure(rt: Runtime, error: SessionError, permanent: Boolean) {
        if (permanent) {
            failPermanent(rt, error)
            return
        }
        rt.phase = SessionPhase.RECONNECTING
        rt.userInitiated = false
        rt.error = null
        val now = clock()
        rt.reconnectState = ReconnectMachine.onDialFailed(rt.reconnectState, now, jitter())
        rt.reconnectAttempt = rt.reconnectState.attempt
        rt.nextRetryAt = rt.reconnectState.nextRetryAtMs
        persistState(
            rt,
            "reconnecting",
            reconnectAttempt = rt.reconnectAttempt,
            nextRetryAt = rt.nextRetryAt,
        )
        publish(rt)
    }

    private suspend fun failInitial(rt: Runtime, error: SessionError, permanent: Boolean = false) {
        rt.phase = SessionPhase.FAILED
        rt.step = null
        rt.error = error
        rt.permanent = permanent
        persistState(rt, "retained_disconnected", reconnectAttempt = 0, nextRetryAt = null)
        publish(rt)
    }

    private suspend fun failPermanent(rt: Runtime, error: SessionError) {
        rt.phase = SessionPhase.FAILED
        rt.step = null
        rt.error = error
        rt.permanent = true
        persistState(rt, "retained_disconnected", reconnectAttempt = 0, nextRetryAt = null)
        publish(rt)
    }

    private suspend fun abortInitial(rt: Runtime) {
        rt.ended = true
        rt.closing = true
        withContext(NonCancellable) { closeConnection(rt) }
        runCatching { store.deleteSession(rt.uuid) }
        rt.loopJob?.cancel()
        runtimes.remove(rt.uuid)
        publishAll()
    }

    private suspend fun cancelReconnectInternal(rt: Runtime) {
        rt.closing = true
        closeConnection(rt)
        rt.phase = SessionPhase.RETAINED
        rt.step = null
        rt.error = null
        rt.suspendReason = null
        rt.pending = null
        rt.pendingDeferred?.let { if (!it.isCompleted) it.complete(InteractionResponse.Cancelled) }
        rt.pendingDeferred = null
        rt.reconnectAttempt = 0
        rt.nextRetryAt = null
        runCatching {
            persistState(rt, "retained_disconnected", reconnectAttempt = 0, nextRetryAt = null, lastActiveAt = clock())
        }
        rt.loopJob?.cancel()
        publish(rt)
        publishInteractions()
    }

    private suspend fun disconnectSessionInternal(rt: Runtime, reason: RetainReason) {
        rt.closing = true
        closeConnection(rt)
        rt.phase = SessionPhase.RETAINED
        rt.step = null
        rt.error = null
        rt.suspendReason = null
        rt.pending = null
        rt.pendingDeferred?.let { if (!it.isCompleted) it.complete(InteractionResponse.Cancelled) }
        rt.pendingDeferred = null
        rt.banner = SessionBanner.Retained(reason)
        rt.reconnectAttempt = 0
        rt.nextRetryAt = null
        rt.reconnectState = ReconnectState()
        runCatching {
            persistState(rt, "retained_disconnected", reconnectAttempt = 0, nextRetryAt = null, lastActiveAt = clock())
        }
        rt.loopJob?.cancel()
        publish(rt)
        publishInteractions()
    }

    private suspend fun suspendProxyStopped(rt: Runtime) {
        rt.closing = true
        rt.loopJob?.cancel()
        closeConnection(rt)
        rt.phase = SessionPhase.SUSPENDED
        rt.step = null
        rt.suspendReason = SuspendReason.ROUTE
        rt.error = null
        rt.pending = PendingInteraction(
            InteractionRequest.RouteOrKsChanged(
                id = UUID.randomUUID().toString(),
                sessionUuid = rt.uuid,
                hostName = rt.hostName,
                reasons = setOf(ReconnectChangeReason.ROUTE),
                oldRoute = rt.connectedRouteSnapshot ?: rt.routeSnapshot,
                newRoute = rt.routeSnapshot,
                oldKs = rt.lastKsMode,
                newKs = proxy.ksMode.value,
            ),
            visible = false,
        )
        rt.pendingDeferred = CompletableDeferred()
        rt.reconnectAttempt = 0
        rt.nextRetryAt = null
        runCatching {
            persistState(rt, "suspended", suspendReason = SuspendReason.ROUTE.storage, reconnectAttempt = 0, nextRetryAt = null, lastActiveAt = clock())
        }
        platform.startForegroundService()
        publish(rt)
        publishInteractions()
    }

    // --------------------------------------------------------------- helpers

    private suspend fun updateHostRoute(host: SshHostEntity, route: String) {
        runCatching {
            store.saveHost(
                com.justnpcx.starveil.feature.ssh.data.HostSaveRequest(
                    uuid = host.uuid,
                    name = host.name,
                    address = host.address,
                    port = host.port,
                    username = host.username,
                    groupUuid = host.groupUuid,
                    route = route,
                    nodeName = host.nodeName,
                    nodeServer = host.nodeServer,
                    nodePort = host.nodePort,
                    authMethod = host.authMethod,
                    keyUuid = host.keyUuid,
                    passwordSaveIntent = host.passwordSaveIntent == 1,
                    passwordSyncIntent = host.passwordSync == 1,
                    passwordSyncEffective = host.passwordSyncEffective == 1,
                    tmuxEnabled = host.tmuxEnabled == 1,
                    tmuxSession = host.tmuxSession,
                    tmuxExclusive = host.tmuxExclusive == 1,
                    osc52Intent = host.osc52Enabled == 1,
                    osc52Effective = host.osc52Effective == 1,
                    fontSizeDp = host.fontSizeDp,
                    fontFamily = host.fontFamily,
                    colorScheme = host.colorScheme,
                    jumpHostUuid = host.jumpHostUuid,
                    jumpChainJson = host.jumpChainJson,
                ),
            )
        }
    }

    private suspend fun appendOutput(rt: Runtime, chunk: ByteArray) {
        val text = String(chunk, Charsets.UTF_8)
        synchronized(rt.outputBuffer) {
            rt.outputBuffer.append(text)
            if (rt.outputBuffer.length > MAX_OUTPUT_CHARS) {
                rt.outputBuffer.delete(0, rt.outputBuffer.length - MAX_OUTPUT_CHARS)
            }
        }
        _rawOutput.tryEmit(RawOutput(rt.uuid, chunk.copyOf()))
        rt.outputVersion += 1
        touchLastActive(rt, force = false)
        publish(rt)
    }

    private suspend fun touchLastActive(rt: Runtime, force: Boolean) {
        val now = clock()
        if (!force && now - rt.lastActiveWriteAt < LAST_ACTIVE_INTERVAL_MS) return
        rt.lastActiveWriteAt = now
        rt.lastActiveAt = now
        runCatching { store.touchSessionLastActive(rt.uuid, now) }
    }

    private suspend fun persistState(
        rt: Runtime,
        state: String,
        suspendReason: String? = null,
        reconnectAttempt: Int = rt.reconnectAttempt,
        nextRetryAt: Long? = null,
        lastActiveAt: Long? = null,
    ) {
        runCatching {
            val updated = store.updateSessionState(
                uuid = rt.uuid,
                state = state,
                suspendReason = suspendReason,
                reconnectAttempt = reconnectAttempt,
                nextRetryAt = nextRetryAt,
                lastActiveAt = lastActiveAt,
            )
            if (updated != null) rt.entity = updated
        }
        if (lastActiveAt != null) {
            rt.lastActiveAt = lastActiveAt
            rt.lastActiveWriteAt = lastActiveAt
        }
    }

    private fun setStep(rt: Runtime, step: ConnectStep?) {
        rt.step = step
        if (rt.phase == SessionPhase.RESTORED) rt.phase = SessionPhase.CONNECTING
        publish(rt)
    }

    private fun publish(rt: Runtime) {
        synchronized(stateLock) {
            // A late publish (e.g. resolveInteraction racing abortInitial on
            // another thread) must not resurrect a removed/ended session.
            if (rt.ended || runtimes[rt.uuid] !== rt) return
            val ui = rt.toUi()
            _sessions.value = (_sessions.value.filterNot { it.uuid == rt.uuid } + ui)
                .sortedWith(compareBy<SessionUi> { it.createdAt }.thenBy { it.uuid })
        }
    }

    private fun publishAll() {
        synchronized(stateLock) {
            _sessions.value = runtimes.values.map { it.toUi() }
                .sortedWith(compareBy<SessionUi> { it.createdAt }.thenBy { it.uuid })
        }
    }

    private fun publishInteractions() {
        synchronized(stateLock) {
            val map = LinkedHashMap<String, PendingInteraction>()
            for (rt in runtimes.values) {
                rt.pending?.let { map[rt.uuid] = it }
            }
            _interactions.value = map
        }
    }

    private fun Runtime.pendingInteractionVisible(visible: Boolean) {
        pending = pending?.copy(visible = visible)
    }

    private fun Runtime.toUi(): SessionUi = SessionUi(
        uuid = uuid,
        hostUuid = hostUuid,
        hostName = hostName,
        hostAddress = hostAddress,
        username = username,
        authMethod = authMethod,
        tmuxName = entity.tmuxName,
        ordinal = entity.ordinal,
        route = route,
        routeSnapshot = routeSnapshot,
        jumpHostNames = jumpHostNames,
        hopRoute = hopRoute,
        phase = phase,
        step = step,
        suspendReason = suspendReason,
        reconnectAttempt = reconnectAttempt,
        nextRetryAt = nextRetryAt,
        isCurrent = isCurrent,
        error = error,
        banner = banner,
        multiplexer = multiplexer,
        attachCommand = attachCommand,
        output = synchronized(outputBuffer) { outputBuffer.toString() },
        outputVersion = outputVersion,
        pendingInteractionId = pending?.request?.id,
        interactionVisible = pending?.visible == true,
        restored = restored,
        permanent = permanent,
        createdAt = entity.createdAt,
        lastActiveAt = lastActiveAt,
    )

    private suspend fun closeConnection(rt: Runtime) {
        withContext(NonCancellable) {
            rt.keepAliveJob?.cancel()
            rt.keepAliveJob = null
            stopForwarders(rt)
            synchronized(rt.forwardLock) {
                for ((key, value) in rt.forwardStatuses) {
                    rt.forwardStatuses[key] = ForwardRuleStatus(
                        ruleUuid = value.ruleUuid,
                        hostUuid = value.hostUuid,
                        state = ForwardRunState.STOPPED,
                    )
                }
            }
            publishForwardStatuses()
            val sftpClients = synchronized(rt.sftpClients) {
                rt.sftpClients.toList().also { rt.sftpClients.clear() }
            }
            for (sftp in sftpClients) runCatching { sftp.close() }
            val channel = rt.channel
            rt.channel = null
            runCatching { channel?.close() }
            val clients = rt.clients.toList()
            rt.clients.clear()
            rt.client = null
            for (client in clients) runCatching { client.disconnect() }
            val transports = rt.transports.toList()
            rt.transports.clear()
            rt.transport = null
            for (transport in transports) runCatching { transport.close() }
        }
    }

    // ---------------------------------------------------------- forwarding

    /**
     * Reconciles active port forwarders for [hostUuid] with the stored rules.
     * Called by the forwarding page after rule add/edit/toggle/delete; the
     * session itself starts enabled rules on connect and stops them on close.
     */
    suspend fun reconcileForwarding(hostUuid: String) {
        for (rt in runtimes.values.toList()) {
            if (rt.hostUuid != hostUuid) continue
            if (rt.phase == SessionPhase.CONNECTED && !rt.closing && !rt.ended) {
                val client = rt.client
                if (client != null) {
                    runCatching { reconcileForwardingRuntime(rt, client) }
                }
            } else {
                stopForwarders(rt)
                synchronized(rt.forwardLock) { rt.forwardStatuses.clear() }
            }
        }
        publishForwardStatuses()
    }

    /**
     * Incremental reconcile used by the forwarding page: only stops/starts
     * rules that were removed, disabled or edited. Restarting every forwarder
     * would churn active listeners and remote-forward registrations on the
     * same SSH session.
     */
    private suspend fun reconcileForwardingRuntime(rt: Runtime, client: SshClient) {
        val rules = runCatching { store.forwardRules(rt.hostUuid) }.getOrDefault(emptyList())
        val byUuid = rules.associateBy { it.uuid }
        val activeSnapshot = synchronized(rt.forwardLock) { rt.forwarders.toList() }
        val kept = HashMap<String, ActiveForwarder>()
        for (item in activeSnapshot) {
            val rule = byUuid[item.ruleUuid]
            if (rule == null || rule.enabled != 1 || forwardFingerprint(rule) != item.fingerprint) {
                runCatching { item.forwarder.stop() }
                synchronized(rt.forwardLock) { rt.forwarders.remove(item) }
            } else {
                kept[item.ruleUuid] = item
            }
        }
        val previous = synchronized(rt.forwardLock) { rt.forwardStatuses.toMap() }
        val statuses = LinkedHashMap<String, ForwardRuleStatus>()
        for (rule in rules) {
            statuses[rule.uuid] = when {
                rule.enabled != 1 -> ForwardRuleStatus(rule.uuid, rt.hostUuid, ForwardRunState.STOPPED)
                kept.containsKey(rule.uuid) -> {
                    val item = kept.getValue(rule.uuid)
                    previous[rule.uuid]?.takeIf { it.state == ForwardRunState.ACTIVE }
                        ?: ForwardRuleStatus(
                            ruleUuid = rule.uuid,
                            hostUuid = rt.hostUuid,
                            state = ForwardRunState.ACTIVE,
                            boundHost = item.forwarder.boundHost,
                            boundPort = item.forwarder.boundPort,
                        )
                }
                else -> startOneForwarder(rt, client, rule)
            }
        }
        synchronized(rt.forwardLock) {
            rt.forwardStatuses.clear()
            rt.forwardStatuses.putAll(statuses)
        }
        publishForwardStatuses()
    }

    private fun forwardFingerprint(rule: SshForwardRuleEntity): String {
        val listenHost = ForwardRules.effectiveListenHost(rule)
        return listOf(
            rule.type,
            listenHost,
            rule.listenPort,
            rule.targetAddress ?: "",
            rule.targetPort ?: 0,
        ).joinToString("|")
    }

    private suspend fun startForwarding(rt: Runtime, client: SshClient) {
        val rules = runCatching { store.forwardRules(rt.hostUuid) }.getOrDefault(emptyList())
        stopForwarders(rt)
        val statuses = LinkedHashMap<String, ForwardRuleStatus>()
        for (rule in rules) {
            statuses[rule.uuid] = if (rule.enabled == 1) {
                startOneForwarder(rt, client, rule)
            } else {
                ForwardRuleStatus(rule.uuid, rt.hostUuid, ForwardRunState.STOPPED)
            }
        }
        synchronized(rt.forwardLock) {
            rt.forwardStatuses.clear()
            rt.forwardStatuses.putAll(statuses)
        }
        publishForwardStatuses()
    }

    private suspend fun startOneForwarder(
        rt: Runtime,
        client: SshClient,
        rule: SshForwardRuleEntity,
    ): ForwardRuleStatus {
        val listenHost = ForwardRules.effectiveListenHost(rule)
        return try {
            suspend fun openForwarder(): PortForwarder? = when (rule.type) {
                ForwardRules.DYNAMIC -> DynamicSocksForwarder.create(
                    client,
                    listenHost,
                    rule.listenPort,
                )
                ForwardRules.REMOTE -> client.remotePortForward(
                    listenHost,
                    rule.listenPort,
                    rule.targetAddress ?: "127.0.0.1",
                    rule.targetPort ?: 0,
                )
                else -> client.localPortForward(
                    InetSocketAddress(listenHost, rule.listenPort),
                    rule.targetAddress ?: "127.0.0.1",
                    rule.targetPort ?: 0,
                )
            }
            // Reconciliation stops and immediately restarts every rule; the OS
            // may not have released a just-closed listener yet, so retry once.
            val forwarder: PortForwarder = openForwarder()
                ?: run {
                    delay(120)
                    openForwarder()
                }
                ?: throw IllegalStateException("forward-start-failed")
            synchronized(rt.forwardLock) {
                rt.forwarders.add(ActiveForwarder(rule.uuid, forwardFingerprint(rule), forwarder))
            }
            if (rt.closing || rt.ended || rt.phase != SessionPhase.CONNECTED) {
                stopForwarders(rt)
                return ForwardRuleStatus(rule.uuid, rt.hostUuid, ForwardRunState.STOPPED)
            }
            ForwardRuleStatus(
                ruleUuid = rule.uuid,
                hostUuid = rt.hostUuid,
                state = ForwardRunState.ACTIVE,
                boundHost = forwarder.boundHost,
                boundPort = forwarder.boundPort,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            val (code, detail) = classifyForwardStartFailure(rule, listenHost, e)
            ForwardRuleStatus(
                ruleUuid = rule.uuid,
                hostUuid = rt.hostUuid,
                state = ForwardRunState.ERROR,
                errorCode = code,
                errorDetail = detail,
            )
        }
    }

    private suspend fun stopForwarders(rt: Runtime) {
        val active = synchronized(rt.forwardLock) {
            rt.forwarders.toList().also { rt.forwarders.clear() }
        }
        for (item in active) {
            runCatching { item.forwarder.stop() }
        }
    }

    /**
     * sshlib swallows the underlying exception in localPortForward/remotePortForward
     * and returns null, so a null result is reported as "forward-start-failed".
     * Probe the local bind to distinguish a port collision from other failures;
     * a failed tcpip-forward request is reported as a server rejection.
     */
    private fun classifyForwardStartFailure(
        rule: SshForwardRuleEntity,
        listenHost: String,
        e: Throwable,
    ): Pair<String, String?> {
        if (e is IllegalStateException && e.message == "forward-start-failed") {
            if (rule.type == ForwardRules.REMOTE) {
                return ForwardErrors.REMOTE_DENIED to "remote-forward-rejected"
            }
            if (isLocalPortOccupied(listenHost, rule.listenPort)) {
                return ForwardErrors.PORT_IN_USE to "address already in use: $listenHost:${rule.listenPort}"
            }
        }
        return classifyForwardError(rule, e)
    }

    private fun isLocalPortOccupied(host: String, port: Int): Boolean {
        return try {
            java.net.ServerSocket().use { socket ->
                socket.reuseAddress = true
                socket.bind(InetSocketAddress(host, port))
            }
            false
        } catch (e: BindException) {
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun classifyForwardError(rule: SshForwardRuleEntity, e: Throwable): Pair<String, String?> {
        val causes = generateSequence(e) { it.cause }.toList()
        val text = causes.joinToString(" | ") { it.message ?: it.javaClass.simpleName }
        val lower = text.lowercase()
        if (rule.type == ForwardRules.REMOTE) {
            val denied = lower.contains("administratively prohibited") ||
                lower.contains("prohibited") ||
                lower.contains("denied") ||
                lower.contains("not allowed") ||
                lower.contains("gatewayports") ||
                lower.contains("tcpip-forward") ||
                (lower.contains("forward") && (lower.contains("fail") || lower.contains("refus")))
            if (denied) return ForwardErrors.REMOTE_DENIED to text
        }
        val bindFailed = causes.any { it is BindException } ||
            lower.contains("address already in use") ||
            lower.contains("eaddrinuse") ||
            lower.contains("bind failed") ||
            lower.contains("failed to bind") ||
            lower.contains("cannot assign requested address")
        if (bindFailed) return ForwardErrors.PORT_IN_USE to text
        return ForwardErrors.FAILED to text
    }

    private fun publishForwardStatuses() {
        val map = LinkedHashMap<String, ForwardRuleStatus>()
        for (rt in runtimes.values) {
            synchronized(rt.forwardLock) { map.putAll(rt.forwardStatuses) }
        }
        _forwardStatuses.value = map
    }

    private suspend fun cleanupRuntime(rt: Runtime) {
        closeConnection(rt)
        rt.keepAliveJob = null
    }

    // ------------------------------------------------------- sync notifier

    private suspend fun retainHostDeletedBySync(rt: Runtime) {
        rt.closing = true
        closeConnection(rt)
        rt.phase = SessionPhase.RETAINED
        rt.step = null
        rt.error = null
        rt.suspendReason = null
        rt.pending = null
        rt.pendingDeferred?.let { if (!it.isCompleted) it.complete(InteractionResponse.Cancelled) }
        rt.pendingDeferred = null
        rt.banner = SessionBanner.Retained(RetainReason.HOST_DELETED_BY_SYNC)
        rt.reconnectAttempt = 0
        rt.nextRetryAt = null
        rt.reconnectState = ReconnectState()
        runCatching {
            persistState(rt, "retained_disconnected", reconnectAttempt = 0, nextRetryAt = null, lastActiveAt = clock())
        }
        rt.loopJob?.cancel()
        rt.loopJob = null
        publish(rt)
        publishInteractions()
    }

    override suspend fun onHostsDeleted(hostUuids: Set<String>) {
        for (rt in runtimes.values.toList()) {
            if (rt.hostUuid !in hostUuids) continue
            rt.syncDeletedHost = true
            rt.banner = SessionBanner.Retained(RetainReason.HOST_DELETED_BY_SYNC)
            when (rt.phase) {
                SessionPhase.CONNECTED -> {
                    // Established transport is not force-closed by merge; the
                    // session stops reconnecting once the connection drops.
                    publish(rt)
                }
                SessionPhase.RECONNECTING,
                SessionPhase.SUSPENDED,
                SessionPhase.CONNECTING,
                SessionPhase.RESTORED,
                -> retainHostDeletedBySync(rt)
                else -> publish(rt)
            }
        }
    }

    override suspend fun onHostsChanged(hostUuids: Set<String>, tmuxChanged: Set<String>) {
        for (rt in runtimes.values.toList()) {
            if (rt.hostUuid !in hostUuids) continue
            val host = runCatching { store.host(rt.hostUuid) }.getOrNull()
            if (host != null && rt.syncDeletedHost) {
                // Host resurrected on the same uuid: the row auto-rebinds and
                // can be retried; clear the deletion banner.
                rt.syncDeletedHost = false
                val banner = rt.banner
                if (banner is SessionBanner.Retained && banner.reason == RetainReason.HOST_DELETED_BY_SYNC) {
                    rt.banner = null
                }
                publish(rt)
            }
            if (rt.hostUuid in tmuxChanged && host != null) {
                val newName = MultiplexerPolicy.sessionNameFor(host.tmuxSession, rt.entity.ordinal)
                if (rt.entity.tmuxName != newName) {
                    runCatching { store.updateSessionTmuxName(rt.uuid, newName) }
                    rt.entity = rt.entity.copy(tmuxName = newName)
                    // Next attach uses the new name; the current attach is not broken.
                    rt.banner = SessionBanner.TmuxNameChanged(newName)
                    publish(rt)
                }
            }
        }
    }

    override suspend fun onKeysDeleted(keyUuids: Set<String>) {
        for (keyUuid in keyUuids) passphraseCache.remove(keyUuid)
        for (rt in runtimes.values.toList()) {
            val host = runCatching { store.host(rt.hostUuid) }.getOrNull() ?: continue
            if (host.keyUuid in keyUuids) {
                rt.passwordMemory.clear()
                rt.attemptPassphrase = null
                rt.attemptAuthCipher = null
            }
        }
    }

    override suspend fun onSecretsCleared(hostUuids: Set<String>) {
        for (rt in runtimes.values.toList()) {
            if (rt.hostUuid !in hostUuids) continue
            rt.passwordMemory.clear()
            rt.attemptPassphrase = null
            rt.attemptAuthCipher = null
        }
    }

    override suspend fun onKnownHostsChanged(uuids: Set<String>) {
        // Next dial reads the new pin / trust_source from the store; the live
        // transport is left untouched.
    }

    private sealed interface AuthOutcome {
        data object Success : AuthOutcome
        data object Aborted : AuthOutcome
        data class Failure(val failure: AuthFailure) : AuthOutcome
    }

    private class ActiveForwarder(
        val ruleUuid: String,
        val fingerprint: String,
        val forwarder: PortForwarder,
    )

    private class Runtime(
        var entity: SshSessionEntity,
        host: SshHostEntity?,
    ) {
        val uuid: String = entity.uuid
        val hostUuid: String = entity.hostUuid
        var hostName: String = entity.hostNameSnapshot
        var hostAddress: String = entity.hostAddressSnapshot
        var username: String = host?.username ?: ""
        var authMethod: String = host?.authMethod ?: "key"
        var routeSnapshot: RouteSnapshot =
            RouteSnapshot.fromJson(entity.routeSnapshot) ?: RouteSnapshot(SshRoute.DIRECT)
        var route: SshRoute = routeSnapshot.route
        var phase: SessionPhase = SessionPhase.CONNECTING
        var step: ConnectStep? = null
        var suspendReason: SuspendReason? = null
        var reconnectAttempt: Int = entity.reconnectAttempt
        var nextRetryAt: Long? = entity.nextRetryAt
        var isCurrent: Boolean = entity.isCurrent == 1
        var error: SessionError? = null
        var banner: SessionBanner? = null
        var multiplexer: Multiplexer? = null
        var attachCommand: String? = null
        val outputBuffer = StringBuilder()
        var outputVersion: Long = 0L
        var pending: PendingInteraction? = null
        var pendingDeferred: CompletableDeferred<InteractionResponse>? = null
        var restored: Boolean = false
        var permanent: Boolean = false
        var createdAt: Long = entity.createdAt
        var lastActiveAt: Long = entity.lastActiveAt
        var lastActiveWriteAt: Long = entity.lastActiveAt
        var loopJob: Job? = null
        var keepAliveJob: Job? = null
        var client: SshClient? = null
        val clients = ArrayList<SshClient>()
        val sftpClients = ArrayList<SftpClient>()
        val forwardLock = Any()
        val forwarders = ArrayList<ActiveForwarder>()
        val forwardStatuses = LinkedHashMap<String, ForwardRuleStatus>()
        var channel: SshSession? = null
        var transport: SocketTransport? = null
        // Serializes shell-channel writes: keyboard/IME input arrives as many
        // small per-codepoint writes, and SessionChannel.write() is not safe to
        // run concurrently (window accounting + packet ordering).
        val inputMutex = Mutex()
        val transports = ArrayList<Transport>()
        var jumpHostNames: List<String> = emptyList()
        var hopRoute: RouteSnapshot? = null
        var closing: Boolean = false
        var established: Boolean = false
        var syncDeletedHost: Boolean = false
        var ended: Boolean = false
        var userInitiated: Boolean = false
        var lastKsMode: SshKsMode? = null
        var connectedRouteSnapshot: RouteSnapshot? = null
        var reconnectState: ReconnectState = ReconnectState()
        val passwordMemory = SessionPasswordMemory()
        val authTracker = AuthAttemptTracker()
        var lostSignal: CompletableDeferred<Unit>? = null
        var wakeSignal: CompletableDeferred<Unit>? = null
        var hostKeyMismatch: Pair<HostKeyPin, String>? = null
        var attemptPassphrase: String? = null
        var attemptAuthCipher: javax.crypto.Cipher? = null
    }

    companion object {
        const val MAX_OUTPUT_CHARS = 200_000
        const val LAST_ACTIVE_INTERVAL_MS = 60_000L
    }
}


/**
 * Public-key auth handler that signs with an already-decoded JCA KeyPair,
 * bypassing sshlib 0.4.0's Android-11-incompatible private-key readers.
 */
private class KeyPairAuthHandler(
    private val keyPair: java.security.KeyPair,
    publicKeyLine: String,
) : AuthHandler {
    private val publicKey: AuthPublicKey

    init {
        val trimmed = publicKeyLine.trim()
        val space = trimmed.indexOf(' ')
        val keyType = if (space > 0) trimmed.substring(0, space) else trimmed
        val blob = if (space > 0) {
            java.util.Base64.getDecoder().decode(trimmed.substring(space + 1).trim())
        } else {
            ByteArray(0)
        }
        publicKey = AuthPublicKey(keyType, blob)
    }

    override suspend fun onPublicKeysNeeded(): List<AuthPublicKey> = listOf(publicKey)

    override suspend fun onSignatureRequest(
        publicKey: AuthPublicKey,
        dataToSign: ByteArray,
    ): ByteArray = SshSigning.signWithKeyPair(publicKey.algorithmName, keyPair, dataToSign)

    override suspend fun onKeyboardInteractivePrompt(
        name: String,
        instruction: String,
        prompts: List<KeyboardInteractiveCallback.Prompt>,
    ): List<String>? = null

    override suspend fun onPasswordNeeded(): String? = null
}
