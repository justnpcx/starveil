package com.justnpcx.starveil.feature.profiles

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.repository.NodeAutoPicker
import com.justnpcx.starveil.core.model.GroupMode
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.ProxyGroup
import com.justnpcx.starveil.core.model.StagedProbeReport
import com.justnpcx.starveil.core.model.StagedProbePort
import com.justnpcx.starveil.core.subscription.Clock
import com.justnpcx.starveil.core.subscription.LinkExporter
import com.justnpcx.starveil.core.subscription.LinkImporter
import com.justnpcx.starveil.core.subscription.LinkResolver
import com.justnpcx.starveil.core.subscription.SubscriptionUpdater
import com.justnpcx.starveil.core.subscription.SubscriptionUsageSink
import com.justnpcx.starveil.core.subscription.registry.SubscriptionFormatRegistry
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * D1 on the Nodes page (title → search 20, control stack 12, label → card 8,
 * card → next label 24) and D2 (group count hugs the name with a unit, only
 * the subscription group keeps ⋮, long names keep a 96dp floor and the count
 * stays whole, en / zh-Hant unit strings, TalkBack sentence).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class D2GroupCountTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.14-d-20261225").apply { mkdirs() }
    }

    private fun capture(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun probeViewModel(profiles: FakeProfiles): StagedProbeViewModel = StagedProbeViewModel(
        probe = object : StagedProbePort {
            override suspend fun probe(profile: Profile, timeoutMs: Int): StagedProbeReport =
                StagedProbeReport(address = null, stages = emptyList())
        },
        profiles = profiles,
    )

    private fun render(groupName: String = "订阅组") {
        val profiles = FakeProfiles(
            mutableListOf(
                Profile(id = 1L, name = "Node A", type = ProfileType.VLESS, server = "a.example", port = 443, groupId = 7L),
                Profile(id = 2L, name = "Node B", type = ProfileType.VLESS, server = "b.example", port = 443, groupId = 7L),
                Profile(id = 3L, name = "Node C", type = ProfileType.VLESS, server = "c.example", port = 443, groupId = 0L),
            ),
        )
        val groups = FakeGroups(
            listOf(
                ProxyGroup(
                    id = 7L,
                    name = groupName,
                    mode = GroupMode.SELECTOR,
                    profileIds = listOf(1L, 2L),
                    subscriptionUrl = "https://sub.example.com/x",
                ),
            ),
        )
        val preferences = FakePreferences(0L)
        val nodeHealth = FakeNodeHealth()
        val updater = SubscriptionUpdater(
            registry = SubscriptionFormatRegistry.default { null },
            profiles = profiles,
            health = FakeHealth(),
            fetcher = FakeFetcher(),
            clock = Clock { 0L },
            usage = object : SubscriptionUsageSink {
                override suspend fun record(
                    groupId: Long,
                    info: com.justnpcx.starveil.core.model.SubscriptionUserInfo,
                ) = Unit
            },
        )
        val vm = ProfilesViewModel(
            profiles = profiles,
            groups = groups,
            preferences = preferences,
            importer = LinkImporter(
                resolver = LinkResolver { null },
                profiles = profiles,
                groups = groups,
                updater = updater,
                refreshScheduler = FakeRefreshScheduler(),
            ),
            exporter = LinkExporter { null },
            updater = updater,
            undo = RecordingUndo(),
            refreshScheduler = FakeRefreshScheduler(),
            nodeHealth = nodeHealth,
            countryResolver = NoCountries,
            autoPicker = NodeAutoPicker(profiles, nodeHealth, preferences),
        )
        val probeVm = probeViewModel(profiles)
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(StarveilSpacing.topBarHeight)
                            .testTag("title-slot"),
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        ProfilesScreen(viewModel = vm, probeViewModel = probeVm)
                    }
                }
            }
        }
        rule.waitUntil(5_000) {
            rule.onAllNodesWithTag("profile-group-header").fetchSemanticsNodes().isNotEmpty()
        }
        rule.waitForIdle()
    }

    private fun gap(message: String, expected: Float, actual: Float) {
        assertEquals(message, expected, actual, 1f)
    }

    private fun textLayout(tag: String, index: Int = 0): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onAllNodesWithTag(tag, useUnmergedTree = true)[index]
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.first()
    }

    @Test
    fun `nodes page spacing and group count with unit in zh`() {
        render()
        val activity = rule.activity
        val actions = activity.getString(R.string.profiles_group_actions)
        val subA11y = activity.getString(R.string.profiles_group_a11y, "订阅组", "2 个节点")
        val noneA11y = activity.getString(R.string.profiles_group_a11y, "不分组", "1 个节点")

        // D1 spacing.
        val title = rule.onNodeWithTag("title-slot").getUnclippedBoundsInRoot()
        val search = rule.onNodeWithTag("profiles-search").getUnclippedBoundsInRoot()
        val tabs = rule.onNodeWithTag("profiles-tabs").getUnclippedBoundsInRoot()
        val auto = rule.onNodeWithTag("profiles-auto").getUnclippedBoundsInRoot()
        val headers = rule.onAllNodesWithTag("profile-group-header").fetchSemanticsNodes()
        assertEquals("two group headers", 2, headers.size)
        val headerBounds = (0..1).map {
            rule.onAllNodesWithTag("profile-group-header")[it].getUnclippedBoundsInRoot()
        }
        val card1 = rule.onNodeWithTag("node-card-1").getUnclippedBoundsInRoot()
        val card2 = rule.onNodeWithTag("node-card-2").getUnclippedBoundsInRoot()
        val card3 = rule.onNodeWithTag("node-card-3").getUnclippedBoundsInRoot()

        gap("title→search", 20f, (search.top - title.bottom).value)
        gap("search→tabs", 12f, (tabs.top - search.bottom).value)
        gap("tabs→auto", 12f, (auto.top - tabs.bottom).value)
        gap("auto→first group header", 12f, (headerBounds[0].top - auto.bottom).value)
        gap("group header→card", 8f, (card1.top - headerBounds[0].bottom).value)
        gap("card→card", 8f, (card2.top - card1.bottom).value)
        gap("card→next group header", 24f, (headerBounds[1].top - card2.bottom).value)
        gap("ungrouped header→card", 8f, (card3.top - headerBounds[1].bottom).value)

        // D2: count hugs the name with the unit.
        val names = rule.onAllNodesWithTag("group-name", useUnmergedTree = true)
        val counts = rule.onAllNodesWithTag("group-count", useUnmergedTree = true)
        val subName = names[0].getUnclippedBoundsInRoot()
        val subCount = counts[0].getUnclippedBoundsInRoot()
        val noneName = names[1].getUnclippedBoundsInRoot()
        val noneCount = counts[1].getUnclippedBoundsInRoot()
        assertTrue(
            "subscription count hugs its name: ${(subCount.left - subName.right).value}dp",
            (subCount.left - subName.right).value <= 32f,
        )
        assertTrue(
            "ungrouped count hugs its name: ${(noneCount.left - noneName.right).value}dp",
            (noneCount.left - noneName.right).value <= 32f,
        )
        assertTrue("sub count starts right of name", subCount.left.value > subName.right.value)
        val subCountLayout = textLayout("group-count")
        assertEquals("2 个节点", subCountLayout.layoutInput.text.text)
        assertEquals("sub count is one line", 1, subCountLayout.lineCount)
        assertEquals("sub count line holds the whole text", 5, subCountLayout.getLineEnd(0))
        assertFalse("sub count is not ellipsized", subCountLayout.isLineEllipsized(0))

        // D2: TalkBack sentence.
        rule.onNodeWithContentDescription(subA11y).assertExists()
        rule.onNodeWithContentDescription(noneA11y).assertExists()

        // D2: only the subscription group has ⋮; both headers end on the same column.
        rule.onAllNodesWithContentDescription(actions).assertCountEquals(1)
        val menu = rule.onNodeWithContentDescription(actions).getUnclippedBoundsInRoot()
        val root = rule.onNodeWithTag("title-slot").getUnclippedBoundsInRoot()
        val contentEnd = root.right.value - StarveilSpacing.pageMargin.value
        assertEquals("header right = content column end", contentEnd, headerBounds[0].right.value, 1f)
        assertEquals("header right = content column end", contentEnd, headerBounds[1].right.value, 1f)
        assertTrue(
            "menu stays inside the header's right end: ${menu.right.value} vs ${headerBounds[0].right.value}",
            menu.right.value <= headerBounds[0].right.value + 1f,
        )
        assertTrue(
            "menu sits at the right end, not beside the count: ${menu.left.value} vs ${subCount.right.value}",
            menu.left.value >= subCount.right.value - 1f,
        )
        // D2/F3: chip counts carry the unit too.
        assertTrue(
            "all-chip count carries the unit",
            rule.onAllNodes(
                androidx.compose.ui.test.hasText(activity.getString(R.string.profiles_tab_count, 3)),
                useUnmergedTree = true,
            ).fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            "group-chip count carries the unit",
            rule.onAllNodes(
                androidx.compose.ui.test.hasText(activity.getString(R.string.profiles_tab_count, 2)),
                useUnmergedTree = true,
            ).fetchSemanticsNodes().isNotEmpty(),
        )

        capture("d2-nodes-1.0-zh-light")
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
    fun `group count uses the English unit and singular`() {
        render(groupName = "Sub")
        val activity = rule.activity
        assertEquals("2 nodes", activity.getString(R.string.profiles_group_node_count, 2))
        assertEquals("1 node", activity.getString(R.string.profiles_group_node_count_one, 1))
        rule.onNodeWithContentDescription(
            activity.getString(R.string.profiles_group_a11y, "Sub", "2 nodes"),
        ).assertExists()
        rule.onNodeWithContentDescription(
            activity.getString(R.string.profiles_group_a11y, "No group", "1 node"),
        ).assertExists()
        assertTrue(
            "all-chip count carries the unit",
            rule.onAllNodes(
                androidx.compose.ui.test.hasText(activity.getString(R.string.profiles_tab_count, 3)),
                useUnmergedTree = true,
            ).fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            "group-chip count carries the unit",
            rule.onAllNodes(
                androidx.compose.ui.test.hasText(activity.getString(R.string.profiles_tab_count, 2)),
                useUnmergedTree = true,
            ).fetchSemanticsNodes().isNotEmpty(),
        )
        capture("d2-nodes-1.0-en-light")
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `group count uses the Traditional Chinese unit`() {
        render()
        val activity = rule.activity
        assertEquals("2 個節點", activity.getString(R.string.profiles_group_node_count, 2))
        assertEquals("1 個節點", activity.getString(R.string.profiles_group_node_count_one, 1))
        rule.onNodeWithContentDescription(
            activity.getString(R.string.profiles_group_a11y, "订阅组", "2 個節點"),
        ).assertExists()
        assertTrue(
            "all-chip count carries the unit",
            rule.onAllNodes(
                androidx.compose.ui.test.hasText(activity.getString(R.string.profiles_tab_count, 3)),
                useUnmergedTree = true,
            ).fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            "group-chip count carries the unit",
            rule.onAllNodes(
                androidx.compose.ui.test.hasText(activity.getString(R.string.profiles_tab_count, 2)),
                useUnmergedTree = true,
            ).fetchSemanticsNodes().isNotEmpty(),
        )
        capture("d2-nodes-1.0-zh-hant-light")
    }

    @Test
    fun `long group name keeps a 96dp floor and the count stays whole`() {
        val longName = "订阅组-超长名称用于验证计数全文可见与组名最小宽度"
        render(groupName = longName)
        val activity = rule.activity
        val names = rule.onAllNodesWithTag("group-name", useUnmergedTree = true)
        val counts = rule.onAllNodesWithTag("group-count", useUnmergedTree = true)
        val name = names[0].getUnclippedBoundsInRoot()
        val count = counts[0].getUnclippedBoundsInRoot()
        val header = rule.onAllNodesWithTag("profile-group-header")[0].getUnclippedBoundsInRoot()

        assertTrue(
            "long name keeps at least 96dp: ${(name.right - name.left).value}dp",
            (name.right - name.left).value >= StarveilSpacing.groupNameMinWidth.value - 1f,
        )
        val layout = textLayout("group-count")
        assertEquals("count is one line", 1, layout.lineCount)
        assertEquals(
            "count line holds the whole text",
            "2 个节点".length,
            layout.getLineEnd(0),
        )
        assertFalse("count is not ellipsized", layout.isLineEllipsized(0))
        assertTrue(
            "count box is wide enough for its full text: ${(count.right - count.left).value}dp",
            (count.right - count.left).value >= 40f,
        )
        assertTrue(
            "count stays inside the header right edge: ${count.right.value} vs ${header.right.value}",
            count.right.value <= header.right.value + 1f,
        )
        assertTrue(
            "long name still sits beside the count: ${(count.left - name.right).value}dp",
            (count.left - name.right).value <= 32f,
        )
        rule.onNodeWithContentDescription(
            activity.getString(R.string.profiles_group_a11y, longName, "2 个节点"),
        ).assertExists()
        capture("d2-nodes-long-name-1.0-zh-light")
    }
}
