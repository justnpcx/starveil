package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.res.stringResource
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.R
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.focusRing

/**
 * A page's title row: the title, and the actions that belong to the page.
 *
 * Hand-rolled rather than a TopAppBar because the bar's own insets and heights
 * put the title somewhere the 8dp grid does not reach, and every page here has
 * the same two things in the same place.
 */
@Composable
fun StarveilPageHeader(
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = StarveilSpacing.pageMargin,
                end = StarveilSpacing.md,
                top = StarveilSpacing.lg,
                bottom = StarveilSpacing.md,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = StarveilType.pageTitle,
            color = StarveilColors.ink,
            modifier = Modifier.weight(1f),
        )
        actions()
    }
}

/** An icon action in a header: 24dp glyph, 48dp target. */
@Composable
fun StarveilIconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: androidx.compose.ui.graphics.Color = StarveilColors.ink,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Box(
        modifier = modifier
            .size(48.dp)
            // A 48dp square is the touch target, not the shape: without the
            // clip the ripple fills the square and the corners show.
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .focusRing(focused, 24.dp, StarveilColors.accent),
        contentAlignment = Alignment.Center,
    ) {
        StarveilAutoMirroredIcon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
    }
}

/**
 * The search field: a glass capsule, as the demo draws it — the thinner 55%
 * material, a 1dp white edge, and a magnifier that is never a button.
 */
@Composable
fun StarveilSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    /**
     * A control at the far end of the same field.
     *
     * Part of the field rather than a second button beside it: the search box
     * and what narrows the list are one bar, and two rounded rectangles side by
     * side would read as two unrelated controls.
     */
    trailing: (@Composable () -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.touchTarget)
            .clip(StarveilShapes.search)
            .background(StarveilColors.card)
            .border(
                1.dp,
                if (focused) StarveilColors.accent else StarveilColors.line,
                StarveilShapes.search,
            )
            .padding(horizontal = StarveilSpacing.cardInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = StarveilIcons.Search,
            contentDescription = null,
            tint = StarveilColors.ink2,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(StarveilSpacing.md))
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = StarveilType.rowSub.copy(color = StarveilColors.ink),
                cursorBrush = SolidColor(StarveilColors.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused },
            )
        }
        // A clear button, because a search field without one leaves the only
        // way out as the keyboard's backspace — and on a long query that is a
        // keypress per character. Hidden while empty so it does not look like a
        // control that does nothing.
        if (value.isNotEmpty()) {
            IconButton(
                onClick = { onValueChange("") },
                // 48dp of touch around a 16dp glyph: the field is 48 tall, so
                // this costs no height and the clear is no longer a miss.
                modifier = Modifier
                    .size(48.dp)
                    .focusRing(StarveilSpacing.focusRingRadiusPill, StarveilColors.accent),
            ) {
                Icon(
                    imageVector = StarveilIcons.Close,
                    contentDescription = stringResource(R.string.core_search_clear),
                    tint = StarveilColors.ink2,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        trailing?.invoke()
    }
}


/**
 * A group caption: the mono face, uppercase, secondary ink.
 *
 * One per card in Settings, and nowhere else — a caption is what turns a list
 * into a group, and a page that captions everything has no groups.
 */
@Composable
fun StarveilGroupHeader(
    text: String,
    modifier: Modifier = Modifier,
    /**
     * The block's one add entry, at the caption's right end.
     *
     * A page with several kinds of object used to grow a page-level + plus a
     * text link inside one card plus a button in its empty state. One block,
     * one door: the caption owns it, and it is a 48dp text action like every
     * other text link.
     */
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    /** 0 when the caller's list already applies the page margin. */
    horizontalInset: Dp = StarveilSpacing.pageMargin,
    /** 0 when the caller's list already separates items. */
    bottomInset: Dp = StarveilSpacing.groupTitleToCard,
) {
    // E3: total height = groupGap + max(headerRowHeight, textLineHeight - 2)
    // + bottomInset. At fontScale 1.0 tech's 16dp line gives 14dp, so the
    // block stays exactly 24 + 14 + 8 = 46dp as in 1.0.11; at larger scales
    // the row grows with the caption instead of clipping it.
    val density = LocalDensity.current
    val captionLineHeight = with(density) { StarveilType.tech.lineHeight.toDp() }
    val rowHeight = maxOf(StarveilSpacing.headerRowHeight, captionLineHeight - StarveilSpacing.groupHeaderLineTrim)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(StarveilSpacing.groupGap + rowHeight + bottomInset)
            .padding(
                start = horizontalInset,
                end = horizontalInset,
                // 16 above (group gap) and 8 below (caption-to-card).
                top = StarveilSpacing.groupGap,
                bottom = bottomInset,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text.uppercase(),
            style = StarveilType.tech,
            color = StarveilColors.ink2,
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null && onAction != null) {
            // The action keeps its 48dp touch target but reports only the
            // header line's height, so the caption-to-card gap stays one 8dp
            // layer instead of growing to half the touch target.
            Box(
                modifier = Modifier.layout { measurable, constraints ->
                    val placeable = measurable.measure(
                        constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity),
                    )
                    val h = rowHeight.roundToPx()
                    layout(placeable.width, h) {
                        placeable.place(0, (h - placeable.height) / 2)
                    }
                },
            ) {
                StarveilTextAction(text = actionLabel, onClick = onAction)
            }
        }
    }
}

/**
 * A run of chips that wraps instead of scrolling.
 *
 * A horizontally scrolling chip row hides its last chip off the edge and
 * relies on a fade to hint that more exists; on a narrow phone a chip cut in
 * half looks broken. Chips flow onto as many lines as they need, so every
 * label is whole and the right edge stays a straight line.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun StarveilChipRow(
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.FlowRowScope.() -> Unit,
) {
    androidx.compose.foundation.layout.FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = StarveilSpacing.pageMargin, vertical = StarveilSpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
        content = content,
    )
}
