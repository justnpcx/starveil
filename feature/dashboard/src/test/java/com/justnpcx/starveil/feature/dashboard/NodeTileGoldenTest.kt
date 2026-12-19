package com.justnpcx.starveil.feature.dashboard

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.AvailabilityBand
import com.justnpcx.starveil.core.model.NodeHealth
import com.justnpcx.starveil.core.model.ProfileType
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
 * The Q-round node card: 44dp icon circle, 17.5sp name with the tail kept,
 * 12.5sp subline, and the fixed 64dp pill, at its real 80dp height.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NodeTileGoldenTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val baselineDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set; the root build sets it for every Test task")
        File(root, "docs/ui-baselines").apply { mkdirs() }
    }

    @Test
    fun `the node card keeps icon, name, subline and reading`() {
        val now = 1_700_000_000_000L
        val health = NodeHealth(
            samples = emptyList(),
            emaMs = 317,
            availabilityPct = 100f,
            band = AvailabilityBand.GOOD,
            collecting = false,
        )
        rule.setContent {
            StarveilTheme {
                Box(modifier = Modifier.fillMaxWidth().height(StarveilSpacing.homeRowHeight)) {
                    NodeCard(
                        name = "🇺🇸 Tokyo-01",
                        protocol = ProfileType.VLESS,
                        health = health,
                        auto = false,
                        connected = true,
                        connecting = false,
                        exitAddress = "203.0.113.42",
                        exitAtEpochMs = now - 5_000,
                        exitProbeFailed = false,
                        nowMs = now,
                        onClick = {},
                        onCopy = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        rule.waitForIdle()

        rule.onNodeWithText("🇺🇸").assertExists()
        rule.onNodeWithText("Tokyo-01").assertExists()
        rule.onNodeWithText("317 ms").assertExists()
        rule.onNodeWithText("203.0.113.42").assertExists()
        rule.onNodeWithText("Exit").assertExists()

        val actual = drawDecorView()
        val file = File(baselineDir, "node-tile.png")
        if (!file.exists()) {
            file.outputStream().use { actual.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("golden: wrote ${file.absolutePath}")
            return
        }
        val expected = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
            ?: error("cannot read ${file.absolutePath}")
        assertTrue(
            "node card layout drifted from ${file.name}",
            differenceRatio(expected, actual) < 0.02,
        )
    }

    private fun drawDecorView(): Bitmap {
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 360
        val height = view.height.takeIf { it > 0 } ?: 80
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
