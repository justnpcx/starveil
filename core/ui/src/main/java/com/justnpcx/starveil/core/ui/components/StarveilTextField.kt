package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType

/**
 * The one text field in this app.
 *
 * Material's defaults paint the resting border with `outline`, which this theme
 * maps to the glass border — white at 75%. That is right for a card edge, which
 * has a fill behind it, and wrong for a field, whose fill is transparent: the
 * border is the only thing saying "this is a field", and white on a light page
 * or a near-white dialog says nothing. Measured on the phone: a resting field
 * showed no border pixels at all, focused it showed a full blue outline.
 *
 * So the resting border is ink, everywhere. The theme itself is left alone
 * because every card edge depends on that white.
 *
 * Error colours are deliberately left to Material: the theme already maps them
 * to the palette's error, and a second definition here would drift.
 */
@Composable
fun StarveilTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String?,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    isError: Boolean = false,
    enabled: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    supportingText: String? = null,
    /** An example of what belongs here, shown while the field is empty. */
    placeholder: String? = null,
    shape: Shape = androidx.compose.material3.OutlinedTextFieldDefaults.shape,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        singleLine = singleLine,
        minLines = minLines,
        isError = isError,
        label = label?.let { text -> { Text(text) } },
        placeholder = placeholder?.let { text -> { Text(text) } },
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        shape = shape,
        supportingText = supportingText?.let { text -> { Text(text) } },
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = StarveilColors.accent,
            unfocusedBorderColor = StarveilColors.ink2,
            focusedLabelColor = StarveilColors.accent,
            unfocusedLabelColor = StarveilColors.ink2,
            cursorColor = StarveilColors.accent,
            focusedPlaceholderColor = StarveilColors.ink2,
            unfocusedPlaceholderColor = StarveilColors.ink2,
            disabledTextColor = StarveilColors.disabled,
            disabledBorderColor = StarveilColors.disabled,
            disabledLabelColor = StarveilColors.disabled,
            disabledPlaceholderColor = StarveilColors.disabled,
            disabledSupportingTextColor = StarveilColors.disabled,
            disabledLeadingIconColor = StarveilColors.disabled,
            disabledTrailingIconColor = StarveilColors.disabled,
        ),
    )
}


/**
 * A compact single-line field: 52dp, placeholder always visible when empty.
 *
 * The diagnostics input is the one field with a two-clause placeholder
 * ("domain or address — port and path are ignored"). Material's outlined field
 * is 56dp and, with a floating label, hides the placeholder until focus; this
 * is the same ink-border grammar tightened to 52dp with no floating label.
 */
@Composable
fun StarveilCompactField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.inputFieldHeight)
            .clip(StarveilShapes.field)
            .border(
                width = 1.dp,
                color = if (focused) StarveilColors.accent else StarveilColors.ink2,
                shape = StarveilShapes.field,
            )
            .background(StarveilColors.card)
            .padding(horizontal = StarveilSpacing.cardInset),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = StarveilType.rowSub.copy(color = StarveilColors.ink),
            cursorBrush = SolidColor(StarveilColors.accent),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused },
        )
    }
}
