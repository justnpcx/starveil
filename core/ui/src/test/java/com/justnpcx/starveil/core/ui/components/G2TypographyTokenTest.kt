package com.justnpcx.starveil.core.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.theme.StarveilType
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * z71 G2: the type scale and font families are closed.
 *
 * 22 Compose TextStyles all name a bundled fontFamily (only the Glance widget
 * keeps two platform TextStyles because Glance has no fontFamily API); no
 * production file outside Typography.kt writes a bare sp; the seven private
 * group-label copies are gone and only StarveilGroupHeading remains.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class G2TypographyTokenTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val root: File by lazy {
        File(System.getProperty("starveil.rootDir") ?: error("starveil.rootDir is not set"))
    }

    private val outDir: File by lazy {
        File(root, "docs/recordings/1.0.22-g-20261229").apply { mkdirs() }
    }

    private fun mainSources(): List<File> {
        val roots = listOf("app/src/main", "core/ui/src/main", "feature")
        return roots.flatMap { rel ->
            File(root, rel).walkTopDown()
                .filter { it.isFile && it.extension == "kt" && it.path.contains("/src/main/") }
                .toList()
        }
    }

    private fun rel(file: File): String = file.relativeTo(root).invariantSeparatorsPath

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

    @Test
    fun `every compose TextStyle names a bundled fontFamily`() {
        val call = Regex("""(?<![A-Za-z.])TextStyle\(""")
        var composeCount = 0
        val missing = mutableListOf<String>()
        mainSources().forEach { file ->
            val source = file.readText()
            call.findAll(source).forEach { match ->
                var i = match.range.last + 1
                var depth = 1
                while (i < source.length && depth > 0) {
                    when (source[i]) {
                        '(' -> depth++
                        ')' -> depth--
                    }
                    i++
                }
                val block = source.substring(match.range.last + 1, i)
                if (block.contains("fontFamily")) {
                    composeCount++
                } else {
                    missing += rel(file)
                }
            }
        }
        assertEquals(
            "only the two Glance widget TextStyles may omit fontFamily",
            listOf(
                "app/src/main/java/com/justnpcx/starveil/widget/StarveilWidget.kt",
                "app/src/main/java/com/justnpcx/starveil/widget/StarveilWidget.kt",
            ),
            missing,
        )
        assertEquals(22, composeCount)
    }

    @Test
    fun `no production file outside Typography writes a bare sp`() {
        val sp = Regex("""(?<![\w.])-?\d+(?:\.\d+)?\.sp\b""")
        val hits = mutableListOf<String>()
        mainSources().forEach { file ->
            val path = rel(file)
            if (path.endsWith("core/ui/theme/Typography.kt")) return@forEach
            val source = file.readText()
            sp.findAll(source).forEach { m ->
                val line = source.substring(0, m.range.first).count { it == '\n' } + 1
                hits += "$path:$line: ${m.value}"
            }
            if (source.contains("import androidx.compose.ui.unit.sp")) {
                hits += "$path: imports androidx.compose.ui.unit.sp"
            }
        }
        assertTrue("raw sp outside Typography: $hits", hits.isEmpty())
        val build = File(root, "build.gradle.kts").readText()
        assertTrue("uiTokenCheck must guard raw sp", build.contains("raw sp"))
        assertTrue("uiTokenCheck must point at StarveilType", build.contains("use StarveilType"))
    }

    @Test
    fun `the seven private group label copies are gone`() {
        val forbidden = listOf(
            "fun StarveilGroupHeader(",
            "fun SshGroupLabel(",
            "fun SyncGroupLabel(",
            "fun SettingsGroupLabel(",
            "fun SshSectionLabel(",
            "fun GroupHeaderRow(",
            "fun SectionLabel(",
            "fun GroupLabel(",
        )
        val hits = mutableListOf<String>()
        var headingDefs = 0
        mainSources().forEach { file ->
            val source = file.readText()
            forbidden.forEach { token ->
                if (source.contains(token)) hits += "${rel(file)}: $token"
            }
            headingDefs += Regex("""fun StarveilGroupHeading\(""").findAll(source).count()
        }
        assertTrue("group label copies remain: $hits", hits.isEmpty())
        assertEquals("one shared group heading implementation", 1, headingDefs)
    }

    @Test
    fun `the converged type roles carry the G2 sizes and weights`() {
        var pageTitle = 0f
        var body = 0f
        var secondary = 0f
        var heading = 0f
        var footnote = 0f
        var headingWeight = 0
        var footnoteWeight = 0
        var familyMissing = 0
        var bodyUnit = 0f
        var bodyHasFamily = false
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                pageTitle = StarveilType.pageTitle.fontSize.value
                body = StarveilType.body.fontSize.value
                secondary = StarveilType.secondary.fontSize.value
                heading = StarveilType.sectionHeading.fontSize.value
                footnote = StarveilType.footnote.fontSize.value
                headingWeight = StarveilType.sectionHeading.fontWeight?.weight ?: 0
                footnoteWeight = StarveilType.footnote.fontWeight?.weight ?: 0
                bodyUnit = StarveilType.body.fontSize.value
                bodyHasFamily = StarveilType.body.fontFamily != null
                listOf(
                    StarveilType.pageTitle,
                    StarveilType.body,
                    StarveilType.secondary,
                    StarveilType.sectionHeading,
                    StarveilType.sectionCount,
                    StarveilType.footnote,
                ).forEach { if (it.fontFamily == null) familyMissing++ }
            }
        }
        rule.waitForIdle()
        assertEquals(22f, pageTitle, 0.01f)
        assertEquals(16f, body, 0.01f)
        assertEquals(14f, secondary, 0.01f)
        assertEquals(13f, heading, 0.01f)
        assertEquals(12f, footnote, 0.01f)
        assertEquals(600, headingWeight)
        assertEquals(400, footnoteWeight)
        assertEquals(0, familyMissing)
        assertEquals(16.sp, bodyUnit.sp)
        assertTrue(bodyHasFamily)
        assertEquals(FontWeight(600), FontWeight(headingWeight))
    }

    @Test
    fun `type roles specimen is captured at 1_0 and 2_0`() {
        var scale by mutableFloatStateOf(1f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(StarveilSpacing.pageMargin),
                    ) {
                        Text("页面标题", style = StarveilType.pageTitle, color = StarveilColors.ink)
                        Text("正文 16/22", style = StarveilType.body, color = StarveilColors.ink)
                        Text("次文 14/20", style = StarveilType.secondary, color = StarveilColors.ink2)
                        Text("分组标题", style = StarveilType.sectionHeading, color = StarveilColors.ink)
                        Text("说明 12/16", style = StarveilType.footnote, color = StarveilColors.ink2)
                    }
                }
            }
        }
        rule.waitForIdle()
        capture("g2-type-roles-1.0-zh-Hans-ltr-light")
        scale = 2f
        rule.waitForIdle()
        capture("g2-type-roles-2.0-zh-Hans-ltr-light")
    }
}
