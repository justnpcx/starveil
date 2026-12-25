package com.justnpcx.starveil.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.justnpcx.starveil.core.model.CountryFlags
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.ui.R
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.HubTone
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.theme.withWeight
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale
import com.justnpcx.starveil.core.ui.util.focusRing

/**
 * One node row, shared by the Nodes page and the switch sheet.
 *
 * Two text rows on the left: flag (24dp) + name with a middle ellipsis that
 * keeps the tail; then the protocol as an 11.5sp grey label with a small
 * neutral dot, left-aligned with the name. The right cluster is the sum of
 * the slots that are actually present (star 34 + reading pill 56 = 90dp on the
 * Nodes page and the picker; 0 when neither is present, and the spacer before
 * it is omitted too). The star carries a 48dp touch target that extends right
 * over the pill's left edge; the pill's effective hit zone is the remaining
 * 42×48dp. The row is 72dp tall and a selected row wears selBg plus the pill's
 * solid semantic fill.
 */
@Composable
fun StarveilNodeRow(
    profile: Profile,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    nameSuffix: String? = null,
    /** Optional leading control (a scene-target radio) in place of the flag. */
    leading: (@Composable () -> Unit)? = null,
    leadingSize: Dp = StarveilSpacing.nodeFlagSize,
    highlighted: Boolean = false,
    favorite: Boolean = false,
    onFavorite: (() -> Unit)? = null,
    /** G1: long-press opens the row menu (system timeout). */
    onLongClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    /** Width reserved for the trailing slot: 56dp pill, 20dp check, etc. */
    trailingWidth: Dp = StarveilSpacing.nodePillWidth,
) {
    StarveilCard(
        modifier = modifier
            .fillMaxWidth()
            // 72dp is the floor, not a cap: at fontScale 1.3 the row may grow
            // taller while both lines stay single-line (S1/A1).
            .heightIn(min = StarveilSpacing.nodeCardHeight),
        onClick = onClick,
        onLongClick = onLongClick,
        block = true,
        tone = if (selected || highlighted) CardTone.HIGHLIGHT else CardTone.BASE,
        border = StarveilColors.line,
        borderWidth = StarveilSpacing.hairline,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.nodeCardHeight)
                .padding(horizontal = StarveilSpacing.cardInset),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = if (leading != null) {
                    Modifier.size(leadingSize)
                } else {
                    Modifier.size(StarveilSpacing.nodeBadgeWidth, StarveilSpacing.nodeBadgeHeight)
                },
                contentAlignment = Alignment.Center,
            ) {
                if (leading != null) {
                    leading()
                } else {
                    CountryCodeBadge(profile.country)
                }
            }
            Spacer(modifier = Modifier.width(StarveilSpacing.md))
            Column(modifier = Modifier.weight(1f).testTag("node-row-name")) {
                MiddleEllipsisText(
                    text = profile.name + nameSuffix.orEmpty(),
                    style = StarveilType.rowTitle,
                    color = StarveilColors.ink,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(nodeProtocolTone(profile.type).ink),
                    )
                    Spacer(modifier = Modifier.width(StarveilSpacing.xs))
                    Text(
                        text = nodeProtocolShortName(profile.type),
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink2,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // B2: the cluster is the sum of the slots that exist — star 34 +
            // trailing (pill 56 / check 20). With no slots at all the spacer
            // goes too and the name column runs the full card width.
            val clusterWidth =
                (if (onFavorite != null) StarveilSpacing.nodeRowStarWidth else 0.dp) +
                    (if (trailing != null) trailingWidth else 0.dp)
            if (clusterWidth > 0.dp) {
                Spacer(modifier = Modifier.width(StarveilSpacing.md))
                Row(
                    modifier = Modifier.width(clusterWidth),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End,
                ) {
                    if (onFavorite != null) {
                        NodeRowAction(
                            icon = if (favorite) StarveilIcons.StarFilled else StarveilIcons.StarOutline,
                            contentDescription = stringResource(
                                if (favorite) {
                                    R.string.core_node_favorite_remove
                                } else {
                                    R.string.core_node_favorite_add
                                },
                            ),
                            tint = if (favorite) StarveilColors.accent else StarveilColors.ink2,
                            onClick = onFavorite,
                            size = StarveilSpacing.nodeRowStarWidth,
                            touchAlign = Alignment.Start,
                            fillState = favorite,
                            stateDescription = stringResource(
                                if (favorite) R.string.core_node_favorite_on else R.string.core_node_favorite_off,
                            ),
                        )
                    }
                    if (trailing != null) {
                        Box(
                            modifier = Modifier.width(trailingWidth),
                            contentAlignment = Alignment.Center,
                        ) {
                            trailing()
                        }
                    }
                }
            }
        }
    }
}

