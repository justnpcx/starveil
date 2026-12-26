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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.LayoutDirection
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
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/**
 * B (z45②): the compressed Nodes header and its two-container control bar.
 *
 * Geometry: left capsule hugs its group name + unit count on the 16dp start
 * margin, right segmented control hugs its two equal labels on the 16dp end
 * margin, elastic whitespace >= 12dp between, no divider. Header budget:
 * title slot bottom -> first node card top <= 96dp collapsed (<= 144dp with
 * the search field open). Menu rows 56dp, current mark, trailing actions.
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
                    LatencySample(
                        atMs = now - (5 - i) * 1_000L,
                        latencyMs = 120L + p.id * 60L,
                    )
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
            ProxyGroup(
                id = 8L,
                name = "备用组",
                mode = GroupMode.MANUAL,
                profileIds = listOf(3L),
            ),
        )
        return fixture(profiles, groups)
    }

    private fun render(
        fixture: Fixture,
        scale: () -> Float = { 1f },
        dark: () -> Boolean = { false },
        black: () -> Boolean = { false },
        rtl: Boolean = false,
        withDock: Boolean = false,
        waitTag: String = "profiles-controls",
        keyboard: Boolean = false,
        accentSink: ((Int) -> Unit)? = null,
    ) {
        val probeVm = probeViewModel(fixture.profiles)
        val actions = TopBarActionsState()
        rule.setContent {
            StarveilTheme(darkTheme = dark(), pureBlack = black()) {
                accentSink?.invoke(StarveilColors.accent.toArgb())
                val base = LocalDensity.current
                val currentInput = LocalInputModeManager.current
                CompositionLocalProvider(
                    LocalDensity provides Density(base.density, scale()),
                    LocalLayoutDirection provides
                        if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                    LocalTopBarActions provides actions,
                    LocalInputModeManager provides if (keyboard) rescanKeyboard else currentInput,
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
                            if (withDock) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(StarveilSpacing.dockHeight)
                                        .testTag("bottom-dock"),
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

    private fun captureDialog(name: String, wait: Boolean = true) {
        val dialog = ShadowDialog.getLatestDialog()
        requireNotNull(dialog) { "no dialog shown for $name" }
        if (wait) rule.waitForIdle()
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

    private fun contentBitmap(): Bitmap {
        rule.waitForIdle()
        val content = rule.activity.findViewById<View>(android.R.id.content)
        val width = content.width.takeIf { it > 0 } ?: 1080
        val height = content.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        content.draw(Canvas(bitmap))
        return bitmap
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

    /** Visual heights equal, top edges aligned, touch zones 48 and not overlapping. */
    private fun assertControlBarGeometry(label: String) {
        val groupVisual = bounds("control-group-capsule")
        val modeVisual = bounds("control-mode-capsule")
        val manualVisual = bounds("control-mode-manual-visual")
        val autoVisual = bounds("control-mode-auto-visual")
        val groupTouch = bounds("control-group")
        val manualTouch = bounds("control-mode-manual")
        val autoTouch = bounds("control-mode-auto")

        assertClose("$label capsule visual height", 40f, (groupVisual.bottom - groupVisual.top).value)
        assertClose("$label segmented visual height", 40f, (modeVisual.bottom - modeVisual.top).value)
        assertClose(
            "$label two containers same height",
            (groupVisual.bottom - groupVisual.top).value,
            (modeVisual.bottom - modeVisual.top).value,
            1f,
        )
        assertClose(
            "$label two containers top aligned",
            groupVisual.top.value,
            modeVisual.top.value,
            1f,
        )
        assertClose(
            "$label segments same width",
            (manualVisual.right - manualVisual.left).value,
            (autoVisual.right - autoVisual.left).value,
            1f,
        )
        assertClose("$label manual segment width", 0f, (manualVisual.left - modeVisual.left).value, 1f)
        assertClose("$label auto segment width", 0f, (modeVisual.right - autoVisual.right).value, 1f)
        // Joined: no gap inside the segmented capsule.
        assertTrue(
            "$label segments joined: ${(autoVisual.left - manualVisual.right).value}dp",
            abs((autoVisual.left - manualVisual.right).value) <= 1f,
        )
        // Elastic gap between the two containers >= 12dp and > the 0dp inner gap.
        val gap = (modeVisual.left - groupVisual.right).value
        assertTrue("$label container gap >= 12: $gap", gap >= 11.5f)
        assertTrue("$label container gap > inner gap", gap > 1f)

        // Touch zones: 48dp, not overlapping.
        assertClose("$label group touch height", 48f, (groupTouch.bottom - groupTouch.top).value)
        assertClose("$label manual touch height", 48f, (manualTouch.bottom - manualTouch.top).value)
        assertClose("$label auto touch height", 48f, (autoTouch.bottom - autoTouch.top).value)
        assertTrue(
            "$label group/manual touch overlap",
            groupTouch.right.value <= manualTouch.left.value + 0.5f,
        )
        assertTrue(
            "$label manual/auto touch overlap",
            manualTouch.right.value <= autoTouch.left.value + 0.5f,
        )
    }

    private fun assertNoDividerBetweenSegments(label: String) {
        val bitmap = contentBitmap()
        val density = 3f
        val modeVisual = bounds("control-mode-capsule")
        val manualVisual = bounds("control-mode-manual-visual")
        val autoVisual = bounds("control-mode-auto-visual")
        val y = ((modeVisual.top.value + 6f) * density).toInt()
        val boundary = if (manualVisual.right.value <= autoVisual.left.value + 1f) {
            (manualVisual.right.value + autoVisual.left.value) / 2f
        } else {
            (autoVisual.right.value + manualVisual.left.value) / 2f
        }
        val xStart = ((boundary - 12f).coerceAtLeast(modeVisual.left.value + 2f) * density).toInt()
        val xEnd = ((boundary + 12f).coerceAtMost(modeVisual.right.value - 2f) * density).toInt()
        val manualRef = bitmap.getPixel(
            ((manualVisual.left.value + manualVisual.right.value) / 2f * density).toInt(),
            y,
        )
        val autoRef = bitmap.getPixel(
            ((autoVisual.left.value + autoVisual.right.value) / 2f * density).toInt(),
            y,
        )
        assertTrue("$label selected and unselected fills differ", manualRef != autoRef)
        fun close(a: Int, b: Int): Boolean =
            abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)) <= 24 &&
                abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)) <= 24 &&
                abs((a and 0xFF) - (b and 0xFF)) <= 24
        var mismatchColumns = 0
        var sample = ""
        for (x in xStart..xEnd) {
            val pixel = bitmap.getPixel(x, y)
            if (!close(pixel, manualRef) && !close(pixel, autoRef)) {
                mismatchColumns++
                if (sample.length < 120) {
                    sample += "x=$x:#${Integer.toHexString(pixel)} "
                }
            }
        }
        assertTrue(
            "$label vertical line between segments ($mismatchColumns columns): $sample",
            mismatchColumns <= 1,
        )
    }

    @Test
    fun `header is 96dp to first card and three nodes stay above the dock`() {
        val f = threeSameGroup(longNames = true)
        render(f, withDock = true)
        val title = bounds("title-slot")
        val controls = bounds("profiles-controls")
        val card1 = bounds("node-card-1")
        val card2 = bounds("node-card-2")
        val card3 = bounds("node-card-3")
        val dock = bounds("bottom-dock")
        val header = bounds("profile-group-header")

        assertClose("title→controls", 20f, (controls.top - title.bottom).value)
        assertClose("control touch height", 48f, (controls.bottom - controls.top).value)
        assertClose("title→first card (B budget)", 96f, (card1.top - title.bottom).value, 2f)
        assertClose("header→card", 8f, (card1.top - header.bottom).value)
        assertClose("card→card", 8f, (card2.top - card1.bottom).value)
        assertClose("card→card", 8f, (card3.top - card2.bottom).value)
        assertTrue(
            "three cards fully above the dock: card3=${card3.bottom.value} dock=${dock.top.value}",
            card3.bottom.value <= dock.top.value,
        )
        assertTrue("card1 above dock", card1.bottom.value <= dock.top.value)
        assertTrue("card2 above dock", card2.bottom.value <= dock.top.value)

        assertControlBarGeometry("zh 1.0")
        val groupVisual = bounds("control-group-capsule")
        val modeVisual = bounds("control-mode-capsule")
        assertClose("left capsule on 16dp margin", 16f, groupVisual.left.value)
        assertClose("right segmented on 16dp end margin", 344f, modeVisual.right.value)
        assertNoDividerBetweenSegments("zh 1.0")

        // Unit count in the capsule and the group header; arrow ink box 12x12.
        assertTrue(
            "capsule count has unit",
            rule.onAllNodes(hasText("· 3 个节点"), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        val arrow = bounds("control-group-arrow")
        assertClose("arrow ink width", 12f, (arrow.right - arrow.left).value)
        assertClose("arrow ink height", 12f, (arrow.bottom - arrow.top).value)
        rule.onNodeWithContentDescription(
            rule.activity.getString(R.string.profiles_group_a11y, "全部", "3 个节点"),
        ).assertExists()
        capture("b-header-3nodes-zh-1.0-light")
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
    fun `english 1_0 fits both containers and keeps four name chars plus the full count`() {
        val f = threeSameGroup(groupName = "Subscription Group Long Name")
        f.vm.filterByGroup(7L)
        render(f)
        val groupVisual = bounds("control-group-capsule")
        val modeVisual = bounds("control-mode-capsule")
        assertClose("capsule on 16dp margin", 16f, groupVisual.left.value)
        assertClose("segmented on 16dp end margin", 344f, modeVisual.right.value)
        assertTrue(
            "gap >= 12: ${(modeVisual.left - groupVisual.right).value}",
            (modeVisual.left - groupVisual.right).value >= 11.5f,
        )
        assertControlBarGeometry("en 1.0")
        assertNoDividerBetweenSegments("en 1.0")

        val nameLayout = textLayout("control-group-name")
        val countLayout = textLayout("control-group-count")
        val visibleNameChars = nameLayout.getLineEnd(0, visibleEnd = true)
        assertTrue(
            "name keeps at least 4 visible chars ($visibleNameChars of ${nameLayout.layoutInput.text.length})",
            visibleNameChars >= 4,
        )
        assertTrue("long name is ellipsized", nameLayout.isLineEllipsized(0))
        val nameBounds = bounds("control-group-name")
        assertTrue(
            "name slot fits four chars plus ellipsis: ${(nameBounds.right - nameBounds.left).value}dp",
            (nameBounds.right - nameBounds.left).value >= 40f,
        )
        assertFalse("count is never ellipsized", countLayout.isLineEllipsized(0))
        val countBounds = bounds("control-group-count")
        val arrowBounds = bounds("control-group-arrow")
        assertTrue(
            "count and arrow inside the capsule: count=${countBounds.right.value} arrow=${arrowBounds.right.value} capsule=${groupVisual.right.value}",
            countBounds.right.value <= groupVisual.right.value - 5.5f &&
                arrowBounds.right.value <= groupVisual.right.value - 5.5f,
        )
        assertEquals("· 3 nodes", countLayout.layoutInput.text.text)
        val manualLayout = textLayout("control-mode-manual-label")
        val autoLayout = textLayout("control-mode-auto-label")
        assertFalse("Manual label full", manualLayout.isLineEllipsized(0))
        assertEquals("Manual", manualLayout.layoutInput.text.text)
        assertFalse("Auto fastest label full", autoLayout.isLineEllipsized(0))
        assertEquals("Auto fastest", autoLayout.layoutInput.text.text)
        capture("b-controls-en-1.0-long-name-light")
    }

    private fun matrix(
        locale: String,
        expectedCount: String,
        expectedManual: String,
        expectedAuto: String,
    ) {
        val f = threeSameGroup()
        var scale by mutableFloatStateOf(1f)
        var dark by mutableStateOf(false)
        var black by mutableStateOf(false)
        render(f, scale = { scale }, dark = { dark }, black = { black })
        for (value in listOf(1.0f, 1.3f, 1.5f, 2.0f)) {
            scale = value
            val label = when (value) {
                1.0f -> "1.0"
                1.3f -> "1.3"
                1.5f -> "1.5"
                else -> "2.0"
            }
            rule.waitForIdle()
            val title = bounds("title-slot")
            val card1 = bounds("node-card-1")
            val headerBudget = (card1.top - title.bottom).value
            if (value == 1.0f) {
                assertClose("$locale 1.0 header budget", 96f, headerBudget, 2f)
            } else {
                assertTrue("$locale $label header budget $headerBudget", headerBudget <= 146f)
            }
            val manualLayout = textLayout("control-mode-manual-label")
            val autoLayout = textLayout("control-mode-auto-label")
            assertEquals(expectedManual, manualLayout.layoutInput.text.text)
            assertEquals(expectedAuto, autoLayout.layoutInput.text.text)
            assertFalse("$locale $label manual label full", manualLayout.isLineEllipsized(0))
            assertFalse("$locale $label auto label full", autoLayout.isLineEllipsized(0))
            val groupVisual = bounds("control-group-capsule")
            val modeVisual = bounds("control-mode-capsule")
            assertClose("$locale $label capsule height", 40f, (groupVisual.bottom - groupVisual.top).value)
            assertClose("$locale $label segmented height", 40f, (modeVisual.bottom - modeVisual.top).value)
            assertClose(
                "$locale $label segments equal",
                (bounds("control-mode-manual-visual").right - bounds("control-mode-manual-visual").left).value,
                (bounds("control-mode-auto-visual").right - bounds("control-mode-auto-visual").left).value,
            )
            if (value == 1.0f) {
                assertTrue(
                    "$locale 1.0 not scrolling",
                    rule.onAllNodesWithTag("control-scroll", useUnmergedTree = true)
                        .fetchSemanticsNodes().isEmpty(),
                )
                assertClose("$locale 1.0 capsule left", 16f, groupVisual.left.value)
                assertClose("$locale 1.0 segmented right", 344f, modeVisual.right.value)
                assertTrue(
                    "$locale 1.0 gap >= 12",
                    (modeVisual.left - groupVisual.right).value >= 11.5f,
                )
            } else {
                assertTrue(
                    "$locale $label scrolls horizontally",
                    rule.onAllNodesWithTag("control-scroll", useUnmergedTree = true)
                        .fetchSemanticsNodes().isNotEmpty(),
                )
                val autoTouch = bounds("control-mode-auto")
                assertTrue(
                    "$locale $label selected Auto visible: ${autoTouch.left.value}..${autoTouch.right.value}",
                    autoTouch.left.value >= -0.5f && autoTouch.right.value <= 360.5f,
                )
            }
            assertTrue(
                "$locale $label capsule count has unit",
                rule.onAllNodes(hasText(expectedCount), useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty(),
            )
            for (theme in listOf("light", "dark", "black")) {
                dark = theme != "light"
                black = theme == "black"
                rule.waitForIdle()
                capture("b-controls-$locale-$label-$theme")
            }
            dark = false
            black = false
        }
    }

    @Test
    fun `zh width and theme matrix`() {
        matrix("zh", "· 3 个节点", "手动", "自动最快")
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
    fun `en width and theme matrix`() {
        matrix("en", "· 3 nodes", "Manual", "Auto fastest")
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `traditional chinese control bar labels and unit count`() {
        val f = threeSameGroup()
        render(f)
        assertEquals("手動", textLayout("control-mode-manual-label").layoutInput.text.text)
        assertEquals("自動最快", textLayout("control-mode-auto-label").layoutInput.text.text)
        assertEquals("· 3 個節點", textLayout("control-group-count").layoutInput.text.text)
        assertControlBarGeometry("zh-Hant 1.0")
        val groupVisual = bounds("control-group-capsule")
        val modeVisual = bounds("control-mode-capsule")
        assertClose("zh-Hant capsule left", 16f, groupVisual.left.value)
        assertClose("zh-Hant segmented right", 344f, modeVisual.right.value)
        capture("b-controls-zh-hant-1.0-light")
    }

    @Test
    fun `rtl mirrors the two containers and the segment order`() {
        val f = threeSameGroup()
        render(f, rtl = true)
        val groupVisual = bounds("control-group-capsule")
        val modeVisual = bounds("control-mode-capsule")
        val manualVisual = bounds("control-mode-manual-visual")
        val autoVisual = bounds("control-mode-auto-visual")
        assertClose("RTL capsule hugs start (right) margin", 344f, groupVisual.right.value)
        assertClose("RTL segmented hugs end (left) margin", 16f, modeVisual.left.value)
        assertTrue(
            "RTL gap >= 12: ${(groupVisual.left - modeVisual.right).value}",
            (groupVisual.left - modeVisual.right).value >= 11.5f,
        )
        assertTrue(
            "RTL segment order mirrors (manual right of auto)",
            manualVisual.left.value >= autoVisual.right.value - 1f,
        )
        assertClose(
            "RTL segments equal",
            (manualVisual.right - manualVisual.left).value,
            (autoVisual.right - autoVisual.left).value,
        )
        assertNoDividerBetweenSegments("RTL 1.0")
        capture("b-controls-rtl-zh-1.0-light")
    }

    @Test
    fun `manual cancels auto without changing the current node and is announced as selected`() {
        val f = threeSameGroup()
        render(f)
        // Default preference is AUTO: auto segment selected.
        rule.onNodeWithTag("control-mode-auto").assertIsSelected()
        val before = f.vm.uiState.value.selectedId
        rule.onNodeWithTag("control-mode-manual").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("control-mode-manual").assertIsSelected()
        assertEquals(NodeSelectionMode.MANUAL, runBlocking { f.preferences.nodeSelectionMode.first() })
        assertEquals("manual keeps the current node", before, f.vm.uiState.value.selectedId)
        assertEquals(before, runBlocking { f.preferences.selectedProfileId.first() })

    }

    @Test
    fun `search expands within 144 filters and cancel keeps the filter with a dot on the magnifier`() {
        val profiles = listOf(
            Profile(id = 1L, name = "Tokyo-01", type = ProfileType.VLESS, server = "a.example", port = 443, groupId = 7L, favorite = true),
            Profile(id = 2L, name = "Osaka-02", type = ProfileType.VLESS, server = "b.example", port = 443, groupId = 7L),
            Profile(id = 3L, name = "Seoul-03", type = ProfileType.VLESS, server = "c.example", port = 443, groupId = 7L),
        )
        val groups = listOf(ProxyGroup(id = 7L, name = "订阅组", mode = GroupMode.SELECTOR, profileIds = listOf(1L, 2L, 3L)))
        val f = fixture(profiles, groups)
        render(f)

        assertTrue(
            "search collapsed initially",
            rule.onAllNodesWithTag("profiles-search", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty(),
        )
        assertTrue(
            "no filter dot initially",
            rule.onAllNodesWithTag("profiles-search-filter-dot", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty(),
        )

        // Favorites filter: only the starred node, and the collapsed magnifier
        // carries a dot so the narrowing is visible.
        f.vm.filterFavorites(true)
        rule.waitForIdle()
        rule.onNodeWithTag("node-card-1").assertExists()
        assertTrue(
            "filtered-out card hidden",
            rule.onAllNodesWithTag("node-card-2").fetchSemanticsNodes().isEmpty(),
        )
        rule.onNodeWithTag("profiles-search-filter-dot", useUnmergedTree = true).assertExists()

        // Expand: search field, filter button and active dot; header <= 144dp.
        rule.onNodeWithTag("profiles-search-toggle").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("profiles-search", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("profiles-filter-button", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("profiles-filter-active-dot", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("profiles-controls").assertExists()
        val title = bounds("title-slot")
        val card1 = bounds("node-card-1")
        assertTrue(
            "expanded search header <= 144: ${(card1.top - title.bottom).value}",
            (card1.top - title.bottom).value <= 146f,
        )
        assertTrue(
            "expanded header taller than collapsed",
            (card1.top - title.bottom).value > 100f,
        )
        capture("b-search-open-zh-1.0-light")

        // Real filtering: Osaka matches the query but not the favorites filter.
        rule.onNode(hasSetTextAction()).performTextInput("Osaka")
        rule.waitForIdle()
        assertTrue(
            "query + filter has no matches",
            rule.onAllNodesWithTag("node-card-2").fetchSemanticsNodes().isEmpty() &&
                rule.onAllNodesWithTag("node-card-1").fetchSemanticsNodes().isEmpty(),
        )

        // Cancel clears the query, closes the field, keeps the filter.
        rule.onNodeWithTag("profiles-search-cancel").performClick()
        rule.waitForIdle()
        assertTrue(
            "search field closed",
            rule.onAllNodesWithTag("profiles-search", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty(),
        )
        rule.onNodeWithTag("node-card-1").assertExists()
        assertTrue(
            "favorites filter kept after cancel",
            rule.onAllNodesWithTag("node-card-2").fetchSemanticsNodes().isEmpty(),
        )
        rule.onNodeWithTag("profiles-search-filter-dot", useUnmergedTree = true).assertExists()

        // Reopen: the filter button opens the filter sheet, clear restores all.
        rule.onNodeWithTag("profiles-search-toggle").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("profiles-filter-button", useUnmergedTree = true).performClick()
        rule.waitForIdle()
        rule.onNodeWithText("筛选").assertExists()
        rule.onNodeWithText("清除筛选").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("node-card-2").assertExists()
    }

    @Test
    fun `capsule menu lists groups with 56dp rows current mark and trailing actions`() {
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
        // Exactly one current mark, on the All row (initial filter).
        rule.onAllNodesWithTag("group-menu-current", useUnmergedTree = true).assertCountEquals(1)
        val mark = bounds("group-menu-current")
        val allRow = bounds("group-menu-all")
        assertTrue("current mark inside All row", mark.left.value >= allRow.left.value - 1f && mark.right.value <= allRow.right.value + 1f)
        // Unit counts in every row.
        for (text in listOf("· 4 个节点", "· 2 个节点", "· 1 个节点")) {
            assertTrue(
                "menu count $text",
                rule.onAllNodes(hasText(text), useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty(),
            )
        }
        // Trailing actions on the two real groups only; All and No group have none.
        rule.onAllNodesWithTag("group-menu-actions", useUnmergedTree = true).assertCountEquals(2)
        // New group is the last row.
        val newRow = rule.onNodeWithText("新建分组").getUnclippedBoundsInRoot()
        assertTrue(
            "new group at the bottom: ${newRow.top.value} vs ${bounds("group-menu-ungrouped").bottom.value}",
            newRow.top.value >= bounds("group-menu-ungrouped").bottom.value - 1f,
        )
        captureDialog("b-capsule-menu-zh-1.0-light")

        // Non-current group actions: rename/delete without switching the filter.
        rule.onAllNodesWithTag("group-menu-actions", useUnmergedTree = true)[1].performClick()
        rule.waitForIdle()
        rule.onNodeWithText("重命名").assertExists()
        rule.onNodeWithText("删除").assertExists()
        assertTrue(
            "folder has no refresh action",
            rule.onAllNodesWithText("刷新订阅").fetchSemanticsNodes().isEmpty(),
        )
        assertEquals(NodeFilter.All, f.vm.uiState.value.filter)

        // Subscription group actions include refresh, rename, delete.
        rule.onNodeWithTag("control-group").performClick()
        rule.waitForIdle()
        rule.onAllNodesWithTag("group-menu-actions", useUnmergedTree = true)[0].performClick()
        rule.waitForIdle()
        rule.onNodeWithText("刷新订阅").assertExists()
        rule.onNodeWithText("重命名").assertExists()
        rule.onNodeWithText("删除").assertExists()
        // Rename opens the dialog (assert the window without Compose idle:
        // the OutlinedTextField in AlertDialog never idles under Robolectric).
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("重命名").performClick()
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
        assertNotNull(ShadowDialog.getLatestDialog())
    }

    @Test
    fun `group row opens that group sheet with modes and connect - delete current lands on no group and manual`() {
        val f = twoGroupsPlusLoose()
        render(f)
        // All -> open menu -> tap the subscription group row: switches filter
        // and opens its sheet.
        rule.onNodeWithTag("control-group").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("group-menu-7").performClick()
        rule.waitForIdle()
        assertTrue(
            "group sheet shows the group name",
            rule.onAllNodesWithText("订阅组").fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            "group sheet shows the unit count",
            rule.onAllNodesWithText("2 个节点").fetchSemanticsNodes().isNotEmpty(),
        )
        rule.onNodeWithText("文件夹").assertExists()
        rule.onNodeWithText("手动选择").assertExists()
        rule.onNodeWithText("最快").assertExists()
        rule.onNodeWithText("通过该分组连接").assertExists()
        captureDialog("b-group-sheet-zh-1.0-light")
        // Mode chip applies immediately.
        rule.onNodeWithText("最快").performClick()
        rule.waitForIdle()
        assertEquals(GroupMode.URL_TEST, f.groups.upserted?.mode)
        // Connect through the group.
        rule.onNodeWithText("通过该分组连接").performClick()
        rule.waitForIdle()
        assertEquals(7L, runBlocking { f.preferences.selectedGroupId.first() })
        // Capsule now shows the selected group with its count.
        assertEquals(NodeFilter.Group(7L), f.vm.uiState.value.filter)
        rule.onNodeWithContentDescription(
            rule.activity.getString(R.string.profiles_group_a11y, "订阅组", "2 个节点"),
        ).assertExists()

        // Delete the current group via its row trailing actions -> lands on
        // No group and returns the mode to manual.
        rule.onNodeWithTag("control-group").performClick()
        rule.waitForIdle()
        rule.onAllNodesWithTag("group-menu-actions", useUnmergedTree = true)[0].performClick()
        rule.waitForIdle()
        rule.onNodeWithText("删除").performClick()
        rule.waitForIdle()
        captureDialog("b-delete-confirm-zh-1.0-light")
        rule.onNodeWithText("删除").performClick()
        rule.waitForIdle()
        assertEquals(NodeFilter.Ungrouped, f.vm.uiState.value.filter)
        assertEquals(NodeSelectionMode.MANUAL, runBlocking { f.preferences.nodeSelectionMode.first() })
        assertTrue(
            "capsule announces the No group count",
            rule.onAllNodesWithContentDescription(
                rule.activity.getString(R.string.profiles_group_a11y, "不分组", "1 个节点"),
            ).fetchSemanticsNodes().isNotEmpty(),
        )
        rule.onNodeWithTag("control-mode-manual").assertIsSelected()
        rule.onNodeWithTag("node-card-4").assertExists()
        assertTrue(
            "group nodes hidden under No group",
            rule.onAllNodesWithTag("node-card-1").fetchSemanticsNodes().isEmpty(),
        )
        capture("b-delete-current-landing-zh-1.0-light")
    }

    @Test
    fun `new group entry exists in the capsule menu`() {
        val f = twoGroupsPlusLoose()
        render(f)
        rule.onNodeWithTag("control-group").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("新建分组").assertExists()
        rule.onNodeWithText("新建分组").performClick()
        // The dialog opens; assert the window without waiting for Compose
        // idle (the OutlinedTextField in AlertDialog never idles under
        // Robolectric).
        rule.mainClock.autoAdvance = false
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
        assertNotNull(ShadowDialog.getLatestDialog())
    }

    // ---- rescan (1.0.15 final-HEAD sweep) ---------------------------------

    private val rescanKeyboard = object : InputModeManager {
        override val inputMode: InputMode get() = InputMode.Keyboard
        override fun requestInputMode(inputMode: InputMode): Boolean = true
    }

    private fun rescanIsAccent(argb: Int, accent: Int): Boolean {
        val dr = abs(((argb shr 16) and 0xFF) - ((accent shr 16) and 0xFF))
        val dg = abs(((argb shr 8) and 0xFF) - ((accent shr 8) and 0xFF))
        val db = abs((argb and 0xFF) - (accent and 0xFF))
        return dr + dg + db <= 60
    }

    private fun rescanRingPixels(bitmap: Bitmap, tag: String, accent: Int): Int {
        val b = rule.onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val density = rule.density.density
        val left = (b.left.value * density).toInt()
        val right = (b.right.value * density).toInt()
        val top = (b.top.value * density).toInt()
        val bottom = (b.bottom.value * density).toInt()
        val strip = (2 * density).toInt().coerceAtLeast(2)
        var hits = 0
        for (y in top until minOf(top + strip, bitmap.height)) {
            for (x in left until minOf(right, bitmap.width)) {
                if (rescanIsAccent(bitmap.getPixel(x, y), accent)) hits++
            }
        }
        for (y in maxOf(bottom - strip, 0) until minOf(bottom, bitmap.height)) {
            for (x in left until minOf(right, bitmap.width)) {
                if (rescanIsAccent(bitmap.getPixel(x, y), accent)) hits++
            }
        }
        return hits
    }

    private fun rescanMatrix(
        locale: String,
        expectedCount: String,
        expectedManual: String,
        expectedAuto: String,
        f: Fixture,
        longName: Boolean = false,
    ) {
        var scale by mutableFloatStateOf(1f)
        var dark by mutableStateOf(false)
        var black by mutableStateOf(false)
        render(f, scale = { scale }, dark = { dark }, black = { black })
        for (value in listOf(1.0f, 1.3f, 1.5f, 2.0f)) {
            scale = value
            rule.waitForIdle()
            val label = when (value) {
                1.0f -> "1.0"
                1.3f -> "1.3"
                1.5f -> "1.5"
                else -> "2.0"
            }
            val manualLayout = textLayout("control-mode-manual-label")
            val autoLayout = textLayout("control-mode-auto-label")
            assertEquals(expectedManual, manualLayout.layoutInput.text.text)
            assertEquals(expectedAuto, autoLayout.layoutInput.text.text)
            assertFalse("$locale $label manual full", manualLayout.isLineEllipsized(0))
            assertFalse("$locale $label auto full", autoLayout.isLineEllipsized(0))
            val countLayout = textLayout("control-group-count")
            assertEquals(expectedCount, countLayout.layoutInput.text.text)
            assertFalse("$locale $label count full", countLayout.isLineEllipsized(0))
            val groupVisual = bounds("control-group-capsule")
            val modeVisual = bounds("control-mode-capsule")
            assertClose("$locale $label capsule height", 40f, (groupVisual.bottom - groupVisual.top).value)
            assertClose("$locale $label segmented height", 40f, (modeVisual.bottom - modeVisual.top).value)
            assertClose(
                "$locale $label segments equal",
                (bounds("control-mode-manual-visual").right - bounds("control-mode-manual-visual").left).value,
                (bounds("control-mode-auto-visual").right - bounds("control-mode-auto-visual").left).value,
            )
            val arrow = bounds("control-group-arrow")
            assertClose("$locale $label arrow width 12", 12f, (arrow.right - arrow.left).value, 0.5f)
            assertClose("$locale $label arrow height 12", 12f, (arrow.bottom - arrow.top).value, 0.5f)
            if (value == 1.0f) {
                assertTrue(
                    "$locale 1.0 not scrolling",
                    rule.onAllNodesWithTag("control-scroll", useUnmergedTree = true)
                        .fetchSemanticsNodes().isEmpty(),
                )
                assertClose("$locale 1.0 capsule left", 16f, groupVisual.left.value)
                assertClose("$locale 1.0 segmented right", 344f, modeVisual.right.value)
                assertTrue(
                    "$locale 1.0 gap >= 12",
                    (modeVisual.left - groupVisual.right).value >= 11.5f,
                )
                assertControlBarGeometry("rescan $locale 1.0")
                assertNoDividerBetweenSegments("rescan $locale 1.0")
                if (longName) {
                    val nameLayout = textLayout("control-group-name")
                    val visible = nameLayout.getLineEnd(0, visibleEnd = true)
                    assertTrue("$locale 1.0 name keeps >=4 chars ($visible)", visible >= 4)
                    assertTrue("$locale 1.0 long name ellipsized", nameLayout.isLineEllipsized(0))
                }
            } else {
                assertTrue(
                    "$locale $label scrolls horizontally",
                    rule.onAllNodesWithTag("control-scroll", useUnmergedTree = true)
                        .fetchSemanticsNodes().isNotEmpty(),
                )
                val autoTouch = bounds("control-mode-auto")
                assertTrue(
                    "$locale $label selected Auto visible: ${autoTouch.left.value}..${autoTouch.right.value}",
                    autoTouch.left.value >= -0.5f && autoTouch.right.value <= 360.5f,
                )
            }
            for (theme in listOf("light", "dark", "black")) {
                dark = theme != "light"
                black = theme == "black"
                rule.waitForIdle()
                capture("rescan-controls-$locale-$label-$theme")
            }
            dark = false
            black = false
        }
    }

    @Test
    fun `rescan zh control bar matrix`() {
        rescanMatrix(
            locale = "zh",
            expectedCount = "· 3 个节点",
            expectedManual = "手动",
            expectedAuto = "自动最快",
            f = threeSameGroup(),
        )
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
    fun `rescan en control bar matrix`() {
        val f = threeSameGroup(groupName = "Subscription Group Long Name")
        f.vm.filterByGroup(7L)
        rescanMatrix(
            locale = "en",
            expectedCount = "· 3 nodes",
            expectedManual = "Manual",
            expectedAuto = "Auto fastest",
            f = f,
            longName = true,
        )
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `rescan zh-Hant control bar matrix`() {
        val f = threeSameGroup(groupName = "訂閱組")
        f.vm.filterByGroup(7L)
        rescanMatrix(
            locale = "zh-hant",
            expectedCount = "· 3 個節點",
            expectedManual = "手動",
            expectedAuto = "自動最快",
            f = f,
        )
    }

    @Test
    fun `rescan control bar exposes roles selectable group a11y and focus ring`() {
        val f = threeSameGroup()
        var accentArgb by mutableIntStateOf(0)
        render(f, keyboard = true, accentSink = { accentArgb = it })
        rule.onNodeWithContentDescription(
            rule.activity.getString(R.string.profiles_group_a11y, "全部", "3 个节点"),
        ).assertExists()
        rule.onNodeWithTag("control-mode-manual")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        rule.onNodeWithTag("control-mode-auto")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        rule.onNodeWithTag("control-mode-auto").assertIsSelected()
        rule.onNodeWithTag("control-mode-manual").assertIsNotSelected()
        assertTrue(
            "mode row is a selectable group",
            rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        val accent = accentArgb
        assertTrue("accent captured", accent != 0)
        val before = contentBitmap()
        val beforeHits = rescanRingPixels(before, "control-group", accent)
        assertTrue("no ring before focus (hits=$beforeHits)", beforeHits == 0)
        rule.onNodeWithTag("control-group").performSemanticsAction(SemanticsActions.RequestFocus)
        rule.waitForIdle()
        val focused = contentBitmap()
        val hits = rescanRingPixels(focused, "control-group", accent)
        assertTrue("focused capsule draws accent ring (hits=$hits)", hits > 10)
        File(outDir, "rescan-controls-focus-1.0-zh.png").outputStream().use {
            focused.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        rule.onNodeWithTag("control-mode-manual").performSemanticsAction(SemanticsActions.RequestFocus)
        rule.waitForIdle()
        val segmentFocused = contentBitmap()
        val segHits = rescanRingPixels(segmentFocused, "control-mode-manual", accent)
        assertTrue("focused segment draws accent ring (hits=$segHits)", segHits > 10)
        assertTrue("capsule ring cleared", rescanRingPixels(segmentFocused, "control-group", accent) == 0)
    }
}
