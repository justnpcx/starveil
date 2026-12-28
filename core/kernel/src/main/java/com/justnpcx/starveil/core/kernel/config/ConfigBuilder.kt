package com.justnpcx.starveil.core.kernel.config

import com.justnpcx.starveil.core.model.LockCandidate
import com.justnpcx.starveil.core.kernel.registry.ConfigPlacement
import com.justnpcx.starveil.core.kernel.registry.ProtocolRegistry
import com.justnpcx.starveil.core.model.MainlandRuleSets
import com.justnpcx.starveil.core.model.InstalledRulePack
import com.justnpcx.starveil.core.model.LocalApiConfig
import com.justnpcx.starveil.core.model.LoopbackPorts
import com.justnpcx.starveil.core.model.SshInEndpoint
import com.justnpcx.starveil.core.model.MatcherKind
import com.justnpcx.starveil.core.model.PerAppOutbound
import com.justnpcx.starveil.core.model.GroupMode
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.RoutePreset
import com.justnpcx.starveil.core.model.WireGuardSettings
import com.justnpcx.starveil.core.model.isV6Only
import com.justnpcx.starveil.core.model.Rule
import com.justnpcx.starveil.core.model.RuleAction
import com.justnpcx.starveil.core.model.RulePackAction
import com.justnpcx.starveil.core.model.json.Json

/**
 * Assembles a complete sing-box JSON config from one or more [Profile]s.
 *
 * Pure and deterministic: same input -> same output, no IO, no clock, no
 * randomness. Safe to call off the main thread and trivial to unit test.
 *
 * Outbound tags are assigned by the builder (`proxy` for a single profile,
 * `proxy-<index>` plus an `auto` urltest group for many) so a
 * subscription-supplied name can never shadow the built-in `direct` / `block`
 * outbounds.
 *
 * @throws ConfigBuildException when a profile's protocol has no descriptor or
 *   its settings are missing/mismatched. The message never contains credentials.
 */
class ConfigBuilder(private val registry: ProtocolRegistry) {

    /** Single-profile config: one `proxy` outbound, route final = `proxy`. */
    fun build(
        profile: Profile,
        rules: List<Rule> = emptyList(),
        mainland: MainlandRuleSets? = null,
        perApp: List<PerAppOutbound> = emptyList(),
        preset: RoutePreset = RoutePreset.GLOBAL_PROXY,
        adsPath: String? = null,
        rulePacks: List<InstalledRulePack> = emptyList(),
        localApi: LocalApiConfig? = null,
        localSubnets: List<String> = emptyList(),
        subscriptionProxyPort: Int? = null,
        /** Site locks; a lock naming another node fails closed (see [SiteLockResolver]). */
        locks: List<com.justnpcx.starveil.core.model.SiteLock> = emptyList(),
        /**
         * The nodes locked sites must use, resolved by the caller.
         *
         * Emitted as extra outbounds even when they are not the selected node:
         * a lock that only worked while its node happened to be current would
         * stop protecting the site the moment the user switched. Tags are
         * `lock-<n>` and cannot collide with the built-in tags.
         */
        lockNodes: List<Profile> = emptyList(),
        /**
         * The node this one dials through, already resolved by the caller.
         *
         * Null means a single hop — the same config as before chain proxying
         * existed. The caller resolves the reference because the builder has no
         * repository; passing an unresolved key here would put the lookup in a
         * pure function.
         */
        front: Profile? = null,
        /**
         * Whether the network under the tunnel has IPv6.
         *
         * The tunnel is IPv4-only unless this is true. See [tunInbound] and
         * [dnsBlock]: handing apps an AAAA on an IPv4-only tunnel is the one
         * combination that turns an unreachable network into a reset, so the
         * caller decides from the phone's own addresses.
         */
        ipv6: Boolean = false,
        /** ssh-in loopback endpoint + per-kernel-session password; null = no inbound. */
        sshIn: SshInEndpoint? = null,
        /**
         * All currently available node definitions for the ssh-in node intent
         * (segment I). Emitted as `ssh-node-out-<n>` outbounds with concrete
         * `ssh-node-<hash>` users and `auth_user` rules; ignored when [sshIn]
         * is null. The caller fixes the same list as the running snapshot.
         */
        sshNodeProfiles: List<Profile> = emptyList(),
    ): String {
        // A front that is the node itself, or one the caller could not resolve,
        // is not a chain: emitting a detour for it produces a config the core
        // refuses to start, and this is the last place that can prevent that.
        val chainFront = front?.takeIf { it.nodeKey != profile.nodeKey }
        val v6OnlyDns = wireGuardV6OnlyDns(listOf(profile), listOf(PROXY_TAG))
        val effectiveIpv6 = ipv6 || v6OnlyDns.isNotEmpty()
        val proxy = fragment(profile, PROXY_TAG).let { block ->
            if (chainFront == null) block else block + ("detour" to FRONT_TAG)
        }
        // WireGuard is an endpoint, so its fragment goes in a different
        // top-level section — and the route still points at its tag, because
        // the outbound manager resolves an endpoint tag too.
        val isEndpoint = placementOf(profile) == ConfigPlacement.ENDPOINT
        val perAppEmission = emitPerApp(perApp)
        val candidates = listOf(LockCandidate(profile.name, profile.server, profile.port, PROXY_TAG))
        val lockEmission = emitLockNodes(lockNodes, candidates)
        val sshNodes = if (sshIn == null) SshNodeEmission() else emitSshNodes(sshNodeProfiles)
        return render(
            outbounds = buildList {
                if (!isEndpoint) add(proxy)
                // The front is emitted even though no rule points at it: it is
                // reached through the detour, and a tag nothing references is
                // still a tag the router has to know.
                chainFront?.takeIf { placementOf(it) == ConfigPlacement.OUTBOUND }?.let {
                    add(fragment(it, FRONT_TAG))
                }
                addAll(perAppEmission.outbounds)
                addAll(lockEmission.outbounds)
                addAll(sshNodes.outbounds)
                add(directOutbound())
                add(blockOutbound())
            },
            endpoints = (if (isEndpoint) listOf(proxy) else emptyList()) +
                (chainFront?.takeIf { placementOf(it) == ConfigPlacement.ENDPOINT }?.let {
                    listOf(fragment(it, FRONT_TAG))
                } ?: emptyList()) +
                perAppEmission.endpoints +
                lockEmission.endpoints +
                sshNodes.endpoints,
            // "Direct everything" still builds the proxy outbound: the node is
            // what the user configured, and switching the policy back must not
            // require reconnecting to something else.
            finalTag = if (preset == RoutePreset.GLOBAL_DIRECT) DIRECT_TAG else PROXY_TAG,
            rules = rules,
            mainland = mainland,
            perAppRules = perAppEmission.rules,
            preset = preset,
            adsPath = adsPath,
            rulePacks = rulePacks,
            proxyTag = PROXY_TAG,
            localApi = localApi,
            localSubnets = localSubnets,
            subscriptionProxyPort = subscriptionProxyPort,
            ipv6 = effectiveIpv6,
            v6OnlyDns = v6OnlyDns,
            siteLocks = SiteLockResolver.resolve(
                locks,
                candidates + lockEmission.candidates,
            ),
            sshIn = sshIn,
            sshNodeUsernames = sshNodes.usernames,
            sshNodeRules = sshNodes.rules,
        )
    }

