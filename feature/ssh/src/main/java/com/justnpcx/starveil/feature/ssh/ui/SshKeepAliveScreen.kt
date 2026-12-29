package com.justnpcx.starveil.feature.ssh.ui

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.navigation.compose.hiltViewModel
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilPillAction
import com.justnpcx.starveil.core.ui.components.StarveilTextAction
import com.justnpcx.starveil.core.ui.theme.ProvideTerminalTheme
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.TerminalColorsAccess
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.prefs.TerminalPrefsStore
import com.justnpcx.starveil.feature.ssh.ui.terminal.TerminalSubpageTopBar

/**
 * Where the keep-alive switches live on this phone. Vendor activities are a
 * list of candidates; a miss falls back to the app-details page and reports it.
 */
internal object SshKeepAliveTargets {

    fun isExemptFromBatteryOptimizations(context: Context): Boolean {
        val power = context.getSystemService(PowerManager::class.java) ?: return false
        return power.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun batteryIntent(context: Context): Intent {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            .setData(Uri.parse("package:${context.packageName}"))
        if (direct.resolveActivity(context.packageManager) != null) return direct
        return Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    }

    fun notificationSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

    fun appDetailsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.parse("package:${context.packageName}"))

    fun autostartIntent(context: Context): Intent = firstAvailable(context, autostartCandidates())

    fun highPowerIntent(context: Context): Intent = firstAvailable(context, highPowerCandidates())

    fun associatedStartIntent(context: Context): Intent =
        firstAvailable(context, associatedStartCandidates())

    fun cardLockIntent(context: Context): Intent = appDetailsIntent(context)

    private fun firstAvailable(context: Context, candidates: List<Pair<String, String>>): Intent {
        for ((pkg, cls) in candidates) {
            val intent = Intent().setComponent(ComponentName(pkg, cls))
            if (intent.resolveActivity(context.packageManager) != null) return intent
        }
        return appDetailsIntent(context)
    }

    internal fun autostartCandidates(): List<Pair<String, String>> = when (manufacturer()) {
        "vivo", "iqoo" -> listOf(
            "com.vivo.permissionmanager" to
                "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
            "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager",
        )
        "xiaomi", "redmi", "poco" -> listOf(
            "com.miui.securitycenter" to
                "com.miui.permcenter.autostart.AutoStartManagementActivity",
        )
        else -> emptyList()
    }

    internal fun highPowerCandidates(): List<Pair<String, String>> = when (manufacturer()) {
        "vivo", "iqoo" -> listOf(
            "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.BgPowerManagerActivity",
            "com.vivo.settings" to "com.vivo.settings.applications.BgPowerManagerActivity",
        )
        else -> emptyList()
    }

    internal fun associatedStartCandidates(): List<Pair<String, String>> = when (manufacturer()) {
        "vivo", "iqoo" -> listOf(
            "com.vivo.permissionmanager" to
                "com.vivo.permissionmanager.activity.AssociateStartActivity",
        )
        else -> emptyList()
    }

    private fun manufacturer(): String = android.os.Build.MANUFACTURER.orEmpty().lowercase()

    /** Returns false when the vendor page was missing and the app details page opened instead. */
    fun launch(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: ActivityNotFoundException) {
            openFallback(context)
        } catch (e: SecurityException) {
            openFallback(context)
        }
    }

    private fun openFallback(context: Context): Boolean {
        return try {
            context.startActivity(appDetailsIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            false
        } catch (e: ActivityNotFoundException) {
            false
        }
    }
}

@Composable
fun SshKeepAliveRoute(onBack: () -> Unit) {
    val viewModel: TerminalThemeViewModel = hiltViewModel()
    val scheme by viewModel.scheme.collectAsStateWithLifecycle()
    SshKeepAliveScreen(scheme = scheme, onBack = onBack)
}

