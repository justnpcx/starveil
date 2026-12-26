package com.justnpcx.starveil.core.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * B2: the value's minimum width is its measured text width, so 8-digit numbers,
 * units, decimals and minus signs stay whole at 2.0; the title yields width
 * but keeps its 120dp minimum, and all values share one right edge.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EntryRowValueB2Test {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.14-b-20261225").apply { mkdirs() }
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

    private val fixtures = listOf(
        "12345678" to "Rules configured on this device",
        "12.5 MB/s" to "Average throughput over the last hour",
        "-1234.56" to "Session delta since last reset",
    )

    @Test
    fun `longest values stay whole at 2_0 and the title keeps 120dp`() {
        var scale by mutableFloatStateOf(2.0f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(horizontal = StarveilSpacing.pageMargin, vertical = StarveilSpacing.md),
                    ) {
                        Column {
                            fixtures.forEach { (value, title) ->
                                StarveilEntryRow(
                                    title = title,
                                    value = value,
                                    onClick = {},
                                )
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        var rightEdge: Float? = null
        fixtures.forEachIndexed { index, (value, title) ->
            val valueLayout = layoutOf(value)
            assertEquals("$value one line", 1, valueLayout.lineCount)
            assertEquals("$value whole", value.length, valueLayout.getLineEnd(0))
            assertFalse("$value not ellipsized", valueLayout.isLineEllipsized(0))
            val valueBounds = rule.onNode(
                hasTestTag("entry-row-value") and hasText(value),
                useUnmergedTree = true,
            ).getUnclippedBoundsInRoot()
            val titleBounds = rule.onAllNodesWithTag("entry-row-title", useUnmergedTree = true)[index]
                .getUnclippedBoundsInRoot()
            val measuredDp = with(rule.activity.resources.displayMetrics) {
                valueLayout.size.width / density
            }
            assertTrue(
                "$value box width ${(valueBounds.right - valueBounds.left).value} >= measured $measuredDp",
                (valueBounds.right - valueBounds.left).value >= measuredDp - 1f,
            )
            assertTrue(
                "$title title column >= 120dp: ${(titleBounds.right - titleBounds.left).value} " +
                    "value right ${valueBounds.right.value}",
                (titleBounds.right - titleBounds.left).value >= StarveilSpacing.entryRowTitleMinWidth.value - 1f,
            )
            assertTrue("$title does not overlap $value", titleBounds.right.value <= valueBounds.left.value + 0.5f)
            if (rightEdge == null) rightEdge = valueBounds.right.value
            assertEquals("$value right edge on the same line", rightEdge!!, valueBounds.right.value, 1f)
        }
        capture("entryrow-value-2.0-en")
    }

    @Test
    fun `short value at 1_0 keeps the old layout`() {
        var scale by mutableFloatStateOf(1.0f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(horizontal = StarveilSpacing.pageMargin, vertical = StarveilSpacing.md),
                    ) {
                        StarveilEntryRow(
                            title = "Everything else",
                            value = "Direct",
                            onClick = {},
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val valueLayout = layoutOf("Direct")
        assertEquals(1, valueLayout.lineCount)
        assertEquals("Direct".length, valueLayout.getLineEnd(0))
        assertFalse(valueLayout.isLineEllipsized(0))
        val valueBounds = rule.onNodeWithText("Direct", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(
            "1.0 value within old cap",
            (valueBounds.right - valueBounds.left).value <= StarveilSpacing.entryRowValueMaxWidth.value + 0.6f,
        )
        capture("entryrow-value-1.0-en")
    }

    @Test
    fun `conflicting value sinks to a second line keeping title 120dp and the number whole`() {
        val title = "Rules configured on this device"
        val value = "12345678"
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, 2.0f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(horizontal = StarveilSpacing.pageMargin, vertical = StarveilSpacing.md),
                    ) {
                        Column(modifier = Modifier.width(240.dp)) {
                            StarveilEntryRow(
                                title = title,
                                value = value,
                                onClick = {},
                            )
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        val valueLayout = layoutOf(value)
        assertEquals("value one line", 1, valueLayout.lineCount)
        assertEquals("value whole", value.length, valueLayout.getLineEnd(0))
        assertFalse("value not ellipsized", valueLayout.isLineEllipsized(0))
        val valueBounds = rule.onNode(
            hasTestTag("entry-row-value") and hasText(value),
            useUnmergedTree = true,
        ).getUnclippedBoundsInRoot()
        val titleBounds = rule.onNodeWithTag("entry-row-title", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertTrue(
            "title keeps >= 120dp: ${(titleBounds.right - titleBounds.left).value}",
            (titleBounds.right - titleBounds.left).value >= StarveilSpacing.entryRowTitleMinWidth.value - 1f,
        )
        assertTrue(
            "value sinks below the title row",
            valueBounds.top.value >= titleBounds.bottom.value - 0.5f,
        )
        capture("entryrow-value-2.0-conflict-en")
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `value measurement follows font locale and tabular figures`() {
        val value = "12345678"
        val title = "本機規則數量"
        var measuredTnum by mutableFloatStateOf(0f)
        var measuredProp by mutableFloatStateOf(0f)
        rule.setContent {
            val base = LocalDensity.current
            val scaled = Density(base.density, 2.0f)
            val locale = LocalConfiguration.current.locales[0]
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides scaled) {
                    val measurer = rememberTextMeasurer()
                    val tnumStyle = StarveilType.rowSub.copy(fontFeatureSettings = "tnum")
                    measuredTnum = with(scaled) {
                        measurer.measure(value, tnumStyle, maxLines = 1, softWrap = false)
                            .size.width.toDp().value
                    }
                    measuredProp = with(scaled) {
                        measurer.measure(value, StarveilType.rowSub, maxLines = 1, softWrap = false)
                            .size.width.toDp().value
                    }
                    assertTrue("zh-Hant locale observed: $locale", locale.language == "zh")
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(horizontal = StarveilSpacing.pageMargin, vertical = StarveilSpacing.md),
                    ) {
                        StarveilEntryRow(
                            title = title,
                            value = value,
                            onClick = {},
                            valueTabular = true,
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val valueBounds = rule.onNode(
            hasTestTag("entry-row-value") and hasText(value),
            useUnmergedTree = true,
        ).getUnclippedBoundsInRoot()
        val boxWidth = (valueBounds.right - valueBounds.left).value
        assertTrue(
            "tnum value box $boxWidth >= measured tnum $measuredTnum",
            boxWidth >= measuredTnum - 1f,
        )
        assertTrue(
            "tnum box $boxWidth ~ measured tnum $measuredTnum",
            boxWidth <= measuredTnum + 2f,
        )
        val valueLayout = layoutOf(value)
        assertEquals("tnum value one line", 1, valueLayout.lineCount)
        assertFalse("tnum value not ellipsized", valueLayout.isLineEllipsized(0))
        assertTrue("measured widths sane: tnum=$measuredTnum prop=$measuredProp", measuredTnum > 0f)
    }
}
