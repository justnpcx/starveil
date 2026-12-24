package com.justnpcx.starveil.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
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
 * E3: the 64dp short-segment threshold is evaluated in px from the real
 * fontScale 2.0 measurement of "Any Wi-Fi".
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SegmentedSublineFontScaleTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `Any Wi-Fi at fontScale 2 is wider than 64dp and shrinks instead of yielding`() {
        var measuredWidth = 0
        var shortThresholdPx = 0
        rule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 2f)) {
                StarveilTheme {
                    val measurer = rememberTextMeasurer()
                    val density = LocalDensity.current
                    SideEffect {
                        measuredWidth = measurer.measure(
                            "Any Wi-Fi",
                            StarveilType.rowSub,
                            maxLines = 1,
                            softWrap = false,
                        ).size.width
                        shortThresholdPx = with(density) {
                            com.justnpcx.starveil.core.ui.theme.StarveilSpacing.sublineShortMaxWidth.roundToPx()
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        assertTrue("Any Wi-Fi width $measuredWidth must exceed 64dp ($shortThresholdPx px)",
            measuredWidth > shortThresholdPx)
        val roles = effectiveSublineRoles(
            roles = listOf(SublineRole.SHORT, SublineRole.PRIMARY, SublineRole.TARGET),
            promoteWide = listOf(false, false, false),
            intrinsicPx = listOf(measuredWidth, shortThresholdPx * 2, shortThresholdPx * 4),
            shortMaxPx = shortThresholdPx,
        )
        assertEquals(SublineRole.SHORT, roles[0])
        val widths = allocateSublineWidths(
            availablePx = shortThresholdPx * 3,
            intrinsicPx = listOf(measuredWidth, shortThresholdPx * 2, shortThresholdPx * 4),
            roles = roles,
            separatorPx = 10,
            shortMaxPx = shortThresholdPx,
        )
        // Trigger is wider than 64dp so it is a long secondary: it shrinks
        // instead of yielding, while the primary stays whole and target drops.
        assertTrue(widths[0] in 1 until measuredWidth)
        assertEquals(shortThresholdPx * 2, widths[1])
        assertEquals(0, widths[2])
    }
}
