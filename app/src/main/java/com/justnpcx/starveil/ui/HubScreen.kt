package com.justnpcx.starveil.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.BuildConfig
import com.justnpcx.starveil.R
import com.justnpcx.starveil.core.ui.components.StarveilAutoMirroredIcon
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilGroupHeading
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale
import com.justnpcx.starveil.core.ui.util.writeClipboard
import com.justnpcx.starveil.core.ui.util.focusRing
import com.justnpcx.starveil.SSH_FEATURE_ENABLED
import com.justnpcx.starveil.feature.settings.DiagnosticExportViewModel
import com.justnpcx.starveil.feature.settings.DiagnosticPreviewDialog
import com.justnpcx.starveil.feature.ssh.ui.RemoteToolsViewModel
import com.justnpcx.starveil.feature.ssh.ui.SshSyncBadge
import com.justnpcx.starveil.core.ui.components.InlineChevron
import com.justnpcx.starveil.core.ui.components.ChevronDirection

/**
 * The hub: two groups, seven ways out.
 *
 * Everything the bar does not list lives here, and nothing else does. The rows
 * are grouped by what they are for rather than by where they were built: the
 * four that answer "what is going on" — self-check, connections, logs, the
 * bundle — sit together, and the three that are the app itself — scenes,
 * settings, about — sit below them.
 *
 * The split is not decoration. Before it the hub was one list of five, and the
 * two diagnostic screens that already had pages of their own could only be
 * reached from inside Settings. A tool belongs with the tools.
 */
@Composable
fun HubScreen(
    onOpenScenes: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenConnections: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenSsh: () -> Unit = {},
    onOpenSshSync: () -> Unit = {},
    sshEnabled: Boolean = SSH_FEATURE_ENABLED,
    exportViewModel: DiagnosticExportViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val bundle by exportViewModel.bundle.collectAsStateWithLifecycle()
    val building by exportViewModel.building.collectAsStateWithLifecycle()

    var sshSubtitle = ""
    var syncSubtitle = ""
    if (sshEnabled) {
        val remote: RemoteToolsViewModel = hiltViewModel()
        val hostCount by remote.hostCount.collectAsStateWithLifecycle()
        val sessions by remote.activeSessionCount.collectAsStateWithLifecycle()
        val badge by remote.syncBadge.collectAsStateWithLifecycle()
        sshSubtitle = when {
            hostCount <= 0 -> stringResource(R.string.hub_ssh_sub_zero)
            sessions > 0 -> stringResource(R.string.hub_ssh_sub_active, hostCount, sessions)
            else -> stringResource(R.string.hub_ssh_sub_hosts, hostCount)
        }
        syncSubtitle = when (val b = badge) {
            SshSyncBadge.Paused -> stringResource(R.string.hub_sync_sub_paused)
            SshSyncBadge.Failed -> stringResource(R.string.hub_sync_sub_failed)
            SshSyncBadge.Locked -> stringResource(R.string.hub_sync_sub_locked)
            is SshSyncBadge.Synced -> stringResource(
                R.string.hub_sync_sub_last,
                java.text.DateFormat.getDateTimeInstance(
                    java.text.DateFormat.SHORT,
                    java.text.DateFormat.SHORT,
                ).format(java.util.Date(b.time)),
                b.rev,
            )
            SshSyncBadge.Unset -> stringResource(R.string.hub_sync_sub_unset)
        }
    }

    HubScreenContent(
        building = building,
        onOpenScenes = onOpenScenes,
        onOpenLogs = onOpenLogs,
        onOpenDiagnostics = onOpenDiagnostics,
        onOpenConnections = onOpenConnections,
        onOpenSettings = onOpenSettings,
        onOpenAbout = onOpenAbout,
        onOpenExport = { exportViewModel.build(BuildConfig.VERSION_NAME) },
        sshEnabled = sshEnabled,
        sshHostSubtitle = sshSubtitle,
        sshSyncSubtitle = syncSubtitle,
        onOpenSsh = onOpenSsh,
        onOpenSshSync = onOpenSshSync,
    )

    // The preview, not a share sheet: nothing leaves until the text has been
    // read. The row only builds; this dialog is where the decision is made.
    bundle?.let { text ->
        DiagnosticPreviewDialog(
            text = text,
            onCopy = {
                writeClipboard(context, text, "Starveil diagnostics")
                exportViewModel.clear()
            },
            onDismiss = { exportViewModel.clear() },
        )
    }
}

