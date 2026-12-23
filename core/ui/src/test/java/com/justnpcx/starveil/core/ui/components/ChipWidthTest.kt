package com.justnpcx.starveil.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * T4 v3: the three diagnostic chips share one 296dp row (~93dp each) and the
 * five log chips share one 328dp row (62.4dp each). Re-checked after the Inter
 * font landed: at fontScale 1.3 the label auto-shrinks to its 11sp floor and
 * stays on one line without visual overflow.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChipWidthTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun assertRow(
        widthDp: Int,
        gap: androidx.compose.ui.unit.Dp,
        labels: List<String>,
        expectedEach: Float,
        fontScale: Float,
    ) {
        rule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                StarveilTheme {
                    Box(modifier = Modifier.width(widthDp.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(gap),
                        ) {
                            labels.forEachIndexed { index, label ->
                                StarveilChip(
                                    label = label,
                                    selected = index == 0,
                                    onClick = {},
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("chip$index"),
                                    fillWidth = true,
                                )
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        val first = rule.onNodeWithTag("chip0").getUnclippedBoundsInRoot()
        labels.forEachIndexed { index, label ->
            val bounds = rule.onNodeWithTag("chip$index").getUnclippedBoundsInRoot()
            val width = (bounds.right - bounds.left).value
            assertEquals("chip $index width at fontScale $fontScale", expectedEach, width, 0.6f)
            val text = rule.onNodeWithText(label, useUnmergedTree = true)
            text.assertExists()
            val textBounds = text.getUnclippedBoundsInRoot()
            val layout = layout(text)
            assertEquals("label stays on one line at fontScale $fontScale", 1, layout.lineCount)
            assertFalse(
                "label must not be clipped horizontally at fontScale $fontScale: $label " +
                    "size=${layout.size} chip=${(bounds.right - bounds.left).value}",
                layout.didOverflowWidth,
            )
            assertEquals(
                "the whole label is laid out at fontScale $fontScale",
                label.length,
                layout.getLineEnd(0),
            )
            assertEquals(
                "label centred in its chip at fontScale $fontScale",
                ((bounds.left + bounds.right) / 2).value,
                ((textBounds.left + textBounds.right) / 2).value,
                1.5f,
            )
        }
        assertEquals(
            "chips start at the row edge",
            first.left.value,
            rule.onNodeWithTag("chip0").getUnclippedBoundsInRoot().left.value,
            0.5f,
        )
    }

    private fun layout(node: androidx.compose.ui.test.SemanticsNodeInteraction): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.first()
    }

    private val diagnostics = listOf("google.com", "baidu.com", "youtube.com")
    private val logLevels = listOf("ALL", "DEBUG", "INFO", "WARN", "ERROR")

    @Test
    fun `diagnostic chips are equal width in one row at fontScale 1_0`() {
        assertRow(296, StarveilSpacing.sm, diagnostics, (296f - 16f) / 3f, 1.0f)
    }

    @Test
    fun `diagnostic chips are equal width in one row at fontScale 1_3`() {
        assertRow(296, StarveilSpacing.sm, diagnostics, (296f - 16f) / 3f, 1.3f)
    }

    @Test
    fun `log chips are equal width in one row at fontScale 1_0`() {
        assertRow(328, StarveilSpacing.xs, logLevels, (328f - 16f) / 5f, 1.0f)
    }

    @Test
    fun `log chips are equal width in one row at fontScale 1_3`() {
        assertRow(328, StarveilSpacing.xs, logLevels, (328f - 16f) / 5f, 1.3f)
    }
}
