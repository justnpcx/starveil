package com.justnpcx.starveil.feature.ssh.ui

import androidx.compose.runtime.Composable
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing

@Composable
internal fun SshCardDivider() {
    StarveilDivider(startInset = StarveilSpacing.cardInset)
}
