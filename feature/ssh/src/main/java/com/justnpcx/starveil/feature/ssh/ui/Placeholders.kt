package com.justnpcx.starveil.feature.ssh.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.justnpcx.starveil.feature.ssh.R

@Composable
fun SyncPlaceholderScreen(onBack: () -> Unit) {
    SshPlaceholderScreen(
        title = stringResource(R.string.ssh_placeholder_sync_title),
        body = stringResource(R.string.ssh_placeholder_sync_body),
        onBack = onBack,
    )
}

@Composable
fun ConnectPlaceholderScreen(onBack: () -> Unit) {
    SshPlaceholderScreen(
        title = stringResource(R.string.ssh_placeholder_connect_title),
        body = stringResource(R.string.ssh_placeholder_connect_body),
        onBack = onBack,
    )
}

@Composable
fun KeepAlivePlaceholderScreen(onBack: () -> Unit) {
    SshPlaceholderScreen(
        title = stringResource(R.string.ssh_placeholder_keepalive_title),
        body = stringResource(R.string.ssh_placeholder_keepalive_body),
        onBack = onBack,
    )
}

@Composable
fun HelpPlaceholderScreen(onBack: () -> Unit) {
    SshPlaceholderScreen(
        title = stringResource(R.string.ssh_placeholder_help_title),
        body = stringResource(R.string.ssh_placeholder_help_body),
        onBack = onBack,
    )
}

@Composable
fun TerminalSettingsPlaceholderScreen(onBack: () -> Unit) {
    SshPlaceholderScreen(
        title = stringResource(R.string.ssh_placeholder_terminal_settings_title),
        body = stringResource(R.string.ssh_placeholder_terminal_settings_body),
        onBack = onBack,
    )
}
