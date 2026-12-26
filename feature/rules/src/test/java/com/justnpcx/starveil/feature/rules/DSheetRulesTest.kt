package com.justnpcx.starveil.feature.rules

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
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.ProxyGroup
import com.justnpcx.starveil.core.model.GroupMode
import com.justnpcx.starveil.core.model.RulePack
import com.justnpcx.starveil.core.model.RulePackAction
import com.justnpcx.starveil.core.model.Scene
import com.justnpcx.starveil.core.model.SceneTrigger
import com.justnpcx.starveil.core.model.RoutePreset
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
 * D (z45④): the rule market sheet and the scene sheet open complete on the
 * first frame, with the last action above the bottom inset+16dp.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DSheetRulesTest {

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

    private fun packs(n: Int) = (1..n).map { i ->
        RulePack(
            id = "pack-%02d".format(i),
            name = "Pack %02d".format(i),
            action = if (i % 2 == 0) RulePackAction.PROXY else RulePackAction.REJECT,
            fileName = "pack-$i.srs",
            sha256 = "0".repeat(64),
            urls = listOf("https://example.com/pack-$i.srs"),
        )
    }

    @Test
    fun `rule market opens complete with close pinned at 1_0 and 2_0`() {
        var scale by mutableFloatStateOf(1f)
        val list = packs(20)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        RuleMarketDialog(
                            packs = list,
                            subscribed = emptySet(),
                            failure = null,
                            onToggle = { _, _ -> },
                            onRetry = {},
                            onDismiss = {},
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val sheet10 = bounds("sheet-market")
        val close10 = bounds("market-close")
        println("D_SHEET market 1.0 sheet=$sheet10 close=$close10")
        assertEquals("market sheet bottom at screen bottom", 800f, sheet10.bottom.value, 1f)
        assertTrue("market sheet complete, not half (h=${sheet10.bottom.value - sheet10.top.value})", sheet10.bottom.value - sheet10.top.value > 560f)
        assertTrue("market close visible on first frame (${close10.top.value}..${close10.bottom.value})", close10.top.value >= 0f && close10.bottom.value <= 784.5f)
        captureDialog("d-sheet-market-1.0-en")
        rule.onNodeWithTag("sheet-market").performScrollToNode(hasText("pack-20"))
        rule.waitForIdle()
        val closeAfter = bounds("market-close")
        assertTrue("market close stays pinned after scroll", kotlin.math.abs(closeAfter.bottom.value - close10.bottom.value) <= 0.6f)

        scale = 2.0f
        rule.waitForIdle()
        val sheet20 = bounds("sheet-market")
        val close20 = bounds("market-close")
        println("D_SHEET market 2.0 sheet=$sheet20 close=$close20")
        assertEquals("2.0 market sheet bottom at screen bottom", 800f, sheet20.bottom.value, 1f)
        assertTrue("2.0 market close visible (${close20.top.value}..${close20.bottom.value})", close20.top.value >= 0f && close20.bottom.value <= 784.5f)
        captureDialog("d-sheet-market-2.0-en")
    }

    @Test
    fun `scene sheet opens complete with actions above the bottom inset`() {
        val profiles = (1..12).map { i ->
            Profile(id = i.toLong(), name = "Node-%02d".format(i), type = ProfileType.VLESS, server = "n$i.example", port = 443)
        }
        val groups = listOf(
            ProxyGroup(id = 1L, name = "Demo", mode = GroupMode.MANUAL, profileIds = listOf(1L, 2L)),
        )
        val scene = Scene(
            id = 7L,
            name = "Home Wi-Fi",
            trigger = SceneTrigger.Wifi(listOf("Home")),
            preset = RoutePreset.BYPASS_MAINLAND,
        )
        var scale by mutableFloatStateOf(1f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        SceneSheet(
                            initial = scene,
                            profiles = profiles,
                            groups = groups,
                            ssidReadable = true,
                            knownSsids = listOf("Home"),
                            onDismiss = {},
                            onSave = {},
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val sheet10 = bounds("sheet-scene")
        val save10 = rule.onAllNodes(hasText(rule.activity.getString(R.string.scenes_save)))
            .fetchSemanticsNodes().maxOf { it.boundsInRoot.bottom } / rule.activity.resources.displayMetrics.density
        println("D_SHEET scene 1.0 sheet=$sheet10 saveBottom=$save10")
        assertEquals("scene sheet bottom at screen bottom", 800f, sheet10.bottom.value, 1f)
        assertTrue("scene sheet fills most of screen (h=${sheet10.bottom.value - sheet10.top.value})", sheet10.bottom.value - sheet10.top.value in 600f..800f)
        assertTrue("scene save row above bottom inset+16 (bottom=$save10)", save10 <= 784.5f)
        captureDialog("d-sheet-scene-1.0-en")

        scale = 2.0f
        rule.waitForIdle()
        val sheet20 = bounds("sheet-scene")
        val save20 = rule.onAllNodes(hasText(rule.activity.getString(R.string.scenes_save)))
            .fetchSemanticsNodes().maxOf { it.boundsInRoot.bottom } / rule.activity.resources.displayMetrics.density
        println("D_SHEET scene 2.0 sheet=$sheet20 saveBottom=$save20")
        assertEquals("2.0 scene sheet bottom at screen bottom", 800f, sheet20.bottom.value, 1f)
        assertTrue("2.0 scene save row above bottom inset+16 (bottom=$save20)", save20 <= 784.5f)
        captureDialog("d-sheet-scene-2.0-en")
    }
}
