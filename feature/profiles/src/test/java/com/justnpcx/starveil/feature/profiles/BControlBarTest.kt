package com.justnpcx.starveil.feature.profiles

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.repository.NodeAutoPicker
import com.justnpcx.starveil.core.data.repository.NodeHealthRepository
import com.justnpcx.starveil.core.model.GroupMode
import com.justnpcx.starveil.core.model.LatencySample
import com.justnpcx.starveil.core.model.NodeSelectionMode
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
import com.justnpcx.starveil.core.ui.components.LocalTopBarActions
import com.justnpcx.starveil.core.ui.components.TopBarActionsState
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * z71 A: the final nodes control row (plain-text group selector + plain-text
 * manual/auto pair), the single-group/all header rules, and the Auto tap's
 * immediate latency sweep.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BControlBarTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.22-a-20261229").apply { mkdirs() }
    }

    private class Fixture(
        val vm: ProfilesViewModel,
        val profiles: FakeProfiles,
        val groups: FakeGroups,
        val preferences: FakePreferences,
    )

    private fun probeViewModel(profiles: FakeProfiles): StagedProbeViewModel = StagedProbeViewModel(
        probe = object : StagedProbePort {
            override suspend fun probe(profile: Profile, timeoutMs: Int): StagedProbeReport =
                StagedProbeReport(address = null, stages = emptyList())
        },
        profiles = profiles,
    )

    private fun fixture(
        profiles: List<Profile>,
        groups: List<ProxyGroup>,
        selectedId: Long = profiles.firstOrNull()?.id ?: 0L,
        nodeHealth: NodeHealthRepository = FakeNodeHealth(),
    ): Fixture {
        val repo = FakeProfiles(profiles.toMutableList())
        val groupRepo = FakeGroups(groups)
        val preferences = FakePreferences(selectedId)
        val updater = SubscriptionUpdater(
            registry = SubscriptionFormatRegistry.default { null },
            profiles = repo,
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
            profiles = repo,
            groups = groupRepo,
            preferences = preferences,
            importer = LinkImporter(
                resolver = LinkResolver { null },
                profiles = repo,
                groups = groupRepo,
                updater = updater,
                refreshScheduler = FakeRefreshScheduler(),
            ),
            exporter = LinkExporter { null },
            updater = updater,
            undo = RecordingUndo(),
            refreshScheduler = FakeRefreshScheduler(),
            nodeHealth = nodeHealth,
            countryResolver = NoCountries,
            autoPicker = NodeAutoPicker(repo, nodeHealth, preferences),
        )
        return Fixture(vm, repo, groupRepo, preferences)
    }

    private fun threeSameGroup(
        groupName: String = "订阅组",
        longNames: Boolean = false,
    ): Fixture {
        val names = if (longNames) {
            listOf(
                "Tokyo-01 专线 IPLC 低延迟",
                "Osaka-02 专线 IPLC 低延迟",
                "Seoul-03 专线 IPLC 低延迟",
            )
        } else {
            listOf("Tokyo-01", "Osaka-02", "Seoul-03")
        }
        val now = System.currentTimeMillis()
        val profiles = names.mapIndexed { i, name ->
            Profile(
                id = (i + 1).toLong(),
                name = name,
                type = ProfileType.VLESS,
                server = "n${i + 1}.example",
                port = 443,
                groupId = 7L,
            )
        }
        val groups = listOf(
            ProxyGroup(
                id = 7L,
                name = groupName,
                mode = GroupMode.SELECTOR,
                profileIds = profiles.map { it.id },
                subscriptionUrl = "https://sub.example.com/x",
            ),
        )
        val health = FixedNodeHealth(
            profiles.associate { p ->
                p.id to List(5) { i ->
                    LatencySample(atMs = now - (5 - i) * 1_000L, latencyMs = 120L + p.id * 60L)
                }
            },
        )
        return fixture(profiles, groups, nodeHealth = health)
    }

    private fun twoGroupsPlusLoose(): Fixture {
        val profiles = listOf(
            Profile(id = 1L, name = "Tokyo-01", type = ProfileType.VLESS, server = "a.example", port = 443, groupId = 7L),
            Profile(id = 2L, name = "Osaka-02", type = ProfileType.VLESS, server = "b.example", port = 443, groupId = 7L),
            Profile(id = 3L, name = "Seoul-03", type = ProfileType.VLESS, server = "c.example", port = 443, groupId = 8L),
            Profile(id = 4L, name = "Loose-04", type = ProfileType.VLESS, server = "d.example", port = 443, groupId = 0L),
        )
        val groups = listOf(
            ProxyGroup(
                id = 7L,
                name = "订阅组",
                mode = GroupMode.SELECTOR,
                profileIds = listOf(1L, 2L),
                subscriptionUrl = "https://sub.example.com/x",
            ),
            ProxyGroup(id = 8L, name = "备用组", mode = GroupMode.MANUAL, profileIds = listOf(3L)),
        )
        return fixture(profiles, groups)
    }

    private fun render(
        fixture: Fixture,
        scale: () -> Float = { 1f },
        dark: () -> Boolean = { false },
        black: () -> Boolean = { false },
        waitTag: String = "profiles-controls",
        onMeasureNodes: ((List<Long>, (Map<Long, Long?>) -> Unit) -> Unit)? = null,
    ) {
        val probeVm = probeViewModel(fixture.profiles)
        val actions = TopBarActionsState()
        rule.setContent {
            StarveilTheme(darkTheme = dark(), pureBlack = black()) {
                val base = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(base.density, scale()),
                    LocalTopBarActions provides actions,
                ) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(StarveilSpacing.topBarHeight)
                                    .testTag("title-slot"),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .padding(end = StarveilSpacing.pageMargin),
                                ) {
                                    actions.content?.invoke(this)
                                }
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                ProfilesScreen(
                                    viewModel = fixture.vm,
                                    probeViewModel = probeVm,
                                    onMeasureNodes = onMeasureNodes ?: { _, cb -> cb(emptyMap()) },
                                )
                            }
                        }
                    }
                }
            }
        }
        rule.waitUntil(5_000) {
            rule.onAllNodesWithTag(waitTag, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        rule.waitForIdle()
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

    private fun bounds(tag: String, index: Int = 0): DpRect =
        rule.onAllNodesWithTag(tag, useUnmergedTree = true)[index].getUnclippedBoundsInRoot()

    private fun textLayout(tag: String, index: Int = 0): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onAllNodesWithTag(tag, useUnmergedTree = true)[index]
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.first()
    }

    private fun assertClose(message: String, expected: Float, actual: Float, tol: Float = 1f) {
        assertEquals(message, expected, actual, tol)
    }

    private fun assertGeometry(label: String, checkLabelGap: Boolean = true) {
        val title = bounds("title-slot")
        val controls = bounds("profiles-controls")
        val group = bounds("control-group")
        val mode = bounds("control-mode")
        val manual = bounds("control-mode-manual-label")
        val auto = bounds("control-mode-auto-label")
        assertClose("$label title→controls", 20f, (controls.top - title.bottom).value)
        assertClose("$label control row height", 44f, (controls.bottom - controls.top).value)
        assertClose("$label group left", 16f, group.left.value)
        assertClose("$label group width", 184f, (group.right - group.left).value)
        assertClose("$label group hit height", 44f, (group.bottom - group.top).value)
        assertClose("$label mode group left", 216f, mode.left.value)
        assertClose("$label mode group width", 88f, (mode.right - mode.left).value)
        assertClose("$label mode right = 304", 304f, mode.right.value)
        assertClose("$label right inset 40", 40f, (344f - mode.right.value))
        if (checkLabelGap) {
            assertClose("$label label gap", 14f, (auto.left - manual.right).value, 2f)
        }
        val arrow = bounds("control-group-arrow")
        assertClose("$label arrow size", 18f, (arrow.right - arrow.left).value)
        assertTrue("$label arrow inside group", arrow.right.value <= group.right.value + 1f)
    }

    @Test
    fun `control row geometry is 184 plus 16 plus 88 on the 16dp margin`() {
        val f = threeSameGroup()
        render(f)
        assertGeometry("zh 1.0")
        assertClose("name left", 16f, bounds("control-group-name").left.value)
        val card = bounds("node-card-1")
        assertClose("card left same line", bounds("control-group-name").left.value, card.left.value)
        assertClose(
            "row height constant",
            44f,
            (bounds("profiles-controls").bottom - bounds("profiles-controls").top).value,
        )
        assertTrue(
            "count carries the unit",
            rule.onAllNodes(hasText(" · 3 个节点"), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        capture("nodes-all-1.0-zh-Hans-ltr-light")
    }

    @Test
    fun `single group has no header and control to first card is 16dp`() {
        val f = threeSameGroup()
        render(f)
        f.vm.filterByGroup(7L)
        rule.waitForIdle()
        assertEquals(
            "no group header in single-group state",
            0,
            rule.onAllNodesWithTag("profile-group-header").fetchSemanticsNodes().size,
        )
        val controls = bounds("profiles-controls")
        val card = bounds("node-card-1")
        assertClose("controls→first card", 16f, (card.top - controls.bottom).value)
        capture("nodes-single-group-1.0-zh-Hans-ltr-light")
    }

    @Test
    fun `all state keeps headers with 24dp control gap and 8dp header to card`() {
        val f = twoGroupsPlusLoose()
        render(f)
        val headers = rule.onAllNodesWithTag("profile-group-header").fetchSemanticsNodes()
        assertEquals("three headers", 3, headers.size)
        val controls = bounds("profiles-controls")
        val header0 = bounds("profile-group-header")
        val card1 = bounds("node-card-1")
        assertClose("controls→first header", 24f, (header0.top - controls.bottom).value)
        assertClose("header→card", 8f, (card1.top - header0.bottom).value)
        val layout = textLayout("group-name")
        assertClose("group name 13sp", 13f, layout.layoutInput.style.fontSize.value, 0.1f)
        assertEquals(600, layout.layoutInput.style.fontWeight?.weight)
        val countLayout = textLayout("group-count")
        assertClose("group count 13sp", 13f, countLayout.layoutInput.style.fontSize.value, 0.1f)
        val header = bounds("profile-group-header")
        assertClose("header right = content column end", 344f, header.right.value)
        capture("nodes-all-1.0-zh-Hans-ltr-light")
    }

    @Test
    fun `long name stays one line and pins the count and chevron`() {
        val long = threeSameGroup(groupName = "订阅组-超长名称用于验证计数与箭头固定不省略")
        render(long)
        long.vm.filterByGroup(7L)
        rule.waitForIdle()
        val rowHeight = bounds("profiles-controls").bottom - bounds("profiles-controls").top
        assertClose("long row height", 44f, rowHeight.value)
        val arrow = bounds("control-group-arrow")
        assertClose("chevron right pinned at group end", 200f, arrow.right.value)
        assertClose("chevron size", 18f, (arrow.right - arrow.left).value)
        assertClose("mode x unchanged", 216f, bounds("control-mode").left.value)
        val nameLayout = textLayout("control-group-name")
        assertTrue("long name ellipsized", nameLayout.isLineEllipsized(0))
        assertFalse("count not ellipsized", textLayout("control-group-count").isLineEllipsized(0))
        capture("nodes-long-name-1.0-zh-Hans-ltr-light")
    }

    @Test
    fun `very long name keeps the same chevron and mode positions`() {
        val veryLong = threeSameGroup(groupName = "超长".repeat(20) + "组")
        render(veryLong)
        veryLong.vm.filterByGroup(7L)
        rule.waitForIdle()
        val arrow = bounds("control-group-arrow")
        assertClose("chevron right pinned at group end", 200f, arrow.right.value)
        assertClose("chevron size", 18f, (arrow.right - arrow.left).value)
        assertClose("mode x unchanged", 216f, bounds("control-mode").left.value)
        assertTrue("very long name ellipsized", textLayout("control-group-name").isLineEllipsized(0))
        assertClose(
            "row height stays 44",
            44f,
            (bounds("profiles-controls").bottom - bounds("profiles-controls").top).value,
        )
        capture("nodes-very-long-name-1.0-zh-Hans-ltr-light")
    }

    @Test
    fun `fontScale 1_3 keeps the row one line and the count and chevron visible`() {
        val f = threeSameGroup(groupName = "订阅组-超长名称用于验证大字号")
        render(f, scale = { 1.3f })
        f.vm.filterByGroup(7L)
        rule.waitForIdle()
        assertClose(
            "1.3 row height",
            44f,
            (bounds("profiles-controls").bottom - bounds("profiles-controls").top).value,
        )
        val arrow = bounds("control-group-arrow")
        val controls = bounds("profiles-controls")
        assertTrue("arrow visible inside row", arrow.right.value <= controls.right.value + 1f)
        assertTrue(
            "count visible",
            rule.onAllNodesWithTag("control-group-count", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        assertClose("mode group left stays 216", 216f, bounds("control-mode").left.value)
        capture("nodes-all-1.3-zh-Hans-ltr-light")
    }

    @Test
    fun `fontScale 1_5 keeps the row one line and the cluster intact`() {
        val f = threeSameGroup(groupName = "订阅组-超长名称用于验证大字号")
        render(f, scale = { 1.5f })
        f.vm.filterByGroup(7L)
        rule.waitForIdle()
        assertClose("1.5 row height", 44f, (bounds("profiles-controls").bottom - bounds("profiles-controls").top).value)
        assertClose("1.5 mode left", 216f, bounds("control-mode").left.value)
        assertClose("1.5 mode right", 304f, bounds("control-mode").right.value)
        val arrow = bounds("control-group-arrow")
        val controls = bounds("profiles-controls")
        assertTrue("1.5 arrow visible inside row", arrow.right.value <= controls.right.value + 1f)
        assertTrue(
            "1.5 count visible",
            rule.onAllNodesWithTag("control-group-count", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        capture("nodes-all-1.5-zh-Hans-ltr-light")
    }

    @Test
    fun `fontScale 2_0 keeps the row one line and the cluster intact`() {
        val f = threeSameGroup(groupName = "订阅组-超长名称用于验证大字号")
        render(f, scale = { 2.0f })
        f.vm.filterByGroup(7L)
        rule.waitForIdle()
        val controls = bounds("profiles-controls")
        assertClose("2.0 row height", 44f, (controls.bottom - controls.top).value)
        assertClose("2.0 mode left", 216f, bounds("control-mode").left.value)
        assertClose("2.0 mode right", 304f, bounds("control-mode").right.value)
        val arrow = bounds("control-group-arrow")
        assertTrue("2.0 arrow visible inside row", arrow.right.value <= controls.right.value + 1f)
        val manual = bounds("control-mode-manual-label")
        val auto = bounds("control-mode-auto-label")
        assertTrue("2.0 labels inside mode group", manual.left.value >= 216f - 0.5f && auto.right.value <= 304f + 0.5f)
        assertTrue(
            "2.0 count visible",
            rule.onAllNodesWithTag("control-group-count", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        capture("nodes-all-2.0-zh-Hans-ltr-light")
    }

    @Test
    fun `dark keeps the plain text row and theme underline`() {
        val f = threeSameGroup()
        render(f, dark = { true })
        assertClose("dark mode group left", 216f, bounds("control-mode").left.value)
        capture("nodes-all-1.0-zh-Hans-ltr-dark")
    }

    @Test
    fun `pure black keeps the plain text row and theme underline`() {
        val f = threeSameGroup()
        render(f, dark = { true }, black = { true })
        assertClose("black mode group left", 216f, bounds("control-mode").left.value)
        capture("nodes-all-1.0-zh-Hans-ltr-black")
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
    fun `english control row keeps the 184 plus 16 plus 88 cluster`() {
        val f = threeSameGroup()
        render(f)
        assertGeometry("en 1.0", checkLabelGap = false)
        val manualEn = bounds("control-mode-manual-label")
        val autoEn = bounds("control-mode-auto-label")
        assertTrue("en labels keep a visible gap", (autoEn.left - manualEn.right).value >= 6f)
        assertTrue("en labels stay inside the mode group", manualEn.left.value >= 216f - 0.5f && autoEn.right.value <= 304f + 0.5f)
        assertEquals("Manual", textLayout("control-mode-manual-label").layoutInput.text.text)
        assertEquals("Auto", textLayout("control-mode-auto-label").layoutInput.text.text)
        capture("nodes-all-1.0-en-ltr-light")
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `traditional chinese labels are manual and auto with the unit count`() {
        val f = threeSameGroup()
        render(f)
        assertGeometry("zh-Hant 1.0")
        assertEquals("手動", textLayout("control-mode-manual-label").layoutInput.text.text)
        assertEquals("自動", textLayout("control-mode-auto-label").layoutInput.text.text)
        assertTrue(
            rule.onAllNodes(hasText(" · 3 個節點"), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        capture("nodes-all-1.0-zh-Hant-ltr-light")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w304dp-h800dp-xxhdpi")
    fun `narrow 304dp shrinks the group region and keeps the mode pair whole`() {
        val f = threeSameGroup(groupName = "超长组名用于窄屏收缩测试")
        render(f)
        f.vm.filterByGroup(7L)
        rule.waitForIdle()
        val group = bounds("control-group")
        val mode = bounds("control-mode")
        assertTrue("group shrinks below 184", (group.right - group.left).value < 184f)
        assertClose("mode group stays 88", 88f, (mode.right - mode.left).value)
        assertClose("mode group ends at the 16dp margin", 288f, mode.right.value)
        assertTrue(
            "count visible",
            rule.onAllNodesWithTag("control-group-count", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        capture("nodes-narrow-1.0-zh-Hans-ltr-light")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w430dp-h800dp-xxhdpi")
    fun `wide 430dp keeps the cluster left aligned and adds right inset`() {
        val f = threeSameGroup()
        render(f)
        val group = bounds("control-group")
        val mode = bounds("control-mode")
        assertClose("wide group left", 16f, group.left.value)
        assertClose("wide group width stays 184", 184f, (group.right - group.left).value)
        assertClose("wide mode left stays 216", 216f, mode.left.value)
        assertClose("wide mode width stays 88", 88f, (mode.right - mode.left).value)
        assertTrue("wide right inset grows", (414f - mode.right.value) > 40f)
        capture("nodes-wide-1.0-zh-Hans-ltr-light")
    }

    @Test
    fun `whole unit hit opens the same group menu from name count and chevron`() {
        val f = twoGroupsPlusLoose()
        render(f)
        for (fraction in listOf(0.12f, 0.55f, 0.94f)) {
            rule.onNodeWithTag("control-group").performTouchInput {
                click(Offset(width * fraction, height / 2f))
            }
            rule.waitForIdle()
            rule.onNodeWithTag("sheet-capsule-menu").assertExists()
            rule.onNodeWithTag("group-menu-all").performClick()
            rule.waitForIdle()
        }
        capture("nodes-group-menu-1.0-zh-Hans-ltr-light")
    }

    @Test
    fun `search without active group hides headers and favorites keeps its header`() {
        val profiles = listOf(
            Profile(id = 1L, name = "Tokyo-01", type = ProfileType.VLESS, server = "a.example", port = 443, groupId = 7L, favorite = true),
            Profile(id = 2L, name = "Osaka-02", type = ProfileType.VLESS, server = "b.example", port = 443, groupId = 7L),
        )
        val groups = listOf(ProxyGroup(id = 7L, name = "订阅组", mode = GroupMode.SELECTOR, profileIds = listOf(1L, 2L)))
        val f = fixture(profiles, groups)
        render(f)
        assertEquals(1, rule.onAllNodesWithTag("profile-group-header").fetchSemanticsNodes().size)
        f.vm.filterFavorites(true)
        rule.waitForIdle()
        assertEquals(1, rule.onAllNodesWithTag("profile-group-header").fetchSemanticsNodes().size)
        capture("nodes-favorites-1.0-zh-Hans-ltr-light")
        f.vm.setQuery("Tokyo")
        rule.waitForIdle()
        assertEquals(0, rule.onAllNodesWithTag("profile-group-header").fetchSemanticsNodes().size)
        capture("nodes-search-1.0-zh-Hans-ltr-light")
    }

    @Test
    fun `auto tap measures the scope picks the lowest latency and reports it`() {
        val f = threeSameGroup()
        val calls = mutableListOf<List<Long>>()
        var pending: ((Map<Long, Long?>) -> Unit)? = null
        render(f, onMeasureNodes = { ids, cb -> calls += ids; pending = cb })
        rule.onNodeWithTag("control-mode-auto").performClick()
        rule.waitForIdle()
        assertEquals(listOf(listOf(1L, 2L, 3L)), calls)
        assertTrue("auto testing state is on", f.vm.autoTesting.value)
        rule.onNodeWithTag("control-mode-auto").assertIsSelected()
        repeat(3) { rule.onNodeWithTag("control-mode-auto").performClick() }
        rule.waitForIdle()
        assertEquals("only one sweep", 1, calls.size)
        pending!!.invoke(mapOf(1L to 120L, 2L to 45L, 3L to 80L))
        rule.waitForIdle()
        assertEquals(2L, runBlocking { f.preferences.selectedProfileId.first() })
        assertFalse("auto testing ends", f.vm.autoTesting.value)
        rule.waitUntil(4_000) {
            rule.onAllNodesWithText("已选最快：Osaka-02 · 45ms").fetchSemanticsNodes().isNotEmpty()
        }
        capture("nodes-auto-picked-1.0-zh-Hans-ltr-light")
    }

    @Test
    fun `all auto tests failing keeps the node and reports failure`() {
        val f = threeSameGroup()
        var pending: ((Map<Long, Long?>) -> Unit)? = null
        render(f, onMeasureNodes = { _, cb -> pending = cb })
        val before = runBlocking { f.preferences.selectedProfileId.first() }
        rule.onNodeWithTag("control-mode-auto").performClick()
        rule.waitForIdle()
        pending!!.invoke(mapOf(1L to null, 2L to null, 3L to null))
        rule.waitForIdle()
        assertEquals("node unchanged", before, runBlocking { f.preferences.selectedProfileId.first() })
        assertEquals(NodeSelectionMode.AUTO, runBlocking { f.preferences.nodeSelectionMode.first() })
        rule.waitUntil(4_000) {
            rule.onAllNodesWithText("测速失败，未切换节点").fetchSemanticsNodes().isNotEmpty()
        }
        capture("nodes-auto-failed-1.0-zh-Hans-ltr-light")
    }

    @Test
    fun `manual switches without measuring or changing the node`() {
        val f = threeSameGroup()
        var calls = 0
        render(f, onMeasureNodes = { _, cb -> calls++; cb(emptyMap()) })
        val before = runBlocking { f.preferences.selectedProfileId.first() }
        rule.onNodeWithTag("control-mode-manual").performClick()
        rule.waitForIdle()
        assertEquals(0, calls)
        assertEquals(before, runBlocking { f.preferences.selectedProfileId.first() })
        assertEquals(NodeSelectionMode.MANUAL, runBlocking { f.preferences.nodeSelectionMode.first() })
        rule.onNodeWithTag("control-mode-manual").assertIsSelected()
        rule.onNodeWithTag("control-mode-auto").assertIsNotSelected()
    }

    @Test
    fun `single group auto measures only that group's nodes`() {
        val f = twoGroupsPlusLoose()
        val calls = mutableListOf<List<Long>>()
        render(f, onMeasureNodes = { ids, cb -> calls += ids; cb(emptyMap()) })
        f.vm.filterByGroup(7L)
        rule.waitForIdle()
        rule.onNodeWithTag("control-mode-auto").performClick()
        rule.waitForIdle()
        assertEquals(listOf(listOf(1L, 2L)), calls)
    }

    @Test
    fun `first auto tap and long press show the one time explanation`() {
        val f = threeSameGroup()
        f.preferences.autoHint.value = false
        render(f, onMeasureNodes = { _, _ -> })
        rule.onNodeWithTag("control-mode-auto").performTouchInput { longClick() }
        rule.waitUntil(4_000) {
            rule.onAllNodesWithText("自动 = 自动选延迟最低的节点").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue("hint marked seen", f.preferences.autoHint.value)
    }

    @Test
    fun `first auto tap shows the explanation once and still measures`() {
        val f = threeSameGroup()
        f.preferences.autoHint.value = false
        var calls = 0
        var pending: ((Map<Long, Long?>) -> Unit)? = null
        render(f, onMeasureNodes = { _, cb -> calls++; pending = cb })
        rule.onNodeWithTag("control-mode-auto").performClick()
        rule.waitForIdle()
        rule.waitUntil(4_000) {
            rule.onAllNodesWithText("自动 = 自动选延迟最低的节点").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue("hint marked seen on first tap", f.preferences.autoHint.value)
        assertEquals("sweep still runs", 1, calls)
        pending!!.invoke(mapOf(1L to 200L, 2L to 90L, 3L to 150L))
        rule.waitForIdle()
        assertEquals(2L, runBlocking { f.preferences.selectedProfileId.first() })
    }

    @Test
    fun `capsule menu still lists groups with counts actions and new group`() {
        val f = twoGroupsPlusLoose()
        render(f)
        rule.onNodeWithTag("control-group").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("group-menu-all").assertExists()
        rule.onNodeWithTag("group-menu-7").assertExists()
        rule.onNodeWithTag("group-menu-8").assertExists()
        rule.onNodeWithTag("group-menu-ungrouped").assertExists()
        for (tag in listOf("group-menu-all", "group-menu-7", "group-menu-8", "group-menu-ungrouped")) {
            val row = bounds(tag)
            assertClose("$tag row height", 56f, (row.bottom - row.top).value)
        }
        rule.onAllNodesWithTag("group-menu-current", useUnmergedTree = true).assertCountEquals(1)
        for (text in listOf(" · 4 个节点", " · 2 个节点", " · 1 个节点")) {
            assertTrue(
                "menu count $text",
                rule.onAllNodes(hasText(text), useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty(),
            )
        }
        rule.onAllNodesWithTag("group-menu-actions", useUnmergedTree = true).assertCountEquals(2)
        val newRow = rule.onNodeWithText("新建分组").getUnclippedBoundsInRoot()
        assertTrue(
            "new group at the bottom",
            newRow.top.value >= bounds("group-menu-ungrouped").bottom.value - 1f,
        )
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("group-menu-new").performSemanticsAction(SemanticsActions.OnClick)
        repeat(4) { rule.mainClock.advanceTimeByFrame() }
        assertTrue(
            "create group dialog opened",
            rule.onAllNodesWithText(rule.activity.getString(R.string.profiles_group_new_title))
                .fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test
    fun `search expands within 144 and cancel keeps the filter dot`() {
        val profiles = listOf(
            Profile(id = 1L, name = "Tokyo-01", type = ProfileType.VLESS, server = "a.example", port = 443, groupId = 7L, favorite = true),
            Profile(id = 2L, name = "Osaka-02", type = ProfileType.VLESS, server = "b.example", port = 443, groupId = 7L),
            Profile(id = 3L, name = "Seoul-03", type = ProfileType.VLESS, server = "c.example", port = 443, groupId = 7L),
        )
        val groups = listOf(ProxyGroup(id = 7L, name = "订阅组", mode = GroupMode.SELECTOR, profileIds = listOf(1L, 2L, 3L)))
        val f = fixture(profiles, groups)
        render(f)
        f.vm.filterFavorites(true)
        rule.waitForIdle()
        rule.onNodeWithTag("profiles-search-filter-dot", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("profiles-search-toggle").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("profiles-search", useUnmergedTree = true).assertExists()
        rule.onNode(hasSetTextAction()).performTextInput("Tokyo")
        rule.waitForIdle()
        assertEquals(
            "search hides group headers",
            0,
            rule.onAllNodesWithTag("profile-group-header").fetchSemanticsNodes().size,
        )
        val title = bounds("title-slot")
        val card1 = bounds("node-card-1")
        assertTrue(
            "expanded search header <= 144: ${(card1.top - title.bottom).value}",
            (card1.top - title.bottom).value <= 146f,
        )
        rule.onNode(hasSetTextAction()).performTextReplacement("Osaka")
        rule.waitForIdle()
        assertTrue(
            "query + filter has no matches",
            rule.onAllNodesWithTag("node-card-2").fetchSemanticsNodes().isEmpty() &&
                rule.onAllNodesWithTag("node-card-1").fetchSemanticsNodes().isEmpty(),
        )
        rule.onNodeWithTag("profiles-search-cancel").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("node-card-1").assertExists()
        assertTrue(
            "favorites filter kept after cancel",
            rule.onAllNodesWithTag("node-card-2").fetchSemanticsNodes().isEmpty(),
        )
    }
}
