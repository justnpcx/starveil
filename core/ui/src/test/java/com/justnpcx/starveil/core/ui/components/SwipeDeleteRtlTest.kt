package com.justnpcx.starveil.core.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * B3: in RTL the row slides right and the red zone is revealed on the left
 * (the layout's end side). The delete icon and label must sit inside that
 * revealed zone; a drag in the wrong direction does not move the row.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SwipeDeleteRtlTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.14-b-20261225").apply { mkdirs() }
    }

    private fun capture(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun `red zone and label stay on the revealed side in RTL and LTR`() {
        var direction by mutableStateOf(LayoutDirection.Rtl)
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                StarveilTheme(darkTheme = false) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(StarveilSpacing.pageMargin),
                    ) {
                        SwipeDeleteRow(
                            onDelete = {},
                            deleteLabel = "Delete",
                            modifier = Modifier.fillMaxWidth().testTag("swipe-row"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(StarveilSpacing.rowHeight)
                                    .background(StarveilColors.card)
                                    .testTag("row-content"),
                            )
                        }
                    }
                }
            }
        }

        // RTL: delete direction is to the right; drag far enough to reveal it all.
        direction = LayoutDirection.Rtl
        rule.waitForIdle()
        val rowRtl = rule.onNodeWithTag("swipe-row").getUnclippedBoundsInRoot()
        rule.onNodeWithTag("row-content").performTouchInput {
            down(Offset(10f, center.y))
            moveBy(Offset(200f, 0f))
            moveBy(Offset(400f, 0f))
            moveBy(Offset(350f, 0f))
        }
        rule.waitForIdle()
        val contentRtl = rule.onNodeWithTag("row-content").getUnclippedBoundsInRoot()
        assertTrue(
            "RTL drag moved content right: row=${rowRtl.left.value}, content=${contentRtl.left.value}",
            contentRtl.left.value > rowRtl.left.value + 100f,
        )
        val zoneRtl = rule.onNodeWithTag("swipe-delete-zone", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val iconRtl = rule.onNodeWithTag("swipe-delete-icon", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val labelRtl = rule.onNodeWithTag("swipe-delete-label", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals("RTL zone starts at row start (left)", rowRtl.left.value, zoneRtl.left.value, 1f)
        assertTrue("RTL icon inside zone", iconRtl.left >= zoneRtl.left && iconRtl.right <= zoneRtl.right)
        assertTrue("RTL label inside zone", labelRtl.left >= zoneRtl.left && labelRtl.right <= zoneRtl.right)
        assertTrue(
            "RTL label sits on the left (end) half",
            (labelRtl.left + labelRtl.right) / 2 < (zoneRtl.left + zoneRtl.right) / 2,
        )
        assertTrue("RTL label sits in the revealed left area", labelRtl.right.value <= contentRtl.left.value + 1f)
        assertTrue("RTL icon sits in the revealed left area", iconRtl.right.value <= contentRtl.left.value + 1f)
        capture("swipedel-rtl-revealed")
        rule.onNodeWithTag("row-content").performTouchInput { cancel() }
        rule.waitForIdle()

        // LTR: delete direction is to the left; drag far enough to reveal it all.
        direction = LayoutDirection.Ltr
        rule.waitForIdle()
        val rowLtr = rule.onNodeWithTag("swipe-row").getUnclippedBoundsInRoot()
        rule.onNodeWithTag("row-content").performTouchInput {
            down(Offset(width - 10f, center.y))
            moveBy(Offset(-200f, 0f))
            moveBy(Offset(-400f, 0f))
            moveBy(Offset(-350f, 0f))
        }
        rule.waitForIdle()
        val contentLtr = rule.onNodeWithTag("row-content").getUnclippedBoundsInRoot()
        assertTrue(
            "LTR drag moved content left: row=${rowLtr.right.value}, content=${contentLtr.right.value}",
            contentLtr.right.value < rowLtr.right.value - 100f,
        )
        val zoneLtr = rule.onNodeWithTag("swipe-delete-zone", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val iconLtr = rule.onNodeWithTag("swipe-delete-icon", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val labelLtr = rule.onNodeWithTag("swipe-delete-label", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals("LTR zone ends at row end (right)", rowLtr.right.value, zoneLtr.right.value, 1f)
        assertTrue("LTR icon inside zone", iconLtr.left >= zoneLtr.left && iconLtr.right <= zoneLtr.right)
        assertTrue("LTR label inside zone", labelLtr.left >= zoneLtr.left && labelLtr.right <= zoneLtr.right)
        assertTrue(
            "LTR label sits on the right (end) half",
            (labelLtr.left + labelLtr.right) / 2 > (zoneLtr.left + zoneLtr.right) / 2,
        )
        assertTrue("LTR label sits in the revealed right area", labelLtr.left.value >= contentLtr.right.value - 1f)
        assertTrue("LTR icon sits in the revealed right area", iconLtr.left.value >= contentLtr.right.value - 1f)
        capture("swipedel-ltr-revealed")
    }
}
