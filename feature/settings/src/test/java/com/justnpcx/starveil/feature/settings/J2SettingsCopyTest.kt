package com.justnpcx.starveil.feature.settings

import android.content.ClipboardManager
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.backup.BackupManager
import com.justnpcx.starveil.core.data.update.UpdateChecker
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** z71 J2: settings copy actions confirm with a "已复制" snackbar. */
@RunWith(AndroidJUnit4::class)
@Config(
    sdk = [34],
    qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi",
    application = android.app.Application::class,
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class J2SettingsCopyTest {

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
    fun `copy local api token shows copied snackbar`() {
        val prefs = B2Prefs()
        runBlocking { prefs.setLocalApiEnabled(true) }
        val vm = SettingsViewModel(
            preferences = prefs,
            backup = BackupManager(B2Profiles(), B2Groups(), B2Rules(), B2Transaction),
            files = B2Files(),
            crashReporting = B2Crash(),
            updateChecker = UpdateChecker(),
            updateDownloader = B2Downloads(),
            localApiToken = B2Tokens,
            kernel = B2Kernel(),
        )
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    SettingsScreen(viewModel = vm)
                }
            }
        }
        rule.waitUntil(5_000) {
            runCatching {
                rule.onNodeWithTag("settings-local-api-copy").assertIsEnabled()
                true
            }.getOrDefault(false)
        }
        rule.onNodeWithTag("settings-local-api-copy").performScrollTo().performClick()
        val expected = rule.activity.getString(R.string.settings_copied)
        rule.waitUntil(5_000) {
            rule.onAllNodesWithText(expected).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("settings-snackbar").assertExists()
        val clipboard = rule.activity.getSystemService(ClipboardManager::class.java)
        val copied = clipboard?.primaryClip?.getItemAt(0)?.text?.toString()
        assertEquals("test-token", copied)
        capture("j2-settings-copied-1.0-zh-Hans-ltr-light")
    }
}
