package com.justnpcx.starveil.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.R
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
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
 * A1 (P1-1): every HubRow subtitle (6 rows) and the About row subtitle (1)
 * is whole at 1.0/1.3/1.5; at 2.0 subtitles are capped at four lines (About
 * keeps its two) and overflow ends in an ellipsis rather than clipping.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HubRowReadabilityTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.14-a-20261225").apply { mkdirs() }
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

    private fun layoutOf(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.first()
    }

    private data class HubCopy(
        val key: String,
        val title: String,
        val subtitle: String,
        val about: Boolean,
    )

    private fun copies(): List<HubCopy> = listOf(
        HubCopy("diagnostics", rule.activity.getString(R.string.hub_diagnostics_title), rule.activity.getString(R.string.hub_diagnostics_sub), false),
        HubCopy("connections", rule.activity.getString(R.string.hub_connections_title), rule.activity.getString(R.string.hub_connections_sub), false),
        HubCopy("logs", rule.activity.getString(R.string.nav_logs), rule.activity.getString(R.string.hub_logs_sub), false),
        HubCopy("export", rule.activity.getString(R.string.hub_export_title), rule.activity.getString(R.string.hub_export_sub), false),
        HubCopy("settings", rule.activity.getString(R.string.nav_settings), rule.activity.getString(R.string.hub_settings_sub), false),
        HubCopy("scenes", rule.activity.getString(R.string.nav_scenes), rule.activity.getString(R.string.hub_scenes_sub), false),
        HubCopy("about", rule.activity.getString(R.string.nav_about), rule.activity.getString(R.string.hub_about_sub), true),
    )

    private fun assertWhole(text: String, maxLines: Int) {
        val layout = layoutOf(text)
        assertTrue("$text lines ${layout.lineCount} <= $maxLines", layout.lineCount in 1..maxLines)
        assertFalse("$text must not overflow height", layout.didOverflowHeight)
        assertEquals("$text laid out whole", text.length, layout.getLineEnd(layout.lineCount - 1))
        for (line in 0 until layout.lineCount) {
            assertFalse("$text line $line ellipsized", layout.isLineEllipsized(line))
        }
    }

    private fun assertCapped(text: String, maxLines: Int) {
        val layout = layoutOf(text)
        assertTrue("$text lines ${layout.lineCount} <= $maxLines", layout.lineCount in 1..maxLines)
        val overflow = layout.didOverflowHeight || layout.isLineEllipsized(layout.lineCount - 1)
        if (overflow) {
            assertTrue("$text must end in an ellipsis, not clip silently", layout.isLineEllipsized(layout.lineCount - 1))
        } else {
            assertEquals("$text laid out whole", text.length, layout.getLineEnd(layout.lineCount - 1))
        }
    }

    @Test
    fun `hub subtitles whole at 1_0 1_3 1_5 and capped with ellipsis at 2_0`() {
        var scale by mutableFloatStateOf(1.0f)
        val list = copies()
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(horizontal = StarveilSpacing.pageMargin, vertical = StarveilSpacing.md),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .testTag("hub-list"),
                        ) {
                            StarveilCard(modifier = Modifier.fillMaxWidth()) {
                                list.filter { !it.about }.forEachIndexed { index, row ->
                                    if (index > 0) StarveilDivider(startInset = StarveilSpacing.cardInset)
                                    HubRow(
                                        icon = if (row.key == "export") StarveilIcons.External else StarveilIcons.Activity,
                                        title = row.title,
                                        subtitle = row.subtitle,
                                        onClick = {},
                                    )
                                }
                            }
                            StarveilCard(modifier = Modifier.fillMaxWidth()) {
                                val about = list.first { it.about }
                                HubAboutRow(
                                    title = about.title,
                                    subtitle = about.subtitle,
                                    onClick = {},
                                )
                            }
                        }
                    }
                }
            }
        }
        listOf(1.0f, 1.3f, 1.5f).forEach { s ->
            scale = s
            rule.waitForIdle()
            list.forEach { row ->
                assertWhole(row.title, 2)
                assertWhole(row.subtitle, if (row.about) 2 else 4)
            }
            capture("more-hub-${String.format(Locale.US, "%.1f", s)}-en-ltr-light")
        }
        scale = 2.0f
        rule.waitForIdle()
        list.forEach { row ->
            assertCapped(row.title, 2)
            assertCapped(row.subtitle, if (row.about) 2 else 4)
        }
        capture("more-hub-top-2.0-en-ltr-light")
        rule.onNodeWithTag("hub-list").performScrollToNode(hasText(list.last().title))
        rule.waitForIdle()
        capture("more-hub-bottom-2.0-en-ltr-light")
        // The About row's subtitle must still use its second line when needed.
        val about = list.last()
        val aboutRow = rule.onNodeWithText(about.title).getUnclippedBoundsInRoot()
        val aboutSub = rule.onNodeWithText(about.subtitle, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("About subtitle sits below its title", aboutSub.top >= aboutRow.top)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `zh Hans hub subtitles stay whole at 1_0`() {
        var scale by mutableFloatStateOf(1.0f)
        val list = copies()
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(horizontal = StarveilSpacing.pageMargin, vertical = StarveilSpacing.md),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                            StarveilCard(modifier = Modifier.fillMaxWidth()) {
                                list.filter { !it.about }.forEachIndexed { index, row ->
                                    if (index > 0) StarveilDivider(startInset = StarveilSpacing.cardInset)
                                    HubRow(
                                        icon = StarveilIcons.Activity,
                                        title = row.title,
                                        subtitle = row.subtitle,
                                        onClick = {},
                                    )
                                }
                            }
                            StarveilCard(modifier = Modifier.fillMaxWidth()) {
                                val about = list.first { it.about }
                                HubAboutRow(
                                    title = about.title,
                                    subtitle = about.subtitle,
                                    onClick = {},
                                )
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        list.forEach { row ->
            assertWhole(row.title, 2)
            assertWhole(row.subtitle, if (row.about) 2 else 4)
        }
        capture("more-hub-1.0-zh-Hans-ltr-light")
    }
}
