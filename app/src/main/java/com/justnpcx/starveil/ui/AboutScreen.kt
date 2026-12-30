package com.justnpcx.starveil.ui

import com.justnpcx.starveil.core.ui.components.StarveilDialog
import androidx.compose.ui.platform.testTag
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.BuildConfig
import com.justnpcx.starveil.R
import com.justnpcx.starveil.core.ui.R as UiR
import com.justnpcx.starveil.core.ui.components.StarveilAutoMirroredIcon
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.data.update.UpdateChecker
import com.justnpcx.starveil.core.data.update.UpdateInstaller
import com.justnpcx.starveil.feature.settings.R as SettingsR
import com.justnpcx.starveil.feature.settings.SettingsViewModel
import com.justnpcx.starveil.feature.settings.UpdateUiState
import com.justnpcx.starveil.core.ui.components.StarveilDialogCloseButton
import com.justnpcx.starveil.core.ui.components.StarveilSpinner
import com.justnpcx.starveil.core.ui.components.LocalAppSnackbar
import com.justnpcx.starveil.core.ui.util.focusRing
import kotlinx.coroutines.launch
import com.justnpcx.starveil.core.ui.components.InlineChevron
import com.justnpcx.starveil.core.ui.components.ChevronDirection

/**
 * About: the mark, the name, and the four things a version is asked about.
 *
 * A page rather than a card at the bottom of the settings, because it is where
 * the brand, the version and the licence live together, and the settings page
 * is about what the app does rather than what it is.
 */
@Composable
fun AboutScreen(
    onOpenPrivacy: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val update by viewModel.update.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = LocalAppSnackbar.current
    val scope = rememberCoroutineScope()
    var showFeatures by remember { mutableStateOf(false) }
    var showLicences by remember { mutableStateOf(false) }

    // Asked once, when the page opens: the row's job is to answer "am I on the
    // latest build", and a row that says nothing until it is tapped answers
    // nothing at a glance.
    LaunchedEffect(Unit) {
        if (update is UpdateUiState.Idle) {
            viewModel.checkForUpdates(BuildConfig.VERSION_NAME)
        }
    }

    // Read from the running kernel. The old fallback was a hardcoded 1.14.8,
    // which outlived the kernel it named; a dash is honest until the query
    // answers.
    val kernel = state.kernelVersion
        .takeIf { it.isNotBlank() }
        ?.substringBefore('-')
        ?: stringResource(R.string.about_kernel_unknown)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = StarveilSpacing.pageMargin),
    ) {
        Spacer(modifier = Modifier.height(StarveilSpacing.secondaryTitleToContent))

        // The brand: the mark at 84dp, then the name as one lock-up. The two
        // words are one brand, so they are one string and one line.
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = painterResource(UiR.drawable.ic_starveil_mark),
                contentDescription = null,
                // 22.5% of 84dp: the corner ratio the launcher's mask gives
                // the adaptive icon, so the mark reads as one icon in both
                // places. The hub's about row already sits in a rounded bed,
                // so that instance is left alone.
                modifier = Modifier
                    .size(StarveilSpacing.aboutBrandSize)
                    .clip(RoundedCornerShape(StarveilSpacing.aboutBrandCorner))
                    .testTag("about-brand"),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            Text(
                text = stringResource(R.string.about_name),
                style = StarveilType.pageTitle,
                color = StarveilColors.ink,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.xs))
            Text(
                text = stringResource(R.string.about_version_line, BuildConfig.VERSION_NAME),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
            )
        }

        Spacer(modifier = Modifier.height(StarveilSpacing.xl))

        StarveilCard {
            AboutRow(
                icon = StarveilIcons.Refresh,
                // Blue, like the hub's log rows: this row is about the build
                // being current, and blue is the app's "information" tone.
                title = stringResource(R.string.about_update_title),
                value = updateText(update),
                // Busy states are not targets: a second tap while a check or a
                // download is running would start it again.
                enabled = update !is UpdateUiState.Checking &&
                    update !is UpdateUiState.Downloading,
                busy = update is UpdateUiState.Checking || update is UpdateUiState.Downloading,
                onClick = {
                    when (val state = update) {
                        // The row used to only ever re-check, which is why a
                        // phone that had found an update could not install it:
                        // the one control that knew about the update asked the
                        // server again instead of downloading it.
                        is UpdateUiState.Available -> viewModel.downloadUpdate(state.info)
                        is UpdateUiState.Ready -> {
                            if (UpdateInstaller.canInstall(context)) {
                                context.startActivity(UpdateInstaller.intent(context, state.file))
                                viewModel.clearUpdate()
                            } else {
                                // Same guidance as the settings page: the
                                // system owns this permission, and the only
                                // honest thing to do is open the page for it.
                                context.startActivity(UpdateInstaller.permissionSettings(context))
                            }
                        }
                        else -> viewModel.checkForUpdates(BuildConfig.VERSION_NAME)
                    }
                },
            )
        }

        Spacer(modifier = Modifier.height(StarveilSpacing.md))

        // Two cards: the version and what is under it, then the links a
        // version raises. One card made a checklist of six rows where the
        // page has two questions.
        StarveilCard {
            AboutRow(
                icon = StarveilIcons.Star,
                title = stringResource(R.string.about_features_title),
                onClick = { showFeatures = true },
            )
            StarveilDivider(startInset = StarveilSpacing.cardInset)
            AboutRow(
                icon = StarveilIcons.Link,
                title = stringResource(R.string.about_privacy_title),
                onClick = onOpenPrivacy,
            )
            StarveilDivider(startInset = StarveilSpacing.cardInset)
            AboutRow(
                icon = StarveilIcons.List,
                title = stringResource(R.string.about_licences_title),
                onClick = { showLicences = true },
            )
            StarveilDivider(startInset = StarveilSpacing.cardInset)
            // One row, not two: the repository is where issues and releases
            // both live, and a second row pointing at either would be the
            // same address twice. No value: this is a jump row like the three
            // above it, and the icon plus the full title already say where the
            // tap goes.
            AboutRow(
                icon = StarveilIcons.GitHub,
                title = stringResource(R.string.about_github_title),
                onClick = {
                    openProjectRepo(context) {
                        scope.launch {
                            snackbar?.currentSnackbarData?.dismiss()
                            snackbar?.showSnackbar(context.getString(SettingsR.string.settings_link_failed))
                        }
                    }
                },
            )
        }

        Spacer(modifier = Modifier.height(StarveilSpacing.xl))

        // The footer: what the app is built on, and who made it. Two lines,
        // centred, secondary grade — a colophon, not a section.
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.about_footer_kernel, kernel),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.xs))
            Text(
                text = stringResource(R.string.about_footer_copyright),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(modifier = Modifier.height(StarveilSpacing.xxl))
    }

    if (showFeatures) {
        TextDialog(
            title = stringResource(R.string.about_features_title),
            body = stringResource(R.string.about_features_body),
            onDismiss = { showFeatures = false },
        )
    }

    if (showLicences) {
        TextDialog(
            title = stringResource(R.string.about_licences_title),
            body = stringResource(R.string.about_licences_body),
            onDismiss = { showLicences = false },
        )
    }
}

