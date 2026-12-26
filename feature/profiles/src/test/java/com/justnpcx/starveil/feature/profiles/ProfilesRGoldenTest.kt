package com.justnpcx.starveil.feature.profiles

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.NodeSelectionMode
import com.justnpcx.starveil.core.ui.components.NodeControlBar
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** R-round §9 and R4 screenshots for the profiles-page components. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProfilesRGoldenTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val baselineDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set; the root build sets it for every Test task")
        File(root, "docs/ui-baselines/r-round/profiles").apply { mkdirs() }
    }

    @Test
    fun `profiles components in three themes`() {
        var mode by mutableStateOf(ThemeMode.LIGHT)
        rule.setContent {
            StarveilTheme(darkTheme = mode.dark, pureBlack = mode.black) {
                Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(StarveilSpacing.pageMargin),
                        verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm)) {
                            GroupKindBadge(subscription = true)
                            GroupKindBadge(subscription = false)
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SmallAction(
                                icon = StarveilIcons.More,
                                contentDescription = "分组操作",
                                onClick = {},
                            )
                            SmallAction(
                                icon = StarveilIcons.More,
                                contentDescription = "分组操作",
                                onClick = {},
                                size = StarveilSpacing.homeIcon - StarveilSpacing.xxs,
                            )
                            val source = remember { MutableInteractionSource() }
                            var pressed by remember { mutableStateOf(false) }
                            LaunchedEffect(pressed) {
                                if (pressed) source.emit(PressInteraction.Press(Offset.Zero))
                            }
                            LaunchedEffect(Unit) {
                                pressed = true
                            }
                            SmallAction(
                                icon = StarveilIcons.More,
                                contentDescription = "分组操作",
                                onClick = {},
                                interactionSource = source,
                            )
                        }
                        NodeControlBar(
                            groupName = "订阅组",
                            groupCountText = "2 个节点",
                            groupA11y = "订阅组, 2 个节点",
                            onGroupClick = {},
                            mode = NodeSelectionMode.AUTO,
                            onModeChange = {},
                            manualLabel = "手动",
                            autoLabel = "自动最快",
                        )
                        NodeControlBar(
                            groupName = "全部",
                            groupCountText = "3 个节点",
                            groupA11y = "全部, 3 个节点",
                            onGroupClick = {},
                            mode = NodeSelectionMode.MANUAL,
                            onModeChange = {},
                            manualLabel = "手动",
                            autoLabel = "自动最快",
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm)) {
                            LatencyPill(LatencyReading.Value(185L), false, false) {}
                            LatencyPill(LatencyReading.Value(500L), false, false) {}
                            LatencyPill(LatencyReading.Value(1988L), false, false) {}
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm)) {
                            LatencyPill(LatencyReading.Value(200L, reliable = false), false, false) {}
                            LatencyPill(LatencyReading.Timeout, false, false) {}
                            LatencyPill(LatencyReading.Untested, false, false) {}
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm)) {
                            LatencyPill(LatencyReading.Value(185L), true, false) {}
                            LatencyPill(LatencyReading.Timeout, true, false) {}
                            LatencyPill(LatencyReading.Value(185L), false, true) {}
                        }
                    }
                }
            }
        }
        for (candidate in ThemeMode.entries) {
            mode = candidate
            rule.waitForIdle()
            assertGolden(candidate.fileName, 420)
        }
    }

    private fun assertGolden(name: String, heightDp: Int) {
        val actual = drawContent(heightDp)
        val file = File(baselineDir, name)
        if (!file.exists()) {
            file.outputStream().use { actual.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("golden: wrote ${file.absolutePath}")
            return
        }
        val expected = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
            ?: error("cannot read ${file.absolutePath}")
        assertTrue(
            "$name drifted from its baseline: ${differenceRatio(expected, actual)}",
            differenceRatio(expected, actual) < 0.02,
        )
    }

    private fun drawContent(heightDp: Int): Bitmap {
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val full = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(full))
        val density = rule.activity.resources.displayMetrics.density
        val crop = (heightDp * density).roundToInt().coerceIn(1, height)
        return Bitmap.createBitmap(full, 0, 0, width, crop)
    }

    private fun differenceRatio(a: Bitmap, b: Bitmap): Double {
        if (a.width != b.width || a.height != b.height) return 1.0
        val pa = IntArray(a.width * a.height)
        val pb = IntArray(b.width * b.height)
        a.getPixels(pa, 0, a.width, 0, 0, a.width, a.height)
        b.getPixels(pb, 0, b.width, 0, 0, b.width, b.height)
        var different = 0
        for (i in pa.indices) {
            val x = pa[i]
            val y = pb[i]
            val dr = abs((x shr 16 and 0xFF) - (y shr 16 and 0xFF))
            val dg = abs((x shr 8 and 0xFF) - (y shr 8 and 0xFF))
            val db = abs((x and 0xFF) - (y and 0xFF))
            if (dr > 8 || dg > 8 || db > 8) different++
        }
        return different.toDouble() / pa.size
    }

    private enum class ThemeMode(val fileName: String, val dark: Boolean, val black: Boolean) {
        LIGHT("profiles-components-light.png", false, false),
        DARK("profiles-components-dark.png", true, false),
        BLACK("profiles-components-black.png", true, true),
    }
}
