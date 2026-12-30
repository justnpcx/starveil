package com.justnpcx.starveil.feature.ssh.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.ThemeColor
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.ProvideTerminalTheme
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.sftp.SftpEntry
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper

private fun h2OutDir(): File {
    val root = System.getProperty("starveil.rootDir") ?: error("starveil.rootDir is not set")
    return File(root, "docs/recordings/1.0.22-h-20261229").apply { mkdirs() }
}

/**
 * z71 H2: screenshots of the SFTP folder/file action menu, rename prefill,
 * delete confirmation and success snackbar, with en / zh-Hant / dark / pure
 * black / forced RTL faces.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SftpH2CaptureTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun state() = SftpUiState(
        hostName = "prod",
        connected = true,
        path = "/srv/app",
        entries = listOf(
            SftpEntry("logs", true, mtimeSeconds = 1700000000),
            SftpEntry("config.yaml", false, size = 2048, mtimeSeconds = 1700000000),
        ),
    )

    private fun capture(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(h2OutDir(), "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun captureDialog(name: String) {
        rule.waitForIdle()
        captureDialogNoIdle(name)
    }

    private fun captureDialogNoIdle(name: String) {
        val dialog = ShadowDialog.getLatestDialog()
        requireNotNull(dialog) { "no dialog shown for $name" }
        val base = rule.activity.window.decorView
        val width = base.width.takeIf { it > 0 } ?: 1080
        val height = base.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        base.draw(canvas)
        val decor = dialog.window!!.decorView
        val metrics = rule.activity.resources.displayMetrics
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(metrics.widthPixels, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(metrics.heightPixels, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, metrics.widthPixels, metrics.heightPixels)
        val scrim = Paint().apply {
            color = android.graphics.Color.BLACK
            alpha = (Motion.scrim * 255).toInt()
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrim)
        decor.draw(canvas)
        File(h2OutDir(), "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun render(
        dark: Boolean = true,
        black: Boolean = false,
        theme: ThemeColor = ThemeColor.INK_BLUE,
        scheme: String = if (dark) "dark" else "light",
        rtl: Boolean = false,
        snackbar: SnackbarHostState? = null,
        snackbarMessage: String? = null,
    ) {
        rule.setContent {
            StarveilTheme(darkTheme = dark, pureBlack = black, themeColor = theme) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                ) {
                    ProvideTerminalTheme(scheme) {
                        if (snackbar != null && snackbarMessage != null) {
                            LaunchedEffect(Unit) { snackbar.showSnackbar(snackbarMessage) }
                        }
                        Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                            SftpScreenContent(
                                state = state(),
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
                                scheme = scheme,
                                snackbarHostState = snackbar,
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `captures folder menu and delete confirm in dark`() {
        render()
        rule.onNodeWithTag("ssh-sftp-action-logs").performClick()
        rule.waitForIdle()
        captureDialog("h2-sftp-folder-menu-1.0-zh-Hans-ltr-dark-inkblue")
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_close)).performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-sftp-action-logs").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-sftp-action-delete").performClick()
        rule.waitForIdle()
        captureDialog("h2-sftp-delete-confirm-1.0-zh-Hans-ltr-dark-inkblue")
    }

    @Test
    fun `captures rename prefill in dark`() {
        render()
        rule.onNodeWithTag("ssh-sftp-action-logs").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-sftp-action-rename").performClick()
        // The prompt dialog hosts a text field, which never idles under
        // Robolectric: advance frames manually and capture without waitForIdle.
        rule.mainClock.autoAdvance = false
        repeat(10) { rule.mainClock.advanceTimeByFrame() }
        ShadowLooper.idleMainLooper()
        repeat(10) { rule.mainClock.advanceTimeByFrame() }
        captureDialogNoIdle("h2-sftp-rename-prefill-1.0-zh-Hans-ltr-dark-inkblue")
    }

    @Test
    fun `captures success snackbar in light with moss green accent`() {
        val host = SnackbarHostState()
        val message = rule.activity.getString(R.string.ssh_sftp_notice_renamed)
        render(
            dark = false,
            theme = ThemeColor.MOSS_GREEN,
            scheme = "light",
            snackbar = host,
            snackbarMessage = message,
        )
        rule.waitUntil(5_000) {
            onAllNodesWithTextCount(message) > 0
        }
        capture("h2-sftp-rename-snackbar-1.0-zh-Hans-ltr-light-mossgreen")
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
    fun `captures english file menu in light`() {
        render(dark = false, theme = ThemeColor.CLAY, scheme = "light")
        rule.onNodeWithTag("ssh-sftp-action-config.yaml").performClick()
        rule.waitForIdle()
        captureDialog("h2-sftp-file-menu-1.0-en-ltr-light-clay")
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `captures zh-Hant folder menu in pure black`() {
        render(dark = true, black = true, theme = ThemeColor.GRAPHITE, scheme = "pureblack")
        rule.onNodeWithTag("ssh-sftp-action-logs").performClick()
        rule.waitForIdle()
        captureDialog("h2-sftp-folder-menu-1.0-zh-Hant-ltr-black-graphite")
    }

    @Test
    fun `captures forced RTL folder menu in light`() {
        render(dark = false, theme = ThemeColor.INK_BLUE, scheme = "light", rtl = true)
        rule.onNodeWithTag("ssh-sftp-action-logs").performClick()
        rule.waitForIdle()
        captureDialog("h2-sftp-folder-menu-1.0-zh-Hans-rtl-light-inkblue")
    }

    private fun onAllNodesWithTextCount(text: String): Int =
        rule.onAllNodesWithText(text).fetchSemanticsNodes().size
}
