package com.justnpcx.starveil.core.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.theme.StarveilType
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Z13 amendment 3: the selected node row's pill is a solid accent bed whose
 * text is the mode's own ink.
 *
 * In the day the bed is the theme accent and the text is white; at night and
 * in pure black the text is the mode's ink (#F2F2F7), never a hard-coded
 * white. The picture is the evidence: one row per mode, drawn side by side.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SelectedPillGoldenTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val baselineDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set; the root build sets it for every Test task")
        File(root, "docs/ui-baselines/z13").apply { mkdirs() }
    }

    @Test
    fun `the selected pill reads as accent bed with the mode's ink`() {
        rule.setContent { Gallery() }
        rule.waitForIdle()
        val actual = drawDecorView()

        val file = File(baselineDir, "selected-pill-modes.png")
        val expected = if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
        if (expected == null) {
            file.outputStream().use { actual.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("golden: wrote ${file.absolutePath}")
            return
        }
        val difference = differenceRatio(expected, actual)
        assertTrue(
            "the selected pill drifted from ${file.name}: $difference of pixels differ",
            difference < MAX_DIFFERENCE,
        )
    }

    private fun drawDecorView(): Bitmap {
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 1920
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    private fun differenceRatio(a: Bitmap, b: Bitmap): Double {
        if (a.width != b.width || a.height != b.height) return 1.0
        val pa = IntArray(a.width * a.height)
        val pb = IntArray(a.width * b.height)
        a.getPixels(pa, 0, a.width, 0, 0, a.width, a.height)
        b.getPixels(pb, 0, b.width, 0, 0, b.width, b.height)
        var different = 0
        for (i in pa.indices) {
            val x = pa[i]
            val y = pb[i]
            val dr = kotlin.math.abs((x shr 16 and 0xFF) - (y shr 16 and 0xFF))
            val dg = kotlin.math.abs((x shr 8 and 0xFF) - (y shr 8 and 0xFF))
            val db = kotlin.math.abs((x and 0xFF) - (y and 0xFF))
            if (dr > CHANNEL_TOLERANCE || dg > CHANNEL_TOLERANCE || db > CHANNEL_TOLERANCE) {
                different++
            }
        }
        return different.toDouble() / pa.size
    }

    @Composable
    private fun Gallery() {
        Column(modifier = Modifier.width(360.dp).fillMaxSize()) {
            Mode("day", dark = false, black = false)
            Mode("night", dark = true, black = false)
            Mode("night-black", dark = true, black = true)
        }
    }

    @Composable
    private fun Mode(label: String, dark: Boolean, black: Boolean) {
        StarveilTheme(darkTheme = dark, pureBlack = black) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(StarveilSpacing.pageMargin),
            ) {
                Text(
                    text = label,
                    style = StarveilType.groupLabel,
                    color = StarveilColors.ink2,
                )
                StarveilNodeRow(
                    profile = Profile(
                        id = 1L,
                        name = "Example-Node",
                        type = ProfileType.VLESS,
                        server = "node.example",
                        port = 443,
                        country = "JP",
                    ),
                    selected = true,
                    onClick = {},
                    modifier = Modifier.testTag("row-$label"),
                    favorite = true,
                    onFavorite = {},
                    onMenu = {},
                    trailing = {
                        StarveilLatencyPill(
                            label = "125 ms",
                            tone = StarveilColors.ink,
                            selected = true,
                            width = StarveilSpacing.nodePillWidth,
                        )
                    },
                )
            }
        }
    }

    private companion object {
        const val MAX_DIFFERENCE = 0.002
        const val CHANNEL_TOLERANCE = 12
    }
}
