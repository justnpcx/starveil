package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.focusRing

/**
 * A row that opens something: title, an optional value, a chevron.
 *
 * One geometry for every "tap to go there" in the app — 56dp tall, the title in
 * the row's own type, the value right-aligned before the chevron. Settings and
 * Rules each grew a private copy with its own height and value colour; this is
 * the one they now share, so a change to the row lands on both.
 *
 * [subtitle] is a second line for a row whose value is a sentence rather than a
 * number (a status, a description). A switch row never uses one — its reason is
 * the group's footnote.
 */
@Composable
fun StarveilEntryRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    value: String? = null,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    /** 60dp on main pages, 56dp on secondary pages (Z13 §3.2 / §4.2). */
    height: Dp = StarveilSpacing.rowHeight,
    /** Optional full sentence for TalkBack (title + value + destination). */
    contentDescription: String? = null,
    /** F3: numeric values use tabular figures so the right column lines up. */
    valueTabular: Boolean = false,
) {
    val click = onClick
    val description = contentDescription
    // B2: the value's minimum width is its measured text width, so an 8-digit
    // number or a long localised label is never ellipsized at 2.0; the title
    // yields width but keeps entryRowTitleMinWidth.
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val locale = LocalConfiguration.current.locales[0]
    val valueStyle = if (valueTabular) {
        StarveilType.rowSub.copy(fontFeatureSettings = "tnum")
    } else {
        StarveilType.rowSub
    }
    val valueWidth = remember(value, density, locale, valueTabular) {
        if (value == null) {
            StarveilSpacing.none
        } else {
            with(density) {
                measurer.measure(
                    text = value,
                    style = valueStyle,
                    maxLines = 1,
                    softWrap = false,
                ).size.width.toDp()
            }
        }
    }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .focusRing(StarveilSpacing.focusRingRadiusCard, StarveilColors.accent)
            .clickable(role = Role.Button, onClick = onClick)
            .then(
                if (description != null) {
                    Modifier.clearAndSetSemantics {
                        this.contentDescription = description
                        role = Role.Button
                        onClick {
                            click()
                            true
                        }
                    }
                } else {
                    Modifier
                },
            )
            .padding(
                start = StarveilSpacing.cardInset,
                end = StarveilSpacing.cardInset,
                top = StarveilSpacing.xs,
                bottom = StarveilSpacing.xs,
            ),
    ) {
        // The outer padding is applied above this BoxWithConstraints, so the
        // inner rows carry the remaining minimum height; this keeps the 1.0
        // geometry identical to the pre-B2 Row (56dp total including 4dp
        // vertical padding, content centred in 48dp).
        val contentMinHeight = (height - StarveilSpacing.xs * 2).coerceAtLeast(StarveilSpacing.none)
        val trailingGap = if (trailing != null) StarveilSpacing.xs else StarveilSpacing.sm
        val trailingWidth = if (trailing != null) StarveilSpacing.touchTarget else StarveilSpacing.chevronRowEnd
        val valueGap = if (value != null) StarveilSpacing.md else StarveilSpacing.none
        // B2: a value wider than entryRowValueMaxWidth wins the width, the
        // title yields down to entryRowTitleMinWidth; when both cannot share
        // one line the value sinks to a second line aligned to the end, so
        // neither the number nor the title's minimum is ever clipped.
        val valueFitsInline = value == null ||
            valueWidth + valueGap + trailingGap + trailingWidth + StarveilSpacing.entryRowTitleMinWidth <= maxWidth
        if (valueFitsInline) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = contentMinHeight),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("entry-row-title"),
                ) {
                    EntryRowTitle(title, subtitle)
                }
                if (value != null) {
                    Spacer(modifier = Modifier.width(StarveilSpacing.md))
                    EntryRowValue(value, valueWidth, valueTabular)
                }
                EntryRowTrailing(trailing)
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth().heightIn(min = contentMinHeight)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("entry-row-title"),
                    ) {
                        EntryRowTitle(title, subtitle)
                    }
                    EntryRowTrailing(trailing)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    EntryRowValue(value, valueWidth, valueTabular)
                }
            }
        }
    }
}

@Composable
private fun EntryRowTitle(title: String, subtitle: String?) {
    Text(
        text = title,
        style = StarveilType.rowTitle,
        color = StarveilColors.ink,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    if (subtitle != null) {
        Spacer(modifier = Modifier.height(StarveilSpacing.dataMainSubGap))
        Text(
            text = subtitle,
            style = StarveilType.rowSub,
            color = StarveilColors.ink2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EntryRowValue(value: String, valueWidth: Dp, tabular: Boolean) {
    // The value is measured at its own width before the weighted title takes
    // what is left, so a numeric count is never ellipsized; when it is wider
    // than entryRowValueMaxWidth the number wins and the title gives up the
    // space (down to its own minimum).
    Text(
        text = value,
        style = if (tabular) {
            StarveilType.rowSub.copy(fontFeatureSettings = "tnum")
        } else {
            StarveilType.rowSub
        },
        color = StarveilColors.ink2,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .widthIn(
                min = valueWidth,
                max = maxOf(StarveilSpacing.entryRowValueMaxWidth, valueWidth),
            )
            .testTag("entry-row-value"),
    )
}

@Composable
private fun EntryRowTrailing(trailing: (@Composable () -> Unit)?) {
    if (trailing != null) {
        Spacer(modifier = Modifier.width(StarveilSpacing.xs))
        trailing()
    } else {
        Spacer(modifier = Modifier.width(StarveilSpacing.sm))
        InlineChevron(
            size = StarveilSpacing.chevronRowEnd,
            direction = ChevronDirection.Right,
            tint = StarveilColors.ink2,
            modifier = Modifier.testTag("entry-row-chevron"),
        )
    }
}
