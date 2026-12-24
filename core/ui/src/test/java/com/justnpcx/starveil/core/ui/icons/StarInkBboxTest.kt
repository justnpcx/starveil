package com.justnpcx.starveil.core.ui.icons

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * B3: the outline and filled favourite stars must share one ink box.
 *
 * The outline stroke is 1.5 units at the 24-unit viewport and is drawn
 * outside the path, so its path is inset. Rendered at 48dp the two states
 * may differ by at most 1px in width, height and centre (ink threshold 250
 * so the antialiased tips of the filled star count as ink).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StarInkBboxTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `outline and filled star ink boxes match within 1px at 48dp`() {
        rule.setContent {
            Row {
                StarBox(StarveilIcons.StarOutline, "outline")
                StarBox(StarveilIcons.StarFilled, "filled")
            }
        }
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 1920
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val density = rule.activity.resources.displayMetrics.density

        fun inkBox(tag: String): IntArray {
            val b = rule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
            val left = (b.left.value * density).toInt()
            val top = (b.top.value * density).toInt()
            val right = (b.right.value * density).toInt()
            val bottom = (b.bottom.value * density).toInt()
            var minX = Int.MAX_VALUE
            var minY = Int.MAX_VALUE
            var maxX = Int.MIN_VALUE
            var maxY = Int.MIN_VALUE
            for (y in top until bottom) {
                for (x in left until right) {
                    val c = bitmap.getPixel(x, y)
                    val lum = (android.graphics.Color.red(c) +
                        android.graphics.Color.green(c) +
                        android.graphics.Color.blue(c)) / 3
                    if (lum < 250) {
                        if (x < minX) minX = x
                        if (x > maxX) maxX = x
                        if (y < minY) minY = y
                        if (y > maxY) maxY = y
                    }
                }
            }
            return intArrayOf(minX - left, minY - top, maxX - left, maxY - top)
        }

        val outline = inkBox("outline")
        val filled = inkBox("filled")
        val ow = outline[2] - outline[0] + 1
        val oh = outline[3] - outline[1] + 1
        val fw = filled[2] - filled[0] + 1
        val fh = filled[3] - filled[1] + 1
        assertTrue("width diff ${abs(ow - fw)}px ($ow vs $fw)", abs(ow - fw) <= 1)
        assertTrue("height diff ${abs(oh - fh)}px ($oh vs $fh)", abs(oh - fh) <= 1)
        val ocx = (outline[0] + outline[2]) / 2f
        val fcx = (filled[0] + filled[2]) / 2f
        val ocy = (outline[1] + outline[3]) / 2f
        val fcy = (filled[1] + filled[3]) / 2f
        assertTrue("centre x diff ${abs(ocx - fcx)}px", abs(ocx - fcx) <= 1f)
        assertTrue("centre y diff ${abs(ocy - fcy)}px", abs(ocy - fcy) <= 1f)
    }

    @Composable
    private fun StarBox(icon: androidx.compose.ui.graphics.vector.ImageVector, tag: String) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .background(Color.White)
                .testTag(tag),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.Black,
                modifier = Modifier.size(48.dp),
            )
        }
    }
}
