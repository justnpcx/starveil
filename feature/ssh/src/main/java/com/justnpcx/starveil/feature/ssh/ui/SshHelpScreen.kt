package com.justnpcx.starveil.feature.ssh.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.feature.ssh.R

@Composable
fun SshHelpScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = StarveilSpacing.pageMargin)
            .padding(bottom = StarveilSpacing.xxl)
            .testTag("ssh-help-screen"),
    ) {
        Spacer(modifier = Modifier.height(StarveilSpacing.secondaryTitleToContent))
        HelpSection(
            title = stringResource(R.string.ssh_help_section_keepalive),
            body = stringResource(R.string.ssh_help_keepalive_body),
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
            title = stringResource(R.string.ssh_help_section_security),
            body = stringResource(R.string.ssh_help_security_body),
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.md))
        HelpSection(
            title = stringResource(R.string.ssh_help_section_notifications),
            body = stringResource(R.string.ssh_help_notifications_body),
        )
    }
}

@Composable
private fun HelpSection(title: String, body: String) {
    StarveilCard(shape = StarveilShapes.sshCard, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
            Text(
                text = title,
                style = androidx.compose.ui.text.TextStyle(
                    fontSize = 12.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight(700),
                    lineHeight = 16.sp,
                ),
                color = StarveilColors.iconBedInk,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.xs))
            Text(text = body, style = StarveilType.rowSub, color = StarveilColors.ink2)
        }
    }
}
