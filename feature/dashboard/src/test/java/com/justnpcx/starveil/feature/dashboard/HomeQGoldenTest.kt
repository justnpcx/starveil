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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.AvailabilityBand
import com.justnpcx.starveil.core.model.NodeHealth
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.SubscriptionUserInfo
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
 * Q-round home screenshots at a real 360dp phone width, in Simplified Chinese.
 *
 * The three rows are the components [DashboardScreen] places: NodeCard,
 * SubscriptionCard and HistoryPair. Baselines live in
 * `docs/ui-baselines/q-round/`; the first run writes them, later runs compare
 * with the same channel tolerance the other goldens use.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeQGoldenTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun utc() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    private val baselineDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set; the root build sets it for every Test task")
        File(root, "docs/ui-baselines/q-round").apply { mkdirs() }
    }

    private val now = 1_700_000_000_000L

    private val health = NodeHealth(
        samples = emptyList(),
        emaMs = 317,
        availabilityPct = 100f,
        band = AvailabilityBand.GOOD,
        collecting = false,
    )

    private fun nodeProfile(id: Long, name: String, type: ProfileType = ProfileType.VLESS) = Profile(
        id = id,
        name = name,
        type = type,
        server = "node$id.example",
        port = 443,
        country = "JP",
    )

    private val historyA = RecentNodeUi(
        profile = nodeProfile(11, "Osaka-02"),
        health = health.copy(emaMs = 142),
        atEpochMs = now - 30 * 3_600_000L,
        subscriptionName = "My Subscription",
    )
    private val historyB = RecentNodeUi(
        profile = nodeProfile(12, "Seoul-Edge-01", ProfileType.VMESS),
        health = null,
        atEpochMs = 0L,
        subscriptionName = "My Subscription",
    )
    private val historyLong = RecentNodeUi(
        profile = nodeProfile(13, "Ultra-Long-History-Node-Name-Tokyo-Reality-Edge-01:443"),
        health = health.copy(emaMs = 1288),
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
        uploadBytes = 0,
        downloadBytes = 0,
        totalBytes = 1024L * 1024L * 1024L * 1024L,
        expireEpochSeconds = (now / 1_000L) + 365L * 86_400L,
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
        name: String = "🇺🇸 Tokyo-01",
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
            protocol = ProfileType.VLESS,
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
    fun `home Q round baselines`() {
        var scene by mutableStateOf(QScene.HOME_CONNECTED)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = scene.dark, pureBlack = scene.black) {
                CompositionLocalProvider(
                    LocalDensity provides Density(base.density, scene.fontScale),
                ) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        when (scene) {
                            QScene.HOME_CONNECTED -> HomeRows(
                                node = { NodeRow() },
                                sub = { SubRow() },
                                history = listOf(historyA, historyB),
                            )
                            QScene.HOME_DISCONNECTED -> HomeRows(
                                node = {
                                    NodeRow(
                                        connected = false,
                                        exitAddress = "203.0.113.42",
                                        exitAt = now - 5_000L,
                                    )
                                },
                                sub = { SubRow() },
                                history = listOf(historyA, historyB),
                            )
                            QScene.HOME_CONNECTING -> HomeRows(
                                node = { NodeRow(connecting = true, exitAddress = null, exitAt = null) },
                                sub = { SubRow() },
                                history = listOf(historyA, historyB),
                            )
                            QScene.FRESH -> SingleRow { NodeRow() }
                            QScene.STALE -> SingleRow {
                                NodeRow(exitAt = now - 5 * 60_000L)
                            }
                            QScene.FAILED -> SingleRow {
                                NodeRow(exitAddress = null, exitAt = null, probeFailed = true)
                            }
                            QScene.SUB_UNLIMITED -> SingleRow { SubRow() }
                            QScene.SUB_FINITE -> SingleRow {
                                SubRow(
                                    usage = finite,
                                    refreshedAt = now - 30_000L,
                                )
                            }
                            QScene.SUB_TODAY -> SingleRow {
                                SubRow(
                                    usage = null,
                                    todayUsed = 3L * 1024L * 1024L * 1024L,
                                    refreshedAt = now - 2 * 60_000L,
                                )
                            }
                            QScene.SUB_EXPIRE_UNKNOWN -> SingleRow {
                                SubRow(usage = quotaNoExpire)
                            }
                            QScene.SUB_MANUAL -> SingleRow { SubRow(name = null, refreshable = false) }
                            QScene.SUB_REFRESHING -> SingleRow {
                                SubRow(refreshing = true)
                            }
                            QScene.SUB_UPDATING -> SingleRow {
                                SubRow(usage = finite, updating = true)
                            }
                            QScene.HISTORY_EMPTY -> SingleRow {
                                HistoryPair(nodes = emptyList(), onSelect = {}, nowMs = now)
                            }
                            QScene.HISTORY_ONE -> SingleRow {
                                HistoryPair(nodes = listOf(historyA), onSelect = {}, nowMs = now)
                            }
                            QScene.HISTORY_TWO -> SingleRow {
                                HistoryPair(nodes = listOf(historyA, historyB), onSelect = {}, nowMs = now)
                            }
                            QScene.PRESSURE_NAME -> SingleRow {
                                NodeRow(name = "🇺🇸 Ultra-Long-Node-Name-With-Many-Segments-Tokyo-Reality-Edge-01-443")
                            }
                            QScene.PRESSURE_IPV6 -> SingleRow {
                                NodeRow(exitAddress = "2001:0db8:85a3:0000:0000:8a2e:0370:7334")
                            }
                            QScene.PRESSURE_QUOTA -> SingleRow {
                                SubRow(usage = finite)
                            }
                            QScene.PRESSURE_SUB_NAME -> SingleRow {
                                SubRow(name = "Super-Long-Subscription-Name-For-Pressure-Testing-2026")
                            }
                            QScene.PRESSURE_HISTORY -> SingleRow {
                                HistoryPair(
                                    nodes = listOf(historyLong, historyA),
                                    onSelect = {},
                                    nowMs = now,
                                )
                            }
                            QScene.PRESSURE_FONT_1_3 -> HomeRows(
                                node = { NodeRow() },
                                sub = { SubRow(usage = finite) },
                                history = listOf(historyA, historyB),
                            )
                            QScene.INFINITY_DAY -> SingleRow { SubRow() }
                            QScene.INFINITY_NIGHT -> SingleRow { SubRow() }
                            QScene.INFINITY_BLACK -> SingleRow { SubRow() }
                            QScene.HOME_DARK -> HomeRows(
                                node = { NodeRow() },
                                sub = { SubRow() },
                                history = listOf(historyA, historyB),
                            )
                            QScene.HOME_BLACK -> HomeRows(
                                node = { NodeRow() },
                                sub = { SubRow() },
                                history = listOf(historyA, historyB),
                            )
                        }
                    }
                }
            }
        }
        for (candidate in QScene.entries) {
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
                    history = listOf(historyA, historyB),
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
        // 16 top margin + 80 + 8 + 80 + 8 + 80 = 272; the block itself is 256.
        assertEquals(272f, history.bottom.value, 0.5f)
        assertEquals(256f, (history.bottom - node.top).value, 0.5f)
    }

    @Test
    fun `freshness states carry the right words and disconnected hides the old exit`() {
        var scene by mutableStateOf(QScene.FRESH)
        rule.setContent {
            StarveilTheme {
                Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    when (scene) {
                        QScene.FRESH -> SingleRow { NodeRow() }
                        QScene.STALE -> SingleRow { NodeRow(exitAt = now - 5 * 60_000L) }
                        QScene.FAILED -> SingleRow {
                            NodeRow(exitAddress = null, exitAt = null, probeFailed = true)
                        }
                        QScene.HOME_DISCONNECTED -> SingleRow {
                            NodeRow(connected = false, exitAddress = "203.0.113.42")
                        }
                        else -> Unit
                    }
                }
            }
        }
        scene = QScene.FRESH
        rule.waitForIdle()
        rule.onNodeWithText("203.0.113.42").assertExists()
        rule.onNodeWithText("刚刚", substring = true).assertDoesNotExist()
        rule.onNodeWithText("分钟前", substring = true).assertDoesNotExist()

        scene = QScene.STALE
        rule.waitForIdle()
        rule.onNodeWithText("5 分钟前", substring = true).assertExists()

        scene = QScene.FAILED
        rule.waitForIdle()
        rule.onNodeWithText("检测失败", substring = true).assertExists()

        scene = QScene.HOME_DISCONNECTED
        rule.waitForIdle()
        rule.onNodeWithText("203.0.113.42", substring = true).assertDoesNotExist()
        rule.onNodeWithText("未连接", substring = true).assertExists()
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

    private enum class QScene(
        val fileName: String,
        val heightDp: Int,
        val dark: Boolean = false,
        val black: Boolean = false,
        val fontScale: Float = 1f,
    ) {
        HOME_CONNECTED("home-three-rows-connected.png", 288),
        HOME_DISCONNECTED("home-three-rows-disconnected.png", 288),
        HOME_CONNECTING("home-three-rows-connecting.png", 288),
        FRESH("node-fresh.png", 112),
        STALE("node-stale.png", 112),
        FAILED("node-failed.png", 112),
        SUB_UNLIMITED("subscription-unlimited.png", 112),
        SUB_FINITE("subscription-finite.png", 112),
        SUB_TODAY("subscription-today-used.png", 112),
        SUB_EXPIRE_UNKNOWN("subscription-expire-not-provided.png", 112),
        SUB_MANUAL("subscription-manual-node.png", 112),
        SUB_REFRESHING("subscription-refreshing.png", 112),
        SUB_UPDATING("subscription-updating.png", 112),
        HISTORY_EMPTY("history-empty.png", 112),
        HISTORY_ONE("history-one.png", 112),
        HISTORY_TWO("history-two.png", 112),
        PRESSURE_NAME("pressure-long-node-name.png", 112),
        PRESSURE_IPV6("pressure-full-ipv6.png", 112),
        PRESSURE_QUOTA("pressure-1024gb-365d.png", 112),
        PRESSURE_SUB_NAME("pressure-long-subscription-name.png", 112),
        PRESSURE_HISTORY("pressure-long-history-name.png", 112),
        PRESSURE_FONT_1_3("pressure-font-1.3.png", 288, fontScale = 1.3f),
        INFINITY_DAY("infinity-day.png", 112),
        INFINITY_NIGHT("infinity-night.png", 112, dark = true),
        INFINITY_BLACK("infinity-black.png", 112, dark = true, black = true),
        HOME_DARK("home-three-rows-dark.png", 288, dark = true),
        HOME_BLACK("home-three-rows-black.png", 288, dark = true, black = true),
    }
}