/** What the update row says on the right, in one word or one number. */
@Composable
private fun updateText(state: UpdateUiState): String = when (state) {
    is UpdateUiState.Checking -> stringResource(R.string.about_update_checking)
    is UpdateUiState.Downloading -> stringResource(R.string.about_update_downloading)
    is UpdateUiState.UpToDate -> stringResource(R.string.about_update_latest)
    is UpdateUiState.Available ->
        stringResource(R.string.about_update_available, state.info.version)
    // A failure says which half failed and what to do about it: tap to retry.
    is UpdateUiState.Failed -> stringResource(R.string.about_update_check_failed)
    is UpdateUiState.DownloadFailed -> stringResource(R.string.about_update_download_failed)
    is UpdateUiState.Ready -> stringResource(R.string.about_update_ready)
    else -> ""
}

/**
 * Opens the project page in whatever the system uses for links.
 *
 * A device with no browser at all is the one case that can fail, and it fails
 * silently unless it is caught — a row that does nothing is worse than one that
 * says why. The message is the settings page's: the same failure, the same
 * sentence.
 */
private fun openProjectRepo(context: Context, onFailed: () -> Unit) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(UpdateChecker.REPO_URL))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        onFailed()
    }
}

/**
 * One line of the card: a neutral glyph bed, title, optional value, chevron.
 *
 * The bed is the app's one icon language: a 38dp rounded square in the sunken
 * neutral with the glyph in secondary ink, shared with the hub.
 */
@Composable
internal fun AboutRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    value: String = "",
    /** How the value reads: the default for prose, `tech` for a repository path. */
    valueStyle: androidx.compose.ui.text.TextStyle = StarveilType.rowSub,
    enabled: Boolean = true,
    /** True while a check or a download is in flight: a small spinner. */
    busy: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.secondaryRowHeight)
            .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            // The 40dp icon bed plus 8dp above and below is exactly the 56dp
            // row; the heightIn still lets long text grow at large font scales.
            .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(StarveilSpacing.iconBed)
                .clip(StarveilShapes.field)
                .background(StarveilColors.sunken),
            contentAlignment = Alignment.Center,
        ) {
            StarveilAutoMirroredIcon(
                imageVector = icon,
                contentDescription = null,
                tint = StarveilColors.ink2,
                modifier = Modifier.size(StarveilSpacing.glyph20),
            )
        }
        Spacer(modifier = Modifier.width(StarveilSpacing.md))
        Text(
            text = title,
            style = StarveilType.rowTitle,
            color = StarveilColors.ink,
            modifier = Modifier.weight(1f),
        )
        if (busy) {
            StarveilSpinner(
                modifier = Modifier.size(StarveilSpacing.aboutBusySpinnerSize),
                strokeWidth = StarveilSpacing.strokeMid,
                color = StarveilColors.selInk,
            )
            Spacer(modifier = Modifier.width(StarveilSpacing.xs))
        }
        if (value.isNotEmpty()) {
            Text(
                text = value,
                style = valueStyle,
                color = StarveilColors.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.width(StarveilSpacing.xs))
        }
        InlineChevron(
            size = StarveilSpacing.chevronRowEnd,
            direction = ChevronDirection.Right,
            tint = StarveilColors.ink2,
        )
    }
}

/** A scrollable block of text in a dialog, for the two read-only entries. */
@Composable
private fun TextDialog(title: String, body: String, onDismiss: () -> Unit) {
    StarveilDialog(
        containerColor = StarveilColors.card,
        shape = StarveilShapes.dialog,
        onDismissRequest = onDismiss,
        title = { Text(text = title, style = StarveilType.dialogTitle, color = StarveilColors.ink) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = StarveilSpacing.dialogTextMaxHeight)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
            ) {
                Text(text = body, style = StarveilType.rowSub, color = StarveilColors.ink2)
            }
        },
        confirmButton = {
            StarveilDialogCloseButton(
                label = stringResource(R.string.about_close),
                onClick = onDismiss,
            )
        },
    )
}
