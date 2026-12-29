package com.justnpcx.starveil.feature.ssh.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.ProvideTerminalTheme
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.ssh.R
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/**
 * z71 F3: the SSH empty states all use the one StarveilEmptyState card.
 *
 * Keyvault, SFTP folder, port forwarding and the commands sheet each render
 * the shared card (starveil-empty-state) with their own icon/title/body, and
 * no hand-written empty block remains.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SshEmptyStateFTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.22-f-20261229").apply { mkdirs() }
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

    private fun captureDialog(name: String) {
        rule.waitForIdle()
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
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun renderKeyvault() {
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    KeyvaultContent(
                        keys = emptyList(),
                        hosts = emptyList(),
                        onGenerate = { _, _, done -> done(true) },
                        onDelete = { _, done -> done(true) },
                    )
                }
            }
        }
    }

    private fun renderSftp() {
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                ProvideTerminalTheme("light") {
                    Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        SftpScreenContent(
                            state = SftpUiState(hostName = "target", connected = true, path = "/home"),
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
                        )
                    }
                }
            }
        }
    }

    private fun renderForward() {
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                ProvideTerminalTheme("light") {
                    Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        ForwardScreenContent(
                            hostUuid = "host-1",
                            state = ForwardUiState(hostName = "box", connected = true, rules = emptyList()),
                            onBack = {},
                            onSave = {},
                            onToggleEnabled = { _, _ -> },
                            onSetBindLan = { _, _ -> },
                            onDelete = {},
                            onClearError = {},
                        )
                    }
                }
            }
        }
    }

    private fun renderCommands() {
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    SshCommandsSheet(
                        snippets = emptyList(),
                        hostUuid = "h1",
                        guideSeen = true,
                        onGuideDismiss = {},
                        onInsert = {},
                        onSave = {},
                        onToggle = { _, _ -> },
                        onDelete = {},
                        onDismiss = {},
                    )
                }
            }
        }
    }

    private fun assertCard(message: String) {
        rule.onNodeWithTag("starveil-empty-state").assertExists()
        val card = rule.onNodeWithTag("starveil-empty-state").fetchSemanticsNode().let { node ->
            node.boundsInRoot
        }
        val density = rule.activity.resources.displayMetrics.density
        val left = card.left / density
        val right = card.right / density
        assertTrue(
            "$message card spans 16..344dp, got $left..$right",
            kotlin.math.abs(left - 16f) <= 1f && kotlin.math.abs(right - 344f) <= 1f,
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `keyvault empty uses shared card and zh-Hans copy`() {
        renderKeyvault()
        rule.onNodeWithTag("ssh-keyvault-empty").assertExists()
        rule.onNodeWithText("还没有密钥").assertExists()
        rule.onNodeWithText("生成一把 Ed25519 密钥用于公钥登录。").assertExists()
        assertCard("keyvault")
        capture("ssh-keyvault-empty-1.0-zh-Hans-ltr-light")
    }

    @Test
    fun `keyvault empty en copy`() {
        renderKeyvault()
        rule.onNodeWithText("No keys yet").assertExists()
        assertCard("keyvault")
        capture("ssh-keyvault-empty-1.0-en-ltr-light")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `sftp folder empty uses shared card`() {
        renderSftp()
        rule.onNodeWithTag("ssh-sftp-empty").assertExists()
        rule.onNodeWithText("此文件夹为空").assertExists()
        rule.onNodeWithText("上传文件或新建文件夹。").assertExists()
        assertCard("sftp")
        capture("ssh-sftp-empty-1.0-zh-Hans-ltr-light")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `forward rules empty uses shared card`() {
        renderForward()
        rule.onNodeWithTag("ssh-forward-empty").assertExists()
        rule.onNodeWithText("暂无转发规则").assertExists()
        rule.onNodeWithText("为此主机创建 -L、-R 或 -D 规则，随会话启动与停止。").assertExists()
        assertCard("forward")
        capture("ssh-forward-empty-1.0-zh-Hans-ltr-light")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `commands sheet empty uses shared card`() {
        renderCommands()
        rule.onNodeWithTag("ssh-commands-empty").assertExists()
        rule.onNodeWithText("还没有命令").assertExists()
        rule.onNodeWithText("保存常用命令，点一下即可发送到终端。").assertExists()
        rule.onNodeWithTag("starveil-empty-state").assertExists()
        captureDialog("ssh-commands-empty-1.0-zh-Hans-ltr-light")
    }

    @Test
    fun `source tree keeps only the shared empty state`() {
        val root = File(System.getProperty("starveil.rootDir") ?: error("starveil.rootDir is not set"))
        assertTrue(
            "EmptyState.kt is deleted",
            !File(root, "core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/EmptyState.kt").exists(),
        )
        val mainDirs = listOf(File(root, "core/ui/src/main"), File(root, "app/src/main")) +
            File(root, "feature").listFiles().orEmpty().map { File(it, "src/main") }
        val sources = mainDirs
            .flatMap { dir -> dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList() }
        sources.forEach { file ->
            val text = file.readText()
            assertTrue(
                "${file.relativeTo(root)} still imports the deleted EmptyState",
                !text.contains("import com.justnpcx.starveil.core.ui.components.EmptyState"),
            )
        }
        val component = File(
            root,
            "core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilEmptyState.kt",
        ).readText()
        assertTrue("shared card tag", component.contains("testTag(\"starveil-empty-state\")"))
        assertTrue("shared card renders an icon", component.contains("Icon("))
        assertTrue("shared card has title and body", component.contains("StarveilType.rowTitleStrong") && component.contains("StarveilType.rowSub"))
        assertTrue("shared card has a single optional action slot", component.contains("action?.invoke()"))
    }
}
