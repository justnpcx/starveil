package com.justnpcx.starveil.ssh

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.justnpcx.starveil.core.data.preferences.PreferencesRepository
import com.justnpcx.starveil.core.data.repository.GroupRepository
import com.justnpcx.starveil.core.data.repository.ProfileRepository
import com.justnpcx.starveil.core.kernel.KernelBridge
import com.justnpcx.starveil.core.kernel.KernelState
import com.justnpcx.starveil.core.kernel.vpn.StarveilVpnService
import com.justnpcx.starveil.core.model.KillSwitchMode
import com.justnpcx.starveil.core.model.NodeRef
import com.justnpcx.starveil.core.model.SshDialContract
import com.justnpcx.starveil.core.model.SshInEndpoint
import com.justnpcx.starveil.core.model.SshInSession
import com.justnpcx.starveil.core.model.SshKsMode
import com.justnpcx.starveil.core.model.SshProxyContract
import com.justnpcx.starveil.core.model.SshProxyState
import com.justnpcx.starveil.feature.dashboard.ConnectionController
import com.justnpcx.starveil.feature.dashboard.ConnectionOutcome
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.Socket
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * App-layer implementation of [SshProxyContract] (task book §契约).
 *
 * - `proxyState` is Running only while the kernel is running and forwarding
 *   (a blocking kernel carries no ssh-in inbound, so the proxy is Stopped).
 * - `ksMode` mirrors the user's Kill Switch preference.
 * - `nodes()` is a cached view of the current node list by definition key.
 * - `requestStartProxy()` shows the system VPN consent when needed and then
 *   runs [ConnectionController.connect]; false when consent is refused or the
 *   proxy does not come up.
 * - `protectSocket()` uses the live VpnService; false means the caller must
 *   block (never fall back to dialling through the tun).
 */
@Singleton
class RealSshProxyContract @Inject constructor(
    @ApplicationContext private val context: Context,
    private val kernel: KernelBridge,
    private val preferences: PreferencesRepository,
    private val profiles: ProfileRepository,
    private val groups: GroupRepository,
    private val connection: ConnectionController,
) : SshProxyContract {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var cachedNodes: List<NodeRef> = emptyList()

    init {
        scope.launch {
            combine(profiles.observeAll(), groups.observeAll()) { list, groupList ->
                val names = groupList.associate { it.id to it.name }
                list.map { profile ->
                    val groupId = profile.groupId.takeIf { it != 0L && it in names }
                    NodeRef(
                        name = profile.name,
                        definitionId = profile.nodeKey,
                        groupId = groupId,
                        groupName = groupId?.let { names[it] },
                    )
                }
            }.collect { cachedNodes = it }
        }
    }

    override val proxyState: StateFlow<SshProxyState> =
        combine(kernel.state, kernel.blocking) { state, blocking ->
            if (state == KernelState.Running && !blocking) {
                SshProxyState.Running
            } else {
                SshProxyState.Stopped
            }
        }.stateIn(scope, SharingStarted.Eagerly, SshProxyState.Stopped)

    override val ksMode: StateFlow<SshKsMode> =
        preferences.killSwitchMode.map { mode ->
            when (mode) {
                KillSwitchMode.OFF -> SshKsMode.Off
                KillSwitchMode.BLOCK_ON_DISCONNECT -> SshKsMode.BlockWhenDisconnected
                KillSwitchMode.ALWAYS_BLOCK -> SshKsMode.AlwaysBlock
            }
        }.stateIn(scope, SharingStarted.Eagerly, SshKsMode.Off)

    override fun nodes(): List<NodeRef> = cachedNodes

    override suspend fun requestStartProxy(): Boolean {
        if (StarveilVpnService.consentIntent(context) != null) {
            val granted = VpnConsentBridge.request(context)
            if (!granted) return false
        }
        val outcome = connection.connect()
        return outcome is ConnectionOutcome.Connected
    }

    override fun protectSocket(socket: Socket): Boolean =
        StarveilVpnService.current?.protect(socket) ?: false
}

/**
 * The dial-side view of ssh-in: the endpoint exists exactly while the kernel
 * is running and forwarding. A blocking kernel has no ssh-in inbound.
 */
@Singleton
class RealSshDialContract @Inject constructor(
    private val kernel: KernelBridge,
    private val sshInSession: SshInSession,
) : SshDialContract {
    override fun sshInEndpoint(): SshInEndpoint? =
        if (kernel.state.value == KernelState.Running && !kernel.blocking.value) {
            sshInSession.current()
        } else {
            null
        }
}

/**
 * Bridges the suspend [SshProxyContract.requestStartProxy] call to the
 * system VPN consent dialog.
 *
 * Consent is an Activity result, so the request is handed to
 * [VpnConsentTrampolineActivity] (a transparent, non-exported activity) which
 * launches the system dialog and completes the deferred with the outcome.
 * Only one request can be in flight; a second concurrent caller waits on the
 * same deferred rather than stacking dialogs.
 */
object VpnConsentBridge {
    private val pending = AtomicReference<CompletableDeferred<Boolean>?>(null)

    suspend fun request(context: Context): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        val existing = pending.getAndSet(deferred)
        if (existing != null && !existing.isCompleted) {
            // Another request is already showing the dialog: share its answer.
            pending.set(existing)
            return existing.await()
        }
        val launched = runCatching {
            context.startActivity(
                Intent(context, VpnConsentTrampolineActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
            )
        }.isSuccess
        if (!launched) {
            pending.compareAndSet(deferred, null)
            return false
        }
        val result = withTimeoutOrNull(CONSENT_TIMEOUT_MS) { deferred.await() } ?: false
        pending.compareAndSet(deferred, null)
        return result
    }

    fun complete(granted: Boolean) {
        val deferred = pending.getAndSet(null) ?: return
        if (!deferred.isCompleted) deferred.complete(granted)
    }

    private const val CONSENT_TIMEOUT_MS = 300_000L
}

/**
 * Invisible trampoline that runs `VpnService.prepare` consent and finishes
 * with the result. Not exported; only this app can start it.
 */
class VpnConsentTrampolineActivity : ComponentActivity() {
    private val launcher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        VpnConsentBridge.complete(result.resultCode == Activity.RESULT_OK)
        finish()
    }

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            VpnConsentBridge.complete(false)
            finish()
            return
        }
        val intent: Intent? = VpnService.prepare(this)
        if (intent == null) {
            VpnConsentBridge.complete(true)
            finish()
        } else {
            runCatching { launcher.launch(intent) }.onFailure {
                VpnConsentBridge.complete(false)
                finish()
            }
        }
    }

    override fun onDestroy() {
        // Dismissed without an answer (back press / task killed): refusal.
        if (isFinishing.not()) {
            VpnConsentBridge.complete(false)
        }
        super.onDestroy()
    }
}
