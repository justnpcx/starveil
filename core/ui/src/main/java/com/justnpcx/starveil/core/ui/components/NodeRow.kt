package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.justnpcx.starveil.core.model.CountryFlags
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.ui.R
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.HubTone
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType

/**
 * One node row, shared by the Nodes page and the switch sheet.
 *
 * Two text rows on the left: flag (24dp) + name with a middle ellipsis that
 * keeps the tail; then the protocol as an 11.5sp grey label with a small
 * family-colour dot, left-aligned with the name. The right cluster (star 40,
 * reading pill 56, overflow 40) is one group, right-aligned and vertically
 * centred across both rows. The row is 72dp tall and a selected row wears the
 * page's selection wash plus the pill's solid accent fill.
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
    onMenu: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    StarveilCard(
        modifier = modifier
            .fillMaxWidth()
            .height(StarveilSpacing.nodeCardHeight),
        onClick = onClick,
        block = true,
        tone = if (selected || highlighted) CardTone.HIGHLIGHT else CardTone.BASE,
        border = StarveilColors.glassBorder,
        borderWidth = StarveilSpacing.hairline,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(StarveilSpacing.nodeCardHeight)
                .padding(start = StarveilSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(if (leading != null) leadingSize else StarveilSpacing.nodeFlagSize),
                contentAlignment = Alignment.Center,
            ) {
                if (leading != null) {
                    leading()
                } else {
                    CountryFlags.flag(profile.country)?.let { flag ->
                        Text(
                            text = flag,
                            fontSize = 18.sp,
                            lineHeight = 20.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(StarveilSpacing.xs))
            Column(modifier = Modifier.weight(1f)) {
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
                        style = StarveilType.label.copy(
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.Normal,
                        ),
                        color = StarveilColors.ink2,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End,
            ) {
                if (onFavorite != null) {
                    NodeRowAction(
                        icon = if (favorite) StarveilIcons.Star else StarveilIcons.StarOutline,
                        contentDescription = stringResource(
                            if (favorite) {
                                R.string.core_node_favorite_remove
                            } else {
                                R.string.core_node_favorite_add
                            },
                        ),
                        tint = if (favorite) StarveilColors.hubSettings.ink else StarveilColors.ink2,
                        onClick = onFavorite,
                    )
                }
                if (trailing != null) {
                    Box(contentAlignment = Alignment.Center) {
                        trailing()
                    }
                }
                if (onMenu != null) {
                    NodeRowAction(
                        icon = StarveilIcons.More,
                        contentDescription = stringResource(R.string.core_node_actions),
                        tint = StarveilColors.ink2,
                        onClick = onMenu,
                    )
                }
            }
        }
    }
}

@Composable
private fun NodeRowAction(
    icon: ImageVector,
    contentDescription: String,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(StarveilSpacing.nodeRowActionSize)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
    }
}

/** A protocol's family colour, shared by the row's dot and its avatar. */
@Composable
fun nodeProtocolTone(type: ProfileType): HubTone = when (type) {
    // TLS-shaped proxies.
    ProfileType.VLESS, ProfileType.VMESS, ProfileType.TROJAN -> StarveilColors.hubLogs
    // The legacy stream-cipher family.
    ProfileType.SHADOWSOCKS -> StarveilColors.hubScenes
    // QUIC / UDP transports.
    ProfileType.HYSTERIA2, ProfileType.TUIC -> StarveilColors.hubDiagnostics
    // Everything else that is still a tunnel.
    ProfileType.WIREGUARD -> StarveilColors.hubSettings
    ProfileType.OTHER -> HubTone(bg = StarveilColors.segBg, ink = StarveilColors.ink2)
}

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
