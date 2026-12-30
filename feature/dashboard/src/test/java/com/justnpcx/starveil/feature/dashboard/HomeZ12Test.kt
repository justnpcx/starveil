package com.justnpcx.starveil.feature.dashboard

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.network.ExitInfo
import com.justnpcx.starveil.core.kernel.TrafficStats
import com.justnpcx.starveil.core.model.AvailabilityBand
import com.justnpcx.starveil.core.model.LatencySample
import com.justnpcx.starveil.core.model.NodeHealth
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.SubscriptionUserInfo
import com.justnpcx.starveil.core.ui.components.ConnectionCoreGeometry
import com.justnpcx.starveil.core.ui.components.LocalOverlayState
import com.justnpcx.starveil.core.ui.components.OverlayState
import com.justnpcx.starveil.core.ui.components.ConnectionState
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled
import com.justnpcx.starveil.feature.dashboard.power.PowerAction
import java.io.File
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Z12.1 home: one Ø220 ring at 42% of the available height, the A-case node
 * name row, the handle, and the swipe-up info layer.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeZ12Test {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun utc() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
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

    private val historyOsaka = RecentNodeUi(
        profile = nodeProfile(11, "Osaka-02"),
        health = health(142L),
        atEpochMs = now - 14 * 60_000L,
        subscriptionName = "My Subscription",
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

    private fun state(
        connection: ConnectionState = ConnectionState.CONNECTED,
        initialLoading: Boolean = false,
        isBusy: Boolean = false,
        selectedNodeName: String? = "🇺🇸 Tokyo-01",
        selectedNodeId: Long? = 1L,
        health: NodeHealth? = health317,
        subscriptionName: String? = "My Subscription",
        subscriptionGroupId: Long? = 1L,
        subscriptionRefreshable: Boolean = true,
        subscriptionRefreshedAt: Long? = now - 30_000L,
        subscriptionRefreshing: Boolean = false,
        subscriptionUsage: SubscriptionUserInfo? = finite,
        todayUsedBytes: Long? = null,
        exit: ExitInfo? = ExitInfo("203.0.113.42", 80L, now - 5_000L),
        exitCountry: String? = "US",
        exitProbeFailed: Boolean = false,
        recentNodes: List<RecentNodeUi> = listOf(historyOsaka),
        downlink: Long = 2_400_000L,
        uplink: Long = 120_000L,
    ) = DashboardUiState(
        connectionState = connection,
        initialLoading = initialLoading,
        isBusy = isBusy,
        selectedNodeName = selectedNodeName,
        selectedNodeId = selectedNodeId,
        health = health,
        subscriptionName = subscriptionName,
        subscriptionGroupId = subscriptionGroupId,
        subscriptionRefreshable = subscriptionRefreshable,
        subscriptionRefreshedAt = subscriptionRefreshedAt,
        subscriptionRefreshing = subscriptionRefreshing,
        subscriptionUsage = subscriptionUsage,
        todayUsedBytes = todayUsedBytes,
        exit = exit,
        exitCountry = exitCountry,
        exitProbeFailed = exitProbeFailed,
        recentNodes = recentNodes,
        stats = TrafficStats(downlinkRate = downlink, uplinkRate = uplink),
    )

    @Composable
    private fun Host(
        state: DashboardUiState,
        stateWord: String = "已连接",
        primaryAction: PowerAction = PowerAction.DISCONNECT,
        fontScale: Float = 1f,
        onRingClick: () -> Unit = {},
        onRingLongClick: () -> Unit = {},
        onOpenInfo: () -> Unit = {},
    ) {
        val base = LocalDensity.current
        StarveilTheme {
            CompositionLocalProvider(
                LocalDensity provides Density(base.density, fontScale),
                LocalAnimationsEnabled provides false,
            ) {
                // Shell-padded composition: the same status bar + 56dp title
                // slot the real shell puts above the page. The ratio is only
                // meaningful in window coordinates, never in an isolated box.
                val statusBar = with(base) {
                    WindowInsets.statusBars.getTop(this).toDp()
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg)
                        .testTag("root"),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = statusBar + StarveilSpacing.topBarHeight),
                    ) {
                        HomeContent(
                            state = state,
                            stateWord = stateWord,
                            actionDesc = "点按断开。",
                            primaryAction = primaryAction,
                            onRingClick = onRingClick,
                            onRingLongClick = onRingLongClick,
                            onOpenInfo = onOpenInfo,
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun InfoHost(
        state: DashboardUiState,
        connected: Boolean = state.connectionState == ConnectionState.CONNECTED ||
            state.connectionState == ConnectionState.WARNING,
        nowMs: Long = now,
        onSelectRecent: (Long) -> Unit = {},
        onRefresh: () -> Unit = {},
        onCopyIp: (String) -> Unit = {},
        onDismiss: () -> Unit = {},
    ) {
        StarveilTheme {
            CompositionLocalProvider(LocalAnimationsEnabled provides false) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg)
                        .padding(StarveilSpacing.xl),
                ) {
                    HomeInfoContent(
                        state = state,
                        connected = connected,
                        nowMs = nowMs,
                        onSelectRecent = onSelectRecent,
                        onDismiss = onDismiss,
                        onRefresh = onRefresh,
                        onCopyIp = onCopyIp,
                    )
                }
            }
        }
    }

    @Test
    fun `ring centre is 42 percent of the available height`() {
        assertEquals(336f, homeRingCenterY(800f), 0.01f)
        assertEquals(0.42f, homeRingCenterY(800f) / 800f, 0.001f)
        assertEquals(294f, homeRingCenterY(700f), 0.01f)
        assertEquals(357f, homeRingCenterY(850f), 0.01f)
    }

    @Test
    fun `home puts the 220 ring at 42 percent with a 32dp node row gap`() {
        rule.setContent { Host(state()) }
        rule.waitForIdle()
        val root = rule.onNodeWithTag("root").getUnclippedBoundsInRoot()
        val rootHeight = (root.bottom - root.top).value
        val ringBox = rule.onNodeWithTag("home-ring").getUnclippedBoundsInRoot()
        assertEquals(
            ConnectionCoreGeometry.footprintWidthDp,
            (ringBox.right - ringBox.left).value,
            0.5f,
        )
        assertEquals(
            ConnectionCoreGeometry.footprintHeightDp,
            (ringBox.bottom - ringBox.top).value,
            0.5f,
        )
        val face = rule.onNodeWithTag("core-face", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals(220f, (face.right - face.left).value, 2f)
        assertEquals(220f, (face.bottom - face.top).value, 2f)
        val ringCentre = (face.top.value + face.bottom.value) / 2f
        assertEquals(0.42f, ringCentre / rootHeight, 0.01f)
        if (abs(rootHeight - 800f) < 1f) {
            assertEquals(336f, ringCentre, 1f)
        }
        val nodeRow = rule.onNodeWithTag("home-node-row-visual", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(32f, nodeRow.top.value - face.bottom.value, 1f)
        assertEquals(328f, (nodeRow.right - nodeRow.left).value, 1f)
        assertEquals(44f, (nodeRow.bottom - nodeRow.top).value, 0.5f)
        // E-A5: the transparent hit box is 48dp tall and centred on the 44dp
        // visual row (2dp above/below), without moving the content.
        val hitRow = rule.onNodeWithTag("home-node-row").getUnclippedBoundsInRoot()
        assertEquals(48f, (hitRow.bottom - hitRow.top).value, 0.5f)
        assertEquals(nodeRow.top.value - 2f, hitRow.top.value, 0.5f)
        assertEquals(nodeRow.bottom.value + 2f, hitRow.bottom.value, 0.5f)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w800dp-h360dp-xxhdpi")
    fun `landscape clamps the ring top and steps the diameter down to fit`() {
        rule.setContent { Host(state()) }
        rule.waitForIdle()
        val root = rule.onNodeWithTag("root").getUnclippedBoundsInRoot()
        val rootHeight = (root.bottom - root.top).value
        assertTrue("expected a short landscape window, got $rootHeight", rootHeight < 500f)
        val initialDiameter = minOf(220f, rootHeight * 0.52f)
        val face = rule.onNodeWithTag("core-face", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val diameter = (face.right - face.left).value
        assertEquals(diameter, (face.bottom - face.top).value, 1.5f)
        assertTrue("diameter $diameter must stay in 96..$initialDiameter", diameter in 96f..initialDiameter + 0.5f)
        assertTrue("ring top ${face.top.value} must not go above the window", face.top.value >= 0f)
        val visual = rule.onNodeWithTag("home-node-row-visual", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(16f, visual.top.value - face.bottom.value, 1f)
        assertEquals(44f, (visual.bottom - visual.top).value, 0.5f)
        assertTrue(
            "name row bottom ${visual.bottom.value} must clear the handle reserve",
            visual.bottom.value <= rootHeight - 56f + 1f,
        )
    }

    @Test
    fun `the node name ellipsis keeps the protocol and port tail whole`() {
        val name = "HK-HKT-IPv6-Long-Middle-Tail-Vision-443"
        assertEquals("HK-HKT-IPv6…-Vision-443", nodeNameMiddleEllipsis(name, 23))
        assertEquals("HK-HKT…-Vision-443", nodeNameMiddleEllipsis(name, 18))
        assertEquals("HK-HKT…-443", nodeNameMiddleEllipsis(name, 12))
        assertEquals(name, nodeNameMiddleEllipsis(name, name.length))
        assertTrue(nodeNameMiddleEllipsis("Short", 3).contains("…"))
    }

    @Test
    fun `long node names keep the tail and short names get equal rules`() {
        val longName = "HK-HKT-IPv6-Long-Middle-Tail-Vision-443"
        var name by mutableStateOf(longName)
        rule.setContent { Host(state(selectedNodeName = name)) }
        rule.waitForIdle()
        rule.onNodeWithText(longName, useUnmergedTree = true).assertDoesNotExist()
        assertTrue(
            rule.onAllNodesWithText("…", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            rule.onAllNodesWithText("-443", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            rule.onAllNodesWithText("HK-HKT-IPv6", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )

        name = "Tokyo"
        rule.waitForIdle()
        val left = rule.onNodeWithTag("node-line-left", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val right = rule.onNodeWithTag("node-line-right", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val leftWidth = (left.right - left.left).value
        val rightWidth = (right.right - right.left).value
        assertEquals(leftWidth, rightWidth, 0.5f)
        assertTrue("short name rules should not collapse below 10dp", leftWidth >= 10f)
        assertEquals(1f, (left.bottom - left.top).value, 0.5f)
    }

    @Test
    fun `Z13 name row adapts its width and keeps the latency axis constant`() {
        var name by mutableStateOf("Tokyo")
        rule.setContent {
            Host(state(selectedNodeName = name, health = health317))
        }
        rule.waitForIdle()
        val shortRow = rule.onNodeWithTag("home-node-row").getUnclippedBoundsInRoot()
        val shortLeft = rule.onNodeWithTag("node-line-left", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val shortRight = rule.onNodeWithTag("node-line-right", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val shortTotal = (shortRight.right - shortLeft.left).value
        assertTrue("short name total width $shortTotal should contract", shortTotal >= 160f)
        assertTrue("short name total width $shortTotal should not exceed max", shortTotal <= 328.5f)
        val shortLatency = rule.onNodeWithText("317 ms", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val rowCentre = (shortRow.left.value + shortRow.right.value) / 2f
        assertEquals(
            rowCentre,
            (shortLatency.left.value + shortLatency.right.value) / 2f,
            1.5f,
        )
        val shortLatencyTop = shortLatency.top.value

        name = "HK-HKT-IPv6-Long-Middle-Tail-Vision-443"
        rule.waitForIdle()
        val longLeft = rule.onNodeWithTag("node-line-left", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val longRight = rule.onNodeWithTag("node-line-right", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals(328f, (longRight.right - longLeft.left).value, 1.5f)
        val longLatency = rule.onNodeWithText("317 ms", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals(shortLatencyTop, longLatency.top.value, 0.5f)
        assertEquals(
            rowCentre,
            (longLatency.left.value + longLatency.right.value) / 2f,
            1.5f,
        )
        assertTrue(
            rule.onAllNodesWithText("…", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test
    fun `disconnected and no-node copy and unknown latency`() {
        var st by mutableStateOf(state())
        var word by mutableStateOf("已连接")
        rule.setContent { Host(st, stateWord = word, primaryAction = PowerAction.DISCONNECT) }
        rule.waitForIdle()
        val connectedNameTop = rule.onNodeWithText("Tokyo-01", useUnmergedTree = true)
            .getUnclippedBoundsInRoot().top.value
        val connectedRowTop = rule.onNodeWithTag("home-node-row")
            .getUnclippedBoundsInRoot().top.value

        st = state(connection = ConnectionState.DISCONNECTED, exit = null, health = health317)
        word = "未连接"
        rule.waitForIdle()
        assertTrue(
            rule.onAllNodesWithText("未连接", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            rule.onAllNodesWithText("317 ms", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty(),
        )
        // Amendment 4: disconnected hides the latency line completely (no
        // dash placeholder) while keeping its fixed height, so the name row
        // and the ring gap do not move.
        assertTrue(
            rule.onAllNodesWithText("—", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty(),
        )
        // Z13 §9.1: the node name stays on screen when disconnected; only the
        // ring carries the state word.
        rule.onNodeWithText("Tokyo-01", useUnmergedTree = true).assertExists()
        val disconnectedNameTop = rule.onNodeWithText("Tokyo-01", useUnmergedTree = true)
            .getUnclippedBoundsInRoot().top.value
        val disconnectedRowTop = rule.onNodeWithTag("home-node-row")
            .getUnclippedBoundsInRoot().top.value
        assertEquals(connectedNameTop, disconnectedNameTop, 0.5f)
        assertEquals(connectedRowTop, disconnectedRowTop, 0.5f)

        st = state(selectedNodeName = null, selectedNodeId = null, health = null)
        rule.waitForIdle()
        rule.onNodeWithText("未选择节点", useUnmergedTree = true).assertExists()

        st = state(health = null)
        rule.waitForIdle()
        rule.onNodeWithText("—", useUnmergedTree = true).assertExists()
        assertTrue(
            rule.onAllNodesWithText("ms", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun `loading draws the loading ring and one skeleton with no fake empty state`() {
        var clicks = 0
        rule.setContent {
            Host(
                state = state(
                    connection = ConnectionState.DISCONNECTED,
                    initialLoading = true,
                    selectedNodeName = null,
                    selectedNodeId = null,
                    health = null,
                    exit = null,
                    exitCountry = null,
                    recentNodes = emptyList(),
                    downlink = 0L,
                    uplink = 0L,
                ),
                stateWord = "加载中",
                primaryAction = PowerAction.WAIT,
                onRingClick = { clicks++ },
            )
        }
        rule.waitForIdle()
        rule.onNodeWithText("加载中", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("未选择节点", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithText("未连接", useUnmergedTree = true).assertDoesNotExist()
        val skeleton = rule.onNodeWithTag("home-node-skeleton", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals(120f, (skeleton.right - skeleton.left).value, 1f)
        assertEquals(14f, (skeleton.bottom - skeleton.top).value, 1f)
        val skeletonRow = rule.onNodeWithTag("home-node-row-visual", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(44f, (skeletonRow.bottom - skeletonRow.top).value, 0.5f)
        val skeletonHit = rule.onNodeWithTag("home-node-row").getUnclippedBoundsInRoot()
        assertEquals(48f, (skeletonHit.bottom - skeletonHit.top).value, 0.5f)
        rule.onNodeWithTag("home-ring").assertIsNotEnabled()
        rule.onNodeWithTag("home-ring").performClick()
        rule.waitForIdle()
        assertEquals(0, clicks)
    }

    @Test
    fun `busy ring stays enabled for focus while disabled stays disabled`() {
        var st by mutableStateOf(state(connection = ConnectionState.CONNECTING, isBusy = true))
        rule.setContent { Host(st, stateWord = "连接中", primaryAction = PowerAction.WAIT) }
        rule.waitForIdle()
        rule.onNodeWithTag("home-ring").assertIsEnabled()

        st = state(connection = ConnectionState.DISCONNECTED, isBusy = false)
        rule.waitForIdle()
        rule.onNodeWithTag("home-ring").assertIsNotEnabled()
    }

    @Test
    fun `the flag emoji never reaches the home row or the info layer`() {
        rule.setContent { Host(state(selectedNodeName = "🇺🇸 Tokyo-01")) }
        rule.waitForIdle()
        rule.onNodeWithText("Tokyo-01", useUnmergedTree = true).assertExists()
        assertTrue(
            rule.onAllNodesWithText("🇺🇸", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun `long press opens the picker without triggering connect toggle`() {
        var clicks = 0
        var longs = 0
        rule.setContent {
            Host(
                state = state(),
                onRingClick = { clicks++ },
                onRingLongClick = { longs++ },
            )
        }
        rule.waitForIdle()
        rule.onNodeWithTag("home-ring").performTouchInput { longClick() }
        rule.waitForIdle()
        assertEquals(1, longs)
        assertEquals(0, clicks)
        rule.onNodeWithTag("home-ring").performClick()
        rule.waitForIdle()
        assertEquals(1, clicks)
        assertEquals(1, longs)
    }

    @Test
    fun `swipe up handle and node row all open the info layer`() {
        var opened = 0
        rule.setContent {
            Host(state = state(), onOpenInfo = { opened++ })
        }
        rule.waitForIdle()
        rule.onNodeWithTag("root").performTouchInput { swipeUp() }
        rule.waitForIdle()
        assertEquals(1, opened)
        rule.onNodeWithTag("home-handle").performClick()
        rule.waitForIdle()
        assertEquals(2, opened)
        rule.onNodeWithTag("home-node-row").performClick()
        rule.waitForIdle()
        assertEquals(3, opened)
    }

    @Test
    fun `font scale 1_3 never truncates the latency`() {
        rule.setContent {
            Host(
                state = state(
                    selectedNodeName = "HK-HKT-IPv6-Long-Middle-Tail-Vision-443",
                    health = health1988,
                ),
                fontScale = 1.3f,
            )
        }
        rule.waitForIdle()
        val row = rule.onNodeWithTag("home-node-row").getUnclippedBoundsInRoot()
        val latency = rule.onNodeWithText("1988 ms", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertTrue(latency.right.value <= row.right.value + 0.5f)
        assertTrue(latency.left.value >= row.left.value - 0.5f)
        assertTrue((latency.right - latency.left).value > 20f)
        assertTrue(
            rule.onAllNodesWithText("…", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test
    fun `subscription summary decides quota and expiry states`() {
        val un = subscriptionSummary(unlimited, null, now / 1_000L)
        assertEquals(SubscriptionQuota.UNLIMITED, un.quota)
        assertEquals(SubscriptionExpiry.NEVER, un.expiry)

        val lim = subscriptionSummary(finite, null, now / 1_000L)
        assertEquals(SubscriptionQuota.LIMITED, lim.quota)
        assertEquals(SubscriptionExpiry.DATE, lim.expiry)
        assertEquals(128L, lim.daysLeft)
        assertEquals(86f * 1024f * 1024f * 1024f, lim.remainingBytes!!.toFloat(), 1f)
        assertTrue(lim.progress!! in 0f..1f)

        val noQuota = subscriptionSummary(null, 3L * 1024L * 1024L * 1024L, now / 1_000L)
        assertEquals(SubscriptionQuota.NONE, noQuota.quota)
        assertEquals(3L * 1024L * 1024L * 1024L, noQuota.todayUsed)

        val noExpire = subscriptionSummary(quotaNoExpire, null, now / 1_000L)
        assertEquals(SubscriptionExpiry.NOT_PROVIDED, noExpire.expiry)

        val expired = finite.copy(expireEpochSeconds = (now / 1_000L) - 10L)
        assertTrue(subscriptionSummary(expired, null, now / 1_000L).expired)
    }

    @Test
    fun `info content subscription copy matches the three states and expire states`() {
        var st by mutableStateOf(state(subscriptionUsage = unlimited, recentNodes = emptyList()))
        rule.setContent { InfoHost(st) }
        rule.waitForIdle()
        rule.onNodeWithText("订阅用量", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("无限流量 · 无到期日", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("更新于 ${formatUpdatedAt(now - 30_000L)}", useUnmergedTree = true)
            .assertExists()
        val refresh = rule.onNodeWithContentDescription("刷新订阅").getUnclippedBoundsInRoot()
        assertEquals(48f, (refresh.right - refresh.left).value, 0.5f)
        assertEquals(48f, (refresh.bottom - refresh.top).value, 0.5f)
        rule.onNodeWithText("最近使用", useUnmergedTree = true).assertDoesNotExist()

        st = state(subscriptionUsage = finite)
        rule.waitForIdle()
        rule.onNodeWithText("剩余 86.0 GB", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("剩 128 天", useUnmergedTree = true).assertExists()

        st = state(subscriptionUsage = quotaNoExpire)
        rule.waitForIdle()
        rule.onNodeWithText("到期日未提供", useUnmergedTree = true).assertExists()

        st = state(
            subscriptionUsage = null,
            todayUsedBytes = 3L * 1024L * 1024L * 1024L,
        )
        rule.waitForIdle()
        rule.onNodeWithText("今日已用 3.0 GB", useUnmergedTree = true).assertExists()

        st = state(
            subscriptionName = null,
            subscriptionGroupId = null,
            subscriptionRefreshable = false,
            subscriptionUsage = null,
        )
        rule.waitForIdle()
        rule.onNodeWithText("未添加订阅", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("手动添加", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `info content history rows are 48dp and selecting collapses`() {
        var selected: Long? = null
        var dismissed = 0
        rule.setContent {
            InfoHost(
                state = state(recentNodes = listOf(historyOsaka, historyTimeout)),
                onSelectRecent = { selected = it },
                onDismiss = { dismissed++ },
            )
        }
        rule.waitForIdle()
        val row = rule.onNodeWithTag("info-history-11").getUnclippedBoundsInRoot()
        assertEquals(48f, (row.bottom - row.top).value, 0.5f)
        rule.onNodeWithTag("info-history-11").performClick()
        rule.waitForIdle()
        assertEquals(11L, selected)
        assertEquals(1, dismissed)
        rule.onNodeWithText("—", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `info content shows IPv6 exit with both ends and zero rates when disconnected`() {
        var st by mutableStateOf(
            state(
                exit = ExitInfo(
                    address = "2001:db8:85a3:0000:0000:8a2e:0370:7334",
                    rttMs = 90L,
                    atEpochMs = now - 5_000L,
                ),
                exitCountry = "US",
            ),
        )
        rule.setContent { InfoHost(st) }
        rule.waitForIdle()
        assertTrue(
            rule.onAllNodesWithText("…", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            rule.onAllNodesWithText("7334", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            rule.onAllNodesWithText("US", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )

        st = state(
            connection = ConnectionState.DISCONNECTED,
            exit = null,
            exitCountry = null,
            downlink = 0L,
            uplink = 0L,
        )
        rule.waitForIdle()
        rule.onNodeWithText("未连接", useUnmergedTree = true).assertExists()
        rule.onAllNodesWithText("0 B/s", useUnmergedTree = true).assertCountEquals(2)
    }

    @Test
    fun `info content refresh invokes the pipeline callback and keeps the node`() {
        var refreshed = 0
        val st = state()
        rule.setContent { InfoHost(state = st, onRefresh = { refreshed++ }) }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("刷新订阅").performClick()
        rule.waitForIdle()
        assertEquals(1, refreshed)
        rule.onNodeWithText("Tokyo-01", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `info sheet during loading draws skeletons instead of empty conclusions`() {
        rule.setContent {
            StarveilTheme {
                CompositionLocalProvider(LocalAnimationsEnabled provides false) {
                    HomeInfoSheet(
                        visible = true,
                        state = state(
                            initialLoading = true,
                            selectedNodeName = null,
                            selectedNodeId = null,
                            subscriptionName = null,
                            subscriptionGroupId = null,
                            recentNodes = emptyList(),
                        ),
                        connected = false,
                        nowMs = now,
                        onDismiss = {},
                        onSelectRecent = {},
                        onRefresh = {},
                        onCopyIp = {},
                    )
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("info-skeleton", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("未添加订阅", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithText("未连接", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithText("未选择节点", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `the info layer marks the overlay so the dock words do not ghost through`() {
        val overlay = OverlayState()
        rule.setContent {
            CompositionLocalProvider(LocalOverlayState provides overlay) {
                StarveilTheme {
                    CompositionLocalProvider(LocalAnimationsEnabled provides false) {
                        HomeInfoSheet(
                            visible = true,
                            state = state(),
                            connected = true,
                            nowMs = now,
                            onDismiss = {},
                            onSelectRecent = {},
                            onRefresh = {},
                            onCopyIp = {},
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        assertTrue(overlay.open)
    }

    @Test
    fun `first frame never draws the ring before the content top is measured`() {
        // P2-1: on the first frame the content box has not reported its window
        // top yet. The ring must not appear at the unmeasured (lower) position
        // and then jump; it appears only after the measurement, at 42% of the
        // window, and stays there frame after frame.
        rule.mainClock.autoAdvance = false
        rule.setContent { Host(state()) }
        rule.onNodeWithTag("home-ring").assertDoesNotExist()
        rule.mainClock.advanceTimeByFrame()
        rule.waitForIdle()

        val root = rule.onNodeWithTag("root").getUnclippedBoundsInRoot()
        val rootHeight = (root.bottom - root.top).value
        val face = rule.onNodeWithTag("core-face", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val firstCentre = (face.top.value + face.bottom.value) / 2f
        assertEquals(0.42f, firstCentre / rootHeight, 0.01f)
        if (abs(rootHeight - 800f) < 1f) {
            assertEquals(336f, firstCentre, 1f)
        }
        repeat(5) {
            rule.mainClock.advanceTimeByFrame()
            rule.waitForIdle()
            val later = rule.onNodeWithTag("core-face", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            val laterCentre = (later.top.value + later.bottom.value) / 2f
            assertEquals("ring centre must not jump after the first frame", firstCentre, laterCentre, 0.5f)
        }
    }

    @Test
    fun `home Z12 loading frame golden`() {
        rule.setContent {
            Host(
                state = state(
                    connection = ConnectionState.DISCONNECTED,
                    initialLoading = true,
                    selectedNodeName = null,
                    selectedNodeId = null,
                    health = null,
                    exit = null,
                    exitCountry = null,
                    recentNodes = emptyList(),
                    downlink = 0L,
                    uplink = 0L,
                ),
                stateWord = "加载中",
                primaryAction = PowerAction.WAIT,
            )
        }
        rule.waitForIdle()
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set; the root build sets it for every Test task")
        val dir = File(root, "docs/ui-baselines/z7/home").apply { mkdirs() }
        val actual = drawContent(800)
        val file = File(dir, "home-z7-loading.png")
        if (!file.exists()) {
            file.outputStream().use { actual.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("golden: wrote ${file.absolutePath}")
            return
        }
        val expected = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
            ?: error("cannot read ${file.absolutePath}")
        assertTrue(
            "home-z7-loading.png drifted from its baseline: ${differenceRatio(expected, actual)}",
            differenceRatio(expected, actual) < 0.002,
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
}