    /**
     * Group config: one outbound per profile, plus a group outbound that
     * becomes the route's final target, so the kernel chooses between the
     * nodes instead of being pinned to one.
     *
     * [mode] picks the group type:
     *  - [GroupMode.URL_TEST] — the kernel measures the members and keeps using
     *    the fastest.
     *  - [GroupMode.SELECTOR] — the group stays on one member (the first) until
     *    something changes the pick.
     *  - [GroupMode.MANUAL] is rejected: a manual group is a plain folder, not
     *    something you connect *through*, so there is no group outbound to
     *    build. Callers pick a member and use the single-profile [build].
     */
    fun build(
        profiles: List<Profile>,
        rules: List<Rule> = emptyList(),
        mode: GroupMode = GroupMode.URL_TEST,
        mainland: MainlandRuleSets? = null,
        perApp: List<PerAppOutbound> = emptyList(),
        preset: RoutePreset = RoutePreset.GLOBAL_PROXY,
        adsPath: String? = null,
        rulePacks: List<InstalledRulePack> = emptyList(),
        localApi: LocalApiConfig? = null,
        localSubnets: List<String> = emptyList(),
        subscriptionProxyPort: Int? = null,
        /** Site locks; a lock whose node is not in [profiles] fails closed. */
        locks: List<com.justnpcx.starveil.core.model.SiteLock> = emptyList(),
        /**
         * The nodes locked sites must use, resolved by the caller.
         *
         * A locked node may be outside the group: it is still emitted, so the
         * lock does not depend on which members the group happens to hold.
         */
        lockNodes: List<Profile> = emptyList(),
        /**
         * The front of a member, resolved by the caller.
         *
         * A group is a set of nodes, and a chain is an attribute of a node, so
         * each member carries its own — one node behind a front does not put
         * the others behind it.
         */
        frontFor: (Profile) -> Profile? = { null },
        /** Whether the network under the tunnel has IPv6; see the single-node build. */
        ipv6: Boolean = false,
        /** ssh-in loopback endpoint + per-kernel-session password; null = no inbound. */
        sshIn: SshInEndpoint? = null,
        /** All currently available node definitions for ssh-in node intents; see the single build. */
        sshNodeProfiles: List<Profile> = emptyList(),
    ): String {
        require(profiles.isNotEmpty()) { "profiles must not be empty" }
        require(mode != GroupMode.MANUAL) {
            "a MANUAL group is a folder; connect to one of its nodes instead"
        }
        val tags = profiles.indices.map { "proxy-$it" }
        val v6OnlyDns = wireGuardV6OnlyDns(profiles, tags)
        val effectiveIpv6 = ipv6 || v6OnlyDns.isNotEmpty()
        // A front that is the member itself is not a chain: the detour would
        // point at its own tag, which the core refuses.
        val fronts = profiles.map { profile ->
            frontFor(profile)?.takeIf { it.nodeKey != profile.nodeKey }
        }
        val fragments = profiles.mapIndexed { index, profile ->
            val block = fragment(profile, tags[index])
            if (fronts[index] == null) block else block + ("detour" to "front-$index")
        }
        // Emitted even though only the detour references them.
        val frontFragments = profiles.indices
            .filter { fronts[it] != null }
            .associateWith { index -> fragment(fronts[index]!!, "front-$index") }
        // One placement lookup per profile: this runs for every node of a
        // subscription, and the builder is on a latency-sensitive path.
        val placements = profiles.map { placementOf(it) }
        val endpoints = profiles.indices
            .filter { placements[it] == ConfigPlacement.ENDPOINT }
            .map { fragments[it] } +
            frontFragments.filterKeys { placementOf(fronts[it]!!) == ConfigPlacement.ENDPOINT }
                .values
        val perAppEmission = emitPerApp(perApp)
        val candidates = profiles.mapIndexed { index, node ->
            LockCandidate(node.name, node.server, node.port, "proxy-" + index)
        }
        val lockEmission = emitLockNodes(lockNodes, candidates)
        val sshNodes = if (sshIn == null) SshNodeEmission() else emitSshNodes(sshNodeProfiles)

        val outbounds = buildList {
            profiles.indices
                .filter { placements[it] == ConfigPlacement.OUTBOUND }
                .forEach { add(fragments[it]) }
            frontFragments.forEach { (index, block) ->
                if (placementOf(fronts[index]!!) == ConfigPlacement.OUTBOUND) add(block)
            }
            addAll(perAppEmission.outbounds)
            addAll(lockEmission.outbounds)
            addAll(sshNodes.outbounds)
            add(
                when (mode) {
                    GroupMode.URL_TEST -> linkedMapOf<String, Any?>(
                        "type" to "urltest",
                        "tag" to AUTO_TAG,
                        // Endpoint tags are listed too: the outbound manager
                        // falls back to the endpoint manager when a tag is not
                        // an outbound, so the group can carry both kinds.
                        "outbounds" to tags,
                        "url" to "http://cp.cloudflare.com/",
                        "interval" to "3m",
                        "tolerance" to 50,
                    )

                    GroupMode.SELECTOR -> linkedMapOf<String, Any?>(
                        "type" to "selector",
                        "tag" to AUTO_TAG,
                        "outbounds" to tags,
                        // A selector has to start somewhere; without a control
                        // channel to change it later, this is the pick.
                        "default" to tags.first(),
                    )

                    GroupMode.MANUAL -> error("rejected above")
                },
            )
            add(directOutbound())
            add(blockOutbound())
        }
        return render(
            outbounds = outbounds,
            endpoints = endpoints + perAppEmission.endpoints + lockEmission.endpoints + sshNodes.endpoints,
            finalTag = if (preset == RoutePreset.GLOBAL_DIRECT) DIRECT_TAG else AUTO_TAG,
            rules = rules,
            mainland = mainland,
            perAppRules = perAppEmission.rules,
            preset = preset,
            adsPath = adsPath,
            rulePacks = rulePacks,
            proxyTag = AUTO_TAG,
            localApi = localApi,
            localSubnets = localSubnets,
            subscriptionProxyPort = subscriptionProxyPort,
            ipv6 = effectiveIpv6,
            v6OnlyDns = v6OnlyDns,
            siteLocks = SiteLockResolver.resolve(
                locks,
                candidates + lockEmission.candidates,
            ),
            sshIn = sshIn,
            sshNodeUsernames = sshNodes.usernames,
            sshNodeRules = sshNodes.rules,
        )
    }

    /**
     * A config with no proxy at all: the tunnel comes up and every connection
     * is rejected, because the route's `final` is the built-in `block`
     * outbound. This is what the Kill Switch runs — traffic stays inside a
     * tunnel that answers nothing, rather than escaping to the network.
     *
     * It carries no node, so it never touches the user's credentials.
     */
    fun buildBlocking(
        /** Locks are rejected explicitly, so the guarantee does not rest on `final`. */
        locks: List<com.justnpcx.starveil.core.model.SiteLock> = emptyList(),
    ): String =
        render(
            outbounds = listOf(blockOutbound()),
            endpoints = emptyList(),
            finalTag = BLOCK_TAG,
            rules = emptyList(),
            // A cache file of its own. libbox keeps the previous instance's
            // cache database open for as long as that instance lives, and the
            // swap starts the new instance before the old one's file is
            // released — with one shared path the new open waits on the lock
            // and fails with `initialize cache-file: timeout`. Two files, one
            // per policy, is bounded and removes the contention entirely.
            cacheFileName = "cache-block.db",
            // Every lock is unresolved here by definition — there is no proxy
            // outbound to route to — so each one becomes `reject`. The final
            // is already `block`, but saying it per site keeps the promise
            // independent of the final: a future allow-rule in this config
            // cannot open a locked site by accident.
            siteLocks = locks.map { SiteLockRule(it.domains, null) },
            // Same-link traffic must not escape through a `direct` outbound
            // this config does not have; it is blocked like everything else.
            lanOutbound = BLOCK_TAG,
            // The DNS path must not resolve a locked name either. A hijacked
            // query would otherwise reach the local resolver and put the name
            // on the wire — the leak the lock exists to prevent, one layer
            // below the route rules.
            rejectDnsDomains = locks.flatMap { it.domainSuffixes }.distinct(),
        )

    /**
     * A no-tun probe config. Its proxy and front fragments come from the same
     * [fragment] calls as the production config, so a chained measurement
     * exercises the real protocol handshakes and complete detour path.
     */
    fun buildProbe(
        profile: Profile,
        front: Profile,
        socksPort: Int,
        cacheFileName: String,
    ): String {
        require(socksPort in 1..65535) { "invalid socks port" }
        val chainFront = front.takeIf { it.nodeKey != profile.nodeKey }
        val proxy = fragment(profile, PROXY_TAG).let { block ->
            if (chainFront == null) block else block + ("detour" to FRONT_TAG)
        }
        val fragments = buildList {
            if (placementOf(profile) == ConfigPlacement.OUTBOUND) add(proxy)
            if (chainFront != null && placementOf(chainFront) == ConfigPlacement.OUTBOUND) {
                add(fragment(chainFront, FRONT_TAG))
            }
        }
        val endpoints = buildList {
            if (placementOf(profile) == ConfigPlacement.ENDPOINT) add(proxy)
            if (chainFront != null && placementOf(chainFront) == ConfigPlacement.ENDPOINT) {
                add(fragment(chainFront, FRONT_TAG))
            }
        }
        return Json.write(
            linkedMapOf(
                "log" to linkedMapOf("level" to "warn", "timestamp" to true),
                "dns" to linkedMapOf(
                    "servers" to listOf(
                        linkedMapOf<String, Any?>("type" to "local", "tag" to LOCAL_DNS_TAG),
                    ),
                ),
                "inbounds" to listOf(
                    linkedMapOf(
                        "type" to "mixed",
                        "tag" to "probe-in",
                        "listen" to "127.0.0.1",
                        "listen_port" to socksPort,
                    ),
                ),
                "outbounds" to fragments,
                "endpoints" to endpoints,
                "route" to linkedMapOf(
                    "final" to PROXY_TAG,
                    "default_domain_resolver" to linkedMapOf(
                        "server" to LOCAL_DNS_TAG,
                        "strategy" to NODE_RESOLVE_STRATEGY,
                    ),
                ),
                "experimental" to linkedMapOf(
                    "cache_file" to linkedMapOf("path" to cacheFileName),
                ),
            ),
        )
    }

