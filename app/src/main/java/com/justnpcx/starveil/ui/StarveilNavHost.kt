package com.justnpcx.starveil.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.annotation.StringRes
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import com.justnpcx.starveil.BuildConfig
import com.justnpcx.starveil.R
import com.justnpcx.starveil.core.kernel.vpn.starveilVpnConsent
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.launch
import com.justnpcx.starveil.feature.dashboard.DashboardScreen
import com.justnpcx.starveil.feature.logs.LogsScreen
import com.justnpcx.starveil.feature.profiles.ProfilesScreen
import com.justnpcx.starveil.feature.profiles.QrScannerScreen
import com.justnpcx.starveil.feature.rules.FlowScreen
import com.justnpcx.starveil.feature.rules.RuleEditorScreen
import com.justnpcx.starveil.feature.rules.RulesScreen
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

/** Also not a tab: the policy is read once, from the About page. */
private const val PRIVACY_ROUTE = "privacy"

/** The language page: three rows, one of them ticked. */
private const val LANGUAGE_ROUTE = "language"

/** The hub the bar's fourth destination opens. */
private const val HUB_ROUTE = "hub"

/** About: reached from the hub's last row, and the only place the brand lives. */
private const val ABOUT_ROUTE = "about"

/**
 * How long a tab switch keeps the outgoing entry composed while the incoming
 * page composes. Once the incoming page announces itself the coordinator cuts
 * to it, so this only has to outlast one cold composition on the slowest
 * device; the hidden entry is disposed when the delay elapses.
 */
private const val TAB_EXIT_HOLD_MS = 1200

/**
 * The four dock tabs, by leaf route. Kept as one set so the transition
 * decision and the same-frame draw cut agree on what a tab is.
 */
private val TAB_ROUTES = setOf(
    "dashboard", "profiles", "rules", "hub",
    "home", "nodes", "rules_tab",
)

/**
 * Z13 §1.1: a tab switch is a single-frame cut.
 *
 * NavHost wraps its pages in an AnimatedContent, and every page is
 * transparent over the shared background. If the outgoing page keeps drawing
 * while the incoming one enters, the old page's ink shows through the new one
 * (the recorded Home -> Rules switch had the old ring and node name row under
 * the Rules skeleton); if it stops drawing when navigation happens, the body
 * is empty for as long as the incoming page takes to compose.
 *
 * So the page decides which one is on screen. Each tab page takes a ticket
 * when it enters composition; the newest page announces its route, and the
 * shell's chrome follows the announcement (see [TabSwitchCoordinator]).
 * Pixels follow the published route inside the draw block, so the outgoing
 * page keeps drawing until the frame the incoming page is ready, and on that
 * frame the old page draws nothing while the new page and the new title,
 * dock selection and wash all appear together.
 *
 * Composition and state are kept alive, so returning to a tab still restores
 * scroll and form state; only pixels are gated here.
 */
@Composable
private fun TabPage(
    route: String,
    content: @Composable () -> Unit,
) {
    val coordinator = LocalTabSwitchCoordinator.current
    val id = remember { coordinator.register() }
    SideEffect {
        if (coordinator.isNewest(id)) coordinator.announce(route)
    }
    Box(
        modifier = Modifier.fillMaxSize().drawWithContent {
            // Read in draw, not only in composition: the publish lands in the
            // same frame the shell's chrome moves, and draw must see it then.
            val visible = coordinator.visibleRoute
            if (visible == null || visible == route) {
                drawContent()
            }
        },
    ) {
        content()
    }
}

