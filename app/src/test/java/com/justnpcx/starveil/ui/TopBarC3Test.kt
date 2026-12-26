package com.justnpcx.starveil.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.R
import com.justnpcx.starveil.core.kernel.LogStream
import com.justnpcx.starveil.core.model.AppLogLevel
import com.justnpcx.starveil.core.model.AppLogLine
import com.justnpcx.starveil.core.ui.components.LocalTopBarActions
import com.justnpcx.starveil.core.ui.components.StarveilIconAction
import com.justnpcx.starveil.core.ui.components.StarveilPillAction
import com.justnpcx.starveil.core.ui.components.TopBarActionsState
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.logs.LogsScreen
import com.justnpcx.starveil.feature.logs.LogsViewModel
import com.justnpcx.starveil.feature.logs.R as LogsR
import com.justnpcx.starveil.feature.profiles.R as ProfilesR
import com.justnpcx.starveil.feature.rules.R as RulesR
import com.justnpcx.starveil.feature.settings.R as SettingsR
import java.io.File
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * C3: top-bar actions' end edge sits on the content column's page margin
 * (16dp, mirrored to the trailing side in RTL). Covers the logs page bounds
 * (copy pill / search field / ERROR chip) and every LocalTopBarActions page
 * fixture, including the large-font fixed action row.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TopBarC3Test {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.14-c-20261225").apply { mkdirs() }
    }

    private val margin: Float get() = StarveilSpacing.pageMargin.value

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

    private fun assertNear(message: String, expected: Float, actual: Float) {
        assertEquals(message, expected, actual, 1.0f)
    }

    @Test
    fun `logs page copy pill, search field and chips share the page margin end line`() {
        val lines = listOf(
            AppLogLine(AppLogLevel.INFO, "kernel", "kernel started", 2_000L, seq = 2L),
            AppLogLine(AppLogLevel.ERROR, "sing-box", "proxy handshake failed", 4_000L, seq = 4L),
        )
        val viewModel = LogsViewModel(
            object : LogStream {
                override val lines = flowOf(lines)
            },
        )
        var scale by mutableFloatStateOf(1.0f)
        var rtl by mutableStateOf(false)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(
                    LocalDensity provides Density(base.density, scale),
                    LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                ) {
                    val actions = remember { TopBarActionsState() }
                    CompositionLocalProvider(LocalTopBarActions provides actions) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(StarveilColors.bg),
                        ) {
                            StarveilTopBar(
                                title = rule.activity.getString(R.string.nav_logs),
                                topLevelTitle = false,
                                showBack = true,
                                onBack = {},
                                actions = actions.content,
                            )
                            LogsScreen(viewModel = viewModel)
                        }
                    }
                }
            }
        }
        val copy = rule.activity.getString(LogsR.string.logs_copy)
        val back = rule.activity.getString(R.string.nav_back)

        // en 1.0 LTR: copy pill / search field / ERROR chip share the end line.
        rule.waitForIdle()
        val root = rule.onRoot().getUnclippedBoundsInRoot()
        val copyBounds = rule.onNode(hasText(copy) and hasClickAction()).getUnclippedBoundsInRoot()
        val searchBounds = rule.onNodeWithTag("logs-search").getUnclippedBoundsInRoot()
        val errorBounds = rule.onNodeWithTag("log-chip-ERROR").getUnclippedBoundsInRoot()
        assertNear("1.0 copy pill end", root.right.value - margin, copyBounds.right.value)
        assertNear("1.0 search field end", root.right.value - margin, searchBounds.right.value)
        assertNear("1.0 ERROR chip end", root.right.value - margin, errorBounds.right.value)
        assertNear("search field width", 328f, (searchBounds.right - searchBounds.left).value)
        // Title left edge and back arrow unchanged.
        val titleBounds = rule.onNodeWithTag("topbar-title").getUnclippedBoundsInRoot()
        val backBounds = rule.onNodeWithContentDescription(back).getUnclippedBoundsInRoot()
        assertNear("1.0 title left unchanged", 56f, titleBounds.left.value)
        assertNear("back arrow left unchanged", StarveilSpacing.xs.value, backBounds.left.value)
        assertNear("back arrow width", 48f, (backBounds.right - backBounds.left).value)
        capture("c3-logs-1.0-en-ltr-light")

        // en 2.0 LTR: copy pill and search field share the end line; the chip
        // row scrolls horizontally with the page margin as viewport padding.
        scale = 2.0f
        rule.waitForIdle()
        val root20 = rule.onRoot().getUnclippedBoundsInRoot()
        val copy20 = rule.onNode(hasText(copy) and hasClickAction()).getUnclippedBoundsInRoot()
        val search20 = rule.onNodeWithTag("logs-search").getUnclippedBoundsInRoot()
        assertNear("2.0 copy pill end", root20.right.value - margin, copy20.right.value)
        assertNear("2.0 search field end", root20.right.value - margin, search20.right.value)
        val row = rule.onNodeWithTag("logs-chips-row").getUnclippedBoundsInRoot()
        assertNear("2.0 chip viewport spans the screen", root20.right.value, row.right.value)
        val firstChip = rule.onNodeWithTag("log-chip-all").getUnclippedBoundsInRoot()
        assertNear("2.0 chip viewport start padding", root20.left.value + margin, firstChip.left.value)
        rule.onNodeWithTag("logs-chips-row").performScrollToIndex(4)
        rule.waitForIdle()
        val error20 = rule.onNodeWithTag("log-chip-ERROR").getUnclippedBoundsInRoot()
        assertTrue(
            "2.0 scrolled ERROR chip stays inside the viewport end margin: $error20 vs $root20",
            error20.right.value <= root20.right.value - margin + 1f,
        )
        capture("c3-logs-2.0-en-ltr-light")

        // en 1.0 RTL: trailing side is the left edge, mirrored.
        scale = 1.0f
        rtl = true
        rule.waitForIdle()
        val rootRtl = rule.onRoot().getUnclippedBoundsInRoot()
        val copyRtl = rule.onNode(hasText(copy) and hasClickAction()).getUnclippedBoundsInRoot()
        val searchRtl = rule.onNodeWithTag("logs-search").getUnclippedBoundsInRoot()
        val errorRtl = rule.onNodeWithTag("log-chip-ERROR").getUnclippedBoundsInRoot()
        assertNear("RTL copy pill trailing end", rootRtl.left.value + margin, copyRtl.left.value)
        assertNear("RTL search field trailing end", rootRtl.left.value + margin, searchRtl.left.value)
        assertNear("RTL ERROR chip trailing end", rootRtl.left.value + margin, errorRtl.left.value)
        val backRtl = rule.onNodeWithContentDescription(back).getUnclippedBoundsInRoot()
        assertNear("RTL back arrow at trailing right", rootRtl.right.value - StarveilSpacing.xs.value, backRtl.right.value)
        capture("c3-logs-1.0-en-rtl-light")
    }

    private data class BarFixture(
        val key: String,
        val title: String,
        val pill: String?,
        val iconDescription: String?,
    )

    private fun fixtures(): List<BarFixture> = listOf(
        BarFixture("logs", rule.activity.getString(R.string.nav_logs), rule.activity.getString(LogsR.string.logs_copy), null),
        BarFixture(
            "connections",
            rule.activity.getString(R.string.nav_connections),
            rule.activity.getString(SettingsR.string.connections_close_all),
            null,
        ),
        BarFixture(
            "dnslog",
            rule.activity.getString(R.string.nav_dns_log),
            null,
            rule.activity.getString(SettingsR.string.dns_log_more),
        ),
        BarFixture(
            "nodes",
            rule.activity.getString(R.string.nav_nodes),
            null,
            rule.activity.getString(ProfilesR.string.profiles_add_or_import),
        ),
        BarFixture(
            "custom",
            rule.activity.getString(R.string.nav_rules_custom),
            null,
            rule.activity.getString(RulesR.string.rules_add),
        ),
        BarFixture(
            "sitelocks",
            rule.activity.getString(R.string.nav_rules_site_locks),
            null,
            rule.activity.getString(RulesR.string.site_lock_add),
        ),
    )

    @Test
    fun `every topbar actions page aligns its end edge at 1_0 1_5 and rtl`() {
        var scale by mutableFloatStateOf(1.0f)
        var rtl by mutableStateOf(false)
        var fixtureIndex by mutableIntStateOf(0)
        val list = fixtures()
        rule.setContent {
            val base = LocalDensity.current
            val fixture = list[fixtureIndex]
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(
                    LocalDensity provides Density(base.density, scale),
                    LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg),
                    ) {
                        StarveilTopBar(
                            title = fixture.title,
                            topLevelTitle = false,
                            showBack = true,
                            onBack = {},
                            actions = when {
                                fixture.pill != null -> {
                                    {
                                        StarveilPillAction(
                                            text = fixture.pill,
                                            onClick = {},
                                        )
                                    }
                                }
                                fixture.iconDescription != null -> {
                                    {
                                        StarveilIconAction(
                                            icon = StarveilIcons.Add,
                                            contentDescription = fixture.iconDescription,
                                            onClick = {},
                                        )
                                    }
                                }
                                else -> null
                            },
                        )
                    }
                }
            }
        }
        val back = rule.activity.getString(R.string.nav_back)
        list.forEachIndexed { index, fixture ->
            fixtureIndex = index
            listOf(1.0f, 1.5f).forEach { s ->
                scale = s
                rtl = false
                rule.waitForIdle()
                val root = rule.onRoot().getUnclippedBoundsInRoot()
                val action = if (fixture.pill != null) {
                    rule.onNode(hasText(fixture.pill) and hasClickAction()).getUnclippedBoundsInRoot()
                } else {
                    rule.onNodeWithContentDescription(fixture.iconDescription!!).getUnclippedBoundsInRoot()
                }
                assertNear(
                    "${fixture.key} at $s action end",
                    root.right.value - margin,
                    action.right.value,
                )
                if (fixture.iconDescription != null) {
                    assertNear(
                        "${fixture.key} at $s icon container width",
                        48f,
                        (action.right - action.left).value,
                    )
                }
                val title = rule.onNodeWithTag("topbar-title").getUnclippedBoundsInRoot()
                assertNear("${fixture.key} at $s title left unchanged", 56f, title.left.value)
                val backBounds = rule.onNodeWithContentDescription(back).getUnclippedBoundsInRoot()
                assertNear("${fixture.key} at $s back arrow unchanged", StarveilSpacing.xs.value, backBounds.left.value)
                capture("c3-topbar-${fixture.key}-${if (s == 1.0f) "1.0" else "1.5"}-en-ltr-light")
            }
            // RTL one档: trailing side is the left edge.
            scale = 1.0f
            rtl = true
            rule.waitForIdle()
            val rootRtl = rule.onRoot().getUnclippedBoundsInRoot()
            val actionRtl = if (fixture.pill != null) {
                rule.onNode(hasText(fixture.pill) and hasClickAction()).getUnclippedBoundsInRoot()
            } else {
                rule.onNodeWithContentDescription(fixture.iconDescription!!).getUnclippedBoundsInRoot()
            }
            assertNear(
                "${fixture.key} RTL action trailing edge",
                rootRtl.left.value + margin,
                actionRtl.left.value,
            )
            if (fixture.key == "logs" || fixture.key == "nodes") {
                capture("c3-topbar-${fixture.key}-1.0-en-rtl-light")
            }
        }
    }

    @Test
    fun `node page two-icon fixture aligns both icons and keeps the full title`() {
        val title = rule.activity.getString(R.string.nav_nodes)
        val add = rule.activity.getString(ProfilesR.string.profiles_add_or_import)
        val testAll = rule.activity.getString(ProfilesR.string.profiles_test_all)
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg),
                ) {
                    StarveilTopBar(
                        title = title,
                        topLevelTitle = false,
                        showBack = true,
                        onBack = {},
                        actions = {
                            StarveilIconAction(
                                icon = StarveilIcons.Add,
                                contentDescription = add,
                                onClick = {},
                            )
                            StarveilIconAction(
                                icon = StarveilIcons.Check,
                                contentDescription = testAll,
                                onClick = {},
                            )
                        },
                    )
                }
            }
        }
        rule.waitForIdle()
        val root = rule.onRoot().getUnclippedBoundsInRoot()
        val titleNode = rule.onNodeWithTag("topbar-title").getUnclippedBoundsInRoot()
        val addBounds = rule.onNodeWithContentDescription(add).getUnclippedBoundsInRoot()
        val testBounds = rule.onNodeWithContentDescription(testAll).getUnclippedBoundsInRoot()
        assertNear("rightmost icon end at page margin", root.right.value - margin, testBounds.right.value)
        assertNear("first icon width 48dp", 48f, (addBounds.right - addBounds.left).value)
        assertNear("second icon width 48dp", 48f, (testBounds.right - testBounds.left).value)
        assertTrue(
            "two icons sit side by side without overlap: add=$addBounds test=$testBounds",
            addBounds.right.value <= testBounds.left.value + 1f,
        )
        assertNear("title left unchanged with two icons", 56f, titleNode.left.value)
        val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        rule.onNodeWithTag("topbar-title")
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { it(results) }
        val layout = results.first()
        assertEquals("title full text", title.length, layout.getLineEnd(layout.lineCount - 1))
        assertTrue("title not ellipsized", !layout.isLineEllipsized(layout.lineCount - 1))
        assertTrue(
            "title does not run under the two icons: title=$titleNode add=$addBounds",
            titleNode.right.value <= addBounds.left.value + 1f,
        )
        capture("c3-topbar-nodes-two-icons-1.0-en-ltr-light")
    }
}
