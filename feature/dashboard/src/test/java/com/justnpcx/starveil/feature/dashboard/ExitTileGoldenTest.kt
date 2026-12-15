package com.justnpcx.starveil.feature.dashboard

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.network.ExitInfo
import com.justnpcx.starveil.core.data.preferences.ExitSnapshot
import com.justnpcx.starveil.core.ui.components.ConnectionState
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The exit tile's three states plus IPv6, pinned as a picture and by text.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExitTileGoldenTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val baselineDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set; the root build sets it for every Test task")
        File(root, "docs/ui-baselines").apply { mkdirs() }
    }

    @Test
    fun `the exit tile keeps its three states and ipv6 middle ellipsis`() {
        val now = 1_700_000_000_000L
        val states = listOf(
            DashboardUiState(connectionState = ConnectionState.DISCONNECTED),
            DashboardUiState(
                connectionState = ConnectionState.DISCONNECTED,
                lastExit = ExitSnapshot("203.0.113.42", 123, now - 60_000),
            ),
            DashboardUiState(
                connectionState = ConnectionState.CONNECTED,
                exit = ExitInfo("198.51.100.7", 42, now),
            ),
            DashboardUiState(
                connectionState = ConnectionState.CONNECTED,
                exit = ExitInfo("2605:52c0:1:2:3:4:feb7:9f11", 42, now),
            ),
        )
        rule.setContent {
            StarveilTheme {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg)
                        .padding(StarveilSpacing.pageMargin),
                    verticalArrangement = Arrangement.spacedBy(StarveilSpacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    states.forEach { state ->
                        Box(modifier = Modifier.fillMaxWidth(0.725f)) {
                            ExitTile(
                                state = state,
                                verified = state.connectionState == ConnectionState.CONNECTED,
                                region = null,
                                onCopy = {},
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("No exit record").assertExists()
        rule.onNodeWithText("203.0.113.42").assertExists()
        rule.onNodeWithText("198.51.100.7").assertExists()
        rule.onNodeWithText("2605:52c0:…:feb7:9f11").assertExists()

        val actual = drawDecorView()
        val file = File(baselineDir, "exit-tiles.png")
        if (!file.exists()) {
            file.outputStream().use { actual.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("golden: wrote ${file.absolutePath}")
            return
        }
        val expected = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
            ?: error("cannot read ${file.absolutePath}")
        assertTrue(
            "exit tile layout drifted from ${file.name}",
            differenceRatio(expected, actual) < 0.02,
        )
    }

    private fun drawDecorView(): Bitmap {
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 320
        val height = view.height.takeIf { it > 0 } ?: 470
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bitmap))
        return bitmap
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
            val dr = kotlin.math.abs((x shr 16 and 0xFF) - (y shr 16 and 0xFF))
            val dg = kotlin.math.abs((x shr 8 and 0xFF) - (y shr 8 and 0xFF))
            val db = kotlin.math.abs((x and 0xFF) - (y and 0xFF))
            if (dr > 8 || dg > 8 || db > 8) different++
        }
        return different.toDouble() / pa.size
    }
}
