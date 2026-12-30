package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.focusRing

/**
 * A button: a capsule with an ink label.
 *
 * [secondary] is the quiet key: a solid segBg fill with ink, for the cancel
 * beside a primary one. [confirm] is a form's save: a solid accentStrong fill
 * with white text (deep theme hue, never brightened). [destructive] is a
 * dangerous confirm: the err fill with white text in the light table and card
 * ink in the dark tables. Disabled keys keep their segBg container and drop the
 * label to the disabled token (never ink3, never bare ink).
 *
 * The label is centred in both directions. Surface lays its content out from the
 * top-left, so a button stretched by a weight had its text pinned to the corner:
 * invisible at capsule width, obvious once the button was half a card wide.
 */
@Composable
fun StarveilButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    secondary: Boolean = false,
    enabled: Boolean = true,
    /** A form's confirm action: accentStrong fill, white label. */
    confirm: Boolean = false,
    /** A dangerous confirm: err fill, white (light) / card (dark) label. */
    destructive: Boolean = false,
    /** A half-card button: 14dp corners rather than a capsule. */
    wide: Boolean = false,
    /** Explicit shape override (e.g. the editor's 14dp quick-fill/save controls). */
    shape: Shape? = null,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = StarveilSpacing.buttonHeight)
            .focusRing(if (wide) StarveilSpacing.focusRingRadiusTile else StarveilSpacing.buttonHeight / 2, StarveilColors.accent),
        shape = shape ?: if (wide) StarveilShapes.menu else CircleShape,
        color = when {
            !enabled -> StarveilColors.segBg
            destructive -> StarveilColors.err
            confirm -> StarveilColors.accentStrong
            secondary -> StarveilColors.segBg
            else -> StarveilColors.card
        },
        contentColor = when {
            !enabled -> StarveilColors.disabled
            destructive -> if (StarveilColors.isDark) StarveilColors.card else StarveilColors.onAccent
            confirm -> StarveilColors.onAccent
            else -> StarveilColors.ink
        },
        border = BorderStroke(
            StarveilSpacing.hairline,
            when {
                !enabled -> StarveilColors.line
                confirm || destructive || secondary -> Color.Transparent
                else -> StarveilColors.line
            },
        ),
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = StarveilSpacing.buttonHeight)
                .padding(horizontal = StarveilSpacing.lg, vertical = StarveilSpacing.md),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = if (confirm || destructive) StarveilType.button else StarveilType.rowSub,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * The same capsule, for a caller that needs to put something other than a
 * label inside it — a spinner while a connection is being made, or a title
 * with a subtitle under it.
 *
 * Exists so a screen never reaches for Material's filled button to get a
 * container: the accent does not fill buttons in this design.
 */
@Composable
fun StarveilButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = StarveilSpacing.buttonHeight)
            .focusRing(StarveilSpacing.buttonHeight / 2, StarveilColors.accent),
        shape = CircleShape,
        color = if (enabled) StarveilColors.card else StarveilColors.segBg,
        contentColor = if (enabled) StarveilColors.ink else StarveilColors.disabled,
        border = BorderStroke(
            StarveilSpacing.hairline,
            if (enabled) StarveilColors.line else StarveilColors.line,
        ),
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = StarveilSpacing.buttonHeight)
                .padding(
                    horizontal = StarveilSpacing.lg,
                    vertical = StarveilSpacing.md,
                ),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}
