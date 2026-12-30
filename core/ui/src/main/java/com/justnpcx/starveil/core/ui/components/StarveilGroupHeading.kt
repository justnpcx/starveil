package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType

/**
 * z71 A2/F4: the app's one list group heading.
 *
 * Group name 13sp SemiBold ink1 (Latin and CJK share the same component and
 * weight), unit count 13sp ink2 right after it, optional mode caption, and an
 * optional trailing ⋮ whose 48dp target keeps the header row at the line box
 * height so heading → card stays the one 8dp gap. The name truncates with a
 * tail ellipsis; the count is never clipped. Left edge is the caller's page
 * margin (x=16).
 */
@Composable
fun StarveilGroupHeading(
    name: String,
    countText: String,
    a11y: String,
    modifier: Modifier = Modifier,
    modeLabel: String? = null,
    menuDescription: String? = null,
    onMenu: (() -> Unit)? = null,
    /** Keeps a long name at least this wide before truncating (D2: 96dp). */
    nameMinWidth: Dp? = null,
) {
    val density = LocalDensity.current
    val lineHeight = with(density) { StarveilType.sectionHeading.lineHeight.toDp() }
    val rowHeight = maxOf(StarveilSpacing.sectionHeadingHeight, lineHeight)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = rowHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) { contentDescription = a11y },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = name,
                style = StarveilType.sectionHeading,
                color = StarveilColors.ink,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .then(if (nameMinWidth != null) Modifier.widthIn(min = nameMinWidth) else Modifier)
                    .lineHeightBox(StarveilType.sectionHeading)
                    .testTag("group-name"),
            )
            if (countText.isNotEmpty()) {
                Text(
                    text = "·",
                    style = StarveilType.sectionCount,
                    color = StarveilColors.ink2,
                    modifier = Modifier
                        .padding(horizontal = StarveilSpacing.xs)
                        .lineHeightBox(StarveilType.sectionCount),
                )
                Text(
                    text = countText,
                    style = StarveilType.sectionCount,
                    color = StarveilColors.ink2,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier
                        .lineHeightBox(StarveilType.sectionCount)
                        .testTag("group-count"),
                )
            }
            if (!modeLabel.isNullOrEmpty()) {
                Spacer(modifier = Modifier.width(StarveilSpacing.xs))
                Text(
                    text = modeLabel,
                    style = StarveilType.sectionCount,
                    color = StarveilColors.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.lineHeightBox(StarveilType.sectionCount),
                )
            }
        }
        if (onMenu != null) {
            val interaction = remember { MutableInteractionSource() }
            Layout(
                content = {
                    Box(
                        modifier = Modifier
                            .size(StarveilSpacing.touchTarget)
                            .clip(StarveilShapes.chip)
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                role = Role.Button,
                                onClick = onMenu,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = StarveilIcons.More,
                            contentDescription = menuDescription,
                            tint = StarveilColors.ink2,
                            modifier = Modifier.size(StarveilSpacing.chevronRowEnd),
                        )
                    }
                },
            ) { measurables, constraints ->
                val placeable = measurables.first().measure(
                    constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity),
                )
                val h = rowHeight.roundToPx()
                layout(placeable.width, h) {
                    placeable.place(0, (h - placeable.height) / 2)
                }
            }
        }
    }
}
