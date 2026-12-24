package com.justnpcx.starveil.feature.profiles

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.ui.R
import com.justnpcx.starveil.core.ui.components.StarveilNodeRow
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled
import androidx.compose.runtime.CompositionLocalProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** E-A5/B2: the latency pill's 42×48dp effective hit zone beside the star (90dp cluster). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PillHitZoneTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `pill keeps retest click with a 48dp tall hit box`() {
        var clicks = 0
        rule.setContent {
            StarveilTheme {
                CompositionLocalProvider(LocalAnimationsEnabled provides false) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        LatencyPill(
                            reading = LatencyReading.Value(185L),
                            selected = false,
                            testing = false,
                            onRetest = { clicks++ },
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val pill = rule.onNode(hasText("185 ms") and hasClickAction())
            .getUnclippedBoundsInRoot()
        assertEquals(56f, (pill.right - pill.left).value, 0.5f)
        assertEquals(48f, (pill.bottom - pill.top).value, 0.5f)
        rule.onNode(hasText("185 ms") and hasClickAction()).performClick()
        rule.waitForIdle()
        assertEquals(1, clicks)
    }

    @Test
    fun `the effective pill hit zone is the 42dp left of the star target`() {
        rule.setContent {
            StarveilTheme {
                CompositionLocalProvider(LocalAnimationsEnabled provides false) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        StarveilNodeRow(
                            profile = Profile(
                                id = 1L,
                                name = "HK-HKT-IPv6-Vision-443",
                                type = ProfileType.VLESS,
                                server = "node.example",
                                port = 443,
                                country = "JP",
                            ),
                            selected = false,
                            onClick = {},
                            favorite = true,
                            onFavorite = {},
                            trailing = {
                                LatencyPill(
                                    reading = LatencyReading.Value(185L),
                                    selected = false,
                                    testing = false,
                                    onRetest = {},
                                )
                            },
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val starDesc = rule.activity.getString(R.string.core_node_favorite_remove)
        val star = rule.onNodeWithContentDescription(starDesc, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val menuDesc = rule.activity.getString(R.string.core_node_actions)
        rule.onAllNodesWithContentDescription(menuDesc, useUnmergedTree = true).assertCountEquals(0)
        val pill = rule.onNode(hasText("185 ms") and hasClickAction())
            .getUnclippedBoundsInRoot()

        assertEquals(48f, (star.right - star.left).value, 0.5f)
        assertEquals(56f, (pill.right - pill.left).value, 0.5f)
        assertEquals(48f, (pill.bottom - pill.top).value, 0.5f)
        // The star target owns 0..48 of the 90dp cluster and wins the 14dp
        // overlap (34..48); the pill's effective hit zone is 48..90 = 42×48dp.
        assertEquals(14f, (star.right - pill.left).value, 0.5f)
        assertEquals(42f, (pill.right - star.right).value, 0.5f)
        assertEquals(90f, (pill.right - star.left).value, 0.5f)
        assertTrue(star.right > pill.left)
        assertTrue(pill.right > star.right)
    }
}
