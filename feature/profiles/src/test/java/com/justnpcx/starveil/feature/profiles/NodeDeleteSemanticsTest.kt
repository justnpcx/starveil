package com.justnpcx.starveil.feature.profiles

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.GroupMode
import com.justnpcx.starveil.core.model.NodeRegion
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.ProxyGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** E-G1: subscription nodes lose swipe/TalkBack delete; manual nodes keep it. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class NodeDeleteSemanticsTest {

    @get:Rule
    val rule = createComposeRule()

    private fun profile(groupId: Long) = Profile(
        id = 1L,
        name = "Tokyo-01",
        type = ProfileType.VLESS,
        server = "node.example",
        port = 443,
        groupId = groupId,
    )

    @Test
    fun `subscription and region nodes are not deletable by swipe`() {
        val subscription = ProxyGroup(
            id = 10L,
            name = "sub",
            mode = GroupMode.MANUAL,
            subscriptionUrl = "https://example.com/sub",
        )
        val region = ProxyGroup(
            id = 11L,
            name = "HK",
            mode = GroupMode.MANUAL,
            region = NodeRegion.HONG_KONG,
        )
        val manual = ProxyGroup(id = 12L, name = "manual", mode = GroupMode.MANUAL)

        assertTrue(isSubscriptionNode(profile(10L), listOf(subscription, region, manual)))
        assertTrue(isSubscriptionNode(profile(11L), listOf(subscription, region, manual)))
        assertFalse(isSubscriptionNode(profile(12L), listOf(subscription, region, manual)))
        assertFalse(isSubscriptionNode(profile(13L), listOf(subscription, region, manual)))
    }

    @Test
    fun `only manual nodes expose the TalkBack custom delete action`() {
        var deleted = 0
        rule.setContent {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .testTag("manual")
                        .nodeDeleteAction(true, "Delete Tokyo-01") { deleted++ },
                )
                Box(
                    modifier = Modifier
                        .testTag("subscription")
                        .nodeDeleteAction(false, "Delete Tokyo-01") { deleted++ },
                )
            }
        }

        val manualActions = rule.onNodeWithTag("manual").fetchSemanticsNode()
            .config[SemanticsActions.CustomActions]
        assertEquals(1, manualActions.size)
        assertEquals("Delete Tokyo-01", manualActions[0].label)
        assertTrue(manualActions[0].action())
        assertEquals(1, deleted)

        val subscriptionNode = rule.onNodeWithTag("subscription").fetchSemanticsNode()
        assertFalse(subscriptionNode.config.contains(SemanticsActions.CustomActions))
    }
}
