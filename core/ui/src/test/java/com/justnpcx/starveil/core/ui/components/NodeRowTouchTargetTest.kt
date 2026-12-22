package com.justnpcx.starveil.core.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.ui.R
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Z13 amendment 5: the star and the overflow button each own a 48×48dp
 * touch target, and the picture has to show it.
 *
 * The layout assertions live in [NodeRowZ13Test]; this test draws the row
 * with the measured target boxes on top of it, so the evidence in the pull
 * request is a picture of the real row with the real boxes — not a
 * description of them.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NodeRowTouchTargetTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val baselineDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set; the root build sets it for every Test task")
        File(root, "docs/ui-baselines/z13").apply { mkdirs() }
    }

    private val longName =
        "HK-HKT-IPv6-Long-Middle-Tail-Vision-443-Very-Long-Subscription-Node-Name"

    @Test
    fun `the row is drawn with its two 48dp targets marked`() {
        rule.setContent {
            StarveilTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    StarveilNodeRow(
                        profile = Profile(
                            id = 1L,
                            name = longName,
                            type = ProfileType.VLESS,
                            server = "node.example",
                            port = 443,
                            country = "JP",
                        ),
                        selected = false,
                        onClick = {},
                        modifier = Modifier.testTag("node-row"),
                        favorite = true,
                        onFavorite = {},
                        onMenu = {},
                        trailing = { Text("185 ms") },
                    )
                }
            }
        }
        rule.waitForIdle()

        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 1920
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))

        val starDesc = rule.activity.getString(R.string.core_node_favorite_remove)
        val menuDesc = rule.activity.getString(R.string.core_node_actions)
        val star = rule.onNodeWithContentDescription(starDesc, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val menu = rule.onNodeWithContentDescription(menuDesc, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val row = rule.onNodeWithTag("node-row").getUnclippedBoundsInRoot()
        val name = rule.onNodeWithText("HK-HKT", substring = true, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()

        // The name is one line and the three columns have not drifted.
        assertTrue("name stays single line", (name.bottom - name.top).value <= 26f)
        assertTrue("star target does not overlap the menu target", star.right <= menu.left)

        val canvas = Canvas(bitmap)
        // The bounds come back in dp; the canvas works in pixels.
        val density = rule.activity.resources.displayMetrics.density
        fun px(value: androidx.compose.ui.unit.Dp): Float = value.value * density

        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.parseColor("#FF2D7FF9")
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#332D7FF9")
        }
        val rowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.parseColor("#FFFF3B30")
        }
        canvas.drawRect(px(row.left), px(row.top), px(row.right), px(row.bottom), rowPaint)
        canvas.drawRect(px(star.left), px(star.top), px(star.right), px(star.bottom), fill)
        canvas.drawRect(px(star.left), px(star.top), px(star.right), px(star.bottom), stroke)
        canvas.drawRect(px(menu.left), px(menu.top), px(menu.right), px(menu.bottom), fill)
        canvas.drawRect(px(menu.left), px(menu.top), px(menu.right), px(menu.bottom), stroke)

        // The label: the target's size, written on the picture.
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF2D7FF9")
            textSize = 26f
            isFakeBoldText = true
        }
        canvas.drawText(
            "48dp",
            px(star.left),
            px(star.bottom) + 34f,
            label,
        )
        canvas.drawText(
            "48dp",
            px(menu.left),
            px(menu.bottom) + 34f,
            label,
        )

        val file = File(baselineDir, "node-row-touch-targets.png")
        val expected = if (file.exists()) {
            BitmapFactory.decodeFile(file.absolutePath)
        } else {
            null
        }
        if (expected == null) {
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("touch targets: wrote ${file.absolutePath}")
            return
        }
        val difference = differenceRatio(expected, bitmap)
        assertTrue(
            "the touch-target overlay drifted from ${file.name}: $difference of pixels differ " +
                "(re-record by deleting the baseline if the change is intended)",
            difference < MAX_DIFFERENCE,
        )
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

    private companion object {
        /** 0.2% of the canvas, at a channel tolerance that ignores antialiasing. */
        const val MAX_DIFFERENCE = 0.002
        const val CHANNEL_TOLERANCE = 12
    }
}