@Composable
fun StarveilNavHost(
    navController: NavHostController,
    latencyTester: NodeLatencyTester,
    leakCheckRunner: LeakCheckRunner,
    deepLinks: DeepLinkInbox,
    openDiagnostics: Boolean = false,
    onOpenDiagnosticsHandled: () -> Unit = {},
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

    // Z13 §1.1: tab-to-tab switches are an instant cut (both sides are
    // top-level tabs); secondary pushes and pops keep a short 150ms fade.
    // With motion off everything is a cut.
    //
    // The set holds both spellings of a tab: the leaf route the page lives
    // on ("dashboard", "profiles", "rules") and the graph route the dock
    // actually navigates to ("home", "nodes", "rules_tab"). The outgoing
    // entry of a tab switch is the graph, so a leaf-only set left every tab
    // switch on the 150ms fade — the old page stayed on screen for the whole
    // fade and the two pages overlapped.
    val animations = LocalAnimationsEnabled.current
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
            fadeIn(tween(150))
        }
    fun exitFor(initial: androidx.navigation.NavBackStackEntry?, target: androidx.navigation.NavBackStackEntry?): ExitTransition =
        if (!animations) {
            ExitTransition.None
        } else if (initial.isTab() && target.isTab()) {
            // Z13 §1.1: a tab switch is a cut, and the cut is done by the
            // pages (TabPage gates pixels on the coordinator's published
            // route). The outgoing entry has to stay composed — and fully
            // opaque — until the incoming page has composed and announced
            // itself; otherwise the body is empty for those frames. A delayed
            // zero-length fade keeps the old entry at alpha 1 for long enough
            // for the incoming page to be ready, and once the coordinator
            // publishes the new route the old page draws nothing, so the fade
            // never shows.
            fadeOut(tween(durationMillis = 1, delayMillis = TAB_EXIT_HOLD_MS))
        } else {
            fadeOut(tween(150))
        }
    NavHost(
        navController = navController,
        startDestination = "home",
        modifier = modifier,
        enterTransition = { enterFor(initialState, targetState) },
        exitTransition = { exitFor(initialState, targetState) },
        popEnterTransition = { enterFor(initialState, targetState) },
        popExitTransition = { exitFor(initialState, targetState) },
        // Z13 §1.1: the size change snaps. The default is a spring, and a
        // spring keeps the outgoing page composed for its whole run — with the
        // pages transparent over the shared background, the old page showed
        // through the new one for two frames. A cut disposes it at once.
        sizeTransform = { SizeTransform(clip = false) { _, _ -> snap() } },
    ) {
        navigation(startDestination = Destination.DASHBOARD.route, route = "home") {
        composable(Destination.DASHBOARD.route) {
            TabPage(Destination.DASHBOARD.route) {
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
        }

        navigation(startDestination = Destination.PROFILES.route, route = "nodes") {
        composable(Destination.PROFILES.route) {
            TabPage(Destination.PROFILES.route) {
            ProfilesScreen(
                onTestNodes = onTestNodes,
                onNewNode = { type -> navController.navigate(editorRouteFor(type)) },
                onEditNode = { type, id -> navController.navigate("${editorRouteFor(type)}?id=$id") },
                incomingLink = pendingLink,
                onLinkHandled = { deepLinks.consume() },
                onScan = { navController.navigate(SCAN_ROUTE) },
                scannedLinks = scannedLinks,
                onScannedHandled = { scannedLinks = emptyList() },
            )
            }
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
        composable(Destination.RULES.route) {
            TabPage(Destination.RULES.route) {
            RulesScreen(
                onOpenPerApp = { navController.navigate(PER_APP_ROUTE) },
                onOpenRuleEditor = { id -> navController.navigate("editor/rule?id=$id") },
                onOpenFlow = { navController.navigate(FLOW_ROUTE) },
            )
            }
        }
        }

        navigation(startDestination = Destination.LOGS.route, route = "logs_tab") {
        composable(Destination.LOGS.route) { LogsScreen() }
        }

        composable(HUB_ROUTE) {
            TabPage(HUB_ROUTE) {
            HubScreen(
                onOpenScenes = { navController.navigate("scenes_tab") },
                onOpenLogs = { navController.navigate("logs_tab") },
                onOpenDiagnostics = { navController.navigate("diagnostics") },
                onOpenConnections = { navController.navigate(CONNECTIONS_ROUTE) },
                onOpenSettings = { navController.navigate("settings_tab") },
                onOpenAbout = { navController.navigate(ABOUT_ROUTE) },
            )
            }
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

        composable(FLOW_ROUTE) {
            FlowScreen()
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
