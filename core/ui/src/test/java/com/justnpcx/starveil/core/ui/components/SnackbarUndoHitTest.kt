package com.justnpcx.starveil.core.ui.components

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** E-A5: the Snackbar undo action owns at least a 48dp touch target. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SnackbarUndoHitTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `undo action is at least 48dp and still performs the action`() {
        val hostState = SnackbarHostState()
        var result by mutableStateOf<SnackbarResult?>(null)
        rule.setContent {
            CompositionLocalProvider(LocalAnimationsEnabled provides false) {
                StarveilSnackbarHost(hostState = hostState)
                LaunchedEffect(Unit) {
                    result = hostState.showSnackbar(
                        message = "已删除",
                        actionLabel = "撤销",
                        duration = SnackbarDuration.Indefinite,
                    )
                }
            }
        }
        rule.waitForIdle()
        val undo = rule.onNodeWithText("撤销").getUnclippedBoundsInRoot()
        assertTrue("undo width ${(undo.right - undo.left).value}", (undo.right - undo.left).value >= 48f)
        assertTrue("undo height ${(undo.bottom - undo.top).value}", (undo.bottom - undo.top).value >= 48f)
        rule.onNodeWithText("撤销").performClick()
        rule.waitForIdle()
        assertEquals(SnackbarResult.ActionPerformed, result)
    }
}
