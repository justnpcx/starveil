package com.justnpcx.starveil.core.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.theme.StarveilType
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
 * D (z45④): the shared sheets and the overflow menu open complete on the
 * first frame. Every ModalBottomSheet in the app skips the half-expanded
 * anchor, keeps a 16dp bottom pad, and keeps its last row reachable when the
 * content is taller than the sheet.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DSheetComponentsTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir") ?: error("starveil.rootDir is not set")
        File(root, "docs/evidence/1.0.15").apply { mkdirs() }
    }

    private fun profile(i: Int, frontKey: String? = null) = Profile(
        id = i.toLong(),
        name = "Node-%02d".format(i),
        type = ProfileType.VLESS,
        server = "n$i.example",
        port = 443,
        groupId = 1L,
        latencyMs = 20L + i,
        frontNodeKey = frontKey,
    )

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
    fun `add sheet caps at 60 percent and scrolls its last row into view`() {
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    StarveilAddSheet(visible = true, onDismissRequest = {}) {
                        repeat(18) { i ->
                            Text(
                                text = "Import channel $i",
                                style = StarveilType.rowTitle,
                                color = StarveilColors.ink,
                                modifier = Modifier
                                    .padding(vertical = StarveilSpacing.sm)
                                    .testTag("add-row-$i"),
                            )
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        val sheet = bounds("sheet-add-panel")
        println("D_SHEET add-panel sheet=$sheet")
        assertEquals("add sheet bottom at screen bottom", 800f, sheet.bottom.value, 1f)
        assertTrue("add sheet capped at 60% (h=${sheet.bottom.value - sheet.top.value})", sheet.bottom.value - sheet.top.value <= 500f)
        assertTrue("add sheet complete, not half (h=${sheet.bottom.value - sheet.top.value})", sheet.bottom.value - sheet.top.value >= 400f)
        captureDialog("d-sheet-add-panel-1.0-en")
        rule.onNodeWithTag("add-row-17", useUnmergedTree = true).performScrollTo()
        rule.waitForIdle()
        val last = bounds("add-row-17")
        assertTrue("last add row scrollable into view (${last.top.value}..${last.bottom.value})", last.top.value >= sheet.top.value && last.bottom.value <= sheet.bottom.value)
    }

    @Test
    fun `chain sheet keeps clear row pinned and scrolls a long candidate list`() {
        val exit = profile(1, frontKey = profile(2).nodeKey)
        val all = listOf(exit) + (2..24).map { profile(it) }
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                ChainProxySheet(
                    exit = exit,
                    all = all,
                    groupNames = mapOf(1L to "Demo"),
                    onPick = {},
                    onDismiss = {},
                )
            }
        }
        rule.waitForIdle()
        val sheet = bounds("sheet-chain")
        println("D_SHEET chain sheet=$sheet")
        assertEquals("chain sheet bottom at screen bottom", 800f, sheet.bottom.value, 1f)
        assertTrue("chain sheet grows but stays on screen (h=${sheet.bottom.value - sheet.top.value})", sheet.bottom.value - sheet.top.value in 300f..800f)
        captureDialog("d-sheet-chain-1.0-en")
        val clearText = rule.activity.getString(com.justnpcx.starveil.core.ui.R.string.core_chain_clear)
        val clearNodes = rule.onAllNodes(
            androidx.compose.ui.test.hasText(clearText),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        assertTrue("clear row is present on the first frame", clearNodes.isNotEmpty())
        val clearBottom = clearNodes.maxOf { it.boundsInRoot.bottom } / rule.activity.resources.displayMetrics.density
        assertTrue("clear row above bottom inset+16 (bottom=$clearBottom)", clearBottom <= 800f - 15.5f)
        rule.onNodeWithTag("sheet-chain-list").performScrollToNode(androidx.compose.ui.test.hasText("Node-24"))
        rule.waitForIdle()
        val lastNode = rule.onAllNodes(
            androidx.compose.ui.test.hasText("Node-24"),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        assertTrue("last candidate scrolls into the sheet", lastNode.isNotEmpty())
        val lastBottom = lastNode.maxOf { it.boundsInRoot.bottom } / rule.activity.resources.displayMetrics.density
        val clearAfter = rule.onAllNodes(
            androidx.compose.ui.test.hasText(clearText),
            useUnmergedTree = true,
        ).fetchSemanticsNodes().maxOf { it.boundsInRoot.bottom } / rule.activity.resources.displayMetrics.density
        assertTrue("last candidate stays above the pinned clear row (last=$lastBottom clear=$clearAfter)", lastBottom <= clearAfter + 0.5f)
    }

    @Test
    fun `overflow menu opens inside the screen and scrolls to its last item`() {
        var scale by mutableFloatStateOf(1f)
        var expanded by androidx.compose.runtime.mutableStateOf(true)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        Box(modifier = Modifier.padding(top = StarveilSpacing.pageMargin)) {
                            StarveilMoreMenu(
                                expanded = expanded,
                                onDismissRequest = { expanded = false },
                            ) {
                                repeat(14) { i ->
                                    StarveilDropdownMenuItem(
                                        text = { Text("Action $i") },
                                        onClick = {},
                                        modifier = Modifier.testTag("menu-item-$i"),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        val first = bounds("menu-item-0")
        println("D_SHEET more-menu 1.0 first=$first")
        assertTrue("first menu item on screen (${first.top.value}..${first.bottom.value})", first.top.value >= 0f && first.bottom.value <= 800f)
        assertTrue("menu width is the token width (${first.right.value - first.left.value})", first.right.value - first.left.value in 158f..162f)
        val lastBefore = rule.onAllNodesWithTag("menu-item-13", useUnmergedTree = true).fetchSemanticsNodes()
        val menuScrollable = lastBefore.isNotEmpty()
        if (menuScrollable) {
            rule.onNodeWithTag("menu-item-13", useUnmergedTree = true).performScrollTo()
            rule.waitForIdle()
        }
        val last = bounds("menu-item-13")
        assertTrue("last menu item reachable (${last.top.value}..${last.bottom.value})", last.bottom.value <= 800f && last.top.value >= 0f)

        scale = 2.0f
        rule.waitForIdle()
        val first20 = bounds("menu-item-0")
        println("D_SHEET more-menu 2.0 first=$first20")
        assertTrue("2.0 first menu item on screen (${first20.top.value}..${first20.bottom.value})", first20.top.value >= 0f && first20.bottom.value <= 800f)
    }
}
