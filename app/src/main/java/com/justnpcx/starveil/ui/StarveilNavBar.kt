package com.justnpcx.starveil.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.justnpcx.starveil.R
import com.justnpcx.starveil.core.ui.components.LocalOverlayState
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilMotion
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled

/**
 * The four places the bar can reach.
 *
 * [MORE] is not a page of its own content: it is the hub that holds the rest of
 * the app, and every screen below it keeps the hub lit.
 */
enum class NavSection { HOME, NODES, RULES, MORE }

/** Which destination a route belongs to. */
fun navSectionFor(route: String?): NavSection = when {
    route == "dashboard" -> NavSection.HOME
    route == "profiles" || route == "scan" -> NavSection.NODES
    route == "rules" -> NavSection.RULES
    else -> NavSection.MORE
}

/**
 * The navigation bar: four text-only tabs, no capsule and no background.
 *
 * Z12 §3.2: the dock's capsule container, shadow, border and icons are gone on
 * every page, not only on Home. Each tab is its own word — selected ink/600,
 * unselected ink2/500, 12sp — over a full-height touch target. The tab
 * semantics, equal slots and press scale are kept.
 *
 * While a full-window overlay is up (the home info layer) the words are not
 * drawn: the sheet's 92% surface would otherwise let them ghost through its
 * bottom band. The bar keeps its height, so the page does not jump.
 */
@Composable
fun StarveilNavBar(
    currentRoute: String?,
    onSelect: (NavSection) -> Unit,
) {
    val section = navSectionFor(currentRoute)
    val overlayOpen = LocalOverlayState.current.open
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .height(StarveilSpacing.dockHeight),
    ) {
        NavItem(
            label = stringResource(R.string.nav_home),
            selected = section == NavSection.HOME,
            onClick = { onSelect(NavSection.HOME) },
            visible = !overlayOpen,
        )
        NavItem(
            label = stringResource(R.string.nav_nodes),
            selected = section == NavSection.NODES,
            onClick = { onSelect(NavSection.NODES) },
            visible = !overlayOpen,
        )
        NavItem(
            label = stringResource(R.string.nav_rules),
            selected = section == NavSection.RULES,
            onClick = { onSelect(NavSection.RULES) },
            visible = !overlayOpen,
        )
        NavItem(
            label = stringResource(R.string.nav_more),
            selected = section == NavSection.MORE,
            onClick = { onSelect(NavSection.MORE) },
            visible = !overlayOpen,
        )
    }
}

/** One destination: just its word, colour and weight say which tab is lit. */
@Composable
private fun RowScope.NavItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    visible: Boolean = true,
) {
    val state = stringResource(
        if (selected) R.string.nav_item_selected else R.string.nav_item_unselected,
    )
    val tint by animateColorAsState(
        targetValue = if (selected) StarveilColors.ink else StarveilColors.ink2,
        animationSpec = StarveilMotion.stateTransition(LocalAnimationsEnabled.current),
        label = "dock-tint",
    )
    val animations = LocalAnimationsEnabled.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (animations && pressed) StarveilMotion.PRESSED_SCALE else 1f,
        animationSpec = if (animations) StarveilMotion.springSnappy else tween(0),
        label = "dock-press",
    )
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics {
                stateDescription = state
                this.selected = selected
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (visible) {
            Text(
                text = label,
                style = StarveilType.navLabel.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = tint,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
