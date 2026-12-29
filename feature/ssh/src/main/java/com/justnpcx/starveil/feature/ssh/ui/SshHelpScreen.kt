package com.justnpcx.starveil.feature.ssh.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.theme.ProvideTerminalTheme
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.theme.TerminalColorsAccess
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.prefs.TerminalPrefsStore
import com.justnpcx.starveil.feature.ssh.ui.terminal.TerminalSubpageTopBar

@Composable
fun SshHelpRoute(onBack: () -> Unit) {
    val viewModel: TerminalThemeViewModel = hiltViewModel()
    val scheme by viewModel.scheme.collectAsStateWithLifecycle()
    SshHelpScreen(scheme = scheme, onBack = onBack)
}

@Composable
fun SshHelpScreen(
    scheme: String = TerminalPrefsStore.DEFAULT_COLOR,
    onBack: () -> Unit = {},
) {
    ProvideTerminalTheme(scheme) {
        val colors = TerminalColorsAccess.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.pageBg)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                TerminalSubpageTopBar(
                    title = stringResource(R.string.ssh_placeholder_help_title),
                    onBack = onBack,
                    backTestTag = "ssh-help-back",
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = StarveilSpacing.pageMargin)
                        .padding(bottom = StarveilSpacing.xxl)
                        .testTag("ssh-help-screen"),
                ) {
                    Spacer(modifier = Modifier.height(StarveilSpacing.secondaryTitleToContent))
                    HelpSection(
                        title = stringResource(R.string.ssh_help_section_keepalive),
                        body = stringResource(R.string.ssh_help_keepalive_body),
                        modifier = Modifier.testTag("ssh-help-first-card"),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    HelpSection(
                        title = stringResource(R.string.ssh_keepalive_section_app),
                        body = stringResource(R.string.ssh_help_reconnect_body),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    HelpSection(
                        title = stringResource(R.string.ssh_help_section_server),
                        body = stringResource(R.string.ssh_help_server_body),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    HelpSection(
                        title = stringResource(R.string.ssh_help_section_auth),
                        body = stringResource(R.string.ssh_help_auth_body),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    HelpSection(
                        title = stringResource(R.string.ssh_help_section_forward),
                        body = stringResource(R.string.ssh_help_forward_body),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    HelpSection(
                        title = stringResource(R.string.ssh_help_section_sftp),
                        body = stringResource(R.string.ssh_help_sftp_body),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    HelpSection(
                        title = stringResource(R.string.ssh_help_section_security),
                        body = stringResource(R.string.ssh_help_security_body),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    HelpSection(
                        title = stringResource(R.string.ssh_help_section_notifications),
                        body = stringResource(R.string.ssh_help_notifications_body),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    HelpSection(
                        title = stringResource(R.string.ssh_help_section_keys),
                        body = stringResource(R.string.ssh_help_keys_body),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    HelpSection(
                        title = stringResource(R.string.ssh_help_section_key_gate),
                        body = stringResource(R.string.ssh_help_key_gate_body),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    HelpSection(
                        title = stringResource(R.string.ssh_help_section_copy),
                        body = stringResource(R.string.ssh_help_copy_body),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    HelpSection(
                        title = stringResource(R.string.ssh_help_section_display),
                        body = stringResource(R.string.ssh_help_display_body),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    HelpSection(
                        title = stringResource(R.string.ssh_help_section_sync),
                        body = stringResource(R.string.ssh_help_sync_body),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    HelpSection(
                        title = stringResource(R.string.ssh_sync_section_webdav),
                        body = stringResource(R.string.ssh_webdav_help_body),
                    )
                }
            }
        }
    }
}

@Composable
private fun HelpSection(title: String, body: String, modifier: Modifier = Modifier) {
    val colors = TerminalColorsAccess.current
    StarveilCard(shape = StarveilShapes.sshCard, modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
            Text(
                text = title,
                style = TextStyle(
                    fontSize = 12.sp,
                    fontWeight = FontWeight(700),
                    lineHeight = 16.sp,
                ),
                color = colors.secondary,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.xs))
            Text(text = body, style = StarveilType.rowSub, color = colors.fg)
        }
    }
}
