package com.justnpcx.starveil.feature.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** E1: pure-black preview labels at fontScale 1.0 / 1.3 / 2.0 in three locales. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PureBlackRowCaptureTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.12-e-2026-12-24").apply { mkdirs() }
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

    private fun captureScales(prefix: String) {
        var scale by mutableStateOf(1f)
        val title = rule.activity.getString(R.string.appearance_pure_black)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = true, pureBlack = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(StarveilSpacing.pageMargin),
                    ) {
                        Column(modifier = Modifier.background(StarveilColors.card)) {
                            PureBlackRow(
                                title = title,
                                checked = false,
                                enabled = true,
                                selection = "MIST_PURPLE",
                                customHex = null,
                                onCheckedChange = {},
                            )
                        }
                    }
                }
            }
        }
        listOf(1f, 1.3f, 2f).forEach { value ->
            scale = value
            capture("e1-pureblack-$prefix-${value}")
        }
    }

    @Test
    fun `zh CN three scales`() = captureScales("zh-rCN")

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
    fun `en three scales`() = captureScales("en")

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `zh Hant three scales`() = captureScales("zh-Hant")
}
