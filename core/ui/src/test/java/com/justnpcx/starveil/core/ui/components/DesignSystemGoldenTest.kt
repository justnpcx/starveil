package com.justnpcx.starveil.core.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.theme.StarveilType
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The design system's surface, as a picture that cannot drift.
 *
 * Every page is assembled from these pieces, so a change to a corner, a
 * padding or a colour shows up here before it shows up on twelve screens. The
 * three tables are drawn side by side: day, night, and night-pure-black — the
 * three modes a screenshot review has to look at.
 *
 * The baseline is written on the first run and compared afterwards. A layout
 * change is therefore a deliberate act: delete the PNG, look at the new one,
 * and commit it with the change that caused it. That is the whole ritual.
 *
 * A per-pixel tolerance rather than an exact hash: text antialiasing differs
 * between a laptop and CI by a few values per channel, and a check that fails
 * on that is a check everyone turns off.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DesignSystemGoldenTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val baselineDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set; the root build sets it for every Test task")
        File(root, "docs/ui-baselines").apply { mkdirs() }
    }

    @Test
    fun `the design system matches its baselines in all three modes`() {
        // One composition, three palettes: setContent may only be called once
        // per rule, and the theme is a value like any other.
        val mode = androidx.compose.runtime.mutableStateOf(Mode.DAY)
        rule.setContent { Gallery(mode.value) }
        for (candidate in Mode.entries) {
            mode.value = candidate
            rule.waitForIdle()
            val actual = drawDecorView()

            val file = File(baselineDir, "design-system-${candidate.fileName}.png")
            if (!file.exists()) {
                file.outputStream().use { actual.compress(Bitmap.CompressFormat.PNG, 100, it) }
                // Not a failure: the first run establishes the baseline. CI is
                // expected to have the file committed, so this only happens
                // when someone is deliberately re-recording.
                println("golden: wrote ${file.absolutePath}")
                continue
            }

            val expected = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
                ?: error("cannot read ${file.absolutePath}")
            val difference = differenceRatio(expected, actual)
            assertTrue(
                "layout drifted from ${file.name}: $difference of pixels differ " +
                    "(re-record by deleting the baseline if the change is intended)",
                difference < MAX_DIFFERENCE,
            )
        }
    }

    /**
     * The window, drawn into a bitmap by hand.
     *
     * `captureToImage()` needs a real surface to copy from and Robolectric has
     * none; the decor view is a real view tree, so drawing it with a Canvas is
     * the same pixels without the window.
     */
    private fun drawDecorView(): Bitmap {
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 1920
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bitmap))
        return bitmap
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
            val dr = kotlin.math.abs((x shr 16 and 0xFF) - (y shr 16 and 0xFF))
            val dg = kotlin.math.abs((x shr 8 and 0xFF) - (y shr 8 and 0xFF))
            val db = kotlin.math.abs((x and 0xFF) - (y and 0xFF))
            if (dr > CHANNEL_TOLERANCE || dg > CHANNEL_TOLERANCE || db > CHANNEL_TOLERANCE) {
                different++
            }
        }
        return different.toDouble() / pa.size
    }

    private enum class Mode(val fileName: String, val dark: Boolean, val black: Boolean) {
        DAY("day", dark = false, black = false),
        NIGHT("night", dark = true, black = false),
        NIGHT_BLACK("night-black", dark = true, black = true),
    }

    @Composable
    private fun Gallery(mode: Mode) {
        StarveilTheme(darkTheme = mode.dark, pureBlack = mode.black) {
            Column(
                modifier = Modifier
                    .width(360.dp)
                    .fillMaxSize()
                    .background(StarveilColors.bg)
                    .padding(StarveilSpacing.pageMargin),
                verticalArrangement = Arrangement.spacedBy(StarveilSpacing.md),
            ) {
                Text(
                    text = "GROUP CAPTION",
                    style = StarveilType.tech,
                    color = StarveilColors.ink2,
                )
                StarveilCard(modifier = Modifier.fillMaxWidth()) {
                    StarveilRow {
                        Text(
                            text = "A row inside a card",
                            style = StarveilType.rowTitle,
                            color = StarveilColors.ink,
                            modifier = Modifier.weight(1f),
                        )
                        StarveilSwitch(checked = true, onCheckedChange = null)
                    }
                    StarveilDivider(startInset = StarveilSpacing.lg)
                    StarveilRow {
                        Text(
                            text = "A second row",
                            style = StarveilType.rowSub,
                            color = StarveilColors.ink,
                        )
                    }
                }
                StarveilGroupHeader(
                    text = "With an action",
                    actionLabel = "Add",
                    onAction = {},
                    horizontalInset = 0.dp,
                )
                StarveilChip(label = "Selected", selected = true, onClick = {})
                StarveilChip(label = "Unselected", selected = false, onClick = {})
                StarveilTextAction(text = "A text action", onClick = {})
                StarveilButton(text = "Primary action", onClick = {})
            }
        }
    }

    private companion object {
        /** 0.2% of the canvas, at a channel tolerance that ignores antialiasing. */
        const val MAX_DIFFERENCE = 0.002
        const val CHANNEL_TOLERANCE = 12
    }
}