    /**
     * Enabled rules, in the order the user arranged them — the first match
     * wins, so this order is the routing decision.
     *
     * Both routing actions are emitted as `route`, with the outbound named.
     * `direct` is not one of them: it is a *DNS* rule action that sing-box
     * happens to accept in a route rule and then never acts on. The router
     * matches such a rule, logs `=> direct`, does not select it, and the
     * connection falls through to `final` — so a "direct" rule silently
     * proxied everything it was meant to keep at home. `route` + `outbound`
     * is the form the route rule action table actually defines. Blocking
     * stays `reject`, which is real and carries no outbound.
     */
    internal fun routeRules(
        rules: List<Rule>,
        finalTag: String,
        proxyTag: String,
        mainland: MainlandRuleSets?,
        perAppRules: List<Map<String, Any?>>,
        preset: RoutePreset,
        adsPath: String?,
        rulePacks: List<InstalledRulePack>,
        localSubnets: List<String>,
        siteLocks: List<SiteLockRule> = emptyList(),
        /**
         * Where same-link traffic goes.
         *
         * `direct` for a real tunnel: a NAS one hop away must stay reachable.
         * The blocking config has no direct outbound at all — a rule naming
         * one is a config the kernel refuses (`outbound not found: direct`) —
         * so it passes the block tag and keeps the promise that nothing
         * forwards.
         */
        lanOutbound: String = DIRECT_TAG,
        sshIn: SshInEndpoint? = null,
        sshNodeRules: List<Map<String, Any?>> = emptyList(),
    ): List<Map<String, Any?>> {
        // Sniffing first, and this is not a preference: every domain rule in
        // this config is unreachable without it. A connection arriving at the
        // tun carries a destination *address* — the app resolved the name
        // itself, or the hijacked DNS did it on the app's behalf — so a
        // `rule_set` of geosite type, or a user's `domain` matcher, has
        // nothing to compare against and never matches. That is exactly the
        // failure the ad list showed: `doubleclick.net` went out through the
        // proxy with the reject rule sitting above it in the same list.
        //
        // `sniff` is a non-final action: it reads the first bytes of the
        // connection, writes the name it finds into the metadata, and lets
        // matching continue. Only the three protocols that carry a name are
        // asked for — TLS ClientHello, HTTP request line, QUIC Initial — so a
        // plain SSH or WireGuard connection is not held waiting for a name it
        // will never send. The default timeout (300 ms) stays: it is the
        // upstream default, and a connection whose first packet is slower
        // than that simply proceeds unmatched, which is what happened before
        // this rule existed.
        val sniff = listOf(
            linkedMapOf<String, Any?>(
                "action" to "sniff",
                "sniffer" to listOf("tls", "http", "quic"),
            ),
        )
        // ssh-in intent rules (segment I): each concrete `ssh-node-<hash>`
        // user routes straight to its own node outbound and never falls
        // through to split/direct. Unknown node usernames are not in the
        // inbound's `users` list, so SOCKS auth rejects them before routing.
        // `ssh-split` deliberately has no rule: it falls through the normal
        // split routing below, so a dead node fails instead of silently
        // falling back to direct.
        val sshInGuard = if (sshIn == null) emptyList() else sshNodeRules
        // Site locks come first, and only after sniffing: a lock matches a
        // domain, and without the sniffer there is no name to match. Before
        // everything else because the first rule wins — a lock that a pack or
        // the preset could overrule would not be a lock. An unresolved lock is
        // emitted as reject (see [SiteLockRules]), never dropped.
        val siteLock = SiteLockRules.emit(siteLocks)
        // Per-app next, and that is a deliberate precedence: someone who says
        // "this app goes this way" means it more specifically than any domain
        // rule, and a bank app that reaches a rule-matched domain must still
        // take the route it was given. `package_name` is matched from the
        // platform's connection-owner lookup (see
        // StarveilPlatformInterface.findConnectionOwner); with no owner data
        // the rule simply never matches, which is why that lookup has to be
        // real for this to do anything.
        val perApp = perAppRules
        val userRules = rules.filter { it.enabled }.map { rule ->
            val matcher = linkedMapOf<String, Any?>(
                rule.matcher.kind.wireName to listOf(rule.matcher.value),
            )
            val action = when (rule.action) {
                RuleAction.PROXY -> linkedMapOf<String, Any?>("action" to "route", "outbound" to proxyTag)
                RuleAction.DIRECT ->
                    linkedMapOf<String, Any?>("action" to "route", "outbound" to DIRECT_TAG)
                RuleAction.BLOCK -> linkedMapOf<String, Any?>("action" to "reject")
            }
            matcher + action
        }
        // Ads first: blocking them is a policy the user turned on explicitly,
        // and a later rule that would route the request somewhere must not
        // quietly undo it. Only the per-app direct exception could argue
        // otherwise, and an ad request is not the reason anyone whitelists an
        // app.
        val ads = if (adsPath == null) {
            emptyList()
        } else {
            listOf(linkedMapOf<String, Any?>("rule_set" to ADS_TAG, "action" to "reject"))
        }
        // Subscribed packs, after per-app so an app exception still wins, and
        // before the user's own rules so a domain someone whitelisted by hand
        // is not overruled by a pack they subscribed to later.
        //
        // A pack that routes to the proxy names [proxyTag], not the route's
        // final: under "global direct" the final is `direct`, and a streaming
        // pack that sent its domains direct would be the opposite of what the
        // user subscribed to.
        val packs = rulePacks.map { installed ->
            when (installed.pack.action) {
                RulePackAction.REJECT ->
                    linkedMapOf<String, Any?>("rule_set" to installed.pack.tag, "action" to "reject")

                RulePackAction.PROXY -> linkedMapOf<String, Any?>(
                    "rule_set" to installed.pack.tag,
                    "action" to "route",
                    "outbound" to proxyTag,
                )
            }
        }
        // What is on the same link as this phone goes direct, and nothing else
        // does. That distinction is the whole point: a private address is not
        // one thing. `192.168.50.10` is the NAS one hop away when the phone is
        // at home, and the same address is unreachable from a hotel — where
        // the right answer is the node, because the node is the one standing
        // in that house.
        //
        // So the rule is built from the interface's own addresses rather than
        // from a list of private ranges. A network change rebuilds the tunnel,
        // which is the only way a static config can follow the phone.
        //
        // Loopback, multicast and link-local are direct regardless: no proxy
        // carries them, and putting them in the tunnel breaks discovery
        // without making anything reachable.
        //
        // After per-app, before the user's rules: an app-level exception is
        // more specific than an address, and everything below this line is
        // about reaching the internet.
        val lan = listOf(
            linkedMapOf<String, Any?>(
                "ip_cidr" to (ALWAYS_DIRECT_CIDRS + localSubnets).distinct(),
                "action" to "route",
                "outbound" to lanOutbound,
            ),
        )
        // The preset, not the files, decides whether domestic traffic is split
        // out: a missing rule set means the preset silently degrades, and the
        // rules must degrade with it.
        if (preset != RoutePreset.BYPASS_MAINLAND || mainland == null) {
            return sshInGuard + sniff + siteLock + ads + perApp + packs + lan + userRules
        }
        // After the user's own rules and before `final`: the user's intent wins
        // over the preset, which is the only order that lets someone carve an
        // exception out of it. geosite-cn is a domain match, so a domestic
        // name is sent direct before any DNS answer is needed; geoip-cn then
        // catches the addresses that were already resolved elsewhere.
        // Google first, and deliberately inside the preset block: the download
        // hosts Play uses are in the upstream mainland list, so the direct rule
        // below would win and the download would stall. The outbound is named
        // explicitly — a rule that relied on the route final would be undone by
        // any later change to it.
        val googleException = mainland.googlePath?.let {
            listOf(
                linkedMapOf<String, Any?>(
                    "rule_set" to GOOGLE_TAG,
                    "action" to "route",
                    "outbound" to proxyTag,
                ),
            )
        }.orEmpty()
        return sshInGuard + sniff + siteLock + ads + perApp + packs + lan + userRules + googleException + listOf(
            linkedMapOf<String, Any?>(
                "rule_set" to GEOSITE_CN_TAG,
                "action" to "route",
                "outbound" to DIRECT_TAG,
            ),
            linkedMapOf<String, Any?>(
                "rule_set" to GEOIP_CN_TAG,
                "action" to "route",
                "outbound" to DIRECT_TAG,
            ),
        )
    }

