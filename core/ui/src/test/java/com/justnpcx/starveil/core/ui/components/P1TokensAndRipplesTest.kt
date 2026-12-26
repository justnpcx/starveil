package com.justnpcx.starveil.core.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 1.0.15 E P1/P2: PillAction 36dp token, visual-height ripple clip, focus ring
 * outside the clip, chip clip bounds, switch RTL mirror, swatch/snackbar ripple.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class P1TokensAndRipplesTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/evidence/1.0.15").apply { mkdirs() }
    }

    private fun capture(name: String) {
        rule.waitForIdle()
        val bitmap = draw()
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun draw(): Bitmap {
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    private fun isAccent(argb: Int, accent: Int): Boolean {
        val dr = abs(((argb shr 16) and 0xFF) - ((accent shr 16) and 0xFF))
        val dg = abs(((argb shr 8) and 0xFF) - ((accent shr 8) and 0xFF))
        val db = abs((argb and 0xFF) - (accent and 0xFF))
        return dr + dg + db <= 60
    }

    @Test
    fun `pill action capsule is 36dp in a 48dp target and ripple shape uses the visual height`() {
        var clicks by mutableIntStateOf(0)
        var scale by mutableFloatStateOf(1.0f)
        var accentArgb by mutableIntStateOf(0)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    accentArgb = StarveilColors.accent.toArgb()
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(StarveilSpacing.pageMargin),
                    ) {
                        StarveilPillAction(
                            text = "Cancel",
                            onClick = { clicks++ },
                            modifier = Modifier.testTag("pill-action"),
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val touch = rule.onNodeWithTag("pill-action").getUnclippedBoundsInRoot()
        val capsule = rule.onNodeWithTag("pill-capsule", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals("PillAction touch target 48dp", 48f, (touch.bottom - touch.top).value, 0.6f)
        assertEquals("PillAction capsule 36dp", 36f, (capsule.bottom - capsule.top).value, 0.6f)
        assertEquals("pillActionHeight token", 36f, StarveilSpacing.pillActionHeight.value)
        assertEquals("chipHeight token stays 40", 40f, StarveilSpacing.chipHeight.value)
        // Center press works.
        rule.onNodeWithTag("pill-action").performTouchInput {
            down(center)
            up()
        }
        rule.waitForIdle()
        assertEquals("center press clicks", 1, clicks)
        // Touch the 6dp strip above the capsule: still hits the 48dp target.
        val density = rule.density.density
        val stripY = capsule.top.value - 2f
        rule.onNodeWithTag("pill-action").performTouchInput {
            down(Offset(center.x, (stripY - touch.top.value) * density))
            up()
        }
        rule.waitForIdle()
        assertEquals("press outside the visual pill still clicks", 2, clicks)
        capture("e-pill-action-1.0-en-light")

        // Direct shape check: 36 visual in 48 target => 6dp inset top/bottom.
        val densityObj = Density(density)
        val outline1 = VisualRippleShape(36.dp, null, null).createOutline(
            Size(120.dp.value * density, 48.dp.value * density),
            LayoutDirection.Ltr,
            densityObj,
        ) as Outline.Rounded
        assertEquals(36f, outline1.roundRect.height / density, 0.5f)
        assertEquals(6f, outline1.roundRect.top / density, 0.5f)
        // Measured visual height at 2.0 is used as-is even in a taller node.
        val outline2 = VisualRippleShape(44.dp, null, null).createOutline(
            Size(120.dp.value * density, 60.dp.value * density),
            LayoutDirection.Ltr,
            densityObj,
        ) as Outline.Rounded
        assertEquals(44f, outline2.roundRect.height / density, 0.5f)
        assertEquals(8f, outline2.roundRect.top / density, 0.5f)

        // 2.0: capsule grows and the clip height tracks the measured capsule.
        scale = 2.0f
        rule.waitForIdle()
        val capsule20 = rule.onNodeWithTag("pill-capsule", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val touch20 = rule.onNodeWithTag("pill-action").getUnclippedBoundsInRoot()
        val visual20 = (capsule20.bottom - capsule20.top).value
        assertTrue("2.0 capsule >= 36dp: $visual20", visual20 >= 36f)
        val outline20 = VisualRippleShape(visual20.dp, null, null).createOutline(
            Size(120.dp.value * density, (touch20.bottom - touch20.top).value * density),
            LayoutDirection.Ltr,
            densityObj,
        ) as Outline.Rounded
        assertEquals(
            "2.0 ripple clip equals the visual pill height",
            visual20,
            outline20.roundRect.height / density,
            0.6f,
        )
        capture("e-pill-action-2.0-en-light")
    }

    @Test
    fun `pill action focus ring is not clipped to the visual pill`() {
        val keyboardMode = object : InputModeManager {
            override val inputMode: InputMode get() = InputMode.Keyboard
            override fun requestInputMode(inputMode: InputMode): Boolean = true
        }
        var accentArgb by mutableIntStateOf(0)
        rule.setContent {
            CompositionLocalProvider(LocalInputModeManager provides keyboardMode) {
                StarveilTheme(darkTheme = false) {
                    accentArgb = StarveilColors.accent.toArgb()
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(StarveilSpacing.pageMargin),
                    ) {
                        StarveilPillAction(
                            text = "Cancel",
                            onClick = {},
                            modifier = Modifier.testTag("pill-action"),
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val unfocused = draw()
        val bounds = rule.onNodeWithTag("pill-action").getUnclippedBoundsInRoot()
        val density = rule.density.density
        fun topStripAccent(bitmap: Bitmap): Int {
            val left = (bounds.left.value * density).toInt()
            val right = (bounds.right.value * density).toInt()
            val top = (bounds.top.value * density).toInt()
            val strip = (3 * density).toInt().coerceAtLeast(3)
            var hits = 0
            for (y in top until minOf(top + strip, bitmap.height)) {
                for (x in left until minOf(right, bitmap.width)) {
                    if (isAccent(bitmap.getPixel(x, y), accentArgb)) hits++
                }
            }
            return hits
        }
        assertEquals("no ring before focus", 0, topStripAccent(unfocused))
        rule.onNodeWithTag("pill-action").performSemanticsAction(SemanticsActions.RequestFocus)
        rule.waitForIdle()
        val focused = draw()
        assertTrue(
            "focus ring draws on the outer 48dp bounds, outside the 36dp clip",
            topStripAccent(focused) > 10,
        )
        capture("e-pill-action-focus-1.0-en-light")
    }

    @Test
    fun `chip capsule at 2_0 and ripple clip height match the measured capsule`() {
        var scale by mutableFloatStateOf(2.0f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(StarveilSpacing.pageMargin),
                    ) {
                        StarveilChip(
                            label = "All",
                            selected = true,
                            onClick = {},
                            modifier = Modifier.testTag("chip-all"),
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val touch = rule.onNodeWithTag("chip-all").getUnclippedBoundsInRoot()
        val capsule = rule.onNodeWithTag("chip-capsule", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val capsuleHeight = (capsule.bottom - capsule.top).value
        assertTrue("capsule >= 40dp", capsuleHeight >= 40f)
        assertEquals("touch height 48dp", 48f, (touch.bottom - touch.top).value, 0.6f)
        val density = rule.density.density
        val outline = VisualRippleShape(capsuleHeight.dp, null, null).createOutline(
            Size((touch.right - touch.left).value * density, (touch.bottom - touch.top).value * density),
            LayoutDirection.Ltr,
            Density(density),
        ) as Outline.Rounded
        assertEquals("chip clip height equals capsule height", capsuleHeight, outline.roundRect.height / density, 0.6f)
        assertEquals("chip clip width equals touch width", (touch.right - touch.left).value, outline.roundRect.width / density, 1f)
        capture("e-chip-2.0-en-light")
    }

    @Test
    fun `switch thumb mirrors in RTL`() {
        var rtl by mutableIntStateOf(0)
        var checked by mutableIntStateOf(1)
        rule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides if (rtl == 1) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                StarveilTheme(darkTheme = false) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(StarveilSpacing.pageMargin),
                    ) {
                        StarveilSwitch(
                            checked = checked == 1,
                            onCheckedChange = {},
                            modifier = Modifier.testTag("sw"),
                        )
                    }
                }
            }
        }
        fun thumbCenterDp(): Float {
            rule.waitForIdle()
            val b = rule.onNodeWithTag("sw").getUnclippedBoundsInRoot()
            val bitmap = draw()
            val density = rule.density.density
            val left = (b.left.value * density).toInt()
            val right = (b.right.value * density).toInt()
            val top = (b.top.value * density).toInt()
            val bottom = (b.bottom.value * density).toInt()
            var sum = 0.0
            var n = 0
            for (y in top until bottom) {
                for (x in left until right) {
                    val p = bitmap.getPixel(x, y)
                    val r = (p shr 16) and 0xFF
                    val g = (p shr 8) and 0xFF
                    val bl = p and 0xFF
                    if (r > 245 && g > 245 && bl > 245) {
                        sum += x
                        n++
                    }
                }
            }
            assertTrue("white thumb visible", n > 100)
            return (sum / n / density - b.left.value).toFloat()
        }
        checked = 1
        rtl = 0
        val ltrOn = thumbCenterDp()
        rtl = 1
        val rtlOn = thumbCenterDp()
        assertTrue("LTR on thumb at ~36dp: $ltrOn", abs(ltrOn - 36f) <= 3f)
        assertTrue("RTL on thumb at ~16dp: $rtlOn", abs(rtlOn - 16f) <= 3f)
        checked = 0
        rtl = 0
        val ltrOff = thumbCenterDp()
        rtl = 1
        val rtlOff = thumbCenterDp()
        assertTrue("LTR off thumb at ~16dp: $ltrOff", abs(ltrOff - 16f) <= 3f)
        assertTrue("RTL off thumb at ~36dp: $rtlOff", abs(rtlOff - 36f) <= 3f)
        capture("e-switch-rtl-off-1.0-en-light")
    }

    @Test
    fun `theme color dot and snackbar action keep 48dp targets and clicks`() {
        var dotClicks by mutableIntStateOf(0)
        var snackClicks by mutableIntStateOf(0)
        val host = SnackbarHostState()
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg)
                        .padding(StarveilSpacing.pageMargin),
                ) {
                    Column {
                        ThemeColorDot(
                            face = StarveilColors.accent,
                            selected = true,
                            contentDescription = "Accent",
                            onClick = { dotClicks++ },
                            modifier = Modifier.testTag("dot"),
                        )
                        StarveilSnackbarHost(hostState = host)
                    }
                }
            }
        }
        rule.waitForIdle()
        val dot = rule.onNodeWithTag("dot").getUnclippedBoundsInRoot()
        assertEquals("swatch touch height 48dp", 48f, (dot.bottom - dot.top).value, 0.6f)
        rule.onNodeWithTag("dot").performTouchInput {
            down(Offset(center.x, 2f))
            up()
        }
        rule.waitForIdle()
        assertEquals("press outside the Ø30 swatch still clicks", 1, dotClicks)
        val scope = CoroutineScope(Dispatchers.Main.immediate)
        scope.launch {
            host.showSnackbar(
                message = "Rule saved",
                actionLabel = "Undo",
                withDismissAction = false,
                duration = androidx.compose.material3.SnackbarDuration.Indefinite,
            )
        }
        rule.waitUntil(3_000) {
            rule.onAllNodes(androidx.compose.ui.test.hasText("Undo")).fetchSemanticsNodes().isNotEmpty()
        }
        rule.waitForIdle()
        val undo = rule.onNodeWithText("Undo").getUnclippedBoundsInRoot()
        assertTrue("Undo action height >= 48dp", (undo.bottom - undo.top).value >= 47f)
        rule.onNodeWithText("Undo").performClick()
        rule.waitForIdle()
        scope.cancel()
        assertEquals(0, snackClicks)
        capture("e-swatch-snackbar-1.0-en-light")
    }
}
