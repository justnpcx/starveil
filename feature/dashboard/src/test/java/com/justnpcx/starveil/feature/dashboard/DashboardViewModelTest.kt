package com.justnpcx.starveil.feature.dashboard

import com.justnpcx.starveil.core.model.SshInSession
import com.justnpcx.starveil.core.data.repository.SiteLockRepository
import com.justnpcx.starveil.core.data.preferences.ConnectionTarget
import com.justnpcx.starveil.core.data.preferences.ExitSnapshot
import com.justnpcx.starveil.core.data.preferences.RecentNodeUse
import com.justnpcx.starveil.core.data.network.ExitInfo
import com.justnpcx.starveil.core.data.log.AppLogSink
import com.justnpcx.starveil.core.data.network.ExitProbe
import com.justnpcx.starveil.core.data.preferences.PreferencesRepository
import com.justnpcx.starveil.core.data.crypto.LocalApiTokenStore
import com.justnpcx.starveil.core.data.ruleset.MainlandRuleSetStore
import com.justnpcx.starveil.core.data.ruleset.RulePackFailure
import com.justnpcx.starveil.core.data.ruleset.RulePackStore
import com.justnpcx.starveil.core.data.ruleset.RuleSetFailure
import com.justnpcx.starveil.core.model.InstalledRulePack
import com.justnpcx.starveil.core.data.repository.GroupRepository
import com.justnpcx.starveil.core.data.repository.NodeHealthRepository
import com.justnpcx.starveil.core.data.repository.NodeAutoPicker
import com.justnpcx.starveil.core.data.repository.ProfileRepository
import com.justnpcx.starveil.core.data.scene.SceneApplyState
import com.justnpcx.starveil.core.data.repository.RuleRepository
import com.justnpcx.starveil.core.kernel.KernelBridge
import com.justnpcx.starveil.core.kernel.KernelError
import com.justnpcx.starveil.core.kernel.KernelConnection
import com.justnpcx.starveil.core.kernel.KernelLogLine
import com.justnpcx.starveil.core.kernel.KernelState
import com.justnpcx.starveil.core.kernel.TrafficStats
import com.justnpcx.starveil.core.kernel.config.ConfigBuilder
import com.justnpcx.starveil.core.kernel.timing.ConnectClock
import com.justnpcx.starveil.core.kernel.registry.ProtocolRegistry
import com.justnpcx.starveil.core.model.AppRoute
import com.justnpcx.starveil.core.model.CountryFlags
import com.justnpcx.starveil.core.model.GroupMode
import com.justnpcx.starveil.core.model.KillSwitchMode
import com.justnpcx.starveil.core.model.RoutePreset
import com.justnpcx.starveil.core.model.Scene
import com.justnpcx.starveil.core.model.LeakCheckRecord
import com.justnpcx.starveil.core.model.NodeRegion
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.ProxyGroup
import com.justnpcx.starveil.core.model.Rule
import com.justnpcx.starveil.core.model.VlessSettings
import com.justnpcx.starveil.core.model.WireGuardPeer
import com.justnpcx.starveil.core.model.WireGuardSettings
import com.justnpcx.starveil.core.ui.components.ConnectionState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import com.justnpcx.starveil.core.model.LatencySample
import com.justnpcx.starveil.core.model.SubscriptionUserInfo
import com.justnpcx.starveil.core.data.entity.UsageSnapshotEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The kernel runs whatever config was built when the tunnel started, so a node
 * switch has to be applied to it — otherwise the dashboard names a node that is
 * not carrying the traffic, and every connection fails silently against the old
 * one. That is what happened on device.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModelTest {

    private val mainDispatcher = UnconfinedTestDispatcher()

    /** Advance just enough for the 250ms block retry; never until idle (loops never idle). */
    private fun advanceMain(ms: Long = 600L) {
        mainDispatcher.scheduler.advanceTimeBy(ms)
        mainDispatcher.scheduler.runCurrent()
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `auto mode cold connect picks the fastest node and connects`() = runBlocking {
        val preferences = FakePreferences(0)
        val kernel = RecordingKernel()
        val health = FakeNodeHealth(
            mapOf(
                ONE to listOf(LatencySample(atMs = 1_000L, latencyMs = 220)),
                TWO to listOf(LatencySample(atMs = 1_000L, latencyMs = 40)),
            ),
        )
        val viewModel = viewModel(
            preferences,
            kernel,
            nodes = listOf(profile(ONE, "one"), profile(TWO, "two")),
            nodeHealth = health,
        )

        viewModel.onCoreClick()

        assertEquals(ConnectionState.CONNECTED, viewModel.uiState.value.connectionState)
        assertEquals(1, kernel.starts)
        assertTrue(kernel.lastConfig.orEmpty().contains("\"server\":\"two.example\""))
        assertEquals(nodeName("two"), viewModel.uiState.value.selectedNodeName)
    }

    @Test
    fun `auto mode connect shows connecting while the kernel starts`() = runBlocking {
        val preferences = FakePreferences(0)
        val kernel = RecordingKernel().apply { gate = CompletableDeferred() }
        val viewModel = viewModel(
            preferences,
            kernel,
            nodes = listOf(profile(ONE, "one")),
        )

        viewModel.onCoreClick()
        assertEquals(ConnectionState.CONNECTING, viewModel.uiState.value.connectionState)
        assertTrue(viewModel.uiState.value.isBusy)

        kernel.gate!!.complete(Unit)
        yield()
        assertEquals(ConnectionState.CONNECTED, viewModel.uiState.value.connectionState)
    }

    @Test
    fun `switching node while connected restarts the kernel on the new node`() = runBlocking {
        val preferences = FakePreferences(ONE)
        val kernel = RecordingKernel()
        val viewModel = viewModel(preferences, kernel)

        viewModel.onCoreClick()
        assertEquals(ConnectionState.CONNECTED, viewModel.uiState.value.connectionState)
        assertEquals(1, kernel.starts)
        assertTrue(kernel.lastConfig.orEmpty().contains("\"server\":\"one.example\""))

        preferences.setSelectedProfileId(TWO)

        assertEquals(nodeName("two"), viewModel.uiState.value.selectedNodeName)
        assertEquals(ConnectionState.CONNECTED, viewModel.uiState.value.connectionState)
        assertEquals(2, kernel.starts)
        assertTrue(kernel.lastConfig.orEmpty().contains("\"server\":\"two.example\""))
    }

    @Test
    fun `switching node ends open connections only when the setting says so`() = runBlocking {
        // Off (the default): the restart is the whole change, and sockets
        // already established finish on the node they started on.
        val off = FakePreferences(ONE)
        val offKernel = RecordingKernel()
        val offViewModel = viewModel(off, offKernel)

        offViewModel.onCoreClick()
        off.setSelectedProfileId(TWO)

        assertEquals(0, offKernel.closeAlls)

        // On: the same switch first closes everything, then rebuilds.
        val on = FakePreferences(ONE, interruptOnSwitch = true)
        val onKernel = RecordingKernel()
        val onViewModel = viewModel(on, onKernel)

        onViewModel.onCoreClick()
        on.setSelectedProfileId(TWO)

        assertEquals(1, onKernel.closeAlls)
        assertEquals(2, onKernel.starts)
    }

    @Test
    fun `the node label keeps its flag when another setting changes`() = runBlocking {
        val preferences = FakePreferences(ONE)
        val viewModel = viewModel(
            preferences,
            RecordingKernel(),
            nodes = listOf(profile(ONE, "one", country = "US"), profile(TWO, "two")),
        )

        viewModel.onCoreClick()
        assertEquals("one", viewModel.uiState.value.selectedNodeName)

        // Any write re-reads the store, which re-emits the target even though
        // the target did not change. The label is rebuilt from the profile, and
        // on device it came back without the flag — the node tab still had one.
        preferences.setBlockAds(true)

        assertEquals("one", viewModel.uiState.value.selectedNodeName)
    }

    @Test
    fun `changing the preset while connected restarts the kernel on it`() = runBlocking {
        val preferences = FakePreferences(ONE)
        val kernel = RecordingKernel()
        val viewModel = viewModel(preferences, kernel)

        viewModel.onCoreClick()
        assertEquals(1, kernel.starts)

        // The policy is part of the config, so a tunnel already up is running
        // the old one until it is rebuilt.
        preferences.setRoutePreset(RoutePreset.GLOBAL_DIRECT)

        assertEquals(2, kernel.starts)
        assertTrue(kernel.lastConfig.orEmpty().contains("\"final\":\"direct\""))
    }

    @Test
    fun `subscribing does not restart the kernel`() = runBlocking {
        val kernel = RecordingKernel()

        viewModel(FakePreferences(ONE), kernel)

        // The flow replays the current selection on subscribe; that is not a
        // switch, so nothing should have been started.
        assertEquals(0, kernel.starts)
    }

    @Test
    fun `switching node while disconnected starts nothing`() = runBlocking {
        val preferences = FakePreferences(ONE)
        val kernel = RecordingKernel()
        val viewModel = viewModel(preferences, kernel)

        preferences.setSelectedProfileId(TWO)

        assertEquals(nodeName("two"), viewModel.uiState.value.selectedNodeName)
        assertEquals(0, kernel.starts)
    }

    @Test
    fun `always block starts a reject-everything config instead of the node`() = runBlocking {
        val kernel = RecordingKernel()
        val viewModel = viewModel(FakePreferences(ONE, KillSwitchMode.ALWAYS_BLOCK), kernel)

        viewModel.onCoreClick()

        assertEquals(ConnectionState.BLOCKED, viewModel.uiState.value.connectionState)
        // The node is never built: the block config has no outbound but
        // `block`, which is asserted where that config is built.
        assertEquals(0, kernel.starts)
        assertEquals(1, kernel.blocks)
        assertTrue(kernel.blocking.value)
    }

    @Test
    fun `always block that cannot start is disconnected, not blocked`() = runBlocking {
        val kernel = RecordingKernel().apply { blockFails = true }
        val viewModel = viewModel(FakePreferences(ONE, KillSwitchMode.ALWAYS_BLOCK), kernel)

        viewModel.onCoreClick()

        // The block was asked for but nothing enforces it, so the honest
        // state is "not connected" — the same rule disconnect() follows.
        assertEquals(ConnectionState.DISCONNECTED, viewModel.uiState.value.connectionState)
        assertEquals(DashboardNotice.KillSwitchFailed, viewModel.uiState.value.notice)
        assertEquals(false, kernel.blocking.value)
    }

    @Test
    fun `a connect the kernel refuses is disconnected, not blocked`() = runBlocking {
        val kernel = RecordingKernel().apply { refuseOnStart = true }
        val viewModel = viewModel(
            FakePreferences(ONE, KillSwitchMode.OFF, autoReconnect = false),
            kernel,
        )

        viewModel.onCoreClick()
        yield()

        assertEquals(ConnectionState.DISCONNECTED, viewModel.uiState.value.connectionState)
        assertTrue(viewModel.uiState.value.notice is DashboardNotice.KernelRefused)
    }

    @Test
    fun `a real connect failure increments the announcement counter once`() = runBlocking {
        val kernel = RecordingKernel().apply { refuseOnStart = true }
        val viewModel = viewModel(
            FakePreferences(ONE, KillSwitchMode.OFF, autoReconnect = false),
            kernel,
        )

        assertEquals(0, viewModel.uiState.value.connectFailureCount)
        viewModel.onCoreClick()
        yield()
        assertEquals(1, viewModel.uiState.value.connectFailureCount)

        // Re-reading the same state must not count as another failure.
        yield()
        assertEquals(1, viewModel.uiState.value.connectFailureCount)
    }

    @Test
    fun `cancelling a connect from outside does not count as a failure`() = runBlocking {
        val kernel = RecordingKernel().apply { gate = CompletableDeferred() }
        val viewModel = viewModel(
            FakePreferences(ONE, KillSwitchMode.OFF, autoReconnect = false),
            kernel,
        )

        viewModel.onCoreClick()
        assertEquals(ConnectionState.CONNECTING, viewModel.uiState.value.connectionState)
        assertEquals(0, viewModel.uiState.value.connectFailureCount)

        // The user stopped the tunnel from the tile/notification while the
        // attempt was still in flight: CONNECTING → DISCONNECTED with no notice.
        kernel.stopExternally()
        yield()
        assertEquals(ConnectionState.DISCONNECTED, viewModel.uiState.value.connectionState)
        assertNull(viewModel.uiState.value.notice)
        assertEquals(0, viewModel.uiState.value.connectFailureCount)

        kernel.gate!!.complete(Unit)
        yield()
    }

    @Test
    fun `a failure after the user cancelled that attempt is not announced`() = runBlocking {
        // E-G4: cancel sets cancelledByUser; the kernel's refusal of the same
        // attempt must stay silent. The next connect clears the flag.
        val kernel = RecordingKernel().apply {
            gate = CompletableDeferred()
            refuseOnStart = true
        }
        val viewModel = viewModel(
            FakePreferences(ONE, KillSwitchMode.OFF, autoReconnect = false),
            kernel,
        )

        viewModel.onCoreClick()
        assertEquals(ConnectionState.CONNECTING, viewModel.uiState.value.connectionState)
        kernel.stopExternally()
        yield()
        assertEquals(ConnectionState.DISCONNECTED, viewModel.uiState.value.connectionState)
        assertEquals(0, viewModel.uiState.value.connectFailureCount)

        // The in-flight attempt now returns a real refusal: same cycle, silent.
        kernel.gate!!.complete(Unit)
        yield()
        assertTrue(viewModel.uiState.value.notice is DashboardNotice.KernelRefused)
        assertEquals(0, viewModel.uiState.value.connectFailureCount)

        // A fresh connect starts a new cycle: its failure is announced once.
        viewModel.onCoreClick()
        yield()
        assertTrue(viewModel.uiState.value.notice is DashboardNotice.KernelRefused)
        assertEquals(1, viewModel.uiState.value.connectFailureCount)
    }

    @Test
    fun `a kernel drop while the user cancelled is not announced either`() = runBlocking {
        // E-G4 race: cancel and kernel error interleave. The cancel wins the
        // cycle, so neither the stop nor the failure increments the counter.
        val kernel = RecordingKernel().apply {
            gate = CompletableDeferred()
            crashOnStart = true
        }
        val viewModel = viewModel(
            FakePreferences(ONE, KillSwitchMode.OFF, autoReconnect = false),
            kernel,
        )

        viewModel.onCoreClick()
        kernel.stopExternally()
        yield()
        kernel.gate!!.complete(Unit)
        yield()
        assertEquals(ConnectionState.DISCONNECTED, viewModel.uiState.value.connectionState)
        assertEquals(0, viewModel.uiState.value.connectFailureCount)
    }

    @Test
    fun `block on disconnect swaps in a kernel that forwards nothing`() = runBlocking {
        val kernel = RecordingKernel()
        val viewModel = viewModel(FakePreferences(ONE, KillSwitchMode.BLOCK_ON_DISCONNECT), kernel)

        viewModel.onCoreClick() // connect
        assertEquals(ConnectionState.CONNECTED, viewModel.uiState.value.connectionState)

        viewModel.onCoreClick() // disconnect
        // Tearing the tunnel down here is the leak this mode exists to stop.
        assertEquals(ConnectionState.BLOCKED, viewModel.uiState.value.connectionState)
        assertEquals(1, kernel.blocks)
        assertTrue(kernel.blocking.value)
    }

    @Test
    fun `a drop switches to another node when the switch is on`() = runBlocking {
        val kernel = RecordingKernel()
        val preferences = FakePreferences(ONE, switchOnDrop = true)
        val viewModel = viewModel(preferences, kernel)

        viewModel.onCoreClick()
        assertEquals(ONE, preferences.selectedProfileId.first())

        kernel.crash()
        yield()

        // Retrying the node that just died is the least useful thing to do
        // with a drop, so the selection moved.
        assertEquals(TWO, preferences.selectedProfileId.first())
        assertEquals(2, kernel.starts)
    }

    @Test
    fun `with the switch off a drop retries the same node`() = runBlocking {
        val kernel = RecordingKernel()
        val preferences = FakePreferences(ONE, switchOnDrop = false)
        val viewModel = viewModel(preferences, kernel)

        viewModel.onCoreClick()
        kernel.crash()
        yield()

        assertEquals(ONE, preferences.selectedProfileId.first())
        assertEquals(2, kernel.starts)
    }

    @Test
    fun `a connect from outside the dashboard is reflected in the ui`() = runBlocking {
        val kernel = RecordingKernel()
        val viewModel = viewModel(FakePreferences(ONE), kernel)
        assertEquals(ConnectionState.DISCONNECTED, viewModel.uiState.value.connectionState)

        // The quick-settings tile: the kernel comes up and this view model
        // never hears about it through its own code path.
        kernel.start("{}")
        yield()

        assertEquals(ConnectionState.CONNECTED, viewModel.uiState.value.connectionState)
        assertEquals(nodeName("one"), viewModel.uiState.value.selectedNodeName)
    }

    @Test
    fun `a stop from outside the dashboard is reflected in the ui`() = runBlocking {
        val kernel = RecordingKernel()
        val viewModel = viewModel(FakePreferences(ONE, KillSwitchMode.OFF), kernel)
        viewModel.onCoreClick()
        assertEquals(ConnectionState.CONNECTED, viewModel.uiState.value.connectionState)

        // The notification's Disconnect: the kernel stops and this view model
        // never hears about it through its own code path.
        kernel.stop()
        yield()

        assertEquals(ConnectionState.DISCONNECTED, viewModel.uiState.value.connectionState)
    }

    @Test
    fun `a raw stop from outside leaves no block, so it is disconnected`() = runBlocking {
        val kernel = RecordingKernel()
        val viewModel = viewModel(
            FakePreferences(ONE, KillSwitchMode.BLOCK_ON_DISCONNECT),
            kernel,
        )
        viewModel.onCoreClick()

        // A bare stop, not the notification's Disconnect (which goes through
        // ConnectionController and therefore applies the policy). Nothing is
        // dropping packets here, so BLOCKED would be a claim about traffic
        // that nothing enforces.
        kernel.stop()
        yield()

        assertEquals(ConnectionState.DISCONNECTED, viewModel.uiState.value.connectionState)
    }

    @Test
    fun `a blackhole left by an outside disconnect is blocked`() = runBlocking {
        val kernel = RecordingKernel()
        val viewModel = viewModel(FakePreferences(ONE), kernel)
        viewModel.onCoreClick()

        // What ConnectionController.disconnect() does under the policy: the
        // kernel stops, the tun stays, and the bridge reports blocking.
        kernel.stopKeepingTunnel()
        yield()

        assertEquals(ConnectionState.BLOCKED, viewModel.uiState.value.connectionState)
    }

    @Test
    fun `with the kill switch off, disconnecting really disconnects`() = runBlocking {
        val kernel = RecordingKernel()
        val viewModel = viewModel(FakePreferences(ONE, KillSwitchMode.OFF), kernel)

        viewModel.onCoreClick()
        viewModel.onCoreClick()

        assertEquals(ConnectionState.DISCONNECTED, viewModel.uiState.value.connectionState)
        assertEquals(0, kernel.blocks)
    }

    @Test
    fun `a failed block on disconnect counts once and announces the kill switch failure`() = runBlocking {
        val kernel = RecordingKernel().apply { blockFails = true }
        val viewModel = viewModel(
            FakePreferences(ONE, KillSwitchMode.BLOCK_ON_DISCONNECT),
            kernel,
        )

        viewModel.onCoreClick() // connect
        assertEquals(ConnectionState.CONNECTED, viewModel.uiState.value.connectionState)
        assertEquals(0, viewModel.uiState.value.connectFailureCount)

        viewModel.onCoreClick() // disconnect: the blackhole cannot start
        advanceMain()

        assertEquals(ConnectionState.DISCONNECTED, viewModel.uiState.value.connectionState)
        assertEquals(DashboardNotice.KillSwitchFailed, viewModel.uiState.value.notice)
        assertEquals(1, viewModel.uiState.value.connectFailureCount)
    }

    @Test
    fun `a successful block on disconnect does not count as a failure`() = runBlocking {
        val kernel = RecordingKernel()
        val viewModel = viewModel(
            FakePreferences(ONE, KillSwitchMode.BLOCK_ON_DISCONNECT),
            kernel,
        )

        viewModel.onCoreClick() // connect
        viewModel.onCoreClick() // disconnect: the blackhole starts

        assertEquals(ConnectionState.BLOCKED, viewModel.uiState.value.connectionState)
        assertEquals(DashboardNotice.KillSwitchBlocking, viewModel.uiState.value.notice)
        assertEquals(0, viewModel.uiState.value.connectFailureCount)
    }

    @Test
    fun `a failed block after the user cancelled still counts and announces`() = runBlocking {
        val kernel = RecordingKernel().apply {
            gate = CompletableDeferred()
            blockFails = true
        }
        lateinit var controller: ConnectionController
        val viewModel = viewModel(
            FakePreferences(ONE, KillSwitchMode.BLOCK_ON_DISCONNECT, autoReconnect = false),
            kernel,
            connectionHook = { controller = it },
        )

        viewModel.onCoreClick() // connect, held at the kernel gate
        assertEquals(ConnectionState.CONNECTING, viewModel.uiState.value.connectionState)
        kernel.stopExternally() // user cancels the connect from outside
        advanceMain()
        assertEquals(ConnectionState.DISCONNECTED, viewModel.uiState.value.connectionState)
        assertEquals(0, viewModel.uiState.value.connectFailureCount)

        // A disconnect from another entry point (tile/widget/notification/
        // automation) now fails to block: the cancel must not silence a leak.
        val outcome = controller.disconnect()
        assertTrue(outcome is ConnectionOutcome.Blocked && !outcome.started)
        advanceMain()
        assertEquals(1, viewModel.uiState.value.connectFailureCount)
        assertEquals(DashboardNotice.KillSwitchFailed, viewModel.uiState.value.notice)

        // The in-flight connect now returns a refusal: it is still part of the
        // cancelled cycle, so it adds nothing.
        kernel.refuseOnStart = true
        kernel.gate!!.complete(Unit)
        advanceMain()
        assertEquals(1, viewModel.uiState.value.connectFailureCount)
    }

    @Test
    fun `disconnect events are counted once per sequence and only for failed blocks`() = runBlocking {
        val viewModel = viewModel(
            FakePreferences(ONE, KillSwitchMode.OFF),
            RecordingKernel(),
        )

        val failedLock = DisconnectEvent(
            seq = 1L,
            outcome = ConnectionOutcome.Blocked(started = false, cause = BlockCause.SITE_LOCKS),
        )
        viewModel.onDisconnectEvent(failedLock)
        assertEquals(1, viewModel.uiState.value.connectFailureCount)
        assertEquals(DashboardNotice.SiteLocksBlockFailed, viewModel.uiState.value.notice)
        assertEquals(ConnectionState.DISCONNECTED, viewModel.uiState.value.connectionState)

        // The same sequence again, and an older one, are ignored.
        viewModel.onDisconnectEvent(failedLock)
        viewModel.onDisconnectEvent(failedLock.copy(seq = 0L))
        assertEquals(1, viewModel.uiState.value.connectFailureCount)

        // A successful block does not count.
        viewModel.onDisconnectEvent(
            DisconnectEvent(2L, ConnectionOutcome.Blocked(started = true)),
        )
        assertEquals(1, viewModel.uiState.value.connectFailureCount)

        // The next distinct failed block counts once.
        viewModel.onDisconnectEvent(
            DisconnectEvent(
                3L,
                ConnectionOutcome.Blocked(started = false, cause = BlockCause.KILL_SWITCH),
            ),
        )
        assertEquals(2, viewModel.uiState.value.connectFailureCount)
        assertEquals(DashboardNotice.KillSwitchFailed, viewModel.uiState.value.notice)
    }

    @Test
    fun `restart publishes its internal disconnect only when the block fails`() = runBlocking {
        lateinit var controller: ConnectionController
        val kernel = RecordingKernel()
        viewModel(
            FakePreferences(ONE, KillSwitchMode.OFF, autoReconnect = false),
            kernel,
            connectionHook = { controller = it },
        )
        val events = mutableListOf<DisconnectEvent>()
        val job = launch(Dispatchers.Unconfined) {
            controller.disconnectEvents.collect { events += it }
        }

        controller.restart()
        assertEquals(0, events.size)

        // A restart that ends in a failed block is a leak and is published.
        val failingKernel = RecordingKernel().apply { blockFails = true }
        lateinit var failing: ConnectionController
        viewModel(
            FakePreferences(ONE, KillSwitchMode.ALWAYS_BLOCK, autoReconnect = false),
            failingKernel,
            connectionHook = { failing = it },
        )
        val failingEvents = mutableListOf<DisconnectEvent>()
        val failingJob = launch(Dispatchers.Unconfined) {
            failing.disconnectEvents.collect { failingEvents += it }
        }
        val result = failing.restart()
        assertTrue(result is ConnectionOutcome.Blocked && !result.started)
        assertEquals(1, failingEvents.size)
        val outcome = failingEvents.single().outcome
        assertTrue(outcome is ConnectionOutcome.Blocked && !outcome.started)
        job.cancel()
        failingJob.cancel()
    }

    @Test
    fun `a dropped tunnel is reconnected when auto-reconnect is on`() = runBlocking {
        val kernel = RecordingKernel()
        val viewModel = viewModel(FakePreferences(ONE, autoReconnect = true), kernel)

        viewModel.onCoreClick()
        assertEquals(ConnectionState.CONNECTED, viewModel.uiState.value.connectionState)
        assertEquals(1, kernel.starts)

        kernel.crash()

        // The kernel died under a believed-connected dashboard; bring it back
        // rather than leaving a stale CONNECTED label over a dead tunnel.
        assertEquals(ConnectionState.CONNECTED, viewModel.uiState.value.connectionState)
        assertEquals(2, kernel.starts)
    }

    @Test
    fun `a rebuild re-arms the one-shot auto-reconnect`() = runBlocking {
        val kernel = RecordingKernel()
        val preferences = FakePreferences(ONE, autoReconnect = true, switchOnDrop = false)
        val viewModel = viewModel(preferences, kernel)

        viewModel.onCoreClick()
        assertEquals(1, kernel.starts)

        // The drop spends the one retry.
        kernel.crash()
        assertEquals(2, kernel.starts)
        assertEquals(ConnectionState.CONNECTED, viewModel.uiState.value.connectionState)

        // A rebuild is the user's policy change, not a retry: it has to leave
        // the retry armed, or one early drop would disable recovery for the
        // rest of the session.
        preferences.setRoutePreset(RoutePreset.GLOBAL_DIRECT)
        assertEquals(3, kernel.starts)

        kernel.crash()
        assertEquals(
            "the rebuild must have re-armed the retry",
            4,
            kernel.starts,
        )
        assertEquals(ConnectionState.CONNECTED, viewModel.uiState.value.connectionState)
    }

    @Test
    fun `a dropped tunnel stays down when auto-reconnect is off`() = runBlocking {
        val kernel = RecordingKernel()
        val viewModel = viewModel(FakePreferences(ONE, autoReconnect = false), kernel)

        viewModel.onCoreClick()
        kernel.crash()

        assertEquals(ConnectionState.BLOCKED, viewModel.uiState.value.connectionState)
        assertEquals(1, kernel.starts)
    }

    @Test
    fun `a second drop after an auto-reconnect is not retried`() = runBlocking {
        val kernel = RecordingKernel()
        val viewModel = viewModel(FakePreferences(ONE, autoReconnect = true), kernel)

        viewModel.onCoreClick() // starts = 1
        kernel.crash() // one auto-reconnect -> starts = 2
        assertEquals(2, kernel.starts)

        kernel.crash() // budget spent: give up rather than loop

        assertEquals(2, kernel.starts)
        assertEquals(ConnectionState.BLOCKED, viewModel.uiState.value.connectionState)
        // E-G4: GiveUp is a real kernel failure and is announced once.
        assertEquals(1, viewModel.uiState.value.connectFailureCount)
    }

    @Test
    fun `a user connect re-arms the auto-reconnect`() = runBlocking {
        val kernel = RecordingKernel()
        val viewModel = viewModel(FakePreferences(ONE, autoReconnect = true), kernel)

        viewModel.onCoreClick() // starts = 1
        kernel.crash() // auto-reconnect -> starts = 2, budget spent
        assertEquals(2, kernel.starts)

        viewModel.onCoreClick() // user disconnects
        viewModel.onCoreClick() // user connects again -> starts = 3, budget re-armed
        assertEquals(3, kernel.starts)

        kernel.crash() // a fresh drop gets its own attempt -> starts = 4

        assertEquals(4, kernel.starts)
    }

    @Test
    fun `a crash while disconnected is not a drop to recover from`() = runBlocking {
        val kernel = RecordingKernel()
        val viewModel = viewModel(FakePreferences(ONE, autoReconnect = true), kernel)

        // Never connected: the UI is DISCONNECTED, so a kernel error is not a
        // lost tunnel and must not start one.
        kernel.crash()

        assertEquals(0, kernel.starts)
        assertEquals(ConnectionState.DISCONNECTED, viewModel.uiState.value.connectionState)
    }

    @Test
    fun `connecting through a urltest group builds the group config`() = runBlocking {
        val kernel = RecordingKernel()
        val preferences = FakePreferences(0L)
        val groups = FakeGroups(listOf(group(SUB, GroupMode.URL_TEST, listOf(ONE, TWO))))
        preferences.setSelectedGroupId(SUB)
        val viewModel = viewModel(preferences, kernel, groups)

        viewModel.onCoreClick()

        assertEquals(ConnectionState.CONNECTED, viewModel.uiState.value.connectionState)
        assertEquals(1, kernel.starts)
        val config = kernel.lastConfig.orEmpty()
        assertTrue(config.contains("\"type\":\"urltest\""))
        // Both members are in the config, so the kernel has something to pick
        // between — that is the whole point of connecting through a group.
        assertTrue(config.contains("one.example"))
        assertTrue(config.contains("two.example"))
        assertEquals("sub", viewModel.uiState.value.selectedNodeName)
    }

    @Test
    fun `connecting through a selector group emits a selector`() = runBlocking {
        val kernel = RecordingKernel()
        val preferences = FakePreferences(0L)
        val groups = FakeGroups(listOf(group(SUB, GroupMode.SELECTOR, listOf(ONE, TWO))))
        preferences.setSelectedGroupId(SUB)
        val viewModel = viewModel(preferences, kernel, groups)

        viewModel.onCoreClick()

        assertEquals(1, kernel.starts)
        assertTrue(kernel.lastConfig.orEmpty().contains("\"type\":\"selector\""))
    }

    @Test
    fun `a manual group is not a connection target`() = runBlocking {
        // A manual group is a folder. Connecting "through" it is meaningless,
        // so it must be refused rather than quietly connecting to a member.
        val kernel = RecordingKernel()
        val preferences = FakePreferences(0L)
        val groups = FakeGroups(listOf(group(SUB, GroupMode.MANUAL, listOf(ONE))))
        preferences.setSelectedGroupId(SUB)
        val viewModel = viewModel(preferences, kernel, groups)

        viewModel.onCoreClick()

        assertEquals(0, kernel.starts)
        assertEquals(ConnectionState.DISCONNECTED, viewModel.uiState.value.connectionState)
        assertEquals(DashboardNotice.NoTarget, viewModel.uiState.value.notice)
    }

    @Test
    fun `a group with no members left is not a connection target`() = runBlocking {
        val kernel = RecordingKernel()
        val preferences = FakePreferences(0L)
        val groups = FakeGroups(listOf(group(SUB, GroupMode.URL_TEST, emptyList())))
        preferences.setSelectedGroupId(SUB)
        val viewModel = viewModel(preferences, kernel, groups)

        viewModel.onCoreClick()

        assertEquals(0, kernel.starts)
        assertEquals(DashboardNotice.NoTarget, viewModel.uiState.value.notice)
    }

    @Test
    fun `switching from a node to a group while connected reconnects exactly once`() = runBlocking {
        // The node and the group are one stored choice, so this is a single
        // change of target. Watching them as two flows used to make it two,
        // tearing the tunnel down twice.
        val kernel = RecordingKernel()
        val preferences = FakePreferences(ONE)
        val groups = FakeGroups(listOf(group(SUB, GroupMode.URL_TEST, listOf(ONE, TWO))))
        val viewModel = viewModel(preferences, kernel, groups)

        viewModel.onCoreClick()
        assertEquals(1, kernel.starts)
        assertTrue(kernel.lastConfig.orEmpty().contains("\"server\":\"one.example\""))

        preferences.setSelectedGroupId(SUB)

        assertEquals(2, kernel.starts)
        assertEquals(ConnectionState.CONNECTED, viewModel.uiState.value.connectionState)
        assertTrue(kernel.lastConfig.orEmpty().contains("\"type\":\"urltest\""))
        assertEquals("sub", viewModel.uiState.value.selectedNodeName)
    }

    @Test
    fun `a leak found while connected turns the core into a warning`() = runBlocking {
        val preferences = FakePreferences(ONE)
        val viewModel = viewModel(preferences, RecordingKernel())
        viewModel.onCoreClick()
        yield()
        assertEquals(ConnectionState.CONNECTED, viewModel.uiState.value.coreState)

        preferences.reportLeak(LeakCheckRecord(checkedAtEpochMs = 1L, leaking = true))
        yield()

        // The tunnel is still up and still carrying traffic: this is a warning,
        // not a failure, so the underlying state must not change.
        assertEquals(ConnectionState.CONNECTED, viewModel.uiState.value.connectionState)
        assertEquals(ConnectionState.WARNING, viewModel.uiState.value.coreState)
    }

    @Test
    fun `a leak only warns while there is a tunnel to warn about`() {
        // Pure mapping — no tunnel up means nothing to be warned about, however
        // stale the last self-check is.
        val leaking = DashboardUiState(leakDetected = true)

        assertEquals(ConnectionState.DISCONNECTED, leaking.coreState)
        assertEquals(
            ConnectionState.WARNING,
            leaking.copy(connectionState = ConnectionState.CONNECTED).coreState,
        )
        assertEquals(
            ConnectionState.BLOCKED,
            leaking.copy(connectionState = ConnectionState.BLOCKED).coreState,
        )
        assertEquals(
            ConnectionState.CONNECTING,
            leaking.copy(connectionState = ConnectionState.CONNECTING).coreState,
        )
    }

    @Test
    fun `an automatic reconnect says why it is retrying`() = runBlocking {
        val kernel = RecordingKernel()
        // Node switching off, so the notice is the plain retry one. The
        // switching path has its own notice and its own test.
        val viewModel = viewModel(
            FakePreferences(ONE, autoReconnect = true, switchOnDrop = false),
            kernel,
        )
        viewModel.onCoreClick()
        assertEquals(ConnectionState.CONNECTED, viewModel.uiState.value.connectionState)

        // Hold the retry open so the in-flight state can be inspected; in
        // production that window is however long the kernel takes to start.
        kernel.gate = CompletableDeferred()
        kernel.crash()
        yield()

        assertEquals(ConnectionState.CONNECTING, viewModel.uiState.value.connectionState)
        val notice = viewModel.uiState.value.notice
        // Setting the notice and then calling connect() used to wipe it on the
        // next line, so the user saw a core spinning with no explanation.
        // The notice is now data, so this asserts the *reason* rather than
        // grepping the sentence for a word — which is what the old string
        // version of this test had to do.
        assertEquals(DashboardNotice.TunnelReconnecting, notice)

        kernel.gate!!.complete(Unit)
        yield()
        // And it must not outlive the attempt it described.
        assertEquals(ConnectionState.CONNECTED, viewModel.uiState.value.connectionState)
        assertNull(viewModel.uiState.value.notice)
    }

    @Test
    fun `the dashboard carries the selected node's health`() = runBlocking {
        // §7.2's curve is about a node, so the dashboard reads the same history
        // the Nodes tab draws its card from.
        val samples = listOf(
            LatencySample(atMs = 1_000L, latencyMs = 100),
            LatencySample(atMs = 2_000L, latencyMs = 200),
        )
        val viewModel = viewModel(
            preferences = FakePreferences(ONE),
            kernel = RecordingKernel(),
            nodeHealth = FakeNodeHealth(mapOf(ONE to samples)),
        )
        yield()

        val health = viewModel.uiState.value.health
        assertNotNull("expected the selected node's health", health)
        assertEquals(2, health!!.samples.size)
    }

    @Test
    fun `a node with no history is collecting, not absent`() = runBlocking {
        // "Nothing measured yet" and "no curve at all" are different, and the
        // chart says the first in words. Returning null here would leave the
        // area blank instead.
        val viewModel = viewModel(
            preferences = FakePreferences(ONE),
            kernel = RecordingKernel(),
            nodeHealth = FakeNodeHealth(emptyMap()),
        )
        yield()

        val health = viewModel.uiState.value.health
        assertNotNull(health)
        assertTrue(health!!.collecting)
    }

    @Test
    fun `a group target has no curve of its own`() = runBlocking {
        val preferences = FakePreferences(ONE)
        val viewModel = viewModel(preferences, RecordingKernel())
        yield()

        preferences.setSelectedGroupId(GROUP_ID)
        yield()

        assertNull(viewModel.uiState.value.health)
    }

    @Test
    fun `a stale selection has no curve`() = runBlocking {
        // A subscription refresh replaces a group's nodes with new ids, so the
        // selection can point at a node that is gone while its samples are
        // still in the window. Drawing those would describe something that is
        // gone — and it did, on device.
        val samples = listOf(LatencySample(atMs = 1_000L, latencyMs = 100))
        val viewModel = viewModel(
            preferences = FakePreferences(STALE_ID),
            kernel = RecordingKernel(),
            nodeHealth = FakeNodeHealth(mapOf(STALE_ID to samples)),
        )
        yield()

        assertNull(viewModel.uiState.value.health)
    }

    @Test
    fun `a successful exit probe overwrites stale unreachable health`() = runBlocking {
        val health = FakeNodeHealth()
        val viewModel = viewModel(
            preferences = FakePreferences(ONE),
            kernel = RecordingKernel(),
            nodeHealth = health,
        )

        viewModel.recordExitReached(ExitInfo(address = "203.0.113.8", rttMs = 73, atEpochMs = 1_234L))

        assertEquals(listOf(FakeNodeHealth.Recorded(ONE, 73, 1_234L, 10)), health.recorded)
    }

    @Test
    fun `a failed exit chain reads as unmeasured until a probe answers`() = runBlocking {
        var answer: ExitInfo? = null
        val probe = object : ExitProbe(AppLogSink()) {
            override suspend fun probe(): ExitInfo? = answer
        }
        val viewModel = viewModel(FakePreferences(ONE), RecordingKernel(), exitProbe = probe)

        viewModel.onCoreClick()
        yield()
        assertEquals(ConnectionState.CONNECTED, viewModel.uiState.value.connectionState)
        // The first round runs as soon as the tunnel is up: no grace period, so
        // a chain that fails immediately reads as unmeasured immediately.
        assertTrue(viewModel.uiState.value.exitProbeFailed)
        assertNull(viewModel.uiState.value.exit)

        // A tap on the card runs the chain now instead of waiting out the loop.
        viewModel.retryExitProbe()
        yield()
        assertTrue(viewModel.uiState.value.exitProbeFailed)

        answer = ExitInfo(address = "203.0.113.9", rttMs = 42, atEpochMs = 1_000L)
        viewModel.retryExitProbe()
        yield()
        assertEquals("203.0.113.9", viewModel.uiState.value.exit?.address)
        assertFalse(viewModel.uiState.value.exitProbeFailed)
    }

    @Test
    fun `switching node drops the previous exit before the new one answers`() = runBlocking {
        var answer: ExitInfo? = ExitInfo("203.0.113.9", 42, 1_000L)
        val probe = object : ExitProbe(AppLogSink()) {
            override suspend fun probe(): ExitInfo? = answer
        }
        val preferences = FakePreferences(ONE)
        val viewModel = viewModel(preferences, RecordingKernel(), exitProbe = probe)

        viewModel.onCoreClick()
        yield()
        assertEquals("203.0.113.9", viewModel.uiState.value.exit?.address)

        // The next tunnel has a different exit; until it is measured, the old
        // address describes nothing on screen.
        answer = null
        preferences.setSelectedProfileId(TWO)
        assertNull(viewModel.uiState.value.exit)
        assertNull(viewModel.uiState.value.exitSmoothedRttMs)
    }

    @Test
    fun `a stored exit and session survive a new view model`() = runBlocking {
        val preferences = FakePreferences(ONE)
        preferences.storeLastExit(ExitSnapshot("203.0.113.8", 42))
        preferences.storeSessionStart(1_700_000_000_000L)

        val viewModel = viewModel(preferences, RecordingKernel())
        yield()

        assertEquals(ExitSnapshot("203.0.113.8", 42), viewModel.uiState.value.lastExit)
        assertEquals(1_700_000_000_000L, viewModel.uiState.value.sessionStartedAt)
    }

    @Test
    fun `connecting records the session start`() = runBlocking {
        val preferences = FakePreferences(ONE)
        val viewModel = viewModel(preferences, RecordingKernel())

        viewModel.onCoreClick()
        yield()

        assertTrue(preferences.storedSessionStart > 0L)
        assertEquals(preferences.storedSessionStart, viewModel.uiState.value.sessionStartedAt)
    }

    @Test
    fun `a successful probe stores the exit for the disconnected card`() = runBlocking {
        val probe = object : ExitProbe(AppLogSink()) {
            override suspend fun probe(): ExitInfo? = ExitInfo("203.0.113.9", 42, 1_000L)
        }
        val preferences = FakePreferences(ONE)
        val viewModel = viewModel(preferences, RecordingKernel(), exitProbe = probe)

        viewModel.onCoreClick()
        yield()

        val stored = preferences.storedLastExit
        assertEquals("203.0.113.9", stored?.address)
        assertEquals(42L, stored?.rttMs)
        // The clock is stored with the value: the disconnected card's three
        // rows are one session's facts.
        assertEquals(preferences.storedSessionStart, stored?.sessionStartedAt)
        assertEquals(stored, viewModel.uiState.value.lastExit)
    }

    @Test
    fun `disconnecting keeps the last exit but clears the live one`() = runBlocking {
        val probe = object : ExitProbe(AppLogSink()) {
            override suspend fun probe(): ExitInfo? = ExitInfo("203.0.113.9", 42, 1_000L)
        }
        val viewModel = viewModel(FakePreferences(ONE), RecordingKernel(), exitProbe = probe)

        viewModel.onCoreClick()
        yield()
        assertNotNull(viewModel.uiState.value.exit)

        viewModel.onCoreClick()
        yield()

        assertNull(viewModel.uiState.value.exit)
        assertEquals("203.0.113.9", viewModel.uiState.value.lastExit?.address)
    }

    @Test
    fun `recent rows exclude the current node and keep the newest three`() = runBlocking {
        val a = profile(ONE, "one")
        val b = profile(TWO, "two")
        val c = profile(THREE, "three")
        val preferences = FakePreferences(ONE)
        preferences.storeRecentUses(
            listOf(
                RecentNodeUse(a.nodeKey, 300),
                RecentNodeUse(b.nodeKey, 200),
                RecentNodeUse(c.nodeKey, 100),
            ),
        )

        val viewModel = viewModel(preferences, RecordingKernel(), nodes = listOf(a, b, c))
        yield()

        // ONE is current, so the shelf is the other two in use order.
        assertEquals(
            listOf("two", "three"),
            viewModel.uiState.value.recentNodes.map { it.profile.name },
        )
    }

    @Test
    fun `tapping a recent node makes it current and drops it from the shelf`() = runBlocking {
        val a = profile(ONE, "one")
        val b = profile(TWO, "two")
        val c = profile(THREE, "three")
        val preferences = FakePreferences(ONE)
        preferences.storeRecentUses(
            listOf(
                RecentNodeUse(a.nodeKey, 300),
                RecentNodeUse(b.nodeKey, 200),
                RecentNodeUse(c.nodeKey, 100),
            ),
        )
        val viewModel = viewModel(preferences, RecordingKernel(), nodes = listOf(a, b, c))
        yield()

        viewModel.selectNode(TWO)
        yield()

        assertEquals(TWO, preferences.selectedProfileId.first())
        assertEquals(
            listOf("one", "three"),
            viewModel.uiState.value.recentNodes.map { it.profile.name },
        )
    }

    @Test
    fun `connecting records the node as recently used`() = runBlocking {
        val preferences = FakePreferences(ONE)
        val viewModel = viewModel(preferences, RecordingKernel())

        viewModel.onCoreClick()
        yield()

        assertEquals(
            listOf(profile(ONE, "one").nodeKey),
            preferences.storedRecentUses.map { it.nodeKey },
        )
    }

    @Test
    fun `a use whose node is gone never reaches the shelf`() = runBlocking {
        val preferences = FakePreferences(ONE)
        preferences.storeRecentUses(
            listOf(RecentNodeUse("VLESS|gone.example|443|gone", 100)),
        )

        val viewModel = viewModel(
            preferences,
            RecordingKernel(),
            nodes = listOf(profile(ONE, "one"), profile(TWO, "two")),
        )
        yield()

        assertTrue(viewModel.uiState.value.recentNodes.isEmpty())
    }

    @Test
    fun `switching node keeps the last usage value and marks it updating`() = runBlocking {
        val one = profile(ONE, "one").copy(groupId = 11L)
        val two = profile(TWO, "two").copy(groupId = 22L)
        val preferences = FakePreferences(ONE)
        preferences.storeUsage(
            mapOf(11L to SubscriptionUserInfo(totalBytes = 1_000L, uploadBytes = 100L)),
        )
        val viewModel = viewModel(preferences, RecordingKernel(), nodes = listOf(one, two))
        yield()
        assertEquals(1_000L, viewModel.uiState.value.subscriptionUsage?.totalBytes)

        preferences.setSelectedProfileId(TWO)
        yield()

        // The new node's group has no quota header; the last value stays on
        // screen and the subline only says it is updating.
        assertEquals(1_000L, viewModel.uiState.value.subscriptionUsage?.totalBytes)
        assertTrue(viewModel.uiState.value.usageUpdating)
    }

    @Test
    fun `today usage is kept across a switch and only missing when never obtained`() = runBlocking {
        val today = java.time.LocalDate.now().toEpochDay()
        val one = profile(ONE, "one").copy(groupId = 11L)
        val two = profile(TWO, "two").copy(groupId = 22L)
        val preferences = FakePreferences(ONE)
        preferences.storeUsage(
            mapOf(11L to SubscriptionUserInfo(uploadBytes = 500L, downloadBytes = 0L)),
        )
        preferences.storeHistory(
            11L,
            listOf(
                UsageSnapshotEntity(11L, today - 1, usedBytes = 1_000L, recordedAt = 1L),
                UsageSnapshotEntity(11L, today, usedBytes = 1_500L, recordedAt = 2L),
            ),
        )
        val viewModel = viewModel(preferences, RecordingKernel(), nodes = listOf(one, two))
        yield()
        assertEquals(500L, viewModel.uiState.value.todayUsedBytes)

        preferences.setSelectedProfileId(TWO)
        yield()
        assertEquals(500L, viewModel.uiState.value.todayUsedBytes)

        // A fresh install with no history is the only case that has no number.
        val fresh = viewModel(FakePreferences(ONE), RecordingKernel(), nodes = listOf(one, two))
        yield()
        assertNull(fresh.uiState.value.todayUsedBytes)
        assertNull(fresh.uiState.value.subscriptionUsage)
    }

    @Test
    fun `subscription card metadata follows the current target group`() = runBlocking {
        val node = profile(ONE, "one").copy(groupId = SUB)
        val group = ProxyGroup(
            id = SUB,
            name = "My Sub",
            mode = GroupMode.MANUAL,
            profileIds = listOf(ONE),
            subscriptionUrl = "https://sub.example.com/x",
        )
        val preferences = FakePreferences(ONE)
        preferences.storeSubscriptionRefreshed(SUB, 12_345L)
        val viewModel = viewModel(
            preferences,
            RecordingKernel(),
            groups = FakeGroups(listOf(group)),
            nodes = listOf(node, profile(TWO, "two")),
        )
        yield()

        val state = viewModel.uiState.value
        assertEquals(ProfileType.VLESS, state.selectedProtocol)
        assertEquals("My Sub", state.subscriptionName)
        assertEquals(12_345L, state.subscriptionRefreshedAt)
        assertTrue(state.subscriptionRefreshable)

        // A manual node has no subscription group: name stays null and the
        // refresh button is not offered.
        preferences.setSelectedProfileId(TWO)
        yield()
        assertNull(viewModel.uiState.value.subscriptionName)
        assertFalse(viewModel.uiState.value.subscriptionRefreshable)
    }

    @Test
    fun `subscription count and host-like name feed the multi-subscription title`() = runBlocking {
        val node = profile(ONE, "one").copy(groupId = SUB)
        val hostNamed = ProxyGroup(
            id = SUB,
            name = "api.example.com",
            mode = GroupMode.MANUAL,
            profileIds = listOf(ONE),
            subscriptionUrl = "https://api.example.com/sub",
        )
        val second = ProxyGroup(
            id = 999L,
            name = "Second Sub",
            mode = GroupMode.MANUAL,
            profileIds = emptyList(),
            subscriptionUrl = "https://second.example.com/sub",
        )
        val preferences = FakePreferences(ONE)
        val viewModel = viewModel(
            preferences,
            RecordingKernel(),
            groups = FakeGroups(listOf(hostNamed, second)),
            nodes = listOf(node, profile(TWO, "two")),
        )
        yield()

        val state = viewModel.uiState.value
        assertEquals(2, state.subscriptionCount)
        assertEquals("api.example.com", state.subscriptionName)
        assertTrue(state.subscriptionNameIsHost)

        val named = ProxyGroup(
            id = SUB,
            name = "工作订阅",
            mode = GroupMode.MANUAL,
            profileIds = listOf(ONE),
            subscriptionUrl = "https://api.example.com/sub",
        )
        val namedVm = viewModel(
            FakePreferences(ONE),
            RecordingKernel(),
            groups = FakeGroups(listOf(named, second)),
            nodes = listOf(node, profile(TWO, "two")),
        )
        yield()
        assertEquals(2, namedVm.uiState.value.subscriptionCount)
        assertFalse(namedVm.uiState.value.subscriptionNameIsHost)
    }

    @Test
    fun `refreshSubscription calls the refresher for the target group and shows a marker`() = runBlocking {
        val node = profile(ONE, "one").copy(groupId = SUB)
        val group = ProxyGroup(
            id = SUB,
            name = "My Sub",
            mode = GroupMode.MANUAL,
            profileIds = listOf(ONE),
            subscriptionUrl = "https://sub.example.com/x",
        )
        val gate = CompletableDeferred<Boolean>()
        var called: Pair<Long, String>? = null
        val refresher = SubscriptionRefresher { groupId, url ->
            called = groupId to url
            gate.await()
        }
        val viewModel = viewModel(
            FakePreferences(ONE),
            RecordingKernel(),
            groups = FakeGroups(listOf(group)),
            nodes = listOf(node),
            subscriptionRefresher = refresher,
        )
        yield()

        viewModel.refreshSubscription()
        yield()
        assertEquals(SUB to "https://sub.example.com/x", called)
        assertTrue(viewModel.uiState.value.subscriptionRefreshing)

        gate.complete(false)
        yield()
        assertFalse(viewModel.uiState.value.subscriptionRefreshing)
    }

    @Test
    fun `recent nodes carry their use time and subscription name`() = runBlocking {
        val a = profile(ONE, "one").copy(groupId = SUB)
        val b = profile(TWO, "two")
        val group = ProxyGroup(
            id = SUB,
            name = "My Sub",
            mode = GroupMode.MANUAL,
            profileIds = listOf(ONE),
            subscriptionUrl = "https://sub.example.com/x",
        )
        val preferences = FakePreferences(THREE)
        preferences.storeRecentUses(
            listOf(
                RecentNodeUse(a.nodeKey, 500L),
                RecentNodeUse(b.nodeKey, 400L),
            ),
        )
        val viewModel = viewModel(
            preferences,
            RecordingKernel(),
            groups = FakeGroups(listOf(group)),
            nodes = listOf(a, b, profile(THREE, "three")),
        )
        yield()

        val recent = viewModel.uiState.value.recentNodes
        assertEquals(listOf("one", "two"), recent.map { it.profile.name })
        assertEquals(500L, recent[0].atEpochMs)
        assertEquals("My Sub", recent[0].subscriptionName)
        assertEquals(400L, recent[1].atEpochMs)
        assertNull(recent[1].subscriptionName)
    }

    @Test
    fun `connecting a v6-only WireGuard node puts IPv6 in the tun even without network IPv6`() = runBlocking {
        val wg = Profile(
            id = ONE,
            name = "wg",
            type = ProfileType.WIREGUARD,
            server = "198.51.100.10",
            port = 51820,
            settings = WireGuardSettings(
                privateKey = "PLACEHOLDER_PRIVATE_KEY_NOT_REAL",
                address = listOf("2001:db8:1:2::3/64"),
                peers = listOf(
                    WireGuardPeer(
                        publicKey = "PLACEHOLDER_PUBLIC_KEY_NOT_REAL",
                        endpointAddress = "198.51.100.10",
                        endpointPort = 51820,
                        allowedIps = listOf("::/1", "8000::/1"),
                        persistentKeepalive = 15,
                    ),
                ),
                dns = listOf("2001:db8::53", "2001:db8:1::53"),
            ),
        )
        val kernel = RecordingKernel()
        val viewModel = viewModel(FakePreferences(ONE), kernel, nodes = listOf(wg))

        viewModel.onCoreClick()
        yield()

        assertEquals(ConnectionState.CONNECTED, viewModel.uiState.value.connectionState)
        val config = kernel.lastConfig.orEmpty()
        assertTrue(config.contains("\"fdfe:dcba:9876::1/126\""))
        assertTrue(config.contains("\"strategy\":\"prefer_ipv6\""))
        assertTrue(config.contains("\"detour\":\"proxy\""))
    }

    @Test
    fun `connecting a v6-only WireGuard node without DNS reports the DNS notice`() = runBlocking {
        val wg = Profile(
            id = ONE,
            name = "wg",
            type = ProfileType.WIREGUARD,
            server = "198.51.100.10",
            port = 51820,
            settings = WireGuardSettings(
                privateKey = "PLACEHOLDER_PRIVATE_KEY_NOT_REAL",
                address = listOf("2001:db8:1:2::3/64"),
                peers = listOf(
                    WireGuardPeer(
                        publicKey = "PLACEHOLDER_PUBLIC_KEY_NOT_REAL",
                        endpointAddress = "198.51.100.10",
                        endpointPort = 51820,
                        allowedIps = listOf("::/1", "8000::/1"),
                    ),
                ),
            ),
        )
        val kernel = RecordingKernel()
        val viewModel = viewModel(FakePreferences(ONE), kernel, nodes = listOf(wg))

        viewModel.onCoreClick()
        yield()

        assertEquals(ConnectionState.DISCONNECTED, viewModel.uiState.value.connectionState)
        assertEquals(DashboardNotice.WireGuardDnsMissing, viewModel.uiState.value.notice)
        assertEquals(0, kernel.starts)
    }

    @Test
    fun `connect emits ssh-in node users and auth_user rules for all profiles and fixes snapshot`() = runBlocking {
        val session = SshInSession()
        val one = profile(ONE, "one")
        val two = profile(TWO, "two")
        val kernel = RecordingKernel()
        val viewModel = viewModel(
            FakePreferences(ONE),
            kernel,
            nodes = listOf(one, two),
            sshInSession = session,
        )

        viewModel.onCoreClick()
        yield()

        val config = kernel.lastConfig.orEmpty()
        val userOne = SshInSession.nodeUsername(one.nodeKey)
        val userTwo = SshInSession.nodeUsername(two.nodeKey)
        assertTrue(config.contains("\"username\":\"$userOne\""))
        assertTrue(config.contains("\"username\":\"$userTwo\""))
        assertTrue(config.contains("\"auth_user\":[\"$userOne\"],\"action\":\"route\",\"outbound\":\"ssh-node-out-0\""))
        assertTrue(config.contains("\"auth_user\":[\"$userTwo\"],\"action\":\"route\",\"outbound\":\"ssh-node-out-1\""))
        assertEquals(setOf(one.nodeKey, two.nodeKey), session.snapshotNodeIds())
        assertNotNull(session.endpointForNode(one.nodeKey))
    }

    @Test
    fun `home stays loading until the first profile read lands`() = runBlocking {
        val profiles = GatedProfiles()
        val viewModel = viewModel(
            FakePreferences(ONE),
            RecordingKernel(),
            profilesRepo = profiles,
        )

        assertTrue(viewModel.uiState.value.initialLoading)
        assertNull(viewModel.uiState.value.selectedNodeName)
        assertTrue(viewModel.uiState.value.pickerNodes.isEmpty())

        profiles.emit(listOf(profile(ONE, "one"), profile(TWO, "two")))
        yield()

        assertFalse(viewModel.uiState.value.initialLoading)
        assertEquals("one", viewModel.uiState.value.selectedNodeName)
        assertEquals(2, viewModel.uiState.value.pickerNodes.size)
    }

    @Test
    fun `an empty library finishes loading instead of staying blank`() = runBlocking {
        val viewModel = viewModel(FakePreferences(0), RecordingKernel(), nodes = emptyList())

        assertFalse(viewModel.uiState.value.initialLoading)
        assertNull(viewModel.uiState.value.selectedNodeName)
        assertTrue(viewModel.uiState.value.pickerNodes.isEmpty())
    }

    @Test
    fun `node probes are marked once and automatic retries are deduplicated per node`() = runBlocking {
        val viewModel = viewModel(FakePreferences(ONE), RecordingKernel())
        assertTrue(viewModel.beginNodeTest(TWO, auto = true))
        assertTrue(TWO in viewModel.uiState.value.testingNodeIds)
        assertFalse(viewModel.beginNodeTest(TWO, auto = true))
        viewModel.endNodeTest(TWO)
        assertFalse(TWO in viewModel.uiState.value.testingNodeIds)
        // A manual retest is allowed even for the same node.
        assertTrue(viewModel.beginNodeTest(TWO))
        viewModel.endNodeTest(TWO)
        assertFalse(viewModel.beginNodeTest(TWO, auto = true))
    }

    /** The exit probe is a network call; the tests here are not about it. */
    private object NoExit : ExitProbe(AppLogSink()) {
        override suspend fun probe(): ExitInfo? = null
    }

    private fun viewModel(
        preferences: FakePreferences,
        kernel: RecordingKernel,
        groups: FakeGroups = FakeGroups(emptyList()),
        nodeHealth: NodeHealthRepository = FakeNodeHealth(),
        nodes: List<Profile> = listOf(profile(ONE, "one"), profile(TWO, "two")),
        profilesRepo: ProfileRepository = FakeProfiles(nodes),
        exitProbe: ExitProbe = NoExit,
        subscriptionRefresher: SubscriptionRefresher = SubscriptionRefresher { _, _ -> true },
        connectionHook: (ConnectionController) -> Unit = {},
        sshInSession: SshInSession = SshInSession(),
    ): DashboardViewModel {
        val profiles = profilesRepo
        // The view model delegates the connect path to this; giving both the
        // same fakes is what makes the tests exercise the real decision.
        val connection = ConnectionController(
            kernel = kernel,
            profiles = profiles,
            groups = groups,
            rules = FakeRules(),
            preferences = preferences,
            configBuilder = ConfigBuilder(ProtocolRegistry.default()),
            mainlandRuleSets = mainlandRuleSets,
            rulePackStore = NoRulePacks,
            localApiToken = FakeTokens,
            timing = ConnectClock { },
            localSubnets = NoLocalSubnets,
            siteLocks = SiteLockRepository(NoSiteLocks),
            sshInSession = sshInSession,
        ).apply {
            // Config building hops threads in production; in a test that
            // asserts immediately after connect(), that hop is a suspension it
            // cannot see past.
            configDispatcher = Dispatchers.Unconfined
        }
        connectionHook(connection)
        return DashboardViewModel(
            kernel = kernel,
            profiles = profiles,
            preferences = preferences,
            groups = groups,
            connection = connection,
            nodeHealth = nodeHealth,
            recovery = DropRecovery(
                profiles,
                nodeHealth,
                preferences,
                NodeAutoPicker(profiles, nodeHealth, preferences),
            ),
            sceneApply = SceneApplyState(),
            exitProbe = exitProbe,
            clockProbe = object : com.justnpcx.starveil.core.data.diagnostics.probes.ClockProbe() {
                override suspend fun probe() =
                    com.justnpcx.starveil.core.data.diagnostics.probes.ClockResult(
                        com.justnpcx.starveil.core.data.diagnostics.probes.ClockVerdict.UNKNOWN,
                    )
            },
            portalProbe = object : com.justnpcx.starveil.core.data.diagnostics.probes.PortalProbe() {
                override suspend fun probe() =
                    com.justnpcx.starveil.core.data.diagnostics.probes.PortalResult(
                        com.justnpcx.starveil.core.data.diagnostics.probes.PortalVerdict.FAILED,
                    )
            },
            countryLookup = { null },
            subscriptionRefresher = subscriptionRefresher,
        )
    }

    /**
     * No rule set files. The preset is off in these tests, so nothing asks for
     * them; a test that turns it on would provide paths here.
     */
    private val mainlandRuleSets = object : MainlandRuleSetStore {
        override suspend fun ensure() = null
        override suspend fun ensureAds(): String? = null
        override val failure: StateFlow<RuleSetFailure?> = MutableStateFlow(null)
    }

    private object FakeTokens : LocalApiTokenStore {
        override fun token(): String = "test-token"
        override fun reset(): String = "test-token"
    }

    private object NoRulePacks : RulePackStore {
        override suspend fun ensure(ids: Set<String>) = emptyList<InstalledRulePack>()
        override val failure: StateFlow<RulePackFailure?> = MutableStateFlow(null)
    }

    /** A node name as the UI shows it. These fixtures have no country, so no mark. */
    private fun nodeName(name: String) = name

    private fun profile(id: Long, name: String, country: String? = null) = Profile(
        id = id,
        name = name,
        type = ProfileType.VLESS,
        server = "$name.example",
        port = 443,
        settings = VlessSettings(uuid = "11111111-2222-3333-4444-555555555555"),
        country = country,
    )

    private fun group(id: Long, mode: GroupMode, members: List<Long>) =
        ProxyGroup(id = id, name = "sub", mode = mode, profileIds = members)

    private companion object {
        const val ONE = 1L
        const val TWO = 2L
        const val THREE = 3L
        const val GROUP_ID = 9L

        /** Not in the fake node list — a node a refresh replaced. */
        const val STALE_ID = 99L
        const val SUB = 7L
    }
}

private class FakePreferences(
    initialId: Long,
    initialKillSwitch: KillSwitchMode = KillSwitchMode.OFF,
    autoReconnect: Boolean = true,
    switchOnDrop: Boolean = true,
    interruptOnSwitch: Boolean = false,
) : PreferencesRepository {

    private val killSwitch = MutableStateFlow(initialKillSwitch)
    private val autoReconnectFlow = MutableStateFlow(autoReconnect)
    private val leak = MutableStateFlow(LeakCheckRecord())

    /** Stands in for the self-check writing its verdict. */
    fun reportLeak(record: LeakCheckRecord) {
        leak.value = record
    }

    private val target = MutableStateFlow<ConnectionTarget>(
        if (initialId != 0L) ConnectionTarget.Node(initialId) else ConnectionTarget.None,
    )
    private val lastExitFlow = MutableStateFlow<ExitSnapshot?>(null)
    private val sessionStartFlow = MutableStateFlow(0L)
    private val recentUsesFlow = MutableStateFlow<List<RecentNodeUse>>(emptyList())
    private val usageFlow = MutableStateFlow<Map<Long, SubscriptionUserInfo>>(emptyMap())
    private val historyByGroup = mutableMapOf<Long, List<UsageSnapshotEntity>>()

    fun storeUsage(usage: Map<Long, SubscriptionUserInfo>) {
        usageFlow.value = usage
    }

    fun storeHistory(groupId: Long, history: List<UsageSnapshotEntity>) {
        historyByGroup[groupId] = history
    }

    override val subscriptionUsage: Flow<Map<Long, SubscriptionUserInfo>> = usageFlow
    override suspend fun usageHistory(groupId: Long, days: Int): List<UsageSnapshotEntity> =
        historyByGroup[groupId].orEmpty()

    override val lastExit: Flow<ExitSnapshot?> = lastExitFlow
    override suspend fun recordLastExit(address: String, rttMs: Long, sessionStartedAt: Long) {
        lastExitFlow.value = ExitSnapshot(address, rttMs, sessionStartedAt)
        wrote()
    }

    override val lastSessionStartedAt: Flow<Long> = sessionStartFlow
    override suspend fun recordSessionStart(atEpochMs: Long) {
        sessionStartFlow.value = atEpochMs
        wrote()
    }

    private val subscriptionRefreshedFlow = MutableStateFlow<Map<Long, Long>>(emptyMap())
    override val subscriptionRefreshedAt: Flow<Map<Long, Long>> = subscriptionRefreshedFlow
    override suspend fun recordSubscriptionRefreshed(groupId: Long, atEpochMs: Long) {
        subscriptionRefreshedFlow.value = subscriptionRefreshedFlow.value + (groupId to atEpochMs)
        wrote()
    }

    fun storeSubscriptionRefreshed(groupId: Long, atEpochMs: Long) {
        subscriptionRefreshedFlow.value = subscriptionRefreshedFlow.value + (groupId to atEpochMs)
    }

    override val recentNodeUses: Flow<List<RecentNodeUse>> = recentUsesFlow
    override suspend fun recordNodeUse(nodeKey: String, atEpochMs: Long) {
        recentUsesFlow.value = (recentUsesFlow.value.filterNot { it.nodeKey == nodeKey } +
            RecentNodeUse(nodeKey, atEpochMs)).sortedByDescending { it.atEpochMs }
        wrote()
    }

    fun storeRecentUses(uses: List<RecentNodeUse>) {
        recentUsesFlow.value = uses
    }

    val storedRecentUses: List<RecentNodeUse> get() = recentUsesFlow.value

    fun storeLastExit(snapshot: ExitSnapshot) {
        lastExitFlow.value = snapshot
    }

    fun storeSessionStart(atEpochMs: Long) {
        sessionStartFlow.value = atEpochMs
    }

    val storedLastExit: ExitSnapshot? get() = lastExitFlow.value
    val storedSessionStart: Long get() = sessionStartFlow.value

    /**
     * Bumped by every write. DataStore re-reads the whole file on any edit, so
     * every derived flow re-emits — including one whose value did not change.
     * Without this the fake is quieter than the real repository and the bug
     * that made the flag vanish after an unrelated setting is invisible here.
     */
    private val write = MutableStateFlow(0)

    private fun wrote() {
        write.value += 1
    }

    override val selectedProfileId: Flow<Long> =
        target.map { (it as? ConnectionTarget.Node)?.id ?: 0L }
    override val selectedGroupId: Flow<Long> =
        target.map { (it as? ConnectionTarget.Group)?.id ?: 0L }
    override val connectionTarget: Flow<ConnectionTarget> =
        combine(target, write) { t, _ -> t }

    override val killSwitchMode: Flow<KillSwitchMode> = killSwitch
    override val autoReconnect: Flow<Boolean> = autoReconnectFlow
    // Real: the drop handler reads it before deciding whether to switch.
    override val autoSwitchOnDrop: Flow<Boolean> = flowOf(switchOnDrop)
    override val interruptOnNodeSwitch: Flow<Boolean> = flowOf(interruptOnSwitch)
    // Off, like the app's default: a test that wants the preset on says so.
    override val bypassMainland: Flow<Boolean> = flowOf(false)
    private val preset = MutableStateFlow(RoutePreset.GLOBAL_PROXY)
    private val ads = MutableStateFlow(false)
    override val routePreset: Flow<RoutePreset> = preset
    override val blockAds: Flow<Boolean> = ads
    private val rulePacks = MutableStateFlow<Set<String>>(emptySet())
    override val subscribedRulePacks: Flow<Set<String>> = rulePacks
    override val localApiEnabled: Flow<Boolean> = flowOf(false)
    override val dnsMetricsEnabled: Flow<Boolean> = flowOf(true)
    // Real rather than notUsed(): the connect path reads it on every build.
    private val perAppRoutesFlow = MutableStateFlow<Map<String, AppRoute>>(emptyMap())
    override val perAppRoutes: Flow<Map<String, AppRoute>> = perAppRoutesFlow
    override val lastLeakCheck: Flow<LeakCheckRecord> = leak

    override suspend fun setSelectedProfileId(id: Long) {
        // Clearing the node must not disturb a group that is selected instead;
        // the real repository only touches its own key.
        target.value = when {
            id != 0L -> ConnectionTarget.Node(id)
            target.value is ConnectionTarget.Node -> ConnectionTarget.None
            else -> target.value
        }
        wrote()
    }

    override suspend fun setSelectedGroupId(id: Long) {
        target.value = when {
            id != 0L -> ConnectionTarget.Group(id)
            target.value is ConnectionTarget.Group -> ConnectionTarget.None
            else -> target.value
        }
        wrote()
    }

    // The rest of the preferences are not what this test is about.
    override val scenes: Flow<List<Scene>> = flowOf(emptyList())
    override suspend fun setScenes(scenes: List<Scene>) = notUsed()
    override val manualPresetAt: Flow<Long> = flowOf(0L)
    override suspend fun recordManualPresetChange(atEpochMs: Long) = notUsed()
    override val lastHealthProbeAt: Flow<Long> get() = flowOf(0L)
    override suspend fun recordHealthProbe(atEpochMs: Long) { notUsed() }
    override val subscriptionLastSuccessAt: Flow<Long> get() = notUsed()
    override val subscriptionLastFailureAt: Flow<Long> get() = notUsed()
    override val subscriptionLastError: Flow<String?> get() = notUsed()
    override suspend fun setBypassMainland(enabled: Boolean) { notUsed() }
    override suspend fun setRoutePreset(value: RoutePreset) {
        preset.value = value
        wrote()
    }
    override suspend fun setBlockAds(enabled: Boolean) {
        ads.value = enabled
        wrote()
    }
    override suspend fun setRulePackSubscribed(id: String, subscribed: Boolean) {
        rulePacks.value = if (subscribed) rulePacks.value + id else rulePacks.value - id
        wrote()
    }
    override suspend fun setLocalApiEnabled(enabled: Boolean) { notUsed() }
    override suspend fun setDnsMetricsEnabled(enabled: Boolean) {}
    override suspend fun setAutoReconnect(enabled: Boolean) { notUsed() }
    override suspend fun setAutoSwitchOnDrop(enabled: Boolean) { notUsed() }
    override suspend fun setKillSwitchMode(mode: KillSwitchMode) { notUsed() }
    override suspend fun setPerAppRoutes(routes: Map<String, AppRoute>) {
        perAppRoutesFlow.value = routes
    }
    override val subscriptionViaProxy: Flow<Boolean> get() = flowOf(false)
    override suspend fun setSubscriptionViaProxy(enabled: Boolean) {
        /* no-op */
    }

    override val ruleSetsCheckedAt: Flow<Long> get() = flowOf(0L)
    override suspend fun setRuleSetsCheckedAt(atEpochMs: Long) { /* no-op */ }

    override suspend fun recordLeakCheck(record: LeakCheckRecord) { notUsed() }
    override suspend fun recordSubscriptionSuccess(atEpochMs: Long) { notUsed() }
    override suspend fun recordSubscriptionFailure(atEpochMs: Long, reason: String) { notUsed() }
}

private class FakeProfiles(private val all: List<Profile>) : ProfileRepository {

    override suspend fun getById(id: Long): Profile? = all.firstOrNull { it.id == id }

    override fun observeAll(): Flow<List<Profile>> = flowOf(all)

    override fun observeByGroup(groupId: Long): Flow<List<Profile>> = notUsed()
    override suspend fun upsert(profile: Profile): Long = notUsed()
    override suspend fun deleteById(id: Long) { notUsed() }
    override suspend fun deleteByGroup(groupId: Long) { notUsed() }
    override suspend fun replaceGroupProfiles(groupId: Long, profiles: List<Profile>) { notUsed() }
}

/**
 * A profile store whose first read has not answered yet — the cold-start
 * frame the home page has to survive without claiming the library is empty.
 */
private class GatedProfiles : ProfileRepository {
    private val state = MutableStateFlow<List<Profile>?>(null)
    private var nodes: List<Profile> = emptyList()

    fun emit(value: List<Profile>) {
        nodes = value
        state.value = value
    }

    override suspend fun getById(id: Long): Profile? = nodes.firstOrNull { it.id == id }

    override fun observeAll(): Flow<List<Profile>> = state.filterNotNull()

    override fun observeByGroup(groupId: Long): Flow<List<Profile>> = notUsed()
    override suspend fun upsert(profile: Profile): Long = notUsed()
    override suspend fun deleteById(id: Long) { notUsed() }
    override suspend fun deleteByGroup(groupId: Long) { notUsed() }
    override suspend fun replaceGroupProfiles(groupId: Long, profiles: List<Profile>) { notUsed() }
}

/** A group store with no writing: the dashboard only reads. */
private class FakeGroups(private val all: List<ProxyGroup>) : GroupRepository {
    override fun observeAll(): Flow<List<ProxyGroup>> = flowOf(all)
    override suspend fun getById(id: Long): ProxyGroup? = all.firstOrNull { it.id == id }
    override suspend fun findBySubscriptionUrl(url: String): ProxyGroup? = notUsed()
    override suspend fun findByRegion(region: NodeRegion): ProxyGroup? = notUsed()
    override suspend fun upsert(group: ProxyGroup): Long = notUsed()
    override suspend fun deleteById(id: Long) = notUsed()
    override suspend fun deleteWithProfiles(id: Long, deleteProfiles: Boolean) = notUsed()
}

/** No rules configured — the config just has an empty `rules` array. */
private class FakeRules : RuleRepository {
    override fun observeAllOrdered(): Flow<List<Rule>> = flowOf(emptyList())
    override suspend fun getById(id: Long): Rule? = notUsed()
    override suspend fun upsert(rule: Rule): Long = notUsed()
    override suspend fun deleteById(id: Long) { notUsed() }
}

/** Records what the kernel was actually asked to run. */
private class RecordingKernel : KernelBridge {

    var starts = 0
        private set
    var blocks = 0
        private set
    var lastConfig: String? = null
        private set

    /** When set, the next [start] dies immediately — a flapping node. */
    var crashOnStart = false

    /** When set, [start] refuses without emitting a crash, like a bad config. */
    var refuseOnStart = false

    /** When set, [block] fails: there is no tunnel to turn into a block. */
    var blockFails = false

    private val _state = MutableStateFlow<KernelState>(KernelState.Stopped)
    override val state: StateFlow<KernelState> = _state
    private val _blocking = MutableStateFlow(false)
    override val blocking: StateFlow<Boolean> = _blocking
    override val logs: SharedFlow<KernelLogLine> = MutableSharedFlow()
    override val connections: SharedFlow<KernelConnection> = MutableSharedFlow()

    /** Stopped from outside (tile/notification), not by this view model. */
    fun stopExternally() {
        _state.value = KernelState.Running
        _state.value = KernelState.Stopped
    }

    /** The kernel died under us, the way the real bridge reports a crash. */
    fun crash() {
        _state.value = KernelState.Error(KernelError.Crashed("kernel stopped unexpectedly"))
    }

    /**
     * When set, [start] waits on it. Lets a test look at the state *during* a
     * connect, which is otherwise invisible because everything runs unconfined.
     */
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun start(config: String): Result<Unit> {
        starts++
        lastConfig = config
        gate?.await()
        if (crashOnStart) {
            _state.value = KernelState.Error(KernelError.Crashed("kernel stopped unexpectedly"))
            return Result.failure(IllegalStateException("kernel stopped unexpectedly"))
        }
        if (refuseOnStart) {
            return Result.failure(IllegalStateException("kernel refused"))
        }
        _blocking.value = false
        _state.value = KernelState.Running
        return Result.success(Unit)
    }

    override suspend fun block(
        locks: List<com.justnpcx.starveil.core.model.SiteLock>,
    ): Result<Unit> {
        blocks++
        if (blockFails) {
            _blocking.value = false
            return Result.failure(IllegalStateException("no tunnel to keep"))
        }
        _blocking.value = true
        _state.value = KernelState.Running
        return Result.success(Unit)
    }

    override suspend fun stop(): Result<Unit> {
        _blocking.value = false
        _state.value = KernelState.Stopped
        return Result.success(Unit)
    }

    /** The blackhole: kernel gone, tunnel kept, packets still dropped. */
    fun stopKeepingTunnel() {
        _blocking.value = true
        _state.value = KernelState.Stopped
    }

    override suspend fun queryStats(): TrafficStats = TrafficStats()
    override suspend fun version(): String = "test"

    /** Ids passed to [closeConnection], and how often everything was closed. */
    val closedIds = mutableListOf<String>()
    var closeAlls = 0
        private set

    override suspend fun closeConnection(id: String): Result<Unit> {
        closedIds += id
        return Result.success(Unit)
    }

    override suspend fun closeConnections(): Result<Unit> {
        closeAlls++
        return Result.success(Unit)
    }
}

/** Health history, keyed by node id. */
private class FakeNodeHealth(
    private val byNode: Map<Long, List<LatencySample>> = emptyMap(),
) : NodeHealthRepository {
    data class Recorded(val profileId: Long, val latencyMs: Long, val atMs: Long, val weightTenths: Int)

    val recorded = mutableListOf<Recorded>()

    override fun observeAll(): Flow<Map<Long, List<LatencySample>>> = flowOf(byNode)
    override suspend fun record(
        profileId: Long,
        latencyMs: Long,
        atMs: Long,
        weightTenths: Int,
    ) {
        recorded += Recorded(profileId, latencyMs, atMs, weightTenths)
    }
    override suspend fun forget(profileId: Long) = notUsed()
}

private fun notUsed(): Nothing = throw NotImplementedError("not used by this test")

/** No network in a unit test; the rule then carries only the always-direct list. */
private object NoLocalSubnets : com.justnpcx.starveil.core.data.network.LocalSubnets {
    override fun current(): List<String> = emptyList()
}

/** A lock store that never has a lock, for the connect-path tests. */
private object NoSiteLocks : com.justnpcx.starveil.core.data.dao.SiteLockDao {
    override fun observeAll() = kotlinx.coroutines.flow.flowOf(emptyList<com.justnpcx.starveil.core.data.entity.SiteLockEntity>())

    override suspend fun all() = emptyList<com.justnpcx.starveil.core.data.entity.SiteLockEntity>()

    override suspend fun insert(lock: com.justnpcx.starveil.core.data.entity.SiteLockEntity): Long = 0L

    override suspend fun delete(id: Long) = Unit

    override suspend fun update(
        id: Long,
        domains: String,
        name: String,
        server: String,
        port: Int,
    ) = Unit
}