/** D1: the hub's two groups, with every gap owned by this column. */
@Composable
internal fun HubScreenContent(
    building: Boolean,
    onOpenScenes: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenConnections: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenExport: () -> Unit,
    sshEnabled: Boolean = false,
    sshHostSubtitle: String = "",
    sshSyncSubtitle: String = "",
    onOpenSsh: () -> Unit = {},
    onOpenSshSync: () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(modifier = Modifier.height(StarveilSpacing.titleToContent))
        if (sshEnabled) {
            // ---- Remote tools (first group; flag-gated) --------------------
            StarveilGroupHeading(
                name = stringResource(R.string.hub_group_remote),
                countText = "",
                a11y = stringResource(R.string.hub_group_remote),
                modifier = Modifier.testTag("hub-remote-label").padding(horizontal = StarveilSpacing.pageMargin),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
            StarveilCard(
                modifier = Modifier
                    .testTag("hub-remote-card")
                    .padding(horizontal = StarveilSpacing.pageMargin),
            ) {
                HubRow(
                    icon = StarveilIcons.SshTerminal,
                    title = stringResource(R.string.hub_ssh_title),
                    subtitle = sshHostSubtitle,
                    onClick = onOpenSsh,
                    modifier = Modifier.testTag("hub-ssh-row"),
                )
                StarveilDivider(startInset = HUB_DIVIDER_INSET)
                HubRow(
                    icon = StarveilIcons.Refresh,
                    title = stringResource(R.string.hub_sync_title),
                    subtitle = sshSyncSubtitle,
                    onClick = onOpenSshSync,
                    modifier = Modifier.testTag("hub-sync-row"),
                )
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.groupGap))
        }
        // ---- Diagnostic tools ----------------------------------------------
        StarveilGroupHeading(
            name = stringResource(R.string.hub_group_tools),
            countText = "",
            a11y = stringResource(R.string.hub_group_tools),
            modifier = Modifier.testTag("hub-tools-label").padding(horizontal = StarveilSpacing.pageMargin),
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
        StarveilCard(modifier = Modifier.testTag("hub-tools-card").padding(horizontal = StarveilSpacing.pageMargin)) {
            HubRow(
                icon = StarveilIcons.Activity,
                title = stringResource(R.string.hub_diagnostics_title),
                subtitle = stringResource(R.string.hub_diagnostics_sub),
                onClick = onOpenDiagnostics,
            )
            StarveilDivider(startInset = HUB_DIVIDER_INSET)
            // Blue, like the log row below it: a connection list is the same
            // kind of object as a log — a stream of what happened, read after
            // the fact — and the two are read together.
            HubRow(
                icon = StarveilIcons.Terminal,
                title = stringResource(R.string.hub_connections_title),
                subtitle = stringResource(R.string.hub_connections_sub),
                onClick = onOpenConnections,
            )
            StarveilDivider(startInset = HUB_DIVIDER_INSET)
            HubRow(
                icon = StarveilIcons.List,
                title = stringResource(R.string.nav_logs),
                subtitle = stringResource(R.string.hub_logs_sub),
                onClick = onOpenLogs,
            )
            StarveilDivider(startInset = HUB_DIVIDER_INSET)
            // Green, like the self-check: the bundle is that check's output —
            // the same numbers, written down so they can be attached to a
            // report.
            HubRow(
                icon = StarveilIcons.External,
                title = stringResource(R.string.hub_export_title),
                subtitle = if (building) {
                    stringResource(R.string.hub_export_building)
                } else {
                    stringResource(R.string.hub_export_sub)
                },
                onClick = onOpenExport,
            )
        }

        Spacer(modifier = Modifier.height(StarveilSpacing.groupGap))
        // ---- App -----------------------------------------------------------
        StarveilGroupHeading(
            name = stringResource(R.string.hub_group_app),
            countText = "",
            a11y = stringResource(R.string.hub_group_app),
            modifier = Modifier.testTag("hub-app-label").padding(horizontal = StarveilSpacing.pageMargin),
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
        StarveilCard(modifier = Modifier.testTag("hub-app-card").padding(horizontal = StarveilSpacing.pageMargin)) {
            // Settings is the row people reach for most on this page, so it is
            // first: a hub that puts it last spends the eye's first look on
            // rows nobody taps.
            HubRow(
                icon = StarveilIcons.Settings,
                title = stringResource(R.string.nav_settings),
                subtitle = stringResource(R.string.hub_settings_sub),
                onClick = onOpenSettings,
            )
            StarveilDivider(startInset = HUB_DIVIDER_INSET)
            HubRow(
                icon = StarveilIcons.Scenes,
                title = stringResource(R.string.nav_scenes),
                subtitle = stringResource(R.string.hub_scenes_sub),
                onClick = onOpenScenes,
            )
            StarveilDivider(startInset = HUB_DIVIDER_INSET)
            HubAboutRow(
                title = stringResource(R.string.nav_about),
                subtitle = stringResource(R.string.hub_about_sub),
                onClick = onOpenAbout,
            )
        }
        Spacer(modifier = Modifier.size(StarveilSpacing.navContentInset))
    }
}

/** The row's text starts after 16dp padding, the 30dp bed and 12dp spacer. */
private val HUB_DIVIDER_INSET =
    StarveilSpacing.cardInset + StarveilSpacing.hubIconBed + StarveilSpacing.md

/** More-page icon bed: 30×30, radius 9; ink #636366 light / #AEAEB2 dark. */
@Composable
private fun hubBedBg(): Color = StarveilColors.iconBedBg

@Composable
private fun hubBedInk(): Color = StarveilColors.iconBedInk

/** One destination: a tinted square, its name, what is behind it, a chevron. */
@Composable
internal fun HubRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val motionScale = effectiveMotionScale()
    val animations = motionScale > 0f
    val bedScale by animateFloatAsState(
        targetValue = if (animations && pressed) Motion.scaleLongPressRow else 1f,
        animationSpec = Motion.standard(Motion.micro, motionScale),
        label = "hub-bed",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.rowHeight)
            .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = StarveilColors.selBg),
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBed(
            modifier = Modifier
                .testTag("hub-row-icon-bed")
                .graphicsLayer {
                    scaleX = bedScale
                    scaleY = bedScale
                },
        ) {
            StarveilAutoMirroredIcon(
                imageVector = icon,
                contentDescription = null,
                tint = hubBedInk(),
                modifier = Modifier.size(StarveilSpacing.glyph20),
            )
        }
        Spacer(modifier = Modifier.width(StarveilSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = StarveilType.rowTitle,
                color = StarveilColors.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            // A1: four lines, so every subtitle (including the 82-character
            // export description) is whole at 1.0/1.3/1.5 and only the 2.0
            // overflow ends in an ellipsis.
            Text(
                text = subtitle,
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(StarveilSpacing.sm))
        InlineChevron(
            size = StarveilSpacing.chevronRowEnd,
            direction = ChevronDirection.Right,
            tint = StarveilColors.ink2,
        )
    }
}

