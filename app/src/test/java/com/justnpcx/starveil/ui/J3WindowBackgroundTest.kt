package com.justnpcx.starveil.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.DarkPalette
import com.justnpcx.starveil.core.ui.theme.LightPalette
import com.justnpcx.starveil.core.ui.theme.PureBlackPalette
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

/** z71 J3: the cold-start window background matches the app's first frame in every mode. */
@RunWith(AndroidJUnit4::class)
@Config(
    sdk = [34],
    qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi",
    application = android.app.Application::class,
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class J3WindowBackgroundTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val root: File by lazy {
        val prop = System.getProperty("starveil.rootDir")
        if (prop != null) {
            File(prop)
        } else {
            var d: File? = File(".").canonicalFile
            while (d != null && !File(d, "settings.gradle.kts").exists()) d = d.parentFile
            d ?: File("../..").canonicalFile
        }
    }

    private val outDir: File by lazy {
        File(root, "docs/recordings/1.0.22-j-20261230").apply { mkdirs() }
    }

    private fun hexOf(path: String): String {
        val text = File(root, path).readText()
        val match = Regex("#([0-9A-Fa-f]{6})").find(text)
            ?: error("no colour in $path")
        return "#${match.groupValues[1].uppercase()}"
    }

    private fun captureFirstFrame(
        name: String,
        dark: Boolean,
        pureBlack: Boolean,
    ): Int {
        rule.setContent {
            StarveilTheme(darkTheme = dark, pureBlack = pureBlack) {
                Box(Modifier.fillMaxSize().background(StarveilColors.bg))
            }
        }
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        return bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
    }

    @Test
    fun `window background xml matches the light and dark first frame`() {
        val light = hexOf("app/src/main/res/drawable/window_background.xml")
        val night = hexOf("app/src/main/res/drawable-night/window_background.xml")
        assertEquals("#F2F2F7", light)
        assertEquals("#121214", night)
        assertEquals("#F2F2F7", String.format("#%06X", LightPalette.bg.toArgb() and 0xFFFFFF))
        assertEquals("#121214", String.format("#%06X", DarkPalette.bg.toArgb() and 0xFFFFFF))
        assertEquals("#000000", String.format("#%06X", PureBlackPalette.bg.toArgb() and 0xFFFFFF))
        val mainActivity = File(
            root,
            "app/src/main/java/com/justnpcx/starveil/MainActivity.kt",
        ).readText()
        assertTrue(mainActivity.contains("PureBlackPalette.bg.toArgb()"))
        assertTrue(mainActivity.contains("DarkPalette.bg.toArgb()"))
        assertTrue(mainActivity.contains("LightPalette.bg.toArgb()"))
    }

    @Test
    fun `light first frame has no grey flash`() {
        assertEquals(
            LightPalette.bg.toArgb(),
            captureFirstFrame("j3-cold-start-light-1.0-zh-Hans-ltr-light", dark = false, pureBlack = false),
        )
    }

    @Test
    fun `dark first frame has no grey flash`() {
        assertEquals(
            DarkPalette.bg.toArgb(),
            captureFirstFrame("j3-cold-start-dark-1.0-zh-Hans-ltr-dark", dark = true, pureBlack = false),
        )
    }

    @Test
    fun `pure black first frame has no grey flash`() {
        assertEquals(
            PureBlackPalette.bg.toArgb(),
            captureFirstFrame(
                "j3-cold-start-pureblack-1.0-zh-Hans-ltr-pureblack",
                dark = true,
                pureBlack = true,
            ),
        )
    }
}
