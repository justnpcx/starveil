package com.justnpcx.starveil.feature.dashboard

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.AvailabilityBand
import com.justnpcx.starveil.core.model.LatencySample
import com.justnpcx.starveil.core.model.NodeHealth
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.ProxyGroup
import com.justnpcx.starveil.core.model.GroupMode
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** R-round R4 and §9 screenshots for the node picker sheet content. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PickerRGoldenTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun utc() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    private val baselineDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set; the root build sets it for every Test task")
        File(root, "docs/ui-baselines/r-round/picker").apply { mkdirs() }
    }

    private val now = 1_700_000_000_000L

    private fun profile(id: Long, name: String, type: ProfileType = ProfileType.VLESS) = Profile(
        id = id,
        name = name,
        type = type,
        server = "node$id.example",
        port = 443,
        groupId = 1L,
        country = "JP",
    )

    private fun health(ms: Long?, band: AvailabilityBand = AvailabilityBand.GOOD) = NodeHealth(
        samples = if (ms == null) listOf(LatencySample(now, -1L)) else emptyList(),
        emaMs = ms,
        availabilityPct = if (band == AvailabilityBand.GOOD) 100f else 80f,
        band = band,
        collecting = false,
    )

    private val nodes = listOf(
        PickerNodeUi(profile(1, "Osaka-02"), health(185L)),
        PickerNodeUi(profile(2, "Seoul-Edge-01", ProfileType.VMESS), health(500L)),
        PickerNodeUi(profile(3, "Tokyo-01"), health(1988L)),
        PickerNodeUi(profile(4, "US-Node"), health(200L, AvailabilityBand.POOR)),
        PickerNodeUi(profile(5, "Timeout-Node"), health(null, AvailabilityBand.POOR)),
        PickerNodeUi(profile(6, "Untested-Node"), null),
    )
    private val groups = listOf(
        ProxyGroup(
            id = 1L,
            name = "My Subscription",
            mode = GroupMode.MANUAL,
            profileIds = nodes.map { it.profile.id },
            subscriptionUrl = "https://sub.example.com/x",
        ),
    )

    @Test
    fun `picker rows in three themes`() {
        var mode by mutableStateOf(ThemeMode.LIGHT)
        rule.setContent {
            StarveilTheme(darkTheme = mode.dark, pureBlack = mode.black) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg),
                ) {
                    PickerContent(
                        nodes = nodes,
                        groups = groups,
                        recent = emptyList(),
                        selectedId = 1L,
                        auto = true,
                        autoLabel = "Osaka-02",
                        autoMs = 185L,
                        onSelect = {},
                        onAuto = {},
                        onManage = {},
                    )
                }
            }
        }
        for (candidate in ThemeMode.entries) {
            mode = candidate
            rule.waitForIdle()
            assertGolden(candidate.fileName, 640)
        }
    }

    @Test
    fun `picker manual mode subline`() {
        rule.setContent {
            StarveilTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg),
                ) {
                    PickerContent(
                        nodes = nodes.take(2),
                        groups = groups,
                        recent = emptyList(),
                        selectedId = 1L,
                        auto = false,
                        autoLabel = "Osaka-02",
                        autoMs = 185L,
                        onSelect = {},
                        onAuto = {},
                        onManage = {},
                    )
                }
            }
        }
        rule.waitForIdle()
        assertGolden("picker-manual-light.png", 360)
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
            differenceRatio(expected, actual) < 0.002,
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
        LIGHT("picker-light.png", false, false),
        DARK("picker-dark.png", true, false),
        BLACK("picker-black.png", true, true),
    }
}
