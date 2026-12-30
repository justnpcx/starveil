package com.justnpcx.starveil.feature.ssh.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilGroupHeading
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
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

private fun g2OutDir(): File {
    val root = System.getProperty("starveil.rootDir") ?: error("starveil.rootDir is not set")
    return File(root, "docs/recordings/1.0.22-g-20261229").apply { mkdirs() }
}

private fun g2Capture(
    rule: androidx.compose.ui.test.junit4.ComposeTestRule,
    activity: ComponentActivity,
    name: String,
) {
    rule.waitForIdle()
    val view = activity.window.decorView
    val width = view.width.takeIf { it > 0 } ?: 1080
    val height = view.height.takeIf { it > 0 } ?: 2400
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    view.draw(Canvas(bitmap))
    File(g2OutDir(), "$name.png").outputStream().use {
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
    }
}

@Composable
private fun G2SshSpecimen(
    scale: Float,
    dark: Boolean,
    black: Boolean,
    rtl: Boolean,
) {
    StarveilTheme(darkTheme = dark, pureBlack = black) {
        val base = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(base.density, scale),
            LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(StarveilColors.bg)
                    .padding(StarveilSpacing.pageMargin),
            ) {
                Text("终端", style = StarveilType.pageTitle, color = StarveilColors.ink)
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                StarveilGroupHeading(name = "主机分组", countText = "3台主机", a11y = "主机分组 3台主机")
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                StarveilCard(shape = StarveilShapes.sshCard) {
                    SshValueRow(
                        title = "主机",
                        value = "10.0.0.1",
                        subtitle = "root@prod-web",
                        onClick = {},
                    )
                    SshSwitchRow(
                        title = "保持连接",
                        subtitle = "每 30 秒发送心跳",
                        checked = true,
                        onCheckedChange = {},
                    )
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                StarveilCard(shape = StarveilShapes.sshCard) {
                    Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
                        SshField(
                            value = "prod-web",
                            onValueChange = {},
                            label = "名称",
                            placeholder = "主机名称",
                        )
                    }
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                Text("说明文字 12/16", style = StarveilType.footnote, color = StarveilColors.ink2)
            }
        }
    }
}

/**
 * z71 G2: SSH typography is closed onto the converged StarveilType roles.
 *
 * No bare sp or `unit.sp` import remains under feature/ssh/src/main; the form
 * label is 12sp SemiBold, the input is 16sp Regular, and the specimen is
 * captured at 1.0/1.3/2.0, light/dark/pure-black and forced RTL.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SshG2TypographyTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `ssh main has no bare sp and keeps the 12 and 16 form roles`() {
        val root = File(System.getProperty("starveil.rootDir") ?: error("starveil.rootDir is not set"))
        val sp = Regex("""(?<![\w.])-?\d+(?:\.\d+)?\.sp\b""")
        val hits = mutableListOf<String>()
        File(root, "feature/ssh/src/main").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val source = file.readText()
                sp.findAll(source).forEach { hits += "${file.name}: ${it.value}" }
                if (source.contains("import androidx.compose.ui.unit.sp")) hits += "${file.name}: unit.sp import"
            }
        assertTrue("SSH raw sp remains: $hits", hits.isEmpty())

        var labelSize = 0f
        var labelWeight = 0
        var inputSize = 0f
        var inputWeight = 0
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                labelSize = SshLabelStyle.fontSize.value
                labelWeight = SshLabelStyle.fontWeight?.weight ?: 0
                inputSize = SshInputStyle.fontSize.value
                inputWeight = SshInputStyle.fontWeight?.weight ?: 0
                G2SshSpecimen(scale = 1f, dark = false, black = false, rtl = false)
            }
        }
        rule.waitForIdle()
        assertEquals(12f, labelSize, 0.01f)
        assertEquals(FontWeight(600).weight, labelWeight)
        assertEquals(16f, inputSize, 0.01f)
        assertEquals(FontWeight(400).weight, inputWeight)
    }

    @Test
    fun `ssh typography specimen covers scales themes and forced rtl`() {
        var scale by mutableFloatStateOf(1f)
        var dark by mutableStateOf(false)
        var black by mutableStateOf(false)
        var rtl by mutableStateOf(false)
        rule.setContent {
            G2SshSpecimen(scale = scale, dark = dark, black = black, rtl = rtl)
        }
        rule.waitForIdle()
        g2Capture(rule, rule.activity, "g2-ssh-type-1.0-zh-Hans-ltr-light")
        scale = 1.3f
        rule.waitForIdle()
        g2Capture(rule, rule.activity, "g2-ssh-type-1.3-zh-Hans-ltr-light")
        scale = 2f
        rule.waitForIdle()
        g2Capture(rule, rule.activity, "g2-ssh-type-2.0-zh-Hans-ltr-light")
        scale = 1f
        dark = true
        rule.waitForIdle()
        g2Capture(rule, rule.activity, "g2-ssh-type-1.0-zh-Hans-ltr-dark")
        black = true
        rule.waitForIdle()
        g2Capture(rule, rule.activity, "g2-ssh-type-1.0-zh-Hans-ltr-black")
        dark = false
        black = false
        rtl = true
        rule.waitForIdle()
        g2Capture(rule, rule.activity, "g2-ssh-type-1.0-zh-Hans-rtl-light")
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SshG2EnTypographyTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `ssh typography specimen in english`() {
        rule.setContent { G2SshSpecimen(scale = 1f, dark = false, black = false, rtl = false) }
        rule.waitForIdle()
        g2Capture(rule, rule.activity, "g2-ssh-type-1.0-en-ltr-light")
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SshG2ZhHantTypographyTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `ssh typography specimen in zh-Hant`() {
        rule.setContent { G2SshSpecimen(scale = 1f, dark = false, black = false, rtl = false) }
        rule.waitForIdle()
        g2Capture(rule, rule.activity, "g2-ssh-type-1.0-zh-Hant-ltr-light")
    }
}
