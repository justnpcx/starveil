package com.justnpcx.starveil.core.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.theme.StarveilType
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/**
 * z71 G3: the component layer is closed.
 *
 * components/icons carry no bare dp; theme colour literals are single unique
 * tokens; every dialog and sheet goes through StarveilDialog (20dp) and
 * StarveilSheet (top 28dp, square bottom); SshComponents.kt is split into
 * files of at most 200 lines.
 */
@OptIn(ExperimentalMaterial3Api::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class G3ComponentsTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val root: File by lazy {
        File(System.getProperty("starveil.rootDir") ?: error("starveil.rootDir is not set"))
    }

    private val outDir: File by lazy {
        File(root, "docs/recordings/1.0.22-g-20261229").apply { mkdirs() }
    }

    private fun rel(file: File): String = file.relativeTo(root).invariantSeparatorsPath

    private fun mainSources(): List<File> = listOf("app/src/main", "core/ui/src/main", "feature").flatMap { relRoot ->
        File(root, relRoot).walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.path.contains("/src/main/") }
            .toList()
    }

    private fun drawDialog(name: String): Bitmap {
        rule.waitForIdle()
        val dialog = ShadowDialog.getLatestDialog()
        requireNotNull(dialog) { "no dialog shown for $name" }
        val base = rule.activity.window.decorView
        val width = base.width.takeIf { it > 0 } ?: 1080
        val height = base.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        base.draw(canvas)
        val decor = dialog.window!!.decorView
        val metrics = rule.activity.resources.displayMetrics
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(metrics.widthPixels, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(metrics.heightPixels, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, metrics.widthPixels, metrics.heightPixels)
        val scrim = Paint().apply {
            color = android.graphics.Color.BLACK
            alpha = (Motion.scrim * 255).toInt()
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrim)
        decor.draw(canvas)
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        return bitmap
    }

    private fun near(actual: Int, expected: Int, tolerance: Int = 18): Boolean {
        val dr = abs(((actual shr 16) and 0xFF) - ((expected shr 16) and 0xFF))
        val dg = abs(((actual shr 8) and 0xFF) - ((expected shr 8) and 0xFF))
        val db = abs((actual and 0xFF) - (expected and 0xFF))
        return dr + dg + db <= tolerance
    }

    private data class CardBox(val left: Int, val top: Int, val right: Int, val bottom: Int)

    private fun cardBox(bitmap: Bitmap, cardArgb: Int): CardBox {
        var minX = bitmap.width
        var minY = bitmap.height
        var maxX = -1
        var maxY = -1
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                if (near(bitmap.getPixel(x, y), cardArgb)) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        require(maxX > minX && maxY > minY) { "no card-coloured surface found" }
        return CardBox(minX, minY, maxX, maxY)
    }

    /** Left inset of card pixels on a row, in dp. */
    private fun leftInsetDp(bitmap: Bitmap, box: CardBox, row: Int, cardArgb: Int, density: Float): Float {
        var x = box.left
        while (x <= box.right && !near(bitmap.getPixel(x, row), cardArgb)) x++
        return (x - box.left) / density
    }

    @Test
    fun `dialog shell renders 20dp corners`() {
        var cardArgb by mutableIntStateOf(0)
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                cardArgb = StarveilColors.card.toArgb()
                Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    StarveilDialog(
                        onDismissRequest = {},
                        title = { Text("标题", style = StarveilType.dialogTitle, color = StarveilColors.ink) },
                        text = { Text("正文", style = StarveilType.rowSub, color = StarveilColors.ink2) },
                        confirmButton = {
                            StarveilButton(text = "确定", onClick = {}, confirm = true)
                        },
                    )
                }
            }
        }
        val bitmap = drawDialog("g3-dialog-1.0-zh-Hans-ltr-light")
        val density = rule.density.density
        val box = cardBox(bitmap, cardArgb)
        assertFalse(
            "dialog square corner must be clipped",
            near(bitmap.getPixel(box.left + 2, box.top + 2), cardArgb),
        )
        assertTrue(
            "dialog corner interior is card coloured",
            near(bitmap.getPixel(box.left + (12 * density).toInt(), box.top + (12 * density).toInt()), cardArgb),
        )
        val dy = (1f * density).toInt().coerceAtLeast(2)
        val topInset = leftInsetDp(bitmap, box, box.top + dy, cardArgb, density)
        val bottomInset = leftInsetDp(bitmap, box, box.bottom - dy, cardArgb, density)
        assertTrue("dialog top corner radius ~20dp (inset=$topInset)", topInset in 11f..17f)
        assertTrue("dialog bottom corner radius ~20dp (inset=$bottomInset)", bottomInset in 11f..17f)
    }

    @Test
    fun `sheet shell renders 28dp top corners and square bottom`() {
        var cardArgb by mutableIntStateOf(0)
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                cardArgb = StarveilColors.card.toArgb()
                Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    StarveilSheet(onDismissRequest = {}) {
                        Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
                            Text("选择主题", style = StarveilType.rowTitle, color = StarveilColors.ink)
                            Text("说明文字", style = StarveilType.rowSub, color = StarveilColors.ink2)
                        }
                    }
                }
            }
        }
        val bitmap = drawDialog("g3-sheet-1.0-zh-Hans-ltr-light")
        val density = rule.density.density
        val box = cardBox(bitmap, cardArgb)
        val dy = (1f * density).toInt().coerceAtLeast(2)
        val topInset = leftInsetDp(bitmap, box, box.top + dy, cardArgb, density)
        val bottomInset = leftInsetDp(bitmap, box, box.bottom - dy, cardArgb, density)
        assertTrue("sheet top corner radius ~28dp (inset=$topInset)", topInset in 18f..23.5f)
        assertTrue("sheet bottom corners are square (inset=$bottomInset)", bottomInset <= 2.5f)
    }

    @Test
    fun `components and icons carry no bare dp literal`() {
        val dp = Regex("""(?<![\w.])-?\d+(?:\.\d+)?\.dp\b""")
        val hits = mutableListOf<String>()
        listOf(
            "core/ui/src/main/java/com/justnpcx/starveil/core/ui/components",
            "core/ui/src/main/java/com/justnpcx/starveil/core/ui/icons",
        ).forEach { dir ->
            File(root, dir).walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .forEach { file ->
                    val source = file.readText()
                    dp.findAll(source).forEach { m ->
                        val line = source.substring(0, m.range.first).count { it == '\n' } + 1
                        hits += "${rel(file)}:$line: ${m.value}"
                    }
                }
        }
        assertTrue("bare dp in components/icons: $hits", hits.isEmpty())
        val build = File(root, "build.gradle.kts").readText()
        assertTrue("uiTokenCheck must restrict dp to theme tokens", build.contains("val tokenDirs"))
        assertTrue("dp check must use isToken", build.contains("if (!isToken)"))
    }

    @Test
    fun `theme colour literals are unique single tokens`() {
        val themeDir = File(root, "core/ui/src/main/java/com/justnpcx/starveil/core/ui/theme")
        val hex = Regex("""Color\(0x([0-9A-Fa-f]{8})\)""")
        val seen = mutableMapOf<String, MutableList<String>>()
        themeDir.listFiles()?.filter { it.extension == "kt" }?.forEach { file ->
            hex.findAll(file.readText()).forEach { m ->
                seen.getOrPut(m.groupValues[1].uppercase()) { mutableListOf() } += file.name
            }
        }
        val duplicates = seen.filterValues { it.size > 1 }
        assertTrue("duplicate colour literals in theme/: $duplicates", duplicates.isEmpty())
        assertTrue("theme colour values exist", seen.size >= 90)
        assertTrue("PaletteHex token table exists", File(themeDir, "PaletteHex.kt").isFile)
        val build = File(root, "build.gradle.kts").readText()
        assertTrue("uiTokenCheck must guard duplicate colours", build.contains("duplicate colour value"))
    }

    @Test
    fun `every dialog and sheet goes through the shared shells`() {
        val forbiddenCalls = listOf("AlertDialog(", "ModalBottomSheet(")
        val wrappers = setOf(
            "core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilDialog.kt",
            "core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilSheet.kt",
        )
        val hits = mutableListOf<String>()
        var dialogUses = 0
        var sheetUses = 0
        mainSources().forEach { file ->
            val path = rel(file)
            if (path in wrappers) return@forEach
            val source = file.readText()
            forbiddenCalls.forEach { token ->
                if (source.contains(token)) hits += "$path: $token"
            }
            if (source.contains("import androidx.compose.material3.AlertDialog") ||
                source.contains("import androidx.compose.material3.ModalBottomSheet")
            ) {
                hits += "$path: material3 import"
            }
            dialogUses += Regex("""(?<![A-Za-z])StarveilDialog\(""").findAll(source).count()
            sheetUses += Regex("""(?<![A-Za-z])StarveilSheet\(""").findAll(source).count()
        }
        assertTrue("direct Material dialog/sheet calls remain: $hits", hits.isEmpty())
        assertTrue("dialog wrapper is used ($dialogUses)", dialogUses >= 50)
        assertTrue("sheet wrapper is used ($sheetUses)", sheetUses >= 10)
        val dialog = File(root, wrappers.first()).readText()
        val sheet = File(root, wrappers.last()).readText()
        assertTrue("dialog default shape is StarveilShapes.dialog", dialog.contains("StarveilShapes.dialog"))
        assertTrue("sheet default shape is StarveilShapes.sheet", sheet.contains("StarveilShapes.sheet"))
    }

    @Test
    fun `ssh components are split into files of at most 200 lines`() {
        val uiDir = File(root, "feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui")
        assertFalse("SshComponents.kt is deleted", File(uiDir, "SshComponents.kt").exists())
        val split = listOf(
            "SshFields.kt",
            "SshPasswordField.kt",
            "SshRows.kt",
            "SshDialogs.kt",
            "SshPlaceholderScreen.kt",
            "SshRouteSegmented.kt",
            "SshCardDivider.kt",
            "SshSearchField.kt",
        )
        split.forEach { name ->
            val file = File(uiDir, name)
            assertTrue("$name exists", file.isFile)
            val lines = file.readLines().size
            assertTrue("$name has $lines lines (must be <= 200)", lines <= 200)
        }
    }
}
