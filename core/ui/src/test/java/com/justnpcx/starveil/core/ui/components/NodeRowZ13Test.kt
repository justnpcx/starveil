package com.justnpcx.starveil.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.ui.R
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Z13 §7 + amendment 5: 72dp card, 124dp cluster, 48dp star/menu targets. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NodeRowZ13Test {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val longName =
        "HK-HKT-IPv6-Long-Middle-Tail-Vision-443-Very-Long-Subscription-Node-Name"

    @Test
    fun `the 360dp card leaves a 116dp name column between badge and cluster`() {
        rule.setContent {
            StarveilTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                ) {
                    StarveilNodeRow(
                        profile = Profile(
                            id = 2L,
                            name = "HY2+Reality-hy2-443",
                            type = ProfileType.HYSTERIA2,
                            server = "node.example",
                            port = 443,
                            country = "JP",
                        ),
                        selected = false,
                        onClick = {},
                        modifier = Modifier.testTag("node-row"),
                        favorite = false,
                        onFavorite = {},
                        onMenu = {},
                        trailing = { Text("185 ms") },
                    )
                }
            }
        }
        rule.waitForIdle()
        val row = rule.onNodeWithTag("node-row").getUnclippedBoundsInRoot()
        assertEquals("card width", 328f, (row.right - row.left).value, 1f)
        val name = rule.onNodeWithText("…", substring = true, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals("name starts after 16dp inset + 32dp badge + 12dp gap", 60f, name.left.value - row.left.value, 1f)
        val nameWidth = (name.right - name.left).value
        assertTrue("name column stays within 116dp, was $nameWidth", nameWidth <= 116.5f)
        assertTrue("ellipsis text fills the 116dp column, was $nameWidth", nameWidth >= 100f)
    }

    @Test
    fun `star and overflow expose 48dp targets without moving the 124dp cluster`() {
        var starClicks = 0
        var menuClicks = 0
        rule.setContent {
            StarveilTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    StarveilNodeRow(
                        profile = Profile(
                            id = 1L,
                            name = longName,
                            type = ProfileType.VLESS,
                            server = "node.example",
                            port = 443,
                            country = "JP",
                        ),
                        selected = false,
                        onClick = {},
                        modifier = Modifier.testTag("node-row"),
                        favorite = true,
                        onFavorite = { starClicks++ },
                        onMenu = { menuClicks++ },
                        trailing = { Text("185 ms") },
                    )
                }
            }
        }
        rule.waitForIdle()

        val row = rule.onNodeWithTag("node-row").getUnclippedBoundsInRoot()
        assertEquals(72f, (row.bottom - row.top).value, 1f)

        val starDesc = rule.activity.getString(R.string.core_node_favorite_remove)
        val menuDesc = rule.activity.getString(R.string.core_node_actions)
        val star = rule.onNodeWithContentDescription(starDesc, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val menu = rule.onNodeWithContentDescription(menuDesc, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()

        // Both targets are at least 48×48dp.
        assertTrue("star width", (star.right - star.left).value >= 47.5f)
        assertTrue("star height", (star.bottom - star.top).value >= 47.5f)
        assertTrue("menu width", (menu.right - menu.left).value >= 47.5f)
        assertTrue("menu height", (menu.bottom - menu.top).value >= 47.5f)

        // The two hit boxes never overlap, and the menu ends at the card's
        // right edge (the cluster is flush right).
        assertTrue(
            "star and menu targets must not overlap",
            star.right <= menu.left,
        )
        assertTrue("menu target inside the card", (menu.right - row.right).value <= 0.5f)
        assertTrue("star target inside the card", (row.left - star.left).value <= 0.5f)

        // The long name stays one line and does not wrap into a second row.
        val name = rule.onNodeWithText("HK-HKT", substring = true, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertTrue("name stays single line", (name.bottom - name.top).value <= 26f)

        rule.onNodeWithContentDescription(starDesc, useUnmergedTree = true).performClick()
        rule.onNodeWithContentDescription(menuDesc, useUnmergedTree = true).performClick()
        assertEquals(1, starClicks)
        assertEquals(1, menuClicks)
    }
}
