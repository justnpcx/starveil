package com.justnpcx.starveil.feature.dashboard

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.AvailabilityBand
import com.justnpcx.starveil.core.model.LatencySample
import com.justnpcx.starveil.core.model.NodeHealth
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.SubscriptionUserInfo
import com.justnpcx.starveil.core.ui.components.ConnectionCore
import com.justnpcx.starveil.core.ui.components.ConnectionCoreGeometry
import com.justnpcx.starveil.core.ui.components.ConnectionState
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled
import java.io.File
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Z7 home: ring core + one sunken data panel. Baselines live in
 * `docs/ui-baselines/z7/home/`.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeZ7Test {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun utc() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    private val baselineDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set; the root build sets it for every Test task")
        File(root, "docs/ui-baselines/z7/home").apply { mkdirs() }
    }

    private val now = 1_700_000_000_000L

    private fun health(ms: Long?, band: AvailabilityBand = AvailabilityBand.GOOD) = NodeHealth(
        samples = if (ms == null) listOf(LatencySample(now, -1L)) else emptyList(),
        emaMs = ms,
        availabilityPct = if (band == AvailabilityBand.GOOD) 100f else 80f,
        band = band,
        collecting = false,
    )

    private val health317 = health(317L)
    private val health185 = health(185L)
    private val health500 = health(500L)
    private val health1988 = health(1988L)
    private val healthUnreliable200 = health(200L, AvailabilityBand.POOR)
    private val healthTimeout = health(null, AvailabilityBand.POOR)

    private fun nodeProfile(id: Long, name: String, type: ProfileType = ProfileType.VLESS) = Profile(
        id = id,
        name = name,
        type = type,
        server = "node$id.example",
        port = 443,
        country = "JP",
    )

    private val history14m = RecentNodeUi(
        profile = nodeProfile(11, "Osaka-02"),
        health = health(142L),
        atEpochMs = now - 14 * 60_000L,
        subscriptionName = "My Subscription",
    )
    private val historyFallback = RecentNodeUi(
        profile = nodeProfile(12, "Seoul-Edge-01", ProfileType.VMESS),
        health = health(500L),
        atEpochMs = 0L,
        subscriptionName = "My Subscription",
    )
    private val historyLongSub = RecentNodeUi(
        profile = nodeProfile(13, "Ultra-Long-History-Node-Name-Tokyo-Reality-Edge-01:443"),
        health = health(1988L),
        atEpochMs = 0L,
        subscriptionName = "超级长的订阅名称-用于验证中段省略保尾-2026",
    )
    private val historyTimeout = RecentNodeUi(
        profile = nodeProfile(14, "Singapore-01", ProfileType.TROJAN),
        health = healthTimeout,
        atEpochMs = now - 3 * 86_400_000L,
        subscriptionName = "My Subscription",
    )

    private val unlimited = SubscriptionUserInfo(
        uploadBytes = 0,
        downloadBytes = 0,
        totalBytes = 0,
        expireEpochSeconds = null,
        expireNever = true,
    )
    private val finite = SubscriptionUserInfo(
        uploadBytes = 40L * 1024L * 1024L * 1024L,
        downloadBytes = 74L * 1024L * 1024L * 1024L,
        totalBytes = 200L * 1024L * 1024L * 1024L,
        expireEpochSeconds = (now / 1_000L) + 128L * 86_400L,
        expireNever = false,
    )
    private val quotaNoExpire = SubscriptionUserInfo(
        uploadBytes = 100L * 1024L * 1024L * 1024L,
        downloadBytes = 0,
        totalBytes = 500L * 1024L * 1024L * 1024L,
        expireEpochSeconds = null,
        expireNever = false,
    )

    @Composable
    private fun HomePanel(
        name: String? = "🇺🇸 Tokyo-01",
        protocol: ProfileType? = ProfileType.VLESS,
        health: NodeHealth? = health317,
        connected: Boolean = true,
        connecting: Boolean = false,
        exitAddress: String? = "203.0.113.42",
        exitAt: Long? = now - 5_000L,
        probeFailed: Boolean = false,
        auto: Boolean = false,
        testing: Boolean = false,
        onRetest: (() -> Unit)? = {},
        onNodeClick: () -> Unit = {},
        onCopy: (String) -> Unit = {},
        subName: String? = "My Subscription",
        multipleSubs: Boolean = false,
        nameIsHost: Boolean = false,
        refreshable: Boolean = true,
        refreshedAt: Long? = now - 30_000L,
        refreshing: Boolean = false,
        usage: SubscriptionUserInfo? = finite,
        todayUsed: Long? = null,
        updating: Boolean = false,
        onRefresh: () -> Unit = {},
        editProtocol: ProfileType? = null,
        onEdit: (() -> Unit)? = null,
        history: List<RecentNodeUi> = listOf(history14m, historyFallback),
        onSelect: (Long) -> Unit = {},
        downlink: Long = 2_400_000L,
        uplink: Long = 120_000L,
        loading: Boolean = false,
        modifier: Modifier = Modifier,
    ) {
        HomeDataPanel(
            name = name,
            protocol = protocol,
            health = health,
            auto = auto,
            connected = connected,
            connecting = connecting,
            exitAddress = exitAddress,
            exitAtEpochMs = exitAt,
            exitProbeFailed = probeFailed,
            nowMs = now,
            testing = testing,
            onRetest = onRetest,
            onNodeClick = onNodeClick,
            onCopy = onCopy,
            subscriptionName = subName,
            multipleSubscriptions = multipleSubs,
            subscriptionNameIsHost = nameIsHost,
            refreshable = refreshable,
            refreshedAt = refreshedAt,
            refreshing = refreshing,
            usage = usage,
            todayUsed = todayUsed,
            updating = updating,
            onRefresh = onRefresh,
            editProtocol = editProtocol,
            onEdit = onEdit,
            recentNodes = history,
            onSelect = onSelect,
            downlinkRate = downlink,
            uplinkRate = uplink,
            loading = loading,
            modifier = modifier,
        )
    }

    @Composable
    private fun HomePage(
        logicalHeight: Dp = StarveilSpacing.homeBaseLogicalHeight,
        state: ConnectionState = ConnectionState.CONNECTED,
        downlink: Long = 2_400_000L,
        uplink: Long = 120_000L,
        label: String = "已连接",
        panel: @Composable () -> Unit = { HomePanel() },
    ) {
        val metrics = homeMetricsFor(logicalHeight)
        Column(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(StarveilSpacing.topBarHeight),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = "首页",
                    style = StarveilType.tabTitle,
                    color = StarveilColors.ink,
                    modifier = Modifier.padding(start = StarveilSpacing.pageMargin),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = StarveilSpacing.pageMargin),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(modifier = Modifier.height(metrics.topGap))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(metrics.ringZoneHeight)
                        .testTag("ring-zone"),
                    contentAlignment = Alignment.Center,
                ) {
                    ConnectionCore(
                        state = state,
                        busy = false,
                        diameter = ConnectionCoreGeometry.diameterDp.dp,
                        label = label,
                        contentDescription = "core",
                        onClick = {},
                        downlinkBytesPerSec = downlink,
                        uplinkBytesPerSec = uplink,
                    )
                }
                Spacer(modifier = Modifier.height(metrics.ringToPanelGap))
                Box(modifier = Modifier.height(metrics.panelHeight)) {
                    panel()
                }
                Spacer(modifier = Modifier.height(metrics.bottomGap))
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.dockHeight))
        }
    }

    @Test
    fun `home Z7 baselines`() {
        var scene by mutableStateOf(Z7Scene.HOME_LIGHT)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = scene.dark, pureBlack = scene.black) {
                CompositionLocalProvider(
                    LocalDensity provides Density(base.density, scene.fontScale),
                    LocalAnimationsEnabled provides false,
                ) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        when (scene) {
                            Z7Scene.HOME_LIGHT -> HomePage()
                            Z7Scene.HOME_DARK -> HomePage()
                            Z7Scene.HOME_DISCONNECTED -> HomePage(
                                state = ConnectionState.DISCONNECTED,
                                downlink = 0L,
                                uplink = 0L,
                                label = "未连接",
                                panel = {
                                    HomePanel(
                                        connected = false,
                                        exitAddress = null,
                                        exitAt = null,
                                        downlink = 0L,
                                        uplink = 0L,
                                    )
                                },
                            )
                            Z7Scene.HOME_CONNECTING -> HomePage(
                                state = ConnectionState.CONNECTING,
                                downlink = 0L,
                                uplink = 0L,
                                label = "连接中",
                                panel = {
                                    HomePanel(
                                        connected = false,
                                        connecting = true,
                                        exitAddress = null,
                                        exitAt = null,
                                        downlink = 0L,
                                        uplink = 0L,
                                    )
                                },
                            )
                            Z7Scene.HOME_BLACK -> HomePage()
                            Z7Scene.HOME_FONT_1_3 -> HomePage()
                            Z7Scene.HOME_TALL_920 -> HomePage(logicalHeight = StarveilSpacing.homeBaseLogicalHeight + Dp(120f))
                            Z7Scene.HOME_IDLE_NO_ARC -> HomePage(
                                downlink = 0L,
                                uplink = 0L,
                                panel = { HomePanel(downlink = 0L, uplink = 0L) },
                            )
                            Z7Scene.HOME_MANUAL -> HomePage(
                                panel = {
                                    HomePanel(
                                        subName = null,
                                        refreshable = false,
                                        editProtocol = ProfileType.WIREGUARD,
                                        onEdit = {},
                                    )
                                },
                            )
                            Z7Scene.HOME_HISTORY_EMPTY -> HomePage(
                                panel = { HomePanel(history = emptyList()) },
                            )
                            Z7Scene.HOME_LONG_IPV6 -> HomePage(
                                panel = {
                                    HomePanel(
                                        name = "🇺🇸 " + "Long-Node-Name-".repeat(5) + "Tail-443",
                                        exitAddress = "2001:db8:85a3:0000:0000:8a2e:0370:7334",
                                        health = health185,
                                    )
                                },
                            )
                            Z7Scene.HOME_STALE_FAILED -> HomePage(
                                panel = {
                                    HomePanel(
                                        exitAddress = null,
                                        exitAt = null,
                                        probeFailed = true,
                                        health = healthTimeout,
                                    )
                                },
                            )
                            Z7Scene.HOME_LOADING -> HomePage(
                                state = ConnectionState.DISCONNECTED,
                                downlink = 0L,
                                uplink = 0L,
                                label = "加载中",
                                panel = {
                                    HomePanel(
                                        connected = false,
                                        exitAddress = null,
                                        exitAt = null,
                                        downlink = 0L,
                                        uplink = 0L,
                                        loading = true,
                                    )
                                },
                            )
                            Z7Scene.PANEL_UNLIMITED -> PanelScene {
                                HomePanel(usage = unlimited, downlink = 0L, uplink = 0L)
                            }
                            Z7Scene.PANEL_NO_QUOTA -> PanelScene {
                                HomePanel(
                                    usage = null,
                                    todayUsed = 3L * 1024L * 1024L * 1024L,
                                    refreshedAt = now - 2 * 60_000L,
                                )
                            }
                            Z7Scene.PANEL_EXPIRE_NOT_PROVIDED -> PanelScene { HomePanel(usage = quotaNoExpire) }
                            Z7Scene.PANEL_NODE_EMPTY -> PanelScene {
                                HomePanel(
                                    name = null,
                                    protocol = null,
                                    health = null,
                                    exitAddress = null,
                                    exitAt = null,
                                )
                            }
                            Z7Scene.PANEL_HISTORY_EMPTY -> PanelScene { HomePanel(history = emptyList()) }
                            Z7Scene.PANEL_HISTORY_LONG -> PanelScene {
                                HomePanel(history = listOf(historyLongSub, history14m))
                            }
                            Z7Scene.PANEL_HISTORY_TIMEOUT -> PanelScene {
                                HomePanel(history = listOf(historyTimeout, historyFallback))
                            }
                            Z7Scene.PANEL_LOADING -> PanelScene {
                                HomePanel(loading = true, downlink = 0L, uplink = 0L)
                            }
                        }
                    }
                }
            }
        }
        for (candidate in Z7Scene.entries) {
            scene = candidate
            rule.waitForIdle()
            assertGolden(candidate.fileName, candidate.heightDp)
        }
    }

    @Composable
    private fun PanelScene(content: @Composable () -> Unit) {
        Box(modifier = Modifier.fillMaxSize().padding(StarveilSpacing.pageMargin)) {
            content()
        }
    }

    @Test
    fun `four tab titles share one 28 bold bar`() {
        rule.setContent {
            StarveilTheme {
                Column(modifier = Modifier.fillMaxWidth().background(StarveilColors.bg)) {
                    for (title in listOf("首页", "节点", "规则", "更多")) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(StarveilSpacing.topBarHeight)
                                .padding(start = StarveilSpacing.pageMargin),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(text = title, style = StarveilType.tabTitle, color = StarveilColors.ink)
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        assertGolden("titles-z7-four-tabs.png", 224)
    }

    @Test
    fun `home metrics follow the Z7 breathing rhythm`() {
        val base = homeMetricsFor(StarveilSpacing.homeBaseLogicalHeight)
        assertEquals(20f, base.topGap.value, 0.01f)
        assertEquals(240f, base.ringZoneHeight.value, 0.01f)
        assertEquals(28f, base.ringToPanelGap.value, 0.01f)
        assertEquals(232f, base.panelHeight.value, 0.01f)
        assertEquals(44f, base.bottomGap.value, 0.01f)
        // 56 + 20 + 240 + 28 + 232 + 44 + 66 = 686.
        assertEquals(686f, 56f + 20f + 240f + 28f + 232f + 44f + 66f, 0.01f)
        // Content area at 360x800: 800 - 56 - 66 = 678; stack is 564 → zero scroll.
        val contentArea = 800f - 56f - 66f
        assertEquals(
            0f,
            maxOf(0f, base.topGap.value + base.ringZoneHeight.value + base.ringToPanelGap.value +
                base.panelHeight.value + base.bottomGap.value - contentArea),
            0.01f,
        )

        // Taller: bottom gap caps at 64 first, the rest goes to the ring zone.
        val tall = homeMetricsFor(StarveilSpacing.homeBaseLogicalHeight + Dp(120f))
        assertEquals(64f, tall.bottomGap.value, 0.01f)
        assertEquals(20f, tall.topGap.value, 0.01f)
        assertEquals(28f, tall.ringToPanelGap.value, 0.01f)
        assertEquals(232f, tall.panelHeight.value, 0.01f)
        assertEquals(340f, tall.ringZoneHeight.value, 0.01f)
        assertEquals(20f + 340f + 28f + 232f + 64f, base.topGap.value + 240f + 28f + 232f + 44f + 120f, 0.01f)

        // 850: delta 50 → bottom 44+20=64, ring zone 240+30=270.
        val tall850 = homeMetricsFor(StarveilSpacing.homeBaseLogicalHeight + Dp(50f))
        assertEquals(64f, tall850.bottomGap.value, 0.01f)
        assertEquals(270f, tall850.ringZoneHeight.value, 0.01f)

        // Shorter: bottom to 16 first, then glow reserve (240 → 200), rest scrolls.
        val short = homeMetricsFor(StarveilSpacing.homeBaseLogicalHeight - Dp(100f))
        assertEquals(16f, short.bottomGap.value, 0.01f)
        assertEquals(200f, short.ringZoneHeight.value, 0.01f)
        assertEquals(20f, short.topGap.value, 0.01f)
        assertEquals(28f, short.ringToPanelGap.value, 0.01f)
        assertEquals(232f, short.panelHeight.value, 0.01f)

        // 760: deficit 40 → bottom 16 (-28), ring zone 228 (-12).
        val short760 = homeMetricsFor(StarveilSpacing.homeBaseLogicalHeight - Dp(40f))
        assertEquals(16f, short760.bottomGap.value, 0.01f)
        assertEquals(228f, short760.ringZoneHeight.value, 0.01f)

        // Real window shorter than logical (insets/split screen) shrinks the same way.
        val constrained = homeMetricsFor(StarveilSpacing.homeBaseLogicalHeight, availableHeight = Dp(500f))
        assertEquals(16f, constrained.bottomGap.value, 0.01f)
        assertEquals(204f, constrained.ringZoneHeight.value, 0.01f)
    }

    @Test
    fun `the panel is 328x232 at x16 with 64 80 52 rows and zero gaps`() {
        rule.setContent {
            StarveilTheme {
                CompositionLocalProvider(LocalAnimationsEnabled provides false) {
                    HomePage(panel = { HomePanel(modifier = Modifier.testTag("panel")) })
                }
            }
        }
        rule.waitForIdle()
        val panel = rule.onNodeWithTag("panel").getUnclippedBoundsInRoot()
        assertEquals(16f, panel.left.value, 0.5f)
        assertEquals(328f, (panel.right - panel.left).value, 0.5f)
        assertEquals(232f, (panel.bottom - panel.top).value, 0.5f)
        // Title 56 + top gap 20 + ring zone 240 + ring→panel gap 28 = 344.
        assertEquals(344f, panel.top.value, 0.5f)
        // The ring's reserved zone is 240 and the Ø200 face is centred in it.
        val ringZone = rule.onNodeWithTag("ring-zone").getUnclippedBoundsInRoot()
        assertEquals(240f, (ringZone.bottom - ringZone.top).value, 0.5f)
        assertEquals(76f, ringZone.top.value, 0.5f)
        val core = rule.onNodeWithContentDescription("core").getUnclippedBoundsInRoot()
        // The semantics node is the reserved 249x240 footprint; the Ø200 face
        // is centred inside it.
        assertEquals(249f, (core.right - core.left).value, 1f)
        assertEquals(240f, (core.bottom - core.top).value, 1f)
        assertEquals(
            (ringZone.top.value + ringZone.bottom.value) / 2f,
            (core.top.value + core.bottom.value) / 2f,
            1f,
        )
        // 44dp below the panel before the 66dp dock: 344+232+44 = 620.
        assertEquals(620f, panel.bottom.value + StarveilSpacing.homePanelToBottom.value, 0.5f)
        // No brand wordmark on home.
        assertTrue(rule.onAllNodesWithText("Starveil", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `node row sits on the six-line grid with a 50dp pill and 48dp touch`() {
        rule.setContent {
            StarveilTheme {
                CompositionLocalProvider(LocalAnimationsEnabled provides false) {
                    HomePage(
                        panel = {
                            HomePanel(
                                modifier = Modifier.testTag("panel"),
                                onRetest = {},
                            )
                        },
                    )
                }
            }
        }
        // Add the touch tag through a second composition is not possible; use
        // a direct row for the pill geometry below.
        rule.waitForIdle()
        val panel = rule.onNodeWithTag("panel").getUnclippedBoundsInRoot()
        val name = rule.onNodeWithText("Tokyo-01", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(62f, name.left.value - panel.left.value, 0.5f)
        val pillText = rule.onNodeWithText("317 ms", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val pillCenter = (pillText.left.value + pillText.right.value) / 2f
        assertEquals(panel.left.value + 289f, pillCenter, 1.5f)
        // Exit subline: mode + dot + exit + address; rate readout at the right.
        rule.onNodeWithText("手动", useUnmergedTree = true).assertExists()
        // IP compresses before the fixed rate readout: both ends survive.
        rule.onNodeWithText("203", substring = true, useUnmergedTree = true).assertExists()
        assertTrue(
            rule.onAllNodesWithText("42", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        rule.onNodeWithText("↓", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("↑", useUnmergedTree = true).assertExists()
        rule.onNodeWithContentDescription("下行 2.3 MB/s 上行 117 KB/s").assertExists()
        // History row: left text x=50, right text x=214 relative to the panel.
        val histLeft = rule.onNodeWithText("Osaka-02", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(50f, histLeft.left.value - panel.left.value, 0.5f)
        val histRight = rule.onNodeWithText("Seoul", substring = true, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(214f, histRight.left.value - panel.left.value, 0.5f)
        // Latency is coloured text merged into the subline, not a pill.
        rule.onNodeWithText("142 ms", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("500 ms", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("在用").assertDoesNotExist()
    }

    @Test
    fun `node pill visual is 50x20 and its touch target is 50x48`() {
        rule.setContent {
            StarveilTheme {
                Column {
                    Box(modifier = Modifier.testTag("pill")) {
                        HomeLatencyPill(
                            health = health317,
                            onRetest = {},
                            touchModifier = Modifier.testTag("pill-touch"),
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val visual = rule.onNodeWithTag("pill").getUnclippedBoundsInRoot()
        assertEquals(50f, (visual.right - visual.left).value, 0.5f)
        assertEquals(20f, (visual.bottom - visual.top).value, 0.5f)
        val touch = rule.onNodeWithTag("pill-touch").getUnclippedBoundsInRoot()
        assertEquals(50f, (touch.right - touch.left).value, 0.5f)
        assertEquals(48f, (touch.bottom - touch.top).value, 0.5f)
        assertEquals(50f, StarveilSpacing.homeNodePillWidth.value, 0.01f)
        assertEquals(20f, StarveilSpacing.homePillHeight.value, 0.01f)
    }

    @Test
    fun `subscription row keeps the header grid and 48dp refresh and edit targets`() {
        rule.setContent {
            StarveilTheme {
                HomePanel(
                    usage = finite,
                    modifier = Modifier
                        .padding(StarveilSpacing.pageMargin)
                        .testTag("panel"),
                )
            }
        }
        rule.waitForIdle()
        val panel = rule.onNodeWithTag("panel").getUnclippedBoundsInRoot()
        val panelLeft = panel.left.value
        val title = rule.onNodeWithText("订阅用量", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(14f, title.left.value - panelLeft, 0.5f)
        val updated = rule.onNodeWithText("更新于 ${formatUpdatedAt(now - 30_000L)}", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals(178f, updated.left.value - panelLeft, 0.5f)
        val refresh = rule.onNodeWithContentDescription("刷新订阅").getUnclippedBoundsInRoot()
        assertEquals(48f, (refresh.right - refresh.left).value, 0.5f)
        assertEquals(48f, (refresh.bottom - refresh.top).value, 0.5f)
        assertEquals(305f, (refresh.left.value + refresh.right.value) / 2f - panelLeft, 0.5f)
        val slotLeft = panel.right.value - StarveilSpacing.cardInset.value - StarveilSpacing.homeSubHeader.value
        assertTrue(
            "update-to-refresh gap ${slotLeft - updated.right.value}dp is below 8dp",
            slotLeft - updated.right.value >= 8f - 0.5f,
        )
        val leftMain = rule.onNodeWithText("剩余 86.0 GB", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(62f, leftMain.left.value - panelLeft, 0.5f)
        val rightMain = rule.onNodeWithText("剩 128 天", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(226f, rightMain.left.value - panelLeft, 0.5f)
        val leftLabel = rule.onNodeWithText("剩余流量", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(62f, leftLabel.left.value - panelLeft, 0.5f)
    }

    @Test
    fun `manual source row shares the grid and the edit button is 48dp`() {
        var edited = false
        var protocol by mutableStateOf<ProfileType?>(ProfileType.WIREGUARD)
        rule.setContent {
            StarveilTheme {
                Column(modifier = Modifier.fillMaxWidth().padding(StarveilSpacing.pageMargin)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(StarveilSpacing.homeSubRowHeight)
                            .testTag("row"),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = StarveilSpacing.cardInset),
                        ) {
                            HomeSubscriptionRow(
                                name = null,
                                refreshable = false,
                                refreshedAt = null,
                                refreshing = false,
                                usage = null,
                                todayUsed = null,
                                updating = false,
                                nowMs = now,
                                onRefresh = {},
                                protocol = protocol,
                                onEdit = { edited = true },
                            )
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        val row = rule.onNodeWithTag("row").getUnclippedBoundsInRoot()
        assertEquals(80f, (row.bottom - row.top).value, 0.5f)
        val left = row.left.value
        val sourceTitle = rule.onNodeWithText("节点来源", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(14f, sourceTitle.left.value - left, 0.5f)
        val localConfig = rule.onNodeWithText("本地配置", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(178f, localConfig.left.value - left, 0.5f)
        val manualMain = rule.onNodeWithText("手动添加", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(62f, manualMain.left.value - left, 0.5f)
        rule.onNodeWithText("WireGuard · 本地保存", useUnmergedTree = true).assertExists()
        val noQuota = rule.onNodeWithText("无订阅配额", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(226f, noQuota.left.value - left, 0.5f)
        rule.onNodeWithText("不随订阅更新", useUnmergedTree = true).assertExists()
        val pencil = rule.onNodeWithContentDescription("编辑节点").getUnclippedBoundsInRoot()
        assertEquals(48f, (pencil.right - pencil.left).value, 0.5f)
        assertEquals(48f, (pencil.bottom - pencil.top).value, 0.5f)
        assertEquals(305f, (pencil.left.value + pencil.right.value) / 2f - left, 0.5f)
        rule.onNodeWithContentDescription("编辑节点").performClick()
        rule.waitForIdle()
        assertTrue(edited)

        protocol = ProfileType.OTHER
        rule.waitForIdle()
        rule.onNodeWithText("本地保存", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `subscription states carry the Z7 semantics`() {
        var usage by mutableStateOf<SubscriptionUserInfo?>(unlimited)
        var refreshable by mutableStateOf(true)
        var refreshedAt by mutableStateOf<Long?>(now - 30_000L)
        var refreshing by mutableStateOf(false)
        var todayUsed by mutableStateOf<Long?>(null)
        rule.setContent {
            StarveilTheme {
                HomePanel(
                    usage = usage,
                    refreshable = refreshable,
                    refreshedAt = refreshedAt,
                    refreshing = refreshing,
                    todayUsed = todayUsed,
                    modifier = Modifier.padding(StarveilSpacing.pageMargin),
                )
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("无限流量", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("无到期日", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("∞", useUnmergedTree = true).assertDoesNotExist()

        usage = quotaNoExpire
        rule.waitForIdle()
        rule.onNodeWithText("未提供到期日", useUnmergedTree = true).assertExists()

        usage = null
        todayUsed = 3L * 1024L * 1024L * 1024L
        rule.waitForIdle()
        rule.onNodeWithText("今日已用", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("3.0 GB", useUnmergedTree = true).assertExists()

        refreshable = false
        refreshedAt = null
        rule.waitForIdle()
        rule.onNodeWithContentDescription("刷新订阅").assertIsNotEnabled()
        rule.onNodeWithText("非订阅分组", useUnmergedTree = true).assertExists()

        refreshable = true
        refreshing = true
        rule.waitForIdle()
        rule.onNodeWithContentDescription("刷新订阅").assertIsNotEnabled()
    }

    @Test
    fun `empty states keep the 64 and 52 row heights`() {
        rule.setContent {
            StarveilTheme {
                Column(modifier = Modifier.fillMaxWidth().padding(StarveilSpacing.pageMargin)) {
                    HomeDataPanel(
                        name = null,
                        protocol = null,
                        health = null,
                        auto = false,
                        connected = false,
                        connecting = false,
                        exitAddress = null,
                        exitAtEpochMs = null,
                        exitProbeFailed = false,
                        nowMs = now,
                        testing = false,
                        onRetest = null,
                        onNodeClick = {},
                        onCopy = {},
                        subscriptionName = null,
                        multipleSubscriptions = false,
                        subscriptionNameIsHost = false,
                        refreshable = false,
                        refreshedAt = null,
                        refreshing = false,
                        usage = null,
                        todayUsed = null,
                        updating = false,
                        onRefresh = {},
                        editProtocol = null,
                        onEdit = null,
                        recentNodes = emptyList(),
                        onSelect = {},
                        downlinkRate = 0L,
                        uplinkRate = 0L,
                        modifier = Modifier.testTag("panel"),
                    )
                }
            }
        }
        rule.waitForIdle()
        val panel = rule.onNodeWithTag("panel").getUnclippedBoundsInRoot()
        assertEquals(232f, (panel.bottom - panel.top).value, 0.5f)
        rule.onNodeWithText("暂无历史节点", useUnmergedTree = true).assertExists()
        // Empty node row keeps its 64dp slot: the panel still measures 232.
        val emptyLabel = rule.onNodeWithText("未选择节点", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(panel.left.value + 62f, emptyLabel.left.value, 1f)
        assertTrue(emptyLabel.top.value >= panel.top.value + 18f)
        assertTrue(emptyLabel.bottom.value <= panel.top.value + 18f + 64f)
    }

    @Test
    fun `loading panel draws placeholders instead of empty-state copy`() {
        rule.setContent {
            StarveilTheme {
                CompositionLocalProvider(LocalAnimationsEnabled provides false) {
                    HomeDataPanel(
                        name = null,
                        protocol = null,
                        health = null,
                        auto = false,
                        connected = false,
                        connecting = false,
                        exitAddress = null,
                        exitAtEpochMs = null,
                        exitProbeFailed = false,
                        nowMs = now,
                        testing = false,
                        onRetest = null,
                        onNodeClick = {},
                        onCopy = {},
                        subscriptionName = null,
                        multipleSubscriptions = false,
                        subscriptionNameIsHost = false,
                        refreshable = false,
                        refreshedAt = null,
                        refreshing = false,
                        usage = null,
                        todayUsed = null,
                        updating = false,
                        onRefresh = {},
                        editProtocol = null,
                        onEdit = null,
                        recentNodes = emptyList(),
                        onSelect = {},
                        downlinkRate = 0L,
                        uplinkRate = 0L,
                        loading = true,
                        modifier = Modifier
                            .padding(StarveilSpacing.pageMargin)
                            .testTag("panel"),
                    )
                }
            }
        }
        rule.waitForIdle()
        val panel = rule.onNodeWithTag("panel").getUnclippedBoundsInRoot()
        assertEquals(232f, (panel.bottom - panel.top).value, 0.5f)
        rule.onNodeWithText("未选择节点", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithText("本地配置", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithText("暂无历史节点", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `node and history names keep their tail with middle ellipsis`() {
        val longName = "Long-Node-Name-".repeat(5) + "Tail-443"
        val out = middleEllipsis(longName, 20)
        assertTrue(out.contains("…"))
        assertTrue(out.endsWith("443"))
        assertEquals(20, out.codePointCount(0, out.length))

        val ipv6 = "2001:db8:85a3:0000:0000:8a2e:0370:7334"
        rule.setContent {
            StarveilTheme {
                HomePanel(
                    exitAddress = ipv6,
                    modifier = Modifier.padding(StarveilSpacing.pageMargin),
                )
            }
        }
        rule.waitForIdle()
        // The address steps down to 12.5sp and then keeps head and tail.
        rule.onNodeWithText("200", substring = true, useUnmergedTree = true).assertExists()
        rule.onNodeWithText("7334", substring = true, useUnmergedTree = true).assertExists()
    }

    @Test
    fun `font scale 1_3 keeps the panel and rows from overlapping`() {
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme {
                CompositionLocalProvider(
                    LocalDensity provides Density(base.density, 1.3f),
                    LocalAnimationsEnabled provides false,
                ) {
                    HomePage(panel = { HomePanel(modifier = Modifier.testTag("panel")) })
                }
            }
        }
        rule.waitForIdle()
        val panel = rule.onNodeWithTag("panel").getUnclippedBoundsInRoot()
        assertEquals(232f, (panel.bottom - panel.top).value, 0.5f)
        val name = rule.onNodeWithText("Tokyo-01", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val exit = rule.onNodeWithText("手动", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("node name overlaps its exit subline", name.bottom.value <= exit.top.value + 0.5f)
        val updated = rule.onNodeWithText("更新于 ${formatUpdatedAt(now - 30_000L)}", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val refresh = rule.onNodeWithContentDescription("刷新订阅").getUnclippedBoundsInRoot()
        val slotLeft = panel.right.value - StarveilSpacing.cardInset.value - StarveilSpacing.homeSubHeader.value
        assertTrue(
            "update-to-refresh gap at 1.3 is below 8dp",
            slotLeft - updated.right.value >= 8f - 0.5f,
        )
        assertTrue(updated.right.value <= slotLeft + 0.5f)
        assertTrue(refresh.left.value >= panel.left.value)
    }

    @Test
    fun `panel and ring positions do not move across connection states`() {
        var state by mutableStateOf(ConnectionState.CONNECTED)
        var label by mutableStateOf("已连接")
        rule.setContent {
            StarveilTheme {
                CompositionLocalProvider(LocalAnimationsEnabled provides false) {
                    HomePage(
                        state = state,
                        label = label,
                        panel = { HomePanel(modifier = Modifier.testTag("panel")) },
                    )
                }
            }
        }
        rule.waitForIdle()
        val firstCore = rule.onNodeWithContentDescription("core").getUnclippedBoundsInRoot()
        val firstPanel = rule.onNodeWithTag("panel").getUnclippedBoundsInRoot()
        for ((candidate, word) in listOf(
            ConnectionState.DISCONNECTED to "未连接",
            ConnectionState.CONNECTING to "连接中",
            ConnectionState.CONNECTED to "已连接",
        )) {
            state = candidate
            label = word
            rule.waitForIdle()
            val core = rule.onNodeWithContentDescription("core").getUnclippedBoundsInRoot()
            val panel = rule.onNodeWithTag("panel").getUnclippedBoundsInRoot()
            assertEquals(firstCore.top.value, core.top.value, 0.5f)
            assertEquals(firstCore.bottom.value, core.bottom.value, 0.5f)
            assertEquals(firstPanel.top.value, panel.top.value, 0.5f)
            assertEquals(firstPanel.bottom.value, panel.bottom.value, 0.5f)
        }
    }

    @Test
    fun `update time is the fixed local MM-dd HH-mm stamp`() {
        assertEquals("11-14 22:12", formatUpdatedAt(now - 30_000L))
    }

    @Test
    fun `history timeout shows a coloured reading and no in-use marker`() {
        rule.setContent {
            StarveilTheme {
                Box(modifier = Modifier.fillMaxWidth().padding(StarveilSpacing.pageMargin)) {
                    HomePanel(
                        history = listOf(historyTimeout, historyFallback),
                        modifier = Modifier.testTag("panel"),
                    )
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("未测得", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("3天前", substring = true, useUnmergedTree = true).assertExists()
        rule.onNodeWithText("在用").assertDoesNotExist()
    }

    @Test
    fun `subscription refresh button pressed face`() {
        val source = androidx.compose.foundation.interaction.MutableInteractionSource()
        val press = mutableStateOf(false)
        rule.setContent {
            StarveilTheme {
                androidx.compose.runtime.LaunchedEffect(press.value) {
                    if (press.value) {
                        source.emit(
                            androidx.compose.foundation.interaction.PressInteraction.Press(
                                androidx.compose.ui.geometry.Offset.Zero,
                            ),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StarveilColors.bg)
                        .padding(StarveilSpacing.pageMargin),
                ) {
                    RefreshButton(
                        enabled = true,
                        refreshing = false,
                        onRefresh = {},
                        interactionSource = source,
                    )
                }
            }
        }
        rule.waitForIdle()
        press.value = true
        rule.waitForIdle()
        val actual = drawContent(56)
        val file = File(baselineDir, "refresh-pressed.png")
        if (!file.exists()) {
            file.outputStream().use { actual.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("golden: wrote ${file.absolutePath}")
            return
        }
        val expected = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
            ?: error("cannot read ${file.absolutePath}")
        assertTrue(
            "refresh-pressed.png drifted: ${differenceRatio(expected, actual)}",
            differenceRatio(expected, actual) < 0.02,
        )
    }

    private fun assertGolden(name: String, heightDp: Int) {
        val actual = drawContent(heightDp)
        val file = File(baselineDir, name)
        if (!file.exists()) {
            file.outputStream().use { actual.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("golden: wrote ${file.absolutePath}")
            return
        }
        val expected = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
            ?: error("cannot read ${file.absolutePath}")
        assertTrue(
            "$name drifted from its baseline: ${differenceRatio(expected, actual)}",
            differenceRatio(expected, actual) < 0.02,
        )
    }

    private fun drawContent(heightDp: Int): Bitmap {
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val full = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(full))
        val density = rule.activity.resources.displayMetrics.density
        val crop = (heightDp * density).roundToInt().coerceIn(1, height)
        return Bitmap.createBitmap(full, 0, 0, width, crop)
    }

    private fun differenceRatio(a: Bitmap, b: Bitmap): Double {
        if (a.width != b.width || a.height != b.height) return 1.0
        val pa = IntArray(a.width * a.height)
        val pb = IntArray(b.width * b.height)
        a.getPixels(pa, 0, a.width, 0, 0, a.width, a.height)
        b.getPixels(pb, 0, b.width, 0, 0, b.width, b.height)
        var different = 0
        for (i in pa.indices) {
            val x = pa[i]
            val y = pb[i]
            val dr = abs((x shr 16 and 0xFF) - (y shr 16 and 0xFF))
            val dg = abs((x shr 8 and 0xFF) - (y shr 8 and 0xFF))
            val db = abs((x and 0xFF) - (y and 0xFF))
            if (dr > 8 || dg > 8 || db > 8) different++
        }
        return different.toDouble() / pa.size
    }

    private enum class Z7Scene(
        val fileName: String,
        val heightDp: Int,
        val dark: Boolean = false,
        val black: Boolean = false,
        val fontScale: Float = 1f,
    ) {
        HOME_LIGHT("home-z7-light.png", 686),
        HOME_DARK("home-z7-dark.png", 686, dark = true),
        HOME_DISCONNECTED("home-z7-disconnected.png", 686),
        HOME_CONNECTING("home-z7-connecting.png", 686),
        HOME_BLACK("home-z7-black.png", 686, dark = true, black = true),
        HOME_FONT_1_3("home-z7-font-1.3.png", 686, fontScale = 1.3f),
        HOME_TALL_920("home-z7-tall-920.png", 806),
        HOME_IDLE_NO_ARC("home-z7-idle-no-arc.png", 686),
        HOME_MANUAL("home-z7-manual-source.png", 686),
        HOME_HISTORY_EMPTY("home-z7-history-empty.png", 686),
        HOME_LONG_IPV6("home-z7-long-ipv6.png", 686),
        HOME_STALE_FAILED("home-z7-failed.png", 686),
        HOME_LOADING("home-z7-loading.png", 686),
        PANEL_UNLIMITED("panel-z7-unlimited.png", 264),
        PANEL_NO_QUOTA("panel-z7-no-quota.png", 264),
        PANEL_EXPIRE_NOT_PROVIDED("panel-z7-expire-not-provided.png", 264),
        PANEL_NODE_EMPTY("panel-z7-node-empty.png", 264),
        PANEL_HISTORY_EMPTY("panel-z7-history-empty.png", 264),
        PANEL_HISTORY_LONG("panel-z7-history-long.png", 264),
        PANEL_HISTORY_TIMEOUT("panel-z7-history-timeout.png", 264),
        PANEL_LOADING("panel-z7-loading.png", 264),
    }
}
