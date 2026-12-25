package com.justnpcx.starveil.ui

import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.justnpcx.starveil.R
import com.justnpcx.starveil.core.ui.components.StarveilBackground
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilDialogActions
import com.justnpcx.starveil.core.ui.components.StarveilStar
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import androidx.compose.ui.window.Dialog

/**
 * First launch: one screen, one thing, at most two lines of copy.
 *
 * The primary action asks for VPN consent before entering the app: it is the
 * one permission the product cannot work without. Notification permission is
 * asked when the tunnel first needs its foreground notice, and battery
 * optimisation in Keep alive — both stay deferred.
 */
@Composable
fun WelcomeScreen(onStart: () -> Unit) {
    val context = LocalContext.current
    var showVpnExplain by remember { mutableStateOf(false) }
    val consentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { onStart() }
    fun requestVpn() {
        val intent = VpnService.prepare(context)
        if (intent == null) onStart() else consentLauncher.launch(intent)
    }
    StarveilBackground(showWash = true) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(
                    start = StarveilSpacing.pageMargin,
                    end = StarveilSpacing.pageMargin,
                    top = StarveilSpacing.titleToContent,
                    bottom = StarveilSpacing.pageMargin,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // A4: the copy scrolls instead of being capped at one line; the
            // title and body wrap whole at every font scale and the CTA stays
            // pinned to the bottom where it is always reachable.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                StarveilStar(size = StarveilSpacing.iconBed + StarveilSpacing.lg)
                Spacer(modifier = Modifier.height(StarveilSpacing.xl))
                Text(
                    text = stringResource(R.string.welcome_title),
                    style = StarveilType.pageTitle,
                    color = StarveilColors.ink,
                    textAlign = TextAlign.Center,
                    maxLines = Int.MAX_VALUE,
                    softWrap = true,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                Text(
                    text = stringResource(R.string.welcome_body),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                    textAlign = TextAlign.Center,
                    maxLines = Int.MAX_VALUE,
                    softWrap = true,
                )
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.xl))
            StarveilButton(
                text = stringResource(R.string.welcome_start),
                onClick = { showVpnExplain = true },
                confirm = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    if (showVpnExplain) {
        // One sentence before the system dialog: the user must know why the
        // VPN permission is being requested before Android asks.
        Dialog(onDismissRequest = { showVpnExplain = false }) {
            Surface(shape = StarveilShapes.dialog, color = StarveilColors.card) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(StarveilSpacing.lg),
                ) {
                    Text(
                        text = stringResource(R.string.welcome_vpn_title),
                        style = StarveilType.pageTitle,
                        color = StarveilColors.ink,
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    Text(
                        text = stringResource(R.string.welcome_vpn_body),
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink2,
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.lg))
                    StarveilDialogActions(
                        confirmLabel = stringResource(R.string.welcome_vpn_continue),
                        onConfirm = {
                            showVpnExplain = false
                            requestVpn()
                        },
                        dismissLabel = stringResource(R.string.welcome_vpn_cancel),
                        onDismiss = { showVpnExplain = false },
                    )
                }
            }
        }
    }
}
