package com.justnpcx.starveil.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.components.StarveilIconAction
import com.justnpcx.starveil.core.ui.components.StarveilPillAction
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.R
import com.justnpcx.starveil.feature.logs.R as LogsR
import com.justnpcx.starveil.feature.profiles.R as ProfilesR
import com.justnpcx.starveil.feature.rules.R as RulesR
import com.justnpcx.starveil.feature.settings.R as SettingsR
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * B2 (R-03): at fontScale >= 1.5 the page title gets the whole row (two lines
 * allowed) and the top-bar actions move to a fixed row under it; 1.0/1.3 keep
 * the single-row bar. Covers every page that registers LocalTopBarActions:
 * Logs, Connections, DNS log (pill actions) and Nodes, Your rules, Site locks
 * (non-pill icon actions).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StarveilTopBarTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.13-b-2026-12-24").apply { mkdirs() }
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
            rule.activity.getString(SettingsR.string.dns_log_export),
            null,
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

    private fun titleLayout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithTag("topbar-title")
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.first()
    }

    @Test
    fun `large font title is whole and actions sit below while small font keeps one row`() {
        var scale by mutableFloatStateOf(1.0f)
        var fixtureIndex by mutableIntStateOf(0)
        var clicked by mutableIntStateOf(0)
        val list = fixtures()
        rule.setContent {
            val base = LocalDensity.current
            val fixture = list[fixtureIndex]
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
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
                                            onClick = { clicked++ },
                                        )
                                    }
                                }
                                fixture.iconDescription != null -> {
                                    {
                                        StarveilIconAction(
                                            icon = StarveilIcons.Add,
                                            contentDescription = fixture.iconDescription,
                                            onClick = { clicked++ },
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
        list.forEachIndexed { index, fixture ->
            fixtureIndex = index
            // 1.0 and 1.3: one row, action vertically shares the title row.
            listOf(1.0f, 1.3f).forEach { s ->
                scale = s
                rule.waitForIdle()
                val title = rule.onNodeWithTag("topbar-title").getUnclippedBoundsInRoot()
                val action = if (fixture.pill != null) {
                    rule.onNodeWithText(fixture.pill).getUnclippedBoundsInRoot()
                } else {
                    rule.onNodeWithContentDescription(fixture.iconDescription!!).getUnclippedBoundsInRoot()
                }
                assertTrue(
                    "${fixture.key} $s action must share the title row",
                    action.top < title.bottom && action.bottom > title.top,
                )
                capture("b2-topbar-${fixture.key}-${String.format(Locale.US, "%.1f", s)}")
            }
            // 1.5 and 2.0: title whole (<= 2 lines, no ellipsis), action below.
            listOf(1.5f, 2.0f).forEach { s ->
                scale = s
                rule.waitForIdle()
                val root = rule.onRoot().getUnclippedBoundsInRoot()
                val title = rule.onNodeWithTag("topbar-title").getUnclippedBoundsInRoot()
                val layout = titleLayout()
                assertTrue(
                    "${fixture.key} title at $s must fit in <= 2 lines",
                    layout.lineCount in 1..2,
                )
                assertEquals(
                    "${fixture.key} title at $s laid out whole",
                    fixture.title.length,
                    layout.getLineEnd(layout.lineCount - 1),
                )
                for (line in 0 until layout.lineCount) {
                    assertFalse(
                        "${fixture.key} title at $s line $line ellipsized",
                        layout.isLineEllipsized(line),
                    )
                }
                assertTrue(
                    "${fixture.key} title at $s on screen: $title vs $root",
                    title.left >= root.left && title.right <= root.right,
                )
                val actionNode = if (fixture.pill != null) {
                    rule.onNodeWithText(fixture.pill).assertIsDisplayed()
                } else {
                    rule.onNodeWithContentDescription(fixture.iconDescription!!).assertIsDisplayed()
                }
                val action = actionNode.getUnclippedBoundsInRoot()
                assertTrue(
                    "${fixture.key} action at $s must sit below the title: action=$action title=$title",
                    action.top.value >= title.bottom.value - 0.5f,
                )
                assertTrue(
                    "${fixture.key} action at $s must stay on screen: $action vs $root",
                    action.left >= root.left && action.right <= root.right,
                )
                // The action is still clickable and not clipped.
                val before = clicked
                actionNode.performClick()
                rule.waitForIdle()
                assertEquals("${fixture.key} action at $s clickable", before + 1, clicked)
                if (fixture.pill != null) {
                    val labelResults = mutableListOf<TextLayoutResult>()
                    rule.onNodeWithText(fixture.pill, useUnmergedTree = true)
                        .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(labelResults) }
                    val labelLayout = labelResults.first()
                    assertEquals(
                        "${fixture.key} pill label whole at $s",
                        fixture.pill.length,
                        labelLayout.getLineEnd(0),
                    )
                    assertFalse(
                        "${fixture.key} pill label not clipped at $s",
                        labelLayout.isLineEllipsized(0),
                    )
                }
                capture("b2-topbar-${fixture.key}-${String.format(Locale.US, "%.1f", s)}")
            }
        }
    }
}
