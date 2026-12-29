package com.justnpcx.starveil.feature.ssh.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.data.SshGroupEntity
import com.justnpcx.starveil.feature.ssh.data.SshHostEntity
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * z71 F4: SSH group headings use the one A2 StarveilGroupHeading.
 *
 * Name 13sp SemiBold at x=16, unit count right after the name with the unit
 * ("Work · 6 hosts" / "工作 · 6台主机"), the whole header is one target, the
 * heading→card gap is 16dp and the group-to-group gap is 24dp. The five SSH
 * copies of the heading are gone.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SshGroupHeadingFTest {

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

    private fun host(uuid: String, name: String, groupUuid: String?, last: Long) = SshHostEntity(
        uuid = uuid,
        name = name,
        address = "10.0.0.${10 + uuid.drop(1).toIntOrNull().let { it ?: 1 }}",
        username = "root",
        groupUuid = groupUuid,
        lastConnectedAt = last,
    )

    private val groups = listOf(
        SshGroupEntity(uuid = "g1", name = "Work"),
        SshGroupEntity(uuid = "g2", name = "Home"),
    )

    private val hosts = listOf(
        host("h1", "prod-web", "g1", 300L),
        host("h2", "prod-db", "g1", 200L),
        host("h3", "nas", "g2", 100L),
        host("h4", "laptop", "g1", 50L),
        host("h5", "router", "g1", 10L),
        host("h6", "pi", "g1", 5L),
        host("h7", "box", "g1", 1L),
    )

    private fun render(dark: Boolean = false, scale: Float = 1f) {
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = dark) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        HostListContent(
                            hosts = hosts,
                            groups = groups,
                            keyCount = 1,
                            query = "",
                            onQueryChange = {},
                            onOpenKeyvault = {},
                            onOpenEdit = {},
                            onConnect = {},
                            onDeleteHost = {},
                            onCreateGroup = { _, _ -> },
                            onRenameGroup = { _, _, _ -> },
                            onDeleteGroup = {},
                        )
                    }
                }
            }
        }
    }

    private fun layoutOfName(index: Int): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onAllNodesWithTag("group-name", useUnmergedTree = true)[index]
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.first()
    }

    private fun assertHeadingLaw(counts: List<String>) {
        val names = rule.onAllNodesWithTag("group-name", useUnmergedTree = true)
        val countNodes = rule.onAllNodesWithTag("group-count", useUnmergedTree = true)
        assertEquals("one heading per section", counts.size, names.fetchSemanticsNodes().size)
        assertEquals("one count per heading", counts.size, countNodes.fetchSemanticsNodes().size)
        counts.forEachIndexed { i, count ->
            val name = names[i].getUnclippedBoundsInRoot()
            assertEquals("heading $i left edge is 16dp", 16f, name.left.value, 1f)
            val style = layoutOfName(i).layoutInput.style
            assertEquals("heading $i 13sp", 13f, style.fontSize.value, 0.01f)
            assertEquals("heading $i SemiBold", FontWeight.SemiBold, style.fontWeight)
            val countBounds = countNodes[i].getUnclippedBoundsInRoot()
            assertTrue("count $i sits right of the name", countBounds.left.value >= name.right.value - 0.5f)
            assertTrue(
                "count $i stays adjacent to the name",
                countBounds.left.value - name.right.value <= 30f,
            )
            rule.onNodeWithText(count, useUnmergedTree = true).assertExists()
        }

        val headers = rule.onAllNodesWithTag("ssh-group-header")
        val headerCount = headers.fetchSemanticsNodes().size
        assertEquals("three sections (recent + Home + Work)", 3, headerCount)
        val cards = listOf(
            "ssh-group-recent",
            "ssh-group-group:g2",
            "ssh-group-group:g1",
        )
        cards.forEachIndexed { i, tag ->
            val header = headers[i].getUnclippedBoundsInRoot()
            val card = rule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
            assertEquals(
                "$tag heading→card gap is 16dp",
                16f,
                (card.top - header.bottom).value,
                1f,
            )
            if (i > 0) {
                val prevCard = rule.onNodeWithTag(cards[i - 1]).getUnclippedBoundsInRoot()
                assertEquals(
                    "$tag group-to-group gap is 24dp",
                    24f,
                    (header.top - prevCard.bottom).value,
                    1f,
                )
            }
        }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `zh-Hans headings use 13sp SemiBold name unit count and 16 over 24 gaps`() {
        render()
        assertHeadingLaw(listOf("5台主机", "1台主机", "6台主机"))
        // Recent copy is capped at 5; Work has 6; Home has 1; ungrouped has 0.
        rule.onNodeWithText("最近连接").assertExists()
        rule.onNodeWithText("工作").assertDoesNotExist()
        rule.onNodeWithText("Work").assertExists()
        capture("hosts-groups-1.0-zh-Hans-ltr-light")
    }

    @Test
    fun `en headings show unit counts and the heading is one clickable target`() {
        render()
        assertHeadingLaw(listOf("5 hosts", "1 hosts", "6 hosts"))
        rule.onNodeWithText("Recent").assertExists()
        rule.onNodeWithText("Work").assertExists()
        rule.onNodeWithText("Home").assertExists()
        capture("hosts-groups-1.0-en-ltr-light")

        // The whole heading row (not only the text) is the target: click on
        // the trailing empty part of the header opens the group menu.
        val headers = rule.onAllNodesWithTag("ssh-group-header")
        val workHeader = headers[2].getUnclippedBoundsInRoot()
        val row = headers[2]
        assertTrue("header row spans content width", (workHeader.right - workHeader.left).value >= 320f)
        row.performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_group_menu_rename)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_group_menu_delete)).assertExists()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `dark headings keep the same geometry`() {
        render(dark = true)
        assertHeadingLaw(listOf("5台主机", "1台主机", "6台主机"))
        capture("hosts-groups-1.0-zh-Hans-ltr-dark")
    }

    @Test
    fun `the five ssh heading copies are gone and one component renders them`() {
        val root = File(System.getProperty("starveil.rootDir") ?: error("starveil.rootDir is not set"))
        val sshMain = File(root, "feature/ssh/src/main/java")
        val forbidden = listOf("SshGroupLabel", "SyncGroupLabel", "SettingsGroupLabel", "SshSectionLabel", "GroupHeaderRow")
        val offenders = mutableListOf<String>()
        sshMain.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            val text = file.readText()
            forbidden.forEach { name ->
                if (Regex("\\b$name\\b").containsMatchIn(text)) {
                    offenders += "${file.relativeTo(root)}:$name"
                }
            }
        }
        assertTrue("SSH heading copies must be gone: $offenders", offenders.isEmpty())

        val hostList = File(
            root,
            "feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/HostListScreen.kt",
        ).readText()
        assertTrue("HostList renders StarveilGroupHeading", hostList.contains("StarveilGroupHeading("))
        assertTrue("HostList passes the unit count", hostList.contains("R.string.ssh_group_count"))
        assertTrue("HostList uses the 16dp heading→card token", hostList.contains("StarveilSpacing.sshHeadingToCard"))
        assertTrue("HostList uses the 24dp group gap token", hostList.contains("StarveilSpacing.groupGap"))
        assertFalse("no hand-written 12sp heading style", hostList.contains("fontSize = 12.sp"))

        val component = File(
            root,
            "core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilGroupHeading.kt",
        ).readText()
        assertTrue("one component owns the heading tag", component.contains("testTag(\"group-name\")"))
        assertTrue("one component owns the count tag", component.contains("testTag(\"group-count\")"))
        assertTrue("one component owns the heading style", component.contains("StarveilType.sectionHeading"))
    }
}
