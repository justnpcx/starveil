package com.justnpcx.starveil.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.R
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilMotion
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled

/**
 * The four places the bar can reach.
 *
 * [MORE] is not a page of its own content: it is the hub that holds the rest of
 * the app, and every screen below it keeps the hub lit. That is the whole
 * reason this bar replaced the floating capsule — the capsule had no way to say
 * where you were on a screen it did not list, so those screens had no active
 * item at all.
 */
enum class NavSection { HOME, NODES, RULES, MORE }

/**
 * Which destination a route belongs to.
 *
 * Everything that is not one of the three named pages belongs to the hub: the
 * scenes, the logs, the self-check, the settings and the about page are all
 * reached through it, and none of them is a fifth tab.
 */
fun navSectionFor(route: String?): NavSection = when {
    route == "dashboard" -> NavSection.HOME
    route == "profiles" || route == "scan" -> NavSection.NODES
    route == "rules" -> NavSection.RULES
    else -> NavSection.MORE
}

/** Air around the dock, so the page shows through and it reads as floating. */
private val DOCK_SIDE = 14.dp
private val DOCK_BOTTOM = 10.dp
private val DOCK_TOP = 6.dp

private val DockShape = RoundedCornerShape(30.dp)

/**
 * The navigation bar: a floating capsule, not a full-width slab.
 *
 * The dock sits 14dp in from each side and 10dp above the gesture inset, with
 * the page visible around it. Inside, the four destinations share equal width
 * and the current one is told by colour alone: no pill, no scaling, no weight
 * change. A marker that travels is a second animation competing with the page
 * transition for the same 260ms, and at 66dp the tint is already unambiguous.
 *
 * Material's own NavigationBar is gone because its indicator is tied to the
 * item's press state. The tab semantics, equal slots and touch targets are
 * kept here by hand.
 */
@Composable
fun StarveilNavBar(
    currentRoute: String?,
    onSelect: (NavSection) -> Unit,
) {
    val section = navSectionFor(currentRoute)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = DOCK_SIDE, end = DOCK_SIDE, top = DOCK_TOP, bottom = DOCK_BOTTOM),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(StarveilSpacing.dockHeight)
                .shadow(
                    elevation = 10.dp,
                    shape = DockShape,
                    ambientColor = StarveilColors.shadowTint.copy(alpha = 0.12f),
                    spotColor = StarveilColors.shadowTint.copy(alpha = 0.12f),
                )
                .clip(DockShape)
                .background(StarveilColors.card)
                .border(1.dp, StarveilColors.line.copy(alpha = 0.7f), DockShape),
        ) {
            NavItem(
                icon = StarveilIcons.Home,
                label = stringResource(R.string.nav_home),
                selected = section == NavSection.HOME,
                onClick = { onSelect(NavSection.HOME) },
            )
            NavItem(
                icon = StarveilIcons.Nodes,
                label = stringResource(R.string.nav_nodes),
                selected = section == NavSection.NODES,
                onClick = { onSelect(NavSection.NODES) },
            )
            NavItem(
                icon = StarveilIcons.Route,
                label = stringResource(R.string.nav_rules),
                selected = section == NavSection.RULES,
                onClick = { onSelect(NavSection.RULES) },
            )
            NavItem(
                icon = StarveilIcons.Grid,
                label = stringResource(R.string.nav_more),
                selected = section == NavSection.MORE,
                onClick = { onSelect(NavSection.MORE) },
            )
        }
    }
}

/**
 * One destination.
 *
 * No ripple, no slot-sized highlight: the feedback is the app-wide 0.97
 * press scale — enough to say "this took the tap", nothing that flashes a
 * pill under the finger. The selection pill still moves only when the
 * selection changes.
 */
@Composable
private fun RowScope.NavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val state = stringResource(
        if (selected) R.string.nav_item_selected else R.string.nav_item_unselected,
    )
    val tint by animateColorAsState(
        targetValue = if (selected) StarveilColors.selInk else StarveilColors.ink2,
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
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(23.dp),
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.xs))
        Text(
            text = label,
            // Bottom-bar labels: 12sp/16sp, Medium 500 at rest, SemiBold 600
            // selected. The line box is fixed, so the weight change cannot
            // move the icon or the row.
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
