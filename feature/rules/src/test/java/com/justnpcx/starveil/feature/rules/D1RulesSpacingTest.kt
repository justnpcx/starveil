package com.justnpcx.starveil.feature.rules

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
import com.justnpcx.starveil.core.data.repository.SiteLockRepository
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

/**
 * D1 on the Rules page: title slot → mode label 20, label → card 8,
 * card → footnote 8, footnote → next label 16, and the tokens stay fixed at
 * 1.3/2.0 while the content grows instead of clipping.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h1600dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class D1RulesSpacingTest {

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
        // The measurement window is 1600dp tall; the recorded screenshot keeps
        // the phone's first 800dp so it reads like the other page captures.
        val shown = Bitmap.createBitmap(bitmap, 0, 0, width, minOf(height, 2400))
        File(outDir, "$name.png").outputStream().use {
            shown.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun viewModel(): RulesViewModel = RulesViewModel(
        repository = FakeRules(),
        flowLog = FakeFlowLog(emptyList()),
        preferences = FakePreferences(),
        ruleSets = NoRuleSets,
        packStore = NoRulePacks,
        ruleSetUpdates = NoRuleSetUpdates,
        ruleHits = NoRuleHits,
        undo = RecordingUndo(),
        siteLockRepository = SiteLockRepository(FakeSiteLocks()),
    )

    private fun gap(message: String, expected: Float, actual: Float) {
        assertEquals(message, expected, actual, 1f)
    }

    @Test
    fun `rules page gaps follow the D1 tokens at 1_0 1_3 and 2_0`() {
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
                            RulesScreen(viewModel = vm)
                        }
                    }
                }
            }
        }
        rule.waitUntil(5_000) {
            rule.onAllNodes(
                androidx.compose.ui.test.hasTestTag("rules-mode-label"),
            ).fetchSemanticsNodes().isNotEmpty()
        }
        rule.waitForIdle()

        val heights = mutableMapOf<String, Float>()
        for ((value, label) in listOf(1f to "1.0", 1.3f to "1.3", 2f to "2.0")) {
            scale = value
            rule.waitForIdle()
            val title = rule.onNodeWithTag("title-slot").getUnclippedBoundsInRoot()
            val modeLabel = rule.onNodeWithTag("rules-mode-label").getUnclippedBoundsInRoot()
            val modeCard = rule.onNodeWithTag("rules-mode-card").getUnclippedBoundsInRoot()
            val modeFootnote = rule.onNodeWithTag("rules-mode-footnote").getUnclippedBoundsInRoot()
            val rulesetsLabel = rule.onNodeWithTag("rules-rulesets-label").getUnclippedBoundsInRoot()
            val rulesetsCard = rule.onNodeWithTag("rules-rulesets-card").getUnclippedBoundsInRoot()
            val rulesetsFootnote = rule.onNodeWithTag("rules-rulesets-footnote").getUnclippedBoundsInRoot()
            val moreLabel = rule.onNodeWithTag("rules-more-label").getUnclippedBoundsInRoot()
            val indexCard = rule.onNodeWithTag("rules-index-card").getUnclippedBoundsInRoot()

            gap("title→mode label at $label", 20f, (modeLabel.top - title.bottom).value)
            gap("mode label→card at $label", 8f, (modeCard.top - modeLabel.bottom).value)
            gap("mode card→footnote at $label", 8f, (modeFootnote.top - modeCard.bottom).value)
            gap("mode footnote→rulesets label at $label", 16f, (rulesetsLabel.top - modeFootnote.bottom).value)
            gap("rulesets label→card at $label", 8f, (rulesetsCard.top - rulesetsLabel.bottom).value)
            gap("rulesets card→footnote at $label", 8f, (rulesetsFootnote.top - rulesetsCard.bottom).value)
            gap("rulesets footnote→more label at $label", 16f, (moreLabel.top - rulesetsFootnote.bottom).value)
            gap("more label→index card at $label", 8f, (indexCard.top - moreLabel.bottom).value)
            heights[label] = (modeCard.bottom - modeCard.top).value
            assertTrue(
                "mode card does not overlap its footnote at $label",
                modeFootnote.top.value >= modeCard.bottom.value,
            )
            capture("d1-rules-$label-en-light")
        }
        assertTrue(
            "mode card grows with font scale instead of clipping (2.0 ${heights["2.0"]} > 1.0 ${heights["1.0"]})",
            heights.getValue("2.0") > heights.getValue("1.0"),
        )
    }
}
