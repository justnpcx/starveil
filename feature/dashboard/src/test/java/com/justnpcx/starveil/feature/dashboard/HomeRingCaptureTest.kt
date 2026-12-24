package com.justnpcx.starveil.feature.dashboard

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.network.ExitInfo
import com.justnpcx.starveil.core.kernel.TrafficStats
import com.justnpcx.starveil.core.model.AvailabilityBand
import com.justnpcx.starveil.core.model.LatencySample
import com.justnpcx.starveil.core.model.NodeHealth
import com.justnpcx.starveil.core.model.SubscriptionUserInfo
import com.justnpcx.starveil.core.ui.components.ConnectionState
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled
import com.justnpcx.starveil.feature.dashboard.power.PowerAction
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** E2: landscape ring-top clamp and portrait zero-change evidence. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeRingCaptureTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.12-e-2026-12-24").apply { mkdirs() }
    }

    private val now = 1_700_000_000_000L

    private fun state() = DashboardUiState(
        connectionState = ConnectionState.CONNECTED,
        initialLoading = false,
        selectedNodeName = "Tokyo-01",
        selectedNodeId = 1L,
        health = NodeHealth(
            samples = listOf(LatencySample(now, 317L)),
            emaMs = 317L,
            availabilityPct = 100f,
            band = AvailabilityBand.GOOD,
            collecting = false,
        ),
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
        exit = ExitInfo("203.0.113.42", 80L, now - 5_000L),
        exitCountry = "US",
        recentNodes = emptyList(),
        stats = TrafficStats(downlinkRate = 2_400_000L, uplinkRate = 120_000L),
    )

    private fun capture(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Composable
    private fun Home(state: DashboardUiState) {
        StarveilTheme(darkTheme = false, pureBlack = false) {
            CompositionLocalProvider(LocalAnimationsEnabled provides false) {
                HomeContent(
                    state = state,
                    stateWord = "已连接",
                    actionDesc = "点按断开。",
                    primaryAction = PowerAction.DISCONNECT,
                    onRingClick = {},
                    onRingLongClick = {},
                    onOpenInfo = {},
                )
            }
        }
    }

    @Test
    fun `portrait keeps the 1_0_11 geometry exactly`() {
        rule.setContent {
            val base = LocalDensity.current
            val statusBar = with(base) { WindowInsets.statusBars.getTop(this).toDp() }
            val contentTop = statusBar + StarveilSpacing.topBarHeight
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(StarveilColors.bg)
                    .testTag("root"),
            ) {
                Box(modifier = Modifier.fillMaxSize().padding(top = contentTop)) {
                    Home(state())
                }
            }
        }
        rule.waitForIdle()
        val root = rule.onNodeWithTag("root").getUnclippedBoundsInRoot()
        val rootHeight = (root.bottom - root.top).value
        val face = rule.onNodeWithTag("core-face", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals(220f, (face.right - face.left).value, 1.5f)
        val ringCentre = (face.top.value + face.bottom.value) / 2f
        assertEquals(0.42f, ringCentre / rootHeight, 0.01f)
        val visual = rule.onNodeWithTag("home-node-row-visual", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals(32f, visual.top.value - face.bottom.value, 1f)
        assertEquals(44f, (visual.bottom - visual.top).value, 0.5f)
        val hit = rule.onNodeWithTag("home-node-row").getUnclippedBoundsInRoot()
        assertEquals(48f, (hit.bottom - hit.top).value, 0.5f)
        capture("e2-home-portrait-360x800")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w873dp-h393dp-land-xxhdpi")
    fun `landscape 393 window clamps ring top and keeps the name row above the handle reserve`() {
        rule.setContent {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(StarveilColors.bg)
                    .testTag("root"),
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = Dp(92f))
                        .height(Dp(247f))
                        .fillMaxWidth()
                        .testTag("content"),
                ) {
                    Home(state())
                }
            }
        }
        rule.waitForIdle()
        val content = rule.onNodeWithTag("content").getUnclippedBoundsInRoot()
        val contentHeight = (content.bottom - content.top).value
        val face = rule.onNodeWithTag("core-face", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val diameter = (face.right - face.left).value
        assertEquals(diameter, (face.bottom - face.top).value, 1.5f)
        assertTrue("diameter $diameter must be in 96..120", diameter in 96f..120f)
        assertTrue("ring top ${face.top.value} must not go above content top ${content.top.value}",
            face.top.value >= content.top.value - 0.5f)
        val visual = rule.onNodeWithTag("home-node-row-visual", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals(16f, visual.top.value - face.bottom.value, 1f)
        assertTrue(
            "name row bottom ${visual.bottom.value} must clear content bottom $content.top.value + $contentHeight - 56",
            visual.bottom.value <= content.top.value + contentHeight - 56f + 1f,
        )
        capture("e2-home-landscape-393x247")
    }
}
