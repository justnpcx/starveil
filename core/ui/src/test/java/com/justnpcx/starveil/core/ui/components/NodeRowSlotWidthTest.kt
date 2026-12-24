package com.justnpcx.starveil.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * B2 slot table: the name column is whatever the card leaves after the slots
 * that actually exist.
 *
 * 360dp page (328dp card, 16dp card inset → 296dp inner):
 * - Nodes page / picker: badge 32 + 12 + name 150 + 12 + cluster 90 (star 34 + pill 56)
 * - Scene editor: radio 36 + 12 + name 248 (no right cluster, no trailing gap)
 * - Per-app: badge 32 + 12 + name 252 (no right cluster, no trailing gap)
 * - Site lock: badge 32 + 12 + name 220 + 12 + check slot 20
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NodeRowSlotWidthTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val longName =
        "HK-HKT-IPv6-Long-Middle-Tail-Vision-443-Very-Long-Subscription-Node-Name"

    private val profile = Profile(
        id = 1L,
        name = longName,
        type = ProfileType.VLESS,
        server = "node.example",
        port = 443,
        country = "JP",
    )

    private fun assertNameWidth(
        expected: Float,
        leading: (@Composable () -> Unit)? = null,
        favorite: Boolean = false,
        trailing: (@Composable () -> Unit)? = null,
        trailingWidth: androidx.compose.ui.unit.Dp = 56.dp,
    ) {
        rule.setContent {
            StarveilTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                ) {
                    StarveilNodeRow(
                        profile = profile,
                        selected = false,
                        onClick = {},
                        modifier = Modifier.testTag("row"),
                        leading = leading,
                        leadingSize = if (leading != null) 36.dp else 24.dp,
                        favorite = favorite,
                        onFavorite = if (favorite) ({}) else null,
                        trailing = trailing,
                        trailingWidth = trailingWidth,
                    )
                }
            }
        }
        rule.waitForIdle()
        val row = rule.onNodeWithTag("row").getUnclippedBoundsInRoot()
        assertEquals("card width", 328f, (row.right - row.left).value, 1f)
        val name = rule.onNodeWithTag("node-row-name", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val width = (name.right - name.left).value
        assertTrue("name column ~${expected}dp, was $width", width <= expected + 0.5f)
        assertTrue("name column fills ~${expected}dp, was $width", width >= expected - 5f)
    }

    @Test
    fun `nodes page and picker leave 150dp for the name`() {
        assertNameWidth(
            expected = 150f,
            favorite = true,
            trailing = { Text("185 ms") },
        )
    }

    @Test
    fun `scene editor leading radio leaves 248dp`() {
        assertNameWidth(
            expected = 248f,
            leading = { Box(Modifier.size(36.dp)) },
        )
    }

    @Test
    fun `per-app list leaves 252dp with no right cluster`() {
        assertNameWidth(expected = 252f)
    }

    @Test
    fun `site lock check slot is 20dp`() {
        assertNameWidth(
            expected = 220f,
            trailing = { Box(Modifier.size(20.dp)) },
            trailingWidth = 20.dp,
        )
    }
}
