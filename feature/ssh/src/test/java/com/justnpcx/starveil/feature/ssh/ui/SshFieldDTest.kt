package com.justnpcx.starveil.feature.ssh.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** z71 D2: the three SSH form hard edges and the SSH search capsule. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SshFieldDTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.22-d-20261229").apply { mkdirs() }
    }

    private fun near(a: Int, b: Int, tolerance: Int = 18): Boolean =
        abs(Color.red(a) - Color.red(b)) <= tolerance &&
            abs(Color.green(a) - Color.green(b)) <= tolerance &&
            abs(Color.blue(a) - Color.blue(b)) <= tolerance

    private fun decorBitmap(): Bitmap {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    private fun capture(name: String) {
        val bitmap = decorBitmap()
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun `D2 SSH form fields use the light fill hairline and 16dp corner`() {
        var theme by mutableIntStateOf(0)
        val colors = IntArray(4)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = theme != 0, pureBlack = theme == 2) {
                colors[0] = StarveilColors.fieldBg.toArgb()
                colors[1] = StarveilColors.line.toArgb()
                colors[2] = StarveilColors.ink.toArgb()
                colors[3] = StarveilColors.bg.toArgb()
                CompositionLocalProvider(LocalDensity provides androidx.compose.ui.unit.Density(base.density, 1f)) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(StarveilSpacing.pageMargin),
                        verticalArrangement = Arrangement.spacedBy(StarveilSpacing.lg),
                    ) {
                        SshField(
                            value = "",
                            onValueChange = {},
                            label = "主机",
                            placeholder = "example.com",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        SshPasswordField(
                            value = "",
                            onValueChange = {},
                            label = "密码",
                            placeholder = "密码",
                            onToggleVisible = {},
                        )
                        SshSearchField(
                            value = "",
                            onValueChange = {},
                            placeholder = "搜索主机",
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ssh-search"),
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val density = rule.activity.resources.displayMetrics.density
        val bitmap = decorBitmap()

        listOf(
            "ssh-field-box" to "SshField",
            "ssh-password-box" to "SshPasswordField",
        ).forEach { (tag, label) ->
            val b = rule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
            assertTrue(
                "$label min height 52dp: ${b.bottom - b.top}",
                (b.bottom - b.top).value >= 52f - 0.6f,
            )
            val midY = (((b.top.value + b.bottom.value) / 2f) * density).toInt()
            val interior = bitmap.getPixel(((b.right.value - 24f) * density).toInt(), midY)
            assertTrue(
                "$label fill is fieldBg: ${Integer.toHexString(interior)}",
                near(interior, colors[0]),
            )
            val edge = bitmap.getPixel((b.left.value * density).toInt() + 1, midY)
            assertTrue(
                "$label border is hairline divider, not ink: ${Integer.toHexString(edge)}",
                near(edge, colors[1], 45) && !near(edge, colors[2], 30),
            )
            val corner = bitmap.getPixel(
                (b.left.value * density).toInt() + (2 * density).toInt(),
                (b.top.value * density).toInt() + (2 * density).toInt(),
            )
            assertTrue(
                "$label has the 16dp rounded corner: ${Integer.toHexString(corner)}",
                near(corner, colors[3], 24),
            )
        }

        val search = rule.onNodeWithTag("ssh-search").getUnclippedBoundsInRoot()
        assertTrue(
            "SSH search height 44dp: ${search.bottom - search.top}",
            abs((search.bottom - search.top).value - 44f) <= 0.6f,
        )
        val midY = (((search.top.value + search.bottom.value) / 2f) * density).toInt()
        val interior = bitmap.getPixel(((search.right.value - 24f) * density).toInt(), midY)
        assertTrue(
            "SSH search fill is fieldBg: ${Integer.toHexString(interior)}",
            near(interior, colors[0]),
        )
        val corner = bitmap.getPixel(
            (search.left.value * density).toInt() + 2,
            (search.top.value * density).toInt() + 2,
        )
        assertTrue(
            "SSH search is a capsule: ${Integer.toHexString(corner)}",
            near(corner, colors[3], 24),
        )
        val edge = bitmap.getPixel((search.left.value * density).toInt() + 1, midY)
        assertTrue(
            "SSH search has no hard ink edge: ${Integer.toHexString(edge)}",
            !near(edge, colors[2], 30),
        )
        capture("d2-ssh-fields-1.0-zh-Hans-ltr-light")

        theme = 1
        rule.waitForIdle()
        capture("d2-ssh-fields-1.0-zh-Hans-ltr-dark")
        theme = 2
        rule.waitForIdle()
        capture("d2-ssh-fields-1.0-zh-Hans-ltr-black")
    }
}
