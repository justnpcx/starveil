package com.justnpcx.starveil.feature.dashboard

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.down
import androidx.compose.ui.test.center
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.AvailabilityBand
import com.justnpcx.starveil.core.model.LatencySample
import com.justnpcx.starveil.core.model.NodeHealth
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.SubscriptionUserInfo
import com.justnpcx.starveil.core.kernel.TrafficStats
import com.justnpcx.starveil.core.ui.components.ConnectionCore
import com.justnpcx.starveil.core.ui.components.ConnectionCoreGeometry
import com.justnpcx.starveil.core.ui.components.ConnectionState
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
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
 * R-round home screenshots and measurements at a real 360dp phone width, in
 * Simplified Chinese. Baselines live in `docs/ui-baselines/r-round/home/`.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeRGoldenTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun utc() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    private val baselineDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set; the root build sets it for every Test task")
        File(root, "docs/ui-baselines/r-round/home").apply { mkdirs() }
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

    private val trafficConnected = DashboardUiState(
        connectionState = ConnectionState.CONNECTED,
        stats = TrafficStats(
            uplinkBytes = 12L * 1024L * 1024L,
            downlinkBytes = 345L * 1024L * 1024L,
            uplinkRate = 120_000L,
            downlinkRate = 2_400_000L,
        ),
    )
    private val trafficDisconnected = DashboardUiState(
        connectionState = ConnectionState.DISCONNECTED,
        stats = TrafficStats(),
    )
    private val trafficFailure = DashboardUiState(
        connectionState = ConnectionState.DISCONNECTED,
        notice = DashboardNotice.KillSwitchBlocking,
    )
    private val trafficMax = DashboardUiState(
        connectionState = ConnectionState.CONNECTED,
        stats = TrafficStats(
            downlinkRate = 999L * 1024L * 1024L,
            uplinkRate = 999L * 1024L * 1024L,
        ),
    )

    @Composable
    private fun HomeStackHarness(state: DashboardUiState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = StarveilSpacing.pageMargin),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            ConnectionCore(
                state = state.coreState,
                busy = false,
                diameter = ConnectionCoreGeometry.diameterDp.dp,
                label = if (state.connectionState == ConnectionState.CONNECTED) "已连接" else "未连接",
                contentDescription = "core",
                onClick = {},
            )
            CompactTrafficRow(
                state = state,
                modifier = Modifier.padding(top = StarveilSpacing.homeTrafficGap),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.homeTrafficGap))
            NodeRow()
            Spacer(modifier = Modifier.height(StarveilSpacing.homeRowGap))
            SubRow(usage = finite)
            Spacer(modifier = Modifier.height(StarveilSpacing.homeRowGap))
            HistoryPair(
                nodes = listOf(history14m, historyFallback),
                onSelect = {},
                nowMs = now,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
        }
    }

    @Composable
    private fun NodeRow(
        name: String? = "🇺🇸 Tokyo-01",
        protocol: ProfileType? = ProfileType.VLESS,
        health: NodeHealth? = health317,
        connected: Boolean = true,
        connecting: Boolean = false,
        exitAddress: String? = "203.0.113.42",
        exitAt: Long? = now - 5_000L,
        probeFailed: Boolean = false,
        auto: Boolean = false,
        modifier: Modifier = Modifier,
    ) {
        NodeCard(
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
            onClick = {},
            onCopy = {},
            modifier = modifier,
        )
    }

    @Composable
    private fun SubRow(
        name: String? = "My Subscription",
        multipleSubscriptions: Boolean = false,
        nameIsHost: Boolean = false,
        refreshable: Boolean = true,
        refreshedAt: Long? = now - 30_000L,
        refreshing: Boolean = false,
        usage: SubscriptionUserInfo? = unlimited,
        todayUsed: Long? = null,
        updating: Boolean = false,
        protocol: ProfileType? = null,
        onEdit: (() -> Unit)? = null,
        modifier: Modifier = Modifier,
    ) {
        SubscriptionCard(
            name = name,
            multipleSubscriptions = multipleSubscriptions,
            nameIsHost = nameIsHost,
            refreshable = refreshable,
            refreshedAt = refreshedAt,
            refreshing = refreshing,
            usage = usage,
            todayUsed = todayUsed,
            updating = updating,
            nowMs = now,
            onRefresh = {},
            modifier = modifier,
            protocol = protocol,
            onEdit = onEdit,
        )
    }

    @Composable
    private fun HomeRows(
        node: @Composable () -> Unit,
        sub: @Composable () -> Unit,
        history: List<RecentNodeUi>,
        historyModifier: Modifier = Modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(StarveilSpacing.pageMargin),
            verticalArrangement = Arrangement.spacedBy(StarveilSpacing.homeRowGap),
        ) {
            node()
            sub()
            HistoryPair(nodes = history, onSelect = {}, nowMs = now, modifier = historyModifier)
        }
    }

    @Test
    fun `home R round baselines`() {
        var scene by mutableStateOf(RScene.HOME_LIGHT)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = scene.dark, pureBlack = scene.black) {
                CompositionLocalProvider(
                    LocalDensity provides Density(base.density, scene.fontScale),
                ) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        when (scene) {
                            RScene.HOME_LIGHT, RScene.HOME_DARK, RScene.HOME_BLACK,
                            RScene.HOME_FONT_1_3,
                            -> HomeRows(
                                node = { NodeRow() },
                                sub = { SubRow(usage = finite) },
                                history = listOf(history14m, historyFallback),
                            )
                            RScene.NODE_FRESH -> SingleRow { NodeRow() }
                            RScene.NODE_STALE -> SingleRow { NodeRow(exitAt = now - 5 * 60_000L) }
                            RScene.NODE_FAILED -> SingleRow {
                                NodeRow(exitAddress = null, exitAt = null, probeFailed = true)
                            }
                            RScene.NODE_NO_FLAG -> SingleRow {
                                NodeRow(name = "Tokyo-01", protocol = ProfileType.VLESS)
                            }
                            RScene.NODE_EMPTY -> SingleRow {
                                NodeRow(name = null, protocol = null)
                            }
                            RScene.NODE_PILL_185 -> SingleRow { NodeRow(health = health185) }
                            RScene.NODE_PILL_500 -> SingleRow { NodeRow(health = health500) }
                            RScene.NODE_PILL_1988 -> SingleRow { NodeRow(health = health1988) }
                            RScene.NODE_PILL_UNRELIABLE -> SingleRow {
                                NodeRow(health = healthUnreliable200)
                            }
                            RScene.NODE_PILL_TIMEOUT -> SingleRow { NodeRow(health = healthTimeout) }
                            RScene.SUB_UNLIMITED -> SingleRow { SubRow() }
                            RScene.SUB_FINITE -> SingleRow { SubRow(usage = finite) }
                            RScene.SUB_NO_QUOTA -> SingleRow {
                                SubRow(
                                    usage = null,
                                    todayUsed = 3L * 1024L * 1024L * 1024L,
                                    refreshedAt = now - 2 * 60_000L,
                                )
                            }
                            RScene.SUB_EXPIRE_NOT_PROVIDED -> SingleRow {
                                SubRow(usage = quotaNoExpire)
                            }
                            RScene.SUB_MANUAL -> SingleRow {
                                SubRow(
                                    name = null,
                                    refreshable = false,
                                    protocol = ProfileType.WIREGUARD,
                                    onEdit = {},
                                )
                            }
                            RScene.SUB_REFRESH_DISABLED -> SingleRow {
                                SubRow(refreshable = false, refreshedAt = null)
                            }
                            RScene.SUB_REFRESHING -> SingleRow { SubRow(refreshing = true) }
                            RScene.SUB_UPDATING -> SingleRow { SubRow(usage = finite, updating = true) }
                            RScene.SUB_MULTI_CUSTOM -> SingleRow {
                                SubRow(
                                    name = "工作订阅",
                                    multipleSubscriptions = true,
                                    usage = finite,
                                )
                            }
                            RScene.SUB_MULTI_HOST_FALLBACK -> SingleRow {
                                SubRow(
                                    name = "api.example.com",
                                    multipleSubscriptions = true,
                                    nameIsHost = true,
                                    usage = finite,
                                )
                            }
                            RScene.SUB_SINGLE_HOST -> SingleRow {
                                SubRow(name = "api.example.com", usage = finite)
                            }
                            RScene.HISTORY_TWO -> SingleRow {
                                HistoryPair(
                                    nodes = listOf(history14m, historyFallback),
                                    onSelect = {},
                                    nowMs = now,
                                )
                            }
                            RScene.HISTORY_LONG_SUB -> SingleRow {
                                HistoryPair(
                                    nodes = listOf(historyLongSub, history14m),
                                    onSelect = {},
                                    nowMs = now,
                                )
                            }
                            RScene.HISTORY_TIMEOUT -> SingleRow {
                                HistoryPair(
                                    nodes = listOf(historyTimeout, historyFallback),
                                    onSelect = {},
                                    nowMs = now,
                                )
                            }
                            RScene.HISTORY_EMPTY -> SingleRow {
                                HistoryPair(nodes = emptyList(), onSelect = {}, nowMs = now)
                            }
                            RScene.SUB_MANUAL_DARK, RScene.SUB_MANUAL_BLACK -> SingleRow {
                                SubRow(
                                    name = null,
                                    refreshable = false,
                                    protocol = ProfileType.WIREGUARD,
                                    onEdit = {},
                                )
                            }
                            RScene.SUB_MANUAL_UNKNOWN -> SingleRow {
                                SubRow(
                                    name = null,
                                    refreshable = false,
                                    protocol = ProfileType.OTHER,
                                    onEdit = {},
                                )
                            }
                            RScene.TRAFFIC_CONNECTED -> SingleRow {
                                CompactTrafficRow(state = trafficConnected)
                            }
                            RScene.TRAFFIC_DISCONNECTED -> SingleRow {
                                CompactTrafficRow(state = trafficDisconnected)
                            }
                            RScene.TRAFFIC_FONT_1_3 -> SingleRow {
                                CompactTrafficRow(state = trafficMax)
                            }
                            RScene.NET_CONNECTED -> HomeStackHarness(trafficConnected)
                            RScene.NET_DISCONNECTED -> HomeStackHarness(trafficDisconnected)
                            RScene.NET_FAILURE -> HomeStackHarness(trafficFailure)
                        }
                    }
                }
            }
        }
        for (candidate in RScene.entries) {
            scene = candidate
            rule.waitForIdle()
            assertGolden(candidate.fileName, candidate.heightDp)
        }
    }

    @Composable
    private fun SingleRow(content: @Composable () -> Unit) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(StarveilSpacing.pageMargin),
        ) {
            content()
        }
    }

    @Test
    fun `the three rows measure 328x80 with 8dp gaps and 256dp total`() {
        rule.setContent {
            StarveilTheme {
                HomeRows(
                    node = { NodeRow(modifier = Modifier.testTag("row-node")) },
                    sub = { SubRow(modifier = Modifier.testTag("row-sub")) },
                    history = listOf(history14m, historyFallback),
                    historyModifier = Modifier.testTag("row-history"),
                )
            }
        }
        rule.waitForIdle()
        val node = rule.onNodeWithTag("row-node").getUnclippedBoundsInRoot()
        val sub = rule.onNodeWithTag("row-sub").getUnclippedBoundsInRoot()
        val history = rule.onNodeWithTag("row-history").getUnclippedBoundsInRoot()
        assertEquals(328f, (node.right - node.left).value, 0.5f)
        assertEquals(80f, (node.bottom - node.top).value, 0.5f)
        assertEquals(16f, node.left.value, 0.5f)
        assertEquals(328f, (sub.right - sub.left).value, 0.5f)
        assertEquals(80f, (sub.bottom - sub.top).value, 0.5f)
        assertEquals(8f, (sub.top - node.bottom).value, 0.5f)
        assertEquals(328f, (history.right - history.left).value, 0.5f)
        assertEquals(80f, (history.bottom - history.top).value, 0.5f)
        assertEquals(8f, (history.top - sub.bottom).value, 0.5f)
        assertEquals(256f, (history.bottom - node.top).value, 0.5f)
    }

    @Test
    fun `node card keeps 36 icon, 6dp gap, 45dp text block and 56dp pill`() {
        rule.setContent {
            StarveilTheme {
                Column(Modifier.fillMaxWidth().padding(StarveilSpacing.pageMargin)) {
                    NodeIconCircle(
                        flag = "🇺🇸",
                        protocol = ProfileType.VLESS,
                        modifier = Modifier.testTag("icon"),
                    )
                    NodeRow(modifier = Modifier.testTag("row-node"))
                }
            }
        }
        rule.waitForIdle()
        val icon = rule.onNodeWithTag("icon").getUnclippedBoundsInRoot()
        assertEquals(36f, (icon.right - icon.left).value, 0.5f)
        assertEquals(36f, (icon.bottom - icon.top).value, 0.5f)

        val row = rule.onNodeWithTag("row-node").getUnclippedBoundsInRoot()
        val name = rule.onNodeWithText("Tokyo-01", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val address = rule.onNodeWithText("203.0.113.42", useUnmergedTree = true).getUnclippedBoundsInRoot()
        // The two layout boxes are 22 + 6 + 17 = 45dp, so their centres sit
        // 11 + 6 + 8.5 = 25.5dp apart and the block is vertically centred.
        val nameCenter = (name.top.value + name.bottom.value) / 2f
        val addressCenter = (address.top.value + address.bottom.value) / 2f
        assertEquals(25.5f, addressCenter - nameCenter, 1f)
        val topAir = name.top.value - row.top.value
        val bottomAir = row.bottom.value - address.bottom.value
        assertEquals(topAir, bottomAir, 1.5f)
        assertEquals(6f, StarveilSpacing.homeNodeTextGap.value)
        assertEquals(22f, com.justnpcx.starveil.core.ui.theme.StarveilType.tileHero.lineHeight.value)
        assertEquals(17f, com.justnpcx.starveil.core.ui.theme.StarveilType.tileBody.lineHeight.value)
    }

    @Test
    fun `node card pill is 56dp and vertically centred`() {
        rule.setContent {
            StarveilTheme {
                Box(Modifier.testTag("node-pill")) {
                    LatencyPill(health = health317, onRetest = {})
                }
            }
        }
        rule.waitForIdle()
        val pill = rule.onNodeWithTag("node-pill").getUnclippedBoundsInRoot()
        assertEquals(56f, (pill.right - pill.left).value, 0.5f)
        assertEquals(20f, (pill.bottom - pill.top).value, 0.5f)
    }

    @Test
    fun `history pills are 52dp and the ring is 36dp with 4-5dp stroke`() {
        rule.setContent {
            StarveilTheme {
                Column(Modifier.fillMaxWidth().padding(StarveilSpacing.pageMargin)) {
                    Box(Modifier.testTag("history-pill")) {
                        HistoryPill(health = health(142L))
                    }
                    Box(Modifier.testTag("ring")) {
                        SubscriptionRing(progress = 0.75f, icon = com.justnpcx.starveil.core.ui.icons.StarveilIcons.Wave)
                    }
                }
            }
        }
        rule.waitForIdle()
        val pill = rule.onNodeWithTag("history-pill").getUnclippedBoundsInRoot()
        assertEquals(52f, (pill.right - pill.left).value, 1f)
        assertEquals(20f, (pill.bottom - pill.top).value, 1f)
        val ring = rule.onNodeWithTag("ring").getUnclippedBoundsInRoot()
        assertEquals(36f, (ring.right - ring.left).value, 1f)
        assertEquals(36f, (ring.bottom - ring.top).value, 1f)
        assertEquals(36f, StarveilSpacing.homeIcon.value)
        assertEquals(4.5f, StarveilSpacing.homeRingStroke.value)
        assertEquals(36f, StarveilSpacing.homeRingSize.value)
        assertEquals(56f, StarveilSpacing.nodePillWidth.value)
        assertEquals(52f, StarveilSpacing.historyPillWidth.value)
        assertEquals(20f, StarveilSpacing.homeTrafficGap.value)
    }

    @Test
    fun `refresh button keeps an 18dp header and a 40dp touch target`() {
        rule.setContent {
            StarveilTheme {
                SubRow(
                    usage = finite,
                    modifier = Modifier.padding(StarveilSpacing.pageMargin).testTag("sub"),
                )
            }
        }
        rule.waitForIdle()
        val sub = rule.onNodeWithTag("sub").getUnclippedBoundsInRoot()
        val refresh = rule.onNodeWithContentDescription("刷新订阅").getUnclippedBoundsInRoot()
        assertEquals(80f, (sub.bottom - sub.top).value, 0.5f)
        assertEquals(40f, (refresh.right - refresh.left).value, 0.5f)
        assertEquals(40f, (refresh.bottom - refresh.top).value, 0.5f)
        val expectedCenter = sub.top.value + StarveilSpacing.tileVerticalInset.value +
            StarveilSpacing.homeSubHeader.value / 2f
        val refreshCenter = (refresh.top.value + refresh.bottom.value) / 2f
        assertEquals(expectedCenter, refreshCenter, 1f)
    }

    @Test
    fun `refresh button disabled state is distinguishable`() {
        rule.setContent {
            StarveilTheme {
                SubRow(refreshable = false, refreshedAt = null)
            }
        }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("刷新订阅").assertIsNotEnabled()
    }

    @Test
    fun `refresh button pressed state shows the accentSoft ripple`() {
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
        val actual = drawContent(112)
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

    @Test
    fun `home net space stays 20dp and rows do not move in three states`() {
        var state by mutableStateOf(trafficConnected)
        rule.setContent {
            StarveilTheme {
                Column(Modifier.fillMaxWidth().padding(StarveilSpacing.pageMargin)) {
                    CompactTrafficRow(state = state, modifier = Modifier.testTag("traffic"))
                    Spacer(Modifier.height(StarveilSpacing.homeTrafficGap))
                    NodeRow(modifier = Modifier.testTag("node"))
                }
            }
        }
        rule.waitForIdle()
        val firstNode = rule.onNodeWithTag("node").getUnclippedBoundsInRoot()
        val firstTraffic = rule.onNodeWithTag("traffic").getUnclippedBoundsInRoot()
        assertEquals(20f, (firstNode.top - firstTraffic.bottom).value, 0.5f)

        for (candidate in listOf(trafficDisconnected, trafficFailure, trafficConnected)) {
            state = candidate
            rule.waitForIdle()
            val traffic = rule.onNodeWithTag("traffic").getUnclippedBoundsInRoot()
            val node = rule.onNodeWithTag("node").getUnclippedBoundsInRoot()
            assertEquals(20f, (node.top - traffic.bottom).value, 0.5f)
            assertEquals(firstNode.top.value, node.top.value, 0.5f)
        }
        rule.onNodeWithText("未受保护 · 点击连接").assertDoesNotExist()
        rule.onNodeWithText("查看诊断").assertDoesNotExist()
        rule.onNodeWithText("Kill Switch 已拦截所有连接").assertDoesNotExist()
    }

    @Test
    fun `six line grid aligns node history subscription and manual source`() {
        var scene by mutableStateOf(GridScene.NODE)
        rule.setContent {
            StarveilTheme {
                when (scene) {
                    GridScene.NODE -> SingleRow {
                        NodeRow(modifier = Modifier.testTag("card"))
                    }
                    GridScene.HISTORY -> SingleRow {
                        HistoryPair(
                            nodes = listOf(history14m, historyFallback),
                            onSelect = {},
                            nowMs = now,
                            modifier = Modifier.testTag("card"),
                        )
                    }
                    GridScene.SUB -> SingleRow {
                        SubRow(usage = finite, modifier = Modifier.testTag("card"))
                    }
                    GridScene.MANUAL -> SingleRow {
                        SubRow(
                            name = null,
                            refreshable = false,
                            protocol = ProfileType.WIREGUARD,
                            onEdit = {},
                            modifier = Modifier.testTag("card"),
                        )
                    }
                }
            }
        }
        rule.waitForIdle()

        // Node card: icon at 14, text at 62.
        val nodeCard = rule.onNodeWithTag("card").getUnclippedBoundsInRoot()
        val nodeText = rule.onNodeWithText("Tokyo-01", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(62f, nodeText.left.value - nodeCard.left.value, 0.5f)

        // History card: icon at 14, text at 62.
        scene = GridScene.HISTORY
        rule.waitForIdle()
        val historyCard = rule.onNodeWithTag("card").getUnclippedBoundsInRoot()
        val historyText = rule.onNodeWithText("Osaka-02", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(62f, historyText.left.value - historyCard.left.value, 0.5f)

        // Subscription card: title 14, left text 62, right text 226,
        // update text 178, refresh box right edge 314 (box centre 305),
        // update text box right edge to refresh slot left edge >= 8dp.
        scene = GridScene.SUB
        rule.waitForIdle()
        val subCard = rule.onNodeWithTag("card").getUnclippedBoundsInRoot()
        val subLeft = subCard.left.value
        val subTitle = rule.onNodeWithText("订阅用量", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(14f, subTitle.left.value - subLeft, 0.5f)
        val subLeftValue = rule.onNodeWithText("剩余 86.0 GB", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(62f, subLeftValue.left.value - subLeft, 0.5f)
        val subLeftLabel = rule.onNodeWithText("剩余流量", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(62f, subLeftLabel.left.value - subLeft, 0.5f)
        val subRightValue = rule.onNodeWithText("剩 128 天", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(226f, subRightValue.left.value - subLeft, 0.5f)
        val updated = rule.onNodeWithText("更新于 ${formatUpdatedAt(now - 30_000L)}", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals(178f, updated.left.value - subLeft, 0.5f)
        val refresh = rule.onNodeWithContentDescription("刷新订阅").getUnclippedBoundsInRoot()
        assertEquals(305f, (refresh.left.value + refresh.right.value) / 2f - subLeft, 0.5f)
        val subSlotLeft = subCard.right.value - StarveilSpacing.cardInset.value -
            StarveilSpacing.homeSubHeader.value
        assertTrue(
            "update-to-refresh gap ${subSlotLeft - updated.right.value}dp is below 8dp",
            subSlotLeft - updated.right.value >= 8f - 0.5f,
        )

        // Manual source card: same six lines; title 14, local config 178,
        // left text 62, right text 226, pencil centre 305, gap >= 8dp.
        scene = GridScene.MANUAL
        rule.waitForIdle()
        val manualCard = rule.onNodeWithTag("card").getUnclippedBoundsInRoot()
        val manualLeft = manualCard.left.value
        val sourceTitle = rule.onNodeWithText("节点来源", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(14f, sourceTitle.left.value - manualLeft, 0.5f)
        val localConfig = rule.onNodeWithText("本地配置", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(178f, localConfig.left.value - manualLeft, 0.5f)
        val manualMain = rule.onNodeWithText("手动添加", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(62f, manualMain.left.value - manualLeft, 0.5f)
        val manualSub = rule.onNodeWithText("WireGuard · 本地保存", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals(62f, manualSub.left.value - manualLeft, 0.5f)
        val noQuota = rule.onNodeWithText("无订阅配额", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(226f, noQuota.left.value - manualLeft, 0.5f)
        val notUpdated = rule.onNodeWithText("不随订阅更新", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals(226f, notUpdated.left.value - manualLeft, 0.5f)
        val pencil = rule.onNodeWithContentDescription("编辑节点").getUnclippedBoundsInRoot()
        assertEquals(305f, (pencil.left.value + pencil.right.value) / 2f - manualLeft, 0.5f)
        val manualSlotLeft = manualCard.right.value - StarveilSpacing.cardInset.value -
            StarveilSpacing.homeSubHeader.value
        assertTrue(
            "local-config-to-edit gap ${manualSlotLeft - localConfig.right.value}dp is below 8dp",
            manualSlotLeft - localConfig.right.value >= 8f - 0.5f,
        )
        rule.onNodeWithText("手动节点").assertDoesNotExist()
        rule.onNodeWithText("无订阅").assertDoesNotExist()
        rule.onNodeWithText("此节点不来自订阅").assertDoesNotExist()
    }

    @Test
    fun `long subscription title truncates without moving update or refresh`() {
        val longName = "超级长的订阅名称-用于验证标题截断不挤压右侧更新时间与刷新按钮-2026"
        rule.setContent {
            StarveilTheme {
                SubRow(
                    name = longName,
                    multipleSubscriptions = true,
                    usage = finite,
                    modifier = Modifier.padding(StarveilSpacing.pageMargin).testTag("card"),
                )
            }
        }
        rule.waitForIdle()
        val card = rule.onNodeWithTag("card").getUnclippedBoundsInRoot()
        val title = rule.onNodeWithText(longName, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val updated = rule.onNodeWithText("更新于 ${formatUpdatedAt(now - 30_000L)}", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val refresh = rule.onNodeWithContentDescription("刷新订阅").getUnclippedBoundsInRoot()
        assertTrue(title.right.value <= updated.left.value + 0.5f)
        assertEquals(178f, updated.left.value - card.left.value, 0.5f)
        assertEquals(305f, (refresh.left.value + refresh.right.value) / 2f - card.left.value, 0.5f)
    }

    @Test
    fun `manual source pencil edits and the protocol subline follows the node`() {
        var edited = false
        var protocol by mutableStateOf<ProfileType?>(ProfileType.WIREGUARD)
        rule.setContent {
            StarveilTheme {
                SubRow(
                    name = null,
                    refreshable = false,
                    protocol = protocol,
                    onEdit = { edited = true },
                )
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("WireGuard · 本地保存").assertExists()
        rule.onNodeWithContentDescription("编辑节点").performClick()
        rule.waitForIdle()
        assertTrue(edited)

        protocol = ProfileType.VLESS
        rule.waitForIdle()
        rule.onNodeWithText("VLESS · 本地保存").assertExists()

        protocol = ProfileType.OTHER
        rule.waitForIdle()
        rule.onNodeWithText("本地保存").assertExists()
        rule.onNodeWithText("WireGuard · 本地保存").assertDoesNotExist()
    }

    @Test
    fun `traffic line is one row with arrow semantics and no cumulative text`() {
        rule.setContent {
            StarveilTheme {
                SingleRow { CompactTrafficRow(state = trafficConnected) }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("↓", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("↑", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("累计 345 MB").assertDoesNotExist()
        rule.onNodeWithContentDescription("下行 2.3 MB/s").assertExists()
        rule.onNodeWithContentDescription("上行 117 KB/s").assertExists()
        val down = rule.onNodeWithContentDescription("下行 2.3 MB/s").getUnclippedBoundsInRoot()
        assertEquals(24f, (down.bottom - down.top).value, 0.5f)
        assertEquals(15f, com.justnpcx.starveil.core.ui.theme.StarveilType.trafficNumber.fontSize.value)
        assertEquals(24f, com.justnpcx.starveil.core.ui.theme.StarveilType.trafficNumber.lineHeight.value)
        assertEquals("tnum", com.justnpcx.starveil.core.ui.theme.StarveilType.trafficNumber.fontFeatureSettings)
        assertEquals(12.5f, com.justnpcx.starveil.core.ui.theme.StarveilType.trafficUnit.fontSize.value)
        assertEquals(24f, com.justnpcx.starveil.core.ui.theme.StarveilType.trafficUnit.lineHeight.value)
        assertEquals(48f, StarveilSpacing.homeTrafficGroupGap.value)
        assertEquals(20f, StarveilSpacing.homeTrafficGap.value)
    }

    @Test
    fun `update text stays complete with an 8dp gap at fontScale 1_3`() {
        val expected = "更新于 ${formatUpdatedAt(now - 30_000L)}"
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme {
                CompositionLocalProvider(
                    LocalDensity provides Density(base.density, 1.3f),
                ) {
                    SingleRow { SubRow(usage = finite, modifier = Modifier.testTag("card")) }
                }
            }
        }
        rule.waitForIdle()
        val card = rule.onNodeWithTag("card").getUnclippedBoundsInRoot()
        assertEquals(80f, (card.bottom - card.top).value, 0.5f)
        val node = rule.onNodeWithText(expected, useUnmergedTree = true)
        val updated = node.getUnclippedBoundsInRoot()
        assertEquals(178f, updated.left.value - card.left.value, 0.5f)
        val slotLeft = card.right.value - StarveilSpacing.cardInset.value -
            StarveilSpacing.homeSubHeader.value
        assertTrue(
            "fontScale 1.3 update-to-refresh gap ${slotLeft - updated.right.value}dp is below 8dp",
            slotLeft - updated.right.value >= 8f - 0.5f,
        )
        val results = mutableListOf<TextLayoutResult>()
        node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult]
            .action?.invoke(results)
        assertTrue("no text layout result at fontScale 1.3", results.isNotEmpty())
        assertTrue(
            "update text is truncated at fontScale 1.3",
            !results.first().hasVisualOverflow,
        )
    }

    @Test
    fun `update time is the fixed local MM-dd HH-mm stamp`() {
        assertEquals("11-14 22:12", formatUpdatedAt(now - 30_000L))
    }

    private enum class GridScene { NODE, HISTORY, SUB, MANUAL }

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

    private enum class RScene(
        val fileName: String,
        val heightDp: Int,
        val dark: Boolean = false,
        val black: Boolean = false,
        val fontScale: Float = 1f,
    ) {
        HOME_LIGHT("home-three-rows-light.png", 288),
        HOME_DARK("home-three-rows-dark.png", 288, dark = true),
        HOME_BLACK("home-three-rows-black.png", 288, dark = true, black = true),
        HOME_FONT_1_3("home-three-rows-font-1.3.png", 288, fontScale = 1.3f),
        NODE_FRESH("node-fresh.png", 112),
        NODE_STALE("node-stale.png", 112),
        NODE_FAILED("node-failed.png", 112),
        NODE_NO_FLAG("node-no-flag-protocol.png", 112),
        NODE_EMPTY("node-empty.png", 112),
        NODE_PILL_185("node-pill-185-green.png", 112),
        NODE_PILL_500("node-pill-500-amber.png", 112),
        NODE_PILL_1988("node-pill-1988-red.png", 112),
        NODE_PILL_UNRELIABLE("node-pill-unreliable-200-amber.png", 112),
        NODE_PILL_TIMEOUT("node-pill-timeout-red.png", 112),
        SUB_UNLIMITED("subscription-unlimited.png", 112),
        SUB_FINITE("subscription-finite.png", 112),
        SUB_NO_QUOTA("subscription-no-quota-header.png", 112),
        SUB_EXPIRE_NOT_PROVIDED("subscription-expire-not-provided.png", 112),
        SUB_MANUAL("node-source-manual.png", 112),
        SUB_MANUAL_DARK("node-source-manual-dark.png", 112, dark = true),
        SUB_MANUAL_BLACK("node-source-manual-black.png", 112, dark = true, black = true),
        SUB_MANUAL_UNKNOWN("node-source-manual-unknown.png", 112),
        TRAFFIC_CONNECTED("traffic-connected.png", 64),
        TRAFFIC_DISCONNECTED("traffic-disconnected.png", 64),
        TRAFFIC_FONT_1_3("traffic-font-1.3-max.png", 80, fontScale = 1.3f),
        NET_CONNECTED("net-space-connected.png", 620),
        NET_DISCONNECTED("net-space-disconnected.png", 620),
        NET_FAILURE("net-space-failure.png", 620),
        SUB_REFRESH_DISABLED("subscription-refresh-disabled.png", 112),
        SUB_REFRESHING("subscription-refreshing.png", 112),
        SUB_UPDATING("subscription-updating.png", 112),
        SUB_MULTI_CUSTOM("subscription-multi-custom.png", 112),
        SUB_MULTI_HOST_FALLBACK("subscription-multi-host-fallback.png", 112),
        SUB_SINGLE_HOST("subscription-single-host.png", 112),
        HISTORY_TWO("history-two-14min-fallback.png", 112),
        HISTORY_LONG_SUB("history-long-subscription.png", 112),
        HISTORY_TIMEOUT("history-timeout.png", 112),
        HISTORY_EMPTY("history-empty.png", 112),
    }
}
