package com.justnpcx.starveil.feature.ssh.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.theme.ProvideTerminalTheme
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.theme.TerminalColorsAccess
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.pairing.HostPrecondition
import com.justnpcx.starveil.feature.ssh.pairing.JoinerPrecondition
import com.justnpcx.starveil.feature.ssh.pairing.PairingError
import com.justnpcx.starveil.feature.ssh.pairing.PairingLimits
import com.justnpcx.starveil.feature.ssh.ui.terminal.TerminalSubpageTopBar
import java.util.concurrent.Executors
import kotlinx.coroutines.delay

private fun pairingErrorRes(error: PairingError): Int = when (error) {
    PairingError.NOT_CONFIGURED -> R.string.ssh_pair_err_not_configured
    PairingError.SYNC_NOT_CONFIGURED -> R.string.ssh_pair_err_sync_not_configured
    PairingError.LOCKED -> R.string.ssh_pair_err_locked
    PairingError.ALREADY_CONFIGURED -> R.string.ssh_pair_err_already_configured
    PairingError.BLOCKED -> R.string.ssh_pair_err_blocked
    PairingError.WEBDAV -> R.string.ssh_pair_err_webdav
    PairingError.DECRYPT_FAILED -> R.string.ssh_pair_err_decrypt
    PairingError.EXPIRED -> R.string.ssh_pair_err_expired
    PairingError.OFFER_INVALID -> R.string.ssh_pair_err_offer_invalid
    PairingError.OFFER_MISMATCH -> R.string.ssh_pair_err_offer_mismatch
    PairingError.RESPONSE_INVALID -> R.string.ssh_pair_err_response_invalid
    PairingError.ALREADY_RESPONDED -> R.string.ssh_pair_err_already_responded
    PairingError.NOT_READY -> R.string.ssh_pair_err_not_ready
    PairingError.REJECTED -> R.string.ssh_pair_err_rejected
    PairingError.CLOSED -> R.string.ssh_pair_err_closed
    PairingError.TOO_MANY_ATTEMPTS -> R.string.ssh_pair_err_too_many
    PairingError.SEALED_INVALID -> R.string.ssh_pair_err_sealed_invalid
    PairingError.SYNC_FAILED -> R.string.ssh_pair_err_sync_failed
}

@Composable
private fun pairingErrorText(error: PairingUiError?): String? {
    return when (error) {
        null -> null
        is PairingUiError.Pairing -> stringResource(pairingErrorRes(error.error))
        is PairingUiError.WebdavTest -> stringResource(webdavFailureRes(error.code.wire))
    }
}

@Composable
private fun formatRemaining(expiresAt: Long, now: Long): String {
    val remaining = ((expiresAt - now) / 1000L).coerceAtLeast(0L)
    val minutes = remaining / 60
    val seconds = remaining % 60
    return "%d:%02d".format(minutes, seconds)
}

@Composable
fun PairingScreen(
    onBack: () -> Unit = {},
    onOpenSync: () -> Unit = {},
    viewModel: PairingViewModel = hiltViewModel(),
    themeViewModel: TerminalThemeViewModel = hiltViewModel(),
) {
    val scheme by themeViewModel.scheme.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.refreshPreconditions() }

    // Foreground polling: host every 3s, joiner every 2s; stops when the screen
    // leaves composition, at expiry, or when a session closes.
    val pollingActive = (state.hostStage == HostStage.WAITING || state.hostStage == HostStage.APPROVAL) ||
        state.joinStage == JoinStage.WAITING
    LaunchedEffect(pollingActive, state.hostStage, state.joinStage) {
        if (!pollingActive) return@LaunchedEffect
        while (true) {
            if (state.hostStage == HostStage.WAITING) {
                viewModel.pollHost()
                delay(PairingLimits.HOST_POLL_MS)
            } else if (state.joinStage == JoinStage.WAITING) {
                viewModel.pollJoin()
                delay(PairingLimits.JOIN_POLL_MS)
            } else {
                break
            }
        }
    }

    ProvideTerminalTheme(scheme) {
        if (state.joinStage == JoinStage.SCAN) {
            PairingScanScreen(
                onCancel = viewModel::cancelScanner,
                onScanned = viewModel::onQrScanned,
                onUseManual = viewModel::openManualForm,
            )
        } else {
            PairingScreenContent(
                state = state,
                onBack = {
                    viewModel.leave()
                    onBack()
                },
                onOpenSync = onOpenSync,
                onStartQr = viewModel::startQrSession,
                onStartManual = viewModel::startManualSession,
                onRefreshHost = viewModel::refreshHostSession,
                onApproveHost = viewModel::approveHost,
                onRejectHost = viewModel::rejectHost,
                onCancelHost = viewModel::cancelHost,
                onOpenScanner = viewModel::openScanner,
                onOpenManualForm = viewModel::openManualForm,
                onUpdateUrl = viewModel::updateJoinUrl,
                onUpdateUsername = viewModel::updateJoinUsername,
                onUpdatePassword = viewModel::updateJoinPassword,
                onUpdateManualCode = viewModel::updateManualCode,
                onTestConnection = viewModel::testConnection,
                onContinueJoin = viewModel::continueJoin,
                onCancelJoin = viewModel::cancelJoin,
                onFinishJoin = viewModel::finishJoin,
                onBackToChoose = viewModel::backToChoose,
            )
        }
    }
}

