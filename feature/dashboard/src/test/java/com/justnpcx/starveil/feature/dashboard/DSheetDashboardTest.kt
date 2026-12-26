package com.justnpcx.starveil.feature.dashboard

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.AvailabilityBand
import com.justnpcx.starveil.core.model.NodeHealth
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/**
 * D (z45④): the node picker sheet opens at content height, capped at 60% of
 * the screen, and keeps its bottom pad on the first frame at 1.0 and 2.0.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DSheetDashboardTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir") ?: error("starveil.rootDir is not set")
        File(root, "docs/evidence/1.0.15").apply { mkdirs() }
    }

    private fun captureDialog(name: String) {
        rule.waitForIdle()
        val dialog = ShadowDialog.getLatestDialog()
        requireNotNull(dialog) { "no dialog shown for $name" }
        val base = rule.activity.window.decorView
        val width = base.width.takeIf { it > 0 } ?: 1080
        val height = base.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        base.draw(canvas)
        val decor = dialog.window!!.decorView
        val metrics = rule.activity.resources.displayMetrics
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(metrics.widthPixels, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(metrics.heightPixels, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, metrics.widthPixels, metrics.heightPixels)
        val scrim = Paint().apply {
            color = android.graphics.Color.BLACK
            alpha = (Motion.scrim * 255).toInt()
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrim)
        decor.draw(canvas)
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun bounds(tag: String): DpRect =
        rule.onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot()

    @Test
    fun `picker sheet opens at content height capped at 60 percent with bottom pad`() {
        val nodes = (1..12).map { i ->
            val p = Profile(
                id = i.toLong(),
                name = "Node-%02d".format(i),
                type = ProfileType.VLESS,
                server = "n$i.example",
                port = 443,
                groupId = 1L,
            )
            PickerNodeUi(
                p,
                NodeHealth(
                    samples = emptyList(),
                    emaMs = 30L + i,
                    availabilityPct = 100f,
                    band = AvailabilityBand.GOOD,
                    collecting = false,
                ),
            )
        }
        var scale by mutableFloatStateOf(1f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        NodePickerSheet(
                            nodes = nodes,
                            groups = emptyList(),
                            recent = emptyList(),
                            selectedId = 1L,
                            auto = false,
                            autoLabel = null,
                            autoMs = null,
                            onSelect = {},
                            onAuto = {},
                            onManage = {},
                            onDismiss = {},
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val sheet10 = bounds("sheet-picker")
        println("D_SHEET picker 1.0 sheet=$sheet10")
        assertEquals("picker sheet bottom at screen bottom", 800f, sheet10.bottom.value, 1f)
        assertTrue("picker sheet capped at 60% (h=${sheet10.bottom.value - sheet10.top.value})", sheet10.bottom.value - sheet10.top.value <= 482f)
        assertTrue("picker sheet is not a half anchor (h=${sheet10.bottom.value - sheet10.top.value})", sheet10.bottom.value - sheet10.top.value >= 300f)
        captureDialog("d-sheet-picker-1.0-en")

        scale = 2.0f
        rule.waitForIdle()
        val sheet20 = bounds("sheet-picker")
        println("D_SHEET picker 2.0 sheet=$sheet20")
        assertEquals("2.0 picker sheet bottom at screen bottom", 800f, sheet20.bottom.value, 1f)
        assertTrue("2.0 picker sheet capped at 60% (h=${sheet20.bottom.value - sheet20.top.value})", sheet20.bottom.value - sheet20.top.value <= 482f)
        captureDialog("d-sheet-picker-2.0-en")
    }
}
