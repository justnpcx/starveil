package com.justnpcx.starveil.feature.ssh.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.feature.ssh.R

/** z71 G1: search box is a 44dp capsule with the shared field fill. */
@Composable
internal fun SshSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.searchFieldHeight)
            .clip(StarveilShapes.search)
            .background(StarveilColors.fieldBg)
            .border(
                StarveilSpacing.hairline,
                if (focused) StarveilColors.accent else StarveilColors.line,
                StarveilShapes.search,
            )
            .padding(horizontal = StarveilSpacing.cardInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Icon(
            imageVector = StarveilIcons.Search,
            contentDescription = null,
            tint = StarveilColors.ink2,
            modifier = Modifier.size(StarveilSpacing.sshGlyphSize),
        )
        Spacer(modifier = Modifier.width(StarveilSpacing.md))
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = StarveilType.rowSub.copy(color = StarveilColors.ink),
                cursorBrush = SolidColor(StarveilColors.accent),
                keyboardOptions = KeyboardOptions(
                    imeAction = androidx.compose.ui.text.input.ImeAction.Search,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ssh-search-field")
                    .onFocusChanged { focused = it.isFocused },
            )
        }
        if (value.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(StarveilSpacing.searchFieldHeight)
                    .clickable(role = Role.Button) { onValueChange("") }
                    .testTag("ssh-search-clear"),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.Icon(
                    imageVector = StarveilIcons.Close,
                    contentDescription = stringResource(R.string.ssh_search_clear),
                    tint = StarveilColors.ink2,
                    modifier = Modifier.size(StarveilSpacing.sshGlyphSize),
                )
            }
        }
    }
}
