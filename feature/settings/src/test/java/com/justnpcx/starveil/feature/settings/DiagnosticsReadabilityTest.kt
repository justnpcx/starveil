package com.justnpcx.starveil.feature.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.diagnostics.doctor.Severity
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilCompactField
import com.justnpcx.starveil.core.ui.components.StarveilIconAction
import com.justnpcx.starveil.core.ui.components.StarveilPillAction
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * B3b (R-04b): Diagnostics at 2.0 — Doctor title/cause wrap to two lines (with
 * a visible ellipsis if longer), the action column keeps its minimum width,
 * example chips scroll horizontally with the selected one in view, and the
 * input placeholder shows all three lines while the field grows.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DiagnosticsReadabilityTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.13-b-2026-12-24").apply { mkdirs() }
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

    private fun layoutOf(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.first()
    }

    @Test
    fun `diagnostics at 2_0 wraps doctor text, scrolls examples and grows the placeholder`() {
        val placeholder = rule.activity.getString(R.string.rule_test_input_placeholder)
        val batteryTitle = rule.activity.getString(R.string.doctor_finding_battery_title)
        val batteryCause = rule.activity.getString(R.string.doctor_finding_battery_cause)
        val openLabel = rule.activity.getString(R.string.doctor_action_open)
        var scale by mutableFloatStateOf(1.0f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(horizontal = StarveilSpacing.pageMargin, vertical = StarveilSpacing.sm),
                    ) {
                        StarveilCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                ) {
                                    StarveilCompactField(
                                        value = "",
                                        onValueChange = {},
                                        placeholder = placeholder,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("compact-field"),
                                    )
                                    StarveilIconAction(
                                        icon = StarveilIcons.Clipboard,
                                        contentDescription = "Paste",
                                        onClick = {},
                                    )
                                }
                                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                                ExampleDomainChips(
                                    query = "youtube.com",
                                    onPick = {},
                                    modifier = Modifier.testTag("example-chips"),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(StarveilSpacing.md))
                        StarveilCard(modifier = Modifier.fillMaxWidth()) {
                            DoctorProblemRow(
                                title = batteryTitle,
                                cause = batteryCause,
                                severity = Severity.WARNING,
                                action = {
                                    StarveilPillAction(text = openLabel, onClick = {})
                                },
                            )
                        }
                    }
                }
            }
        }
        listOf(1.0f, 1.3f, 2.0f).forEach { s ->
            scale = s
            rule.waitForIdle()
            if (s == 2.0f) {
                // Placeholder: full text in <= 3 lines, no ellipsis, field grew.
                val phLayout = layoutOf(placeholder)
                assertTrue("placeholder <= 3 lines", phLayout.lineCount in 1..3)
                val lastLine = phLayout.lineCount - 1
                val phEllipsized = (0..lastLine).any { phLayout.isLineEllipsized(it) }
                if (phEllipsized) {
                    // Pinned at maxLines = 3: a longer placeholder ends in a
                    // visible ellipsis instead of clipping.
                    assertTrue("placeholder ellipsis is on the last line", phLayout.isLineEllipsized(lastLine))
                } else {
                    assertEquals("placeholder laid out whole", placeholder.length, phLayout.getLineEnd(lastLine))
                }
                val field = rule.onNodeWithTag("compact-field").getUnclippedBoundsInRoot()
                assertTrue(
                    "field grows past 52dp at 2.0: ${field.bottom - field.top}",
                    (field.bottom - field.top).value > 52f,
                )
                // Example chips: horizontal scroll, selected youtube.com in view.
                val selected = rule.onNodeWithText("youtube.com").assertIsDisplayed()
                val root = rule.onRoot().getUnclippedBoundsInRoot()
                val chipBounds = selected.getUnclippedBoundsInRoot()
                assertTrue("selected example chip on screen: $chipBounds vs $root", chipBounds.left >= root.left && chipBounds.right <= root.right)
                val chipLayout = layoutOf("youtube.com")
                assertEquals("youtube.com one line", 1, chipLayout.lineCount)
                assertEquals("youtube.com whole", "youtube.com".length, chipLayout.getLineEnd(0))
                assertFalse("youtube.com not clipped", chipLayout.isLineEllipsized(0))
                // Doctor row: title/cause <= 2 lines, ellipsis visible if longer.
                listOf(batteryTitle, batteryCause).forEach { text ->
                    val layout = layoutOf(text)
                    assertTrue("$text <= 2 lines", layout.lineCount in 1..2)
                    val overflow = layout.didOverflowHeight || layout.isLineEllipsized(layout.lineCount - 1)
                    if (overflow) {
                        assertTrue(
                            "$text must show an ellipsis rather than clip silently",
                            layout.isLineEllipsized(layout.lineCount - 1),
                        )
                    } else {
                        assertEquals("$text laid out whole", text.length, layout.getLineEnd(layout.lineCount - 1))
                    }
                }
                // Action column keeps its minimum width and is not squeezed.
                val action = rule.onNodeWithText(openLabel).getUnclippedBoundsInRoot()
                assertTrue(
                    "action column min width ${StarveilSpacing.diagnosisActionColumn}: ${action.right - action.left}",
                    (action.right - action.left).value >= StarveilSpacing.diagnosisActionColumn.value - 0.6f,
                )
                val title = rule.onNodeWithText(batteryTitle).getUnclippedBoundsInRoot()
                assertTrue("title column does not overlap action", title.right.value <= action.left.value + 0.5f)
            }
            capture("b3b-diagnostics-${String.format(Locale.US, "%.1f", s)}")
        }
    }
}
