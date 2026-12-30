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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.network.ExitInfo
import com.justnpcx.starveil.core.kernel.TrafficStats
import com.justnpcx.starveil.core.model.AvailabilityBand
import com.justnpcx.starveil.core.model.LatencySample
import com.justnpcx.starveil.core.model.NodeHealth
import com.justnpcx.starveil.core.model.SubscriptionUserInfo
import com.justnpcx.starveil.core.model.ThemeColor
import com.justnpcx.starveil.core.ui.components.ConnectionState
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled
import com.justnpcx.starveil.feature.dashboard.power.PowerAction
import java.io.File
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Z13 frames under docs/ui-baselines/z13: the five theme colours on the home
 * halo, the four node-name widths, and the connected/disconnected pair that
 * proves the latency line keeps its height without a visible placeholder.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeZ13GoldenTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun utc() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    private val now = 1_700_000_000_000L

    private fun health(ms: Long?) = NodeHealth(
        samples = if (ms == null) listOf(LatencySample(now, -1L)) else emptyList(),
        emaMs = ms,
        availabilityPct = 100f,
        band = AvailabilityBand.GOOD,
        collecting = false,
    )

    private fun state(
        connection: ConnectionState = ConnectionState.CONNECTED,
        nodeName: String? = "Tokyo-01",
        health: NodeHealth? = health(317L),
    ) = DashboardUiState(
        connectionState = connection,
        initialLoading = false,
        selectedNodeName = nodeName,
        selectedNodeId = if (nodeName == null) null else 1L,
        health = health,
        subscriptionName = "My Subscription",
        subscriptionGroupId = 1L,
        subscriptionRefreshable = true,
        subscriptionRefreshedAt = now - 30_000L,
        subscriptionUsage = SubscriptionUserInfo(
            uploadBytes = 40L * 1024L * 1024L * 1024L,
            downloadBytes = 74L * 1024L * 1024L * 1024L,
            totalBytes = 200L * 1024L * 1024L * 1024L,
            expireEpochSeconds = (now / 1_000L) + 128L * 86_400L,
            expireNever = false,
        ),
        exit = if (connection == ConnectionState.DISCONNECTED) {
            null
        } else {
            ExitInfo("203.0.113.42", 80L, now - 5_000L)
        },
        exitCountry = "US",
        recentNodes = emptyList(),
        stats = TrafficStats(
            downlinkRate = if (connection == ConnectionState.CONNECTED) 2_400_000L else 0L,
            uplinkRate = if (connection == ConnectionState.CONNECTED) 120_000L else 0L,
        ),
    )

    @Composable
    private fun Host(
        state: DashboardUiState,
        stateWord: String = "已连接",
        primaryAction: PowerAction = PowerAction.DISCONNECT,
        themeColor: ThemeColor = ThemeColor.DEFAULT,
    ) {
        StarveilTheme(darkTheme = false, pureBlack = false, themeColor = themeColor) {
            CompositionLocalProvider(LocalAnimationsEnabled provides false) {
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

    @Test
    fun `five theme colours drive the home halo and ring`() {
        var theme by mutableStateOf(ThemeColor.INK_BLUE)
        rule.setContent { Host(state = state(), themeColor = theme) }
        for (color in ThemeColor.entries) {
            theme = color
            golden("home-theme-${color.name.lowercase()}.png")
        }
    }

    @Test
    fun `node name row has four widths and a fixed latency axis`() {
        var name by mutableStateOf("Tokyo")
        rule.setContent { Host(state = state(nodeName = name)) }
        val frames = listOf(
            "short" to "Tokyo",
            "medium" to "Tokyo-01-Narita",
            "long" to "HK-HKT-IPv6-Long-Middle-Tail-Vision-443",
            "too-long" to "HK-HKT-IPv6-Long-Middle-Tail-Vision-443-Very-Long-Node-Name-0123456789",
        )
        for ((label, value) in frames) {
            name = value
            golden("home-node-name-$label.png")
        }
    }

    @Test
    fun `connected and disconnected keep the same name row position`() {
        var connected by mutableStateOf(true)
        rule.setContent {
            Host(
                state = if (connected) {
                    state()
                } else {
                    state(connection = ConnectionState.DISCONNECTED)
                },
                stateWord = if (connected) "已连接" else "未连接",
                primaryAction = if (connected) PowerAction.DISCONNECT else PowerAction.CONNECT,
            )
        }
        golden("home-node-name-connected.png")
        connected = false
        golden("home-node-name-disconnected.png")
    }

    private fun golden(name: String) {
        rule.waitForIdle()
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set; the root build sets it for every Test task")
        val dir = File(root, "docs/ui-baselines/z13").apply { mkdirs() }
        val actual = drawDecor()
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

    private fun drawDecor(): Bitmap {
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val full = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(full))
        val density = rule.activity.resources.displayMetrics.density
        val crop = (800 * density).roundToInt().coerceIn(1, height)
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
