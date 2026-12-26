package com.justnpcx.starveil.feature.profiles

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.repository.NodeAutoPicker
import com.justnpcx.starveil.core.data.repository.NodeHealthRepository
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
import com.justnpcx.starveil.core.ui.components.LocalTopBarActions
import com.justnpcx.starveil.core.ui.components.TopBarActionsState
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/**
 * D (z45④): every sheet on the Nodes page opens fully expanded, pads the
 * bottom by the navigation inset + 16dp, and keeps its delete/last row on the
 * first frame; long content pins that row and scrolls the middle.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DSheetFirstFrameTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/evidence/1.0.15").apply { mkdirs() }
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
            ProxyGroup(
                id = 8L,
                name = "备用组",
                mode = GroupMode.MANUAL,
                profileIds = listOf(3L),
            ),
        )
        return fixture(profiles, groups)
    }

    private fun manyGroups(count: Int = 20): Fixture {
        val profiles = (1..count).map { i ->
            Profile(
                id = i.toLong(),
                name = "Node-$i",
                type = ProfileType.VLESS,
                server = "n$i.example",
                port = 443,
                groupId = 100L + i,
            )
        }
        val groups = (1..count).map { i ->
            ProxyGroup(
                id = 100L + i,
                name = "Group %02d".format(i),
                mode = GroupMode.MANUAL,
                profileIds = listOf(i.toLong()),
            )
        }
        return fixture(profiles, groups)
    }

    private fun longNodeFixture(): Fixture {
        val longName = "Tokyo-01 专线 IPLC 低延迟专线 IPLC 低延迟专线"
        val profile = Profile(
            id = 1L,
            name = longName,
            type = ProfileType.VLESS,
            server = "a.example",
            port = 443,
            groupId = 7L,
        )
        val groups = listOf(
            ProxyGroup(
                id = 7L,
                name = "订阅组",
                mode = GroupMode.SELECTOR,
                profileIds = listOf(1L),
                subscriptionUrl = "https://sub.example.com/x",
            ),
        )
        return fixture(listOf(profile), groups)
    }

    private fun render(
        fixture: Fixture,
        scale: () -> Float = { 1f },
        waitTag: String = "profiles-controls",
    ) {
        val probeVm = probeViewModel(fixture.profiles)
        val actions = TopBarActionsState()
        rule.setContent {
            StarveilTheme(darkTheme = false) {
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
                                ProfilesScreen(viewModel = fixture.vm, probeViewModel = probeVm)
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

    private fun captureDialog(name: String) {
        rule.waitForIdle()
        val dialog = ShadowDialog.getLatestDialog()
        requireNotNull(dialog) { "no dialog shown for $name" }
        val base = rule.activity.window.decorView
        val width = base.width.takeIf { it > 0 } ?: 1080
        val height = base.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        base.draw(canvas)
        val decor = dialog.window!!.decorView
        val metrics = rule.activity.resources.displayMetrics
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(metrics.widthPixels, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(metrics.heightPixels, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, metrics.widthPixels, metrics.heightPixels)
        val scrim = Paint().apply {
            color = android.graphics.Color.BLACK
            alpha = (Motion.scrim * 255).toInt()
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrim)
        decor.draw(canvas)
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun DpRect.w() = (right - left).value
    private fun DpRect.h() = (bottom - top).value

    private fun bounds(tag: String): DpRect =
        rule.onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot()

    private fun close(message: String, expected: Float, actual: Float, tol: Float = 1f) {
        assertEquals(message, expected, actual, tol)
    }

    @Test
    fun `group action sheet delete row is fully visible on the first frame at 1_0 and 2_0`() {
        val f = twoGroupsPlusLoose()
        var scale by mutableFloatStateOf(1f)
        render(f, scale = { scale })
        val deleteLabel = rule.activity.getString(R.string.profiles_group_delete)

        fun openActions() {
            rule.onNodeWithTag("control-group").performSemanticsAction(SemanticsActions.OnClick)
            rule.waitForIdle()
            rule.onAllNodesWithTag("group-menu-actions", useUnmergedTree = true)[0].performClick()
            rule.waitForIdle()
        }

        openActions()
        val sheet10 = bounds("sheet-group-actions")
        val delete10 = bounds("group-action-delete")
        println("D_SHEET group-actions 1.0 sheet=$sheet10 delete=$delete10")
        assertEquals("sheet bottom at screen bottom", 800f, sheet10.bottom.value, 1f)
        assertTrue("delete row visible on first frame (${delete10.top.value}..${delete10.bottom.value})", delete10.top.value >= 0f && delete10.bottom.value <= 800f)
        assertTrue("delete row above bottom inset+16: gap=${sheet10.bottom.value - delete10.bottom.value}", sheet10.bottom.value - delete10.bottom.value >= 15.5f)
        assertTrue("sheet content is not half-expanded (h=${sheet10.h()})", sheet10.h() < 500f)
        assertTrue("delete label exists", rule.onAllNodesWithText(deleteLabel).fetchSemanticsNodes().isNotEmpty())
        captureDialog("d-sheet-group-actions-1.0-en")
        captureDialog("rescan-sheet-group-actions-1.0-en")
        // Centre-point hit on the delete row opens the confirm dialog.
        rule.onNodeWithTag("group-action-delete", useUnmergedTree = true).performTouchInput { down(center); up() }
        rule.waitForIdle()
        val title = rule.activity.getString(R.string.profiles_group_unsubscribe_title, "订阅组")
        rule.onNodeWithText(title).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.profiles_group_cancel)).performClick()
        rule.waitForIdle()

        scale = 2.0f
        rule.waitForIdle()
        openActions()
        val sheet20 = bounds("sheet-group-actions")
        val delete20 = bounds("group-action-delete")
        println("D_SHEET group-actions 2.0 sheet=$sheet20 delete=$delete20")
        assertEquals("2.0 sheet bottom at screen bottom", 800f, sheet20.bottom.value, 1f)
        assertTrue("2.0 delete row visible on first frame (${delete20.top.value}..${delete20.bottom.value})", delete20.top.value >= 0f && delete20.bottom.value <= 800f)
        assertTrue("2.0 delete row above bottom inset+16: gap=${sheet20.bottom.value - delete20.bottom.value}", sheet20.bottom.value - delete20.bottom.value >= 15.5f)
        captureDialog("d-sheet-group-actions-2.0-en")
        captureDialog("rescan-sheet-group-actions-2.0-en")
    }

    @Test
    fun `long capsule menu pins new group at the bottom and scrolls the group list`() {
        val f = manyGroups(20)
        var scale by mutableFloatStateOf(1f)
        render(f, scale = { scale })

        rule.onNodeWithTag("control-group").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        val sheet = bounds("sheet-capsule-menu")
        val newRow = bounds("group-menu-new")
        println("D_SHEET capsule-long 1.0 sheet=$sheet new=$newRow")
        assertTrue("long capsule sheet fills most of the screen (h=${sheet.h()})", sheet.h() > 640f)
        assertEquals("sheet bottom at screen bottom", 800f, sheet.bottom.value, 1f)
        assertTrue("new group pinned above bottom inset+16: gap=${sheet.bottom.value - newRow.bottom.value}", sheet.bottom.value - newRow.bottom.value >= 15.5f)
        assertTrue("new group fully visible (${newRow.top.value}..${newRow.bottom.value})", newRow.top.value >= 0f && newRow.bottom.value <= 800f)
        captureDialog("d-sheet-capsule-long-1.0-en")
        captureDialog("rescan-sheet-capsule-long-1.0-en")

        val middleTag = "group-menu-112"
        rule.onNodeWithTag(middleTag).performScrollTo()
        rule.waitForIdle()
        val middle = bounds(middleTag)
        val newAfter = bounds("group-menu-new")
        println("D_SHEET capsule-long scrolled middle=$middle new=$newAfter")
        assertTrue("middle group scrolled into view (${middle.top.value}..${middle.bottom.value})", middle.top.value >= sheet.top.value - 1f && middle.bottom.value <= newAfter.top.value + 1f)
        close("new group stays pinned after scroll", newRow.top.value, newAfter.top.value, 0.6f)

        // The pinned last row is reachable and opens the new-group dialog.
        // The dialog has a text field whose cursor blinks forever, so the
        // clock is paused and only two frames are advanced.
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("group-menu-new", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
        assertTrue(
            "new group dialog opened",
            rule.onAllNodesWithText(rule.activity.getString(R.string.profiles_group_new_title))
                .fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test
    fun `row menu pins delete node above the bottom inset at 1_0 and 2_0`() {
        val f = longNodeFixture()
        var scale by mutableFloatStateOf(1f)
        render(f, scale = { scale })
        val deleteLabel = rule.activity.getString(R.string.profiles_delete_node)

        fun openRowMenu() {
            rule.onNodeWithTag("node-card-1").performSemanticsAction(SemanticsActions.OnLongClick)
            rule.waitForIdle()
        }

        openRowMenu()
        val sheet10 = bounds("sheet-row-menu")
        val delete10 = bounds("row-menu-delete")
        println("D_SHEET row-menu 1.0 sheet=$sheet10 delete=$delete10")
        assertEquals("sheet bottom at screen bottom", 800f, sheet10.bottom.value, 1f)
        assertTrue("delete row visible on first frame (${delete10.top.value}..${delete10.bottom.value})", delete10.top.value >= 0f && delete10.bottom.value <= 800f)
        assertTrue("delete row above bottom inset+16: gap=${sheet10.bottom.value - delete10.bottom.value}", sheet10.bottom.value - delete10.bottom.value >= 15.5f)
        assertTrue("delete node label exists", rule.onAllNodesWithText(deleteLabel).fetchSemanticsNodes().isNotEmpty())
        captureDialog("d-sheet-row-menu-1.0-en")
        captureDialog("rescan-sheet-row-menu-1.0-en")
        rule.onNodeWithTag("row-menu-delete", useUnmergedTree = true).performTouchInput { down(center); up() }
        rule.waitForIdle()
        rule.onNodeWithText(rule.activity.getString(R.string.profiles_node_delete_title)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.profiles_group_cancel)).performClick()
        rule.waitForIdle()

        scale = 2.0f
        rule.waitForIdle()
        openRowMenu()
        val sheet20 = bounds("sheet-row-menu")
        val delete20 = bounds("row-menu-delete")
        println("D_SHEET row-menu 2.0 sheet=$sheet20 delete=$delete20")
        assertEquals("2.0 sheet bottom at screen bottom", 800f, sheet20.bottom.value, 1f)
        assertTrue("2.0 delete row visible on first frame (${delete20.top.value}..${delete20.bottom.value})", delete20.top.value >= 0f && delete20.bottom.value <= 800f)
        assertTrue("2.0 delete row above bottom inset+16: gap=${sheet20.bottom.value - delete20.bottom.value}", sheet20.bottom.value - delete20.bottom.value >= 15.5f)
        captureDialog("d-sheet-row-menu-2.0-en")
        captureDialog("rescan-sheet-row-menu-2.0-en")
    }

    @Test
    fun `group sheet opens complete and padded at 1_0 and 2_0`() {
        val f = twoGroupsPlusLoose()
        var scale by mutableFloatStateOf(1f)
        render(f, scale = { scale })

        rule.onNodeWithTag("control-group").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("group-menu-7").performClick()
        rule.waitForIdle()
        val groupSheet10 = bounds("sheet-group-menu")
        println("D_SHEET group-menu 1.0 sheet=$groupSheet10")
        assertEquals("group sheet bottom", 800f, groupSheet10.bottom.value, 1f)
        assertTrue("group sheet complete height < 500 (${groupSheet10.h()})", groupSheet10.h() < 500f)
        rule.onNodeWithText(rule.activity.getString(R.string.profiles_group_connect)).assertIsDisplayed()
        captureDialog("d-sheet-group-menu-1.0-en")

        scale = 2.0f
        rule.waitForIdle()
        val groupSheet20 = bounds("sheet-group-menu")
        println("D_SHEET group-menu 2.0 sheet=$groupSheet20")
        assertEquals("2.0 group sheet bottom", 800f, groupSheet20.bottom.value, 1f)
        assertTrue("2.0 group sheet complete height < 600 (${groupSheet20.h()})", groupSheet20.h() < 600f)
        rule.onNodeWithText(rule.activity.getString(R.string.profiles_group_connect)).assertIsDisplayed()
        captureDialog("d-sheet-group-menu-2.0-en")
    }

    @Test
    fun `filter sheet opens complete and padded at 1_0 and 2_0`() {
        val f = twoGroupsPlusLoose()
        var scale by mutableFloatStateOf(1f)
        render(f, scale = { scale })

        rule.onNodeWithTag("profiles-search-toggle", useUnmergedTree = true).performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("profiles-filter-button", useUnmergedTree = true).performClick()
        rule.waitForIdle()
        val filter10 = bounds("sheet-filter")
        println("D_SHEET filter 1.0 sheet=$filter10")
        assertEquals("filter sheet bottom", 800f, filter10.bottom.value, 1f)
        rule.onNodeWithText(rule.activity.getString(R.string.profiles_filter_clear)).assertIsDisplayed()
        captureDialog("d-sheet-filter-1.0-en")

        scale = 2.0f
        rule.waitForIdle()
        val filter20 = bounds("sheet-filter")
        println("D_SHEET filter 2.0 sheet=$filter20")
        assertEquals("2.0 filter sheet bottom", 800f, filter20.bottom.value, 1f)
        rule.onNodeWithText(rule.activity.getString(R.string.profiles_filter_clear)).assertIsDisplayed()
        captureDialog("d-sheet-filter-2.0-en")
    }
}
