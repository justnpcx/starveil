package com.justnpcx.starveil.feature.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.backup.BackupManager
import com.justnpcx.starveil.core.data.update.UpdateChecker
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * D1 on Settings: search → first group label 12 (control stack), label →
 * card 8, card → footnote 8, footnote → next group label 16, and a group
 * without a footnote sits 24 below the previous card; the tokens stay fixed
 * at 2.0.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class D1SettingsSpacingTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.14-d-20261225").apply { mkdirs() }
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

    private fun viewModel(): SettingsViewModel = SettingsViewModel(
        preferences = B2Prefs(),
        backup = BackupManager(B2Profiles(), B2Groups(), B2Rules(), B2Transaction),
        files = B2Files(),
        crashReporting = B2Crash(),
        updateChecker = UpdateChecker(),
        updateDownloader = B2Downloads(),
        localApiToken = B2Tokens,
        kernel = B2Kernel(),
    )

    private fun gap(message: String, expected: Float, actual: Float) {
        assertEquals(message, expected, actual, 1f)
    }

    @Test
    fun `settings page gaps follow the D1 tokens at 1_0 and 2_0`() {
        val vm = viewModel()
        var scale by mutableFloatStateOf(1f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(StarveilSpacing.topBarHeight)
                                .testTag("title-slot"),
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            SettingsScreen(viewModel = vm)
                        }
                    }
                }
            }
        }
        rule.waitForIdle()

        for ((value, label) in listOf(1f to "1.0", 2f to "2.0")) {
            scale = value
            rule.waitForIdle()
            val title = rule.onNodeWithTag("title-slot").getUnclippedBoundsInRoot()
            val search = rule.onNodeWithTag("settings-search").getUnclippedBoundsInRoot()
            val appearanceLabel = rule.onNodeWithTag("settings-appearance-label").getUnclippedBoundsInRoot()
            val appearanceCard = rule.onNodeWithTag("settings-appearance-card").getUnclippedBoundsInRoot()
            val generalLabel = rule.onNodeWithTag("settings-general-label").getUnclippedBoundsInRoot()
            val generalCard = rule.onNodeWithTag("settings-general-card").getUnclippedBoundsInRoot()
            val connectionLabel = rule.onNodeWithTag("settings-connection-label").getUnclippedBoundsInRoot()
            val connectionCard = rule.onNodeWithTag("settings-connection-card").getUnclippedBoundsInRoot()
            val connectionFootnote = rule.onNodeWithTag("settings-connection-footnote").getUnclippedBoundsInRoot()
            val reconnectLabel = rule.onNodeWithTag("settings-reconnect-label").getUnclippedBoundsInRoot()
            val reconnectCard = rule.onNodeWithTag("settings-reconnect-card").getUnclippedBoundsInRoot()
            val reconnectFootnote = rule.onNodeWithTag("settings-reconnect-footnote").getUnclippedBoundsInRoot()

            gap("title→search at $label", 20f, (search.top - title.bottom).value)
            gap("search→first group label at $label", 12f, (appearanceLabel.top - search.bottom).value)
            gap("appearance label→card at $label", 8f, (appearanceCard.top - appearanceLabel.bottom).value)
            gap("appearance card→general label at $label", 24f, (generalLabel.top - appearanceCard.bottom).value)
            gap("general label→card at $label", 8f, (generalCard.top - generalLabel.bottom).value)
            gap("general card→connection label at $label", 24f, (connectionLabel.top - generalCard.bottom).value)
            gap("connection label→card at $label", 8f, (connectionCard.top - connectionLabel.bottom).value)
            gap("connection card→footnote at $label", 8f, (connectionFootnote.top - connectionCard.bottom).value)
            gap("connection footnote→reconnect label at $label", 16f, (reconnectLabel.top - connectionFootnote.bottom).value)
            gap("reconnect label→card at $label", 8f, (reconnectCard.top - reconnectLabel.bottom).value)
            gap("reconnect card→footnote at $label", 8f, (reconnectFootnote.top - reconnectCard.bottom).value)
            capture("d1-settings-$label-en-light")
        }
    }
}