@Composable
internal fun PairingScreenContent(
    state: PairingUiState,
    onBack: () -> Unit = {},
    onOpenSync: () -> Unit = {},
    onStartQr: () -> Unit = {},
    onStartManual: () -> Unit = {},
    onRefreshHost: () -> Unit = {},
    onApproveHost: () -> Unit = {},
    onRejectHost: () -> Unit = {},
    onCancelHost: () -> Unit = {},
    onOpenScanner: () -> Unit = {},
    onOpenManualForm: () -> Unit = {},
    onUpdateUrl: (String) -> Unit = {},
    onUpdateUsername: (String) -> Unit = {},
    onUpdatePassword: (String) -> Unit = {},
    onUpdateManualCode: (String) -> Unit = {},
    onTestConnection: () -> Unit = {},
    onContinueJoin: () -> Unit = {},
    onCancelJoin: () -> Unit = {},
    onFinishJoin: () -> Unit = {},
    onBackToChoose: () -> Unit = {},
    now: Long = System.currentTimeMillis(),
) {
    val colors = TerminalColorsAccess.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.pageBg)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Column(modifier = Modifier.fillMaxSize().testTag("ssh-pairing-screen")) {
            TerminalSubpageTopBar(
                title = stringResource(R.string.ssh_pair_title),
                onBack = onBack,
                backTestTag = "ssh-pairing-back",
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = StarveilSpacing.pageMargin),
            ) {
                Spacer(modifier = Modifier.height(StarveilSpacing.secondaryTitleToContent))
                when (state.joinStage) {
                    JoinStage.QR_CREDENTIALS, JoinStage.MANUAL -> JoinCredentialsSection(
                        state = state,
                        onUpdateUrl = onUpdateUrl,
                        onUpdateUsername = onUpdateUsername,
                        onUpdatePassword = onUpdatePassword,
                        onUpdateManualCode = onUpdateManualCode,
                        onTestConnection = onTestConnection,
                        onContinueJoin = onContinueJoin,
                        onBack = onBackToChoose,
                    )
                    JoinStage.WAITING -> JoinWaitingSection(
                        state = state,
                        onCancelJoin = onCancelJoin,
                        now = now,
                    )
                    JoinStage.DONE -> JoinDoneSection(state = state, onDone = onFinishJoin)
                    else -> PairingLandingSection(
                        state = state,
                        onOpenSync = onOpenSync,
                        onStartQr = onStartQr,
                        onStartManual = onStartManual,
                        onRefreshHost = onRefreshHost,
                        onApproveHost = onApproveHost,
                        onRejectHost = onRejectHost,
                        onCancelHost = onCancelHost,
                        onOpenScanner = onOpenScanner,
                        onOpenManualForm = onOpenManualForm,
                        now = now,
                    )
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.xxl))
            }
        }
    }
}

