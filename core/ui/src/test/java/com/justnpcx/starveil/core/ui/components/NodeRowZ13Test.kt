package com.justnpcx.starveil.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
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

/** Z13 §7 + B2: 72dp card, 90dp cluster (star 34 + pill 56), 150dp name, 48dp star target. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NodeRowZ13Test {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val longName =
        "HK-HKT-IPv6-Long-Middle-Tail-Vision-443-Very-Long-Subscription-Node-Name"

    @Test
    fun `the 360dp card leaves a 150dp name column between badge and cluster`() {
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
        assertTrue("name column stays within 150dp, was $nameWidth", nameWidth <= 150.5f)
        assertTrue("ellipsis text fills the 150dp column, was $nameWidth", nameWidth >= 135f)
    }

    @Test
    fun `star exposes a 48dp target in the 90dp cluster`() {
        var starClicks = 0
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
                        trailing = { Text("185 ms") },
                    )
                }
            }
        }
        rule.waitForIdle()

        val row = rule.onNodeWithTag("node-row").getUnclippedBoundsInRoot()
        assertEquals(72f, (row.bottom - row.top).value, 1f)

        val starDesc = rule.activity.getString(R.string.core_node_favorite_remove)
        val star = rule.onNodeWithContentDescription(starDesc, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val menuDesc = rule.activity.getString(R.string.core_node_actions)
        rule.onAllNodesWithContentDescription(menuDesc, useUnmergedTree = true).assertCountEquals(0)

        // Star target is 48×48dp and owns 0..48 of the 90dp cluster.
        assertEquals(48f, (star.right - star.left).value, 0.5f)
        assertEquals(48f, (star.bottom - star.top).value, 0.5f)
        assertTrue("star target inside the card", (row.left - star.left).value <= 0.5f)
        // Cluster is flush right inside the 16dp card inset: 90dp wide, so its
        // left edge is row.right - 16 - 90; the star target ends 48dp later.
        val expectedStarRight = row.right.value - 16f - 90f + 48f
        assertEquals(expectedStarRight, star.right.value, 1f)

        // The long name stays one line and does not wrap into a second row.
        val name = rule.onNodeWithText("HK-HKT", substring = true, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertTrue("name stays single line", (name.bottom - name.top).value <= 26f)

        rule.onNodeWithContentDescription(starDesc, useUnmergedTree = true).performClick()
        assertEquals(1, starClicks)
    }
}
