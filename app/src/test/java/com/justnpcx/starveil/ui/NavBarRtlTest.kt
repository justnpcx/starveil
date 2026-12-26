package com.justnpcx.starveil.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * B3: the nav-bar indicator is positioned from its start-relative slot and the
 * direction-aware offset mirrors it exactly once. RTL must put the line under
 * the selected tab at both ends; LTR must be unchanged.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    sdk = [34],
    qualifiers = "en-rUS-w360dp-h800dp-xxhdpi",
    application = android.app.Application::class,
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NavBarRtlTest {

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
    fun `indicator aligns with the selected tab at both ends in RTL and LTR`() {
        var direction by mutableStateOf(LayoutDirection.Ltr)
        var route by mutableStateOf("dashboard")
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                StarveilTheme(darkTheme = false) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Box(modifier = Modifier.weight(1f))
                            StarveilNavBar(currentRoute = route, onSelect = {})
                        }
                    }
                }
            }
        }
        val cases = listOf(
            LayoutDirection.Ltr to ("dashboard" to "Home"),
            LayoutDirection.Ltr to ("hub" to "More"),
            LayoutDirection.Rtl to ("dashboard" to "Home"),
            LayoutDirection.Rtl to ("hub" to "More"),
        )
        for ((dir, pair) in cases) {
            direction = dir
            route = pair.first
            rule.waitForIdle()
            val tag = if (dir == LayoutDirection.Rtl) "rtl" else "ltr"
            val indicator = rule.onNodeWithTag("navbar-indicator", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            val tab = rule.onNodeWithText(pair.second, useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            val indicatorCenter = (indicator.left + indicator.right) / 2
            val tabCenter = (tab.left + tab.right) / 2
            val delta = abs((indicatorCenter - tabCenter).value)
            assertTrue(
                "$tag ${pair.second} indicator $indicatorCenter vs tab $tabCenter (delta $delta)",
                delta <= 2f,
            )
            assertTrue(
                "$tag indicator stays inside the selected tab: indicator=$indicator tab=$tab",
                indicator.left >= tab.left - 1.dp && indicator.right <= tab.right + 1.dp,
            )
            // Mirroring check: Home is the first slot, More the last; their
            // horizontal order flips between LTR and RTL.
            val homeTab = rule.onNodeWithText("Home", useUnmergedTree = true).getUnclippedBoundsInRoot()
            val moreTab = rule.onNodeWithText("More", useUnmergedTree = true).getUnclippedBoundsInRoot()
            if (dir == LayoutDirection.Rtl) {
                assertTrue("$tag RTL Home is right of More", homeTab.left > moreTab.right)
            } else {
                assertTrue("$tag LTR Home is left of More", homeTab.right < moreTab.left)
            }
            capture("navbar-$tag-${pair.first}")
        }
    }
}
