package com.justnpcx.starveil.feature.settings

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * P2-3: the standard and pure-black previews are two independent radio
 * choices. Tapping a preview selects that choice; tapping the already selected
 * preview does nothing (it never toggles the setting off).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
class PureBlackRowTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun standardLabel() = rule.activity.getString(R.string.appearance_mode_standard_dark)
    private fun blackLabel() = rule.activity.getString(R.string.appearance_mode_pure_black)

    @Test
    fun `each preview selects its own mode and repeating a selected box does not toggle`() {
        var checked by mutableStateOf(false)
        rule.setContent {
            StarveilTheme(darkTheme = true) {
                PureBlackRow(
                    title = blackLabel(),
                    checked = checked,
                    enabled = true,
                    selection = "MIST_PURPLE",
                    customHex = null,
                    onCheckedChange = { checked = it },
                )
            }
        }
        rule.waitForIdle()

        val standard = rule.onNodeWithContentDescription(standardLabel())
        val black = rule.onNodeWithContentDescription(blackLabel())
        standard.assertIsSelected()
        black.assertIsNotSelected()

        black.performClick()
        rule.waitForIdle()
        assertTrue(checked)
        standard.assertIsNotSelected()
        black.assertIsSelected()

        black.performClick()
        rule.waitForIdle()
        assertTrue("repeating the selected box must not toggle it off", checked)
        black.assertIsSelected()

        standard.performClick()
        rule.waitForIdle()
        assertFalse(checked)
        standard.assertIsSelected()
        black.assertIsNotSelected()

        standard.performClick()
        rule.waitForIdle()
        assertFalse("repeating the selected box must not toggle it off", checked)
        standard.assertIsSelected()
    }

    @Test
    fun `the previews are disabled in the light theme`() {
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                PureBlackRow(
                    title = blackLabel(),
                    checked = false,
                    enabled = false,
                    selection = "MIST_PURPLE",
                    customHex = null,
                    onCheckedChange = {},
                )
            }
        }
        rule.waitForIdle()
        rule.onNodeWithContentDescription(standardLabel()).assertIsNotEnabled()
        rule.onNodeWithContentDescription(blackLabel()).assertIsNotEnabled()
    }

    @Test
    fun `each option column is at least a 48dp touch target`() {
        rule.setContent {
            StarveilTheme(darkTheme = true) {
                PureBlackRow(
                    title = blackLabel(),
                    checked = false,
                    enabled = true,
                    selection = "MIST_PURPLE",
                    customHex = null,
                    onCheckedChange = {},
                )
            }
        }
        rule.waitForIdle()
        val density = rule.activity.resources.displayMetrics.density
        listOf(standardLabel(), blackLabel()).forEach { label ->
            val bounds = rule.onNodeWithContentDescription(label).getUnclippedBoundsInRoot()
            val widthDp = (bounds.right - bounds.left).value
            val heightDp = (bounds.bottom - bounds.top).value
            assertTrue("$label width $widthDp must be >= 48", widthDp >= 48f)
            assertTrue("$label height $heightDp must be >= 48", heightDp >= 48f)
        }
        assertTrue(density > 0f)
    }
}
