package com.justnpcx.starveil.core.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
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
 * B3: the segmented pill is positioned with a direction-aware offset only — no
 * manual mirror. In RTL the pill must sit under the selected option at both
 * ends (first and last), and LTR must be unchanged.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SegmentedRtlTest {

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
    fun `pill aligns with the selected option at both ends in RTL and LTR`() {
        var direction by mutableStateOf(LayoutDirection.Ltr)
        var selected by mutableIntStateOf(0)
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                StarveilTheme(darkTheme = false) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(StarveilSpacing.pageMargin),
                    ) {
                        StarveilSegmented(
                            options = listOf("Direct", "Rule", "Global"),
                            selectedIndex = selected,
                            onSelect = {},
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        for ((dir, tag) in listOf(LayoutDirection.Ltr to "ltr", LayoutDirection.Rtl to "rtl")) {
            direction = dir
            for (index in listOf(0, 2)) {
                selected = index
                rule.waitForIdle()
                val pill = rule.onNodeWithTag("segmented-pill", useUnmergedTree = true)
                    .getUnclippedBoundsInRoot()
                val option = rule.onNodeWithTag("segmented-option-$index", useUnmergedTree = true)
                    .getUnclippedBoundsInRoot()
                val pillCenter = (pill.left + pill.right) / 2
                val optionCenter = (option.left + option.right) / 2
                val delta = kotlin.math.abs((pillCenter - optionCenter).value)
                assertTrue(
                    "$tag selected=$index pill centre $pillCenter vs option $optionCenter (delta $delta)",
                    delta <= 2f,
                )
                val option0 = rule.onNodeWithTag("segmented-option-0", useUnmergedTree = true)
                    .getUnclippedBoundsInRoot()
                val option2 = rule.onNodeWithTag("segmented-option-2", useUnmergedTree = true)
                    .getUnclippedBoundsInRoot()
                val w0 = (option0.right - option0.left).value
                val w2 = (option2.right - option2.left).value
                assertTrue("$tag option widths equal within 1dp: $w0 vs $w2", kotlin.math.abs(w0 - w2) <= 1f)
                assertTrue(
                    "$tag pill stays inside the selected option: pill=$pill option=$option",
                    pill.left.value >= option.left.value - 1f && pill.right.value <= option.right.value + 1f,
                )
                // Directional order: in RTL option 0 is on the right of option 2.
                if (dir == LayoutDirection.Rtl) {
                    assertTrue("$tag RTL option 0 sits right of option 2", option0.left > option2.right)
                } else {
                    assertTrue("$tag LTR option 0 sits left of option 2", option0.right < option2.left)
                }
                capture("segmented-$tag-selected-$index")
            }
        }
    }
}
