package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.testTag
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType

/**
 * z71 F3: the one empty state for the whole app.
 *
 * A centred card (20dp corner) holding a neutral line icon, a main line, a
 * secondary line and at most one call to action. Callers pass their own copy
 * and (optional) action; the geometry and typography stay in one place so an
 * empty page can never drift into a second design.
 */
@Composable
fun StarveilEmptyState(
    title: String,
    body: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Box(modifier = modifier.fillMaxWidth()) {
        StarveilCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("starveil-empty-state"),
            block = true,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = StarveilColors.ink2,
                    modifier = Modifier.size(StarveilSpacing.stateIconSize),
                )
                Text(
                    text = title,
                    style = StarveilType.rowTitleStrong,
                    color = StarveilColors.ink,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = body,
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                    textAlign = TextAlign.Center,
                )
                action?.invoke()
            }
        }
    }
}
