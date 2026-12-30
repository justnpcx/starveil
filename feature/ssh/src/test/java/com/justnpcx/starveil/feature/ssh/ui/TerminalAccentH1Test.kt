package com.justnpcx.starveil.feature.ssh.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.ThemeColor
import com.justnpcx.starveil.core.ui.theme.DarkPalette
import com.justnpcx.starveil.core.ui.theme.LightPalette
import com.justnpcx.starveil.core.ui.theme.ProvideTerminalTheme
import com.justnpcx.starveil.core.ui.theme.PureBlackPalette
import com.justnpcx.starveil.core.ui.theme.StarveilPalette
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.theme.TerminalAlphas
import com.justnpcx.starveil.core.ui.theme.TerminalColorsAccess
import com.justnpcx.starveil.core.ui.theme.terminalColorsFor
import com.justnpcx.starveil.core.ui.theme.withAccent
import com.justnpcx.starveil.core.ui.theme.withTheme
import com.justnpcx.starveil.feature.ssh.sftp.SftpEntry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private fun h1OutDir(): File {
    val root = System.getProperty("starveil.rootDir") ?: error("starveil.rootDir is not set")
    return File(root, "docs/recordings/1.0.22-h-20261229").apply { mkdirs() }
}

/**
 * z71 H1: terminal accent roles follow the five app theme presets.
 *
 * Cursor, key-bar indicator, SFTP progress and Forward selection all read the
 * theme accent token; the static terminal scheme tables no longer carry a
 * hard-coded mist-purple accent.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TerminalAccentH1Test {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun baseFor(scheme: String): StarveilPalette = when (scheme) {
        "light" -> LightPalette
        "pureblack" -> PureBlackPalette
        else -> DarkPalette
    }

    private fun capture(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(h1OutDir(), "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun transferState() = SftpUiState(
        hostName = "prod",
        connected = true,
        path = "/srv",
        entries = listOf(SftpEntry("release.tar", false, size = 4096)),
        transfer = SftpTransferUi(
            upload = true,
            fileName = "release.tar",
            done = 512 * 1024,
            total = 1024 * 1024,
            percent = 50,
        ),
    )

    @Test
    fun `terminal accent roles follow all five themes in every scheme`() {
        for (scheme in listOf("light", "dark", "pureblack")) {
            val base = baseFor(scheme)
            val accents = mutableSetOf<Color>()
            for (theme in ThemeColor.entries) {
                val outer = base.withTheme(theme)
                val colors = terminalColorsFor(scheme).withAccent(outer)
                assertEquals("$scheme/$theme accent", outer.accent, colors.accent)
                assertEquals("$scheme/$theme prompt", outer.accent, colors.prompt)
                assertEquals("$scheme/$theme accentSolid", outer.accentSolid, colors.accentSolid)
                assertEquals("$scheme/$theme accentStrong", outer.accentStrong, colors.accentStrong)
                assertEquals("$scheme/$theme onAccent", outer.onAccent, colors.onAccent)
                assertEquals("$scheme/$theme composeOverlayBg", outer.accentSolid, colors.composeOverlayBg)
                assertEquals("$scheme/$theme keyArmedBg", outer.accentStrong, colors.keyArmedBg)
                assertEquals(
                    "$scheme/$theme selectionBg",
                    outer.accent.copy(alpha = TerminalAlphas.selection),
                    colors.selectionBg,
                )
                accents += colors.accent
            }
            assertEquals("$scheme must show five distinct theme accents", 5, accents.size)
        }
    }

    @Test
    fun `scheme tables derive their resting accent from palette tokens not mist hex`() {
        assertEquals(DarkPalette.accent, terminalColorsFor("dark").accent)
        assertEquals(LightPalette.accent, terminalColorsFor("light").accent)
        assertEquals(DarkPalette.accent, terminalColorsFor("pureblack").accent)
        assertEquals(DarkPalette.accent, terminalColorsFor("dark").prompt)
        assertEquals(LightPalette.accent, terminalColorsFor("light").prompt)
        val root = File(System.getProperty("starveil.rootDir") ?: error("starveil.rootDir is not set"))
        val terminalTheme = File(
            root,
            "core/ui/src/main/java/com/justnpcx/starveil/core/ui/theme/TerminalTheme.kt",
        ).readText()
        for (hex in listOf("hexFFB3A6D9", "hexFF6941C6", "0x40B3A6D9", "0x406941C6")) {
            assertTrue("TerminalTheme must not pin mist accent $hex", !terminalTheme.contains(hex))
        }
        val sshMain = File(root, "feature/ssh/src/main").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .joinToString("\n") { it.readText() }
        for (needle in listOf(
            "cursorColor = colors.accent",
            "composeOverlayColor = colors.composeOverlayBg",
            "if (active) colors.accent else colors.muted",
            "if (selected) colors.accent else colors.card",
            "color = colors.accent",
        )) {
            assertTrue("accent call site missing: $needle", sshMain.contains(needle))
        }
        assertTrue("no hard-coded hex in ssh main", !Regex("""Color\(0x[0-9A-Fa-f]{8}\)""").containsMatchIn(sshMain))
    }

    @Test
    fun `switching theme recolors the open terminal accent in place without resetting state`() {
        var theme by mutableStateOf(ThemeColor.INK_BLUE)
        var capturedAccent: Color? = null
        var capturedPrompt: Color? = null
        var capturedToken: Any? = null
        rule.setContent {
            StarveilTheme(darkTheme = true, themeColor = theme) {
                ProvideTerminalTheme("dark") {
                    val colors = TerminalColorsAccess.current
                    val token = remember { Any() }
                    capturedAccent = colors.accent
                    capturedPrompt = colors.prompt
                    capturedToken = token
                }
            }
        }
        rule.waitForIdle()
        val blueAccent = DarkPalette.withTheme(ThemeColor.INK_BLUE).accent
        assertEquals(blueAccent, capturedAccent)
        assertEquals(blueAccent, capturedPrompt)
        val tokenBefore = capturedToken
        theme = ThemeColor.CLAY
        rule.waitForIdle()
        val clayAccent = DarkPalette.withTheme(ThemeColor.CLAY).accent
        assertNotEquals(blueAccent, clayAccent)
        assertEquals(clayAccent, capturedAccent)
        assertEquals(clayAccent, capturedPrompt)
        assertSame("page state must survive the theme switch", tokenBefore, capturedToken)
    }

    @Test
    fun `captures the SFTP progress accent for all five themes`() {
        var theme by mutableStateOf(ThemeColor.INK_BLUE)
        rule.setContent {
            StarveilTheme(darkTheme = false, themeColor = theme) {
                ProvideTerminalTheme("light") {
                    Box(Modifier.fillMaxSize().background(com.justnpcx.starveil.core.ui.theme.StarveilColors.bg)) {
                        SftpScreenContent(
                            state = transferState(),
                            onBack = {},
                            onRetry = {},
                            onEnter = {},
                            onNavigate = {},
                            onUp = {},
                            onToggleHidden = {},
                            onUpload = {},
                            onDownload = { _, _ -> },
                            onMkdir = {},
                            onRename = { _, _ -> },
                            onDelete = {},
                            onCancelTransfer = {},
                            onConfirmOverwrite = {},
                            onDismissError = {},
                            scheme = "light",
                        )
                    }
                }
            }
        }
        for (themeColor in ThemeColor.entries) {
            theme = themeColor
            capture(
                "h1-sftp-progress-transfer-1.0-zh-Hans-ltr-light-${themeColor.name.lowercase().replace("_", "")}",
            )
        }
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
    fun `captures dark english terminal progress`() {
        rule.setContent {
            StarveilTheme(darkTheme = true, themeColor = ThemeColor.INK_BLUE) {
                ProvideTerminalTheme("dark") {
                    Box(Modifier.fillMaxSize().background(com.justnpcx.starveil.core.ui.theme.StarveilColors.bg)) {
                        SftpScreenContent(
                            state = transferState(),
                            onBack = {},
                            onRetry = {},
                            onEnter = {},
                            onNavigate = {},
                            onUp = {},
                            onToggleHidden = {},
                            onUpload = {},
                            onDownload = { _, _ -> },
                            onMkdir = {},
                            onRename = { _, _ -> },
                            onDelete = {},
                            onCancelTransfer = {},
                            onConfirmOverwrite = {},
                            onDismissError = {},
                            scheme = "dark",
                        )
                    }
                }
            }
        }
        capture("h1-sftp-progress-transfer-1.0-en-ltr-dark-inkblue")
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `captures pure black zh-Hant progress with clay accent`() {
        rule.setContent {
            StarveilTheme(darkTheme = true, pureBlack = true, themeColor = ThemeColor.CLAY) {
                ProvideTerminalTheme("pureblack") {
                    Box(Modifier.fillMaxSize().background(com.justnpcx.starveil.core.ui.theme.StarveilColors.bg)) {
                        SftpScreenContent(
                            state = transferState(),
                            onBack = {},
                            onRetry = {},
                            onEnter = {},
                            onNavigate = {},
                            onUp = {},
                            onToggleHidden = {},
                            onUpload = {},
                            onDownload = { _, _ -> },
                            onMkdir = {},
                            onRename = { _, _ -> },
                            onDelete = {},
                            onCancelTransfer = {},
                            onConfirmOverwrite = {},
                            onDismissError = {},
                            scheme = "pureblack",
                        )
                    }
                }
            }
        }
        capture("h1-sftp-progress-transfer-1.0-zh-Hant-ltr-black-clay")
    }

    @Test
    fun `captures forced RTL progress with moss green accent`() {
        rule.setContent {
            StarveilTheme(darkTheme = false, themeColor = ThemeColor.MOSS_GREEN) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    ProvideTerminalTheme("light") {
                        Box(Modifier.fillMaxSize().background(com.justnpcx.starveil.core.ui.theme.StarveilColors.bg)) {
                            SftpScreenContent(
                                state = transferState(),
                                onBack = {},
                                onRetry = {},
                                onEnter = {},
                                onNavigate = {},
                                onUp = {},
                                onToggleHidden = {},
                                onUpload = {},
                                onDownload = { _, _ -> },
                                onMkdir = {},
                                onRename = { _, _ -> },
                                onDelete = {},
                                onCancelTransfer = {},
                                onConfirmOverwrite = {},
                                onDismissError = {},
                                scheme = "light",
                            )
                        }
                    }
                }
            }
        }
        capture("h1-sftp-progress-transfer-1.0-zh-Hans-rtl-light-mossgreen")
    }
}
