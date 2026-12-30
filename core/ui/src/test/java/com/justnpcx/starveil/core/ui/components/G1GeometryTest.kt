package com.justnpcx.starveil.core.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.util.focusRing
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * z71 G1: the unified geometry table.
 *
 * Card 20, dialog 20, sheet top 28, button capsule 52 (primary and secondary
 * the same height), search capsule 44 with the shared field fill, list row
 * 60 min-height, focus ring 2dp accent outset 2dp with the container corner,
 * value text 16sp, check badge 20 with a 1.5 stroke, and the one B1 chevron.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class G1GeometryTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.22-g-20261229").apply { mkdirs() }
    }

    private val keyboardMode = object : InputModeManager {
        override val inputMode: InputMode get() = InputMode.Keyboard
        override fun requestInputMode(inputMode: InputMode): Boolean = true
    }

    private fun draw(): Bitmap {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    private fun capture(name: String) {
        rule.waitForIdle()
        val bitmap = draw()
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun px(dp: Float, density: Float): Int = (dp * density).toInt()

    private fun near(actual: Int, expected: Int, tolerance: Int = 14): Boolean {
        val dr = abs(((actual shr 16) and 0xFF) - ((expected shr 16) and 0xFF))
        val dg = abs(((actual shr 8) and 0xFF) - ((expected shr 8) and 0xFF))
        val db = abs((actual and 0xFF) - (expected and 0xFF))
        return dr + dg + db <= tolerance
    }

    @Test
    fun `g1 tokens carry the unified geometry table`() {
        assertEquals(RoundedCornerShape(20.dp), StarveilShapes.card)
        assertEquals(RoundedCornerShape(20.dp), StarveilShapes.block)
        assertEquals(RoundedCornerShape(20.dp), StarveilShapes.tile)
        assertEquals(RoundedCornerShape(20.dp), StarveilShapes.sshCard)
        assertEquals(RoundedCornerShape(20.dp), StarveilShapes.dialog)
        assertEquals(RoundedCornerShape(20.dp), StarveilShapes.sshDialog)
        assertEquals(
            RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            StarveilShapes.sheet,
        )
        assertEquals(RoundedCornerShape(percent = 50), StarveilShapes.search)
        assertEquals(RoundedCornerShape(percent = 50), StarveilShapes.sshSearch)
        assertEquals(RoundedCornerShape(percent = 50), StarveilShapes.sshButton)
        assertEquals(52f, StarveilSpacing.buttonHeight.value, 0.01f)
        assertEquals(44f, StarveilSpacing.searchFieldHeight.value, 0.01f)
        assertEquals(60f, StarveilSpacing.sshRowMinHeight.value, 0.01f)
        assertEquals(2f, StarveilSpacing.focusRingStroke.value, 0.01f)
        assertEquals(2f, StarveilSpacing.focusRingOutset.value, 0.01f)
        assertEquals(20f, StarveilSpacing.focusRingRadiusCard.value, 0.01f)
        assertEquals(20f, StarveilSpacing.checkBadgeSize.value, 0.01f)
        assertEquals(20f, StarveilSpacing.themeCheckBed.value, 0.01f)
        assertEquals(1.5f, StarveilSpacing.strokeMid.value, 0.01f)
        assertEquals(18f, StarveilSpacing.chevronInline.value, 0.01f)
        assertEquals(20f, StarveilSpacing.chevronRowEnd.value, 0.01f)
    }

    @Test
    fun `card button and search field render their G1 geometry`() {
        var bgArgb by mutableIntStateOf(0)
        var cardArgb by mutableIntStateOf(0)
        var fieldArgb by mutableIntStateOf(0)
        var accentStrongArgb by mutableIntStateOf(0)
        var segArgb by mutableIntStateOf(0)
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                bgArgb = StarveilColors.bg.toArgb()
                cardArgb = StarveilColors.card.toArgb()
                fieldArgb = StarveilColors.fieldBg.toArgb()
                accentStrongArgb = StarveilColors.accentStrong.toArgb()
                segArgb = StarveilColors.segBg.toArgb()
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg)
                        .padding(StarveilSpacing.pageMargin),
                ) {
                    StarveilCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp)
                            .testTag("g1-card"),
                    ) {}
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    Row {
                        StarveilButton(
                            text = "确认",
                            onClick = {},
                            confirm = true,
                            modifier = Modifier.testTag("g1-button-primary"),
                        )
                        Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                        StarveilButton(
                            text = "取消",
                            onClick = {},
                            secondary = true,
                            modifier = Modifier.testTag("g1-button-secondary"),
                        )
                    }
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    StarveilSearchField(
                        value = "",
                        onValueChange = {},
                        placeholder = "搜索",
                        modifier = Modifier.testTag("g1-search"),
                    )
                }
            }
        }
        rule.waitForIdle()
        val bitmap = draw()
        val d = rule.density.density

        val card = rule.onNodeWithTag("g1-card").getUnclippedBoundsInRoot()
        val cardLeft = px(card.left.value, d)
        val cardTop = px(card.top.value, d)
        assertTrue(
            "card corner is clipped at 20dp",
            near(bitmap.getPixel(cardLeft + px(1f, d), cardTop + px(1f, d)), bgArgb),
        )
        assertTrue(
            "card face fills inside the corner",
            near(bitmap.getPixel(cardLeft + px(10f, d), cardTop + px(10f, d)), cardArgb),
        )

        val primary = rule.onNodeWithTag("g1-button-primary").getUnclippedBoundsInRoot()
        val secondary = rule.onNodeWithTag("g1-button-secondary").getUnclippedBoundsInRoot()
        assertEquals(52f, (primary.bottom - primary.top).value, 1f)
        assertEquals(52f, (secondary.bottom - secondary.top).value, 1f)
        val pLeft = px(primary.left.value, d)
        val pTop = px(primary.top.value, d)
        val pMid = px((primary.top.value + primary.bottom.value) / 2f, d)
        assertTrue(
            "primary capsule corner is not filled",
            near(bitmap.getPixel(pLeft + px(1f, d), pTop + px(1f, d)), bgArgb),
        )
        assertTrue(
            "primary button uses the accentStrong fill",
            near(bitmap.getPixel(pLeft + px(2f, d), pMid), accentStrongArgb),
        )
        val sLeft = px(secondary.left.value, d)
        val sMid = px((secondary.top.value + secondary.bottom.value) / 2f, d)
        assertTrue(
            "secondary button uses the segBg fill",
            near(bitmap.getPixel(sLeft + px(2f, d), sMid), segArgb),
        )

        val search = rule.onNodeWithTag("g1-search").getUnclippedBoundsInRoot()
        assertEquals(44f, (search.bottom - search.top).value, 1f)
        val qLeft = px(search.left.value, d)
        val qTop = px(search.top.value, d)
        val qMid = px((search.top.value + search.bottom.value) / 2f, d)
        assertTrue(
            "search capsule corner is not filled",
            near(bitmap.getPixel(qLeft + px(1f, d), qTop + px(1f, d)), bgArgb),
        )
        assertTrue(
            "search field uses the shared fieldBg fill",
            near(bitmap.getPixel(qLeft + px(4f, d), qMid), fieldArgb),
        )
        capture("g1-core-controls-1.0-zh-Hans-ltr-light")
    }

    @Test
    fun `focus ring sits 2dp outside the container with its corner radius`() {
        var accentArgb by mutableIntStateOf(0)
        var bgArgb by mutableIntStateOf(0)
        rule.setContent {
            CompositionLocalProvider(LocalInputModeManager provides keyboardMode) {
                StarveilTheme(darkTheme = false) {
                    accentArgb = StarveilColors.accent.toArgb()
                    bgArgb = StarveilColors.bg.toArgb()
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg),
                    ) {
                        Spacer(
                            modifier = Modifier
                                .offset(40.dp, 40.dp)
                                .size(120.dp, 60.dp)
                                .focusRing(StarveilSpacing.focusRingRadiusCard, StarveilColors.accent)
                                .clickable(role = Role.Button, onClick = {})
                                .testTag("g1-focus"),
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("g1-focus", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.RequestFocus)
        rule.waitForIdle()
        val bitmap = draw()
        val d = rule.density.density
        val b = rule.onNodeWithTag("g1-focus", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val left = px(b.left.value, d)
        val top = px(b.top.value, d)
        val midY = px((b.top.value + b.bottom.value) / 2f, d)
        assertTrue(
            "ring is drawn 1dp outside the left edge",
            near(bitmap.getPixel(left - px(1f, d), midY), accentArgb),
        )
        assertTrue(
            "ring does not reach 3dp outside",
            near(bitmap.getPixel(left - px(3f, d), midY), bgArgb),
        )
        assertTrue(
            "ring is outside the container, not inside",
            !near(bitmap.getPixel(left + px(2f, d), midY), accentArgb, tolerance = 60),
        )
        assertTrue(
            "rounded ring does not paint the square corner",
            near(bitmap.getPixel(left - px(1f, d), top - px(1f, d)), bgArgb),
        )
        var accentHits = 0
        for (x in (left - px(4f, d))..(left + px(1f, d))) {
            if (near(bitmap.getPixel(x, midY), accentArgb, tolerance = 60)) accentHits++
        }
        val twoDp = (2f * d).toInt()
        assertTrue(
            "ring stroke is 2dp (hits=$accentHits, expected around $twoDp)",
            accentHits in (twoDp - 2)..(twoDp + 2),
        )
    }

    @Test
    fun `check badge chevron and value styles follow the G1 numbers`() {
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg)
                        .padding(StarveilSpacing.pageMargin),
                ) {
                    StarveilSelectedBadge(modifier = Modifier.testTag("g1-badge"))
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    InlineChevron(
                        size = StarveilSpacing.chevronRowEnd,
                        direction = ChevronDirection.Right,
                        modifier = Modifier.testTag("g1-chevron"),
                    )
                }
            }
        }
        rule.waitForIdle()
        val badge = rule.onNodeWithTag("g1-badge").getUnclippedBoundsInRoot()
        assertEquals(20f, (badge.right - badge.left).value, 0.5f)
        assertEquals(20f, (badge.bottom - badge.top).value, 0.5f)
        val chevron = rule.onNodeWithTag("g1-chevron").getUnclippedBoundsInRoot()
        assertEquals(20f, (chevron.right - chevron.left).value, 0.5f)
        assertEquals(20f, (chevron.bottom - chevron.top).value, 0.5f)
        // The Check mark is a 1.5-stroke line icon (the switch/check glyph).
        val checkPath = StarveilIcons.Check.root[0] as androidx.compose.ui.graphics.vector.VectorPath
        assertEquals(1.5f, checkPath.strokeLineWidth, 0.01f)
        capture("g1-core-badge-chevron-1.0-zh-Hans-ltr-light")
    }

    @Test
    fun `core controls keep their G1 geometry at font scale 2`() {
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, 2f)) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(StarveilSpacing.pageMargin),
                    ) {
                        StarveilCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(100.dp)
                                .testTag("g1-card-2x"),
                        ) {}
                        Spacer(modifier = Modifier.height(StarveilSpacing.md))
                        StarveilButton(
                            text = "确认",
                            onClick = {},
                            confirm = true,
                            modifier = Modifier.testTag("g1-button-2x"),
                        )
                        Spacer(modifier = Modifier.height(StarveilSpacing.md))
                        StarveilSearchField(
                            value = "",
                            onValueChange = {},
                            placeholder = "搜索",
                            modifier = Modifier.testTag("g1-search-2x"),
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val button = rule.onNodeWithTag("g1-button-2x").getUnclippedBoundsInRoot()
        assertTrue(
            "button never shrinks below 52dp at 2.0",
            (button.bottom - button.top).value >= 51f,
        )
        val search = rule.onNodeWithTag("g1-search-2x").getUnclippedBoundsInRoot()
        assertEquals(44f, (search.bottom - search.top).value, 1f)
        capture("g1-core-controls-2.0-zh-Hans-ltr-light")
    }
}
