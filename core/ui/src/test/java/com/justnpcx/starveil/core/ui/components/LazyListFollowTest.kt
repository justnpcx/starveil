package com.justnpcx.starveil.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * P2-2: the shared follow helper waits for placement to settle, scrolls the
 * least amount needed to make the target fully visible, and leaves the list
 * alone when the target is already fully visible.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LazyListFollowTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val rowHeight = 72.dp

    @Test
    fun `follow keeps a visible row still and aligns offscreen rows to the nearest edge`() {
        var request by mutableStateOf<Pair<Int, Int>?>(null)
        rule.setContent {
            StarveilTheme {
                val listState = rememberLazyListState()
                val itemHeightPx = with(LocalDensity.current) { rowHeight.roundToPx() }
                LaunchedEffect(request) {
                    val target = request ?: return@LaunchedEffect
                    listState.animateToNearestFullyVisible(target.first, itemHeightPx)
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .width(320.dp)
                        .height(400.dp)
                        .testTag("list"),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items((0 until 40).toList(), key = { it }) { index ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(rowHeight)
                                .testTag("item$index"),
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val listBounds = rule.onNodeWithTag("list").getUnclippedBoundsInRoot()

        // Row 2 is already fully visible: following it must not scroll.
        val before = rule.onNodeWithTag("item2").getUnclippedBoundsInRoot()
        request = 2 to 1
        rule.waitForIdle()
        val afterVisible = rule.onNodeWithTag("item2").getUnclippedBoundsInRoot()
        assertEquals(before.top.value, afterVisible.top.value, 0.5f)

        // Row 35 is below the viewport: the nearest fully visible place is the
        // bottom edge, not the top of the list.
        request = 35 to 2
        rule.waitForIdle()
        val below = rule.onNodeWithTag("item35").getUnclippedBoundsInRoot()
        assertTrue("target should be fully visible", below.top.value >= listBounds.top.value - 0.5f)
        assertTrue("target bottom inside list", below.bottom.value <= listBounds.bottom.value + 0.5f)
        assertTrue(
            "row below should align to the bottom edge, not the top (top=${below.top.value}, listTop=${listBounds.top.value})",
            abs(below.bottom.value - listBounds.bottom.value) <= 1.5f,
        )
        assertTrue(
            "a row below must not scroll the list all the way to the top",
            below.top.value > listBounds.top.value + 20f,
        )

        // Re-following the now visible row does not move it.
        val settled = rule.onNodeWithTag("item35").getUnclippedBoundsInRoot()
        request = 35 to 3
        rule.waitForIdle()
        assertEquals(
            settled.top.value,
            rule.onNodeWithTag("item35").getUnclippedBoundsInRoot().top.value,
            0.5f,
        )

        // Row 2 is now above the viewport: align to the top edge.
        request = 2 to 4
        rule.waitForIdle()
        val above = rule.onNodeWithTag("item2").getUnclippedBoundsInRoot()
        assertTrue(
            "row above should align to the top edge (top=${above.top.value}, listTop=${listBounds.top.value})",
            abs(above.top.value - listBounds.top.value) <= 1.5f,
        )
    }
}