    /**
     * Turns the per-app targets into outbounds and the rules that select them.
     *
     * One outbound per target, not per app: two apps pointing at the same node
     * share a connection pool instead of dialing it twice. The tags are
     * `per-app-<n>`, which cannot collide with `proxy`, `proxy-<n>`, `auto`,
     * `direct` or `block`.
     *
     * A target that is a WireGuard endpoint goes in `endpoints`, same as the
     * main target — sing-box 1.13 removed the outbound form and fails config
     * construction on it.
     */
    private fun emitPerApp(perApp: List<PerAppOutbound>): PerAppEmission {
        if (perApp.isEmpty()) return PerAppEmission()
        val outbounds = mutableListOf<Map<String, Any?>>()
        val endpoints = mutableListOf<Map<String, Any?>>()
        val rules = mutableListOf<Map<String, Any?>>()
        perApp.forEachIndexed { index, entry ->
            val outboundTag = when (entry) {
                is PerAppOutbound.Direct -> DIRECT_TAG
                is PerAppOutbound.Node -> {
                    val nodeTag = "$PER_APP_TAG_PREFIX$index"
                    val nodeFragment = fragment(entry.profile, nodeTag)
                    if (placementOf(entry.profile) == ConfigPlacement.ENDPOINT) {
                        endpoints += nodeFragment
                    } else {
                        outbounds += nodeFragment
                    }
                    nodeTag
                }
            }
            rules += linkedMapOf<String, Any?>(
                "package_name" to entry.packages.sorted(),
                "action" to "route",
                "outbound" to outboundTag,
            )
        }
        return PerAppEmission(outbounds, endpoints, rules)
    }

    private class PerAppEmission(
        val outbounds: List<Map<String, Any?>> = emptyList(),
        val endpoints: List<Map<String, Any?>> = emptyList(),
        val rules: List<Map<String, Any?>> = emptyList(),
    )

    /**
     * The node definitions that can actually be emitted for ssh-in intents.
     *
     * A profile whose protocol fragment cannot be built is not available: it
     * is dropped from the emitted set and from the running snapshot together,
     * so a corrupt subscription entry cannot fail the whole proxy start or
     * leave a snapshot entry with no matching outbound.
     */
    fun usableSshNodeProfiles(profiles: List<Profile>): List<Profile> =
        profiles.distinctBy { it.nodeKey }.filter { profile ->
            runCatching { fragment(profile, "ssh-node-probe") }.isSuccess
        }

    /**
     * Segment I: emit every currently available node as an ssh-in target.
     *
     * Each node gets its own `ssh-node-out-<n>` outbound/endpoint, a concrete
     * `ssh-node-<definition hash>` username (same session password) and an
     * `auth_user` rule routing that user to the outbound. Definitions are
     * deduplicated by `nodeKey`; the caller passes the same list to
     * [SshInSession.rotate] so the running config and snapshot agree.
     */
    private fun emitSshNodes(profiles: List<Profile>): SshNodeEmission {
        if (profiles.isEmpty()) return SshNodeEmission()
        val unique = profiles.distinctBy { it.nodeKey }
        val outbounds = mutableListOf<Map<String, Any?>>()
        val endpoints = mutableListOf<Map<String, Any?>>()
        val usernames = mutableListOf<String>()
        val rules = mutableListOf<Map<String, Any?>>()
        unique.forEachIndexed { index, node ->
            val tag = SSH_NODE_TAG_PREFIX + index
            val block = fragment(node, tag)
            if (placementOf(node) == ConfigPlacement.ENDPOINT) {
                endpoints += block
            } else {
                outbounds += block
            }
            val username = com.justnpcx.starveil.core.model.SshInSession.nodeUsername(node.nodeKey)
            usernames += username
            rules += linkedMapOf<String, Any?>(
                "auth_user" to listOf(username),
                "action" to "route",
                "outbound" to tag,
            )
        }
        return SshNodeEmission(outbounds, endpoints, usernames, rules)
    }

    private class SshNodeEmission(
        val outbounds: List<Map<String, Any?>> = emptyList(),
        val endpoints: List<Map<String, Any?>> = emptyList(),
        val usernames: List<String> = emptyList(),
        val rules: List<Map<String, Any?>> = emptyList(),
    )

    /**
     * Extra outbounds for nodes a lock names, plus the candidates that point
     * at them.
     *
     * A locked node that is already in the config is skipped: emitting it
     * twice would put two candidates on one endpoint and make the resolver
     * see an ambiguity it should not. The comparison is the full definition,
     * so two genuinely different nodes sharing an endpoint (a different SNI)
     * are both emitted and the stored name decides between them.
     */
    private fun emitLockNodes(
        lockNodes: List<Profile>,
        existing: List<LockCandidate>,
    ): LockEmission {
        if (lockNodes.isEmpty()) return LockEmission()
        val seen = existing.map { Triple(it.name, it.server, it.port) }.toMutableSet()
        val outbounds = mutableListOf<Map<String, Any?>>()
        val endpoints = mutableListOf<Map<String, Any?>>()
        val candidates = mutableListOf<LockCandidate>()
        for (node in lockNodes) {
            if (!seen.add(Triple(node.name, node.server, node.port))) continue
            val tag = LOCK_TAG_PREFIX + candidates.size
            val block = fragment(node, tag)
            if (placementOf(node) == ConfigPlacement.ENDPOINT) {
                endpoints += block
            } else {
                outbounds += block
            }
            candidates += LockCandidate(node.name, node.server, node.port, tag)
        }
        return LockEmission(outbounds, endpoints, candidates)
    }

    private class LockEmission(
        val outbounds: List<Map<String, Any?>> = emptyList(),
        val endpoints: List<Map<String, Any?>> = emptyList(),
        val candidates: List<LockCandidate> = emptyList(),
    )

    /**
     * The rule sets the preset routes by, as **files**.
     *
     * Not `type: "remote"`: sing-box fetches a remote rule set inside `start()`
     * and the router runs those fetches with `FastFail`, so a first fetch that
     * fails — offline, blocked, CDN down — fails the whole start and the tunnel
     * never comes up. That is the exact deadlock this preset has to avoid, so
     * the app downloads the files and hands over paths; when they are missing
     * the preset is simply not emitted and everything falls through to `final`.
     *
     * `format` is inferred from the `.srs` extension anyway; stating it means a
     * renamed file cannot quietly change how it is parsed.
     */
    private fun mainlandRuleSets(mainland: MainlandRuleSets): List<Map<String, Any?>> = buildList {
        // The exception set is emitted only when the file is there: a rule that
        // names a missing set is a config the core refuses to start.
        mainland.googlePath?.let { path ->
            add(
                linkedMapOf<String, Any?>(
                    "type" to "local",
                    "tag" to GOOGLE_TAG,
                    "format" to "binary",
                    "path" to path,
                ),
            )
        }
        add(
            linkedMapOf<String, Any?>(
                "type" to "local",
                "tag" to GEOSITE_CN_TAG,
                "format" to "binary",
                "path" to mainland.geositeCnPath,
            ),
        )
        add(
            linkedMapOf<String, Any?>(
                "type" to "local",
                "tag" to GEOIP_CN_TAG,
                "format" to "binary",
                "path" to mainland.geoipCnPath,
            ),
        )
    }

    /**
     * The ad set, on the same terms as the preset's: a local file the app
     * downloaded, never a remote one. An ads list that cannot be fetched must
     * not be able to keep the tunnel down.
     */
    private fun adsRuleSet(path: String): Map<String, Any?> = linkedMapOf(
        "type" to "local",
        "tag" to ADS_TAG,
        "format" to "binary",
        "path" to path,
    )

