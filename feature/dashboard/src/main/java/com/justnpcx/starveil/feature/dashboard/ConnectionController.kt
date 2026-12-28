package com.justnpcx.starveil.feature.dashboard

import com.justnpcx.starveil.core.data.crypto.LocalApiTokenStore
import com.justnpcx.starveil.core.data.preferences.ConnectionTarget
import com.justnpcx.starveil.core.data.network.LocalSubnets
import com.justnpcx.starveil.core.data.preferences.PreferencesRepository
import com.justnpcx.starveil.core.data.repository.GroupRepository
import com.justnpcx.starveil.core.data.repository.ProfileRepository
import com.justnpcx.starveil.core.data.repository.RuleRepository
import com.justnpcx.starveil.core.data.ruleset.MainlandRuleSetStore
import com.justnpcx.starveil.core.data.ruleset.RulePackStore
import com.justnpcx.starveil.core.kernel.ChainFailureClassifier
import com.justnpcx.starveil.core.kernel.ChainFailureStage
import com.justnpcx.starveil.core.kernel.KernelBridge
import com.justnpcx.starveil.core.kernel.KernelDiagnostics
import com.justnpcx.starveil.core.kernel.KernelState
import com.justnpcx.starveil.core.kernel.KillSwitchController
import com.justnpcx.starveil.core.kernel.TrafficPolicy
import com.justnpcx.starveil.core.kernel.config.ConfigBuildException
import com.justnpcx.starveil.core.kernel.config.WireGuardDnsMissingException
import com.justnpcx.starveil.core.kernel.config.ConfigBuilder
import com.justnpcx.starveil.core.model.AppRoute
import com.justnpcx.starveil.core.model.GroupMode
import com.justnpcx.starveil.core.model.LocalApi
import com.justnpcx.starveil.core.model.LocalApiConfig
import com.justnpcx.starveil.core.model.PerAppOutbound
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.RoutePreset
import com.justnpcx.starveil.core.model.SshInSession
import com.justnpcx.starveil.core.model.WireGuardSettings
import com.justnpcx.starveil.core.model.isV6Only
import com.justnpcx.starveil.core.model.displayName
import com.justnpcx.starveil.core.model.ProxyGroup
import com.justnpcx.starveil.core.kernel.timing.ConnectClock
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Singleton
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import java.util.concurrent.atomic.AtomicLong

/**
 * What a connect or disconnect attempt did.
 *
 * An outcome rather than a UI state: the dashboard maps it to labels and
 * notices, the quick-settings tile maps it to a tile state, and neither has to
 * know how the other says things.
 */
sealed interface ConnectionOutcome {
    /** The tunnel is up. [label] is what to name it — a node or a group. */
    data class Connected(val label: String?) : ConnectionOutcome

    /** The tunnel is down and traffic is allowed. */
    data object Disconnected : ConnectionOutcome

    /**
     * The Kill Switch is holding traffic back: either the connect was refused
     * outright (always-block) or the disconnect deliberately left the tunnel
     * standing with nothing forwarding it.
     *
     * [cause] separates the two reasons a disconnect can leave a blocking
     * tunnel: the user's Kill Switch policy, or site locks that must not go
     * direct while there is no tunnel. The screen says which, because "the
     * Kill Switch is blocking" is false when it is off.
     */
    data class Blocked(
        val started: Boolean = true,
        val reason: String? = null,
        val cause: BlockCause = BlockCause.KILL_SWITCH,
    ) : ConnectionOutcome

    /** Nothing is selected to connect to. */
    data object NoTarget : ConnectionOutcome

    /** The selected target cannot be turned into a config. */
    data object ConfigUnbuildable : ConnectionOutcome

    /** A v6-only WireGuard target has no DNS64 servers; the notice says how to fix it. */
    data object WireGuardDnsMissing : ConnectionOutcome

    /** The kernel refused to start. [reason] is already redacted. */
    data class Refused(val reason: String?) : ConnectionOutcome
}

