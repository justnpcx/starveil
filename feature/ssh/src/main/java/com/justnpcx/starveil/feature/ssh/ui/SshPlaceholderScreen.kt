package com.justnpcx.starveil.feature.ssh.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.feature.ssh.R

@Composable
internal fun SshPlaceholderScreen(
    title: String,
    body: String,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = StarveilSpacing.pageMargin),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.height(StarveilSpacing.secondaryTitleToContent))
        Spacer(modifier = Modifier.height(StarveilSpacing.xxl))
        Text(text = title, style = StarveilType.rowTitle, color = StarveilColors.ink)
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        Text(
            text = body,
            style = StarveilType.rowSub,
            color = StarveilColors.ink2,
            modifier = Modifier.testTag("ssh-placeholder-body"),
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.xl))
        StarveilButton(
            text = stringResource(R.string.ssh_close),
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
