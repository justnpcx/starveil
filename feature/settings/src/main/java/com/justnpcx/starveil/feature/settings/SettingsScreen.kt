package com.justnpcx.starveil.feature.settings

import com.justnpcx.starveil.core.ui.components.StarveilDialog
import com.justnpcx.starveil.core.ui.components.StarveilSheet

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.ui.components.AddThemeColorDot
import com.justnpcx.starveil.core.ui.components.StarveilRadioRow
import com.justnpcx.starveil.core.ui.components.StarveilTextField
import com.justnpcx.starveil.core.ui.components.ThemeColorDot
import com.justnpcx.starveil.core.ui.components.ThemeDualMiniHome
import com.justnpcx.starveil.core.ui.components.ThemeHueBar
import com.justnpcx.starveil.core.ui.components.ThemeMiniHome
import com.justnpcx.starveil.core.ui.components.ThemePreviewDivider
import com.justnpcx.starveil.core.ui.components.ThemeSatLightPad
import com.justnpcx.starveil.core.ui.components.appearancePalette
import com.justnpcx.starveil.core.ui.components.greyedMiniPalette
import com.justnpcx.starveil.core.ui.components.pureBlackMiniPalette
import com.justnpcx.starveil.core.ui.components.standardDarkMiniPalette
import com.justnpcx.starveil.core.model.KillSwitchMode
import com.justnpcx.starveil.core.model.THEME_SELECTION_CUSTOM
import com.justnpcx.starveil.core.model.ThemeColor
import com.justnpcx.starveil.core.model.ThemeMode
import com.justnpcx.starveil.core.model.ThemeRgb
import com.justnpcx.starveil.core.model.correctThemeColor
import com.justnpcx.starveil.core.model.darkTierColor
import com.justnpcx.starveil.core.model.hslToRgb
import com.justnpcx.starveil.core.model.toHsl
import com.justnpcx.starveil.core.model.LocalApi
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilGroupHeading
import com.justnpcx.starveil.core.ui.components.StarveilEntryRow
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilSegmented
import com.justnpcx.starveil.core.ui.components.StarveilEmptyState
import com.justnpcx.starveil.core.ui.components.StarveilSearchField
import com.justnpcx.starveil.core.ui.components.StarveilSwitch
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.DarkPalette
import com.justnpcx.starveil.core.ui.theme.LightPalette
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.theme.accentColor
import com.justnpcx.starveil.core.ui.theme.toColor
import com.justnpcx.starveil.core.ui.theme.toThemeRgb
import com.justnpcx.starveil.core.ui.theme.withCustomTheme
import com.justnpcx.starveil.core.ui.components.StarveilDialogActions
import com.justnpcx.starveil.core.ui.components.StarveilSnackbarHost
import com.justnpcx.starveil.core.ui.components.StarveilDialogCloseButton
import com.justnpcx.starveil.core.ui.components.StarveilPillAction
import com.justnpcx.starveil.core.ui.util.focusRing
import kotlinx.coroutines.launch

