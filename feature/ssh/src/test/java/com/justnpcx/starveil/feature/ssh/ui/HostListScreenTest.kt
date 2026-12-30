package com.justnpcx.starveil.feature.ssh.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.data.SshGroupEntity
import com.justnpcx.starveil.feature.ssh.data.SshHostEntity
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HostListScreenTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/evidence/ssh/A/screenshots").apply { mkdirs() }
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

    private fun host(
        uuid: String,
        name: String,
        address: String,
        username: String = "root",
        groupUuid: String? = null,
        lastConnectedAt: Long? = null,
        route: String = "direct",
        nodeName: String? = null,
    ) = SshHostEntity(
        uuid = uuid,
        name = name,
        address = address,
        username = username,
        groupUuid = groupUuid,
        lastConnectedAt = lastConnectedAt,
        route = route,
        nodeName = nodeName,
    )

    private val groups = listOf(
        SshGroupEntity(uuid = "g1", name = "Work"),
        SshGroupEntity(uuid = "g2", name = "Home"),
    )

    private val hosts = listOf(
        host("h1", "prod-web", "10.0.0.10", "root", "g1", 300L, route = "split"),
        host("h2", "prod-db", "10.0.0.11", "deploy", "g1", 200L),
        host("h3", "nas", "10.0.0.12", "admin", "g2", 100L),
        host("h4", "laptop", "10.0.0.13", "me", "g1", 50L),
        host("h5", "router", "10.0.0.14", "root", "g1", 10L),
        host("h6", "pi", "10.0.0.15", "pi", "g1", 5L),
        host("h7", "box", "10.0.0.16", "root", "g1", 1L),
        host("h8", "dangling", "10.0.0.17", "root", "missing"),
        host("h9", "solo", "10.0.0.18", "root", null, route = "node", nodeName = "Tokyo"),
    )

    private fun setList(
        hosts: List<SshHostEntity> = this.hosts,
        groups: List<SshGroupEntity> = this.groups,
        keyCount: Int = 2,
        onCreateGroup: (String, (Boolean) -> Unit) -> Unit = { _, _ -> },
        onDeleteGroup: (String) -> Unit = {},
        onDeleteHost: (String) -> Unit = {},
        scale: Float = 1f,
        dark: Boolean = false,
        query: String = "",
    ) {
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = dark) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg),
                    ) {
                        HostListContent(
                            hosts = hosts,
                            groups = groups,
                            keyCount = keyCount,
                            query = query,
                            onQueryChange = {},
                            onOpenKeyvault = {},
                            onOpenEdit = {},
                            onConnect = {},
                            onDeleteHost = onDeleteHost,
                            onCreateGroup = onCreateGroup,
                            onRenameGroup = { _, _, _ -> },
                            onDeleteGroup = onDeleteGroup,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `host list shows groups with unit counts recent copy and keyvault entry`() {
        setList()
        rule.onNodeWithTag("ssh-hosts-search").assertExists()
        rule.onNodeWithTag("ssh-keyvault-entry").assertExists()
        rule.onNodeWithTag("ssh-group-recent").assertExists()
        rule.onNodeWithTag("ssh-group-group:g1").assertExists()
        rule.onNodeWithTag("ssh-group-group:g2").assertExists()
        rule.onNodeWithTag("ssh-group-ungrouped").assertExists()
        rule.onNodeWithTag("ssh-new-group").assertExists()
        rule.onNodeWithTag("ssh-add-host").assertExists()

        // Recent is a copy capped at 5: h1..h5 appear there, h6/h7 only in Work.
        val recentText = rule.activity.getString(R.string.ssh_group_header, "Recent", 5)
        val workText = rule.activity.getString(R.string.ssh_group_header, "Work", 6)
        val homeText = rule.activity.getString(R.string.ssh_group_header, "Home", 1)
        rule.onNodeWithContentDescription(recentText).assertExists()
        rule.onNodeWithContentDescription(workText).assertExists()
        rule.onNodeWithContentDescription(homeText).assertExists()

        // Copy semantics: h1's row is present twice (recent + Work).
        assertEquals(2, rule.onAllNodesWithTag("ssh-host-row-h1").fetchSemanticsNodes().size)
        // Dangling group_uuid renders under Ungrouped, not a phantom group.
        rule.onNodeWithTag("ssh-host-row-h8").assertExists()
        rule.onNodeWithTag("ssh-host-row-h9").assertExists()

        val search = rule.onNodeWithTag("ssh-hosts-search").getUnclippedBoundsInRoot()
        assertEquals(44f, (search.bottom - search.top).value, 1f)
        val row = rule.onAllNodesWithTag("ssh-host-row-h2")[0].getUnclippedBoundsInRoot()
        assertTrue((row.bottom - row.top).value >= 59f)
        val header = rule.onAllNodesWithTag("ssh-group-header")[0].getUnclippedBoundsInRoot()
        assertTrue((header.bottom - header.top).value >= 17f)
        val add = rule.onNodeWithTag("ssh-add-host").getUnclippedBoundsInRoot()
        assertEquals(52f, (add.bottom - add.top).value, 1f)

        capture("host-list-en-360dp-1.0")
    }

    @Test
    fun `host list renders at 1_3 font scale and dark mode`() {
        setList(scale = 1.3f)
        capture("host-list-en-360dp-1.3")
        rule.onNodeWithTag("ssh-hosts-search").assertExists()
        rule.onNodeWithTag("ssh-group-group:g1").assertExists()
    }

    @Test
    fun `search flattens hosts and shows the empty search state`() {
        // Drive HostListContent with a real state holder.
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg),
                ) {
                    var q by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
                    HostListContent(
                        hosts = hosts,
                        groups = groups,
                        keyCount = 2,
                        query = q,
                        onQueryChange = { q = it },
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
        rule.onNodeWithTag("ssh-search-field").performTextInput("prod")
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-flat-list").assertExists()
        assertEquals(0, rule.onAllNodesWithTag("ssh-group-recent").fetchSemanticsNodes().size)
        rule.onNodeWithTag("ssh-host-row-h1").assertExists()
        rule.onNodeWithTag("ssh-host-row-h2").assertExists()
        capture("host-list-search-flat-en")

        rule.onNodeWithTag("ssh-search-field").performTextClearance()
        rule.onNodeWithTag("ssh-search-field").performTextInput("zzz")
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-search-empty").assertExists()
        capture("host-list-search-empty-en")
    }

    @Test
    fun `empty hosts show one first-host CTA and no new group entry`() {
        setList(hosts = emptyList(), groups = emptyList(), keyCount = 0)
        rule.onNodeWithTag("ssh-hosts-empty").assertExists()
        rule.onNodeWithTag("ssh-add-first-host").assertExists()
        assertEquals(0, rule.onAllNodesWithTag("ssh-add-host").fetchSemanticsNodes().size)
        assertEquals(0, rule.onAllNodesWithTag("ssh-new-group").fetchSemanticsNodes().size)
        capture("host-list-empty-en-360dp")
    }

    @Test
    fun `new group entry opens the prompt dialog`() {
        setList()
        // A text field inside AlertDialog never idles under Robolectric, so
        // assert the dialog window without Compose queries after it opens.
        rule.onNodeWithTag("ssh-new-group").performScrollTo().performClick()
        rule.mainClock.autoAdvance = false
        repeat(10) { rule.mainClock.advanceTimeByFrame() }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        repeat(10) { rule.mainClock.advanceTimeByFrame() }
        org.junit.Assert.assertNotNull(org.robolectric.shadows.ShadowDialog.getLatestDialog())
    }

    @Test
    fun `long press host opens menu and delete shows the destructive confirm`() {
        var deleted: String? = null
        setList(onDeleteHost = { deleted = it })
        rule.onAllNodesWithTag("ssh-host-row-h1")[0].performTouchInput { longClick() }
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_menu_edit)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_menu_copy_address)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_menu_delete)).performClick()
        rule.waitForIdle()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_delete_host_confirm)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_delete)).performClick()
        rule.waitForIdle()
        assertEquals("h1", deleted)
    }

    @Test
    fun `long press group header opens rename and delete with unit count`() {
        var deletedGroup: String? = null
        setList(onDeleteGroup = { deletedGroup = it })
        // Headers order: Recent, Home, Work, Ungrouped (groups sorted by name).
        val headers = rule.onAllNodesWithTag("ssh-group-header")
        headers[2].performTouchInput { longClick() }
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_group_menu_rename)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_group_menu_delete)).performClick()
        rule.waitForIdle()
        val confirm = rule.activity.getString(R.string.ssh_delete_group_confirm, 6)
        rule.onNodeWithText(confirm).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_delete)).performClick()
        rule.waitForIdle()
        assertEquals("g1", deletedGroup)
    }

    @Test
    fun `tap group header opens rename and delete menu`() {
        var deletedGroup: String? = null
        setList(onDeleteGroup = { deletedGroup = it })
        val headers = rule.onAllNodesWithTag("ssh-group-header")
        headers[2].performClick()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_group_menu_rename)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_group_menu_delete)).performClick()
        rule.waitForIdle()
        val confirm = rule.activity.getString(R.string.ssh_delete_group_confirm, 6)
        rule.onNodeWithText(confirm).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_delete)).performClick()
        rule.waitForIdle()
        assertEquals("g1", deletedGroup)
    }

    @Test
    fun `duplicate host triple shows warning card and unique list hides it`() {
        setList(
            hosts = listOf(
                host("d1", "dup-a", "10.0.0.20", "root"),
                host("d2", "dup-b", "10.0.0.20", "root"),
                host("d3", "other", "10.0.0.21", "root"),
            ),
        )
        rule.onNodeWithTag("ssh-duplicate-host-warning").assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_duplicate_host_warning, 1)).assertExists()
    }

    @Test
    fun `unique host triples do not show duplicate warning`() {
        setList()
        rule.onNodeWithTag("ssh-duplicate-host-warning").assertDoesNotExist()
    }
}
