package com.justnpcx.starveil.core.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.icons.isDirectional
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * R-06: one auto-mirrored icon helper. Horizontal-direction glyphs mirror in
 * RTL (pixel-exact horizontal mirror of the LTR render), vertical and
 * non-directional glyphs do not.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AutoMirroredIconTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.13-c-2026-12-24").apply { mkdirs() }
    }

    @Test
    fun `mirror scale rule and directional classification`() {
        assertEquals(1f, iconMirrorScaleX(isRtl = false))
        assertEquals(-1f, iconMirrorScaleX(isRtl = true))

        listOf(
            StarveilIcons.Back,
            StarveilIcons.Chevron,
            StarveilIcons.External,
            StarveilIcons.Swap,
        ).forEach { assertTrue(it.name, it.isDirectional()) }

        listOf(
            StarveilIcons.ChevronDown,
            StarveilIcons.Up,
            StarveilIcons.Down,
            StarveilIcons.Refresh,
            StarveilIcons.Terminal,
            StarveilIcons.List,
            StarveilIcons.Search,
            StarveilIcons.Add,
            StarveilIcons.Star,
        ).forEach { assertFalse(it.name, it.isDirectional()) }
    }

    @Test
    fun `directional icons mirror pixel-for-pixel in RTL and vertical glyphs do not`() {
        var direction by mutableStateOf(LayoutDirection.Ltr)
        var icon by mutableStateOf<ImageVector>(StarveilIcons.Chevron)
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                StarveilTheme(darkTheme = false) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White),
                        contentAlignment = Alignment.Center,
                    ) {
                        StarveilAutoMirroredIcon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(StarveilSpacing.touchTarget),
                        )
                    }
                }
            }
        }

        listOf(
            StarveilIcons.Back to "back",
            StarveilIcons.Chevron to "chevron",
            StarveilIcons.External to "external",
            StarveilIcons.Swap to "swap",
        ).forEach { (vector, name) ->
            icon = vector
            direction = LayoutDirection.Ltr
            rule.waitForIdle()
            val ltr = capture("c2-mirror-$name-ltr")
            direction = LayoutDirection.Rtl
            rule.waitForIdle()
            val rtl = capture("c2-mirror-$name-rtl")
            assertTrue("$name mirrors in RTL", isHorizontalMirror(ltr, rtl))
            assertTrue("$name draws ink", inkCount(ltr) > 50)
        }

        // Vertical glyphs are exempt from mirroring: RTL equals LTR.
        listOf(
            StarveilIcons.ChevronDown to "chevrondown",
            StarveilIcons.Up to "up",
            StarveilIcons.Down to "down",
        ).forEach { (vector, name) ->
            icon = vector
            direction = LayoutDirection.Ltr
            rule.waitForIdle()
            val ltr = capture("c2-vertical-$name-ltr")
            direction = LayoutDirection.Rtl
            rule.waitForIdle()
            val rtl = capture("c2-vertical-$name-rtl")
            assertTrue("$name stays unmirrored", sameBitmap(ltr, rtl))
        }
    }

    private fun capture(name: String): Bitmap {
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        return bitmap
    }

    private fun pixels(bitmap: Bitmap): IntArray {
        val array = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(array, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return array
    }

    private fun inkCount(bitmap: Bitmap): Int =
        pixels(bitmap).count { color -> (color and 0xFF) < 128 }

    private fun sameBitmap(a: Bitmap, b: Bitmap): Boolean {
        if (a.width != b.width || a.height != b.height) return false
        val pa = pixels(a)
        val pb = pixels(b)
        for (i in pa.indices) {
            if (channelDiff(pa[i], pb[i]) > 10) return false
        }
        return true
    }

    private fun isHorizontalMirror(ltr: Bitmap, rtl: Bitmap): Boolean {
        if (ltr.width != rtl.width || ltr.height != rtl.height) return false
        val pl = pixels(ltr)
        val pr = pixels(rtl)
        val w = ltr.width
        val h = ltr.height
        for (y in 0 until h) {
            for (x in 0 until w) {
                val left = pl[y * w + x]
                val right = pr[y * w + (w - 1 - x)]
                if (channelDiff(left, right) > 10) return false
            }
        }
        return true
    }

    private fun channelDiff(a: Int, b: Int): Int {
        val dr = abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF))
        val dg = abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF))
        val db = abs((a and 0xFF) - (b and 0xFF))
        return maxOf(dr, dg, db)
    }
}
