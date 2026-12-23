package com.justnpcx.starveil.core.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * §5.2's entrance animation.
 *
 * The fade itself is not worth asserting — what breaks is the timing around it,
 * so the clock is driven by hand and the assertions are about *when* a row
 * becomes visible.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppearOnFirstShowTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `a new row appears once its stagger and entrance have run`() {
        val seen = mutableSetOf<Any>()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            AppearOnFirstShow(key = "row", index = 0, seen = seen) { Text("row") }
        }

        rule.mainClock.advanceTimeBy(400)

        rule.onNodeWithText("row").assertIsDisplayed()
    }

    @Test
    fun `a row deep in the list does not wait for its raw index`() {
        // Uncapped, index 50 would leave the row blank for 1500ms of stagger
        // before the 220ms entrance had even started — which is what scrolling
        // to node 50 would feel like.
        val seen = mutableSetOf<Any>()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            AppearOnFirstShow(key = "deep", index = 50, seen = seen) { Text("deep") }
        }

        rule.mainClock.advanceTimeBy(500)

        rule.onNodeWithText("deep").assertIsDisplayed()
    }

    @Test
    fun `a row that has already appeared is shown immediately`() {
        // Scrolling away and back must not replay the entrance. One frame is
        // all a row gets here, so any stagger at all would leave it invisible.
        val seen = mutableSetOf<Any>("row")
        rule.mainClock.autoAdvance = false
        rule.setContent {
            AppearOnFirstShow(key = "row", index = 3, seen = seen) { Text("again") }
        }

        rule.mainClock.advanceTimeByFrame()

        rule.onNodeWithText("again").assertIsDisplayed()
    }

    @Test
    fun `the gate closes after the first frame and later rows never play`() {
        // E-G2: only rows composed on the list's first frame stagger. A row
        // added after the gate closed is stamped in the seen set and shown
        // immediately (no fade, no translate).
        val seenHolder = arrayOfNulls<MutableSet<Any>>(1)
        var showSecond by mutableStateOf(false)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            val seen = rememberAppearance()
            seenHolder[0] = seen
            AppearOnFirstShow("first", 0, seen, Modifier.testTag("first")) { Text("first") }
            if (showSecond) {
                AppearOnFirstShow("second", 1, seen, Modifier.testTag("second")) { Text("second") }
            }
        }

        rule.onNodeWithTag("first")
            .assert(SemanticsMatcher.expectValue(AppearVisibleKey, false))
        val seen = seenHolder[0]!!
        assertTrue((seen as AppearanceSet).gateOpen)
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
        assertFalse(seen.gateOpen)

        rule.mainClock.advanceTimeBy(400)
        rule.onNodeWithTag("first")
            .assert(SemanticsMatcher.expectValue(AppearVisibleKey, true))

        rule.mainClock.autoAdvance = true
        rule.runOnIdle { showSecond = true }
        rule.waitForIdle()
        rule.onNodeWithTag("second")
            .assert(SemanticsMatcher.expectValue(AppearVisibleKey, true))
        assertTrue(seen.contains("second"))
    }

    @Test
    fun `skeleton first frame closes the gate so content does not replay`() {
        // E-G2: the skeleton is composed before the gate check, so its first
        // frame closes the gate. When content replaces the skeleton, those
        // rows are stamped but do not play the first-show stagger.
        var skeleton by mutableStateOf(true)
        val seenHolder = arrayOfNulls<MutableSet<Any>>(1)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            val seen = rememberAppearance()
            seenHolder[0] = seen
            if (skeleton) {
                Text("skeleton")
            } else {
                AppearOnFirstShow("row", 0, seen, Modifier.testTag("row")) { Text("row") }
            }
        }

        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
        val seen = seenHolder[0]!!
        assertFalse((seen as AppearanceSet).gateOpen)

        rule.mainClock.autoAdvance = true
        rule.runOnIdle { skeleton = false }
        rule.waitForIdle()
        rule.onNodeWithTag("row")
            .assert(SemanticsMatcher.expectValue(AppearVisibleKey, true))
        assertTrue(seen.contains("row"))
    }

    @Test
    fun `play false never plays even on the first frame`() {
        // E-G2: skeleton → content callers pass play=false explicitly.
        val seen = AppearanceSet()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            AppearOnFirstShow("row", 0, seen, Modifier.testTag("row"), play = false) {
                Text("row")
            }
        }

        rule.onNodeWithTag("row")
            .assert(SemanticsMatcher.expectValue(AppearVisibleKey, true))
        assertTrue(seen.contains("row"))
    }

    @Test
    fun `an appearance set claim stamps keys once and respects the gate`() {
        val set = AppearanceSet()
        assertTrue(set.claim("a", play = true))
        assertFalse(set.claim("a", play = true))
        assertTrue(set.contains("a"))
        set.closeGate()
        assertFalse(set.claim("b", play = true))
        assertTrue(set.contains("b"))
    }
}
