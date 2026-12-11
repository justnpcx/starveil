package com.justnpcx.starveil.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.justnpcx.starveil.R
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilMotion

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

/** The dock's own height, above the system gesture inset. */
private val DOCK_HEIGHT = 66.dp

/** Air around the dock, so the page shows through and it reads as floating. */
private val DOCK_SIDE = 14.dp
private val DOCK_BOTTOM = 10.dp
private val DOCK_TOP = 6.dp

/** The pill's own inset from the dock's edge. */
private val PILL_INSET = 6.dp

private val DockShape = RoundedCornerShape(30.dp)
private val PillShape = RoundedCornerShape(24.dp)

/**
 * The navigation bar: a floating capsule, not a full-width slab.
 *
 * The dock sits 14dp in from each side and 10dp above the gesture inset, with
 * the page visible around it. Inside, the four destinations share equal width
 * and one pill marks the current one. The pill slides on a soft spring; the
 * icon and label only change colour, so a press never puts a shape on screen.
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
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(DOCK_HEIGHT)
                .shadow(
                    elevation = 18.dp,
                    shape = DockShape,
                    ambientColor = StarveilColors.shadowTint.copy(alpha = 0.14f),
                    spotColor = StarveilColors.shadowTint.copy(alpha = 0.14f),
                )
                .clip(DockShape)
                .background(StarveilColors.card)
                .border(1.dp, StarveilColors.line.copy(alpha = 0.7f), DockShape),
        ) {
            val slot = (maxWidth - PILL_INSET * 2) / 4
            val index = section.ordinal
            val pillX by animateDpAsState(
                targetValue = PILL_INSET + slot * index,
                animationSpec = StarveilMotion.springSoftDp,
                label = "dock-pill-x",
            )
            // A soft wash under the selected pill, so the marker has a face
            // rather than being a flat cut-out.
            Box(
                modifier = Modifier
                    .offset(x = pillX, y = PILL_INSET)
                    .width(slot)
                    .height(DOCK_HEIGHT - PILL_INSET * 2)
                    .clip(PillShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                StarveilColors.selBg,
                                StarveilColors.selBg.copy(alpha = 0.78f),
                            ),
                        ),
                    ),
            )
            Row(modifier = Modifier.fillMaxWidth().height(DOCK_HEIGHT)) {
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
}

/**
 * One destination.
 *
 * No press indication: a ripple, a slot-sized highlight or a pill flashing
 * under the finger is the exact defect this bar was changed twice to remove.
 * The only moving part is the selection pill, and it moves when the selection
 * changes, not when a finger lands.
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
        animationSpec = StarveilMotion.stateTransition(),
        label = "dock-tint",
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1f,
        animationSpec = StarveilMotion.springSnappy,
        label = "dock-icon",
    )
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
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
            modifier = Modifier
                .size(23.dp)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                },
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
