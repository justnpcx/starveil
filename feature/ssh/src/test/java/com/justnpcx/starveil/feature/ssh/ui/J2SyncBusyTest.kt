package com.justnpcx.starveil.feature.ssh.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.sync.WebdavRoute
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** z71 J2: encrypted sync busy state shows progress and never swallows taps. */
@RunWith(AndroidJUnit4::class)
@Config(
    sdk = [34],
    qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi",
    application = android.app.Application::class,
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class J2SyncBusyTest {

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

    private fun show(content: @Composable () -> Unit) {
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    content()
                }
            }
        }
    }

    @Test
    fun `busy state renders progress and stage and busy rows still respond`() {
        var busyTaps = 0
        var syncTaps = 0
        show {
            SyncScreenContent(
                ui = SyncViewModel.UiState(
                    configured = true,
                    unlocked = true,
                    webdavConfigured = true,
                    webdavUrl = "https://dav.example.com/dav",
                    webdavUsername = "alice",
                    webdavRoute = WebdavRoute.Direct,
                ),
                busy = true,
                busyStage = R.string.ssh_sync_stage_syncing,
                onBusyTap = { busyTaps++ },
                onSyncWebdavNow = { syncTaps++ },
            )
        }
        rule.onNodeWithTag("ssh-sync-progress").assertExists()
        rule.onNodeWithTag("ssh-sync-progress-stage")
            .assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_sync_stage_syncing)).assertExists()
        capture("j2-sync-busy-1.0-zh-Hans-ltr-light")
        rule.onNodeWithTag("ssh-webdav-sync-now").performScrollTo().performClick()
        assertEquals("busy WebDAV row reports instead of swallowing", 1, busyTaps)
        assertEquals("busy row must not start a second sync", 0, syncTaps)
        rule.onNodeWithTag("ssh-sync-export").performScrollTo().performClick()
        assertEquals("busy backup row reports instead of swallowing", 2, busyTaps)
    }

    @Test
    fun `busy progress exposes the stage text for force pull`() {
        show {
            SyncScreenContent(
                ui = SyncViewModel.UiState(
                    configured = true,
                    unlocked = true,
                    webdavConfigured = true,
                    pausedHeadRev = 3,
                    pausedHeadHash = "abc",
                    pausedReason = "rollback",
                ),
                busy = true,
                busyStage = R.string.ssh_sync_stage_force_pull,
            )
        }
        rule.onNodeWithTag("ssh-sync-progress").assertExists()
        rule.onNodeWithTag("ssh-sync-progress-stage")
            .assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_sync_stage_force_pull)).assertExists()
        capture("j2-sync-busy-pull-1.0-zh-Hans-ltr-light")
    }
}
