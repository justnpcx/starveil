package com.justnpcx.starveil.feature.ssh.ui.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilMoreMenu
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.MonoFamily
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.theme.TerminalColorsAccess
import com.justnpcx.starveil.core.ui.theme.TerminalDimens
import com.justnpcx.starveil.core.ui.theme.TerminalShapes
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.core.ui.components.InlineChevron
import com.justnpcx.starveil.core.ui.components.ChevronDirection

internal data class LinkTarget(val url: String, val anchor: String?)

private val HostTitleStyle = TextStyle(
    fontSize = 17.sp,
    lineHeight = 22.sp,
    fontWeight = FontWeight(750),
)

private val SublineStyle = TextStyle(
    fontSize = 12.5.sp,
    lineHeight = 17.sp,
)

private val ToolTextStyle = TextStyle(
    fontSize = 12.5.sp,
    lineHeight = 17.sp,
    fontWeight = FontWeight(650),
)

private val AaStyle = TextStyle(
    fontSize = 14.sp,
    lineHeight = 18.sp,
    fontWeight = FontWeight(750),
)

private val DisconnectStyle = TextStyle(
    fontSize = 13.5.sp,
    lineHeight = 18.sp,
    fontWeight = FontWeight(650),
)

/** Row 1: back + host identity + status/route subline + disconnect. */
@Composable
internal fun TerminalTopBar(
    hostName: String,
    statusText: String,
    connected: Boolean,
    routeText: String,
    userAtAddress: String,
    hasSession: Boolean,
    onBack: () -> Unit,
    onDisconnect: () -> Unit,
) {
    val colors = TerminalColorsAccess.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.topBarBg)
            .heightIn(min = TerminalDimens.topBarRow1)
            .testTag("ssh-terminal-topbar")
            .padding(
                horizontal = TerminalDimens.topBarPad,
                vertical = TerminalDimens.topBarPad,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(TerminalDimens.backSize)
                .clip(TerminalShapes.back)
                .background(colors.card)
                .clickable(role = Role.Button, onClick = onBack)
                .testTag("ssh-terminal-back"),
            contentAlignment = Alignment.Center,
        ) {
            InlineChevron(
                size = StarveilSpacing.chevronRowEnd,
                direction = ChevronDirection.Left,
                tint = colors.fg,
                contentDescription = stringResource(R.string.ssh_terminal_back),
            )
        }
        Spacer(modifier = Modifier.width(StarveilSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = hostName,
                style = HostTitleStyle,
                color = colors.fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("ssh-terminal-hostname"),
            )
            val statusColor = if (connected) colors.ok else colors.err
            val sub = buildAnnotatedString {
                withStyle(SpanStyle(color = statusColor)) { append(statusText) }
                withStyle(SpanStyle(color = colors.secondary)) {
                    append(" · ")
                    append(routeText)
                    append(" · ")
                    append(userAtAddress)
                }
            }
            Text(
                text = sub,
                style = SublineStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("ssh-terminal-subline"),
            )
        }
        if (hasSession) {
            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
            Box(
                modifier = Modifier
                    .heightIn(min = TerminalDimens.disconnectHeight)
                    .clip(TerminalShapes.disconnect)
                    .background(colors.card)
                    .clickable(role = Role.Button, onClick = onDisconnect)
                    .padding(horizontal = TerminalDimens.disconnectPad)
                    .testTag("ssh-top-disconnect"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.ssh_disconnect),
                    style = DisconnectStyle,
                    color = colors.err,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/** Row 2: sessions / commands on the left, Aa / settings / overflow on the right. */
@Composable
internal fun TerminalToolbar(
    sessionsText: String,
    onSessions: () -> Unit,
    onCommands: () -> Unit,
    onFontSize: () -> Unit,
    onSettings: () -> Unit,
    menuOpen: Boolean,
    onMenuOpen: () -> Unit,
    onMenuDismiss: () -> Unit,
    moreMenu: @Composable () -> Unit,
) {
    val colors = TerminalColorsAccess.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.topBarBg)
            .heightIn(min = TerminalDimens.topBarRow2)
            .testTag("ssh-terminal-toolbar")
            .padding(
                horizontal = TerminalDimens.topBarHorizontal,
                vertical = TerminalDimens.topBarPad,
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        ToolbarFlowLayout(modifier = Modifier.fillMaxWidth()) {
            ToolTextButton(
                text = sessionsText,
                onClick = onSessions,
                testTag = "ssh-sessions-open",
            )
            ToolTextButton(
                text = stringResource(R.string.ssh_toolbar_commands),
                onClick = onCommands,
                testTag = "ssh-toolbar-commands",
            )
            ToolIconButton(
                icon = null,
                text = "Aa",
                textStyle = AaStyle,
                contentDescription = stringResource(R.string.ssh_font_size),
                width = TerminalDimens.aaWidth,
                onClick = onFontSize,
                testTag = "ssh-toolbar-aa",
            )
            ToolIconButton(
                icon = StarveilIcons.Settings,
                contentDescription = stringResource(R.string.ssh_terminal_settings_title),
                onClick = onSettings,
                testTag = "ssh-toolbar-settings",
            )
            Box {
                ToolIconButton(
                    icon = StarveilIcons.More,
                    contentDescription = stringResource(R.string.ssh_more),
                    onClick = onMenuOpen,
                    testTag = "ssh-terminal-more",
                )
                StarveilMoreMenu(
                    expanded = menuOpen,
                    onDismissRequest = onMenuDismiss,
                    offsetY = StarveilSpacing.sm,
                ) {
                    moreMenu()
                }
            }
        }
    }
}

@Composable
private fun ToolTextButton(
    text: String,
    onClick: () -> Unit,
    testTag: String,
) {
    val colors = TerminalColorsAccess.current
    Box(
        modifier = Modifier
            .height(TerminalDimens.toolHeight)
            .clip(TerminalShapes.tool)
            .background(colors.card)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = TerminalDimens.toolPad)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = ToolTextStyle,
            color = colors.fg,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun ToolIconButton(
    icon: ImageVector?,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String,
    text: String? = null,
    textStyle: TextStyle? = null,
    width: Dp = TerminalDimens.iconButton,
) {
    val colors = TerminalColorsAccess.current
    Box(
        modifier = Modifier
            .width(width)
            .height(TerminalDimens.toolHeight)
            .clip(TerminalShapes.tool)
            .background(colors.card)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        if (text != null) {
            Text(
                text = text,
                style = textStyle ?: ToolTextStyle,
                color = colors.fg,
                maxLines = 1,
                softWrap = false,
            )
        }
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = colors.fg,
                modifier = Modifier.size(TerminalDimens.toolbarGlyph),
            )
        }
    }
}

