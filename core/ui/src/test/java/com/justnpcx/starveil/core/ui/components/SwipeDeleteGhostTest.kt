package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** E-G3: the ghost row state model and the screen-owned collapse host. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SwipeDeleteGhostTest {

    @get:Rule
    val rule = createComposeRule()

    private fun entry(label: String) = GhostEntry(
        token = 0L,
        topPx = 0,
        heightPx = 60,
        content = { Text(label) },
    )

    @Test
    fun `showing a ghost assigns a fresh token and replaces any previous ghost`() {
        val state = SwipeDeleteGhostState()
        assertNull(state.ghost)
        state.show(entry("first"))
        val first = state.ghost
        assertNotNull(first)
        state.show(entry("second"))
        val second = state.ghost
        assertNotNull(second)
        assertTrue(second!!.token > first!!.token)
    }

    @Test
    fun `page switch clears the ghost immediately`() {
        val state = SwipeDeleteGhostState()
        state.show(entry("ghost"))
        state.clear()
        assertNull(state.ghost)
    }

    @Test
    fun `host removes the ghost when it is disposed by a page switch`() {
        val state = SwipeDeleteGhostState()
        state.show(entry("ghost"))
        var mounted by mutableStateOf(true)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            if (mounted) SwipeDeleteGhostHost(state)
        }
        rule.mainClock.advanceTimeByFrame()
        assertNotNull(state.ghost)
        rule.runOnIdle { mounted = false }
        rule.mainClock.advanceTimeByFrame()
        assertNull(state.ghost)
    }

    @Test
    fun `host plays the 300ms collapse and then clears the ghost`() {
        val state = SwipeDeleteGhostState()
        state.show(entry("ghost"))
        rule.mainClock.autoAdvance = false
        rule.setContent { SwipeDeleteGhostHost(state) }
        rule.mainClock.advanceTimeByFrame()
        assertNotNull(state.ghost)
        rule.mainClock.advanceTimeBy(120)
        assertNotNull(state.ghost)
        rule.mainClock.advanceTimeBy(400)
        assertNull(state.ghost)
    }

    @Test
    fun `a second delete replaces the first ghost at once`() {
        val state = SwipeDeleteGhostState()
        state.show(entry("first"))
        rule.mainClock.autoAdvance = false
        rule.setContent { SwipeDeleteGhostHost(state) }
        rule.mainClock.advanceTimeByFrame()
        rule.onNodeWithText("first").assertExists()

        rule.runOnIdle { state.show(entry("second")) }
        rule.mainClock.advanceTimeByFrame()
        assertEquals(0, rule.onAllNodesWithText("first").fetchSemanticsNodes().size)
        rule.onNodeWithText("second").assertExists()
    }

    @Test
    fun `a drag below the threshold cancels without deleting or creating a ghost`() {
        var deleted = 0
        val ghost = SwipeDeleteGhostState()
        rule.setContent {
            Box(Modifier.width(300.dp)) {
                SwipeDeleteRow(
                    onDelete = { deleted++ },
                    modifier = Modifier.testTag("swipe-row"),
                    ghost = ghost,
                ) {
                    Box(Modifier.fillMaxWidth().height(60.dp).testTag("row-content"))
                }
            }
        }
        rule.waitForIdle()
        val short = with(rule.density) { 20.dp.toPx() }
        rule.onNodeWithTag("row-content").performTouchInput {
            down(center)
            moveBy(Offset(-short, 0f))
            up()
        }
        rule.waitForIdle()
        assertEquals(0, deleted)
        assertNull(ghost.ghost)
        assertEquals(
            60f,
            rule.onNodeWithTag("swipe-row").getUnclippedBoundsInRoot().let { it.bottom - it.top }.value,
            1f,
        )
    }

    @Test
    fun `a drag past the threshold deletes immediately and leaves the row collapsed`() {
        var deleted = 0
        val ghost = SwipeDeleteGhostState()
        rule.setContent {
            Box(Modifier.width(300.dp)) {
                SwipeDeleteRow(
                    onDelete = { deleted++ },
                    modifier = Modifier.testTag("swipe-row"),
                    ghost = ghost,
                ) {
                    Box(Modifier.fillMaxWidth().height(60.dp).testTag("row-content"))
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("row-content").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        assertEquals(1, deleted)
        val ghostEntry = ghost.ghost
        assertNotNull(ghostEntry)
        assertEquals(60, ghostEntry!!.heightPx)
        assertEquals(
            0f,
            rule.onNodeWithTag("swipe-row").getUnclippedBoundsInRoot().let { it.bottom - it.top }.value,
            0.5f,
        )
    }

    @Test
    fun `reduced motion clears the ghost without an animation frame`() {
        val state = SwipeDeleteGhostState()
        state.show(entry("ghost"))
        rule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalAnimationsEnabled provides false) {
                SwipeDeleteGhostHost(state)
            }
        }
        rule.waitForIdle()
        assertNull(state.ghost)
    }
}
