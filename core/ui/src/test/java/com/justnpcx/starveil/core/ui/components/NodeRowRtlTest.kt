package com.justnpcx.starveil.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.ui.R
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** E-A3/B2: the star 48dp hit zone mirrors its inward direction in RTL (90dp cluster). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NodeRowRtlTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `star target extends inward in RTL and leaves the pill 42dp`() {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                StarveilTheme {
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
                            modifier = Modifier.testTag("node-row"),
                            favorite = true,
                            onFavorite = {},
                            trailing = {
                                StarveilLatencyPill(
                                    label = "185 ms",
                                    tone = com.justnpcx.starveil.core.ui.theme.StarveilColors.ok,
                                    selected = false,
                                    width = com.justnpcx.starveil.core.ui.theme.StarveilSpacing.nodePillWidth,
                                    onClick = {},
                                    hitHeight = com.justnpcx.starveil.core.ui.theme.StarveilSpacing.touchTarget,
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
        val pill = rule.onNode(hasText("185 ms") and hasClickAction()).getUnclippedBoundsInRoot()
        val row = rule.onNodeWithTag("node-row").getUnclippedBoundsInRoot()

        assertEquals(48f, (star.right - star.left).value, 0.5f)
        assertEquals(48f, (star.bottom - star.top).value, 0.5f)
        assertEquals(56f, (pill.right - pill.left).value, 0.5f)
        assertEquals(48f, (pill.bottom - pill.top).value, 0.5f)

        // Mirrored order: star sits right of the pill inside the 90dp cluster.
        // Its target extends left 14dp over the pill (42..90 of the cluster),
        // leaving the pill 0..42 = 42×48dp effective.
        assertEquals(42f, (star.left - pill.left).value, 0.5f)
        assertEquals(90f, (star.right - pill.left).value, 0.5f)
        assertEquals(14f, (pill.right - star.left).value, 0.5f)
        assertTrue(star.right.value <= row.right.value + 0.5f)
        assertTrue(pill.left.value >= row.left.value - 0.5f)
    }
}
