package com.justnpcx.starveil.core.ui.components

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.util.LocalMotionScale
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** E-A8: the static-arc spinner at reduced motion keeps its loading semantics. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StarveilSpinnerTest {

    @get:Rule
    val rule = createComposeRule()

    private val indeterminate =
        SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate)

    @Test
    fun `reduced motion draws the static arc with loading semantics`() {
        rule.setContent {
            CompositionLocalProvider(LocalMotionScale provides 0f) {
                StarveilSpinner(modifier = Modifier.testTag("spinner"))
            }
        }
        rule.onNodeWithTag("spinner").assert(indeterminate)
    }

    @Test
    fun `normal motion keeps the indeterminate progress semantics`() {
        rule.setContent {
            CompositionLocalProvider(LocalMotionScale provides 1f) {
                StarveilSpinner(modifier = Modifier.testTag("spinner"))
            }
        }
        rule.onNodeWithTag("spinner").assert(indeterminate)
    }
}
