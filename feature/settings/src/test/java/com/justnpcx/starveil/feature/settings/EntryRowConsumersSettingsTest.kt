package com.justnpcx.starveil.feature.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.backup.BackupFileStore
import com.justnpcx.starveil.core.data.backup.BackupManager
import com.justnpcx.starveil.core.data.crash.CrashReportingSwitch
import com.justnpcx.starveil.core.data.crypto.LocalApiTokenStore
import com.justnpcx.starveil.core.data.geo.DnsSnapshot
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
import com.justnpcx.starveil.core.kernel.TrafficStats
import com.justnpcx.starveil.core.model.AppRoute
import com.justnpcx.starveil.core.model.KillSwitchMode
import com.justnpcx.starveil.core.model.LeakCheckRecord
import com.justnpcx.starveil.core.model.NodeRegion
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProxyGroup
import com.justnpcx.starveil.core.model.RoutePreset
import com.justnpcx.starveil.core.model.Rule as RoutingRule
import com.justnpcx.starveil.core.model.RuleHit
import com.justnpcx.starveil.core.model.Scene
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * B2: the seven settings-side EntryRow consumers (2 diagnostics rows on
 * RuleTestScreen + 5 settings rows) at 2.0 in English.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EntryRowConsumersSettingsTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.14-b-20261225").apply { mkdirs() }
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

    private fun layoutOf(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.first()
    }

    @Test
    fun `diagnostics hits and dns entry rows render at 2_0`() {
        val hitsTitle = rule.activity.getString(R.string.diagnostics_hits_title)
        val dnsTitle = rule.activity.getString(R.string.settings_dns_log_title)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, 2.0f)) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(horizontal = StarveilSpacing.pageMargin),
                    ) {
                        DiagnosticsSummaryEntryRows(
                            hits = RuleHitsState(
                                hits = listOf(
                                    RuleHit(
                                        ruleText = "DOMAIN-SUFFIX,very-long-example-domain.test",
                                        outbound = "proxy",
                                        count = 12345678L,
                                        lastHitAtMs = 0L,
                                    ),
                                ),
                            ),
                            dnsStats = DnsSnapshot(
                                samples = 123,
                                p50Ms = 91,
                                p95Ms = 530,
                                cacheHitPct = 0,
                                fallbackPct = 0,
                            ),
                            onOpenRuleHits = {},
                            onOpenDnsLog = {},
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        for (title in listOf(hitsTitle, dnsTitle)) {
            val layout = layoutOf(title)
            assertTrue("$title <= 2 lines", layout.lineCount in 1..2)
            assertEquals("$title whole", title.length, layout.getLineEnd(layout.lineCount - 1))
            assertFalse("$title not ellipsized", layout.isLineEllipsized(layout.lineCount - 1))
        }
        capture("entryrow-consumer-ruletest-hits-2.0-en")
        capture("entryrow-consumer-ruletest-dns-2.0-en")
    }

    private fun settingsVm(): SettingsViewModel = SettingsViewModel(
        preferences = B2Prefs(),
        backup = BackupManager(B2Profiles(), B2Groups(), B2Rules(), B2Transaction),
        files = B2Files(),
        crashReporting = B2Crash(),
        updateChecker = UpdateChecker(),
        updateDownloader = B2Downloads(),
        localApiToken = B2Tokens,
        kernel = B2Kernel(),
    )

    @Test
    fun `settings entry rows render at 2_0`() {
        val vm = settingsVm()
        val titles = listOf(
            "language" to rule.activity.getString(R.string.settings_language_title),
            "keepalive" to rule.activity.getString(R.string.keepalive_entry_title),
            "backup-export" to rule.activity.getString(R.string.backup_export),
            "backup-restore" to rule.activity.getString(R.string.backup_restore),
            "privacy" to rule.activity.getString(R.string.settings_privacy_policy_title),
        )
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, 2.0f)) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        SettingsScreen(viewModel = vm)
                    }
                }
            }
        }
        rule.waitForIdle()
        for ((name, title) in titles) {
            rule.onNode(hasScrollAction()).performScrollToNode(hasText(title))
            rule.waitForIdle()
            val layout = layoutOf(title)
            assertTrue("$name title <= 2 lines", layout.lineCount in 1..2)
            assertEquals("$name title whole", title.length, layout.getLineEnd(layout.lineCount - 1))
            assertFalse("$name title not ellipsized", layout.isLineEllipsized(layout.lineCount - 1))
            capture("entryrow-consumer-settings-$name-2.0-en")
        }
    }
}

internal fun notUsedB2(): Nothing = throw NotImplementedError("not used by this test")