/**
 * Settings — theme, the Kill Switch three-way choice, and the leak self-check.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
    /**
     * Runs the leak self-check. Supplied by :app, which owns the VpnService the
     * check inspects; the default keeps previews and tests platform-free.
     */
    /** Opens the per-app exception list. :app owns the route. */
    onOpenPerApp: () -> Unit = {},
    onOpenKeepAlive: () -> Unit = {},
    /** Opens the live connection table. :app owns the route. */
    /** Opens the per-query DNS log. :app owns the route. */
    /** Opens the privacy policy. :app owns the route. */
    onOpenPrivacy: () -> Unit = {},
    /** Opens the language page. :app owns the route. */
    onOpenLanguage: () -> Unit = {},
    /**
     * Whether this build has a Sentry DSN. A switch that cannot do anything is
     * worse than no switch, so the row is hidden rather than disabled.
     */
    crashReportingAvailable: Boolean = false,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val backupMessage by viewModel.backupMessage.collectAsStateWithLifecycle()
    var tokenVisible by remember { mutableStateOf(false) }
    var editingCustom by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // The version a beta user should quote in a bug report. Read from the
    // installed package rather than duplicated in a string, which is the same
    // reason the kernel version is read from the library.
    val context = LocalContext.current
    val appVersion = remember(context) {
        runCatching {
            val manager = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                manager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                manager.getPackageInfo(context.packageName, 0)
            }
            info.versionName
        }.getOrNull()
    }

    var askingForExport by remember { mutableStateOf(false) }
    /** Held between the passphrase dialog and the file picker's result. */
    var exportPassphrase by remember { mutableStateOf<CharArray?>(null) }
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    var confirmingTokenReset by remember { mutableStateOf(false) }
    /** The built bundle, held until the user closes the preview. */

    val createBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val passphrase = exportPassphrase
        exportPassphrase = null
        if (uri != null && passphrase != null) viewModel.export(uri, passphrase)
    }
    val openBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        // The passphrase is asked for after the file, so a mis-tap on the picker
        // does not leave a typed secret sitting in a field.
        if (uri != null) restoreUri = uri
    }

    // Settings has four groups and no search; a long scroll is the one thing
    // this screen could not do. The query matches a group when it appears in
    // any of that group's titles or descriptions — and, deliberately, in a
    // short list of the words people actually type for it ("kill", "vpn",
    // "backup"), because the UI's own label for the Kill Switch is "Block on
    // disconnect" and searching that word should still find it.
    var query by remember { mutableStateOf("") }
    val q = query.trim()
    val matches: (List<String>) -> Boolean = { texts -> settingsMatches(texts, q) }

    val showGeneral = matches(
        listOf(
            stringResource(R.string.settings_group_general),
            stringResource(R.string.settings_language_title),
            stringResource(R.string.language_system),
            stringResource(R.string.language_chinese),
            stringResource(R.string.language_english),
            "language", "locale", "语言",
        ),
    )
    // Read from the platform rather than from our own preference: the system's
    // app-language page changes the same value, and the row has to agree with
    // it. An empty list is "follow the system".
    val appLocales = AppCompatDelegate.getApplicationLocales()
    // The same table the language page ticks with: any "zh" is not
    // simplified, and a traditional user read "简体中文" here for as long as
    // this row guessed by language code.
    val languageValue = when (selectedLanguage(appLocales.get(0)?.toLanguageTag())) {
        AppLanguage.SYSTEM, null -> stringResource(R.string.language_system)
        AppLanguage.CHINESE -> stringResource(R.string.language_chinese)
        AppLanguage.TRADITIONAL -> stringResource(R.string.language_traditional)
        AppLanguage.ENGLISH -> stringResource(R.string.language_english)
    }
    val showAppearance = matches(
        listOf(
            stringResource(R.string.appearance_title),
            stringResource(R.string.appearance_system),
            stringResource(R.string.appearance_light),
            stringResource(R.string.appearance_dark),
            stringResource(R.string.appearance_pure_black),
            stringResource(R.string.appearance_pure_black_desc),
            stringResource(R.string.appearance_theme_color_title),
            "appearance", "theme", "dark", "light", "black", "oled", "colour", "color",
            "主题", "主题色", "颜色", "主題", "主題色", "顏色", "custom", "自定义", "自訂",
        ),
    )
    val showConnection = matches(
        listOf(
            stringResource(R.string.settings_group_connection),
            stringResource(R.string.kill_switch_off),
            stringResource(R.string.kill_switch_off_desc),
            stringResource(R.string.kill_switch_on_disconnect),
            stringResource(R.string.kill_switch_on_disconnect_desc),
            stringResource(R.string.kill_switch_always),
            stringResource(R.string.kill_switch_always_desc),
            stringResource(R.string.kill_switch_system_desc),
            stringResource(R.string.kill_switch_system_link),
            stringResource(R.string.auto_reconnect_title),
            stringResource(R.string.auto_reconnect_desc),
            stringResource(R.string.auto_switch_title),
            stringResource(R.string.auto_switch_desc),
            "kill switch", "kill", "vpn", "reconnect",
        ),
    )
    val showRouting = matches(
        listOf(
            stringResource(R.string.settings_group_routing),
            stringResource(R.string.per_app_entry_title),
            stringResource(R.string.per_app_entry_desc),
            stringResource(R.string.keepalive_entry_title),
            stringResource(R.string.keepalive_entry_desc),
            "per-app", "background", "keep alive",
        ),
    )
    // The diagnostics rows that used to be here are on the diagnostics page now,
    // so they are not in this index either: a search that offers a row which is
    // not on this screen is a search that lies. "DNS" and "diagnostic" therefore
    // match nothing here, deliberately.
    val showBackup = matches(
        listOf(
            stringResource(R.string.backup_title),
            stringResource(R.string.backup_explainer),
            stringResource(R.string.backup_export),
            stringResource(R.string.backup_restore),
            "backup", "export", "restore", "备份", "恢复",
        ),
    )
    val showAdvanced = matches(
        listOf(
            stringResource(R.string.settings_group_advanced),
            stringResource(R.string.settings_local_api_title),
            stringResource(R.string.settings_local_api_desc, LocalApi.address),
            stringResource(R.string.settings_subscription_proxy_title),
            stringResource(R.string.settings_subscription_proxy_desc),
            "advanced", "token", "api", "subscription", "订阅", "高级",
        ),
    )
    // The groups that split off in the I round keep their own keys: searching
    // "DNS" must not light the kill switch, and searching "privacy" must not
    // light the local API.
    val showReconnect = matches(
        listOf(
            stringResource(R.string.settings_group_reconnect),
            stringResource(R.string.auto_reconnect_title),
            stringResource(R.string.auto_reconnect_desc),
            stringResource(R.string.auto_switch_title),
            stringResource(R.string.auto_switch_desc),
            stringResource(R.string.settings_interrupt_title),
            stringResource(R.string.settings_interrupt_desc),
            "reconnect", "auto switch", "重连", "自动切换",
        ),
    )
    val showDns = matches(
        listOf(
            stringResource(R.string.settings_group_dns),
            stringResource(R.string.settings_dns_metrics_title),
            stringResource(R.string.settings_dns_metrics_desc),
            "dns", "sampling", "采样",
        ),
    )
    val showPrivacy = matches(
        listOf(
            stringResource(R.string.settings_group_privacy),
            stringResource(R.string.settings_privacy_policy_title),
            "privacy", "policy", "隐私", "政策",
        ),
    )
    // Crash reporting is its own group: its footnote describes that switch,
    // and hanging it under the privacy-policy row made it read as a
    // description of the policy.
    val showCrash = crashReportingAvailable && matches(
        listOf(
            stringResource(R.string.settings_group_diagnostics),
            stringResource(R.string.crash_reports_title),
            stringResource(R.string.crash_reports_desc),
            "crash", "diagnostics", "崩溃", "诊断",
        ),
    )
    val nothingMatches = q.isNotBlank() &&
        !showGeneral && !showAppearance && !showConnection && !showReconnect &&
        !showDns && !showRouting && !showBackup && !showAdvanced && !showPrivacy &&
        !showCrash

    // The pure-black switch is only meaningful while the dark table is in
    // force; "follow system" can be either, so ask the platform.
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val effectiveDark = when (state.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    // D1: every group's top gap is owned by this column. A group after a
    // footnote sits 16dp below it; a group after a plain card sits 24dp
    // (groupGap). The first group follows the search field's 12dp control
    // stack gap.
    val groupVisible = listOf(
        showAppearance, showGeneral, showConnection, showReconnect, showDns,
        showRouting, showBackup, showAdvanced, showCrash, showPrivacy,
    )
    val groupHasFootnote = listOf(
        false, false, true, true, true, false, true, true, true, false,
    )
    fun groupTopGap(index: Int): Dp {
        var previous = index - 1
        while (previous >= 0 && !groupVisible[previous]) previous--
        return when {
            previous < 0 -> StarveilSpacing.none
            groupHasFootnote[previous] -> StarveilSpacing.lg
            else -> StarveilSpacing.groupGap
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            // Without this the screen clips: on a 1080x2400 display the leak
            // self-check and the version sit below the fold with no way to
            // reach them.
            .verticalScroll(rememberScrollState()),
    ) {
        StarveilSearchField(
            value = query,
            onValueChange = { query = it },
            placeholder = stringResource(R.string.settings_search_hint),
            modifier = Modifier.padding(
                start = StarveilSpacing.pageMargin,
                end = StarveilSpacing.pageMargin,
                top = StarveilSpacing.secondaryTitleToContent,
                bottom = StarveilSpacing.controlStack,
            ).testTag("settings-search"),
        )

        if (nothingMatches) {
            StarveilEmptyState(
                title = stringResource(R.string.settings_search_empty_title),
                body = stringResource(R.string.settings_search_empty_body, q),
                icon = StarveilIcons.Search,
                modifier = Modifier.padding(horizontal = StarveilSpacing.pageMargin),
                action = {
                    StarveilPillAction(
                        text = stringResource(R.string.settings_search_clear),
                        onClick = { query = "" },
                    )
                },
            )
        }

        // ---- Appearance ----------------------------------------------------
        if (showAppearance) {
            Spacer(modifier = Modifier.height(groupTopGap(0)))
            StarveilGroupHeading(
                name = stringResource(R.string.appearance_title),
                countText = "",
                a11y = stringResource(R.string.appearance_title),
                modifier = Modifier.testTag("settings-appearance-label").padding(horizontal = StarveilSpacing.pageMargin),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
            SettingsCard(modifier = Modifier.testTag("settings-appearance-card")) {
                Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
                    val lightPalette = appearancePalette(
                        dark = false,
                        pureBlack = false,
                        selection = state.themeSelection,
                        customHex = state.customThemeColor,
                    )
                    val darkPalette = appearancePalette(
                        dark = true,
                        pureBlack = state.pureBlack,
                        selection = state.themeSelection,
                        customHex = state.customThemeColor,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
                    ) {
                        ModePreviewOption(
                            label = stringResource(R.string.appearance_system),
                            selected = state.themeMode == ThemeMode.SYSTEM,
                            onClick = { viewModel.setThemeMode(ThemeMode.SYSTEM) },
                            modifier = Modifier.weight(1f),
                        ) {
                            ThemeDualMiniHome(
                                light = lightPalette,
                                dark = darkPalette,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        ModePreviewOption(
                            label = stringResource(R.string.appearance_light),
                            selected = state.themeMode == ThemeMode.LIGHT,
                            onClick = { viewModel.setThemeMode(ThemeMode.LIGHT) },
                            modifier = Modifier.weight(1f),
                        ) {
                            ThemeMiniHome(
                                palette = lightPalette,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        ModePreviewOption(
                            label = stringResource(R.string.appearance_dark),
                            selected = state.themeMode == ThemeMode.DARK,
                            onClick = { viewModel.setThemeMode(ThemeMode.DARK) },
                            modifier = Modifier.weight(1f),
                        ) {
                            ThemeMiniHome(
                                palette = darkPalette,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(StarveilSpacing.lg))
                    Text(
                        text = stringResource(R.string.appearance_theme_color_title),
                        style = StarveilType.footnote,
                        color = StarveilColors.ink2,
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        ThemeColor.entries.forEach { color ->
                            ThemeColorDot(
                                face = color.accentColor(effectiveDark),
                                selected = state.themeSelection == color.name,
                                contentDescription = stringResource(color.labelRes()),
                                onClick = { viewModel.setThemeColor(color) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        val customRgb = ThemeRgb.parse(state.customThemeColor)
                        if (customRgb != null) {
                            val corrected = correctThemeColor(customRgb)
                            val face = if (effectiveDark) {
                                darkTierColor(corrected).toColor()
                            } else {
                                corrected.toColor()
                            }
                            ThemeColorDot(
                                face = face,
                                selected = state.themeSelection == THEME_SELECTION_CUSTOM,
                                contentDescription = stringResource(R.string.appearance_theme_custom),
                                onClick = {
                                    state.customThemeColor?.let { viewModel.selectCustomTheme(it) }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        AddThemeColorDot(
                            contentDescription = stringResource(R.string.appearance_theme_custom),
                            onClick = { editingCustom = true },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                StarveilDivider(startInset = StarveilSpacing.cardInset)
                PureBlackRow(
                    title = stringResource(R.string.appearance_pure_black),
                    checked = state.pureBlack,
                    enabled = effectiveDark,
                    selection = state.themeSelection,
                    customHex = state.customThemeColor,
                    onCheckedChange = viewModel::setPureBlack,
                )
                Text(
                    text = stringResource(R.string.appearance_pure_black_desc),
                    style = StarveilType.caption,
                    color = StarveilColors.ink2,
                    modifier = Modifier.padding(
                        start = StarveilSpacing.cardInset,
                        end = StarveilSpacing.cardInset,
                        bottom = StarveilSpacing.md,
                    ),
                )
            }
        }

        // ---- General -------------------------------------------------------
        // The one row here is used twice a year; it sits below the appearance
        // card, which is what people open this page for.
        if (showGeneral) {
            Spacer(modifier = Modifier.height(groupTopGap(1)))
            StarveilGroupHeading(
                name = stringResource(R.string.settings_group_general),
                countText = "",
                a11y = stringResource(R.string.settings_group_general),
                modifier = Modifier.testTag("settings-general-label").padding(horizontal = StarveilSpacing.pageMargin),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
            SettingsCard(modifier = Modifier.testTag("settings-general-card")) {
                StarveilEntryRow(
            height = StarveilSpacing.secondaryRowHeight,
                    title = stringResource(R.string.settings_language_title),
                    value = languageValue,
                    onClick = onOpenLanguage,
                )
            }
        }

        // ---- Connection ----------------------------------------------------
        if (showConnection) {
        Spacer(modifier = Modifier.height(groupTopGap(2)))
        StarveilGroupHeading(
            name = stringResource(R.string.settings_group_connection),
            countText = "",
            a11y = stringResource(R.string.settings_group_connection),
            modifier = Modifier.testTag("settings-connection-label").padding(horizontal = StarveilSpacing.pageMargin),
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
        SettingsCard(modifier = Modifier.testTag("settings-connection-card")) {
            // The card used to start with "Off", which is an answer to a
            // question the card never asked.
            CardHeader(title = stringResource(R.string.kill_switch_title))
            StarveilDivider(startInset = StarveilSpacing.cardInset)
            KillSwitchMode.entries.forEach { mode ->
                StarveilRadioRow(
                    label = stringResource(mode.labelRes()),
                    description = stringResource(mode.descriptionRes()),
                    selected = mode == state.killSwitchMode,
                    onSelect = { viewModel.setKillSwitchMode(mode) },
                    labelStyle = StarveilType.rowTitle,
                )
            }
            // Two locks, and they are not the same lock. The modes above are a
            // config this app enforces, so they end when the process does; the
            // system's always-on VPN survives a crash and a swipe-away. Linking
            // rather than duplicating the switch is deliberate — only the
            // system can turn its own lock on, and pretending otherwise would
            // be a lie.
            StarveilDivider(startInset = StarveilSpacing.cardInset)
            // The link sits on its own line: beside the paragraph it stole the
            // width the sentence needed and broke it in the middle.
            Column(
                modifier = Modifier.padding(
                    start = StarveilSpacing.cardInset,
                    end = StarveilSpacing.cardInset,
                    top = StarveilSpacing.md,
                    bottom = StarveilSpacing.sm,
                ),
            ) {
                Text(
                    text = stringResource(R.string.kill_switch_system_desc),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                StarveilPillAction(
                    text = stringResource(R.string.kill_switch_system_link),
                    onClick = { openSystemVpnSettings(context) },
                )
            }
        }
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            GroupFootnote(
                stringResource(R.string.kill_switch_card_desc),
                modifier = Modifier.testTag("settings-connection-footnote"),
            )
        }

        // ---- Reconnect -----------------------------------------------------
        if (showReconnect) {
        // One card, three switches: the question is "what should the app do
        // when the tunnel falls over", and the Kill Switch card asks a
        // different one.
        Spacer(modifier = Modifier.height(groupTopGap(3)))
        StarveilGroupHeading(
            name = stringResource(R.string.settings_group_reconnect),
            countText = "",
            a11y = stringResource(R.string.settings_group_reconnect),
            modifier = Modifier.testTag("settings-reconnect-label").padding(horizontal = StarveilSpacing.pageMargin),
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
        SettingsCard(modifier = Modifier.testTag("settings-reconnect-card")) {
            SwitchRow(
                title = stringResource(R.string.auto_reconnect_title),
                                checked = state.autoReconnect,
                onCheckedChange = viewModel::setAutoReconnect,
            )
            StarveilDivider(startInset = StarveilSpacing.cardInset)
            SwitchRow(
                title = stringResource(R.string.auto_switch_title),
                                checked = state.autoSwitchOnDrop,
                onCheckedChange = viewModel::setAutoSwitchOnDrop,
            )
            StarveilDivider(startInset = StarveilSpacing.cardInset)
            // Off by default: a switch already rebuilds the tunnel, and letting
            // open sockets finish on the old node is the behaviour people
            // expect unless they are deliberately starting over.
            SwitchRow(
                title = stringResource(R.string.settings_interrupt_title),
                                checked = state.interruptOnNodeSwitch,
                onCheckedChange = viewModel::setInterruptOnNodeSwitch,
            )
        }
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            GroupFootnote(
                stringResource(R.string.settings_group_reconnect_note),
                modifier = Modifier.testTag("settings-reconnect-footnote"),
            )
        }

        // ---- DNS -----------------------------------------------------------
        if (showDns) {
        // A preference, not a diagnostic: it decides whether lookups are
        // timed at all. Moved out of the diagnostics page so that page is
        // about answers, and this one about choices.
        // A single row whose own title is the subject: the caption would
        // only say "DNS" above a row that already says "DNS sampling".
        Spacer(modifier = Modifier.height(groupTopGap(4)))
        SettingsCard {
            SwitchRow(
                title = stringResource(R.string.settings_dns_metrics_title),
                                checked = state.dnsMetricsEnabled,
                onCheckedChange = viewModel::setDnsMetricsEnabled,
            )
        }
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            GroupFootnote(stringResource(R.string.settings_dns_metrics_desc))
        }

        // ---- Background ----------------------------------------------------
        // Per-app routing lives on the rules page, which is where routing
        // lives; this group is only about keeping the tunnel alive.
        if (showRouting) {
        Spacer(modifier = Modifier.height(groupTopGap(5)))
        StarveilGroupHeading(
            name = stringResource(R.string.settings_group_background),
            countText = "",
            a11y = stringResource(R.string.settings_group_background),
            modifier = Modifier.padding(horizontal = StarveilSpacing.pageMargin),
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
        SettingsCard {
            StarveilEntryRow(
            height = StarveilSpacing.secondaryRowHeight,
                title = stringResource(R.string.keepalive_entry_title),
                subtitle = stringResource(R.string.keepalive_entry_desc),
                onClick = onOpenKeepAlive,
            )
        }

        }

        // ---- Backup --------------------------------------------------------
        // The one card whose buttons leave the app: a file out and a file back
        // in. Everything above it is a setting; this is a transfer.
        if (showBackup) {
            // Its own group, with rows rather than a card that repeats its
            // own title: export and restore open a dialog or a file picker,
            // they are not switches inside a settings card.
            Spacer(modifier = Modifier.height(groupTopGap(6)))
            StarveilGroupHeading(
                name = stringResource(R.string.backup_title),
                countText = "",
                a11y = stringResource(R.string.backup_title),
                modifier = Modifier.padding(horizontal = StarveilSpacing.pageMargin),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
            SettingsCard {
                StarveilEntryRow(
            height = StarveilSpacing.secondaryRowHeight,
                    title = stringResource(R.string.backup_export),
                    onClick = { askingForExport = true },
                )
                StarveilDivider(startInset = StarveilSpacing.cardInset)
                StarveilEntryRow(
            height = StarveilSpacing.secondaryRowHeight,
                    title = stringResource(R.string.backup_restore),
                    onClick = { openBackup.launch(arrayOf("application/octet-stream", "*/*")) },
                )
            }
            // The one-line explanation, as the group's footnote rather than
            // a second title inside the card.
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            GroupFootnote(stringResource(R.string.backup_explainer))
        }

        // ---- Advanced ------------------------------------------------------
        // What used to sit at the bottom of the diagnostics group: a switch
        // that changes how the app is driven from outside, not a diagnostic.
        // It stays in Settings because it is a preference; the four rows that
        // answered "what is going on" did not.
        if (showAdvanced) {
            // One group, two cards: how the app reaches the network for a
            // subscription, and how it is driven from outside. The group is
            // "Advanced" — a category — rather than repeating the name of the
            // first row it happens to contain.
            Spacer(modifier = Modifier.height(groupTopGap(7)))
            StarveilGroupHeading(
                name = stringResource(R.string.settings_group_advanced),
                countText = "",
                a11y = stringResource(R.string.settings_group_advanced),
                modifier = Modifier.padding(horizontal = StarveilSpacing.pageMargin),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
            SettingsCard {
                // A preference, not a diagnostic: it changes how the app reaches
                // the network. Off by default — the common subscription is
                // reachable on its own.
                SwitchRow(
                    title = stringResource(R.string.settings_subscription_proxy_title),
                                        checked = state.subscriptionViaProxy,
                    onCheckedChange = viewModel::setSubscriptionViaProxy,
                )
            }

            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            GroupFootnote(stringResource(R.string.settings_subscription_proxy_desc))
            Spacer(modifier = Modifier.height(StarveilSpacing.cardGap))

            SettingsCard {
                SwitchRow(
                    title = stringResource(R.string.settings_local_api_title),
                                        checked = state.localApiEnabled,
                    onCheckedChange = viewModel::setLocalApiEnabled,
                )
                if (state.localApiEnabled) {
                    StarveilDivider(startInset = StarveilSpacing.cardInset)
                    Column(
                        modifier = Modifier.padding(
                            start = StarveilSpacing.cardInset,
                            end = StarveilSpacing.cardInset,
                            top = StarveilSpacing.md,
                            bottom = StarveilSpacing.sm,
                        ),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_local_api_address, LocalApi.address),
                            style = StarveilType.mono,
                            color = StarveilColors.ink2,
                        )
                        Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                        // Masked until asked for: this is a credential, and a
                        // shoulder-surfed token is a working key. Show and
                        // copy are the two things someone actually does.
                        Text(
                            text = if (tokenVisible) {
                                state.apiToken
                            } else {
                                "\u2022".repeat(8)
                            },
                            style = StarveilType.mono,
                            color = StarveilColors.ink2,
                        )
                    }
                    Row(
                        modifier = Modifier.padding(
                            start = StarveilSpacing.cardInset,
                            end = StarveilSpacing.cardInset,
                            bottom = StarveilSpacing.md,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.lg),
                    ) {
                        StarveilPillAction(
                            text = stringResource(
                                if (tokenVisible) R.string.settings_local_api_hide
                                else R.string.settings_local_api_show,
                            ),
                            onClick = { tokenVisible = !tokenVisible },
                        )
                        StarveilPillAction(
                            text = stringResource(R.string.settings_local_api_copy),
                            modifier = Modifier.testTag("settings-local-api-copy"),
                            enabled = state.apiToken.isNotEmpty(),
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
                                    as ClipboardManager
                                clipboard.setPrimaryClip(
                                    ClipData.newPlainText("Starveil local API token", state.apiToken),
                                )
                                scope.launch {
                                    snackbar.currentSnackbarData?.dismiss()
                                    snackbar.showSnackbar(
                                        context.getString(R.string.settings_copied),
                                    )
                                }
                            },
                        )
                        StarveilPillAction(
                            text = stringResource(R.string.settings_local_api_reset),
                            enabled = state.apiToken.isNotEmpty(),
                            onClick = { confirmingTokenReset = true },
                        )
                    }
                }
            }
            // The address is already on the card; the footnote only says what
            // the API is, not where it listens a second time.
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            GroupFootnote(stringResource(R.string.settings_local_api_desc))
        }

        // ---- Crash reports -------------------------------------------------
        if (showCrash) {
            Spacer(modifier = Modifier.height(groupTopGap(8)))
            StarveilGroupHeading(
                name = stringResource(R.string.settings_group_diagnostics),
                countText = "",
                a11y = stringResource(R.string.settings_group_diagnostics),
                modifier = Modifier.padding(horizontal = StarveilSpacing.pageMargin),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
            SettingsCard {
                // The switch the privacy policy promises: "off means nothing
                // is sent" has to be reachable from the page that says it.
                SwitchRow(
                    title = stringResource(R.string.crash_reports_title),
                    checked = state.crashReports,
                    onCheckedChange = viewModel::setCrashReports,
                )
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            GroupFootnote(stringResource(R.string.crash_reports_desc))
        }

        // ---- Privacy -------------------------------------------------------
        if (showPrivacy) {
            // Same rule: one row, and its title is the subject.
            Spacer(modifier = Modifier.height(groupTopGap(9)))
            SettingsCard {
                StarveilEntryRow(
            height = StarveilSpacing.secondaryRowHeight,
                    title = stringResource(R.string.settings_privacy_policy_title),
                    onClick = onOpenPrivacy,
                )
            }
        }

        // The page's own breath above the navigation bar. The bar's height is
        // already reserved by the shell; this is the 12dp the task book asks
        // for on top of it.
        Spacer(modifier = Modifier.height(StarveilSpacing.navContentInset))

        }

        if (askingForExport) {
            PassphraseDialog(
                title = stringResource(R.string.backup_export_title),
                onDismiss = { askingForExport = false },
                onConfirm = { passphrase ->
                    askingForExport = false
                    exportPassphrase = passphrase
                    createBackup.launch(defaultBackupFileName())
                },
            )
        }

        restoreUri?.let { uri ->
            PassphraseDialog(
                title = stringResource(R.string.backup_restore_title),
                onDismiss = { restoreUri = null },
                onConfirm = { passphrase ->
                    restoreUri = null
                    viewModel.restore(uri, passphrase)
                },
            )
        }

        backupMessage?.let { message ->
            StarveilDialog(
                containerColor = StarveilColors.card,
                shape = StarveilShapes.dialog,
                onDismissRequest = viewModel::clearBackupMessage,
                title = { Text(stringResource(R.string.backup_result_title)) },
                text = {
                    Column(
                        modifier = Modifier
                            .heightIn(max = StarveilSpacing.dialogTextMaxHeight)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text(message.text())
                    }
                },
                confirmButton = {
                    StarveilDialogCloseButton(
                        label = stringResource(R.string.per_app_close),
                        onClick = viewModel::clearBackupMessage,
                    )
                },
            )
        }

        if (confirmingTokenReset) {
            StarveilDialog(
                containerColor = StarveilColors.card,
                shape = StarveilShapes.dialog,
                onDismissRequest = { confirmingTokenReset = false },
                title = { Text(stringResource(R.string.settings_local_api_reset_title)) },
                text = {
                    Column(
                        modifier = Modifier
                            .heightIn(max = StarveilSpacing.dialogTextMaxHeight)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text(stringResource(R.string.settings_local_api_reset_body))
                    }
                },
                confirmButton = {
                    StarveilDialogActions(
                        confirmLabel = stringResource(R.string.settings_local_api_reset),
                        onConfirm = {
                            viewModel.resetApiToken()
                            confirmingTokenReset = false
                        },
                        dismissLabel = stringResource(R.string.settings_cancel),
                        onDismiss = { confirmingTokenReset = false },
                        destructive = true,
                    )
                },
            )
        }

        if (editingCustom) {
            CustomThemeSheet(
                initialHex = customInitialHex(state),
                onDismiss = { editingCustom = false },
                onApply = { hex -> viewModel.selectCustomTheme(hex) },
            )
        }
        StarveilSnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = StarveilSpacing.navContentInset)
                .testTag("settings-snackbar"),
        )
    }
    }

/**
 * The passphrase prompt, shared by export and restore.
 *
 * The field is a `String` because that is what a TextField holds; the
 * `CharArray` handed to the caller is wiped once it has been used. The
 * minimum length is not policy theatre: a one-character passphrase on a file
 * that contains every credential is the same as no passphrase at all.
 */
@Composable
private fun PassphraseDialog(
    title: String,
    onDismiss: () -> Unit,
    onConfirm: (CharArray) -> Unit,
) {
    var value by remember { mutableStateOf("") }
    StarveilDialog(
        containerColor = StarveilColors.card,
        shape = StarveilShapes.dialog,
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = StarveilSpacing.dialogTextMaxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = stringResource(R.string.backup_passphrase_hint),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
                StarveilTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = stringResource(R.string.backup_passphrase),
                                        visualTransformation = PasswordVisualTransformation(),
                    supportingText = stringResource(R.string.backup_passphrase_min, MIN_PASSPHRASE),
                )
            }
        },
        confirmButton = {
            StarveilDialogActions(
                confirmLabel = stringResource(R.string.backup_continue),
                onConfirm = { onConfirm(value.toCharArray()) },
                confirmEnabled = value.length >= MIN_PASSPHRASE,
                dismissLabel = stringResource(R.string.per_app_close),
                onDismiss = onDismiss,
            )
        },
    )
}

@Composable
private fun BackupMessage.text(): String = when (this) {
    is BackupMessage.Exported -> stringResource(R.string.backup_exported, bytes)
    is BackupMessage.Restored ->
        stringResource(R.string.backup_restored, profiles, groups, rules)
    BackupMessage.WrongPassphrase -> stringResource(R.string.backup_wrong_passphrase)
    is BackupMessage.Failed -> stringResource(R.string.backup_failed, reason)
}

/** Enough entropy that guessing is not the cheapest attack on the file. */
private const val MIN_PASSPHRASE = 8

/** How often the DNS row re-reads its ring while the screen is open. */

private fun defaultBackupFileName(): String {
    val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
    return "starveil-$stamp.svb"
}

/** A glass card with the page's own side margin. */
@Composable
private fun SettingsCard(
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    StarveilCard(
        modifier = Modifier.padding(horizontal = StarveilSpacing.pageMargin).then(modifier),
        content = content,
    )
}

/**
 * A group's one-line explanation, under its card.
 *
 * The ruling: a switch row has no subtitle; the reason a group exists is
 * stated once, in the small grey line under it, not repeated on every row.
 */
@Composable
private fun GroupFootnote(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = StarveilType.tech,
        color = StarveilColors.ink2,
        modifier = modifier.padding(
            start = StarveilSpacing.pageMargin,
            end = StarveilSpacing.pageMargin,
        ),
    )
}

@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.secondaryRowHeight)
            .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(
                start = StarveilSpacing.cardInset,
                end = StarveilSpacing.md,
            ),
        // One line, one rhythm: a switch row says what it is, and the why is
        // the group's footnote.
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = StarveilType.rowTitle,
                color = if (enabled) StarveilColors.ink else StarveilColors.disabled,
            )
        }
        Spacer(modifier = Modifier.width(StarveilSpacing.md))
        // The whole row is the target, so the switch itself is not one: it
        // would toggle twice.
        StarveilSwitch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}


private fun KillSwitchMode.labelRes(): Int = when (this) {
    KillSwitchMode.OFF -> R.string.kill_switch_off
    KillSwitchMode.BLOCK_ON_DISCONNECT -> R.string.kill_switch_on_disconnect
    KillSwitchMode.ALWAYS_BLOCK -> R.string.kill_switch_always
}

private fun KillSwitchMode.descriptionRes(): Int = when (this) {
    KillSwitchMode.OFF -> R.string.kill_switch_off_desc
    KillSwitchMode.BLOCK_ON_DISCONNECT -> R.string.kill_switch_on_disconnect_desc
    KillSwitchMode.ALWAYS_BLOCK -> R.string.kill_switch_always_desc
}

/**
 * The system screen where "Always-on VPN" and "Block connections without VPN"
 * live.
 *
 * ACTION_VPN_SETTINGS is API 24+ and present on AOSP and vivo. The fallbacks
 * are for a ROM that hides it: a tap that opens the top-level settings is
 * better than a crash, and the string above tells the reader what to look for.
 */
/**
 * Where the project lives. Not secrets and not configuration — the same three
 * addresses anyone reading the About card could type in.
 */

/**
 * Hands a URL to whatever the system uses for links.
 *
 * A device with no browser at all is the one case that can fail, and it fails
 * silently unless it is caught — a link that does nothing is worse than a link
 * that says why.
 */
private fun openSystemVpnSettings(context: Context) {
    val actions = listOf(
        Settings.ACTION_VPN_SETTINGS,
        Settings.ACTION_WIRELESS_SETTINGS,
        Settings.ACTION_SETTINGS,
    )
    for (action in actions) {
        try {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (e: ActivityNotFoundException) {
            // Try the next one.
        }
    }
}

/**
 * A card's own title and one-line explanation.
 *
 * A card that starts with "Off" or with a paragraph of prose is a card the
 * reader has to reverse-engineer; the settings that matter each get a heading.
 */
@Composable
private fun CardHeader(title: String, description: String? = null) {
    Column(
        modifier = Modifier.padding(
            start = StarveilSpacing.cardInset,
            end = StarveilSpacing.cardInset,
            top = StarveilSpacing.md,
            bottom = StarveilSpacing.sm,
        ),
        verticalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
    ) {
        Text(text = title, style = StarveilType.rowTitle, color = StarveilColors.ink)
        if (description != null) {
            Text(text = description, style = StarveilType.rowSub, color = StarveilColors.ink2)
        }
    }
}

/**
 * Whether a group's searchable texts answer [query].
 *
 * The index itself is a list of the group's labels and the words people type
 * for it; this is the matching rule, kept out of the composable so the case,
 * whitespace and empty-query behaviour can be tested without a screen.
 */
internal fun settingsMatches(texts: List<String>, query: String): Boolean {
    val q = query.trim()
    return q.isBlank() || texts.any { it.contains(q, ignoreCase = true) }
}


private fun ThemeColor.labelRes(): Int = when (this) {
    ThemeColor.INK_BLUE -> R.string.theme_color_ink_blue
    ThemeColor.MIST_PURPLE -> R.string.theme_color_mist_purple
    ThemeColor.MOSS_GREEN -> R.string.theme_color_moss_green
    ThemeColor.CLAY -> R.string.theme_color_clay
    ThemeColor.GRAPHITE -> R.string.theme_color_graphite
}

/** The colour the custom sheet opens with: stored custom, else the active preset's light value. */
private fun customInitialHex(state: SettingsUiState): String {
    val stored = state.customThemeColor?.let { ThemeRgb.parse(it) }
    if (stored != null) return stored.toHex()
    return state.themeColor.accentColor(dark = false).toThemeRgb().toHex()
}

@Composable
private fun ModePreviewOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    preview: @Composable () -> Unit,
) {
    val isSelected = selected
    Column(
        modifier = modifier
            .clip(StarveilShapes.field)
            .focusRing(StarveilSpacing.focusRingRadiusTile, StarveilColors.accent)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = label
                this.selected = isSelected
            }
            .padding(StarveilSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(StarveilSpacing.themePreviewHeight)
                .clip(StarveilShapes.field)
                .then(
                    if (selected) {
                        Modifier.border(
                            StarveilSpacing.themeModeRing,
                            StarveilColors.accent,
                            StarveilShapes.field,
                        )
                    } else {
                        Modifier
                    },
                ),
        ) {
            preview()
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(StarveilSpacing.xs)
                        .size(StarveilSpacing.themeCheckBed)
                        .clip(CircleShape)
                        .background(StarveilColors.accentSolid),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = StarveilIcons.Check,
                        contentDescription = null,
                        tint = StarveilColors.onAccent,
                        modifier = Modifier.size(StarveilSpacing.themeCheckSize),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.xs))
        Text(
            text = label,
            style = StarveilType.rowSub,
            color = if (selected) StarveilColors.selInk else StarveilColors.ink2,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}

@Composable
internal fun PureBlackRow(
    title: String,
    checked: Boolean,
    enabled: Boolean,
    selection: String,
    customHex: String?,
    onCheckedChange: (Boolean) -> Unit,
) {
    val standard = standardDarkMiniPalette(selection, customHex)
    val black = pureBlackMiniPalette(selection, customHex)
    val standardPreview = if (enabled) standard else greyedMiniPalette(standard)
    val blackPreview = if (enabled) black else greyedMiniPalette(black)
    val largeFont = LocalDensity.current.fontScale >= 1.5f
    val standardLabel = stringResource(R.string.appearance_mode_standard_dark)
    val blackLabel = stringResource(R.string.appearance_mode_pure_black)
    val rowModifier = Modifier
        .fillMaxWidth()
        .heightIn(min = StarveilSpacing.secondaryRowHeight)
        .padding(
            start = StarveilSpacing.cardInset,
            end = StarveilSpacing.cardInset,
            top = StarveilSpacing.sm,
            bottom = StarveilSpacing.sm,
        )
    if (largeFont) {
        // R-07: at fontScale >= 1.5 the 84dp columns leave no room for the
        // label ("Standa/rd dark"). Title takes the full row; the two options
        // split the row and keep their full labels (wrap only at words).
        Column(modifier = rowModifier) {
            Text(
                text = title,
                style = StarveilType.rowTitle,
                color = if (enabled) StarveilColors.ink else StarveilColors.disabled,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
            ) {
                PureBlackOptionPreview(
                    palette = standardPreview,
                    label = standardLabel,
                    selected = !checked,
                    enabled = enabled,
                    onClick = { onCheckedChange(false) },
                    modifier = Modifier.weight(1f),
                    largeFont = true,
                )
                PureBlackOptionPreview(
                    palette = blackPreview,
                    label = blackLabel,
                    selected = checked,
                    enabled = enabled,
                    onClick = { onCheckedChange(true) },
                    modifier = Modifier.weight(1f),
                    largeFont = true,
                )
            }
        }
    } else {
        Row(
            modifier = rowModifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = StarveilType.rowTitle,
                color = if (enabled) StarveilColors.ink else StarveilColors.disabled,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
            Row(
                modifier = Modifier.selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
            ) {
                PureBlackOptionPreview(
                    palette = standardPreview,
                    label = standardLabel,
                    selected = !checked,
                    enabled = enabled,
                    onClick = { onCheckedChange(false) },
                )
                PureBlackOptionPreview(
                    palette = blackPreview,
                    label = blackLabel,
                    selected = checked,
                    enabled = enabled,
                    onClick = { onCheckedChange(true) },
                )
            }
        }
    }
}

@Composable
private fun PureBlackOptionPreview(
    palette: com.justnpcx.starveil.core.ui.theme.StarveilPalette,
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    largeFont: Boolean = false,
) {
    val description = label
    val isSelected = selected
    val ringColor = when {
        selected && enabled -> StarveilColors.accent
        selected -> StarveilColors.disabled
        else -> StarveilColors.line
    }
    val columnModifier = if (largeFont) {
        modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.touchTarget)
    } else {
        modifier
            .width(StarveilSpacing.themeOptionColumnWidth)
            .heightIn(min = StarveilSpacing.touchTarget)
    }
    Column(
        modifier = columnModifier
            .focusRing(StarveilSpacing.focusRingRadiusTile, StarveilColors.accent)
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics {
                this.contentDescription = description
                this.selected = isSelected
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(StarveilSpacing.themePreviewSmallWidth, StarveilSpacing.themePreviewSmallHeight)
                .clip(StarveilShapes.field)
                .border(
                    if (selected) StarveilSpacing.themeModeRing else StarveilSpacing.hairline,
                    ringColor,
                    StarveilShapes.field,
                ),
        ) {
            ThemeMiniHome(
                palette = palette,
                modifier = Modifier.fillMaxSize(),
                height = StarveilSpacing.themePreviewSmallHeight,
            )
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(StarveilSpacing.xxs)
                        .size(StarveilSpacing.themeModeBadge)
                        .clip(CircleShape)
                        .background(if (enabled) StarveilColors.accentSolid else StarveilColors.disabled),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = StarveilIcons.Check,
                        contentDescription = null,
                        tint = StarveilColors.onAccent,
                        modifier = Modifier.size(StarveilSpacing.themeCheckSize),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
        Text(
            text = label,
            style = StarveilType.rowSub,
            color = if (enabled) StarveilColors.ink2 else StarveilColors.disabled,
            textAlign = TextAlign.Center,
            maxLines = if (largeFont) Int.MAX_VALUE else 3,
            overflow = if (largeFont) TextOverflow.Clip else TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.themeModeLabelHeight)
                .clearAndSetSemantics {},
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomThemeSheet(
    initialHex: String,
    onDismiss: () -> Unit,
    onApply: (String) -> Unit,
) {
    val initialRgb = ThemeRgb.parse(initialHex) ?: ThemeRgb(120, 104, 164)
    val initialHsl = initialRgb.toHsl()
    var rawHex by remember { mutableStateOf(initialRgb.toHex()) }
    var hue by remember { mutableStateOf(initialHsl.h) }
    var saturation by remember { mutableStateOf(initialHsl.s.coerceIn(0.0, 0.5)) }
    var lightness by remember { mutableStateOf(initialHsl.l.coerceIn(0.0, 1.0)) }
    var invalid by remember { mutableStateOf(false) }
    // Preview only: dragging or typing never persists. The stored theme stays
    // untouched until Apply, and closing/cancelling simply drops this state.
    var previewRgb by remember { mutableStateOf(correctThemeColor(initialRgb)) }
    val parsed = ThemeRgb.parse(rawHex)
    val shownEffective = parsed?.let { correctThemeColor(it) } ?: previewRgb
    val lightPalette = remember(shownEffective) {
        LightPalette.withCustomTheme(shownEffective.toColor())
    }
    val darkPalette = remember(shownEffective) {
        DarkPalette.withCustomTheme(shownEffective.toColor())
    }
    val applyHsl: (Double, Double, Double) -> Unit = { h, s, l ->
        val rgb = hslToRgb(h, s.coerceIn(0.0, 0.5), l.coerceIn(0.0, 1.0))
        rawHex = rgb.toHex()
        invalid = false
        previewRgb = correctThemeColor(rgb)
    }
    StarveilSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sheet,
    ) {
        Column(
            modifier = Modifier
                .testTag("sheet-theme-custom")
                .fillMaxWidth()
                .fillMaxHeight(0.94f)
                .imePadding()
                .navigationBarsPadding()
        ) {
            Text(
                text = stringResource(R.string.appearance_theme_custom_title),
                style = StarveilType.dialogTitle,
                color = StarveilColors.ink,
                modifier = Modifier.padding(
                    start = StarveilSpacing.pageMargin,
                    end = StarveilSpacing.pageMargin,
                    top = StarveilSpacing.xl,
                    bottom = StarveilSpacing.md,
                ),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = StarveilSpacing.pageMargin),
            ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(StarveilSpacing.themePreviewLargeHeight),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    ThemeMiniHome(
                        palette = lightPalette,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = StarveilSpacing.sm),
                        height = StarveilSpacing.themePreviewLargeHeight,
                    )
                }
                ThemePreviewDivider(modifier = Modifier.fillMaxHeight())
                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    ThemeMiniHome(
                        palette = darkPalette,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = StarveilSpacing.sm),
                        height = StarveilSpacing.themePreviewLargeHeight,
                    )
                }
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.lg))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.md),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.appearance_theme_hex_label),
                        style = StarveilType.tech,
                        color = StarveilColors.ink2,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = StarveilSpacing.inputFieldHeight)
                            .clip(StarveilShapes.input)
                            .background(StarveilColors.fieldBg)
                            .border(
                                StarveilSpacing.hairline,
                                if (invalid) StarveilColors.err else StarveilColors.line,
                                StarveilShapes.input,
                            )
                            .padding(horizontal = StarveilSpacing.cardInset),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        BasicTextField(
                            value = rawHex,
                            onValueChange = { input ->
                                rawHex = input
                                val rgb = ThemeRgb.parse(input)
                                if (rgb == null) {
                                    invalid = true
                                } else {
                                    invalid = false
                                    val corrected = correctThemeColor(rgb)
                                    val hsl = rgb.toHsl()
                                    hue = hsl.h
                                    saturation = hsl.s.coerceIn(0.0, 0.5)
                                    lightness = hsl.l.coerceIn(0.0, 1.0)
                                    previewRgb = corrected
                                }
                            },
                            singleLine = true,
                            textStyle = StarveilType.mono.copy(color = StarveilColors.ink),
                            cursorBrush = SolidColor(StarveilColors.accent),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.appearance_theme_effective),
                        style = StarveilType.tech,
                        color = StarveilColors.ink2,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = StarveilSpacing.touchTarget),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            text = shownEffective.toHex(),
                            style = StarveilType.mono,
                            color = StarveilColors.ink,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(StarveilSpacing.hairline)
                            .background(StarveilColors.line),
                    )
                }
            }
            if (invalid) {
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                Text(
                    text = stringResource(R.string.appearance_theme_hex_invalid),
                    style = StarveilType.footnote,
                    color = StarveilColors.err,
                )
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.lg))
            ThemeHueBar(
                hue = hue,
                onHueChange = { h ->
                    hue = h
                    applyHsl(h, saturation, lightness)
                },
                contentDescription = stringResource(R.string.appearance_theme_hue),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.lg))
            ThemeSatLightPad(
                hue = hue,
                saturation = saturation,
                lightness = lightness,
                onSatLightChange = { s, l ->
                    saturation = s
                    lightness = l
                    applyHsl(hue, s, l)
                },
                saturationDescription = stringResource(R.string.appearance_theme_saturation),
                lightnessDescription = stringResource(R.string.appearance_theme_lightness),
            )
            }
            StarveilDialogActions(
                modifier = Modifier.padding(
                    start = StarveilSpacing.pageMargin,
                    end = StarveilSpacing.pageMargin,
                    top = StarveilSpacing.md,
                    bottom = StarveilSpacing.lg,
                ),
                confirmLabel = stringResource(R.string.appearance_theme_apply),
                onConfirm = {
                    onApply(shownEffective.toHex())
                    onDismiss()
                },
                confirmEnabled = !invalid,
                dismissLabel = stringResource(R.string.settings_cancel),
                onDismiss = onDismiss,
            )
        }
    }
}
