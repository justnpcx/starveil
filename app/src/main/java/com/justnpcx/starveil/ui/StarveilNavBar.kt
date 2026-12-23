package com.justnpcx.starveil.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.R
import com.justnpcx.starveil.core.ui.components.LocalOverlayState
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.theme.withWeight
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale
import com.justnpcx.starveil.core.ui.util.focusRing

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
 * Z13 §2 (amendment 1): 13sp labels (selected ink/600, unselected ink2 at
 * 100%), a 18×2dp theme-colour short line under the selected word that slides
 * in 150ms, and a 38dp fade mask above the dock (drawn by the shell). The dock
 * keeps its 66dp height and hides its words while a full-window overlay is up.
 */
@Composable
fun StarveilNavBar(
    currentRoute: String?,
    onSelect: (NavSection) -> Unit,
) {
    val section = navSectionFor(currentRoute)
    val overlayOpen = LocalOverlayState.current.open
    val motionScale = effectiveMotionScale()
    val sections = NavSection.entries
    val selectedIndex = sections.indexOf(section).coerceAtLeast(0)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .height(StarveilSpacing.dockHeight),
    ) {
        val slotWidth = maxWidth / sections.size
        val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val indicatorLtr = slotWidth * selectedIndex +
            (slotWidth - StarveilSpacing.dockIndicatorWidth) / 2
        val indicatorX by animateDpAsState(
            targetValue = if (isRtl) {
                maxWidth - indicatorLtr - StarveilSpacing.dockIndicatorWidth
            } else {
                indicatorLtr
            },
            animationSpec = Motion.standard(Motion.short, motionScale),
            label = "dock-indicator",
        )
        Row(modifier = Modifier.fillMaxSize()) {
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
        if (!overlayOpen) {
            val textLine = with(LocalDensity.current) {
                StarveilType.navLabel.lineHeight.toDp()
            }
            val indicatorTop = (maxHeight - (textLine + StarveilSpacing.xs +
                StarveilSpacing.dockIndicatorHeight)) / 2 + textLine + StarveilSpacing.xs
            Box(
                modifier = Modifier
                    .offset(x = indicatorX, y = indicatorTop)
                    .size(
                        width = StarveilSpacing.dockIndicatorWidth,
                        height = StarveilSpacing.dockIndicatorHeight,
                    )
                    .clip(RoundedCornerShape(StarveilSpacing.dockIndicatorCorner))
                    .background(StarveilColors.accent),
            )
        }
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
    // M2-1: the word's colour and weight sync over colorSync while the page
    // itself cuts; the short line slides on short+standard.
    val motionScale = effectiveMotionScale()
    val animations = motionScale > 0f
    val tint by animateColorAsState(
        targetValue = if (selected) StarveilColors.ink else StarveilColors.ink2,
        animationSpec = Motion.standard(Motion.colorSync, motionScale),
        label = "dock-tint",
    )
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (animations && pressed) Motion.scaleTab else 1f,
        animationSpec = Motion.standard(Motion.micro, motionScale),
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
                indication = ripple(color = StarveilColors.selBg),
                role = Role.Tab,
                onClick = onClick,
            )
            .focusRing(focused, StarveilSpacing.md, StarveilColors.accent)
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
                style = StarveilType.navLabel.withWeight(
                    if (selected) FontWeight(600) else FontWeight(500),
                ),
                color = tint,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // Reserve the indicator's height on every tab so the words share one
        // baseline whether or not they are selected.
        Spacer(modifier = Modifier.height(StarveilSpacing.xs))
        Spacer(modifier = Modifier.height(StarveilSpacing.dockIndicatorHeight))
    }
}