    /**
     * DNS, with or without the preset.
     *
     * The problem the preset solves is not speed but honesty: a poisoned answer
     * for a domestic name resolves to an address that is not in geoip-cn, so the
     * address-based rule sends domestic traffic abroad. Resolving domestic names
     * through a domestic resolver keeps the two rules agreeing with each other.
     *
     * `optimistic` is sing-box's own serve-stale cache: a cached answer is
     * returned immediately and refreshed behind the request, which is what makes
     * the second lookup of a name fast rather than a second round trip. It goes
     * on the `dns` block, where sing-box actually defines it; see the note on
     * the preset branch below.
     */
    private fun dnsBlock(
        mainland: MainlandRuleSets?,
        proxyTag: String,
        rules: List<Rule>,
        ipv6: Boolean,
        /** Names that must not be resolved at all; the blocking config's locks. */
        rejectDnsDomains: List<String> = emptyList(),
        /** Non-empty only when the target is a v6-only WireGuard profile. */
        v6OnlyDns: List<V6OnlyDns> = emptyList(),
    ): Map<String, Any?> {
        if (v6OnlyDns.isNotEmpty()) {
            return v6OnlyDnsBlock(mainland, rules, v6OnlyDns, rejectDnsDomains)
        }
        // A direct rule is a routing decision, but an IPv6-only host is
        // unreachable long before routing runs: the resolver has to be allowed
        // to answer AAAA at all. With IPv6 on, the strategy becomes
        // prefer_ipv4 so AAAA survives, and every AAAA not covered by a direct
        // rule is answered empty — which keeps proxied traffic on IPv4 exactly
        // as ipv4_only did. See [directDomainDnsRules] and
        // [aaaaSuppressionRule] for why this is a rule pair and not a
        // per-rule strategy.
        val strategy = if (ipv6) DNS_STRATEGY_IPV6 else DNS_STRATEGY
        val directDomains = if (ipv6) directDomainDnsRules(rules) else emptyList()
        val aaaaGuard = if (ipv6) listOf(aaaaSuppressionRule()) else emptyList()
        if (mainland == null) {
            // New DNS server format. The legacy {"address": "local"} shape was
            // deprecated in sing-box 1.12 and REMOVED in 1.14, where it fails
            // config decode with an explicit migration message.
            return linkedMapOf<String, Any?>(
                "strategy" to strategy,
                "servers" to listOf(
                    linkedMapOf<String, Any?>(
                        "type" to "local",
                        "tag" to LOCAL_DNS_TAG,
                    ),
                ),
            ).apply {
                val allRules = rejectDnsRule(rejectDnsDomains) + directDomains + aaaaGuard
                if (allRules.isNotEmpty()) put("rules", allRules)
            }
        }
        return linkedMapOf(
            "strategy" to strategy,
            "servers" to listOf(
                linkedMapOf<String, Any?>(
                    "type" to "local",
                    "tag" to LOCAL_DNS_TAG,
                ),
                linkedMapOf<String, Any?>(
                    "type" to "https",
                    "tag" to DNS_CN_TAG,
                    "server" to DNS_CN_SERVER,
                    // Deliberately no `detour`. It would have to name an
                    // outbound, and the only one that means "not through the
                    // tunnel" is the built-in `direct`, which carries no
                    // options — sing-box refuses that pairing outright with
                    // "detour to an empty direct outbound makes no sense" and
                    // the tunnel never starts. Left unset, the dialer falls
                    // back to the default outbound, which is that same direct
                    // one, so the resolver still leaves the device directly.
                    "domain_resolver" to LOCAL_DNS_TAG,
                ),
                linkedMapOf<String, Any?>(
                    "type" to "https",
                    "tag" to DNS_PROXY_TAG,
                    "server" to DNS_PROXY_SERVER,
                    // Verified with the shipped 1.14.3 binary: an https DNS
                    // server accepts a tls block, and server_name is the field
                    // that decides which name the certificate must cover.
                    "tls" to linkedMapOf<String, Any?>(
                        "enabled" to true,
                        "server_name" to DNS_PROXY_TLS_NAME,
                    ),
                    // The tag this build actually defines: `auto` for a group,
                    // `proxy` for a single node. Naming one the config does not
                    // define fails the start with "outbound detour not found",
                    // which is what a hardcoded `auto` did for every
                    // single-node connection.
                    "detour" to proxyTag,
                    "domain_resolver" to LOCAL_DNS_TAG,
                ),
            ),
            "rules" to buildList {
                // A locked name is refused before any resolver sees it. In the
                // blocking config there is no tunnel to carry the query, so a
                // local answer would both leak the name and be useless.
                addAll(rejectDnsRule(rejectDnsDomains))
                // A name only the LAN can answer must not be sent anywhere.
                // This matches the *name*, before anything is resolved, which
                // is the only way to know a question is about the LAN without
                // first asking a resolver that is not on it.
                add(
                    linkedMapOf<String, Any?>(
                        "domain_suffix" to LAN_DNS_SUFFIXES,
                        "action" to "route",
                        "server" to LOCAL_DNS_TAG,
                    ),
                )
                // The direct-rule exemptions go before everything that could
                // send the name elsewhere, and before the AAAA guard, or the
                // IPv6-only host the rule exists for gets an empty answer.
                addAll(directDomains)
                addAll(aaaaGuard)
                // Domestic names next. This is the rule that keeps a poisoned
                // answer from sending domestic traffic abroad, and putting it
                // first means the common case costs exactly one lookup.
                add(
                    linkedMapOf<String, Any?>(
                        "rule_set" to GEOSITE_CN_TAG,
                        "action" to "route",
                        "server" to DNS_CN_TAG,
                    ),
                )
                // Everything else resolves through the tunnel, and then the
                // answer is inspected: a private one means a split-horizon
                // name, and only the LAN resolver has the right address.
                //
                // `evaluate` fetches the response once and `match_response`
                // decides on it — the form 1.14 defines. The bare
                // `ip_is_private` this replaces was a Legacy Address Filter:
                // it resolved through `local` first, rejected every public
                // answer, and then resolved again through the rule that
                // actually applied. Every new name paid two lookups for an
                // answer that was thrown away, and 1.16 removes the form
                // outright.
                //
                // The evaluated server is the route's `final`, so the final
                // lookup is a cache hit rather than a second round trip.
                add(
                    linkedMapOf<String, Any?>(
                        "action" to "evaluate",
                        "server" to DNS_PROXY_TAG,
                    ),
                )
                add(
                    linkedMapOf<String, Any?>(
                        "match_response" to true,
                        "ip_is_private" to true,
                        "action" to "route",
                        "server" to LOCAL_DNS_TAG,
                    ),
                )
            },
            "final" to DNS_PROXY_TAG,
            // `optimistic` is sing-box's serve-stale cache: a cached answer is
            // returned at once and refreshed behind the request. It is a field
            // of the `dns` block, NOT of a server — set on a server it is not a
            // field sing-box knows and the whole config is rejected with
            // `dns.servers[0].optimistic: json: unknown field "optimistic"`.
            //
            // Set only with the preset, because the preset-off path is meant to
            // stay byte-for-byte what it was before this feature existed, and a
            // cache is a behaviour change. The boolean form is enough: it
            // defaults the staleness window to three days.
            "optimistic" to true,
        )
    }

    /**
     * DNS twins of the user's direct domain rules.
     *
     * A direct rule routes the *connection*, but with IPv6 enabled the
     * resolver would otherwise answer AAAA empty for every non-LAN name (see
     * [aaaaSuppressionRule]) — including the IPv6-only host the rule was
     * written for. Resolving those names through `local` keeps the split-
     * horizon answer at home and gives them the AAAA they need.
     *
     * One rule per matcher kind, not one rule with three fields: sing-box
     * ANDs the items of a default rule, so a combined rule would require a
     * name to match `domain` and `domain_suffix` and `domain_keyword` at once
     * and never fire.
     */
    private fun directDomainDnsRules(rules: List<Rule>): List<Map<String, Any?>> =
        rules.asSequence()
            .filter { it.enabled && it.action == RuleAction.DIRECT }
            .filter { it.matcher.kind != MatcherKind.IP_CIDR }
            .groupBy({ it.matcher.kind.wireName }, { it.matcher.value })
            .map { (wireName, values) ->
                linkedMapOf<String, Any?>(
                    wireName to values.distinct(),
                    "action" to "route",
                    "server" to LOCAL_DNS_TAG,
                )
            }
            .toList()

