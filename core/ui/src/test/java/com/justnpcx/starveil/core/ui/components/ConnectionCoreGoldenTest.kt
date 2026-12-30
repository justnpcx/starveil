package com.justnpcx.starveil.core.ui.components

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.down
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The core's three states and its pressed face, pinned as pictures.
 *
 * Animations are disabled for the golden so the transient arc and breathing
 * halo are captured at a deterministic frame; the real component's motion is
 * covered by ConnectionCoreRenderTest and on-device captures.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ConnectionCoreGoldenTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val baselineDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set; the root build sets it for every Test task")
        File(root, "docs/ui-baselines").apply { mkdirs() }
    }

    @Test
    fun `the core matches its three state baselines and pressed face`() {
        val state = mutableStateOf(ConnectionState.DISCONNECTED)
        rule.setContent {
            StarveilTheme {
                CompositionLocalProvider(LocalAnimationsEnabled provides false) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg),
                        contentAlignment = Alignment.Center,
                    ) {
                        ConnectionCore(
                            state = state.value,
                            onClick = {},
                            contentDescription = "core",
                            label = state.value.name,
                        )
                    }
                }
            }
        }
        for (candidate in listOf(
            ConnectionState.DISCONNECTED,
            ConnectionState.CONNECTING,
            ConnectionState.CONNECTED,
        )) {
            state.value = candidate
            rule.waitForIdle()
            assertGolden("ring-${candidate.name.lowercase()}.png")
        }
        // Pressed connected face: hold a pointer down on the core.
        rule.onNodeWithContentDescription("core").performTouchInput { down(center) }
        rule.waitForIdle()
        assertGolden("ring-pressed.png")
        rule.onNodeWithContentDescription("core").performTouchInput { up() }
    }

    @Test
    fun `the core has dark and pure black baselines without an edge ring`() {
        val state = mutableStateOf(ConnectionState.DISCONNECTED)
        val dark = mutableStateOf(true)
        val black = mutableStateOf(false)
        rule.setContent {
            StarveilTheme(darkTheme = dark.value, pureBlack = black.value) {
                CompositionLocalProvider(LocalAnimationsEnabled provides false) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg),
                        contentAlignment = Alignment.Center,
                    ) {
                        ConnectionCore(
                            state = state.value,
                            onClick = {},
                            contentDescription = "core",
                            label = state.value.name,
                        )
                    }
                }
            }
        }
        for ((prefix, pureBlack) in listOf("ring-dark" to false, "ring-black" to true)) {
            dark.value = true
            black.value = pureBlack
            rule.waitForIdle()
            for (candidate in listOf(
                ConnectionState.DISCONNECTED,
                ConnectionState.CONNECTING,
                ConnectionState.CONNECTED,
            )) {
                state.value = candidate
                rule.waitForIdle()
                assertGolden("$prefix-${candidate.name.lowercase()}.png")
            }
        }
    }

    private fun assertGolden(name: String) {
        val actual = drawDecorView()
        val file = File(baselineDir, name)
        if (!file.exists()) {
            file.outputStream().use { actual.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("golden: wrote ${file.absolutePath}")
            return
        }
        val expected = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
            ?: error("cannot read ${file.absolutePath}")
        assertTrue(
            "ring layout drifted from $name",
            differenceRatio(expected, actual) < 0.002,
        )
    }

    private fun drawDecorView(): Bitmap {
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 320
        val height = view.height.takeIf { it > 0 } ?: 470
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
            if (dr > 8 || dg > 8 || db > 8) different++
        }
        return different.toDouble() / pa.size
    }
}
