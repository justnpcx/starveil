package com.justnpcx.starveil.feature.ssh.ui

import com.justnpcx.starveil.core.ui.theme.withWeight
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusProperties
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType

/** Design-law error text: #B3261E light, #FF9D94 dark/pure black. */
@Composable
internal fun sshErrorColor(): Color = StarveilColors.errInk

/** Form label: 12/16 SemiBold (z71 G2 type scale). */
internal val SshLabelStyle: TextStyle get() = StarveilType.footnote.withWeight(FontWeight(600))

/** Form input text: 16/22 Regular (z71 G2 type scale). */
internal val SshInputStyle: TextStyle get() = StarveilType.body

@Composable
internal fun SshField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    placeholder: String? = null,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    focusRequester: FocusRequester? = null,
    focusProperties: (FocusProperties.() -> Unit)? = null,
    testTag: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val borderColor = when {
        error != null -> sshErrorColor()
        focused -> StarveilColors.accent
        else -> StarveilColors.line
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Text(text = label, style = SshLabelStyle, color = StarveilColors.ink2)
        Spacer(modifier = Modifier.height(StarveilSpacing.xs))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.inputFieldHeight)
                .clip(StarveilShapes.input)
                .background(StarveilColors.fieldBg)
                .border(StarveilSpacing.hairline, borderColor, StarveilShapes.input)
                .testTag("ssh-field-box")
                .padding(horizontal = StarveilSpacing.md, vertical = StarveilSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (value.isEmpty() && placeholder != null) {
                    Text(
                        text = placeholder,
                        style = SshInputStyle,
                        color = StarveilColors.ink2,
                        maxLines = if (singleLine) 1 else 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    enabled = enabled,
                    singleLine = singleLine,
                    textStyle = SshInputStyle.copy(
                        color = if (enabled) StarveilColors.ink else StarveilColors.disabled,
                    ),
                    cursorBrush = SolidColor(StarveilColors.accent),
                    visualTransformation = visualTransformation,
                    keyboardOptions = keyboardOptions,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                        .then(
                            if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier,
                        )
                        .then(
                            if (focusProperties != null) Modifier.focusProperties(focusProperties) else Modifier,
                        )
                        .then(
                            if (singleLine) {
                                Modifier.onPreviewKeyEvent { event ->
                                    if (event.type == KeyEventType.KeyDown &&
                                        (event.key == Key.DirectionDown || event.key == Key.DirectionUp)
                                    ) {
                                        focusManager.moveFocus(
                                            if (event.key == Key.DirectionDown) {
                                                FocusDirection.Down
                                            } else {
                                                FocusDirection.Up
                                            },
                                        )
                                    } else {
                                        false
                                    }
                                }
                            } else {
                                Modifier
                            },
                        )
                        .onFocusChanged { focused = it.isFocused },
                )
            }
            trailing?.invoke()
        }
        if (error != null) {
            Spacer(modifier = Modifier.height(StarveilSpacing.xs))
            Text(
                text = error,
                style = StarveilType.footnote,
                color = sshErrorColor(),
                modifier = Modifier.testTag("ssh-field-error"),
            )
        }
    }
}
