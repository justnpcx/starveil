package com.justnpcx.starveil.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.backup.BackupFileStore
import com.justnpcx.starveil.core.data.backup.BackupManager
import com.justnpcx.starveil.core.data.backup.RestoreTransaction
import com.justnpcx.starveil.core.data.crash.CrashReportingSwitch
import com.justnpcx.starveil.core.data.crypto.LocalApiTokenStore
import com.justnpcx.starveil.core.data.preferences.ConnectionTarget
import com.justnpcx.starveil.core.data.preferences.PreferencesRepository
import com.justnpcx.starveil.core.data.repository.GroupRepository
import com.justnpcx.starveil.core.data.repository.ProfileRepository
import com.justnpcx.starveil.core.data.repository.RuleRepository
import com.justnpcx.starveil.core.data.update.UpdateChecker
import com.justnpcx.starveil.core.data.update.UpdateDownloadPort
import com.justnpcx.starveil.core.data.update.UpdateInfo
import com.justnpcx.starveil.core.kernel.KernelBridge
import com.justnpcx.starveil.core.kernel.KernelConnection
import com.justnpcx.starveil.core.kernel.KernelLogLine
import com.justnpcx.starveil.core.kernel.KernelState
import com.justnpcx.starveil.core.kernel.LogStream
import com.justnpcx.starveil.core.kernel.TrafficStats
import com.justnpcx.starveil.core.model.AppLogLevel
import com.justnpcx.starveil.core.model.AppLogLine
import com.justnpcx.starveil.core.model.AppRoute
import com.justnpcx.starveil.core.model.KillSwitchMode
import com.justnpcx.starveil.core.model.LeakCheckRecord
import com.justnpcx.starveil.core.model.NodeRegion
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProxyGroup
import com.justnpcx.starveil.core.model.RoutePreset
import com.justnpcx.starveil.core.model.Rule as RoutingRule
import com.justnpcx.starveil.core.model.Scene
import com.justnpcx.starveil.core.model.SubscriptionUserInfo
import com.justnpcx.starveil.core.ui.components.StarveilPillAction
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.logs.LogsScreen
import com.justnpcx.starveil.feature.logs.LogsViewModel
import com.justnpcx.starveil.feature.settings.KeepAliveScreen
import com.justnpcx.starveil.feature.settings.LanguageScreen
import com.justnpcx.starveil.feature.settings.PrivacyScreen
import com.justnpcx.starveil.feature.settings.SettingsViewModel
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A (z45①): the shared shell bar is 52dp on secondary pages and stays 56dp on
 * the four tabs; every app-framed secondary page starts its first element
 * 12dp below the title slot at 1.0/2.0, and the large-font two-row bar
 * measures its action row bottom to the first element as 12.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    sdk = [34],
    qualifiers = "en-rUS-w360dp-h800dp-xxhdpi",
    application = android.app.Application::class,
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SecondaryScaffoldAppTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/evidence/1.0.15").apply { mkdirs() }
    }

    private fun capture(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun gap(message: String, actual: Float) {
        assertEquals(message, 12f, actual, 1f)
    }

    private fun settingsVm(): SettingsViewModel = SettingsViewModel(
        preferences = AppPrefs(),
        backup = BackupManager(AppProfiles(), AppGroups(), AppRules(), AppTransaction),
        files = AppFiles(),
        crashReporting = AppCrash(),
        updateChecker = UpdateChecker(),
        updateDownloader = AppDownloads(),
        localApiToken = AppTokens,
        kernel = AppKernel(),
    )

    @Test
    fun `shell bar is 52 on secondary pages and 56 on top-level tabs`() {
        var topLevel by mutableIntStateOf(0)
        var scale by mutableFloatStateOf(1f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg),
                    ) {
                        if (topLevel == 0) {
                            StarveilTopBar(
                                title = "About",
                                topLevelTitle = false,
                                showBack = true,
                                onBack = {},
                                actions = null,
                            )
                        } else {
                            StarveilTopBar(
                                title = "Rules",
                                topLevelTitle = true,
                                showBack = false,
                                onBack = {},
                                actions = null,
                            )
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        val secondary = rule.onNodeWithTag("topbar").getUnclippedBoundsInRoot()
        assertEquals(
            "secondary bar height",
            StarveilSpacing.secondaryTopBarHeight.value,
            (secondary.bottom - secondary.top).value,
            0.5f,
        )
        topLevel = 1
        rule.waitForIdle()
        val top = rule.onNodeWithTag("topbar").getUnclippedBoundsInRoot()
        assertEquals(
            "top-level bar height stays 56",
            StarveilSpacing.topBarHeight.value,
            (top.bottom - top.top).value,
            0.5f,
        )
        // Secondary 52dp, top-level 56dp: the split token does not shrink 56.
        assertEquals(52f, StarveilSpacing.secondaryTopBarHeight.value)
        assertEquals(56f, StarveilSpacing.topBarHeight.value)
    }

    @Test
    fun `large font two-row secondary bar measures action row bottom to first element as 12`() {
        val lines = listOf(
            AppLogLine(AppLogLevel.INFO, "kernel", "kernel started", 2_000L, seq = 2L),
        )
        val logsVm = LogsViewModel(
            object : LogStream {
                override val lines = flowOf(lines)
            },
        )
        var scale by mutableFloatStateOf(1.0f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg),
                    ) {
                        StarveilTopBar(
                            title = "Logs",
                            topLevelTitle = false,
                            showBack = true,
                            onBack = {},
                            actions = {
                                StarveilPillAction(text = "Copy", onClick = {})
                            },
                        )
                        LogsScreen(viewModel = logsVm)
                    }
                }
            }
        }
        for ((value, label) in listOf(1.5f to "1.5", 2f to "2.0")) {
            scale = value
            rule.waitForIdle()
            val actions = rule.onNodeWithTag("topbar-actions").getUnclippedBoundsInRoot()
            val search = rule.onNodeWithTag("logs-search").getUnclippedBoundsInRoot()
            gap("action row bottom→search at $label", (search.top - actions.bottom).value)
            capture("a-logs-actions-$label-en-light")
        }
    }

    @Test
    fun `app-framed secondary pages start 12dp below the title slot at 1_0 and 2_0`() {
        val settings = settingsVm()
        var page by mutableIntStateOf(0)
        var scale by mutableFloatStateOf(1f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(StarveilSpacing.secondaryTopBarHeight)
                                .testTag("title-slot"),
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            when (page) {
                                0 -> AboutScreen(onOpenPrivacy = {}, viewModel = settings)
                                1 -> LanguageScreen()
                                2 -> PrivacyScreen()
                                else -> KeepAliveScreen()
                            }
                        }
                    }
                }
            }
        }
        val fixtures = listOf(
            Triple(0, "about", "about-brand"),
            Triple(1, "language", "language-card"),
            Triple(2, "privacy", "privacy-intro"),
            Triple(3, "keepalive", "keepalive-intro"),
        )
        for ((index, route, tag) in fixtures) {
            page = index
            for ((value, label) in listOf(1f to "1.0", 2f to "2.0")) {
                scale = value
                rule.waitForIdle()
                val title = rule.onNodeWithTag("title-slot").getUnclippedBoundsInRoot()
                val first = rule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
                gap("$route title→first at $label", (first.top - title.bottom).value)
                capture("a-$route-$label-en-light")
                capture("rescan-scaffold-$route-$label-en-light")
            }
        }
    }
}

