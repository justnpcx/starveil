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
        File(root, "docs/recordings/1.0.12-e-2026-12-24").apply { mkdirs() }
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
    fun `group header is exactly 46dp at fontScale 1 and grows with the caption`() {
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
                        StarveilGroupHeader(
                            text = "Appearance",
                            actionLabel = "Add",
                            onAction = {},
                            modifier = Modifier.testTag("group-header"),
                        )
                        StarveilGroupHeader(
                            text = "节点",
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
        assertEquals(46f, (header.bottom - header.top).value, 0.5f)
        capture("e3-group-header-entryrow-1.0")
        scale = 1.3f
        capture("e3-group-header-entryrow-1.3")
        scale = 2f
        capture("e3-group-header-entryrow-2.0")
    }
}