/**
 * Measured wrap: the toolbar stays one row while its intrinsic widths plus the
 * 8dp minimum spacer fit; otherwise items wrap greedily onto a second row.
 * No font-size thresholds are consulted.
 */
@Composable
private fun ToolbarFlowLayout(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val gap = TerminalDimens.toolGap.roundToPx()
        val minSpacer = TerminalDimens.toolbarSpacerMin.roundToPx()
        val placeables = measurables.map { it.measure(Constraints()) }
        val n = placeables.size
        val widths = placeables.map { it.width }
        val heights = placeables.map { it.height }
        val total = widths.sum() + gap * (n - 1)
        val avail = constraints.maxWidth
        if (n == 0) {
            return@Layout layout(0, 0) {}
        }
        if (total + minSpacer <= avail) {
            val rowH = heights.maxOrNull() ?: 0
            val xs = IntArray(n)
            var x = 0
            val leftCount = 2
            for (i in 0 until minOf(leftCount, n)) {
                xs[i] = x
                x += widths[i] + gap
            }
            if (n > leftCount) {
                val rightWidth = widths.drop(leftCount).sum() + gap * (n - leftCount - 1)
                var rx = avail - rightWidth
                for (i in leftCount until n) {
                    xs[i] = rx
                    rx += widths[i] + gap
                }
            }
            layout(avail, rowH) {
                placeables.forEachIndexed { i, p ->
                    p.placeRelative(xs[i], (rowH - p.height) / 2)
                }
            }
        } else {
            val xs = IntArray(n)
            val ys = IntArray(n)
            var x = 0
            var y = 0
            var rowH = 0
            var maxW = 0
            for (i in 0 until n) {
                if (x > 0 && x + widths[i] > avail) {
                    y += rowH + gap
                    x = 0
                    rowH = 0
                }
                xs[i] = x
                ys[i] = y
                x += widths[i] + gap
                rowH = maxOf(rowH, heights[i])
                maxW = maxOf(maxW, x - gap)
            }
            val totalH = y + rowH
            layout(maxW.coerceAtMost(avail), totalH) {
                placeables.forEachIndexed { i, p ->
                    p.placeRelative(xs[i], ys[i])
                }
            }
        }
    }
}

