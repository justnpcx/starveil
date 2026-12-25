package com.justnpcx.starveil.ui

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
 * D1 on the More page: title slot → first label 20dp, label → card 8dp,
 * card → next label 24dp, and the tokens stay fixed at 1.3/2.0.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class D1HubSpacingTest {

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

    @Test
    fun `hub page gaps follow the D1 tokens at 1_0 1_3 and 2_0`() {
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
                            HubScreenContent(
                                building = false,
                                onOpenScenes = {},
                                onOpenLogs = {},
                                onOpenDiagnostics = {},
                                onOpenConnections = {},
                                onOpenSettings = {},
                                onOpenAbout = {},
                                onOpenExport = {},
                            )
                        }
                    }
                }
            }
        }

        for ((tag, label) in listOf(1f to "1.0", 1.3f to "1.3", 2f to "2.0")) {
            scale = tag
            rule.waitForIdle()
            val title = rule.onNodeWithTag("title-slot").getUnclippedBoundsInRoot()
            val toolsLabel = rule.onNodeWithTag("hub-tools-label").getUnclippedBoundsInRoot()
            val toolsCard = rule.onNodeWithTag("hub-tools-card").getUnclippedBoundsInRoot()
            val appLabel = rule.onNodeWithTag("hub-app-label").getUnclippedBoundsInRoot()
            val appCard = rule.onNodeWithTag("hub-app-card").getUnclippedBoundsInRoot()

            assertEquals(
                "title→first label at $label",
                20f,
                (toolsLabel.top - title.bottom).value,
                1f,
            )
            assertEquals(
                "label→card at $label",
                8f,
                (toolsCard.top - toolsLabel.bottom).value,
                1f,
            )
            assertEquals(
                "card→next label at $label",
                24f,
                (appLabel.top - toolsCard.bottom).value,
                1f,
            )
            assertEquals(
                "second label→card at $label",
                8f,
                (appCard.top - appLabel.bottom).value,
                1f,
            )
            capture("d1-hub-$label-en-light")
        }
    }
}
