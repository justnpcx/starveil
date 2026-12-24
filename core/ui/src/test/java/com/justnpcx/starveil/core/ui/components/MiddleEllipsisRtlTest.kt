package com.justnpcx.starveil.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.notationEllipsis
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.theme.StarveilType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * R-05: MiddleEllipsisText measures/truncates the logical string first and
 * only then wraps it in LRI…PDI; TalkBack keeps the clean full logical text.
 * Default callers (node names) are unchanged.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MiddleEllipsisRtlTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val longNotation = "*.very-long-subdomain-name-for-truncation-test.example.com"

    @Test
    fun `isolated notation truncates on the logical string and keeps star and tail`() {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                StarveilTheme {
                    Box(modifier = Modifier.fillMaxSize()) {
                        MiddleEllipsisText(
                            text = longNotation,
                            style = StarveilType.rowTitle,
                            color = StarveilColors.ink,
                            modifier = Modifier.fillMaxWidth(),
                            ellipsis = { value, keep -> notationEllipsis(value, keep) },
                            isolate = true,
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val node = rule.onNodeWithContentDescription(longNotation, useUnmergedTree = true)
            .fetchSemanticsNode()
        val displayed = node.config[SemanticsProperties.Text].joinToString("") { it.text }
        val description = node.config[SemanticsProperties.ContentDescription].single()

        assertTrue(displayed.startsWith("\u2066"))
        assertTrue(displayed.endsWith("\u2069"))
        val inner = displayed.removePrefix("\u2066").removeSuffix("\u2069")
        assertTrue(inner.startsWith("*."))
        assertTrue(inner.endsWith("com"))
        assertTrue(inner.contains("…"))
        assertEquals(longNotation, description)
        assertFalse(description.contains("\u2066"))
        assertFalse(description.contains("\u2069"))
    }

    @Test
    fun `default node-name path is unchanged and never adds isolates`() {
        val name = "US Tokyo-Reality-01:443"
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                StarveilTheme {
                    Box(modifier = Modifier.fillMaxSize()) {
                        MiddleEllipsisText(
                            text = name,
                            style = StarveilType.rowTitle,
                            color = StarveilColors.ink,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val node = rule.onNodeWithContentDescription(name, useUnmergedTree = true).fetchSemanticsNode()
        val displayed = node.config[SemanticsProperties.Text].joinToString("") { it.text }
        assertFalse(displayed.contains("\u2066"))
        assertEquals(name, displayed)
        assertEquals(name, node.config[SemanticsProperties.ContentDescription].single())
    }
}