internal class B2Kernel : KernelBridge {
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

internal class B2Prefs : PreferencesRepository {
    override val autoReconnect: Flow<Boolean> = flowOf(true)
    override val autoSwitchOnDrop: Flow<Boolean> = flowOf(true)
    override val bypassMainland: Flow<Boolean> = flowOf(false)
    override val routePreset: Flow<RoutePreset> = flowOf(RoutePreset.GLOBAL_PROXY)
    override val blockAds: Flow<Boolean> = flowOf(false)
    override val subscribedRulePacks: Flow<Set<String>> = flowOf(emptySet())
    private val localApi = MutableStateFlow(false)
    override val localApiEnabled: Flow<Boolean> = localApi
    override val dnsMetricsEnabled: Flow<Boolean> = flowOf(true)
    override val killSwitchMode: Flow<KillSwitchMode> = flowOf(KillSwitchMode.OFF)
    override val lastLeakCheck: Flow<LeakCheckRecord> = flowOf(LeakCheckRecord())
    override suspend fun setBypassMainland(enabled: Boolean) = notUsedB2()
    override suspend fun setRoutePreset(preset: RoutePreset) = notUsedB2()
    override suspend fun setBlockAds(enabled: Boolean) = notUsedB2()
    override suspend fun setRulePackSubscribed(id: String, subscribed: Boolean) = notUsedB2()
    override val subscriptionViaProxy: Flow<Boolean> get() = flowOf(false)
    override suspend fun setSubscriptionViaProxy(enabled: Boolean) {}
    override val ruleSetsCheckedAt: Flow<Long> get() = flowOf(0L)
    override suspend fun setRuleSetsCheckedAt(atEpochMs: Long) {}
    override suspend fun setLocalApiEnabled(enabled: Boolean) { localApi.value = enabled }
    override suspend fun setDnsMetricsEnabled(enabled: Boolean) {}
    override suspend fun setAutoReconnect(enabled: Boolean) = notUsedB2()
    override suspend fun setAutoSwitchOnDrop(enabled: Boolean) = notUsedB2()
    override suspend fun setKillSwitchMode(mode: KillSwitchMode) = notUsedB2()
    override suspend fun recordLeakCheck(record: LeakCheckRecord) = notUsedB2()
    override val selectedProfileId: Flow<Long> get() = notUsedB2()
    override val selectedGroupId: Flow<Long> get() = notUsedB2()
    override val connectionTarget: Flow<ConnectionTarget> get() = notUsedB2()
    override val scenes: Flow<List<Scene>> = flowOf(emptyList())
    override suspend fun setScenes(scenes: List<Scene>) = notUsedB2()
    override val manualPresetAt: Flow<Long> = flowOf(0L)
    override suspend fun recordManualPresetChange(atEpochMs: Long) = notUsedB2()
    override val lastHealthProbeAt: Flow<Long> get() = flowOf(0L)
    override suspend fun recordHealthProbe(atEpochMs: Long) = notUsedB2()
    override val subscriptionLastSuccessAt: Flow<Long> get() = notUsedB2()
    override val subscriptionLastFailureAt: Flow<Long> get() = notUsedB2()
    override val subscriptionLastError: Flow<String?> get() = notUsedB2()
    override val perAppRoutes: Flow<Map<String, AppRoute>> = flowOf(emptyMap())
    override suspend fun setSelectedProfileId(id: Long) = notUsedB2()
    override suspend fun setSelectedGroupId(id: Long) = notUsedB2()
    override suspend fun recordSubscriptionSuccess(atEpochMs: Long) = notUsedB2()
    override suspend fun recordSubscriptionFailure(atEpochMs: Long, reason: String) = notUsedB2()
    override suspend fun setPerAppRoutes(routes: Map<String, AppRoute>) = notUsedB2()
}

internal object B2Tokens : LocalApiTokenStore {
    override fun token(): String = "test-token"
    override fun reset(): String = "reset-token"
}

internal object B2Transaction : com.justnpcx.starveil.core.data.backup.RestoreTransaction {
    override suspend fun <T> run(block: suspend () -> T): T = block()
}

internal class B2Files : BackupFileStore {
    override suspend fun write(uri: Uri, bytes: ByteArray) = notUsedB2()
    override suspend fun read(uri: Uri): ByteArray = notUsedB2()
}

internal class B2Profiles : ProfileRepository {
    override fun observeAll(): Flow<List<Profile>> = flowOf(emptyList())
    override fun observeByGroup(groupId: Long): Flow<List<Profile>> = flowOf(emptyList())
    override suspend fun getById(id: Long): Profile? = notUsedB2()
    override suspend fun upsert(profile: Profile): Long = notUsedB2()
    override suspend fun deleteById(id: Long) = notUsedB2()
    override suspend fun deleteByGroup(groupId: Long) = notUsedB2()
    override suspend fun replaceGroupProfiles(groupId: Long, profiles: List<Profile>) = notUsedB2()
}

internal class B2Groups : GroupRepository {
    override fun observeAll(): Flow<List<ProxyGroup>> = flowOf(emptyList())
    override suspend fun getById(id: Long): ProxyGroup? = notUsedB2()
    override suspend fun findBySubscriptionUrl(url: String): ProxyGroup? = notUsedB2()
    override suspend fun findByRegion(region: NodeRegion): ProxyGroup? = notUsedB2()
    override suspend fun upsert(group: ProxyGroup): Long = notUsedB2()
    override suspend fun deleteById(id: Long) = notUsedB2()
    override suspend fun deleteWithProfiles(id: Long, deleteProfiles: Boolean) = notUsedB2()
}

internal class B2Rules : RuleRepository {
    override fun observeAllOrdered(): Flow<List<RoutingRule>> = flowOf(emptyList())
    override suspend fun getById(id: Long): RoutingRule? = notUsedB2()
    override suspend fun upsert(rule: RoutingRule): Long = notUsedB2()
    override suspend fun deleteById(id: Long) = notUsedB2()
}

internal class B2Crash : CrashReportingSwitch {
    override fun isEnabled(): Boolean = false
    override fun setEnabled(enabled: Boolean) {}
}

internal class B2Downloads : UpdateDownloadPort {
    override suspend fun download(info: UpdateInfo): UpdateDownloadPort.Result = notUsedB2()
}
