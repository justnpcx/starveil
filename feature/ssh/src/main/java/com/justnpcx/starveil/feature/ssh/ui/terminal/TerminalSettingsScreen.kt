package com.justnpcx.starveil.feature.ssh.ui.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilGroupHeading
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilRadioRow
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.ProvideTerminalTheme
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.theme.TerminalColorsAccess
import com.justnpcx.starveil.core.ui.theme.TerminalDimens
import com.justnpcx.starveil.core.ui.theme.TerminalShapes
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.ui.SshSwitchRow
import com.justnpcx.starveil.feature.ssh.ui.SshValueRow
import com.justnpcx.starveil.feature.ssh.ui.TerminalViewModel
import com.justnpcx.starveil.feature.ssh.prefs.TerminalPrefsStore

private val ColorSchemes = listOf("dark", "pureblack", "light")

@Composable
fun TerminalSettingsScreen(
    viewModel: TerminalViewModel = hiltViewModel(),
    onBack: () -> Unit = {},
    onOpenKeepAlive: () -> Unit = {},
    onOpenHelp: () -> Unit = {},
) {
    val host by viewModel.host.collectAsStateWithLifecycle()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val scheme = host?.colorScheme ?: prefs.colorScheme
    val hostUuid = viewModel.hostUuid
    ProvideTerminalTheme(scheme) {
        val colors = TerminalColorsAccess.current
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.pageBg)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .testTag("ssh-settings-screen"),
        ) {
            val screenWidthDp = maxWidth.value
            val availableWidth = (screenWidthDp - TerminalSpec.TERMINAL_HORIZONTAL_PAD_DP).toDouble()
            val autoFont = TerminalFontMath.autoFontSize(screenWidthDp)
            val effectiveFont = TerminalFontMath.effectiveFontSize(
                host?.fontSizeDp,
                prefs.fontSizeDp,
                screenWidthDp,
            )
            var fontSheetOpen by remember { mutableStateOf(false) }
            var colorDialogOpen by remember { mutableStateOf(false) }
            var presetDialogOpen by remember { mutableStateOf(false) }
            var inputDialogOpen by remember { mutableStateOf(false) }

            Column(modifier = Modifier.fillMaxSize()) {
                // Self-drawn top bar so the whole page follows the terminal scheme.
                TerminalSubpageTopBar(
                    title = stringResource(R.string.ssh_terminal_settings_title),
                    onBack = onBack,
                    backTestTag = "ssh-settings-back",
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = StarveilSpacing.pageMargin)
                        .padding(bottom = StarveilSpacing.xxl),
                ) {
                    Spacer(modifier = Modifier.height(StarveilSpacing.secondaryTitleToContent))

                    // ---- clipboard ----
                    StarveilGroupHeading(name = stringResource(R.string.ssh_settings_group_clipboard), countText = "", a11y = stringResource(R.string.ssh_settings_group_clipboard))
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    StarveilCard(shape = StarveilShapes.sshCard) {
                        Column {
                            val intent = host?.osc52Enabled == 1
                            val effective = host?.osc52Effective == 1
                            val subtitle = when {
                                intent && !effective -> stringResource(R.string.ssh_osc52_pending_sub)
                                intent && effective -> stringResource(R.string.ssh_osc52_on_sub)
                                else -> stringResource(R.string.ssh_osc52_off_sub)
                            }
                            SshSwitchRow(
                                title = stringResource(R.string.ssh_osc52),
                                subtitle = subtitle,
                                checked = effective,
                                onCheckedChange = { enabled ->
                                    host?.let { viewModel.setHostOsc52(it.uuid, enabled) }
                                },
                                testTag = "ssh-settings-osc52",
                            )
                            StarveilDivider(startInset = StarveilSpacing.cardInset)
                            Text(
                                text = stringResource(R.string.ssh_osc52_footnote),
                                style = StarveilType.footnote,
                                color = colors.secondary,
                                modifier = Modifier.padding(StarveilSpacing.cardInset),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(StarveilSpacing.xl))

                    // ---- display ----
                    StarveilGroupHeading(name = stringResource(R.string.ssh_settings_group_display), countText = "", a11y = stringResource(R.string.ssh_settings_group_display))
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    StarveilCard(shape = StarveilShapes.sshCard) {
                        Column {
                            val columns = TerminalFontMath.columns(availableWidth, effectiveFont)
                            SshValueRow(
                                title = stringResource(R.string.ssh_font_size),
                                value = stringResource(
                                    R.string.ssh_font_value_format,
                                    TerminalFontMath.formatDp(effectiveFont),
                                    columns,
                                ),
                                onClick = { fontSheetOpen = true },
                                testTag = "ssh-settings-font-size",
                            )
                            StarveilDivider(startInset = StarveilSpacing.cardInset)
                            SshValueRow(
                                title = stringResource(R.string.ssh_font_family),
                                value = "JetBrains Mono",
                                onClick = null,
                                testTag = "ssh-settings-font-family",
                            )
                            StarveilDivider(startInset = StarveilSpacing.cardInset)
                            SshValueRow(
                                title = stringResource(R.string.ssh_color_scheme),
                                value = colorSchemeLabel(scheme),
                                onClick = { colorDialogOpen = true },
                                testTag = "ssh-settings-color-scheme",
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(StarveilSpacing.xl))

                    // ---- key bar ----
                    StarveilGroupHeading(name = stringResource(R.string.ssh_settings_group_keybar), countText = "", a11y = stringResource(R.string.ssh_settings_group_keybar))
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    StarveilCard(shape = StarveilShapes.sshCard) {
                        Column {
                            val preset = KeybarPreset.fromId(prefs.keybarPreset)
                            SshValueRow(
                                title = stringResource(R.string.ssh_keybar_preset),
                                value = keybarPresetLabel(preset),
                                onClick = { presetDialogOpen = true },
                                testTag = "ssh-settings-keybar-preset",
                            )
                            StarveilDivider(startInset = StarveilSpacing.cardInset)
                            SshSwitchRow(
                                title = stringResource(R.string.ssh_keybar_ctrl_b),
                                subtitle = stringResource(R.string.ssh_keybar_ctrl_b_sub),
                                checked = prefs.keybarCtrlB,
                                onCheckedChange = { value ->
                                    viewModel.updatePrefs { it.copy(keybarCtrlB = value) }
                                },
                                testTag = "ssh-settings-keybar-ctrlb",
                            )
                            StarveilDivider(startInset = StarveilSpacing.cardInset)
                            SshSwitchRow(
                                title = stringResource(R.string.ssh_keybar_alt),
                                subtitle = stringResource(R.string.ssh_keybar_alt_sub),
                                checked = prefs.keybarAlt,
                                onCheckedChange = { value ->
                                    viewModel.updatePrefs { it.copy(keybarAlt = value) }
                                },
                                testTag = "ssh-settings-keybar-alt",
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(StarveilSpacing.xl))

                    // ---- other ----
                    StarveilGroupHeading(name = stringResource(R.string.ssh_settings_group_other), countText = "", a11y = stringResource(R.string.ssh_settings_group_other))
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    StarveilCard(shape = StarveilShapes.sshCard) {
                        Column {
                            SshValueRow(
                                title = stringResource(R.string.ssh_menu_keepalive),
                                value = null,
                                onClick = onOpenKeepAlive,
                                testTag = "ssh-settings-keepalive",
                            )
                            StarveilDivider(startInset = StarveilSpacing.cardInset)
                            SshValueRow(
                                title = stringResource(R.string.ssh_menu_help),
                                value = null,
                                onClick = onOpenHelp,
                                testTag = "ssh-settings-help",
                            )
                            StarveilDivider(startInset = StarveilSpacing.cardInset)
                            SshValueRow(
                                title = stringResource(R.string.ssh_input_mode),
                                value = inputModeLabel(prefs.inputMode),
                                onClick = { inputDialogOpen = true },
                                testTag = "ssh-settings-input-mode",
                            )
                        }
                    }
                }
            }

            if (fontSheetOpen) {
                TerminalFontSheet(
                    autoFontDp = autoFont,
                    initialFontDp = effectiveFont,
                    availableWidthDp = availableWidth,
                    globalPref = prefs.fontSizeDp,
                    hostOverride = host?.fontSizeDp,
                    hasHost = hostUuid != null,
                    onValueChange = { scope, dp ->
                        when (scope) {
                            FontScope.GLOBAL -> viewModel.setGlobalFontSize(dp)
                            FontScope.HOST -> hostUuid?.let { viewModel.setHostFontSize(it, dp) }
                        }
                    },
                    onScopeChange = { scope, dp ->
                        when (scope) {
                            FontScope.GLOBAL -> viewModel.setGlobalFontSize(dp)
                            FontScope.HOST -> hostUuid?.let { viewModel.setHostFontSize(it, dp) }
                        }
                    },
                    onReset = { scope ->
                        when (scope) {
                            FontScope.GLOBAL -> viewModel.setGlobalFontSize(null)
                            FontScope.HOST -> hostUuid?.let { viewModel.setHostFontSize(it, null) }
                        }
                    },
                    onDismiss = { fontSheetOpen = false },
                )
            }

            if (colorDialogOpen) {
                val current = scheme
                val hasHost = hostUuid != null
                var scope by remember {
                    mutableStateOf(if (host?.colorScheme != null) FontScope.HOST else FontScope.GLOBAL)
                }
                val apply: (FontScope, String) -> Unit = { target, value ->
                    when (target) {
                        FontScope.GLOBAL -> viewModel.setGlobalColorScheme(value)
                        FontScope.HOST -> hostUuid?.let { viewModel.setHostColorScheme(it, value) }
                    }
                }
                AlertDialog(
                    onDismissRequest = { colorDialogOpen = false },
                    containerColor = colors.card,
                    shape = StarveilShapes.sshDialog,
                    modifier = Modifier.testTag("ssh-color-dialog"),
                    title = {
                        Text(
                            text = stringResource(R.string.ssh_color_scheme),
                            style = StarveilType.dialogTitle,
                            color = colors.fg,
                        )
                    },
                    text = {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            ColorSchemes.forEach { key ->
                                StarveilRadioRow(
                                    label = colorSchemeLabel(key),
                                    selected = key == current,
                                    onSelect = {
                                        apply(scope, key)
                                        colorDialogOpen = false
                                    },
                                    modifier = Modifier.testTag("ssh-color-option-$key"),
                                )
                            }
                            if (hasHost) {
                                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                                Text(
                                    text = stringResource(R.string.ssh_font_scope_title),
                                    style = StarveilType.groupLabel,
                                    color = colors.secondary,
                                )
                                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                                val options = listOf(
                                    stringResource(R.string.ssh_font_scope_global),
                                    stringResource(R.string.ssh_font_scope_host),
                                )
                                com.justnpcx.starveil.core.ui.components.StarveilSegmented(
                                    options = options,
                                    selectedIndex = if (scope == FontScope.HOST) 1 else 0,
                                    onSelect = { index ->
                                        val next = if (index == 1) FontScope.HOST else FontScope.GLOBAL
                                        if (next != scope) {
                                            scope = next
                                            apply(next, current)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Spacer(modifier = Modifier.height(StarveilSpacing.md))
                            StarveilButton(
                                text = stringResource(R.string.ssh_font_reset_default),
                                onClick = {
                                    when (scope) {
                                        FontScope.GLOBAL -> viewModel.setGlobalColorScheme(
                                            TerminalPrefsStore.DEFAULT_COLOR,
                                        )
                                        FontScope.HOST -> hostUuid?.let { viewModel.setHostColorScheme(it, null) }
                                    }
                                    colorDialogOpen = false
                                },
                                secondary = true,
                                wide = true,
                                shape = StarveilShapes.sshButton,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    },
                    confirmButton = {
                        StarveilButton(
                            text = stringResource(R.string.ssh_close),
                            onClick = { colorDialogOpen = false },
                            secondary = true,
                            wide = true,
                            shape = StarveilShapes.sshButton,
                        )
                    },
                )
            }

            if (presetDialogOpen) {
                val current = KeybarPreset.fromId(prefs.keybarPreset)
                AlertDialog(
                    onDismissRequest = { presetDialogOpen = false },
                    containerColor = colors.card,
                    shape = StarveilShapes.sshDialog,
                    modifier = Modifier.testTag("ssh-keybar-preset-dialog"),
                    title = {
                        Text(
                            text = stringResource(R.string.ssh_keybar_preset),
                            style = StarveilType.dialogTitle,
                            color = colors.fg,
                        )
                    },
                    text = {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            KeybarPreset.entries.forEach { preset ->
                                StarveilRadioRow(
                                    label = keybarPresetLabel(preset),
                                    selected = preset == current,
                                    onSelect = {
                                        viewModel.updatePrefs { it.copy(keybarPreset = preset.id) }
                                        presetDialogOpen = false
                                    },
                                    modifier = Modifier.testTag("ssh-keybar-preset-option-${preset.id}"),
                                )
                            }
                        }
                    },
                    confirmButton = {
                        StarveilButton(
                            text = stringResource(R.string.ssh_close),
                            onClick = { presetDialogOpen = false },
                            secondary = true,
                            wide = true,
                            shape = StarveilShapes.sshButton,
                        )
                    },
                )
            }

            if (inputDialogOpen) {
                val current = prefs.inputMode
                AlertDialog(
                    onDismissRequest = { inputDialogOpen = false },
                    containerColor = colors.card,
                    shape = StarveilShapes.sshDialog,
                    modifier = Modifier.testTag("ssh-input-mode-dialog"),
                    title = {
                        Text(
                            text = stringResource(R.string.ssh_input_mode),
                            style = StarveilType.dialogTitle,
                            color = colors.fg,
                        )
                    },
                    text = {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            StarveilRadioRow(
                                label = stringResource(R.string.ssh_input_mode_zh),
                                description = stringResource(R.string.ssh_input_mode_zh_sub),
                                selected = current != "raw",
                                onSelect = {
                                    viewModel.updatePrefs { it.copy(inputMode = "zh") }
                                    inputDialogOpen = false
                                },
                                modifier = Modifier.testTag("ssh-input-mode-zh"),
                            )
                            StarveilRadioRow(
                                label = stringResource(R.string.ssh_input_mode_raw),
                                description = stringResource(R.string.ssh_input_mode_raw_sub),
                                selected = current == "raw",
                                onSelect = {
                                    viewModel.updatePrefs { it.copy(inputMode = "raw") }
                                    inputDialogOpen = false
                                },
                                modifier = Modifier.testTag("ssh-input-mode-raw"),
                            )
                        }
                    },
                    confirmButton = {
                        StarveilButton(
                            text = stringResource(R.string.ssh_close),
                            onClick = { inputDialogOpen = false },
                            secondary = true,
                            wide = true,
                            shape = StarveilShapes.sshButton,
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun colorSchemeLabel(key: String): String = when (key) {
    "light" -> stringResource(R.string.ssh_color_light)
    "pureblack" -> stringResource(R.string.ssh_color_pureblack)
    else -> stringResource(R.string.ssh_color_dark)
}

@Composable
private fun keybarPresetLabel(preset: KeybarPreset): String = when (preset) {
    KeybarPreset.STANDARD -> stringResource(R.string.ssh_keybar_preset_standard)
    KeybarPreset.TMUX -> stringResource(R.string.ssh_keybar_preset_tmux)
    KeybarPreset.MINIMAL -> stringResource(R.string.ssh_keybar_preset_minimal)
}

@Composable
private fun inputModeLabel(mode: String): String =
    if (mode == "raw") stringResource(R.string.ssh_input_mode_raw)
    else stringResource(R.string.ssh_input_mode_zh)
