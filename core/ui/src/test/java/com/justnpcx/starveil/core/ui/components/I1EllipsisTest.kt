package com.justnpcx.starveil.core.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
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
 * z71 I1/I2: long names stay one line with a tail ellipsis and pinned trailing
 * elements; address-like text keeps both ends with a middle ellipsis; button
 * text containers grow instead of clipping half a glyph at fontScale 2.0.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class I1EllipsisTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val root: File by lazy {
        File(System.getProperty("starveil.rootDir") ?: error("starveil.rootDir is not set"))
    }

    private val outDir: File by lazy {
        File(root, "docs/recordings/1.0.22-i-20261229").apply { mkdirs() }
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

    private fun textLayout(tag: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithTag(tag, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.first()
    }

    private val scaleState = mutableStateOf(1f)

    private fun show(
        scale: Float = 1f,
        dark: Boolean = false,
        black: Boolean = false,
        rtl: Boolean = false,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) {
        scaleState.value = scale
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = dark, pureBlack = black) {
                CompositionLocalProvider(
                    LocalDensity provides Density(base.density, scaleState.value),
                    LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(StarveilSpacing.pageMargin),
                    ) {
                        content()
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun setScale(scale: Float) {
        scaleState.value = scale
        rule.waitForIdle()
    }

    @Test
    fun `group heading keeps long name on one line with tail ellipsis and pinned count and menu`() {
        show {
            Column(modifier = Modifier.fillMaxWidth()) {
                StarveilGroupHeading(
                    name = "订阅分组-超长名称用于验证单行省略与尾部元素",
                    countText = "12 个节点",
                    a11y = "订阅分组-超长名称用于验证单行省略与尾部元素 12 个节点",
                    menuDescription = "分组操作",
                    onMenu = {},
                    modifier = Modifier.testTag("i1-heading"),
                )
            }
        }
        val name = textLayout("group-name")
        assertEquals("group name is one line", 1, name.lineCount)
        assertTrue("group name shows a tail ellipsis", name.isLineEllipsized(0))
        assertFalse("count is never ellipsized", textLayout("group-count").isLineEllipsized(0))
        rule.onNodeWithContentDescription("分组操作", useUnmergedTree = true).assertExists()
        val heading = rule.onNodeWithTag("i1-heading").getUnclippedBoundsInRoot()
        assertEquals(
            "heading keeps its 1.0 line box",
            18.67f,
            (heading.bottom - heading.top).value,
            1f,
        )
        capture("i1-group-heading-1.0-zh-Hans-ltr-light-inkblue")

        setScale(2f)
        val name20 = textLayout("group-name")
        assertEquals("2.0 group name stays one line", 1, name20.lineCount)
        assertTrue("2.0 group name ellipsized", name20.isLineEllipsized(0))
        val heading20 = rule.onNodeWithTag("i1-heading").getUnclippedBoundsInRoot()
        assertTrue(
            "2.0 heading grows with its line box",
            (heading20.bottom - heading20.top).value >= 18f,
        )
        capture("i1-group-heading-2.0-zh-Hans-ltr-light-inkblue")
    }

    @Test
    fun `middle ellipsis keeps both ends of an address and exposes the full text to a11y`() {
        val address = "very-long-edge-host.internal.example.com:8443"
        show {
            Box(modifier = Modifier.width(150.dp)) {
                MiddleEllipsisText(
                    text = address,
                    style = com.justnpcx.starveil.core.ui.theme.StarveilType.rowTitle,
                    color = StarveilColors.ink,
                    modifier = Modifier.fillMaxWidth().testTag("i1-middle"),
                    textTestTag = "i1-middle-text",
                )
            }
        }
        val shown = textLayout("i1-middle-text")
        val text = shown.layoutInput.text.text
        assertTrue("address keeps a middle ellipsis: $text", text.contains("…"))
        assertTrue("address keeps its head: $text", text.startsWith("very-"))
        assertTrue("address keeps its tail: $text", text.endsWith("8443"))
        rule.onNodeWithContentDescription(address, useUnmergedTree = true).assertExists()
        capture("i1-middle-ellipsis-1.0-zh-Hans-ltr-light-inkblue")
    }

    @Test
    fun `button grows at font scale 2_0 instead of clipping half a glyph`() {
        show(scale = 1f) {
            StarveilButton(
                text = "保存并应用",
                onClick = {},
                modifier = Modifier.testTag("i2-button"),
            )
        }
        val normal = rule.onNodeWithTag("i2-button").getUnclippedBoundsInRoot()
        assertEquals(52f, (normal.bottom - normal.top).value, 1f)

        var previous = (normal.bottom - normal.top).value
        listOf(1.3f, 1.5f, 2f).forEach { scale ->
            setScale(scale)
            val box = rule.onNodeWithTag("i2-button").getUnclippedBoundsInRoot()
            val height = (box.bottom - box.top).value
            assertTrue(
                "button height at $scale stays at least 52dp and never shrinks: $height",
                height >= 51.5f && height >= previous - 0.6f,
            )
            previous = height
            val labelResults = mutableListOf<TextLayoutResult>()
            rule.onNodeWithText("保存并应用", useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(labelResults) }
            val label = labelResults.first()
            assertEquals("button label stays one line at $scale", 1, label.lineCount)
            val density = rule.activity.resources.displayMetrics.density
            assertTrue(
                "button box holds the whole label line at $scale",
                height >= label.size.height / density - 1f,
            )
        }
        assertTrue("button grows at 2.0: $previous", previous > 52f)
        capture("i2-button-2.0-zh-Hans-ltr-light-inkblue")
    }

    @Test
    fun `fixed height text containers use heightIn min in main sources`() {
        val files = listOf("app/src/main", "core/ui/src/main", "feature").flatMap { relRoot ->
            File(root, relRoot).walkTopDown()
                .filter { it.isFile && it.extension == "kt" && it.path.replace('\\', '/').contains("/src/main/") }
                .toList()
        }
        val forbidden = listOf(
            ".height(StarveilSpacing.buttonHeight)",
            ".height(StarveilSpacing.searchFieldHeight)",
            ".height(StarveilSpacing.controlRowHeight)",
            ".height(TerminalDimens.toolHeight)",
        )
        val hits = mutableListOf<String>()
        files.forEach { file ->
            val text = file.readText()
            forbidden.forEach { needle ->
                if (text.contains(needle)) hits += "${file.relativeTo(root)}: $needle"
            }
        }
        assertTrue("fixed height text containers must be heightIn(min): $hits", hits.isEmpty())
        assertTrue(
            "button min height token stays 52dp",
            StarveilSpacing.buttonHeight == 52.dp,
        )
    }
}