/** Why a tunnel was left standing with nothing forwarding it. */
enum class BlockCause { KILL_SWITCH, SITE_LOCKS }

/**
 * A disconnect outcome, published once per completed disconnect.
 *
 * The dashboard view model, the quick-settings tile, the widget, the
 * notification action and automations all go through [ConnectionController].
 * A failed blocking start on any of those paths is a leak the home page must
 * announce, so every disconnect publishes here and the view model listens.
 * [seq] is strictly increasing; the consumer drops anything at or below the
 * last sequence it handled.
 */
data class DisconnectEvent(val seq: Long, val outcome: ConnectionOutcome)

/**
 * Building and starting the tunnel, in one place.
 *
 * It lives here because the dashboard is where this logic grew, and both the
 * dashboard and the quick-settings tile need exactly the same answer: which
 * target, which rules, whether the preset's files are on disk, which apps go
 * their own way, and what the Kill Switch says about starting at all.
 * Duplicating that for the tile would be two implementations of one policy,
 * and the second one would drift.
 */
@Singleton
class ConnectionController @Inject constructor(
    private val kernel: KernelBridge,
    private val profiles: ProfileRepository,
    private val groups: GroupRepository,
    private val rules: RuleRepository,
    private val preferences: PreferencesRepository,
    private val configBuilder: ConfigBuilder,
    private val mainlandRuleSets: MainlandRuleSetStore,
    private val rulePackStore: RulePackStore,
    private val localApiToken: LocalApiTokenStore,
    private val timing: ConnectClock,
    private val localSubnets: LocalSubnets,
    private val siteLocks: com.justnpcx.starveil.core.data.repository.SiteLockRepository,
    /** Per-kernel-session ssh-in password holder; rotated on every config build. */
    private val sshInSession: SshInSession,
) {

    /**
     * Where a config is built.
     *
     * A property rather than a constructor parameter: Hilt would need a
     * qualified binding for a dispatcher, and the only caller that ever wants
     * a different one is a test that asserts immediately after `connect()` and
     * cannot see past the thread hop. Production never touches this.
     */
    internal var configDispatcher: CoroutineDispatcher = Dispatchers.Default

    private val disconnectSeq = AtomicLong(0L)

    /**
     * Every disconnect this controller performs, in order.
     *
     * replay = 0: a view model that starts later does not replay old outcomes.
     * extraBufferCapacity = 8 with DROP_OLDEST: emission never suspends and a
     * slow consumer loses the oldest buffered event rather than blocking the
     * caller; a process death drops whatever was not consumed (accepted).
     */
    private val _disconnectEvents = MutableSharedFlow<DisconnectEvent>(
        replay = 0,
        extraBufferCapacity = DISCONNECT_EVENT_BUFFER,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val disconnectEvents: SharedFlow<DisconnectEvent> = _disconnectEvents.asSharedFlow()

    private fun publishDisconnect(outcome: ConnectionOutcome) {
        _disconnectEvents.tryEmit(
            DisconnectEvent(seq = disconnectSeq.incrementAndGet(), outcome = outcome),
        )
    }

    suspend fun connect(): ConnectionOutcome {
        // Starts the stopwatch the first proxied connection will stop.
        timing.markConnectStart()
        // Kill Switch, panic mode. Asked as "would traffic be allowed if we
        // were up?", so the decision comes from the one policy function rather
        // than a second reading of the mode here.
        val alwaysBlocked = KillSwitchController.policyFor(
            preferences.killSwitchMode.first(),
            connected = true,
        ) == TrafficPolicy.BLOCK
        if (alwaysBlocked) {
            sshInSession.clear()
            // block(), not start(buildBlocking()): the bridge owns what
            // "blocking" means, and reports it through `blocking`.
            val result = kernel.block(siteLocks.all())
            return ConnectionOutcome.Blocked(
                started = result.isSuccess,
                reason = result.exceptionOrNull()?.message?.takeIf { it.isNotBlank() },
            )
        }

        val target = resolveTarget()
        val rules = rules.observeAllOrdered().first()
        // Resolved before the build, and only when the switch is on: a failed
        // download leaves this null and the config comes out without the
        // preset, which is a working state rather than a failed connect.
        val preset = preferences.routePreset.first()
        val mainland = if (preset == RoutePreset.BYPASS_MAINLAND) {
            mainlandRuleSets.ensure()
        } else {
            null
        }
        // Stacked on top of any preset, and independent of it: a failed
        // download leaves ads unblocked rather than taking the routing with it.
        val ads = if (preferences.blockAds.first()) mainlandRuleSets.ensureAds() else null
        // Subscribed packs, on the same terms: one that cannot be verified is
        // left out of this config and reported, and the tunnel still comes up.
        val packs = rulePackStore.ensure(preferences.subscribedRulePacks.first())
        // The token is read from the Keystore, which is disk and crypto work:
        // off the caller's thread, and only when the feature is on.
        val localApi = if (preferences.localApiEnabled.first()) {
            withContext(Dispatchers.IO) { LocalApiConfig(localApiToken.token()) }
        } else {
            null
        }

        // A loopback SOCKS inbound, only when the user asked subscription
        // fetches to leave through the tunnel. The port is a constant because
        // the fetcher has to know it before the config exists.
        val subscriptionProxyPort = if (preferences.subscriptionViaProxy.first()) {
            ConfigBuilder.SUBSCRIPTION_PROXY_PORT
        } else {
            null
        }

        // A chained node names its front by business key; resolving it here
        // keeps the builder pure and makes a dangling key a no-op (single hop)
        // rather than a config the core refuses.
        val allProfiles = if (
            target is Target.Node || target is Target.Group
        ) {
            profiles.observeAll().first()
        } else {
            emptyList()
        }
        fun frontOf(profile: com.justnpcx.starveil.core.model.Profile): Profile? {
            val key = profile.frontNodeKey ?: return null
            val resolved = allProfiles.firstOrNull { it.nodeKey == key }
            if (resolved == null || resolved.nodeKey == profile.nodeKey) {
                val reason = if (resolved == null) "missing" else "self-referenced"
                KernelDiagnostics.log("WARN chain front $reason for ${profile.name}; using direct")
                return null
            }
            return resolved
        }

        val front = (target as? Target.Node)?.profile?.let(::frontOf)

        val config = try {
            val perApp = resolvePerApp(preferences.perAppRoutes.first())
            // Which addresses are one hop away right now. Read at build time,
            // not cached: the config describes this network, and the tunnel is
            // rebuilt when the network changes.
            val subnets = localSubnets.current()
            // Whether the physical network under the tunnel has IPv6. Read
            // from the underlying network, not from [subnets]: once the tunnel
            // is up the active network is the tun, and its own address would
            // keep IPv6 on after a move to an IPv4-only network.
            val targetV6Only = when (target) {
                is Target.Node ->
                    (target.profile.settings as? WireGuardSettings)?.isV6Only() == true
                is Target.Group ->
                    target.members.isNotEmpty() && target.members.all {
                        (it.settings as? WireGuardSettings)?.isV6Only() == true
                    }
                Target.None -> false
            }
            val ipv6 = localSubnets.hasIpv6() || targetV6Only
            // Off the caller's dispatcher: a subscription of a thousand nodes
            // is 5 ms here and an order of magnitude more on a low-end phone,
            // and this is called from the main thread's scope. The builder
            // itself stays synchronous and pure — the dispatcher belongs to
            // whoever is about to block.
            withContext(configDispatcher) {
                // Read here, not in the caller: the lock list is only needed
                // while building, and this dispatcher already exists for the
                // one blocking step.
                val locks = siteLocks.all()
                // A fresh ssh-in password for every kernel start: it is in
                // memory only, rotates on restart, and exists exactly as long
                // as the proxy config carrying the ssh-in inbound. The node
                // snapshot is fixed to the same available nodes emitted into
                // this running config (segment I).
                val sshNodeProfiles = configBuilder.usableSshNodeProfiles(allProfiles)
                val sshIn = sshInSession.rotate(sshNodeProfiles.map { it.nodeKey })
                // The nodes those locks name, even when the selected target
                // does not contain them: a lock must not depend on the current
                // selection. Matching mirrors SiteLockResolver — endpoint
                // first, name only to break a tie.
                val lockNodes = resolveLockNodes(locks, allProfiles)
                when (target) {
                    is Target.Node -> configBuilder.build(
                        target.profile,
                        rules,
                        mainland = mainland,
                        perApp = perApp,
                        preset = preset,
                        adsPath = ads,
                        rulePacks = packs,
                        localApi = localApi,
                        localSubnets = subnets,
                        subscriptionProxyPort = subscriptionProxyPort,
                        front = front,
                        ipv6 = ipv6,
                        locks = locks,
                        lockNodes = lockNodes,
                        sshIn = sshIn,
                        sshNodeProfiles = sshNodeProfiles,
                    )

                    is Target.Group -> configBuilder.build(
                        target.members,
                        rules,
                        target.mode,
                        mainland,
                        perApp = perApp,
                        preset = preset,
                        adsPath = ads,
                        rulePacks = packs,
                        localApi = localApi,
                        localSubnets = subnets,
                        subscriptionProxyPort = subscriptionProxyPort,
                        frontFor = ::frontOf,
                        ipv6 = ipv6,
                        locks = locks,
                        lockNodes = lockNodes,
                        sshIn = sshIn,
                        sshNodeProfiles = sshNodeProfiles,
                    )

                    Target.None -> null
                }
            } ?: return ConnectionOutcome.NoTarget
        } catch (e: WireGuardDnsMissingException) {
            sshInSession.clear()
            return ConnectionOutcome.WireGuardDnsMissing
        } catch (e: ConfigBuildException) {
            sshInSession.clear()
            return ConnectionOutcome.ConfigUnbuildable
        }

        val result = kernel.start(config)
        return if (result.isSuccess) {
            // A listener was opened on this device; say so where the user can
            // find it. The token itself is never logged.
            if (localApi != null) {
                KernelDiagnostics.log("local API listening on ${LocalApi.address} (loopback only)")
            }
            ConnectionOutcome.Connected(target.label())
        } else {
            sshInSession.clear()
            // The bridge reports a redacted reason (PRD §8.3: tell the truth on
            // failure, never a bare "failed to start").
            val reason = result.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
            if (front != null) {
                val detail = when (ChainFailureClassifier.classify(reason.orEmpty())) {
                    ChainFailureStage.FRONT -> "cannot connect to front ${front.name}"
                    ChainFailureStage.EXIT -> "cannot connect to exit ${(target as Target.Node).profile.name} through front ${front.name}"
                    ChainFailureStage.UNSEGMENTED -> "chain failed (unsegmented)"
                }
                KernelDiagnostics.logError(detail)
            }
            ConnectionOutcome.Refused(reason)
        }
    }

    /**
     * Rebuild the running tunnel the way a change to the target or the policy
     * has always rebuilt it: down, then up.
     *
     * Down-then-up, not [reapply]'s in-place restart: a disconnect settles the
     * state machine into Stopped, and that is what every caller has observed
     * since the first version. The one thing this does *not* carry is the
     * view model's one-shot retry flag — that belongs to the screen's state
     * machine and is re-armed by the caller (see `applyConfigChange`), which
     * is pinned by a test.
     */
    /**
     * Whether a tunnel is running, for callers that need the fact without
     * owning the state machine — the doctor, which must not run a path probe
     * against a tunnel that is not there.
     */
    val isTunnelUp: Boolean
        get() = kernel.state.value == KernelState.Running

    suspend fun restart(): ConnectionOutcome {
        // The internal down-then-up is not a user-visible disconnect and does
        // not publish. Only a final outcome of Blocked(!started) — the restart
        // ended with no tunnel enforcing the block — is published so the
        // dashboard counts and announces the leak.
        disconnect(publish = false)
        val outcome = connect()
        if (outcome is ConnectionOutcome.Blocked && !outcome.started) {
            publishDisconnect(outcome)
        }
        return outcome
    }

    /**
     * Puts the Kill Switch back when the app starts and nothing is connected.
     *
     * Called once at start, after the leftover-tunnel reconciliation. A
     * disconnect the user asked for is already blocked by then (the blackhole
     * keeps the tun, so the kernel is running and this does nothing); what this
     * catches is the process having been killed, which takes the kernel with it
     * and leaves the chosen policy unenforced.
     */
    suspend fun enforceKillSwitchOnStart() {
        val mode = preferences.killSwitchMode.first()
        if (!KillSwitchController.shouldBlockOnStart(mode, kernel.state.value == KernelState.Running)) {
            return
        }
        sshInSession.clear()
        kernel.block(siteLocks.all())
    }

    /**
     * Rebuild the running tunnel from the current preferences.
     *
     * For callers that change a policy without a UI — a scene, mostly. Does
     * nothing when no tunnel is up: there is nothing to rebuild, and the next
     * connect reads the new preference anyway.
     */
    suspend fun reapply(): ConnectionOutcome {
        if (kernel.state.value != com.justnpcx.starveil.core.kernel.KernelState.Running) {
            return ConnectionOutcome.Disconnected
        }
        return connect()
    }

    /**
     * "Block on disconnect" swaps the running config for one that forwards
     * nothing, instead of stopping the tunnel — a stop would send whatever is
     * in flight out directly, which is the leak this mode exists to prevent.
     *
     * The swap is still a full teardown and restart, because that is the only
     * sequence this kernel survives (see RealKernelBridge.apply), so the tun
     * does disappear for about a second and the block begins after it comes
     * back. That gap is why the settings screen also links to the system's
     * always-on VPN, which does not depend on this process staying alive.
     */
    suspend fun disconnect(publish: Boolean = true): ConnectionOutcome {
        val outcome = performDisconnect()
        if (publish) publishDisconnect(outcome)
        return outcome
    }

    private suspend fun performDisconnect(): ConnectionOutcome {
        // Stopping (or replacing with a block) removes ssh-in; forget the
        // session password at once.
        sshInSession.clear()
        val blocking = KillSwitchController.policyFor(
            preferences.killSwitchMode.first(),
            connected = false,
        ) == TrafficPolicy.BLOCK
        if (!blocking) {
            // Site locks are independent of the Kill Switch. With a lock in
            // force, a stop would take the tun down and the locked site would
            // leave directly — the one thing a lock promises never happens.
            // The blocking config keeps a tunnel that forwards nothing, so the
            // lock's reject rule is still in force. No lock means the old
            // behaviour, byte for byte.
            val locks = siteLocks.all()
            if (locks.isEmpty()) {
                kernel.stop()
                return ConnectionOutcome.Disconnected
            }
            var result = kernel.block(locks)
            if (result.isFailure) {
                delay(BLOCK_RETRY_DELAY_MS)
                result = kernel.block(locks)
            }
            return ConnectionOutcome.Blocked(
                started = result.isSuccess,
                reason = result.exceptionOrNull()?.message?.takeIf { it.isNotBlank() },
                cause = BlockCause.SITE_LOCKS,
            )
        }
        // Blackhole, not a blocking config: the tun stays up and the kernel
        // stops reading it. Starting a second kernel is what timed out on the
        // cache database (9930507's logs), and it also cost a teardown.
        // One retry, because the first attempt can lose a race: the kernel is
        // still tearing the old config down when the blackhole is asked for,
        // and the failure is a refused start rather than a policy decision.
        // Seen on the phone — the first switch to "always block" reported
        // that nothing was blocked, and the second one worked.
        var result = kernel.blockKeepingTunnel()
        if (result.isFailure) {
            delay(BLOCK_RETRY_DELAY_MS)
            result = kernel.blockKeepingTunnel()
        }
        return ConnectionOutcome.Blocked(
            started = result.isSuccess,
            reason = result.exceptionOrNull()?.message?.takeIf { it.isNotBlank() },
        )
    }

    /**
     * What the tunnel should point at.
     *
     * A group carries its name and members rather than the [ProxyGroup] itself,
     * so the connect path cannot accidentally re-read a group that changed
     * underneath it.
     */
    private sealed interface Target {
        data object None : Target

        data class Node(val profile: Profile) : Target

        data class Group(val name: String, val members: List<Profile>, val mode: GroupMode) : Target

        /** Null for [None]: there is no name to show, and no copy belongs here. */
        fun label(): String? = when (this) {
            is Node -> profile.displayName()
            is Group -> name
            None -> null
        }
    }

    /**
     * Turns the stored selection into something buildable.
     *
     * A group only counts as a target when its mode produces a group outbound
     * and it has at least one member left: a plain folder is not something you
     * connect *through*, and an empty group has nothing to build from. Both
     * degrade to [Target.None] rather than failing later.
     */
    private suspend fun resolveTarget(): Target {
        return when (val selected = preferences.connectionTarget.first()) {
            is ConnectionTarget.Group -> {
                val group: ProxyGroup = groups.getById(selected.id) ?: return Target.None
                if (group.mode == GroupMode.MANUAL) return Target.None
                val members = group.profileIds.mapNotNull { profiles.getById(it) }
                if (members.isEmpty()) return Target.None
                Target.Group(group.name, members, group.mode)
            }

            is ConnectionTarget.Node ->
                profiles.getById(selected.id)?.let { Target.Node(it) } ?: Target.None

            ConnectionTarget.None -> Target.None
        }
    }

    /**
     * The profiles the locks name, in lock order.
     *
     * Mirrors `SiteLockResolver.match`: one node on the endpoint is the node
     * even after a rename; several are narrowed by the stored name; no answer
     * stays null, and the builder then emits a rejecting rule.
     */
    private fun resolveLockNodes(
        locks: List<com.justnpcx.starveil.core.model.SiteLock>,
        nodes: List<Profile>,
    ): List<Profile> = locks.mapNotNull { lock ->
        val byEndpoint = nodes.filter {
            it.server == lock.nodeServer && it.port == lock.nodePort
        }
        when (byEndpoint.size) {
            0 -> null
            1 -> byEndpoint.single()
            else -> byEndpoint.singleOrNull { it.name == lock.nodeName }
        }
    }

    /**
     * Per-app targets, resolved to the nodes they name.
     *
     * Grouped by target so two apps pointing at the same node share one
     * outbound and one connection pool. Sorted by profile id so the same
     * settings always produce the same config.
     *
     * A node that no longer exists is dropped rather than failing the connect:
     * that app then follows the tunnel's default, which is what would have
     * happened before it was ever configured. Refusing to connect because
     * someone deleted a node would be a worse trade.
     */
    private suspend fun resolvePerApp(routes: Map<String, AppRoute>): List<PerAppOutbound> {
        if (routes.isEmpty()) return emptyList()
        val packagesByTarget = linkedMapOf<AppRoute, MutableSet<String>>()
        routes.forEach { (packageName, route) ->
            packagesByTarget.getOrPut(route) { mutableSetOf() } += packageName
        }
        val result = mutableListOf<PerAppOutbound>()
        packagesByTarget.remove(AppRoute.Direct)?.let { packages ->
            result += PerAppOutbound.Direct(packages)
        }
        result += packagesByTarget.mapNotNull { (route, packages) ->
            val profileId = (route as? AppRoute.Node)?.profileId ?: return@mapNotNull null
            profiles.getById(profileId)?.let { PerAppOutbound.Node(packages, it) }
        }.sortedBy { it.profile.id }
        return result
    }
}

/** How long to wait before asking for the blackhole a second time. */
private const val BLOCK_RETRY_DELAY_MS = 250L

/** How many unread [DisconnectEvent]s a slow consumer may buffer. */
private const val DISCONNECT_EVENT_BUFFER = 8
