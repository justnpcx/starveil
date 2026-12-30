package com.justnpcx.starveil.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.NavHostController
import com.justnpcx.starveil.R
import com.justnpcx.starveil.core.ui.components.LocalOverlayState
import com.justnpcx.starveil.core.ui.components.LocalTopBarActions
import com.justnpcx.starveil.core.ui.components.OverlayState
import com.justnpcx.starveil.core.ui.components.StarveilBackground
import com.justnpcx.starveil.core.ui.components.TopBarActionsState
import com.justnpcx.starveil.core.ui.components.StarveilIconAction
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.components.StarveilChevronAction
import com.justnpcx.starveil.core.ui.components.ChevronDirection

/** The four destinations the bar lists. Everything else is a page below one. */
private val TOP_LEVEL_ROUTES = setOf("dashboard", "profiles", "rules", "hub")

/**
 * Routes that own the whole window.
 *
 * The scanner and the node editor are full-screen on purpose — the camera
 * preview has no room for a bar, and the editor is a form with its own footer —
 * so the shell draws nothing over them, not even the navigation bar.
 */
private fun ownsWindow(route: String?): Boolean =
    route == "scan" ||
        route?.startsWith("editor/") == true ||
        route?.startsWith("ssh/terminal/") == true ||
        route?.startsWith("ssh/sftp/") == true ||
        route?.startsWith("ssh/forward/") == true ||
        route?.startsWith("ssh/pairing") == true ||
        route?.startsWith("ssh/settings/") == true ||
        route?.startsWith("ssh/help") == true ||
        route?.startsWith("ssh/keepalive") == true

/**
 * The app's frame: a top bar, the page, and the navigation bar.
 *
 * One navigation system: a floating dock that sits inside the page rather than
 * across its bottom edge, with the four destinations that carry the app's own
 * pages and a hub for everything else. The page shows around it on all three
 * sides, which is what makes it read as floating rather than as a slab.
 */
@Composable
fun StarveilShell(
    navController: NavHostController,
    snackbarHost: @Composable () -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    // Every piece of chrome (title, dock selection, background wash) follows
    // the current leaf route of the NavController in the same frame as the
    // page itself. No delayed hold and no coordinator: a tab switch is a cut
    // that lands on one frame.
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route
    val fullWindow = ownsWindow(route)
    val secondary = route != null && !fullWindow && route !in TOP_LEVEL_ROUTES
    val title = titleFor(route)
    // Z7 §2: the four tab pages share one 28sp Bold title (tabTitle), on the
    // same x=16 line and 56dp bar; secondary pages keep the smaller pageTitle
    // so their hierarchy stays below the tab they came from.
    val topLevelTitle = route == null || route in TOP_LEVEL_ROUTES
    val actions = remember { TopBarActionsState() }

    // Z12 §4: the info layer is a translucent half sheet over the whole
    // window, so the dock's words would ghost through its bottom band. The
    // dock stops drawing while an overlay is up, and keeps its height.
    val overlay = remember { OverlayState() }

    fun go(section: NavSection) {
        navController.navigate(routeFor(section)) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            // The hub is a page rather than a tab with its own history: its
            // item always lands on the list, even from a page opened out of
            // it. Restoring the saved stack here would put the user back on
            // the scene they had open and leave no way to reach the hub at
            // all — which is exactly what it did.
            restoreState = section != NavSection.MORE
        }
    }

    // The page's own background lives here, not in MainActivity: the wash is
    // allowed on the home page only, and this is the one place that knows which
    // page is showing.
    StarveilBackground(showWash = route == "dashboard") {
        CompositionLocalProvider(LocalOverlayState provides overlay) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = Color.Transparent,
                // Zero: the top bar handles the status bar for every page it
                // frames, and the navigation bar handles the gesture inset for
                // itself. Applying them here as well would double both.
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    // Z13 §1.2: the top bar slot is the same 56dp + status
                    // bar on all four tabs; home keeps it empty as breathing
                    // room, so every tab's content starts on the same line.
                    if (!fullWindow) {
                        StarveilTopBar(
                            // Z13 §3.1: the home tab has no title. Before the
                            // first entry arrives the route is still null, and
                            // the bar must already be the empty one it will
                            // stay: a "Home" word flashing in and out on
                            // cold start is a flicker of its own.
                            title = if (route == null || route == "dashboard") "" else title,
                            topLevelTitle = topLevelTitle,
                            showBack = secondary,
                            onBack = { navController.popBackStack() },
                            actions = if (route == null || route == "dashboard") null else actions.content,
                        )
                    }
                },
                bottomBar = {
                    // Z13 §4.2: secondary pages have no dock.
                    if (!fullWindow && !secondary) {
                        StarveilNavBar(
                            currentRoute = route,
                            onSelect = ::go,
                        )
                    }
                },
                snackbarHost = snackbarHost,
                content = { padding ->
                    CompositionLocalProvider(
                        LocalTopBarActions provides actions,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(padding)
                                .then(
                                    if (!fullWindow && secondary) {
                                        Modifier.navigationBarsPadding()
                                    } else {
                                        Modifier
                                    },
                                ),
                        ) {
                            content(PaddingValues(StarveilSpacing.none))
                            // Z13 §2.3: the 38dp background fade above the
                            // dock, so scrolled rows fade out instead of
                            // running through the dock's words. It is a draw
                            // only, never a touch target.
                            if (!fullWindow && !secondary) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(StarveilSpacing.dockFadeHeight)
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color.Transparent, StarveilColors.bg),
                                            ),
                                        ),
                                )
                            }
                        }
                    }
                },
            )
        }
    }
}

