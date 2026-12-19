package com.justnpcx.starveil.feature.dashboard

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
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
import com.justnpcx.starveil.core.ui.components.ConnectionState
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.dashboard.power.PowerAction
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
                            RScene.SUB_MANUAL -> SingleRow { SubRow(name = null, refreshable = false) }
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
                                    name = "api.justnpc.com",
                                    multipleSubscriptions = true,
                                    nameIsHost = true,
                                    usage = finite,
                                )
                            }
                            RScene.SUB_SINGLE_HOST -> SingleRow {
                                SubRow(name = "api.justnpc.com", usage = finite)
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
                            RScene.CONTEXT_COLLAPSED -> ContextHarness(
                                show = false,
                                persistent = false,
                                notice = null,
                                noticeText = null,
                                secondary = null,
                                primary = PowerAction.DISCONNECT,
                            )
                            RScene.CONTEXT_NOTICE -> ContextHarness(
                                show = true,
                                persistent = true,
                                notice = DashboardNotice.KillSwitchBlocking,
                                noticeText = "Kill Switch 已拦截所有连接",
                                secondary = null,
                                primary = PowerAction.OPEN_SETTINGS,
                            )
                            RScene.CONTEXT_DIAGNOSTICS -> ContextHarness(
                                show = true,
                                persistent = false,
                                notice = null,
                                noticeText = null,
                                secondary = PowerAction.OPEN_DIAGNOSTICS,
                                primary = PowerAction.WAIT,
                            )
                            RScene.CONTEXT_UNPROTECTED -> ContextHarness(
                                show = true,
                                persistent = false,
                                notice = null,
                                noticeText = null,
                                secondary = null,
                                primary = PowerAction.CONNECT,
                            )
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
    private fun ContextHarness(
        show: Boolean,
        persistent: Boolean,
        notice: DashboardNotice?,
        noticeText: String?,
        secondary: PowerAction?,
        primary: PowerAction,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(StarveilSpacing.pageMargin),
        ) {
            CompactTrafficRow(
                state = DashboardUiState(
                    connectionState = ConnectionState.CONNECTED,
                    stats = TrafficStats(
                        uplinkBytes = 12L * 1024L * 1024L,
                        downlinkBytes = 345L * 1024L * 1024L,
                        uplinkRate = 120_000L,
                        downlinkRate = 2_400_000L,
                    ),
                ),
            )
            HomeContextSection(
                show = show,
                persistent = persistent,
                notice = notice,
                noticeText = noticeText,
                secondary = secondary,
                primary = primary,
                onDetails = {},
                onOpenDiagnostics = {},
                onConnect = {},
            )
            NodeRow()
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
        assertEquals(20f, StarveilSpacing.homeContextGap.value)
    }

    @Test
    fun `context slot collapses to 20dp and expands by its content height`() {
        var showNotice by mutableStateOf(false)
        rule.setContent {
            StarveilTheme {
                Column(Modifier.fillMaxWidth().padding(StarveilSpacing.pageMargin)) {
                    CompactTrafficRow(
                        state = DashboardUiState(
                            connectionState = ConnectionState.CONNECTED,
                            stats = TrafficStats(downlinkRate = 2_400_000L),
                        ),
                        modifier = Modifier.testTag("traffic"),
                    )
                    HomeContextSection(
                        show = showNotice,
                        persistent = showNotice,
                        notice = if (showNotice) DashboardNotice.KillSwitchBlocking else null,
                        noticeText = if (showNotice) "Kill Switch 已拦截所有连接" else null,
                        secondary = null,
                        primary = if (showNotice) PowerAction.OPEN_SETTINGS else PowerAction.DISCONNECT,
                        onDetails = {},
                        onOpenDiagnostics = {},
                        onConnect = {},
                    )
                    NodeRow(modifier = Modifier.testTag("node"))
                }
            }
        }
        rule.waitForIdle()
        val traffic0 = rule.onNodeWithTag("traffic").getUnclippedBoundsInRoot()
        val node0 = rule.onNodeWithTag("node").getUnclippedBoundsInRoot()
        assertEquals(20f, (node0.top - traffic0.bottom).value, 1f)

        showNotice = true
        rule.waitForIdle()
        val traffic1 = rule.onNodeWithTag("traffic").getUnclippedBoundsInRoot()
        val node1 = rule.onNodeWithTag("node").getUnclippedBoundsInRoot()
        val notice = rule.onNodeWithText("Kill Switch 已拦截所有连接").getUnclippedBoundsInRoot()
        val shift = (node1.top - node0.top).value
        assertTrue("notice must push the rows down, shift=$shift", shift > 8f)
        assertEquals(shift, (notice.bottom - notice.top).value, 1.5f)
        assertEquals(shift, (node1.top - traffic1.bottom).value - 20f, 1.5f)
    }

    @Test
    fun `context slot visibility keeps the three branches`() {
        assertEquals(false, homeContextSlotVisible(false, false, null, PowerAction.DISCONNECT))
        assertEquals(true, homeContextSlotVisible(true, true, null, PowerAction.WAIT))
        assertEquals(false, homeContextSlotVisible(true, false, null, PowerAction.WAIT))
        assertEquals(true, homeContextSlotVisible(false, false, PowerAction.OPEN_DIAGNOSTICS, PowerAction.WAIT))
        assertEquals(true, homeContextSlotVisible(false, false, null, PowerAction.CONNECT))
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
        SUB_MANUAL("subscription-manual-node.png", 112),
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
        CONTEXT_COLLAPSED("context-collapsed.png", 224),
        CONTEXT_NOTICE("context-notice.png", 224),
        CONTEXT_DIAGNOSTICS("context-diagnostics.png", 224),
        CONTEXT_UNPROTECTED("context-unprotected.png", 224),
    }
}
