package com.justnpcx.starveil.feature.ssh.ui

import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusProperties
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.viewinterop.AndroidView
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.feature.ssh.R

/**
 * Password input using an Android EditText so IME_FLAG_NO_PERSONALIZED_LEARNING
 * is set on the real input connection (the task book red line for credentials).
 */
@Composable
internal fun SshPasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    error: String? = null,
    visible: Boolean = false,
    onToggleVisible: () -> Unit,
    requestFocus: Boolean = false,
    onFocusRequested: () -> Unit = {},
    focusRequester: FocusRequester? = null,
    focusProperties: (FocusProperties.() -> Unit)? = null,
    toggleFocusRequester: FocusRequester? = null,
    toggleFocusProperties: (FocusProperties.() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val borderColor = when {
        error != null -> sshErrorColor()
        focused -> StarveilColors.accent
        else -> StarveilColors.line
    }
    val ink = StarveilColors.ink.toArgb()
    val ink2 = StarveilColors.ink2.toArgb()
    val bodySp = StarveilType.body.fontSize.value
    val hint = placeholder
    val shown = visible
    val currentValue by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onValueChange)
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
                .testTag("ssh-password-box")
                .padding(horizontal = StarveilSpacing.md, vertical = StarveilSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AndroidView(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = StarveilSpacing.sshPasswordInputMinHeight)
                    .testTag("ssh-password-input")
                    .then(
                        if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier,
                    )
                    .then(
                        if (focusProperties != null) Modifier.focusProperties(focusProperties) else Modifier,
                    ),
                factory = { ctx ->
                    EditText(ctx).apply {
                        background = null
                        setPadding(0, 0, 0, 0)
                        isSingleLine = true
                        setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, bodySp)
                        imeOptions = EditorInfo.IME_ACTION_DONE or
                            EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                        inputType = InputType.TYPE_CLASS_TEXT or
                            InputType.TYPE_TEXT_VARIATION_PASSWORD
                        setOnFocusChangeListener { _, has -> focused = has }
                        addTextChangedListener(
                            object : android.text.TextWatcher {
                                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {
                                    val next = s?.toString().orEmpty()
                                    if (next != currentValue) currentOnChange(next)
                                }
                                override fun afterTextChanged(s: android.text.Editable?) = Unit
                            },
                        )
                    }
                },
                update = { view ->
                    if (view.text.toString() != value) {
                        view.setText(value)
                        view.setSelection(value.length)
                    }
                    view.hint = hint
                    view.setHintTextColor(ink2)
                    view.setTextColor(ink)
                    val type = if (shown) {
                        InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    } else {
                        InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                    }
                    if (view.inputType != type) {
                        view.inputType = type
                        view.setSelection(view.text.length)
                    }
                    view.imeOptions = EditorInfo.IME_ACTION_DONE or
                        EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                    if (requestFocus && !view.isFocused) {
                        view.requestFocus()
                        onFocusRequested()
                    }
                },
            )
            Box(
                modifier = Modifier
                    .widthIn(min = StarveilSpacing.touchTarget)
                    .heightIn(min = StarveilSpacing.touchTarget)
                    .then(
                        if (toggleFocusRequester != null) {
                            Modifier.focusRequester(toggleFocusRequester)
                        } else {
                            Modifier
                        },
                    )
                    .then(
                        if (toggleFocusProperties != null) {
                            Modifier.focusProperties(toggleFocusProperties)
                        } else {
                            Modifier
                        },
                    )
                    .clickable(role = Role.Button, onClick = onToggleVisible)
                    .testTag("ssh-password-toggle"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(
                        if (visible) R.string.ssh_password_hide else R.string.ssh_password_show,
                    ),
                    style = StarveilType.rowSub,
                    color = StarveilColors.accent,
                )
            }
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