/**
 * The page's name, and the one global action.
 *
 * 56dp, and no menu glyph: the navigation bar is the navigation. A secondary
 * page gets the arrow back to the page it came from — the hub, or the settings
 * page for the pages that hang off it — and keeps its own title.
 */
@Composable
internal fun StarveilTopBar(
    title: String,
    topLevelTitle: Boolean,
    showBack: Boolean,
    onBack: () -> Unit,
    actions: (@Composable RowScope.() -> Unit)?,
) {
    val titleStyle = if (topLevelTitle) StarveilType.pageTitle else StarveilType.subPageTitle
    // A (z45①): secondary pages use the 52dp bar; the four tab pages keep 56.
    val barHeight = if (topLevelTitle) {
        StarveilSpacing.topBarHeight
    } else {
        StarveilSpacing.secondaryTopBarHeight
    }
    // z71 E1: 4dp start + 44dp hit + 8dp gap puts the title on x=56; the
    // 20dp chevron container inside the hit box starts on x=16.
    val titleStart = if (showBack) {
        StarveilSpacing.sm
    } else {
        StarveilSpacing.pageMargin - StarveilSpacing.xs
    }
    val largeFont = LocalDensity.current.fontScale >= 1.5f
    if (!largeFont) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StarveilColors.bg)
                .statusBarsPadding()
                .heightIn(min = barHeight)
                .testTag("topbar")
                // C3: start keeps the old 4dp inset so the back arrow and the
                // title's left edge do not move; end is the page margin so
                // actions' end edge lines up with the content column.
                .padding(start = StarveilSpacing.xs, end = StarveilSpacing.pageMargin),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showBack) {
                StarveilChevronAction(
                    direction = ChevronDirection.Left,
                    contentDescription = stringResource(R.string.nav_back),
                    onClick = onBack,
                    tint = StarveilColors.ink,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    // The title hangs on the page margin, the same 24dp the
                    // pages use: a title inset differently reads as a bug.
                    .padding(start = titleStart),
            ) {
                Text(
                    text = title,
                    style = titleStyle,
                    color = StarveilColors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("topbar-title"),
                )
            }
            actions?.invoke(this)
        }
        return
    }
    // Large font: the title gets the whole width and may take two lines;
    // actions move to a fixed row under it rather than eating the title's
    // width ("L...", "Connec..."). Still outside the page scroll, and focus
    // order stays title then actions.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(StarveilColors.bg)
            .statusBarsPadding()
            .testTag("topbar")
            // C3: start keeps the old 4dp inset; end padding lives on the
            // rows below so the action row's end edge is exactly pageMargin.
            .padding(start = StarveilSpacing.xs),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = StarveilSpacing.xs)
                .heightIn(min = barHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showBack) {
                StarveilChevronAction(
                    direction = ChevronDirection.Left,
                    contentDescription = stringResource(R.string.nav_back),
                    onClick = onBack,
                    tint = StarveilColors.ink,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = titleStart),
            ) {
                Text(
                    text = title,
                    style = titleStyle,
                    color = StarveilColors.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("topbar-title"),
                )
            }
        }
        if (actions != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("topbar-actions")
                    .heightIn(min = StarveilSpacing.touchTarget)
                    // C3: same end line as the content column.
                    .padding(end = StarveilSpacing.pageMargin),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
                content = actions,
            )
        }
    }
}

/** The bar's destination for a section. */
private fun routeFor(section: NavSection): String = when (section) {
    NavSection.HOME -> "home"
    NavSection.NODES -> "nodes"
    NavSection.RULES -> "rules_tab"
    NavSection.MORE -> "hub"
}

/** Every route the shell can frame, and the word it wears. */
@Composable
private fun titleFor(route: String?): String = stringResource(
    when (route) {
        "profiles" -> R.string.nav_nodes
        "rules" -> R.string.nav_rules
        "hub" -> R.string.nav_more
        "scenes", "scenes/new?name={name}" -> R.string.nav_scenes
        "logs" -> R.string.nav_logs
        "settings" -> R.string.nav_settings
        "ruletest" -> R.string.nav_diagnostics
        "about" -> R.string.nav_about
        "perapp" -> R.string.nav_per_app
        "keepalive" -> R.string.nav_keep_alive
        "connections" -> R.string.nav_connections
        "dnslog" -> R.string.nav_dns_log
        "flow" -> R.string.nav_flow
        "rules/effective" -> R.string.nav_rules_effective
        "rules/custom" -> R.string.nav_rules_custom
        "rules/site-locks" -> R.string.nav_rules_site_locks
        "rulehits" -> R.string.nav_rule_hits
        "privacy" -> R.string.nav_privacy
        "language" -> R.string.nav_language
        "ssh/hosts" -> R.string.ssh_nav_hosts
        "ssh/edit" -> R.string.ssh_nav_add
        "ssh/edit/{hostUuid}" -> R.string.ssh_nav_edit
        "ssh/keyvault" -> R.string.ssh_nav_keyvault
        "ssh/sync" -> R.string.ssh_nav_sync
        "ssh/terminal/{hostUuid}" -> R.string.ssh_nav_connect
        "ssh/settings" -> R.string.ssh_nav_terminal_settings
        "ssh/settings/{hostUuid}" -> R.string.ssh_nav_terminal_settings
        "ssh/keepalive", "ssh/keepalive?hostUuid={hostUuid}" -> R.string.ssh_nav_keepalive
        "ssh/help", "ssh/help?hostUuid={hostUuid}" -> R.string.ssh_nav_help
        else -> R.string.nav_home
    },
)
