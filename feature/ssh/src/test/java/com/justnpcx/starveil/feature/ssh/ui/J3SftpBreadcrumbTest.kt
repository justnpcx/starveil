package com.justnpcx.starveil.feature.ssh.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.ProvideTerminalTheme
import com.justnpcx.starveil.feature.ssh.sftp.SftpPaths
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** z71 J3: deep SFTP breadcrumbs auto-scroll to the current directory and stay scrollable. */
@RunWith(AndroidJUnit4::class)
@Config(
    sdk = [34],
    qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi",
    application = android.app.Application::class,
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class J3SftpBreadcrumbTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir") ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.22-j-20261230").apply { mkdirs() }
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
    fun `deep breadcrumb scrolls to the current directory and can scroll back`() {
        val deepPath = "/home/alice/projects/2026/demo"
        val crumbs = SftpPaths.breadcrumbs(deepPath)
        assertTrue("fixture is at least 5 levels deep", crumbs.size >= 6)
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                ProvideTerminalTheme("dark") {
                    Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        SftpScreenContent(
                            state = SftpUiState(
                                hostName = "prod-web",
                                connected = true,
                                path = deepPath,
                                entries = emptyList(),
                            ),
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
        val last = crumbs.lastIndex
        rule.waitUntil(5_000) {
            val root = rule.onNodeWithTag("ssh-sftp-breadcrumb").getUnclippedBoundsInRoot()
            val current = rule.onNodeWithTag("ssh-sftp-crumb-$last").getUnclippedBoundsInRoot()
            current.left.value >= root.left.value && current.right.value <= root.right.value + 0.5f
        }
        val root = rule.onNodeWithTag("ssh-sftp-breadcrumb").getUnclippedBoundsInRoot()
        val first = rule.onNodeWithTag("ssh-sftp-crumb-0").getUnclippedBoundsInRoot()
        val current = rule.onNodeWithTag("ssh-sftp-crumb-$last").getUnclippedBoundsInRoot()
        assertTrue("current directory visible after auto scroll", current.right.value <= root.right.value + 0.5f)
        assertTrue("first crumb scrolled out to the left", first.left.value < root.left.value)
        capture("j3-sftp-breadcrumb-deep-1.0-zh-Hans-ltr-light")

        rule.onNodeWithTag("ssh-sftp-breadcrumb").performTouchInput { swipeRight() }
        rule.waitUntil(5_000) {
            val f = rule.onNodeWithTag("ssh-sftp-crumb-0").getUnclippedBoundsInRoot()
            f.left.value >= root.left.value - 0.5f
        }
        capture("j3-sftp-breadcrumb-manual-scroll-1.0-zh-Hans-ltr-light")
    }
}
