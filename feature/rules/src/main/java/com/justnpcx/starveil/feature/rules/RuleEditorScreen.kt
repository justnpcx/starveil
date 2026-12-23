package com.justnpcx.starveil.feature.rules

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.model.MatcherKind
import com.justnpcx.starveil.core.model.Rule
import com.justnpcx.starveil.core.model.RuleAction
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilIconAction
import com.justnpcx.starveil.core.ui.components.StarveilSegmented
import com.justnpcx.starveil.core.ui.components.StarveilTextField
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.theme.withWeight
import com.justnpcx.starveil.core.ui.util.focusRing
import com.justnpcx.starveil.core.ui.components.StarveilDialogActions

/**
 * Creating or editing one rule, as a page.
 *
 * It used to be an AlertDialog, which is the wrong shape for a form with a
 * four-way choice and a text field: the matcher chips wrapped to their own
 * widths inside a narrow column, the hint broke mid-sentence, and the page's
 * floating button peeked out from behind the scrim. The node editor has been a
 * full page for a long time; a rule is the same size of form, so it gets the
 * same treatment — own top bar, own bottom bar, nothing else on screen.
 */
@Composable
fun RuleEditorScreen(
    /** 0 for a new rule; otherwise the row being edited. */
    ruleId: Long,
    onDone: () -> Unit,
    viewModel: RulesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val existing = remember(state.rules, ruleId) {
        if (ruleId == 0L) null else state.rules.firstOrNull { it.id == ruleId }
    }
    // "existing == null" means three different things: a new rule, a row the
    // page is still loading, and a row that is gone. Only the first may save
    // as an insert; the other two must not create a duplicate.
    val editing = ruleId != 0L
    val unavailable = editing && existing == null

    var kind by remember { mutableStateOf(MatcherKind.DOMAIN_SUFFIX) }
    var value by remember { mutableStateOf("") }
    var action by remember { mutableStateOf(RuleAction.PROXY) }
    // Seeded once, when the row arrives: re-seeding on every emission would
    // undo whatever the user has typed since.
    var seeded by remember { mutableStateOf(ruleId == 0L) }
    LaunchedEffect(existing) {
        val rule: Rule = existing ?: return@LaunchedEffect
        if (!seeded) {
            kind = rule.matcher.kind
            value = rule.matcher.value
            action = rule.action
            seeded = true
        }
    }

    // Set when Save is pressed on something the kernel cannot use. The button
    // is always live — a disabled Save with no reason is the worst answer a
    // form can give — and the field says what is missing.
    var error by remember { mutableStateOf<Int?>(null) }

    fun validate(): Int? {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return R.string.rules_field_required
        return when (kind) {
            MatcherKind.DOMAIN, MatcherKind.DOMAIN_SUFFIX ->
                if (validHost(trimmed)) null else R.string.rules_field_invalid_domain
            MatcherKind.DOMAIN_KEYWORD -> null
            MatcherKind.IP_CIDR ->
                if (validCidr(trimmed)) null else R.string.rules_field_invalid_cidr
        }
    }

    fun save() {
        if (unavailable) return
        val problem = validate()
        if (problem != null) {
            error = problem
            return
        }
        // Domains are case-insensitive; the stored matcher should be too, so
        // two rules that differ only in case cannot exist.
        val trimmed = value.trim().let {
            if (kind == MatcherKind.DOMAIN || kind == MatcherKind.DOMAIN_SUFFIX) {
                it.lowercase()
            } else {
                it
            }
        }
        if (existing == null) {
            viewModel.add(kind, trimmed, action)
        } else {
            viewModel.update(existing, kind, trimmed, action)
        }
        onDone()
    }

    // Leaving with edits asks once; a form that silently drops them is the
    // worse answer.
    var confirmDiscard by remember { mutableStateOf(false) }
    val dirty = if (existing != null) {
        kind != existing.matcher.kind ||
            value.trim() != existing.matcher.value ||
            action != existing.action
    } else {
        value.isNotBlank()
    }
    fun close() {
        if (dirty) confirmDiscard = true else onDone()
    }
    androidx.activity.compose.BackHandler { close() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StarveilColors.bg),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .heightIn(min = 56.dp)
                .padding(horizontal = StarveilSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StarveilIconAction(
                icon = StarveilIcons.Back,
                contentDescription = stringResource(R.string.rules_cancel),
                onClick = { close() },
                tint = StarveilColors.ink,
            )
            Text(
                text = stringResource(
                    if (!editing) R.string.rules_new else R.string.rules_edit_title,
                ),
                style = StarveilType.pageTitle,
                color = StarveilColors.ink,
                maxLines = 1,
                modifier = Modifier.padding(start = StarveilSpacing.xs),
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = StarveilSpacing.pageMargin),
        ) {
            if (unavailable) {
                Text(
                    text = stringResource(R.string.rules_editor_unavailable),
                    style = StarveilType.rowSub,
                    color = StarveilColors.err,
                    modifier = Modifier.padding(vertical = StarveilSpacing.md),
                )
            }
            SectionLabel(stringResource(R.string.rules_match_label))
            MatcherGrid(selected = kind, onSelect = { kind = it })

            Spacer(modifier = Modifier.height(StarveilSpacing.lg))

            StarveilTextField(
                value = value,
                onValueChange = {
                    value = it
                    error = null
                },
                label = stringResource(R.string.rules_field_value),
                placeholder = valueExample(kind),
                isError = error != null,
                supportingText = error?.let { stringResource(it) } ?: valueHint(kind),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(StarveilSpacing.lg))

            SectionLabel(stringResource(R.string.rules_action_label))
            StarveilSegmented(
                options = RuleAction.entries.map { actionLabel(it) },
                selectedIndex = RuleAction.entries.indexOf(action),
                onSelect = { action = RuleAction.entries[it] },
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(StarveilSpacing.xxl))
        }

        // The two decisions, at the bottom, equally weighted: a form whose
        // buttons are text in a corner makes the reader hunt for the one they
        // came to press.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(
                    start = StarveilSpacing.pageMargin,
                    end = StarveilSpacing.pageMargin,
                    top = StarveilSpacing.md,
                    bottom = StarveilSpacing.md,
                ),
            horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
        ) {
            StarveilButton(
                text = stringResource(R.string.rules_cancel),
                secondary = true,
                wide = true,
                onClick = { close() },
                modifier = Modifier.weight(1f),
            )
            StarveilButton(
                text = stringResource(R.string.rules_save),
                confirm = true,
                wide = true,
                enabled = !unavailable,
                onClick = { save() },
                modifier = Modifier.weight(1f),
            )
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            containerColor = StarveilColors.card,
            shape = StarveilShapes.dialog,
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.rules_discard_title)) },
            text = { Text(stringResource(R.string.rules_discard_body)) },
            confirmButton = {
                StarveilDialogActions(
                    confirmLabel = stringResource(R.string.rules_discard_action),
                    onConfirm = {
                        confirmDiscard = false
                        onDone()
                    },
                    dismissLabel = stringResource(R.string.rules_discard_keep),
                    onDismiss = { confirmDiscard = false },
                    destructive = true,
                )
            },
        )
    }
}

