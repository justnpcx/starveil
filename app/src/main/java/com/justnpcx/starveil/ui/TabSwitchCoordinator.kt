package com.justnpcx.starveil.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The four dock tabs, by the leaf route their page lives on.
 *
 * The graph routes the dock navigates to ("home", "nodes", "rules_tab") are
 * the entry points; the leaf routes ("dashboard", "profiles", "rules") are
 * what the page is actually called.
 */
val TAB_LEAF_ROUTES = setOf("dashboard", "profiles", "rules", "hub")

/**
 * Which tab owns the screen.
 *
 * Z13 §1.1: a tab switch is a cut, and a cut lands on one frame.
 *
 * The two halves of the screen do not switch at the same time on their own.
 * The shell's title follows the navigation immediately, while the incoming
 * page is composed and laid out a few hundred milliseconds later — so the
 * screen showed the new title over an empty page for half a second, and
 * before that the old page's ink under the new title.
 *
 * So the page decides. A tab page announces itself when it is composed as
 * the newest page; the shell's chrome (title, dock selection, background
 * wash) then follows the coordinator instead of the navigation, and the
 * page pixels follow it too. The switch is one frame: old page out, new
 * page in, title with it.
 */
@Stable
class TabSwitchCoordinator {
    /**
     * The tab that owns the screen.
     *
     * The shell reads it for the title, the dock selection and the wash; the
     * pages read it for their pixels.
     */
    var currentRoute by mutableStateOf<String?>(null)
        private set

    /**
     * The tab whose pixels are on screen.
     *
     * A page announces itself one frame before it draws: the announcement
     * moves the chrome, and the pixels move with the chrome. Keeping the two
     * apart is what makes the change land on a single frame — the pixels
     * would otherwise follow the announcement a frame earlier than the
     * title does, and the screen would show the new page under the old
     * title.
     */
    var visibleRoute by mutableStateOf<String?>(null)
        private set

    private var counter = 0
    private var newest = 0

    /** A tab page takes a number when it is composed; the newest one wins. */
    fun register(): Int {
        counter += 1
        newest = counter
        return counter
    }

    /** True for the page that was composed last — the incoming one. */
    fun isNewest(id: Int): Boolean = id == newest

    /** The incoming page says so. */
    fun announce(route: String) {
        if (currentRoute != route) {
            currentRoute = route
        }
    }

    /** The chrome has moved; the pixels move with it. */
    internal fun publish() {
        visibleRoute = currentRoute
    }
}

val LocalTabSwitchCoordinator = compositionLocalOf { TabSwitchCoordinator() }

/**
 * Keeps the pixels in step with the chrome.
 *
 * The announcement lands in the frame the shell recomposes; the pixels are
 * published in the same frame, right after that recomposition, so the title
 * and the page change together.
 */
@Composable
fun TabSwitchSync(coordinator: TabSwitchCoordinator) {
    val route = coordinator.currentRoute
    SideEffect { coordinator.publish() }
    // The read above is what subscribes this to the announcement.
    @Suppress("UNUSED_EXPRESSION")
    route
}
