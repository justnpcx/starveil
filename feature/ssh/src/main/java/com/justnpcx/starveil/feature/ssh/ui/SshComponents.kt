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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusProperties
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.justnpcx.starveil.core.ui.components.StarveilAutoMirroredIcon
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilSwitch
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.feature.ssh.R

/** Design-law error text: #B3261E light, #FF9D94 dark/pure black. */
@Composable
internal fun sshErrorColor(): Color = StarveilColors.errInk

/** Form label: 12sp / 700. */
internal val SshLabelStyle = TextStyle(
    fontSize = 12.sp,
    fontWeight = FontWeight(700),
    lineHeight = 16.sp,
)

internal val SshInputStyle = TextStyle(
    fontSize = 15.5.sp,
    fontWeight = FontWeight(400),
    lineHeight = 21.sp,
)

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
        else -> StarveilColors.ink2
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Text(text = label, style = SshLabelStyle, color = StarveilColors.ink2)
        Spacer(modifier = Modifier.height(StarveilSpacing.xs))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.sshFieldMinHeight)
                .clip(StarveilShapes.field)
                .background(StarveilColors.card)
                .border(StarveilSpacing.hairline, borderColor, StarveilShapes.field)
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
                style = TextStyle(fontSize = 12.5.sp, lineHeight = 17.sp),
                color = sshErrorColor(),
                modifier = Modifier.testTag("ssh-field-error"),
            )
        }
    }
}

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
        else -> StarveilColors.ink2
    }
    val ink = StarveilColors.ink.toArgb()
    val ink2 = StarveilColors.ink2.toArgb()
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
                .heightIn(min = StarveilSpacing.sshFieldMinHeight)
                .clip(StarveilShapes.field)
                .background(StarveilColors.card)
                .border(StarveilSpacing.hairline, borderColor, StarveilShapes.field)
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
                        setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15.5f)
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
                style = TextStyle(fontSize = 12.5.sp, lineHeight = 17.sp),
                color = sshErrorColor(),
                modifier = Modifier.testTag("ssh-field-error"),
            )
        }
    }
}

@Composable
internal fun SshSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.sshRowMinHeight)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = StarveilType.rowTitle, color = StarveilColors.ink)
            Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
            Text(text = subtitle, style = StarveilType.rowSub, color = StarveilColors.ink2)
        }
        Spacer(modifier = Modifier.width(StarveilSpacing.md))
        // Shared switch component only; the whole row owns the tap.
        StarveilSwitch(checked = checked, onCheckedChange = null)
    }
}

@Composable
internal fun SshValueRow(
    title: String,
    value: String?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    testTag: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.sshRowMinHeight)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = StarveilType.rowTitle, color = StarveilColors.ink)
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
                Text(text = subtitle, style = StarveilType.rowSub, color = StarveilColors.ink2)
            }
        }
        if (value != null) {
            Spacer(modifier = Modifier.width(StarveilSpacing.md))
            Text(
                text = value,
                style = TextStyle(fontSize = 13.5.sp, lineHeight = 18.sp),
                color = StarveilColors.ink2,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
            trailing()
        } else if (onClick != null) {
            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
            StarveilAutoMirroredIcon(
                imageVector = StarveilIcons.Chevron,
                contentDescription = null,
                tint = StarveilColors.ink3,
                modifier = Modifier.size(StarveilSpacing.sshGlyphSize),
            )
        }
    }
}

@Composable
internal fun SshConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        title = { Text(title, style = StarveilType.dialogTitle, color = StarveilColors.ink) },
        text = { Text(text, style = StarveilType.rowSub, color = StarveilColors.ink2) },
        confirmButton = {
            StarveilButton(
                text = confirmLabel,
                onClick = onConfirm,
                confirm = !destructive,
                destructive = destructive,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier.height(StarveilSpacing.buttonHeight),
            )
        },
        dismissButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_cancel),
                onClick = onDismiss,
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier.height(StarveilSpacing.buttonHeight),
            )
        },
    )
}

@Composable
internal fun SshPromptDialog(
    title: String,
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    error: String?,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        title = { Text(title, style = StarveilType.dialogTitle, color = StarveilColors.ink) },
        text = {
            SshField(
                value = value,
                onValueChange = onValueChange,
                label = label,
                error = error,
                testTag = "ssh-prompt-input",
            )
        },
        confirmButton = {
            StarveilButton(
                text = confirmLabel,
                onClick = onConfirm,
            confirm = true,
            wide = true,
            shape = StarveilShapes.sshButton,
                modifier = Modifier.height(StarveilSpacing.buttonHeight),
            )
        },
        dismissButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_cancel),
                onClick = onDismiss,
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier.height(StarveilSpacing.buttonHeight),
            )
        },
    )
}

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
                .height(StarveilSpacing.buttonHeight),
        )
    }
}

/** Three-option route control with the third option disabled (45%, not clickable). */
@Composable
internal fun SshRouteSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.sshSegmentContainerHeight)
            .clip(StarveilShapes.sshSegmentContainer)
            .background(StarveilColors.segBg)
            .selectableGroup()
            .padding(StarveilSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { index, label ->
            val enabled = index != 2
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = StarveilSpacing.sshSegmentMinHeight)
                    .alpha(if (enabled) 1f else 0.45f)
                    .then(
                        if (enabled) {
                            Modifier.selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = { onSelect(index) },
                            )
                        } else {
                            Modifier.semantics(mergeDescendants = true) {
                                role = Role.RadioButton
                                this.selected = selected
                                disabled()
                            }
                        },
                    )
                    .testTag(if (enabled) "ssh-route-option-$index" else "ssh-route-option-disabled")
                    .then(
                        if (selected) {
                            Modifier.shadow(
                                StarveilSpacing.sshSegmentShadow,
                                StarveilShapes.sshSegmentThumb,
                                clip = false,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .clip(StarveilShapes.sshSegmentThumb)
                    .background(if (selected) StarveilColors.card else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = StarveilType.rowSub,
                    color = if (selected) StarveilColors.ink else StarveilColors.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun SshGroupLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight(700), lineHeight = 16.sp),
        color = StarveilColors.iconBedInk,
        modifier = modifier.padding(horizontal = StarveilSpacing.pageMargin),
    )
}

@Composable
internal fun SshCardDivider() {
    StarveilDivider(startInset = StarveilSpacing.cardInset)
}

/** Search box: 48dp high, 14dp radius (task book §设计律). */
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
            .heightIn(min = StarveilSpacing.touchTarget)
            .clip(StarveilShapes.sshSearch)
            .background(StarveilColors.card)
            .border(
                StarveilSpacing.hairline,
                if (focused) StarveilColors.accent else StarveilColors.line,
                StarveilShapes.sshSearch,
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
                    .size(StarveilSpacing.touchTarget)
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