    /**
     * IPv6-only WireGuard DNS64 block.
     *
     * Direct/LAN/domestic names keep their own resolvers (local / dns-cn), so
     * they are never handed a DNS64-synthesized address. Everything else is
     * answered by the imported WireGuard DNS servers, in the order they were
     * imported, each reached through the WG endpoint detour. Every server is
     * evaluated in parallel but the respond rules are ordered, so a failure
     * of the first falls through to the next. `prefer_ipv6` plus no AAAA
     * suppression lets DNS64 synthesize AAAA for IPv4-only destinations.
     */
    private fun v6OnlyDnsBlock(
        mainland: MainlandRuleSets?,
        rules: List<Rule>,
        dnsServers: List<V6OnlyDns>,
        rejectDnsDomains: List<String>,
    ): Map<String, Any?> {
        val tags = dnsServers.indices.map { "${V6_DNS_TAG_PREFIX}$it" }
        val servers = buildList<Map<String, Any?>> {
            add(linkedMapOf("type" to "local", "tag" to LOCAL_DNS_TAG))
            if (mainland != null) {
                add(
                    linkedMapOf(
                        "type" to "https",
                        "tag" to DNS_CN_TAG,
                        "server" to DNS_CN_SERVER,
                        "domain_resolver" to LOCAL_DNS_TAG,
                    ),
                )
            }
            dnsServers.forEachIndexed { index, server ->
                add(
                    linkedMapOf(
                        "type" to "udp",
                        "tag" to tags[index],
                        "server" to server.address,
                        "server_port" to 53,
                        // A real WireGuard endpoint tag (proxy / proxy-N), never
                        // the urltest group: the query must leave through the
                        // tunnel the imported DNS64 server belongs to.
                        "detour" to server.detour,
                    ),
                )
            }
        }
        val dnsRules = buildList {
            addAll(rejectDnsRule(rejectDnsDomains))
            add(
                linkedMapOf<String, Any?>(
                    "domain_suffix" to LAN_DNS_SUFFIXES,
                    "action" to "route",
                    "server" to LOCAL_DNS_TAG,
                ),
            )
            // Direct-rule names stay on the local resolver: no DNS64 here.
            addAll(directDomainDnsRules(rules))
            if (mainland != null) {
                add(
                    linkedMapOf<String, Any?>(
                        "rule_set" to GEOSITE_CN_TAG,
                        "action" to "route",
                        "server" to DNS_CN_TAG,
                    ),
                )
            }
            tags.forEach { tag ->
                add(
                    linkedMapOf<String, Any?>(
                        "action" to "evaluate",
                        "server" to tag,
                        "tag" to tag,
                    ),
                )
            }
            tags.forEach { tag ->
                add(
                    linkedMapOf<String, Any?>(
                        "match_response" to tag,
                        "response_rcode" to "NOERROR",
                        "ip_is_private" to true,
                        "action" to "route",
                        "server" to LOCAL_DNS_TAG,
                    ),
                )
            }
            tags.forEach { tag ->
                add(
                    linkedMapOf<String, Any?>(
                        "match_response" to tag,
                        "response_rcode" to "NOERROR",
                        "action" to "respond",
                    ),
                )
            }
        }
        return linkedMapOf(
            "strategy" to DNS_STRATEGY_V6_ONLY,
            "servers" to servers,
            "rules" to dnsRules,
            "final" to tags.first(),
            "optimistic" to true,
        )
    }

    /** One imported WireGuard DNS64 server and the endpoint tag it dials through. */
    private data class V6OnlyDns(val address: String, val detour: String)

    /** Null unless every profile is a v6-only WireGuard config; throws when DNS is missing. */
    private fun wireGuardV6OnlyDns(
        profiles: List<Profile>,
        endpointTags: List<String>,
    ): List<V6OnlyDns> {
        val wg = profiles.map { it.settings as? WireGuardSettings }
        if (wg.isEmpty() || wg.any { it == null || !it.isV6Only() }) return emptyList()
        val servers = buildList<V6OnlyDns> {
            wg.filterNotNull().forEachIndexed { index, settings ->
                settings.dns.forEach { address ->
                    if (none { it.address == address }) {
                        add(V6OnlyDns(address, endpointTags[index]))
                    }
                }
            }
        }
        if (servers.isEmpty()) {
            throw WireGuardDnsMissingException(
                "WireGuard IPv6-only node has no DNS servers; add a DNS line (DNS64) before connecting",
            )
        }
        return servers
    }

    /**
     * "No AAAA here", as a NOERROR with an empty answer.
     *
     * This is the new-DNS-rule form of what `strategy: ipv4_only` did. It has
     * to be a rule rather than a per-rule strategy: a strategy on a DNS rule
     * action flips the whole router into legacy mode, and `resolveLegacyDNSMode`
     * rejects that combination outright when an `evaluate` rule is also
     * present (verified with the 1.14.8 kernel: the config never starts).
     */
    private fun aaaaSuppressionRule(): Map<String, Any?> = linkedMapOf(
        "query_type" to listOf("AAAA"),
        "action" to "predefined",
        "rcode" to "NOERROR",
    )

    /**
     * "Do not resolve these names", as a DNS rule.
     *
     * `reject` is a DNS rule action in sing-box 1.14: the query is answered
     * REFUSED locally and never reaches a resolver. Used by the blocking
     * config so a locked site's name does not go out even though the route
     * would drop the connection anyway.
     */
    private fun rejectDnsRule(domains: List<String>): List<Map<String, Any?>> {
        if (domains.isEmpty()) return emptyList()
        return listOf(
            linkedMapOf<String, Any?>(
                "domain_suffix" to domains,
                "action" to "reject",
            ),
        )
    }

    /** Where this profile's fragment belongs; unknown types default to outbound. */
    private fun placementOf(profile: Profile): ConfigPlacement =
        registry.get(profile.type)?.placement ?: ConfigPlacement.OUTBOUND

    private fun fragment(profile: Profile, tag: String): Map<String, Any?> {
        val descriptor = registry.get(profile.type)
            ?: throw ConfigBuildException("No protocol descriptor registered for ${profile.type}")
        val built = try {
            descriptor.configBuilder(profile)
        } catch (e: IllegalStateException) {
            throw ConfigBuildException("Cannot build ${profile.type} fragment: ${e.message}")
        }
        return LinkedHashMap<String, Any?>(built).apply { put("tag", tag) }
    }

    private fun directOutbound() = linkedMapOf<String, Any?>("type" to "direct", "tag" to DIRECT_TAG)
    private fun blockOutbound() = linkedMapOf<String, Any?>("type" to "block", "tag" to BLOCK_TAG)

    /**
     * The tun inbound. Mandatory on Android: the kernel declares the interface
     * here and then calls `PlatformInterface.openTun` for the file descriptor
     * that [com.justnpcx.starveil.core.kernel.vpn.StarveilVpnService]
     * established. With no inbound the kernel has nothing to attach the tun to
     * and never asks for a descriptor at all.
     */
    private fun tunInbound(ipv6: Boolean) = linkedMapOf<String, Any?>(
        "type" to "tun",
        "tag" to TUN_TAG,
        // IPv4 always; IPv6 only when the network under the tunnel has it.
        //
        // An IPv6 address here makes the OS route every AAAA destination into
        // the tunnel. On a Wi-Fi network with no IPv6 egress the direct
        // outbound then fails with `network is unreachable`, but the app has
        // already completed its TCP handshake with the tun and sees a reset
        // instead — so Happy Eyeballs never falls back to IPv4, and Chrome
        // shows ERR_CONNECTION_RESET while curl to the same IPv4 address
        // works. That is why this is not unconditional: the caller turns it on
        // only when the phone's own interface has a global IPv6 address, and
        // the DNS block then suppresses AAAA for everything except the user's
        // direct rules. An IPv4-only network keeps the old shape byte for byte.
        "address" to buildList {
            add("172.19.0.1/30")
            if (ipv6) add(IPV6_TUN_ADDRESS)
        },
        "mtu" to 9000,
        // hijack: sing-box answers DNS itself instead of letting queries reach
        // the tun and be dropped. Without it an Android app resolves nothing
        // and reports "cannot use the network".
        "dns_mode" to "hijack",
        "auto_route" to true,
        "strict_route" to false,
        // Mixed: TCP on the kernel stack, UDP through gVisor. It only works
        // when the process is NOT excluded from the VPN by UID — the kernel
        // stack completes TCP through a listener owned by this app, and a UID
        // exclusion sends that listener's SYN-ACKs outside the tunnel (client
        // SYN_SENT, listener SYN_RECV, zero bytes). Starveil therefore exempts
        // individual outbound sockets with VpnService.protect() instead; see
        // StarveilPlatformInterface.autoDetectInterfaceControl.
        //
        // Measured on device (same node, bypass preset, 10 s samples): mixed
        // 10-16 MB/s domestic (mean ~13) vs gVisor ~10 MB/s; foreign is
        // unchanged at ~4.0 MB/s.
        "stack" to "mixed",
    )

