package com.justnpcx.starveil.core.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * z71 J1: one icon set, one 1.5 stroke, three container tiers (18 inline,
 * 20 row-end, 24 standalone) with the declared F2 30dp bed / 40dp icon-bed
 * exemptions and the in-badge check glyphs.
 */
class J1IconSystemTest {

    private val root: File by lazy {
        val prop = System.getProperty("starveil.rootDir")
        if (prop != null) {
            File(prop)
        } else {
            var d: File? = File(".").canonicalFile
            while (d != null && !File(d, "settings.gradle.kts").exists()) d = d.parentFile
            d ?: File("../../..").canonicalFile
        }
    }

    private fun productionSources(): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        File(root, "core/ui/src/main").walkTopDown()
            .plus(File(root, "feature").walkTopDown().filter { it.path.contains("/src/main/") })
            .plus(File(root, "app/src/main").walkTopDown())
            .filter { it.isFile && it.name.endsWith(".kt") }
            .forEach { out += it.relativeTo(root).path to it.readText() }
        return out
    }

    @Test
    fun `six dead icons are removed and no production call site remains`() {
        val dead = listOf("Clock", "Grid", "Moon", "Home", "Calendar", "Wave")
        val getters = StarveilIcons::class.java.methods
            .filter { it.parameterCount == 0 && it.returnType == ImageVector::class.java && it.name.startsWith("get") }
            .map { it.name.removePrefix("get") }
            .toSet()
        dead.forEach { name ->
            assertFalse("dead icon $name must be deleted", name in getters)
            val call = Regex("StarveilIcons\\.$name\\b")
            productionSources().forEach { (path, src) ->
                assertFalse("$path still calls dead icon $name", call.containsMatchIn(src))
            }
        }
        assertEquals("33 live icons after J1 deletion", 33, getters.size)
    }

    @Test
    fun `every non brand non filled glyph uses the 1_5 stroke`() {
        fun pathsOf(vector: ImageVector): List<VectorPath> {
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
        val getters = StarveilIcons::class.java.methods
            .filter { it.parameterCount == 0 && it.returnType == ImageVector::class.java && it.name.startsWith("get") }
        var checked = 0
        getters.forEach { getter ->
            val vector = getter.invoke(StarveilIcons) as ImageVector
            if (vector.name.startsWith("Brand.") || vector.name == "StarFilled") return@forEach
            pathsOf(vector).filter { it.stroke != null }.forEach { path ->
                assertEquals("${vector.name} stroke", 1.5f, path.strokeLineWidth, 0.001f)
                checked++
            }
        }
        assertTrue("scanned glyph paths", checked > 50)
    }

    @Test
    fun `icon container tokens collapse to 18 20 24 plus declared exemptions`() {
        assertEquals(18f, StarveilSpacing.glyph18.value, 0.01f)
        assertEquals(20f, StarveilSpacing.glyph20.value, 0.01f)
        assertEquals(24f, StarveilSpacing.iconDefaultSize.value, 0.01f)
        assertEquals(24f, StarveilSpacing.stateIconSize.value, 0.01f)
        assertEquals(20f, StarveilSpacing.warningIconSize.value, 0.01f)
        assertEquals(18f, StarveilSpacing.chevronInline.value, 0.01f)
        assertEquals(20f, StarveilSpacing.chevronRowEnd.value, 0.01f)
        assertEquals(18f, StarveilSpacing.sshGlyphSize.value, 0.01f)
        assertEquals(24f, StarveilSpacing.addPanelGlyphSize.value, 0.01f)
        assertEquals(18f, StarveilSpacing.addPanelRowGlyph.value, 0.01f)
        assertEquals(20f, StarveilSpacing.homeRefreshGlyph.value, 0.01f)
        assertEquals(20f, StarveilSpacing.sheetRefreshGlyph.value, 0.01f)
        // Declared exemptions: F2 hub row bed 30dp and the 40dp icon bed.
        assertEquals(30f, StarveilSpacing.hubIconBed.value, 0.01f)
        assertEquals(40f, StarveilSpacing.iconBed.value, 0.01f)
        // In-swatch check glyph stays 12dp inside the 22dp swatch face.
        assertEquals(12f, StarveilSpacing.themeCheckSize.value, 0.01f)

        val spacing = File(root, "core/ui/src/main/java/com/justnpcx/starveil/core/ui/theme/Spacing.kt").readText()
        listOf("glyph16", "glyph22", "glyph28", "glyph36", "glyph38").forEach { legacy ->
            assertFalse("legacy icon tier $legacy must be gone", Regex("\\b$legacy\\b").containsMatchIn(spacing))
        }
        val sources = productionSources()
        listOf("glyph16", "glyph22", "glyph28", "glyph36", "glyph38").forEach { legacy ->
            sources.forEach { (path, src) ->
                assertFalse("$path still uses $legacy", Regex("StarveilSpacing\\.$legacy\\b").containsMatchIn(src))
            }
        }
    }
}
