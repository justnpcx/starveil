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

    private fun Modifier.actions(deletable: Boolean, onDelete: () -> Unit): Modifier =
        nodeRowActions(
            a11yDeletable = deletable,
            editLabel = "Edit",
            onEdit = {},
            shareLabel = "Share",
            onShare = {},
            chainLabel = "Chain proxy",
            onChain = {},
            moveLabel = "Move to group",
            onMove = {},
            deleteLabel = "Delete Tokyo-01",
            onDelete = onDelete,
        )

    @Test
    fun `manual nodes expose five TalkBack actions and subscription nodes four`() {
        var deleted = 0
        rule.setContent {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .testTag("manual")
                        .actions(true) { deleted++ },
                )
                Box(
                    modifier = Modifier
                        .testTag("subscription")
                        .actions(false) { deleted++ },
                )
            }
        }

        val manualActions = rule.onNodeWithTag("manual").fetchSemanticsNode()
            .config[SemanticsActions.CustomActions]
        assertEquals(
            listOf("Edit", "Share", "Chain proxy", "Move to group", "Delete Tokyo-01"),
            manualActions.map { it.label },
        )
        assertTrue(manualActions.last().action())
        assertEquals(1, deleted)

        val subscriptionActions = rule.onNodeWithTag("subscription").fetchSemanticsNode()
            .config[SemanticsActions.CustomActions]
        assertEquals(
            listOf("Edit", "Share", "Chain proxy", "Move to group"),
            subscriptionActions.map { it.label },
        )
    }
}