/** A heading above a block of the form. */
@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = StarveilType.rowSub.withWeight(FontWeight(600)),
        color = StarveilColors.ink2,
        modifier = Modifier.padding(top = StarveilSpacing.md, bottom = StarveilSpacing.sm),
    )
}

/**
 * The four matcher kinds, two by two, every tile the same width.
 *
 * Chips sized to their own text produced a ragged block with holes in it; a
 * grid says these are four equal choices, which is what they are.
 */
@Composable
private fun MatcherGrid(selected: MatcherKind, onSelect: (MatcherKind) -> Unit) {
    val kinds = MatcherKind.entries
    Column(
        modifier = Modifier.selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
    ) {
        kinds.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm)) {
                pair.forEach { kind ->
                    MatcherTile(
                        label = kindLabel(kind),
                        selected = kind == selected,
                        onClick = { onSelect(kind) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun MatcherTile(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(StarveilShapes.menu)
            .background(if (selected) StarveilColors.accentStrong else StarveilColors.card)
            .border(
                width = 1.dp,
                color = if (selected) StarveilColors.accentStrong else StarveilColors.line,
                shape = StarveilShapes.menu,
            )
            .focusRing(StarveilSpacing.focusRingRadiusTile, StarveilColors.accent)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = StarveilType.rowSub.withWeight(
                if (selected) FontWeight(600) else FontWeight(400),
            ),
            color = if (selected) StarveilColors.onAccent else StarveilColors.ink,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

/** The placeholder: what a value of this kind looks like. */
@Composable
private fun valueExample(kind: MatcherKind): String = stringResource(
    when (kind) {
        MatcherKind.DOMAIN -> R.string.rules_value_example_domain
        MatcherKind.DOMAIN_SUFFIX -> R.string.rules_value_example_suffix
        MatcherKind.DOMAIN_KEYWORD -> R.string.rules_value_example_keyword
        MatcherKind.IP_CIDR -> R.string.rules_value_example_cidr
    },
)

/** The hint: one line, phrased to fit the width of the field. */
@Composable
private fun valueHint(kind: MatcherKind): String = stringResource(
    when (kind) {
        MatcherKind.DOMAIN -> R.string.rules_hint_domain
        MatcherKind.DOMAIN_SUFFIX -> R.string.rules_hint_suffix
        MatcherKind.DOMAIN_KEYWORD -> R.string.rules_hint_keyword
        MatcherKind.IP_CIDR -> R.string.rules_hint_cidr
    },
)

/** A host name: letters, digits, dots and hyphens, no scheme and no port. */
private val HOST = Regex("^[A-Za-z0-9]([A-Za-z0-9.-]*[A-Za-z0-9])?$")

private val IPV4 = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})(/(\\d{1,2}))?$")

private fun validHost(value: String): Boolean =
    value.length <= 253 && HOST.matches(value) && !value.contains("..")

/**
 * An address or a network, not a host name.
 *
 * IPv4 is checked by hand; IPv6 is handed to the platform only when the string
 * already looks like a literal, so a typo can never turn into a DNS lookup.
 */
private fun validCidr(value: String): Boolean {
    val address = value.substringBefore('/')
    val prefixText = value.substringAfter('/', "")
    val prefix = prefixText.ifEmpty { null }?.toIntOrNull()
    if (prefixText.isNotEmpty() && prefix == null) return false

    IPV4.matchEntire(value)?.let { match ->
        val octets = (1..4).map { match.groupValues[it].toInt() }
        if (octets.any { it > 255 }) return false
        return (prefix ?: 32) in 0..32
    }
    if (!address.contains(':')) return false
    return runCatching {
        java.net.InetAddress.getByName(address) is java.net.Inet6Address &&
            (prefix ?: 128) in 0..128
    }.getOrDefault(false)
}
