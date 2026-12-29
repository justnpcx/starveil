package com.justnpcx.starveil.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.snap
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.annotation.StringRes
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import com.justnpcx.starveil.BuildConfig
import com.justnpcx.starveil.SSH_FEATURE_ENABLED
import com.justnpcx.starveil.R
import com.justnpcx.starveil.core.kernel.vpn.starveilVpnConsent
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import com.justnpcx.starveil.feature.dashboard.DashboardScreen
import com.justnpcx.starveil.feature.logs.LogsScreen
import com.justnpcx.starveil.feature.profiles.ProfilesScreen
import com.justnpcx.starveil.feature.profiles.QrScannerScreen
import com.justnpcx.starveil.feature.rules.FlowScreen
import com.justnpcx.starveil.feature.rules.RuleEditorScreen
import com.justnpcx.starveil.feature.rules.RulesCustomScreen
import com.justnpcx.starveil.feature.rules.RulesEffectiveScreen
import com.justnpcx.starveil.feature.rules.RulesScreen
import com.justnpcx.starveil.feature.rules.RulesSiteLocksScreen
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.probe.LeakCheckRunner
import com.justnpcx.starveil.core.probe.NodeLatencyTester
import com.justnpcx.starveil.deeplink.DeepLinkInbox
import com.justnpcx.starveil.notification.FailureNotifications
import com.justnpcx.starveil.di.ProtocolRegistryEntryPoint
import com.justnpcx.starveil.feature.editor.ProfileEditorScreen
import com.justnpcx.starveil.feature.rules.ScenesScreen
import com.justnpcx.starveil.feature.settings.KeepAliveScreen
import com.justnpcx.starveil.feature.settings.PerAppScreen
import com.justnpcx.starveil.feature.settings.LanguageScreen
import com.justnpcx.starveil.feature.settings.PrivacyScreen
import com.justnpcx.starveil.feature.settings.ConnectionsScreen
import com.justnpcx.starveil.feature.settings.DnsLogScreen
import com.justnpcx.starveil.feature.settings.RuleHitsScreen
import com.justnpcx.starveil.feature.settings.RuleTestScreen
import com.justnpcx.starveil.feature.settings.SettingsScreen
import com.justnpcx.starveil.feature.ssh.ui.ForwardScreen
import com.justnpcx.starveil.feature.ssh.ui.SshHelpRoute
import com.justnpcx.starveil.feature.ssh.ui.HostEditScreen
import com.justnpcx.starveil.feature.ssh.ui.HostListScreen
import com.justnpcx.starveil.feature.ssh.ui.SshKeepAliveRoute
import com.justnpcx.starveil.feature.ssh.ui.SftpScreen
import com.justnpcx.starveil.feature.ssh.ui.TerminalScreen
import com.justnpcx.starveil.feature.ssh.ui.KeyvaultScreen
import com.justnpcx.starveil.feature.ssh.ui.PairingScreen
import com.justnpcx.starveil.feature.ssh.ui.SshDbGuard
import com.justnpcx.starveil.feature.ssh.ui.SyncScreen
import com.justnpcx.starveil.feature.ssh.ui.terminal.TerminalSettingsScreen

/** Destinations. Adding a screen = adding one entry here + one composable below. */
enum class Destination(
    val route: String,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    // "Home", not "Dashboard": five tabs leave ~72dp per label, and the longer
    // word wrapped to two lines on device (the trailing "d" dropped onto its
    // own row). The screen itself is still the dashboard.
    DASHBOARD("dashboard", R.string.nav_home, StarveilIcons.Dashboard),
    PROFILES("profiles", R.string.nav_nodes, StarveilIcons.Nodes),
    RULES("rules", R.string.nav_rules, StarveilIcons.Route),
    LOGS("logs", R.string.nav_logs, StarveilIcons.Terminal),
    SETTINGS("settings", R.string.nav_settings, StarveilIcons.Settings),
}

/** Not a tab: reached from Settings, which is where the exception list lives. */
private const val PER_APP_ROUTE = "perapp"