@Composable
private fun PairingLandingSection(
    state: PairingUiState,
    onOpenSync: () -> Unit,
    onStartQr: () -> Unit,
    onStartManual: () -> Unit,
    onRefreshHost: () -> Unit,
    onApproveHost: () -> Unit,
    onRejectHost: () -> Unit,
    onCancelHost: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenManualForm: () -> Unit,
    now: Long,
) {
    val hostErrorText = pairingErrorText(state.hostError)
    val joinErrorText = pairingErrorText(state.joinError)

    // ---- Host (old device) ------------------------------------------------
    StarveilCard(
        shape = StarveilShapes.sshCard,
        modifier = Modifier.fillMaxWidth().testTag("ssh-pairing-host-card"),
    ) {
        Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
            Text(
                text = stringResource(R.string.ssh_pair_host_title),
                style = StarveilType.rowTitle,
                color = StarveilColors.ink,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.xs))
            Text(
                text = stringResource(R.string.ssh_pair_host_sub),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
            )
            when (state.hostPrecondition) {
                HostPrecondition.NO_WEBDAV -> {
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    Text(
                        text = stringResource(R.string.ssh_pair_host_block_webdav),
                        style = StarveilType.rowSub,
                        color = StarveilColors.errInk,
                        modifier = Modifier.testTag("ssh-pairing-host-blocked"),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    StarveilButton(
                        text = stringResource(R.string.ssh_pair_open_sync),
                        onClick = onOpenSync,
                        secondary = true,
                        wide = true,
                        shape = StarveilShapes.sshButton,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = StarveilSpacing.buttonHeight)
                            .testTag("ssh-pairing-open-sync"),
                    )
                }
                HostPrecondition.NO_SYNC -> {
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    Text(
                        text = stringResource(R.string.ssh_pair_host_block_sync),
                        style = StarveilType.rowSub,
                        color = StarveilColors.errInk,
                        modifier = Modifier.testTag("ssh-pairing-host-blocked"),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    StarveilButton(
                        text = stringResource(R.string.ssh_pair_open_sync),
                        onClick = onOpenSync,
                        secondary = true,
                        wide = true,
                        shape = StarveilShapes.sshButton,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = StarveilSpacing.buttonHeight),
                    )
                }
                HostPrecondition.LOCKED -> {
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    Text(
                        text = stringResource(R.string.ssh_pair_host_block_locked),
                        style = StarveilType.rowSub,
                        color = StarveilColors.errInk,
                        modifier = Modifier.testTag("ssh-pairing-host-blocked"),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    StarveilButton(
                        text = stringResource(R.string.ssh_pair_open_sync),
                        onClick = onOpenSync,
                        secondary = true,
                        wide = true,
                        shape = StarveilShapes.sshButton,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = StarveilSpacing.buttonHeight),
                    )
                }
                HostPrecondition.READY -> HostReadyContent(
                    state = state,
                    hostErrorText = hostErrorText,
                    onStartQr = onStartQr,
                    onStartManual = onStartManual,
                    onRefreshHost = onRefreshHost,
                    onApproveHost = onApproveHost,
                    onRejectHost = onRejectHost,
                    onCancelHost = onCancelHost,
                    now = now,
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(StarveilSpacing.groupGap))

    // ---- Joiner (new device) ---------------------------------------------
    StarveilCard(
        shape = StarveilShapes.sshCard,
        modifier = Modifier.fillMaxWidth().testTag("ssh-pairing-join-card"),
    ) {
        Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
            Text(
                text = stringResource(R.string.ssh_pair_join_title),
                style = StarveilType.rowTitle,
                color = StarveilColors.ink,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.xs))
            Text(
                text = stringResource(R.string.ssh_pair_join_sub),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
            )
            if (state.joinerPrecondition == JoinerPrecondition.ALREADY_CONFIGURED) {
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                Text(
                    text = stringResource(R.string.ssh_pair_join_block_configured),
                    style = StarveilType.rowSub,
                    color = StarveilColors.errInk,
                    modifier = Modifier.testTag("ssh-pairing-join-blocked"),
                )
            } else {
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                StarveilButton(
                    text = stringResource(R.string.ssh_pair_scan_qr),
                    onClick = onOpenScanner,
                    confirm = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = StarveilSpacing.buttonHeight)
                        .testTag("ssh-pairing-scan-qr"),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                StarveilButton(
                    text = stringResource(R.string.ssh_pair_enter_manual),
                    onClick = onOpenManualForm,
                    secondary = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = StarveilSpacing.buttonHeight)
                        .testTag("ssh-pairing-enter-manual"),
                )
            }
            joinErrorText?.let { message ->
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                Text(
                    text = message,
                    style = StarveilType.rowSub,
                    color = StarveilColors.errInk,
                    modifier = Modifier.testTag("ssh-pairing-join-error"),
                )
            }
        }
    }
}