    private fun render(
        outbounds: List<Map<String, Any?>>,
        endpoints: List<Map<String, Any?>>,
        finalTag: String,
        rules: List<Rule>,
        mainland: MainlandRuleSets? = null,
        perAppRules: List<Map<String, Any?>> = emptyList(),
        preset: RoutePreset = RoutePreset.GLOBAL_PROXY,
        adsPath: String? = null,
        rulePacks: List<InstalledRulePack> = emptyList(),
        proxyTag: String = finalTag,
        localApi: LocalApiConfig? = null,
        cacheFileName: String = "cache.db",
        localSubnets: List<String> = emptyList(),
        subscriptionProxyPort: Int? = null,
        ipv6: Boolean = false,
        v6OnlyDns: List<V6OnlyDns> = emptyList(),
        siteLocks: List<SiteLockRule> = emptyList(),
        rejectDnsDomains: List<String> = emptyList(),
        lanOutbound: String = DIRECT_TAG,
        /** ssh-in loopback endpoint; null means the proxy is not carrying SSH. */
        sshIn: SshInEndpoint? = null,
        sshNodeUsernames: List<String> = emptyList(),
        sshNodeRules: List<Map<String, Any?>> = emptyList(),
    ): String {
        val config = linkedMapOf<String, Any?>(
            "log" to linkedMapOf("level" to "warn", "timestamp" to true),
            "dns" to dnsBlock(
                mainland,
                finalTag,
                rules,
                ipv6,
                rejectDnsDomains,
                v6OnlyDns = v6OnlyDns,
            ),
            "inbounds" to buildList {
                add(tunInbound(ipv6))
                // The doctor's service check dials this one. It has to exist
                // whenever the tunnel does: the check must measure the current
                // exit, and this app's own sockets are outside its own tun, so
                // without a loopback listener the only possible dial is the
                // physical network — the exact leak the check used to have.
                // Loopback only, like the subscription proxy below.
                add(
                    linkedMapOf<String, Any?>(
                        "type" to "socks",
                        "tag" to DIAGNOSTIC_IN_TAG,
                        "listen" to "127.0.0.1",
                        "listen_port" to LoopbackPorts.DIAGNOSTIC_PROXY,
                    ),
                )
                // Loopback only, and only when the user asked for subscription
                // fetches to leave through the tunnel: Android keeps this app's
                // own sockets out of its own tun, so the only way to reach the
                // node from inside the app is a proxy the kernel is listening
                // on. A port nobody asked for is a port anything on the device
                // could use.
                subscriptionProxyPort?.let { port ->
                    add(
                        linkedMapOf<String, Any?>(
                            "type" to "socks",
                            "tag" to SUBSCRIPTION_IN_TAG,
                            "listen" to "127.0.0.1",
                            "listen_port" to port,
                        ),
                    )
                }
                // ssh-in: the only loopback proxy the SSH terminal dials
                // (task book §ssh-in 单定义). It exists exactly while this
                // (non-blocking) config runs; stopping the proxy removes it.
                // Username is the fixed intent word `ssh-split`; the password
                // is random per kernel session and never persisted/logged.
                sshIn?.let { endpoint ->
                    val users = buildList {
                        add(
                            linkedMapOf<String, Any?>(
                                "username" to endpoint.username,
                                "password" to endpoint.password,
                            ),
                        )
                        sshNodeUsernames.distinct().forEach { username ->
                            add(
                                linkedMapOf<String, Any?>(
                                    "username" to username,
                                    "password" to endpoint.password,
                                ),
                            )
                        }
                    }
                    add(
                        linkedMapOf<String, Any?>(
                            "type" to "socks",
                            "tag" to SSH_IN_TAG,
                            "listen" to "127.0.0.1",
                            "listen_port" to endpoint.port,
                            "users" to users,
                        ),
                    )
                }
            },
            "outbounds" to outbounds,
        )
        // WireGuard's endpoint goes here, not in `outbounds`: sing-box 1.13
        // removed the outbound form and fails config construction on it.
        // Omitted when empty, so a config with no endpoint is unchanged.
        if (endpoints.isNotEmpty()) {
            config["endpoints"] = endpoints
        }
        config["route"] = linkedMapOf<String, Any?>(
            "rules" to routeRules(
                rules,
                finalTag,
                proxyTag,
                mainland,
                perAppRules,
                preset,
                adsPath,
                rulePacks,
                localSubnets,
                siteLocks,
                lanOutbound,
                sshIn,
                sshNodeRules,
            ),
            "final" to finalTag,
            // On: this is the platform path, and it is the one we want.
            // The dialer installs the bind/protect control, which reaches
            // PlatformInterface.AutoDetectInterfaceControl, and it takes the
            // platform-interfaces path (this fork hardcodes
            // UsePlatformNetworkInterfaces() to true), which is what
            // PlatformInterface.GetInterfaces() feeds. Turning it off was
            // only an A/B and made no difference to the dial.
            "auto_detect_interface" to true,
        )
        val ruleSets = buildList {
            if (mainland != null) addAll(mainlandRuleSets(mainland))
            if (adsPath != null) add(adsRuleSet(adsPath))
            rulePacks.forEach { installed ->
                add(
                    linkedMapOf<String, Any?>(
                        "type" to "local",
                        "tag" to installed.pack.tag,
                        "format" to "binary",
                        "path" to installed.path,
                    ),
                )
            }
        }
        if (ruleSets.isNotEmpty()) {
            // Inserted rather than appended so the emitted JSON reads in the
            // order it is evaluated: the sets are declared, then the rules
            // that reference them.
            val route = config["route"] as LinkedHashMap<String, Any?>
            route["rule_set"] = ruleSets
        }
        // How the *proxy server's own* name is resolved, as opposed to what
        // apps are told. Set unconditionally: with one DNS server the kernel
        // picks it silently, with several it refuses to choose at all
        // ("missing `route.default_domain_resolver`"), and the strategy is the
        // part that matters here.
        //
        // `dns.strategy` is ipv4_only so apps never receive an AAAA they
        // cannot route into a v4-only tun. That reasoning does not extend to
        // the node: its address is dialled by the kernel on the underlying
        // network, through a protected socket, where IPv6 works — and a node
        // whose domain has only an AAAA record would otherwise never resolve,
        // which looks exactly like "connected, no internet". `prefer_ipv4`
        // keeps A first and falls back to AAAA only when there is no A.
        //
        // `local` is the only correct server pick: it is the platform
        // resolver, and the tunnel that `dns-proxy` dials through is not up
        // yet at that point.
        (config["route"] as LinkedHashMap<String, Any?>)["default_domain_resolver"] =
            linkedMapOf<String, Any?>(
                "server" to LOCAL_DNS_TAG,
                "strategy" to NODE_RESOLVE_STRATEGY,
            )
        // Present, though empty. sing-box only builds its traffic manager —
        // and therefore only reports uplink/downlink to the CommandClient —
        // when `experimental.clash_api` is set (box.go: `needClashAPI`).
        // Without it every StatusMessage carries zero, so the dashboard's
        // rates and totals sit at 0 B/s forever even while traffic flows.
        // An empty controller opens no HTTP listener: the server is created
        // but never bound.
        config["experimental"] = linkedMapOf<String, Any?>(
            // Off is an empty object, not an omitted key: the traffic manager
            // only exists when `clash_api` is present, and the dashboard's
            // rates depend on it. On adds a listener on loopback and the token
            // the kernel checks every request against.
            "clash_api" to if (localApi == null) {
                emptyMap<String, Any?>()
            } else {
                linkedMapOf<String, Any?>(
                    "external_controller" to localApi.controller,
                    "secret" to localApi.token,
                )
            },
            // Named even when nothing is cached: the daemon forces the cache
            // file on (it passes itself as the platform log writer), so the
            // path is always opened and has to be a distinct one per policy.
            "cache_file" to linkedMapOf<String, Any?>("path" to cacheFileName),
            // M4 memory tuning. `gc_percent` is GOGC by another name: the
            // kernel calls debug.SetGCPercent with it at box start
            // (option/debug.go -> box.go:applyDebugOptions), so it applies
            // after the Go runtime is already up and needs no env-var timing.
            //
            // `memory_limit` is Go's soft memory limit. The kernel divides it
            // by 1.5 before calling debug.SetMemoryLimit, leaving room for the
            // JVM and native allocations in the same process — so the value
            // here is the process budget, not the Go heap. 96 MiB becomes a
            // 64 MiB Go limit. Measured on the vivo (docs/11): the Go heap is
            // only ~9 MB, so this limit never binds and the PSS target of
            // 80 MB is not reached — the floor is shared code and Compose,
            // not GOGC. Kept as a ceiling for larger node lists.
            //
            // FreeOSMemory at a PSS watermark is deliberately not wired: the
            // only exposed path is the unauthenticated debug HTTP server
            // (`experimental.debug.listen`), which also serves pprof heap
            // profiles — those can contain node addresses and UUIDs. The
            // kernel already calls FreeOSMemory after every start/reload
            // (daemon/started_service.go), which is the safe part of that idea.
            "debug" to linkedMapOf<String, Any?>(
                "gc_percent" to GC_PERCENT,
                "memory_limit" to MEMORY_BUDGET_BYTES,
            ),
        )
        return Json.write(config)
    }