/** Full screen, outside the shell: no top bar over the camera preview. */
private const val SCAN_ROUTE = "scan"
private const val SCENES_ROUTE = "scenes"
private const val SCENES_NEW_ROUTE = "scenes/new?name={name}"
private const val KEEP_ALIVE_ROUTE = "keepalive"
private const val RULE_TEST_ROUTE = "ruletest"
private const val RULE_HITS_ROUTE = "rulehits"
private const val CONNECTIONS_ROUTE = "connections"
private const val DNS_LOG_ROUTE = "dnslog"

/** The rule editor: a full-screen page, like the node editor. */
private const val RULE_EDITOR_ROUTE = "editor/rule?id={id}"

/** The full flow table, one level below the rules overview. */
private const val FLOW_ROUTE = "flow"

/** C2: the rules overview's secondary pages, all inside the rules_tab graph. */
private const val RULES_EFFECTIVE_ROUTE = "rules/effective"
private const val RULES_CUSTOM_ROUTE = "rules/custom"
private const val RULES_SITE_LOCKS_ROUTE = "rules/site-locks"

/** Also not a tab: the policy is read once, from the About page. */
private const val PRIVACY_ROUTE = "privacy"

/** The language page: three rows, one of them ticked. */
private const val LANGUAGE_ROUTE = "language"

/** The hub the bar's fourth destination opens. */
private const val HUB_ROUTE = "hub"

/** SSH nested graph (registered only when SSH_FEATURE_ENABLED is true). */
private const val SSH_ROUTE = "ssh"
private const val SSH_HOSTS_ROUTE = "ssh/hosts"
private const val SSH_EDIT_NEW_ROUTE = "ssh/edit"
private const val SSH_EDIT_ROUTE = "ssh/edit/{hostUuid}"
private const val SSH_KEYVAULT_ROUTE = "ssh/keyvault"
private const val SSH_SYNC_ROUTE = "ssh/sync"
private const val SSH_PAIRING_ROUTE = "ssh/pairing"
private const val SSH_TERMINAL_ROUTE = "ssh/terminal/{hostUuid}"
private const val SSH_SFTP_ROUTE = "ssh/sftp/{hostUuid}?sessionUuid={sessionUuid}"
private const val SSH_FORWARD_ROUTE = "ssh/forward/{hostUuid}?sessionUuid={sessionUuid}"
private const val SSH_SETTINGS_ROUTE = "ssh/settings/{hostUuid}"
private const val SSH_KEEPALIVE_ROUTE = "ssh/keepalive?hostUuid={hostUuid}"
private const val SSH_HELP_ROUTE = "ssh/help?hostUuid={hostUuid}"

/** About: reached from the hub's last row, and the only place the brand lives. */
private const val ABOUT_ROUTE = "about"

/**
 * The four dock tabs, by leaf route. Kept as one set so the transition
 * decision and the same-frame draw cut agree on what a tab is.
 */
private val TAB_ROUTES = setOf(
    "dashboard", "profiles", "rules", "hub",
    "home", "nodes", "rules_tab",
)