/**
 * The about row: the star glyph, and the same three parts as every other row.
 *
 * It used to end in the version number. The version is already on the page
 * this row opens, and this row's subtitle already says the page is about the
 * version, so the trailing value was a third copy of one fact — the same
 * call the GitHub row got: drop the value, keep the title.
 */
@Composable
internal fun HubAboutRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val motionScale = effectiveMotionScale()
    val animations = motionScale > 0f
    val bedScale by animateFloatAsState(
        targetValue = if (animations && pressed) Motion.scaleLongPressRow else 1f,
        animationSpec = Motion.standard(Motion.micro, motionScale),
        label = "hub-about-bed",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.secondaryRowHeight)
            .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = StarveilColors.selBg),
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBed(
            modifier = Modifier.graphicsLayer {
                scaleX = bedScale
                scaleY = bedScale
            },
        ) {
            // The star as a stroke, like every other row on this page. The
            // composite mark is a brand tile, not a list icon: at 20dp the
            // gradient square was the loudest pixel on the screen and its
            // cutout was unreadable. It stays where a brand belongs — the
            // launcher, the About page and the store/README facade.
            Icon(
                imageVector = StarveilIcons.Star,
                contentDescription = null,
                tint = hubBedInk(),
                modifier = Modifier.size(StarveilSpacing.glyph20),
            )
        }
        Spacer(modifier = Modifier.width(StarveilSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = StarveilType.rowTitle,
                color = StarveilColors.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            // Two lines, matching the HubRow above: the comment said two while
            // the code said one, so the About subtitle still cut mid-sentence.
            Text(
                text = subtitle,
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(StarveilSpacing.sm))
        InlineChevron(
            size = StarveilSpacing.chevronRowEnd,
            direction = ChevronDirection.Right,
            tint = StarveilColors.ink2,
        )
    }
}

/** The 30dp bed every row's glyph sits on. */
@Composable
private fun IconBed(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .size(StarveilSpacing.hubIconBed)
            .clip(StarveilShapes.hubIconBed)
            .background(hubBedBg()),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
