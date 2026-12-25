package com.justnpcx.starveil.core.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.ThemeColor
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.theme.StarveilType
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** C1: the off switch without a border across the five theme presets and three modes. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SwitchEdgeCaptureTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.14-c-20261225").apply { mkdirs() }
    }

    private fun capture(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun `five theme switches render without an off edge in light dark and pure black`() {
        var theme by mutableStateOf(ThemeColor.entries.first())
        rule.setContent {
            Column(modifier = Modifier.fillMaxSize()) {
                SwitchSection("Light", dark = false, pureBlack = false, theme = theme)
                SwitchSection("Dark", dark = true, pureBlack = false, theme = theme)
                SwitchSection("Pure black", dark = true, pureBlack = true, theme = theme)
            }
        }
        for (t in ThemeColor.entries) {
            theme = t
            capture("c1-switch-grid-" + t.name.lowercase())
        }
    }

    @androidx.compose.runtime.Composable
    private fun SwitchSection(label: String, dark: Boolean, pureBlack: Boolean, theme: ThemeColor) {
        StarveilTheme(darkTheme = dark, pureBlack = pureBlack, themeColor = theme) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StarveilColors.bg)
                    .padding(
                        horizontal = StarveilSpacing.pageMargin,
                        vertical = StarveilSpacing.xs,
                    ),
                verticalArrangement = Arrangement.spacedBy(StarveilSpacing.xxs),
            ) {
                androidx.compose.material3.Text(
                    text = label,
                    style = StarveilType.tech,
                    color = StarveilColors.ink2,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StarveilColors.card, StarveilShapes.card)
                        .padding(StarveilSpacing.cardInset),
                    horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.lg),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StarveilSwitch(checked = true, onCheckedChange = {})
                    StarveilSwitch(checked = false, onCheckedChange = {})
                    StarveilSwitch(checked = false, onCheckedChange = null, enabled = false)
                    StarveilSwitch(checked = true, onCheckedChange = null, enabled = false)
                }
            }
        }
    }
}