/** First-run one-time gesture guide row. */
@Composable
internal fun TerminalGuideRow(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TerminalColorsAccess.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.pageBg)
            .padding(
                horizontal = StarveilSpacing.lg,
                vertical = TerminalDimens.guidePadV,
            )
            .testTag("ssh-terminal-guide"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.ssh_terminal_guide_text),
            style = SublineStyle,
            color = colors.secondary,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(StarveilSpacing.sm))
        Box(
            modifier = Modifier
                .size(TerminalDimens.guideClose)
                .clip(TerminalShapes.badge)
                .clickable(role = Role.Button, onClick = onDismiss)
                .testTag("ssh-terminal-guide-close"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = StarveilIcons.Close,
                contentDescription = stringResource(R.string.ssh_terminal_guide_close),
                tint = colors.secondary,
                modifier = Modifier.size(TerminalDimens.iconGlyph),
            )
        }
    }
}

/** Hyperlink confirmation: shows the real URL in full and warns on OSC 8 mismatch. */
@Composable
internal fun TerminalLinkDialog(
    target: LinkTarget,
    onDismiss: () -> Unit,
    onOpen: (String) -> Unit,
) {
    val colors = TerminalColorsAccess.current
    val anchorMismatch = !target.anchor.isNullOrBlank() && target.anchor != target.url
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        shape = StarveilShapes.sshDialog,
        modifier = Modifier.testTag("ssh-link-dialog"),
        title = {
            Text(
                text = stringResource(R.string.ssh_link_title),
                style = StarveilType.dialogTitle,
                color = colors.fg,
            )
        },
        text = {
            Column(modifier = Modifier.widthIn(max = TerminalDimens.linkDialogMax)) {
                Text(
                    text = target.url,
                    style = TextStyle(
                        fontFamily = MonoFamily,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    ),
                    color = colors.fg,
                    modifier = Modifier.testTag("ssh-link-url"),
                )
                if (anchorMismatch) {
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    Text(
                        text = stringResource(R.string.ssh_link_anchor_mismatch, target.anchor.orEmpty()),
                        style = SublineStyle,
                        color = colors.warn,
                        modifier = Modifier.testTag("ssh-link-warning"),
                    )
                }
            }
        },
        confirmButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_link_open),
                onClick = { onOpen(target.url) },
                confirm = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier.testTag("ssh-link-open"),
            )
        },
        dismissButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_cancel),
                onClick = onDismiss,
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier.testTag("ssh-link-cancel"),
            )
        },
    )
}

/** Self-drawn top bar for terminal-owned subpages (settings, help, keep-alive). */
@Composable
internal fun TerminalSubpageTopBar(
    title: String,
    onBack: () -> Unit,
    backTestTag: String,
    modifier: Modifier = Modifier,
) {
    val colors = TerminalColorsAccess.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.topBarBg)
            .heightIn(min = TerminalDimens.topBarRow1)
            .padding(
                horizontal = TerminalDimens.topBarPad,
                vertical = TerminalDimens.topBarPad,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(TerminalDimens.backSize)
                .clip(TerminalShapes.back)
                .background(colors.card)
                .clickable(role = Role.Button, onClick = onBack)
                .testTag(backTestTag),
            contentAlignment = Alignment.Center,
        ) {
            InlineChevron(
                size = StarveilSpacing.chevronRowEnd,
                direction = ChevronDirection.Left,
                tint = colors.fg,
                contentDescription = stringResource(R.string.ssh_terminal_back),
            )
        }
        Spacer(modifier = Modifier.width(StarveilSpacing.md))
        Text(
            text = title,
            style = StarveilType.subPageTitle,
            color = colors.fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}