private fun appNotUsed(): Nothing = error("not used by this test")

internal class AppPrefs : PreferencesRepository {
    override val autoReconnect: Flow<Boolean> = flowOf(true)
    override val autoSwitchOnDrop: Flow<Boolean> = flowOf(true)
    override val bypassMainland: Flow<Boolean> = flowOf(false)
    override val routePreset: Flow<RoutePreset> = flowOf(RoutePreset.GLOBAL_PROXY)
    override val blockAds: Flow<Boolean> = flowOf(false)
    override val subscribedRulePacks: Flow<Set<String>> = flowOf(emptySet())
    override val localApiEnabled: Flow<Boolean> = flowOf(false)
    override val dnsMetricsEnabled: Flow<Boolean> = flowOf(true)
    override val killSwitchMode: Flow<KillSwitchMode> = flowOf(KillSwitchMode.OFF)
    override val lastLeakCheck: Flow<LeakCheckRecord> = flowOf(LeakCheckRecord())
    override val subscriptionViaProxy: Flow<Boolean> = flowOf(false)
    override val ruleSetsCheckedAt: Flow<Long> = flowOf(0L)
    override val selectedProfileId: Flow<Long> = flowOf(0L)
    override val selectedGroupId: Flow<Long> = flowOf(0L)
    override val connectionTarget: Flow<ConnectionTarget> = flowOf(ConnectionTarget.None)
    override val scenes: Flow<List<Scene>> = flowOf(emptyList())
    override val manualPresetAt: Flow<Long> = flowOf(0L)
    override val lastHealthProbeAt: Flow<Long> = flowOf(0L)
    override val subscriptionLastSuccessAt: Flow<Long> = flowOf(0L)
    override val subscriptionLastFailureAt: Flow<Long> = flowOf(0L)
    override val subscriptionLastError: Flow<String?> = flowOf(null)
    override val perAppRoutes: Flow<Map<String, AppRoute>> = flowOf(emptyMap())
    override val subscriptionUsage: Flow<Map<Long, SubscriptionUserInfo>> = flowOf(emptyMap())
    override suspend fun setBypassMainland(enabled: Boolean) = Unit
    override suspend fun setRoutePreset(preset: RoutePreset) = Unit
    override suspend fun setBlockAds(enabled: Boolean) = Unit
    override suspend fun setRulePackSubscribed(id: String, subscribed: Boolean) = Unit
    override suspend fun setSubscriptionViaProxy(enabled: Boolean) = Unit
    override suspend fun setRuleSetsCheckedAt(atEpochMs: Long) = Unit
    override suspend fun setLocalApiEnabled(enabled: Boolean) = Unit
    override suspend fun setDnsMetricsEnabled(enabled: Boolean) = Unit
    override suspend fun setAutoReconnect(enabled: Boolean) = Unit
    override suspend fun setAutoSwitchOnDrop(enabled: Boolean) = Unit
    override suspend fun setKillSwitchMode(mode: KillSwitchMode) = Unit
    override suspend fun recordLeakCheck(record: LeakCheckRecord) = Unit
    override suspend fun setScenes(scenes: List<Scene>) = Unit
    override suspend fun recordManualPresetChange(atEpochMs: Long) = Unit
    override suspend fun recordHealthProbe(atEpochMs: Long) = Unit
    override suspend fun setSelectedProfileId(id: Long) = Unit
    override suspend fun setSelectedGroupId(id: Long) = Unit
    override suspend fun recordSubscriptionSuccess(atEpochMs: Long) = Unit
    override suspend fun recordSubscriptionFailure(atEpochMs: Long, reason: String) = Unit
    override suspend fun setPerAppRoutes(routes: Map<String, AppRoute>) = Unit
    override suspend fun setSubscriptionUsage(groupId: Long, info: SubscriptionUserInfo?) = Unit
}

