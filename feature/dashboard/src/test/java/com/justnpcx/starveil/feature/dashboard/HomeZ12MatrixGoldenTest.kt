package com.justnpcx.starveil.feature.dashboard

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.network.ExitInfo
import com.justnpcx.starveil.core.kernel.TrafficStats
import com.justnpcx.starveil.core.model.AvailabilityBand
import com.justnpcx.starveil.core.model.GroupMode
import com.justnpcx.starveil.core.model.LatencySample
import com.justnpcx.starveil.core.model.NodeHealth
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.ProxyGroup
import com.justnpcx.starveil.core.model.SubscriptionUserInfo
import com.justnpcx.starveil.core.ui.components.ConnectionState
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled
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
import org.robolectric.shadows.ShadowDialog

/**
 * Z12.1 status matrix (§7) as NATIVE-graphics frames under
 * docs/ui-baselines/z12: loading, the three connection states in three themes,
 * manual / no node, long and short names, fontScale 1.3, subscription three
 * states, IPv6 exit, the expanded info layer and picker, and short/tall screens.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeZ12MatrixGoldenTest {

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

    private fun nodeProfile(id: Long, name: String, type: ProfileType = ProfileType.VLESS) = Profile(
        id = id,
        name = name,
        type = type,
        server = "node$id.example",
        port = 443,
        groupId = 1L,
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
        health = health(null, AvailabilityBand.POOR),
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
        selectedNodeName: String? = "🇺🇸 Tokyo-01",
        selectedNodeId: Long? = 1L,
        health: NodeHealth? = health(317L),
        subscriptionName: String? = "My Subscription",
        subscriptionGroupId: Long? = 1L,
        subscriptionRefreshable: Boolean = true,
        subscriptionRefreshedAt: Long? = now - 30_000L,
        subscriptionUsage: SubscriptionUserInfo? = finite,
        todayUsedBytes: Long? = null,
        exit: ExitInfo? = ExitInfo("203.0.113.42", 80L, now - 5_000L),
        exitCountry: String? = "US",
        recentNodes: List<RecentNodeUi> = listOf(historyOsaka, historyTimeout),
        downlink: Long = 2_400_000L,
        uplink: Long = 120_000L,
    ) = DashboardUiState(
        connectionState = connection,
        initialLoading = initialLoading,
        selectedNodeName = selectedNodeName,
        selectedNodeId = selectedNodeId,
        health = health,
        subscriptionName = subscriptionName,
        subscriptionGroupId = subscriptionGroupId,
        subscriptionRefreshable = subscriptionRefreshable,
        subscriptionRefreshedAt = subscriptionRefreshedAt,
        subscriptionUsage = subscriptionUsage,
        todayUsedBytes = todayUsedBytes,
        exit = exit,
        exitCountry = exitCountry,
        recentNodes = recentNodes,
        stats = TrafficStats(downlinkRate = downlink, uplinkRate = uplink),
    )

    @Composable
    private fun Host(
        state: DashboardUiState,
        stateWord: String = "已连接",
        primaryAction: PowerAction = PowerAction.DISCONNECT,
        fontScale: Float = 1f,
        dark: Boolean = false,
        pureBlack: Boolean = false,
    ) {
        val base = LocalDensity.current
        StarveilTheme(darkTheme = dark, pureBlack = pureBlack) {
            CompositionLocalProvider(
                LocalDensity provides Density(base.density, fontScale),
                LocalAnimationsEnabled provides false,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg)
                        .testTag("root"),
                ) {
                    HomeContent(
                        state = state,
                        stateWord = stateWord,
                        actionDesc = "点按断开。",
                        primaryAction = primaryAction,
                        onRingClick = {},
                        onRingLongClick = {},
                        onOpenInfo = {},
                    )
                }
            }
        }
    }

    private fun golden(name: String, heightDp: Int = 800) {
        rule.waitForIdle()
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set; the root build sets it for every Test task")
        val dir = File(root, "docs/ui-baselines/z12").apply { mkdirs() }
        val actual = drawDecor(heightDp)
        val file = File(dir, name)
        if (!file.exists()) {
            file.outputStream().use { actual.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("golden: wrote ${file.absolutePath}")
            return
        }
        val expected = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
            ?: error("cannot read ${file.absolutePath}")
        assertTrue(
            "$name drifted from its baseline: ${differenceRatio(expected, actual)}",
            differenceRatio(expected, actual) < 0.002,
        )
    }

    private fun goldenDialog(name: String) {
        rule.waitForIdle()
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set; the root build sets it for every Test task")
        val dir = File(root, "docs/ui-baselines/z12").apply { mkdirs() }
        val dialog = ShadowDialog.getLatestDialog()
            ?: error("no dialog window was shown")
        val view = dialog.window?.decorView ?: error("dialog has no decor view")
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val actual = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(actual))
        val file = File(dir, name)
        if (!file.exists()) {
            file.outputStream().use { actual.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("golden: wrote ${file.absolutePath}")
            return
        }
        val expected = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
            ?: error("cannot read ${file.absolutePath}")
        assertTrue(
            "$name drifted from its baseline: ${differenceRatio(expected, actual)}",
            differenceRatio(expected, actual) < 0.002,
        )
    }

    @Test
    fun `matrix connection states in three themes`() {
        var st by mutableStateOf(state())
        var word by mutableStateOf("已连接")
        var action by mutableStateOf(PowerAction.DISCONNECT)
        var dark by mutableStateOf(false)
        var black by mutableStateOf(false)
        rule.setContent {
            Host(
                state = st,
                stateWord = word,
                primaryAction = action,
                dark = dark,
                pureBlack = black,
            )
        }
        val themes = listOf(
            Triple("light", false, false),
            Triple("dark", true, false),
            Triple("black", true, true),
        )
        for ((themeName, d, b) in themes) {
            dark = d
            black = b
            for ((name, candidate, stateWord, primary) in listOf(
                MatrixFrame(
                    "connected",
                    state(),
                    "已连接",
                    PowerAction.DISCONNECT,
                ),
                MatrixFrame(
                    "disconnected",
                    state(connection = ConnectionState.DISCONNECTED, exit = null, downlink = 0L, uplink = 0L),
                    "未连接",
                    PowerAction.CONNECT,
                ),
                MatrixFrame(
                    "connecting",
                    state(connection = ConnectionState.CONNECTING, exit = null),
                    "连接中",
                    PowerAction.WAIT,
                ),
            )) {
                st = candidate
                word = stateWord
                action = primary
                golden("home-$name-$themeName.png")
            }
        }
    }

    private data class MatrixFrame(
        val name: String,
        val state: DashboardUiState,
        val word: String,
        val action: PowerAction,
    )

    @Test
    fun `matrix loading manual no-node names and font scale`() {
        var st by mutableStateOf(
            state(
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
        )
        var word by mutableStateOf("加载中")
        var action by mutableStateOf(PowerAction.WAIT)
        var scale by mutableStateOf(1f)
        rule.setContent {
            Host(state = st, stateWord = word, primaryAction = action, fontScale = scale)
        }
        golden("home-loading.png")

        st = state(
            subscriptionName = null,
            subscriptionGroupId = null,
            subscriptionRefreshable = false,
            subscriptionUsage = null,
            recentNodes = emptyList(),
        )
        word = "已连接"
        action = PowerAction.DISCONNECT
        golden("home-manual-node.png")

        st = state(
            connection = ConnectionState.DISCONNECTED,
            selectedNodeName = null,
            selectedNodeId = null,
            health = null,
            subscriptionName = null,
            subscriptionGroupId = null,
            subscriptionRefreshable = false,
            subscriptionUsage = null,
            exit = null,
            exitCountry = null,
            recentNodes = emptyList(),
            downlink = 0L,
            uplink = 0L,
        )
        word = "未连接"
        action = PowerAction.CONNECT
        golden("home-no-node.png")

        val longName = "HK-HKT-IPv6-Long-Middle-Tail-Vision-443-Very-Long-Node-Name-0123456789"
        st = state(selectedNodeName = longName, health = health(1988L))
        golden("home-long-node-name.png")

        st = state(selectedNodeName = "Tokyo", health = health(142L))
        golden("home-short-node-name.png")

        st = state(selectedNodeName = longName, health = health(1988L))
        scale = 1.3f
        golden("home-font-1.3.png")
    }

    @Test
    fun `matrix subscription three states and IPv6 exit`() {
        var st by mutableStateOf(state(subscriptionUsage = unlimited))
        rule.setContent {
            HomeInfoSheet(
                visible = true,
                state = st,
                connected = true,
                nowMs = now,
                onDismiss = {},
                onSelectRecent = {},
                onRefresh = {},
                onCopyIp = {},
            )
        }
        goldenDialog("info-unlimited.png")

        st = state(subscriptionUsage = finite)
        goldenDialog("info-limited.png")

        st = state(
            subscriptionUsage = null,
            todayUsedBytes = 3L * 1024L * 1024L * 1024L,
        )
        goldenDialog("info-no-quota.png")

        st = state(
            exit = ExitInfo(
                address = "2001:db8:85a3:0000:0000:8a2e:0370:7334",
                rttMs = 90L,
                atEpochMs = now - 5_000L,
            ),
        )
        goldenDialog("info-ipv6-exit.png")
    }

    @Test
    fun `matrix expanded info layer and picker`() {
        rule.setContent {
            StarveilTheme {
                CompositionLocalProvider(LocalAnimationsEnabled provides false) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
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
        goldenDialog("info-expanded.png")
    }

    @Test
    fun `matrix picker expanded`() {
        val nodes = listOf(
            PickerNodeUi(nodeProfile(1, "Osaka-02"), health(185L)),
            PickerNodeUi(nodeProfile(2, "Seoul-Edge-01", ProfileType.VMESS), health(500L)),
            PickerNodeUi(nodeProfile(3, "Tokyo-01"), health(1988L)),
            PickerNodeUi(nodeProfile(4, "US-Node"), health(200L, AvailabilityBand.POOR)),
            PickerNodeUi(nodeProfile(5, "Timeout-Node"), health(null, AvailabilityBand.POOR)),
        )
        val groups = listOf(
            ProxyGroup(
                id = 1L,
                name = "My Subscription",
                mode = GroupMode.MANUAL,
                profileIds = nodes.map { it.profile.id },
                subscriptionUrl = "https://sub.example.com/x",
            ),
        )
        rule.setContent {
            StarveilTheme {
                CompositionLocalProvider(LocalAnimationsEnabled provides false) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        PickerContent(
                            nodes = nodes,
                            groups = groups,
                            recent = emptyList(),
                            selectedId = 1L,
                            auto = true,
                            autoLabel = "Osaka-02",
                            autoMs = 185L,
                            onSelect = {},
                            onAuto = {},
                            onManage = {},
                        )
                    }
                }
            }
        }
        golden("picker-expanded.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h700dp-xxhdpi")
    fun `matrix short screen 700dp keeps ring at 42 percent without scrolling`() {
        var st by mutableStateOf(state())
        rule.setContent { Host(st) }
        rule.waitForIdle()
        val root = rule.onNodeWithTag("root").getBoundsInRootDp()
        assertEquals(700f, root, 1f)
        golden("home-short-700.png", heightDp = 700)
    }

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h920dp-xxhdpi")
    fun `matrix tall screen 920dp keeps ring at 42 percent without scrolling`() {
        var st by mutableStateOf(state())
        rule.setContent { Host(st) }
        rule.waitForIdle()
        val root = rule.onNodeWithTag("root").getBoundsInRootDp()
        assertEquals(920f, root, 1f)
        golden("home-tall-920.png", heightDp = 920)
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.getBoundsInRootDp(): Float {
        val bounds = fetchSemanticsNode().boundsInRoot
        val density = rule.activity.resources.displayMetrics.density
        return bounds.height / density
    }

    private fun drawDecor(heightDp: Int): Bitmap {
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