@Composable
private fun HostReadyContent(
    state: PairingUiState,
    hostErrorText: String?,
    onStartQr: () -> Unit,
    onStartManual: () -> Unit,
    onRefreshHost: () -> Unit,
    onApproveHost: () -> Unit,
    onRejectHost: () -> Unit,
    onCancelHost: () -> Unit,
    now: Long,
) {
    when (state.hostStage) {
        HostStage.IDLE -> {
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            StarveilButton(
                text = stringResource(R.string.ssh_pair_show_qr),
                onClick = onStartQr,
                confirm = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                enabled = !state.hostBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-pairing-show-qr"),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            StarveilButton(
                text = stringResource(R.string.ssh_pair_show_manual),
                onClick = onStartManual,
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                enabled = !state.hostBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-pairing-show-manual"),
            )
        }
        HostStage.WAITING -> {
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            if (state.hostMode == com.justnpcx.starveil.feature.ssh.pairing.PairingMode.QR &&
                state.hostQrPayload != null
            ) {
                Text(
                    text = stringResource(R.string.ssh_pair_qr_hint),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                val configuration = LocalConfiguration.current
                val qrSide = minOf(
                    configuration.screenWidthDp * 0.55f,
                    configuration.screenHeightDp * 0.42f,
                )
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    QrCodeImage(
                        text = state.hostQrPayload,
                        modifier = Modifier
                            .size(qrSide.dp)
                            .clip(StarveilShapes.field)
                            .testTag("ssh-pairing-qr"),
                    )
                }
            }
            if (state.hostMode == com.justnpcx.starveil.feature.ssh.pairing.PairingMode.MANUAL &&
                state.hostManualCode != null
            ) {
                Text(
                    text = stringResource(R.string.ssh_pair_manual_hint),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                Text(
                    text = state.hostManualCode,
                    style = StarveilType.mono.copy(
                        fontSize = StarveilType.numInline.fontSize,
                        fontWeight = FontWeight(600),
                    ),
                    color = StarveilColors.ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ssh-pairing-manual-code"),
                )
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            Text(
                text = stringResource(
                    R.string.ssh_pair_expires_in,
                    formatRemaining(state.hostExpiresAt, now),
                ),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
                modifier = Modifier.testTag("ssh-pairing-host-countdown"),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.xs))
            Text(
                text = stringResource(R.string.ssh_pair_waiting_new_device),
                style = StarveilType.rowSub,
                color = StarveilColors.ink,
                modifier = Modifier.testTag("ssh-pairing-host-waiting"),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.xs))
            Text(
                text = stringResource(R.string.ssh_pair_waiting_poll),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
            )
            hostErrorText?.let { message ->
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                Text(
                    text = message,
                    style = StarveilType.rowSub,
                    color = StarveilColors.errInk,
                    modifier = Modifier.testTag("ssh-pairing-host-error"),
                )
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            StarveilButton(
                text = stringResource(R.string.ssh_pair_refresh),
                onClick = onRefreshHost,
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                enabled = !state.hostBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-pairing-host-refresh"),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            StarveilButton(
                text = stringResource(R.string.ssh_pair_cancel),
                onClick = onCancelHost,
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-pairing-host-cancel"),
            )
        }
        HostStage.APPROVAL -> {
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            Text(
                text = stringResource(R.string.ssh_pair_approve_title),
                style = StarveilType.rowTitle,
                color = StarveilColors.ink,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            Text(
                text = stringResource(
                    R.string.ssh_pair_approve_device,
                    state.hostApprovalName.orEmpty(),
                ),
                style = StarveilType.rowSub,
                color = StarveilColors.ink,
                modifier = Modifier.testTag("ssh-pairing-approval-device"),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            Text(
                text = stringResource(
                    R.string.ssh_pair_approve_sas,
                    state.hostSas.orEmpty(),
                ),
                style = StarveilType.mono.copy(
                    fontSize = StarveilType.subPageTitle.fontSize,
                    fontWeight = FontWeight(600),
                ),
                color = StarveilColors.ink,
                modifier = Modifier.testTag("ssh-pairing-approval-sas"),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            Text(
                text = stringResource(R.string.ssh_pair_approve_hint),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
            )
            hostErrorText?.let { message ->
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                Text(
                    text = message,
                    style = StarveilType.rowSub,
                    color = StarveilColors.errInk,
                    modifier = Modifier.testTag("ssh-pairing-host-error"),
                )
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            StarveilButton(
                text = stringResource(R.string.ssh_pair_approve),
                onClick = onApproveHost,
                confirm = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                enabled = !state.hostBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-pairing-approve"),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            StarveilButton(
                text = stringResource(R.string.ssh_pair_reject),
                onClick = onRejectHost,
                destructive = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-pairing-reject"),
            )
        }
        HostStage.DONE -> {
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            Text(
                text = stringResource(R.string.ssh_pair_host_done),
                style = StarveilType.rowTitle,
                color = StarveilColors.ink,
                modifier = Modifier.testTag("ssh-pairing-host-done"),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.xs))
            Text(
                text = stringResource(
                    R.string.ssh_pair_host_done_body,
                    state.hostApprovalName.orEmpty(),
                ),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            StarveilButton(
                text = stringResource(R.string.ssh_pair_done),
                onClick = onCancelHost,
                confirm = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-pairing-host-done-button"),
            )
        }
        HostStage.EXPIRED -> {
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            Text(
                text = stringResource(R.string.ssh_pair_host_expired),
                style = StarveilType.rowTitle,
                color = StarveilColors.ink,
                modifier = Modifier.testTag("ssh-pairing-host-expired"),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.xs))
            Text(
                text = stringResource(R.string.ssh_pair_host_expired_body),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            StarveilButton(
                text = stringResource(R.string.ssh_pair_refresh),
                onClick = onRefreshHost,
                confirm = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-pairing-host-refresh"),
            )
        }
        HostStage.REJECTED -> {
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            Text(
                text = stringResource(R.string.ssh_pair_host_rejected),
                style = StarveilType.rowTitle,
                color = StarveilColors.ink,
                modifier = Modifier.testTag("ssh-pairing-host-rejected"),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            StarveilButton(
                text = stringResource(R.string.ssh_pair_show_qr),
                onClick = onStartQr,
                confirm = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StarveilSpacing.buttonHeight),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            StarveilButton(
                text = stringResource(R.string.ssh_pair_show_manual),
                onClick = onStartManual,
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StarveilSpacing.buttonHeight),
            )
        }
    }
}

@Composable
private fun JoinCredentialsSection(
    state: PairingUiState,
    onUpdateUrl: (String) -> Unit,
    onUpdateUsername: (String) -> Unit,
    onUpdatePassword: (String) -> Unit,
    onUpdateManualCode: (String) -> Unit,
    onTestConnection: () -> Unit,
    onContinueJoin: () -> Unit,
    onBack: () -> Unit,
) {
    val errorText = pairingErrorText(state.joinError)
    StarveilCard(
        shape = StarveilShapes.sshCard,
        modifier = Modifier.fillMaxWidth().testTag("ssh-pairing-credentials-card"),
    ) {
        Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
            Text(
                text = stringResource(R.string.ssh_pair_creds_title),
                style = StarveilType.rowTitle,
                color = StarveilColors.ink,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.xs))
            Text(
                text = stringResource(
                    if (state.joinMode == com.justnpcx.starveil.feature.ssh.pairing.PairingMode.QR) {
                        R.string.ssh_pair_creds_hint
                    } else {
                        R.string.ssh_pair_creds_hint_manual
                    },
                ),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            SshField(
                value = state.joinUrl,
                onValueChange = onUpdateUrl,
                label = stringResource(R.string.ssh_pair_field_url),
                enabled = !state.joinBusy,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                testTag = "ssh-pairing-join-url",
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            SshField(
                value = state.joinUsername,
                onValueChange = onUpdateUsername,
                label = stringResource(R.string.ssh_pair_field_username),
                enabled = !state.joinBusy,
                testTag = "ssh-pairing-join-username",
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            SshField(
                value = state.joinPassword,
                onValueChange = onUpdatePassword,
                label = stringResource(R.string.ssh_pair_field_password),
                enabled = !state.joinBusy,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                testTag = "ssh-pairing-join-password",
            )
            if (state.joinMode == com.justnpcx.starveil.feature.ssh.pairing.PairingMode.MANUAL) {
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                SshField(
                    value = state.joinManualCode,
                    onValueChange = onUpdateManualCode,
                    label = stringResource(R.string.ssh_pair_field_manual_code),
                    enabled = !state.joinBusy,
                    testTag = "ssh-pairing-join-manual-code",
                )
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            StarveilButton(
                text = stringResource(R.string.ssh_pair_test),
                onClick = onTestConnection,
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                enabled = !state.joinBusy && !state.joinTesting,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-pairing-join-test"),
            )
            if (state.joinTested) {
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                Text(
                    text = stringResource(R.string.ssh_pair_test_ok),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink,
                    modifier = Modifier.testTag("ssh-pairing-join-test-ok"),
                )
            }
            errorText?.let { message ->
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                Text(
                    text = message,
                    style = StarveilType.rowSub,
                    color = StarveilColors.errInk,
                    modifier = Modifier.testTag("ssh-pairing-join-error"),
                )
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            StarveilButton(
                text = stringResource(R.string.ssh_pair_continue),
                onClick = onContinueJoin,
                confirm = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                enabled = !state.joinBusy && state.joinTested,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-pairing-join-continue"),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            StarveilButton(
                text = stringResource(R.string.ssh_pair_back),
                onClick = onBack,
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StarveilSpacing.buttonHeight),
            )
        }
    }
}

@Composable
private fun JoinWaitingSection(
    state: PairingUiState,
    onCancelJoin: () -> Unit,
    now: Long,
) {
    StarveilCard(
        shape = StarveilShapes.sshCard,
        modifier = Modifier.fillMaxWidth().testTag("ssh-pairing-join-waiting-card"),
    ) {
        Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
            Text(
                text = stringResource(R.string.ssh_pair_join_waiting),
                style = StarveilType.rowTitle,
                color = StarveilColors.ink,
                modifier = Modifier.testTag("ssh-pairing-join-waiting"),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            Text(
                text = stringResource(
                    R.string.ssh_pair_join_host,
                    state.joinHostName.orEmpty(),
                ),
                style = StarveilType.rowSub,
                color = StarveilColors.ink,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            Text(
                text = stringResource(
                    R.string.ssh_pair_join_sas,
                    state.joinSas.orEmpty(),
                ),
                style = StarveilType.mono.copy(
                    fontSize = StarveilType.subPageTitle.fontSize,
                    fontWeight = FontWeight(600),
                ),
                color = StarveilColors.ink,
                modifier = Modifier.testTag("ssh-pairing-join-sas"),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.xs))
            Text(
                text = stringResource(R.string.ssh_pair_join_sas_hint),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            Text(
                text = stringResource(
                    R.string.ssh_pair_expires_in,
                    formatRemaining(state.joinExpiresAt, now),
                ),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            StarveilButton(
                text = stringResource(R.string.ssh_pair_cancel_join),
                onClick = onCancelJoin,
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-pairing-join-cancel"),
            )
        }
    }
}

@Composable
private fun JoinDoneSection(
    state: PairingUiState,
    onDone: () -> Unit,
) {
    StarveilCard(
        shape = StarveilShapes.sshCard,
        modifier = Modifier.fillMaxWidth().testTag("ssh-pairing-join-done-card"),
    ) {
        Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
            Text(
                text = stringResource(R.string.ssh_pair_join_done),
                style = StarveilType.rowTitle,
                color = StarveilColors.ink,
                modifier = Modifier.testTag("ssh-pairing-join-done"),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.xs))
            Text(
                text = stringResource(R.string.ssh_pair_join_done_body),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
            )
            state.joinSyncedRev?.let { rev ->
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                Text(
                    text = stringResource(R.string.ssh_pair_join_done_rev, rev),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            StarveilButton(
                text = stringResource(R.string.ssh_pair_done),
                onClick = onDone,
                confirm = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-pairing-join-done-button"),
            )
        }
    }
}

@Composable
private fun QrCodeImage(text: String, modifier: Modifier = Modifier) {
    val bitmap = remember(text) { renderQrBitmap(text) }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = stringResource(R.string.ssh_pair_qr_hint),
            contentScale = ContentScale.Fit,
            modifier = modifier,
        )
    }
}

private fun renderQrBitmap(text: String): Bitmap? = runCatching {
    val size = 512
    val hints = mapOf(EncodeHintType.MARGIN to 1)
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints)
    val pixels = IntArray(size * size)
    val black = android.graphics.Color.BLACK
    val white = android.graphics.Color.WHITE
    for (y in 0 until size) {
        for (x in 0 until size) {
            pixels[y * size + x] = if (matrix.get(x, y)) black else white
        }
    }
    Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
}.getOrNull()

private val SCAN_READER = MultiFormatReader().apply {
    setHints(
        mapOf(
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
            DecodeHintType.TRY_HARDER to true,
        ),
    )
}

private fun decodePairingFrame(image: ImageProxy): String? {
    val plane = image.planes[0]
    val buffer = plane.buffer
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)
    val source = PlanarYUVLuminanceSource(
        bytes,
        image.width,
        image.height,
        0,
        0,
        image.width,
        image.height,
        false,
    )
    return runCatching {
        SCAN_READER.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
    }.getOrNull()?.takeIf { it.isNotBlank() }
}

@Composable
internal fun PairingScanScreen(
    onCancel: () -> Unit,
    onScanned: (String) -> Unit,
    onUseManual: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var denied by remember { mutableStateOf(false) }
    var cameraUnavailable by remember { mutableStateOf(false) }
    var scanned by remember { mutableStateOf(false) }
    val askPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { result ->
        granted = result
        denied = !result
    }

    LaunchedEffect(Unit) {
        if (!granted) askPermission.launch(Manifest.permission.CAMERA)
    }

    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }

    DisposableEffect(granted, lifecycleOwner) {
        if (!granted) return@DisposableEffect onDispose { }
        val providerFuture = ProcessCameraProvider.getInstance(context)
        val executor = Executors.newSingleThreadExecutor()
        var provider: ProcessCameraProvider? = null
        providerFuture.addListener({
            try {
                provider = providerFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(executor) { image ->
                    try {
                        if (!scanned) {
                            val found = decodePairingFrame(image)
                            if (found != null) {
                                scanned = true
                                mainHandler.post { onScanned(found) }
                            }
                        }
                    } finally {
                        image.close()
                    }
                }
                provider?.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis,
                ) ?: run { cameraUnavailable = true }
            } catch (e: Exception) {
                cameraUnavailable = true
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            runCatching { provider?.unbindAll() }
            executor.shutdown()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(StarveilColors.card)
            .testTag("ssh-pairing-scanner"),
    ) {
        if (granted && !cameraUnavailable) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize(),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(StarveilSpacing.pageMargin),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.ssh_pair_scan_title),
                style = StarveilType.rowTitle,
                color = StarveilColors.ink,
                modifier = Modifier.testTag("ssh-pairing-scan-title"),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(StarveilShapes.sshCard)
                    .background(StarveilColors.card)
                    .padding(StarveilSpacing.cardInset),
                verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
            ) {
                if (denied) {
                    Text(
                        text = stringResource(R.string.ssh_pair_scan_permission),
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink,
                        modifier = Modifier.testTag("ssh-pairing-scan-denied"),
                    )
                }
                if (cameraUnavailable) {
                    Text(
                        text = stringResource(R.string.ssh_pair_scan_no_camera),
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink,
                        modifier = Modifier.testTag("ssh-pairing-scan-no-camera"),
                    )
                }
                if (denied || cameraUnavailable) {
                    StarveilButton(
                        text = stringResource(R.string.ssh_pair_scan_use_manual),
                        onClick = onUseManual,
                        confirm = true,
                        wide = true,
                        shape = StarveilShapes.sshButton,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = StarveilSpacing.buttonHeight)
                            .testTag("ssh-pairing-scan-use-manual"),
                    )
                }
                StarveilButton(
                    text = stringResource(R.string.ssh_pair_scan_cancel),
                    onClick = onCancel,
                    secondary = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = StarveilSpacing.buttonHeight)
                        .testTag("ssh-pairing-scan-cancel"),
                )
            }
        }
    }
}