@Composable
fun StarveilNavHost(
    navController: NavHostController,
    latencyTester: NodeLatencyTester,
    leakCheckRunner: LeakCheckRunner,
    deepLinks: DeepLinkInbox,
    openDiagnostics: Boolean = false,
    onOpenDiagnosticsHandled: () -> Unit = {},
    sshEnabled: Boolean = SSH_FEATURE_ENABLED,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // The only kernel surface :app touches: the narrow consent port.
    val vpnConsent = remember(context) { starveilVpnConsent(context) }
    var pendingConnect by remember { mutableStateOf<(() -> Unit)?>(null) }

    // Both come from the Activity: they need the kernel, they live in
    // :core:probe, and the screens below only receive callbacks.
    val scope = rememberCoroutineScope()
    // The page's one sweep: the bar's refresh passes every node, and the
    // sheet's single test measures one.
    val onTestNodes: (List<Long>, (String) -> Unit) -> Unit = { ids, onResult ->
        scope.launch { onResult(latencyTester.testNodes(ids)) }
    }
    // z71 A3: the Auto tap measures the selector's scope and picks the lowest.
    val onMeasureNodes: (List<Long>, (Map<Long, Long?>) -> Unit) -> Unit = { ids, onResult ->
        scope.launch {
            val results = kotlinx.coroutines.coroutineScope {
                ids.map { id ->
                    async { id to latencyTester.testNode(id).measuredMs }
                }.awaitAll().toMap()
            }
            onResult(results)
        }
    }

    val onRunLeakCheck: () -> Unit = {
        scope.launch { leakCheckRunner.run() }
    }

    // One editor route per protocol, assembled from the registry: adding a
    // protocol adds its editor without touching this graph. The route strings
    // live on the descriptors (ProtocolDescriptor.editorRoute).
    val descriptors = remember(context) {
        EntryPointAccessors.fromApplication(
            context.applicationContext,
            ProtocolRegistryEntryPoint::class.java,
        ).protocolRegistry().all()
    }
    val editorRouteFor: (ProfileType) -> String = { type ->
        descriptors.firstOrNull { it.type == type }?.editorRoute ?: Destination.PROFILES.route
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* the tunnel runs either way; the notice is the only thing gated */ }

    val consentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        // Only continue on an explicit grant; a denial leaves the connect
        // alone and the kernel start will report PermissionDenied.
        if (result.resultCode == Activity.RESULT_OK) pendingConnect?.invoke()
        pendingConnect = null
    }

    // On-demand permissions: VPN consent is asked when connecting, and the
    // notification permission only when the tunnel first needs its foreground
    // notice (Android 13+). Neither is an onboarding screen.
    val requestVpnConsent: (onGranted: () -> Unit) -> Unit = { onGranted ->
        val proceed = {
            if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            onGranted()
        }
        val intent = vpnConsent.consentIntent()
        if (intent == null) {
            proceed() // consent already held
        } else {
            pendingConnect = proceed
            consentLauncher.launch(intent)
        }
    }

    // A link that arrived before there was a screen — a cold launch from a
    // share sheet, or onboarding still to get through. It waits in the inbox
    // until this composition exists, then the Nodes tab is where it belongs:
    // that is the screen that can show what the import did.
    val pendingLink by deepLinks.pending.collectAsStateWithLifecycle()
    // What the scanner collected, held here for the trip back to the nodes
    // page: the scan destination pops before the list recomposes.
    var scannedLinks by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(pendingLink) {
        if (pendingLink == null) return@LaunchedEffect
        navController.navigate("nodes") {
            // The tab bar's own rule: one entry per tab, state restored. A
            // link tapped while on Settings must not stack a second Nodes.
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(openDiagnostics) {
        if (openDiagnostics) {
            navController.navigate("diagnostics")
            onOpenDiagnosticsHandled()
        }
    }

    // Flag off: a restored state or external navigation into any SSH route is
    // redirected to the Hub rather than showing a half-built screen.
    val currentEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentEntry?.destination?.route
    LaunchedEffect(sshEnabled, currentRoute) {
        if (!sshEnabled && currentRoute != null && currentRoute.startsWith("ssh")) {
            navController.navigate(HUB_ROUTE) {
                popUpTo(navController.graph.findStartDestination().id)
                launchSingleTop = true
            }
        }
    }

    // M2-3: secondary push slides in from the right (24dp → 0) and fades on
    // medium+enter; the lower page fades out on short+exit without moving.
    // Pop reverses it: popExit slides back on exit(medium), popEnter fades on
    // short+enter. Tab switches and reduced motion are cuts.
    val motionScale = effectiveMotionScale()
    val animations = motionScale > 0f
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // E-A3: a secondary push slides in from the layout's end edge; RTL mirrors
    // the +24dp physical offset to −24dp.
    val pushOffsetPx = navPushOffsetPx(
        with(LocalDensity.current) { StarveilSpacing.xl.toPx().toInt() },
        isRtl,
    )
    // One state for every tab page: the route the shell is on right now.
    // It lives above the NavHost so it is already up to date on the frame
    // the switch happens, and the incoming page reads the new route in the
    // same frame it is composed.
    fun androidx.navigation.NavBackStackEntry?.isTab(): Boolean =
        this?.destination?.route in TAB_ROUTES
    fun enterFor(initial: androidx.navigation.NavBackStackEntry?, target: androidx.navigation.NavBackStackEntry?): EnterTransition =
        if (!animations || (initial.isTab() && target.isTab())) {
            EnterTransition.None
        } else {
            fadeIn(animationSpec = Motion.enter(Motion.medium, motionScale)) +
                slideInHorizontally(
                    animationSpec = Motion.enter(Motion.medium, motionScale),
                    initialOffsetX = { pushOffsetPx },
                )
        }
    fun exitFor(initial: androidx.navigation.NavBackStackEntry?, target: androidx.navigation.NavBackStackEntry?): ExitTransition =
        if (!animations) {
            ExitTransition.None
        } else if (initial.isTab() && target.isTab()) {
            // A tab switch is a cut on both sides: the outgoing tab leaves on
            // the same frame the incoming one arrives, with no held exit.
            ExitTransition.None
        } else {
            fadeOut(animationSpec = Motion.exit(Motion.short, motionScale))
        }
    fun popEnterFor(initial: androidx.navigation.NavBackStackEntry?, target: androidx.navigation.NavBackStackEntry?): EnterTransition =
        if (!animations) {
            EnterTransition.None
        } else {
            fadeIn(animationSpec = Motion.enter(Motion.short, motionScale))
        }
    fun popExitFor(initial: androidx.navigation.NavBackStackEntry?, target: androidx.navigation.NavBackStackEntry?): ExitTransition =
        if (!animations) {
            ExitTransition.None
        } else {
            fadeOut(animationSpec = Motion.exit(Motion.medium, motionScale)) +
                slideOutHorizontally(
                    animationSpec = Motion.exit(Motion.medium, motionScale),
                    targetOffsetX = { pushOffsetPx },
                )
        }
    NavHost(
        navController = navController,
        startDestination = "home",
        modifier = modifier,
        enterTransition = { enterFor(initialState, targetState) },
        exitTransition = { exitFor(initialState, targetState) },
        popEnterTransition = { popEnterFor(initialState, targetState) },
        popExitTransition = { popExitFor(initialState, targetState) },
        // Z13 §1.1: the size change snaps. The default is a spring, and a
        // spring keeps the outgoing page composed for its whole run — with the
        // pages transparent over the shared background, the old page showed
        // through the new one for two frames. A cut disposes it at once.
        sizeTransform = { SizeTransform(clip = false) { _, _ -> snap() } },
    ) {
        navigation(startDestination = Destination.DASHBOARD.route, route = "home") {
        composable(Destination.DASHBOARD.route) {
            DashboardScreen(
                requestVpnConsent = requestVpnConsent,
                onOpenNodes = {
                    navController.navigate("nodes") {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onOpenDiagnostics = { navController.navigate("diagnostics") },
                onOpenSettings = { navController.navigate("settings_tab") },
                onTestNode = { id ->
                    latencyTester.testNode(id)
                },
                onEditNode = { type, id ->
                    navController.navigate("${editorRouteFor(type)}?id=$id")
                },
                onFailureNotice = { text ->
                    FailureNotifications.post(context, text)
                },
            )
        }
        }

        navigation(startDestination = Destination.PROFILES.route, route = "nodes") {
        composable(Destination.PROFILES.route) {
            ProfilesScreen(
                onTestNodes = onTestNodes,
                onMeasureNodes = onMeasureNodes,
                onNewNode = { type -> navController.navigate(editorRouteFor(type)) },
                onEditNode = { type, id -> navController.navigate("${editorRouteFor(type)}?id=$id") },
                incomingLink = pendingLink,
                onLinkHandled = { deepLinks.consume() },
                onScan = { navController.navigate(SCAN_ROUTE) },
                scannedLinks = scannedLinks,
                onScannedHandled = { scannedLinks = emptyList() },
            )
        }
        // A full-screen destination, outside the shell: no top bar, no drawer.
        composable(SCAN_ROUTE) {
            QrScannerScreen(
                onCancel = { navController.popBackStack() },
                onDone = { links ->
                    scannedLinks = links
                    navController.popBackStack()
                },
            )
        }
        }

        navigation(startDestination = Destination.RULES.route, route = "rules_tab") {
        composable(Destination.RULES.route) { entry ->
            val owner = remember(entry) { navController.getBackStackEntry("rules_tab") }
            RulesScreen(
                onOpenPerApp = { navController.navigate(PER_APP_ROUTE) },
                onOpenEffective = { navController.navigate(RULES_EFFECTIVE_ROUTE) },
                onOpenCustom = { navController.navigate(RULES_CUSTOM_ROUTE) },
                onOpenSiteLocks = { navController.navigate(RULES_SITE_LOCKS_ROUTE) },
                onOpenFlow = { navController.navigate(FLOW_ROUTE) },
                viewModel = hiltViewModel(owner),
            )
        }
        composable(RULES_EFFECTIVE_ROUTE) { entry ->
            val owner = remember(entry) { navController.getBackStackEntry("rules_tab") }
            RulesEffectiveScreen(viewModel = hiltViewModel(owner))
        }
        composable(RULES_CUSTOM_ROUTE) { entry ->
            val owner = remember(entry) { navController.getBackStackEntry("rules_tab") }
            RulesCustomScreen(
                onOpenRuleEditor = { id -> navController.navigate("editor/rule?id=$id") },
                viewModel = hiltViewModel(owner),
            )
        }
        composable(RULES_SITE_LOCKS_ROUTE) { entry ->
            val owner = remember(entry) { navController.getBackStackEntry("rules_tab") }
            RulesSiteLocksScreen(viewModel = hiltViewModel(owner))
        }
        composable(FLOW_ROUTE) { entry ->
            val owner = remember(entry) { navController.getBackStackEntry("rules_tab") }
            FlowScreen(viewModel = hiltViewModel(owner))
        }
        }

        navigation(startDestination = Destination.LOGS.route, route = "logs_tab") {
        composable(Destination.LOGS.route) { LogsScreen() }
        }

        composable(HUB_ROUTE) {
            HubScreen(
                onOpenScenes = { navController.navigate("scenes_tab") },
                onOpenLogs = { navController.navigate("logs_tab") },
                onOpenDiagnostics = { navController.navigate("diagnostics") },
                onOpenConnections = { navController.navigate(CONNECTIONS_ROUTE) },
                onOpenSettings = { navController.navigate("settings_tab") },
                onOpenAbout = { navController.navigate(ABOUT_ROUTE) },
                onOpenSsh = { navController.navigate(SSH_HOSTS_ROUTE) },
                onOpenSshSync = { navController.navigate(SSH_SYNC_ROUTE) },
                sshEnabled = sshEnabled,
            )
        }
        composable(ABOUT_ROUTE) {
            AboutScreen(onOpenPrivacy = { navController.navigate(PRIVACY_ROUTE) })
        }

        navigation(startDestination = Destination.SETTINGS.route, route = "settings_tab") {
        composable(Destination.SETTINGS.route) {
            SettingsScreen(
                onOpenPerApp = { navController.navigate(PER_APP_ROUTE) },
                onOpenKeepAlive = { navController.navigate(KEEP_ALIVE_ROUTE) },
                onOpenPrivacy = { navController.navigate(PRIVACY_ROUTE) },
                onOpenLanguage = { navController.navigate(LANGUAGE_ROUTE) },
                // A build with no DSN has no crash reporting, so the switch is
                // hidden rather than shown doing nothing.
                crashReportingAvailable = BuildConfig.SENTRY_DSN.isNotBlank(),
            )
        }
        composable(PER_APP_ROUTE) {
            PerAppScreen()
        }
        }

        navigation(startDestination = SCENES_ROUTE, route = "scenes_tab") {
        composable(SCENES_ROUTE) {
            ScenesScreen()
        }
        composable(
            route = SCENES_NEW_ROUTE,
            arguments = listOf(
                navArgument("name") {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) { entry ->
            ScenesScreen(draftName = entry.arguments?.getString("name"))
        }
        }

        navigation(startDestination = RULE_TEST_ROUTE, route = "diagnostics") {
        composable(RULE_TEST_ROUTE) {
            RuleTestScreen(
                onRunLeakCheck = onRunLeakCheck,
                onOpenDnsLog = { navController.navigate(DNS_LOG_ROUTE) },
                onOpenRuleHits = { navController.navigate(RULE_HITS_ROUTE) },
            )
        }
        }

        composable(
            route = RULE_EDITOR_ROUTE,
            arguments = listOf(
                navArgument("id") {
                    type = NavType.LongType
                    // Absent means "new rule".
                    defaultValue = 0L
                },
            ),
        ) { entry ->
            RuleEditorScreen(
                ruleId = entry.arguments?.getLong("id") ?: 0L,
                onDone = { navController.popBackStack() },
            )
        }

        composable(CONNECTIONS_ROUTE) {
            ConnectionsScreen()
        }
        composable(DNS_LOG_ROUTE) {
            DnsLogScreen()
        }
        composable(RULE_HITS_ROUTE) {
            RuleHitsScreen()
        }
        composable(KEEP_ALIVE_ROUTE) {
            KeepAliveScreen()
        }
        composable(PRIVACY_ROUTE) {
            PrivacyScreen()
        }
        composable(LANGUAGE_ROUTE) {
            LanguageScreen()
        }

        if (sshEnabled) {
            navigation(startDestination = SSH_HOSTS_ROUTE, route = SSH_ROUTE) {
                composable(SSH_HOSTS_ROUTE) {
                    SshDbGuard(onBack = { navController.popBackStack() }) {
                        HostListScreen(
                            onOpenEdit = { uuid ->
                                if (uuid == null) navController.navigate(SSH_EDIT_NEW_ROUTE)
                                else navController.navigate("ssh/edit/$uuid")
                            },
                            onOpenKeyvault = { navController.navigate(SSH_KEYVAULT_ROUTE) },
                            onConnect = { uuid -> navController.navigate("ssh/terminal/$uuid") },
                            onOpenKeepAlive = { navController.navigate("ssh/keepalive") },
                            onOpenHelp = { navController.navigate("ssh/help") },
                        )
                    }
                }
                composable(SSH_EDIT_NEW_ROUTE) {
                    SshDbGuard(onBack = { navController.popBackStack() }) {
                        HostEditScreen(
                            onDone = { navController.popBackStack() },
                            onOpenKeyvault = { navController.navigate(SSH_KEYVAULT_ROUTE) },
                        )
                    }
                }
                composable(
                    route = SSH_EDIT_ROUTE,
                    arguments = listOf(navArgument("hostUuid") { type = NavType.StringType }),
                ) {
                    SshDbGuard(onBack = { navController.popBackStack() }) {
                        HostEditScreen(
                            onDone = { navController.popBackStack() },
                            onOpenKeyvault = { navController.navigate(SSH_KEYVAULT_ROUTE) },
                        )
                    }
                }
                composable(SSH_KEYVAULT_ROUTE) {
                    SshDbGuard(onBack = { navController.popBackStack() }) { KeyvaultScreen() }
                }
                composable(SSH_SYNC_ROUTE) {
                    SshDbGuard(onBack = { navController.popBackStack() }) {
                        SyncScreen(
                            onBack = { navController.popBackStack() },
                            onOpenPairing = { navController.navigate(SSH_PAIRING_ROUTE) },
                        )
                    }
                }
                composable(SSH_PAIRING_ROUTE) {
                    SshDbGuard(onBack = { navController.popBackStack() }) {
                        PairingScreen(
                            onBack = { navController.popBackStack() },
                            onOpenSync = { navController.navigate(SSH_SYNC_ROUTE) },
                        )
                    }
                }
                composable(
                    route = SSH_TERMINAL_ROUTE,
                    arguments = listOf(navArgument("hostUuid") { type = NavType.StringType }),
                ) { entry ->
                    SshDbGuard(onBack = { navController.popBackStack() }) {
                        val terminalHostUuid = entry.arguments?.getString("hostUuid")
                        TerminalScreen(
                            onBack = { navController.popBackStack() },
                            onOpenSettings = { uuid -> navController.navigate("ssh/settings/$uuid") },
                            onOpenHelp = { navController.navigate("ssh/help?hostUuid=$terminalHostUuid") },
                            onOpenEdit = { uuid -> navController.navigate("ssh/edit/$uuid") },
                            onOpenFiles = { hostUuid, sessionUuid ->
                                navController.navigate("ssh/sftp/$hostUuid?sessionUuid=$sessionUuid")
                            },
                            onOpenForward = { hostUuid, sessionUuid ->
                                navController.navigate("ssh/forward/$hostUuid?sessionUuid=$sessionUuid")
                            },
                        )
                    }
                }
                composable(
                    route = SSH_SFTP_ROUTE,
                    arguments = listOf(
                        navArgument("hostUuid") { type = NavType.StringType },
                        navArgument("sessionUuid") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                    ),
                ) {
                    SshDbGuard(onBack = { navController.popBackStack() }) {
                        SftpScreen(onBack = { navController.popBackStack() })
                    }
                }
                composable(
                    route = SSH_FORWARD_ROUTE,
                    arguments = listOf(
                        navArgument("hostUuid") { type = NavType.StringType },
                        navArgument("sessionUuid") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                    ),
                ) {
                    SshDbGuard(onBack = { navController.popBackStack() }) {
                        ForwardScreen(onBack = { navController.popBackStack() })
                    }
                }
                composable(
                    route = SSH_SETTINGS_ROUTE,
                    arguments = listOf(navArgument("hostUuid") { type = NavType.StringType }),
                ) {
                    SshDbGuard(onBack = { navController.popBackStack() }) {
                        TerminalSettingsScreen(
                            onBack = { navController.popBackStack() },
                            onOpenKeepAlive = { navController.navigate("ssh/keepalive") },
                            onOpenHelp = { navController.navigate("ssh/help") },
                        )
                    }
                }
                composable(
                    route = SSH_KEEPALIVE_ROUTE,
                    arguments = listOf(
                        navArgument("hostUuid") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                    ),
                ) {
                    SshDbGuard(onBack = { navController.popBackStack() }) {
                        SshKeepAliveRoute(onBack = { navController.popBackStack() })
                    }
                }
                composable(
                    route = SSH_HELP_ROUTE,
                    arguments = listOf(
                        navArgument("hostUuid") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                    ),
                ) {
                    SshDbGuard(onBack = { navController.popBackStack() }) {
                        SshHelpRoute(onBack = { navController.popBackStack() })
                    }
                }
            }
        }

        descriptors.forEach { descriptor ->
            composable(
                route = "${descriptor.editorRoute}?id={id}",
                arguments = listOf(
                    navArgument("id") {
                        type = NavType.LongType
                        // Absent means "create a new node".
                        defaultValue = 0L
                    },
                ),
            ) { entry ->
                ProfileEditorScreen(
                    type = descriptor.type,
                    profileId = entry.arguments?.getLong("id") ?: 0L,
                    onDone = { navController.popBackStack() },
                )
            }
        }
    }
}

/** E-A3: secondary push slide offset; RTL mirrors the physical +24dp to −24dp. */
internal fun navPushOffsetPx(basePx: Int, isRtl: Boolean): Int = if (isRtl) -basePx else basePx
