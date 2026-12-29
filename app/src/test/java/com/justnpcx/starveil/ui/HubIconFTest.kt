package com.justnpcx.starveil.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.DarkPalette
import com.justnpcx.starveil.core.ui.theme.LightPalette
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * z71 F2: the SSH `>_` icon and the remote-tools rows.
 *
 * SshTerminal is a 24-unit viewport stroke icon at 1.5 weight; at its 20dp box
 * the ink measures 14.2×12.1dp. The Hub's remote-tools rows sit their icons on
 * a 30×30dp bed with a 9dp corner, neutral grey roles in light and dark/pure
 * black. Every StarveilIcons glyph uses the one 1.5 stroke.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HubIconFTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.22-f-20261229").apply { mkdirs() }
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

    private fun bitmap(): Bitmap {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    private fun pathsOf(vector: ImageVector): List<VectorPath> {
        val out = mutableListOf<VectorPath>()
        fun walk(group: VectorGroup) {
            group.forEach { node ->
                when (node) {
                    is VectorPath -> out += node
                    is VectorGroup -> walk(node)
                }
            }
        }
        walk(vector.root)
        return out
    }

    @Test
    fun `ssh terminal icon is 24 viewport 1_5 stroke and 14_2 by 12_1 ink at 20dp`() {
        val icon = StarveilIcons.SshTerminal
        assertEquals(24f, icon.viewportWidth, 0.001f)
        assertEquals(24f, icon.viewportHeight, 0.001f)
        assertEquals(24f, icon.defaultWidth.value, 0.001f)
        assertEquals(24f, icon.defaultHeight.value, 0.001f)
        val paths = pathsOf(icon)
        assertEquals("one stroked path", 1, paths.size)
        paths.forEach { p ->
            assertEquals("stroke 1.5", 1.5f, p.strokeLineWidth, 0.001f)
            assertTrue("stroked, not filled", p.stroke != null)
        }

        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFFF2F2F7)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(20.dp).testTag("ssh-icon-probe"),
                    )
                }
            }
        }
        val bmp = bitmap()
        val bg = AndroidColor.parseColor("#F2F2F7")
        var minX = Int.MAX_VALUE
        var minY = Int.MAX_VALUE
        var maxX = -1
        var maxY = -1
        for (y in 0 until bmp.height) {
            for (x in 0 until bmp.width) {
                if (bmp.getPixel(x, y) != bg) {
                    if (x < minX) minX = x
                    if (y < minY) minY = y
                    if (x > maxX) maxX = x
                    if (y > maxY) maxY = y
                }
            }
        }
        assertTrue("icon ink must be drawn", maxX >= minX && maxY >= minY)
        val density = rule.activity.resources.displayMetrics.density
        val w = (maxX - minX + 1) / density
        val h = (maxY - minY + 1) / density
        assertEquals("ink width 14.2dp", 14.2f, w, 0.9f)
        assertEquals("ink height 12.1dp", 12.1f, h, 0.9f)
        capture("ssh-icon-1.0-zh-Hans-ltr-light")
    }

    @Test
    fun `every StarveilIcons glyph uses the 1_5 stroke weight`() {
        val getters = StarveilIcons::class.java.methods
            .filter {
                it.parameterCount == 0 &&
                    it.returnType == ImageVector::class.java &&
                    it.name.startsWith("get")
            }
            .sortedBy { it.name }
        assertTrue("expected the full icon set, found ${getters.size}", getters.size >= 30)
        var pathCount = 0
        var filledPaths = 0
        var brandExempt = 0
        getters.forEach { getter ->
            val vector = getter.invoke(StarveilIcons) as ImageVector
            // Brand marks (Brand.*) are exempt from the UI stroke weight.
            if (vector.name.startsWith("Brand.")) {
                brandExempt++
                return@forEach
            }
            val paths = pathsOf(vector)
            assertTrue("${vector.name} has paths", paths.isNotEmpty())
            paths.forEach { p ->
                if (p.stroke == null) {
                    // Only intentional solid marks (the favourite star) are filled.
                    filledPaths++
                    return@forEach
                }
                pathCount++
                assertTrue(
                    "${vector.name} stroke must be 1.5, was ${p.strokeLineWidth}",
                    p.strokeLineWidth == 1.5f,
                )
            }
        }
        assertTrue("scanned a real icon set ($pathCount paths)", pathCount >= 60)
        assertTrue("brand marks were exempted ($brandExempt)", brandExempt >= 1)
        assertTrue("only the intentional filled favourite mark stays filled ($filledPaths)", filledPaths <= 2)
    }

    private fun renderHub(
        dark: Boolean,
        pureBlack: Boolean,
        sshHostSub: String = "3 hosts",
        sshSyncSub: String = "Not set",
    ) {
        rule.setContent {
            StarveilTheme(darkTheme = dark, pureBlack = pureBlack) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg),
                ) {
                    HubScreenContent(
                        building = false,
                        onOpenScenes = {},
                        onOpenLogs = {},
                        onOpenDiagnostics = {},
                        onOpenConnections = {},
                        onOpenSettings = {},
                        onOpenAbout = {},
                        onOpenExport = {},
                        sshEnabled = true,
                        sshHostSubtitle = sshHostSub,
                        sshSyncSubtitle = sshSyncSub,
                    )
                }
            }
        }
    }

    private fun assertRemoteRows(
        expectedBed: Int,
        expectedInk: Int,
        expectedCard: Int,
        themeName: String,
    ) {
        val density = rule.activity.resources.displayMetrics.density
        val bmp = bitmap()
        val bedNodes = rule.onAllNodesWithTag("hub-row-icon-bed", useUnmergedTree = true)
        val bedCount = bedNodes.fetchSemanticsNodes().size
        listOf("hub-ssh-row" to "SSH terminal", "hub-sync-row" to "Encrypted sync").forEach { (rowTag, _) ->
            val row = rule.onNodeWithTag(rowTag).getUnclippedBoundsInRoot()
            var found = 0
            for (i in 0 until bedCount) {
                val b = bedNodes[i].getUnclippedBoundsInRoot()
                val cx = (b.left.value + b.right.value) / 2f
                val cy = (b.top.value + b.bottom.value) / 2f
                if (cx >= row.left.value && cx <= row.right.value &&
                    cy >= row.top.value && cy <= row.bottom.value
                ) {
                    found++
                    assertEquals("$themeName $rowTag bed width 30dp", 30f, (b.right - b.left).value, 1f)
                    assertEquals("$themeName $rowTag bed height 30dp", 30f, (b.bottom - b.top).value, 1f)
                    val x0 = (b.left.value * density).toInt()
                    val y0 = (b.top.value * density).toInt()
                    val x1 = (b.right.value * density).toInt()
                    val y1 = (b.bottom.value * density).toInt()
                    assertEquals(
                        "$themeName $rowTag bed corner is rounded (card shows through)",
                        expectedCard,
                        bmp.getPixel(x0 + 2, y0 + 2),
                    )
                    assertEquals(
                        "$themeName $rowTag bed centre fill",
                        expectedBed,
                        bmp.getPixel((x0 + x1) / 2, y0 + 6),
                    )
                    var inkPixels = 0
                    for (y in y0 until y1) {
                        for (x in x0 until x1) {
                            if (bmp.getPixel(x, y) == expectedInk) inkPixels++
                        }
                    }
                    assertTrue("$themeName $rowTag icon ink drawn, got $inkPixels", inkPixels > 20)
                }
            }
            assertEquals("$themeName $rowTag has one 30dp icon bed", 1, found)
        }
    }

    @Test
    fun `remote tools rows use the 30dp 9dp-corner bed in light theme`() {
        renderHub(dark = false, pureBlack = false)
        assertRemoteRows(
            expectedBed = AndroidColor.parseColor("#E9E9EA"),
            expectedInk = AndroidColor.parseColor("#636366"),
            expectedCard = AndroidColor.parseColor("#FFFFFF"),
            themeName = "light",
        )
        assertEquals(AndroidColor.parseColor("#E9E9EA"), LightPalette.iconBedBg.toArgb())
        assertEquals(AndroidColor.parseColor("#636366"), LightPalette.iconBedInk.toArgb())
        capture("hub-remote-1.0-en-ltr-light")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `remote tools rows use the dark role bed in dark and pure black`() {
        var dark by mutableStateOf(true)
        var black by mutableStateOf(false)
        rule.setContent {
            StarveilTheme(darkTheme = dark, pureBlack = black) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg),
                ) {
                    HubScreenContent(
                        building = false,
                        onOpenScenes = {},
                        onOpenLogs = {},
                        onOpenDiagnostics = {},
                        onOpenConnections = {},
                        onOpenSettings = {},
                        onOpenAbout = {},
                        onOpenExport = {},
                        sshEnabled = true,
                        sshHostSubtitle = "3 hosts",
                        sshSyncSubtitle = "Not set",
                    )
                }
            }
        }
        assertRemoteRows(
            expectedBed = AndroidColor.parseColor("#3A3A3C"),
            expectedInk = AndroidColor.parseColor("#AEAEB2"),
            expectedCard = AndroidColor.parseColor("#1C1C1E"),
            themeName = "dark",
        )
        assertEquals(AndroidColor.parseColor("#3A3A3C"), DarkPalette.iconBedBg.toArgb())
        assertEquals(AndroidColor.parseColor("#AEAEB2"), DarkPalette.iconBedInk.toArgb())
        capture("hub-remote-1.0-zh-Hans-ltr-dark")
        black = true
        rule.waitForIdle()
        assertRemoteRows(
            expectedBed = AndroidColor.parseColor("#3A3A3C"),
            expectedInk = AndroidColor.parseColor("#AEAEB2"),
            expectedCard = AndroidColor.parseColor("#0B0B0D"),
            themeName = "pureblack",
        )
        capture("hub-remote-1.0-zh-Hans-ltr-black")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `remote tools rows zh-Hans evidence`() {
        renderHub(dark = false, pureBlack = false, sshHostSub = "3 台主机", sshSyncSub = "未设置")
        assertRemoteRows(
            expectedBed = AndroidColor.parseColor("#E9E9EA"),
            expectedInk = AndroidColor.parseColor("#636366"),
            expectedCard = AndroidColor.parseColor("#FFFFFF"),
            themeName = "light-zh",
        )
        capture("hub-remote-1.0-zh-Hans-ltr-light")
    }
}

private fun Color.toArgb(): Int = android.graphics.Color.argb(
    (alpha * 255f + 0.5f).toInt(),
    (red * 255f + 0.5f).toInt(),
    (green * 255f + 0.5f).toInt(),
    (blue * 255f + 0.5f).toInt(),
)
