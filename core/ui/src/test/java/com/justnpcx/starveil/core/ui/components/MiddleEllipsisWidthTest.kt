package com.justnpcx.starveil.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.theme.StarveilType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * T7/T9 v3: the name column is 116dp wide at 15sp. A name that does not fit
 * is cut in the middle by measured glyph width and the cut text fills the
 * column; a short name stays whole. Re-checked after the Inter font landed.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MiddleEllipsisWidthTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val longName = "HY2+Reality-hy2-443"

    @Test
    fun `the measured middle ellipsis fills the 116dp name column at 15sp`() {
        rule.setContent {
            StarveilTheme {
                Box(
                    modifier = Modifier
                        .width(116.dp)
                        .background(Color.White)
                        .testTag("cell"),
                ) {
                    MiddleEllipsisText(
                        text = longName,
                        style = StarveilType.rowTitle,
                        color = Color.Black,
                    )
                }
            }
        }
        rule.waitForIdle()
        val cell = rule.onNodeWithTag("cell").getUnclippedBoundsInRoot()
        val shown = rule.onNodeWithText("…", substring = true, useUnmergedTree = true)
        shown.assertExists()
        rule.onNodeWithText(longName, useUnmergedTree = true).assertDoesNotExist()
        val text = shown.getUnclippedBoundsInRoot()
        val width = (text.right - text.left).value
        assertTrue("ellipsis text should fill 116dp, was $width", width >= 100f)
        assertTrue("ellipsis text must stay inside 116dp, was $width", width <= (cell.right - cell.left).value + 0.5f)
        assertTrue("head is kept", text.left.value - cell.left.value <= 1f)
    }

    @Test
    fun `a short name is shown whole`() {
        rule.setContent {
            StarveilTheme {
                Box(
                    modifier = Modifier
                        .width(116.dp)
                        .background(Color.White)
                        .testTag("cell"),
                ) {
                    MiddleEllipsisText(
                        text = "Tokyo",
                        style = StarveilType.rowTitle,
                        color = Color.Black,
                    )
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("Tokyo", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("…", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `the tail-favoured budget keeps the identifying suffix`() {
        val name = "HY2+Reality-hy2-443"
        // Budget includes the ellipsis; tail = max(3, ceil((keep-1)*0.3)).
        assertEquals("HY2+Reali…-443", middleEllipsis(name, 14))
        assertEquals("HY2+Rea…-443", middleEllipsis(name, 12))
        assertEquals("HY…443", middleEllipsis(name, 6))
        assertEquals("H…443", middleEllipsis(name, 5))
        // Budgets of 4 or less keep the old half-half split.
        assertEquals("H…43", middleEllipsis(name, 4))
        assertEquals("…", middleEllipsis(name, 1))
        assertEquals("", middleEllipsis(name, 0))
    }

    @Test
    fun `fontScale 1_3 still truncates inside 116dp without wrapping`() {
        rule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, 1.3f)) {
                StarveilTheme {
                    Box(
                        modifier = Modifier
                            .width(116.dp)
                            .background(Color.White)
                            .testTag("cell"),
                    ) {
                        MiddleEllipsisText(
                            text = longName,
                            style = StarveilType.rowTitle,
                            color = Color.Black,
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val cell = rule.onNodeWithTag("cell").getUnclippedBoundsInRoot()
        val shown = rule.onNodeWithText("…", substring = true, useUnmergedTree = true)
        shown.assertExists()
        val text = shown.getUnclippedBoundsInRoot()
        assertTrue(
            "fontScale 1.3 must stay inside 116dp",
            (text.right - text.left).value <= (cell.right - cell.left).value + 0.5f,
        )
        assertTrue(
            "fontScale 1.3 stays single line",
            (text.bottom - text.top).value <= 40f,
        )
    }
}
