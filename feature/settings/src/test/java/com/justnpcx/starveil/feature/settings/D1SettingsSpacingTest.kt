package com.justnpcx.starveil.feature.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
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
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.backup.BackupManager
import com.justnpcx.starveil.core.data.update.UpdateChecker
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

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
        File(root, "docs/evidence/1.0.15").apply { mkdirs() }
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
                                .height(StarveilSpacing.secondaryTopBarHeight)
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

            gap("title→search at $label", 12f, (search.top - title.bottom).value)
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
            capture("a-settings-$label-en-light")
            capture("rescan-route-settings-$label-en-light")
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

    @Test
    fun `custom theme sheet opens complete at 1_0 and 2_0`() {
        val vm = viewModel()
        var scale by mutableFloatStateOf(1f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Column(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        Box(modifier = Modifier.weight(1f)) {
                            SettingsScreen(viewModel = vm)
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.onAllNodes(hasContentDescription("Custom")).onFirst().performClick()
        rule.waitForIdle()
        val sheet10 = rule.onNodeWithTag("sheet-theme-custom", useUnmergedTree = true).getUnclippedBoundsInRoot()
        println("D_SHEET theme-custom 1.0 sheet=$sheet10")
        assertEquals("custom theme sheet bottom at screen bottom", 800f, sheet10.bottom.value, 1f)
        assertTrue("custom theme sheet complete, not half (h=${sheet10.bottom.value - sheet10.top.value})", sheet10.bottom.value - sheet10.top.value > 600f)
        captureDialog("d-sheet-theme-custom-1.0-en")

        scale = 2.0f
        rule.waitForIdle()
        val sheet20 = rule.onNodeWithTag("sheet-theme-custom", useUnmergedTree = true).getUnclippedBoundsInRoot()
        println("D_SHEET theme-custom 2.0 sheet=$sheet20")
        assertEquals("2.0 custom theme sheet bottom at screen bottom", 800f, sheet20.bottom.value, 1f)
        captureDialog("d-sheet-theme-custom-2.0-en")
    }
}
