package com.justnpcx.starveil.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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

/** E-A3: the star/overflow 48dp hit zones mirror their inward direction in RTL. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NodeRowRtlTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `star and overflow targets extend inward in RTL`() {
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
                            onMenu = {},
                            trailing = { Text("185 ms") },
                        )
                    }
                }
            }
        }
        rule.waitForIdle()

        val starDesc = rule.activity.getString(R.string.core_node_favorite_remove)
        val menuDesc = rule.activity.getString(R.string.core_node_actions)
        val star = rule.onNodeWithContentDescription(starDesc, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val menu = rule.onNodeWithContentDescription(menuDesc, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val row = rule.onNodeWithTag("node-row").getUnclippedBoundsInRoot()

        assertEquals(48f, (star.right - star.left).value, 0.5f)
        assertEquals(48f, (star.bottom - star.top).value, 0.5f)
        assertEquals(48f, (menu.right - menu.left).value, 0.5f)
        assertEquals(48f, (menu.bottom - menu.top).value, 0.5f)

        // Mirrored order: star sits right of the overflow inside the cluster.
        // Inward means star extends left from its outer edge and the overflow
        // extends right from its outer edge, so the pair still spans 124dp
        // (0..48 and 76..124 of the cluster) without overlapping.
        assertEquals(76f, (star.left - menu.left).value, 0.5f)
        assertEquals(124f, (star.right - menu.left).value, 0.5f)
        assertTrue(star.right.value <= row.right.value + 0.5f)
        assertTrue(menu.left.value >= row.left.value - 0.5f)
    }
}