@Composable
fun SshKeepAliveScreen(
    scheme: String = TerminalPrefsStore.DEFAULT_COLOR,
    onBack: () -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var exempt by remember { mutableStateOf(SshKeepAliveTargets.isExemptFromBatteryOptimizations(context)) }
    var notifications by remember {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }
    var fallbackNotice by remember { mutableStateOf(false) }

    fun refresh() {
        exempt = SshKeepAliveTargets.isExemptFromBatteryOptimizations(context)
        notifications = NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    ProvideTerminalTheme(scheme) {
        val colors = TerminalColorsAccess.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.pageBg)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                TerminalSubpageTopBar(
                    title = stringResource(R.string.ssh_placeholder_keepalive_title),
                    onBack = onBack,
                    backTestTag = "ssh-keepalive-back",
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = StarveilSpacing.pageMargin)
                        .padding(bottom = StarveilSpacing.xxl)
                        .testTag("ssh-keepalive-screen"),
                ) {
                    Spacer(modifier = Modifier.height(StarveilSpacing.secondaryTitleToContent))

        // ---- notification permission ----
        StarveilCard(
            shape = StarveilShapes.sshCard,
            modifier = Modifier.testTag("ssh-keepalive-first-card"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(StarveilSpacing.cardInset),
            ) {
                Text(
                    text = if (notifications) {
                        stringResource(R.string.ssh_keepalive_notification_on)
                    } else {
                        stringResource(R.string.ssh_keepalive_notification_off)
                    },
                    style = StarveilType.rowTitle,
                    color = if (notifications) StarveilColors.ok else StarveilColors.errInk,
                    modifier = Modifier.testTag("ssh-keepalive-notification-status"),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StarveilPillAction(
                        text = stringResource(R.string.ssh_keepalive_notification_open),
                        onClick = {
                            SshKeepAliveTargets.launch(
                                context,
                                SshKeepAliveTargets.notificationSettingsIntent(context),
                            )
                        },
                        modifier = Modifier.testTag("ssh-keepalive-notification-open"),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.none))
                    StarveilTextAction(
                        text = stringResource(R.string.ssh_keepalive_recheck),
                        onClick = { refresh() },
                        modifier = Modifier.testTag("ssh-keepalive-notification-recheck"),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(StarveilSpacing.groupGap))
        SshSectionLabel(stringResource(R.string.ssh_keepalive_section_app))
        Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
        StarveilCard(shape = StarveilShapes.sshCard) {
            Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
                Text(
                    text = stringResource(R.string.ssh_keepalive_no_wakelock),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                Text(
                    text = stringResource(R.string.ssh_keepalive_honest_title),
                    style = StarveilType.rowTitle,
                    color = StarveilColors.ink,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                Text(
                    text = stringResource(R.string.ssh_keepalive_honest_body),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                    modifier = Modifier.testTag("ssh-keepalive-honest-body"),
                )
            }
        }

        Spacer(modifier = Modifier.height(StarveilSpacing.groupGap))
        SshSectionLabel(stringResource(R.string.ssh_keepalive_section_vivo))
        Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
        Text(
            text = stringResource(R.string.ssh_keepalive_vivo_intro),
            style = StarveilType.rowSub,
            color = StarveilColors.ink2,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        StarveilCard(shape = StarveilShapes.sshCard) {
            KeepAliveGuideRow(
                title = stringResource(R.string.ssh_keepalive_item_battery),
                subtitle = stringResource(R.string.ssh_keepalive_item_battery_sub),
                status = if (exempt) {
                    stringResource(R.string.ssh_keepalive_status_on)
                } else {
                    stringResource(R.string.ssh_keepalive_status_off)
                },
                statusOk = exempt,
                onOpen = {
                    val ok = SshKeepAliveTargets.launch(
                        context,
                        SshKeepAliveTargets.batteryIntent(context),
                    )
                    if (!ok) fallbackNotice = true
                },
                onRecheck = { refresh() },
                testTag = "ssh-keepalive-battery",
            )
            StarveilDivider(startInset = StarveilSpacing.cardInset)
            KeepAliveGuideRow(
                title = stringResource(R.string.ssh_keepalive_item_high_power),
                subtitle = stringResource(R.string.ssh_keepalive_item_high_power_sub),
                status = stringResource(R.string.ssh_keepalive_status_unknown),
                statusOk = null,
                onOpen = {
                    val ok = SshKeepAliveTargets.launch(
                        context,
                        SshKeepAliveTargets.highPowerIntent(context),
                    )
                    if (!ok) fallbackNotice = true
                },
                onRecheck = { refresh() },
                testTag = "ssh-keepalive-high-power",
            )
            StarveilDivider(startInset = StarveilSpacing.cardInset)
            KeepAliveGuideRow(
                title = stringResource(R.string.ssh_keepalive_item_autostart),
                subtitle = stringResource(R.string.ssh_keepalive_item_autostart_sub),
                status = stringResource(R.string.ssh_keepalive_status_unknown),
                statusOk = null,
                onOpen = {
                    val ok = SshKeepAliveTargets.launch(
                        context,
                        SshKeepAliveTargets.autostartIntent(context),
                    )
                    if (!ok) fallbackNotice = true
                },
                onRecheck = { refresh() },
                testTag = "ssh-keepalive-autostart",
            )
            StarveilDivider(startInset = StarveilSpacing.cardInset)
            KeepAliveGuideRow(
                title = stringResource(R.string.ssh_keepalive_item_associated),
                subtitle = stringResource(R.string.ssh_keepalive_item_associated_sub),
                status = stringResource(R.string.ssh_keepalive_status_unknown),
                statusOk = null,
                onOpen = {
                    val ok = SshKeepAliveTargets.launch(
                        context,
                        SshKeepAliveTargets.associatedStartIntent(context),
                    )
                    if (!ok) fallbackNotice = true
                },
                onRecheck = { refresh() },
                testTag = "ssh-keepalive-associated",
            )
            StarveilDivider(startInset = StarveilSpacing.cardInset)
            KeepAliveGuideRow(
                title = stringResource(R.string.ssh_keepalive_item_card_lock),
                subtitle = stringResource(R.string.ssh_keepalive_item_card_lock_sub),
                status = stringResource(R.string.ssh_keepalive_status_unknown),
                statusOk = null,
                onOpen = {
                    val ok = SshKeepAliveTargets.launch(
                        context,
                        SshKeepAliveTargets.cardLockIntent(context),
                    )
                    if (!ok) fallbackNotice = true
                },
                onRecheck = { refresh() },
                testTag = "ssh-keepalive-card-lock",
            )
        }
        if (fallbackNotice) {
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            Text(
                text = stringResource(R.string.ssh_keepalive_fallback),
                style = StarveilType.footnote,
                color = StarveilColors.errInk,
                modifier = Modifier.testTag("ssh-keepalive-fallback"),
            )
        }

        Spacer(modifier = Modifier.height(StarveilSpacing.groupGap))
        SshSectionLabel(stringResource(R.string.ssh_keepalive_server_title))
        Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
        StarveilCard(shape = StarveilShapes.sshCard) {
            Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
                Text(
                    text = stringResource(R.string.ssh_keepalive_server_body),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                Text(
                    text = stringResource(R.string.ssh_keepalive_lockscreen_title),
                    style = StarveilType.rowTitle,
                    color = StarveilColors.ink,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                Text(
                    text = stringResource(R.string.ssh_keepalive_lockscreen_body),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                    modifier = Modifier.testTag("ssh-keepalive-lockscreen-body"),
                )
            }
        }
                }
            }
        }
    }
}

@Composable
private fun SshSectionLabel(text: String) {
    Text(
        text = text,
        style = androidx.compose.ui.text.TextStyle(
            fontSize = 12.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight(700),
            lineHeight = 16.sp,
        ),
        color = TerminalColorsAccess.current.secondary,
    )
}

@Composable
private fun KeepAliveGuideRow(
    title: String,
    subtitle: String,
    status: String,
    statusOk: Boolean?,
    onOpen: () -> Unit,
    onRecheck: () -> Unit,
    testTag: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.md)
            .testTag(testTag),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = StarveilType.rowTitle,
                color = StarveilColors.ink,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = status,
                style = StarveilType.rowSub,
                color = when (statusOk) {
                    true -> StarveilColors.ok
                    false -> StarveilColors.errInk
                    null -> StarveilColors.ink2
                },
            )
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
        Text(text = subtitle, style = StarveilType.rowSub, color = StarveilColors.ink2)
        Spacer(modifier = Modifier.height(StarveilSpacing.xs))
        Row(verticalAlignment = Alignment.CenterVertically) {
            StarveilPillAction(
                text = stringResource(R.string.ssh_keepalive_open_settings),
                onClick = onOpen,
                modifier = Modifier.testTag("$testTag-open"),
            )
            StarveilTextAction(
                text = stringResource(R.string.ssh_keepalive_recheck),
                onClick = onRecheck,
                modifier = Modifier.testTag("$testTag-recheck"),
            )
        }
    }
}
