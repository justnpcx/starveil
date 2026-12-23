package com.justnpcx.starveil.core.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * T14 scheme A verification: the single bundled CJK variable font must render
 * wght 400, 500 and 600 as three visibly distinct weights through Compose.
 *
 * The test draws Chinese glyphs (which fall back from Inter to the variable
 * Noto face) at each weight and compares the ink coverage of the three rows.
 * A static font or a broken wght axis would produce identical rows.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FontWeightRenderingTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `variable wght axis renders 400 500 600 distinctly`() {
        val weights = listOf(400, 500, 600)
        rule.setContent {
            StarveilTheme {
                Column(
                    modifier = Modifier
                        .width(360.dp)
                        .background(Color.White),
                ) {
                    weights.forEach { w ->
                        Text(
                            text = "测试字体粗细 $w",
                            style = StarveilType.rowTitle.withWeight(FontWeight(w)),
                            color = Color.Black,
                            modifier = Modifier.testTag("w$w"),
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 1920
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val density = rule.activity.resources.displayMetrics.density
        val ink = weights.map { w ->
            val bounds = rule.onNodeWithTag("w$w").getUnclippedBoundsInRoot()
            val left = (bounds.left.value * density).toInt().coerceIn(0, width - 1)
            val top = (bounds.top.value * density).toInt().coerceIn(0, height - 1)
            val right = (bounds.right.value * density).toInt().coerceIn(left + 1, width)
            val bottom = (bounds.bottom.value * density).toInt().coerceIn(top + 1, height)
            var dark = 0
            for (y in top until bottom) {
                for (x in left until right) {
                    val pixel = bitmap.getPixel(x, y)
                    val r = (pixel shr 16) and 0xFF
                    val g = (pixel shr 8) and 0xFF
                    val b = pixel and 0xFF
                    if (r < 128 && g < 128 && b < 128) dark++
                }
            }
            dark
        }
        assertTrue("400 should draw ink: $ink", ink[0] > 0)
        assertTrue("500 should draw more ink than 400: $ink", ink[1] > ink[0])
        assertTrue("600 should draw more ink than 500: $ink", ink[2] > ink[1])
    }
}
