package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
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
) {
    val click = onClick
    val description = contentDescription
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = height)
            .focusRing(16.dp, StarveilColors.accent)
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
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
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
        if (value != null) {
            Spacer(modifier = Modifier.width(StarveilSpacing.md))
            // The value is measured at its own width (up to the same cap as
            // before) before the weighted title takes what is left, so a
            // numeric count is never ellipsized; the title gets the second
            // line instead.
            Text(
                text = value,
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = StarveilSpacing.entryRowValueMaxWidth),
            )
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(StarveilSpacing.xs))
            trailing()
        } else {
            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
            Icon(
                imageVector = StarveilIcons.Chevron,
                contentDescription = null,
                tint = StarveilColors.ink2,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