    companion object {
        const val PROXY_TAG = "proxy"

        /** The outbound a chained node dials through. Not a route target. */
        const val FRONT_TAG = "front"
        const val AUTO_TAG = "auto"
        const val DIRECT_TAG = "direct"
        const val BLOCK_TAG = "block"
        const val TUN_TAG = "tun-in"

        /** The loopback inbound a subscription fetch dials, when it is on. */
        const val SUBSCRIPTION_IN_TAG = "subscription-in"

        /** The loopback inbound the doctor's service check dials. Always present. */
        const val DIAGNOSTIC_IN_TAG = "doctor-in"

        /** The loopback inbound the SSH terminal dials (127.0.0.1:2082). */
        const val SSH_IN_TAG = "ssh-in"

        /** Where that inbound listens. Loopback only. */
        const val SUBSCRIPTION_PROXY_PORT = 2080
        const val LOCAL_DNS_TAG = "local"
        const val DNS_CN_TAG = "dns-cn"
        const val DNS_PROXY_TAG = "dns-proxy"
        const val GEOSITE_CN_TAG = "geosite-cn"

        /** Google, ahead of the mainland set: Play downloads hit both. */
        const val GOOGLE_TAG = "geosite-google"
        const val ADS_TAG = "ads"

        /**
         * Destinations that are never proxied, whatever network this is.
         *
         * `224.0.0.0/4` is here for discovery: SSDP and mDNS advertise over
         * multicast, and a proxied multicast packet is a device nobody finds.
         * The private ranges are deliberately absent — they are added from the
         * phone's own interface, so that only the network it is standing in is
         * kept direct.
         */
        val ALWAYS_DIRECT_CIDRS = listOf(
            "127.0.0.0/8",
            "::1/128",
            "fe80::/10",
            "224.0.0.0/4",
        )
        const val GEOIP_CN_TAG = "geoip-cn"

        /** GOGC: collect when the heap has grown 50%, not 100%. */
        const val GC_PERCENT = 50

        /**
         * The process budget passed to `debug.memory_limit`.
         *
         * The kernel turns this into a Go heap soft limit of two thirds of the
         * value, so 96 MiB leaves 64 MiB for Go and the rest for the JVM and
         * native code. The vivo measurement (docs/11) found the live Go heap
         * around 9 MB, so this is a ceiling, not a working limit; lower it
         * only with a PSS measurement in hand, because below the live heap the
         * GC runs continuously instead of collecting garbage.
         */
        const val MEMORY_BUDGET_BYTES = 96 * 1024 * 1024

        /** Tag prefix for an outbound that exists only because an app names it. */
        const val PER_APP_TAG_PREFIX = "per-app-"

        /** Tag prefix for a node emitted only because a site lock names it. */
        const val LOCK_TAG_PREFIX = "lock-"

        /** Tag prefix for outbounds emitted for ssh-in node intents (segment I). */
        const val SSH_NODE_TAG_PREFIX = "ssh-node-out-"

        /** AliDNS over HTTPS: reachable from the mainland without a proxy. */
        const val DNS_CN_SERVER = "223.5.5.5"

        /** Cloudflare, reached through the tunnel, for everything else. */
        const val DNS_PROXY_SERVER = "1.1.1.1"

        /**
         * The name the proxy resolver's certificate is issued to.
         *
         * Dialling 1.1.1.1 and verifying the certificate against 1.1.1.1 only
         * works when the endpoint returns a certificate that carries the
         * address as an IP SAN. Through a Cloudflare-fronted relay it does not:
         * the answer is a certificate for a name, and the handshake dies with
         * "x509: cannot validate certificate for 1.1.1.1 because it doesn't
         * contain any IP SANs". Every foreign name then fails to resolve, and
         * the tunnel looks connected while nothing loads.
         *
         * So the address stays as the dial target — it needs no lookup of its
         * own — and the name goes in as the TLS server name, which is what the
         * certificate is checked against and what Cloudflare expects in the
         * SNI anyway.
         */
        const val DNS_PROXY_TLS_NAME = "cloudflare-dns.com"

        /**
         * IPv4 only, like every mainstream Android client's default.
         *
         * With `as_is`, a dual-stack name returns AAAA too, and a direct dial
         * to that address fails on a Wi-Fi network with no IPv6 route:
         * `dial tcp [2408:...]:443: connect: network is unreachable`. Chrome
         * surfaces that as ERR_CONNECTION_RESET on domestic sites while the
         * IPv4 path is fine, so the resolver must not hand out AAAA.
         */
        const val DNS_STRATEGY = "ipv4_only"

        /**
         * The same setting when the tunnel has IPv6.
         *
         * `ipv4_only` would answer every AAAA empty, which is exactly what an
         * IPv6-only host cannot survive. `prefer_ipv4` lets AAAA through and
         * keeps A first; the DNS rules then answer AAAA empty for every name
         * that is not covered by a direct rule, so proxied traffic still only
         * sees IPv4.
         */
        const val DNS_STRATEGY_IPV6 = "prefer_ipv4"

        /** IPv6-only WireGuard targets: DNS64 answers are IPv6, prefer them. */
        const val DNS_STRATEGY_V6_ONLY = "prefer_ipv6"

        /** Tag prefix for imported WireGuard DNS servers. */
        const val V6_DNS_TAG_PREFIX = "wg-dns-"

        /**
         * The address the tun gets when IPv6 is enabled.
         *
         * A ULA, not a global one: it only has to be a valid local address for
         * the interface, and the kernel's auto_route turns it into the IPv6
         * default routes that bring AAAA destinations into the tunnel. The
         * direct outbound then leaves through the physical interface, where the
         * real IPv6 address lives.
         */
        const val IPV6_TUN_ADDRESS = "fdfe:dcba:9876::1/126"

        /**
         * What the node's own hostname is resolved with.
         *
         * Separate from [DNS_STRATEGY] on purpose: that one exists so apps do
         * not get AAAA answers, while this one exists so a node that has only
         * an AAAA record can still be reached. A first, AAAA only when there
         * is no A.
         */
        const val NODE_RESOLVE_STRATEGY = "prefer_ipv4"

        /**
         * Names that can only be answered on the LAN.
         *
         * Matched as suffixes, so `.lan` covers `nas.lan`. These are the
         * special-use names that never resolve publicly; a split-horizon name
         * on a public domain is caught by the response check instead.
         */
        val LAN_DNS_SUFFIXES = listOf(".lan", ".local", ".home.arpa", ".internal")
    }
}


/** A config could not be built from the given profile. Carries no credentials. */
open class ConfigBuildException(message: String) : IllegalArgumentException(message)

/** A v6-only WireGuard target has no imported DNS64 servers to resolve with. */
class WireGuardDnsMissingException(message: String) : ConfigBuildException(message)