internal class AppKernel : KernelBridge {
    override suspend fun closeConnection(id: String): Result<Unit> = Result.success(Unit)
    override suspend fun closeConnections(): Result<Unit> = Result.success(Unit)
    override val state: StateFlow<KernelState> = MutableStateFlow(KernelState.Stopped)
    override val logs: SharedFlow<KernelLogLine> = MutableSharedFlow()
    override val connections: SharedFlow<KernelConnection> = MutableSharedFlow()
    override suspend fun start(config: String): Result<Unit> = Result.success(Unit)
    override suspend fun stop(): Result<Unit> = Result.success(Unit)
    override val blocking: StateFlow<Boolean> = MutableStateFlow(false)
    override suspend fun block(locks: List<com.justnpcx.starveil.core.model.SiteLock>): Result<Unit> =
        Result.success(Unit)
    override suspend fun queryStats(): TrafficStats = TrafficStats()
    override suspend fun version(): String = ""
}

internal object AppTokens : LocalApiTokenStore {
    override fun token(): String = "test-token"
    override fun reset(): String = "reset-token"
}

internal object AppTransaction : RestoreTransaction {
    override suspend fun <T> run(block: suspend () -> T): T = block()
}

internal class AppFiles : BackupFileStore {
    override suspend fun write(uri: Uri, bytes: ByteArray) = appNotUsed()
    override suspend fun read(uri: Uri): ByteArray = appNotUsed()
}

internal class AppProfiles : ProfileRepository {
    override fun observeAll(): Flow<List<Profile>> = flowOf(emptyList())
    override fun observeByGroup(groupId: Long): Flow<List<Profile>> = flowOf(emptyList())
    override suspend fun getById(id: Long): Profile? = null
    override suspend fun upsert(profile: Profile): Long = profile.id
    override suspend fun deleteById(id: Long) = Unit
    override suspend fun deleteByGroup(groupId: Long) = Unit
    override suspend fun replaceGroupProfiles(groupId: Long, profiles: List<Profile>) = Unit
}

private class AppGroups : GroupRepository {
    override fun observeAll(): Flow<List<ProxyGroup>> = flowOf(emptyList())
    override suspend fun getById(id: Long): ProxyGroup? = null
    override suspend fun findBySubscriptionUrl(url: String): ProxyGroup? = null
    override suspend fun findByRegion(region: NodeRegion): ProxyGroup? = null
    override suspend fun upsert(group: ProxyGroup): Long = group.id
    override suspend fun deleteById(id: Long) = Unit
    override suspend fun deleteWithProfiles(id: Long, deleteProfiles: Boolean) = Unit
}

internal class AppRules : RuleRepository {
    override fun observeAllOrdered(): Flow<List<RoutingRule>> = flowOf(emptyList())
    override suspend fun getById(id: Long): RoutingRule? = null
    override suspend fun upsert(rule: RoutingRule): Long = rule.id
    override suspend fun deleteById(id: Long) = Unit
}

internal class AppCrash : CrashReportingSwitch {
    override fun isEnabled(): Boolean = false
    override fun setEnabled(enabled: Boolean) = Unit
}

internal class AppDownloads : UpdateDownloadPort {
    override suspend fun download(info: UpdateInfo): UpdateDownloadPort.Result =
        UpdateDownloadPort.Result.Failed(com.justnpcx.starveil.core.data.update.UpdateFailure.Network)
}