/**
 * The neutral country-code badge: 32×30, corner 8dp, two letters 11sp
 * SemiBold ink2 centred on the grey block; unknown is `··`. Never themed.
 */
@Composable
fun CountryCodeBadge(iso: String?, modifier: Modifier = Modifier) {
    val code = CountryFlags.code(iso) ?: "··"
    Box(
        modifier = modifier
            .size(StarveilSpacing.nodeBadgeWidth, StarveilSpacing.nodeBadgeHeight)
            .clip(RoundedCornerShape(StarveilSpacing.nodeBadgeCorner))
            .background(StarveilColors.swOff),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = code,
            style = StarveilType.rowSub.withWeight(FontWeight(600)).copy(
                fontSize = 11.sp,
                lineHeight = 13.sp,
            ),
            color = StarveilColors.ink2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NodeRowAction(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    size: Dp = StarveilSpacing.nodeRowActionSize,
    /**
     * Which side the 48dp touch target extends into: the star extends right
     * (Alignment.Start) over the pill's left edge, or left in RTL. The star's
     * target owns 0..48 of the 90dp cluster; the pill keeps 48..90.
     */
    touchAlign: Alignment.Horizontal = Alignment.Start,
    /** For the favourite star: its filled state drives the FLIP fill spring. */
    fillState: Boolean? = null,
    stateDescription: String? = null,
) {
    val motionScale = effectiveMotionScale()
    val animations = motionScale > 0f
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (animations && pressed && fillState != null) {
            if (fillState) Motion.scaleUnstar else Motion.scaleStar
        } else {
            1f
        },
        animationSpec = Motion.enter(Motion.press, motionScale),
        label = "row-action-press",
    )
    val fillScale = remember { Animatable(1f) }
    var lastFill by remember { mutableStateOf(fillState) }
    LaunchedEffect(fillState, motionScale) {
        val previous = lastFill
        lastFill = fillState
        if (fillState == null || previous == null) return@LaunchedEffect
        when {
            fillState && !previous -> {
                if (motionScale > 0f) {
                    fillScale.snapTo(1.15f)
                    fillScale.animateTo(1f, Motion.springOrSnap(Motion.springStar, motionScale))
                } else {
                    fillScale.snapTo(1f)
                }
            }
            !fillState && previous -> {
                if (motionScale > 0f) {
                    fillScale.snapTo(Motion.scaleUnstar)
                    fillScale.animateTo(1f, Motion.exit(Motion.short, motionScale))
                } else {
                    fillScale.snapTo(1f)
                }
            }
        }
    }
    val shift = (StarveilSpacing.touchTarget - size) / 2
    // E-A3: the 48dp target extends inward toward the pill. In RTL the cluster
    // is mirrored, so "inward" is the opposite physical x direction.
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val shiftX = if (isRtl) -shift else shift
    // A1: star/overflow win the overlap over the pill's edges (zIndex puts
    // their 48dp targets above the pill in hit testing).
    Box(modifier = Modifier.size(size).zIndex(1f), contentAlignment = Alignment.Center) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .size(16.dp)
                .graphicsLayer {
                    scaleX = pressScale * fillScale.value
                    scaleY = pressScale * fillScale.value
                },
        )
        Box(
            modifier = Modifier
                .requiredSize(StarveilSpacing.touchTarget)
                // Physical offset: the RTL mirror is applied explicitly above.
                .absoluteOffset(x = if (touchAlign == Alignment.Start) shiftX else -shiftX)
                .clip(CircleShape)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick,
                )
                .focusRing(focused, 24.dp, StarveilColors.accent)
                .semantics {
                    this.contentDescription = contentDescription
                    if (stateDescription != null) this.stateDescription = stateDescription
                },
        )
    }
}

/** Protocol dots are neutral; the family is already named in the subline. */
@Composable
fun nodeProtocolTone(type: ProfileType): HubTone =
    HubTone(bg = StarveilColors.sunken, ink = StarveilColors.ink2)

/** The protocol's short label for a node row. */
fun nodeProtocolShortName(type: ProfileType): String = when (type) {
    ProfileType.VLESS -> "VLESS"
    ProfileType.VMESS -> "VMess"
    ProfileType.TROJAN -> "Trojan"
    ProfileType.SHADOWSOCKS -> "SS"
    ProfileType.HYSTERIA2 -> "HY2"
    ProfileType.TUIC -> "TUIC"
    ProfileType.WIREGUARD -> "WG"
    ProfileType.OTHER -> "?"
}
