package com.justnpcx.starveil.core.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.theme.StarveilType
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** E3: group header, entry row and segmented subline at large font scales. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class E3TypographyCaptureTest {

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
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun `group heading row is an 18dp title slot at 1_0 and grows with the caption`() {
        var scale by mutableStateOf(1f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(StarveilColors.bg),
                    ) {
                        StarveilGroupHeading(
                            name = "Appearance",
                            countText = "",
                            a11y = "Appearance",
                            modifier = Modifier.testTag("group-header"),
                        )
                        StarveilGroupHeading(
                            name = "节点",
                            countText = "",
                            a11y = "节点",
                            modifier = Modifier.testTag("group-header-plain"),
                        )
                        StarveilEntryRow(
                            title = "已配置规则",
                            value = "128",
                            subtitle = "包括预设、规则包、站点锁定和自建规则",
                            onClick = {},
                            modifier = Modifier.testTag("entry-row"),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = StarveilSpacing.pageMargin)
                                .background(StarveilColors.card),
                        ) {
                            Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
                                SegmentedSubline(
                                    segments = listOf(
                                        SublineSegment(
                                            text = "Any Wi-Fi",
                                            style = StarveilType.rowSub,
                                            color = StarveilColors.ink2,
                                            role = SublineRole.SHORT,
                                        ),
                                        SublineSegment(
                                            text = "Global proxy",
                                            style = StarveilType.rowSub,
                                            color = StarveilColors.ink2,
                                            role = SublineRole.PRIMARY,
                                        ),
                                        SublineSegment(
                                            text = "Tokyo-01-Reality",
                                            style = StarveilType.rowSub,
                                            color = StarveilColors.ink2,
                                            role = SublineRole.TARGET,
                                        ),
                                    ),
                                    modifier = Modifier.testTag("subline"),
                                )
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        val header = rule.onNodeWithTag("group-header").getUnclippedBoundsInRoot()
        // F4/G1: the heading's own row is the 18dp 13/18 line box at 1.0.
        assertEquals(18f, (header.bottom - header.top).value, 0.5f)
        capture("e3-group-header-entryrow-1.0")
        scale = 1.3f
        rule.waitForIdle()
        val header13 = rule.onNodeWithTag("group-header").getUnclippedBoundsInRoot()
        // At 1.3 the line box grows with the scaled caption (~1.2x, API 34 nonlinear font scale).
        assertEquals(21.7f, (header13.bottom - header13.top).value, 0.8f)
        capture("e3-group-header-entryrow-1.3")
        scale = 2f
        rule.waitForIdle()
        val header20 = rule.onNodeWithTag("group-header").getUnclippedBoundsInRoot()
        assertTrue(
            "header grows with the caption at 2.0",
            (header20.bottom - header20.top).value > 18f,
        )
        capture("e3-group-header-entryrow-2.0")
    }
}
