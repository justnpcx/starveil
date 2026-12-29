package com.justnpcx.starveil.feature.ssh.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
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

/**
 * z71 F1: the host list's empty state.
 *
 * Empty hosts: one card 16dp from the page edges and 96dp below the top bar,
 * one icon + title + body + the single primary CTA "Add your first host"
 * (52dp capsule, theme fill, white centred label). No search, no keyvault
 * entry, no "New group" and no bottom add button. With hosts, the list branch
 * keeps the search, keyvault entry, "New group" and bottom "Add host".
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HostEmptyStateFTest {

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

    private fun render(
        hosts: List<SshHostEntity>,
        groups: List<SshGroupEntity> = emptyList(),
        scale: Float = 1f,
        dark: Boolean = false,
        pureBlack: Boolean = false,
        onOpenEdit: (String?) -> Unit = {},
    ) {
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = dark, pureBlack = pureBlack) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(StarveilSpacing.secondaryTopBarHeight)
                                .testTag("title-slot"),
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            HostListContent(
                                hosts = hosts,
                                groups = groups,
                                keyCount = 0,
                                query = "",
                                onQueryChange = {},
                                onOpenKeyvault = {},
                                onOpenEdit = onOpenEdit,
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
    }

    private fun assertCardGeometry() {
        val title = rule.onNodeWithTag("title-slot").getUnclippedBoundsInRoot()
        val card = rule.onNodeWithTag("starveil-empty-state").getUnclippedBoundsInRoot()
        org.junit.Assert.assertEquals("card left is 16dp", 16f, card.left.value, 1f)
        org.junit.Assert.assertEquals("card right is 344dp", 344f, card.right.value, 1f)
        org.junit.Assert.assertEquals("card top is 96dp below the top bar", 96f, (card.top - title.bottom).value, 1f)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `empty hosts show one centered card and one first-host CTA`() {
        var opened: String? = "unset"
        var clicks = 0
        render(hosts = emptyList(), onOpenEdit = { opened = it; clicks++ })

        rule.onNodeWithTag("ssh-hosts-empty").assertExists()
        rule.onNodeWithTag("starveil-empty-state").assertExists()
        rule.onNodeWithText("还没有主机").assertExists()
        rule.onNodeWithText("添加一台主机，保存连接信息并在这里打开终端。").assertExists()
        rule.onNodeWithTag("ssh-add-first-host").assertExists()
        rule.onNodeWithText("添加第一台主机").assertExists()

        // No repeated empty-state block, no controls that need a host.
        rule.onAllNodesWithTag("ssh-add-host").assertCountEquals(0)
        rule.onAllNodesWithTag("ssh-new-group").assertCountEquals(0)
        rule.onAllNodesWithTag("ssh-hosts-search").assertCountEquals(0)
        rule.onAllNodesWithTag("ssh-keyvault-entry-card").assertCountEquals(0)
        rule.onAllNodesWithTag("ssh-hosts-footnote").assertCountEquals(0)

        assertCardGeometry()

        val cta = rule.onNodeWithTag("ssh-add-first-host").getUnclippedBoundsInRoot()
        org.junit.Assert.assertEquals("CTA height 52dp", 52f, (cta.bottom - cta.top).value, 1f)
        val label = rule.onNodeWithText("添加第一台主机", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val ctaCx = (cta.left.value + cta.right.value) / 2f
        val ctaCy = (cta.top.value + cta.bottom.value) / 2f
        val labelCx = (label.left.value + label.right.value) / 2f
        val labelCy = (label.top.value + label.bottom.value) / 2f
        org.junit.Assert.assertEquals("label centred horizontally", ctaCx, labelCx, 1.5f)
        org.junit.Assert.assertEquals("label centred vertically", ctaCy, labelCy, 1.5f)

        // Card corner is 20dp: the corner pixel is page bg, the card fill is white.
        val card = rule.onNodeWithTag("starveil-empty-state").getUnclippedBoundsInRoot()
        val bmp = bitmap()
        val density = rule.activity.resources.displayMetrics.density
        val cardPxLeft = cardPxLeft(card.left.value, density)
        val cardPxTop = (card.top.value * density).toInt()
        val bg = AndroidColor.parseColor("#F2F2F7")
        val cardFill = AndroidColor.parseColor("#FFFFFF")
        assertEquals("card top-left corner is rounded (page bg)", bg, bmp.getPixel(cardPxLeft + 2, cardPxTop + 2))
        assertEquals("card fill is white", cardFill, bmp.getPixel(cardPxLeft + 30, cardPxTop + 30))

        // CTA is a theme-filled capsule with a white centred label.
        val accent = AndroidColor.parseColor("#74659F")
        val ctaPxLeft = (cta.left.value * density).toInt()
        val ctaPxTop = (cta.top.value * density).toInt()
        val ctaPxRight = (cta.right.value * density).toInt()
        val ctaPxBottom = (cta.bottom.value * density).toInt()
        var accentPixels = 0
        var whitePixels = 0
        for (y in ctaPxTop until ctaPxBottom) {
            for (x in ctaPxLeft until ctaPxRight) {
                when (bmp.getPixel(x, y)) {
                    accent -> accentPixels++
                    AndroidColor.WHITE -> whitePixels++
                }
            }
        }
        assertTrue("CTA has theme fill (#74659F), got $accentPixels px", accentPixels > 500)
        assertTrue("CTA label is white, got $whitePixels px", whitePixels > 50)
        assertEquals("capsule corner is not accent-filled", cardFill, bmp.getPixel(ctaPxLeft + 1, ctaPxTop + 1))

        rule.onNodeWithTag("ssh-add-first-host").performClick()
        rule.waitForIdle()
        org.junit.Assert.assertNull("CTA opens the add-host editor", opened)
        assertEquals(1, clicks)

        capture("hosts-empty-1.0-zh-Hans-ltr-light")
    }

    @Test
    fun `empty hosts en copy and geometry`() {
        render(hosts = emptyList())
        rule.onNodeWithText("No hosts yet").assertExists()
        rule.onNodeWithText("Add your first host").assertExists()
        assertCardGeometry()
        capture("hosts-empty-1.0-en-ltr-light")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `empty hosts dark pure black and 2_0 font scale`() {
        var dark by mutableStateOf(false)
        var black by mutableStateOf(false)
        var scale by mutableFloatStateOf(1f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = dark, pureBlack = black) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(StarveilSpacing.secondaryTopBarHeight)
                                .testTag("title-slot"),
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            HostListContent(
                                hosts = emptyList(),
                                groups = emptyList(),
                                keyCount = 0,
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
        dark = true
        rule.waitForIdle()
        assertCardGeometry()
        capture("hosts-empty-1.0-zh-Hans-ltr-dark")
        black = true
        rule.waitForIdle()
        assertCardGeometry()
        capture("hosts-empty-1.0-zh-Hans-ltr-black")
        dark = false
        black = false
        scale = 2f
        rule.waitForIdle()
        assertCardGeometry()
        val root = rule.onRoot().getUnclippedBoundsInRoot()
        val card = rule.onNodeWithTag("starveil-empty-state").getUnclippedBoundsInRoot()
        val cta = rule.onNodeWithTag("ssh-add-first-host").getUnclippedBoundsInRoot()
        val label = rule.onNodeWithText("添加第一台主机", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertTrue("card fits on screen at 2.0", card.bottom.value <= root.bottom.value)
        assertTrue("CTA grows rather than clips at 2.0", (cta.bottom - cta.top).value >= 52f)
        assertTrue("label inside CTA at 2.0", label.top >= cta.top && label.bottom <= cta.bottom)
        capture("hosts-empty-2.0-zh-Hans-ltr-light")
    }

    @Test
    fun `with hosts the new group and add host entries stay in the list branch`() {
        render(
            hosts = listOf(
                SshHostEntity(
                    uuid = "h1",
                    name = "prod-web",
                    address = "10.0.0.10",
                    username = "root",
                    groupUuid = "g1",
                    lastConnectedAt = 100L,
                ),
            ),
            groups = listOf(SshGroupEntity(uuid = "g1", name = "Work")),
        )
        rule.onNodeWithTag("ssh-hosts-search").assertExists()
        rule.onNodeWithTag("ssh-keyvault-entry-card").assertExists()
        rule.onNodeWithTag("ssh-new-group").assertExists()
        rule.onNodeWithTag("ssh-add-host").assertExists()
        rule.onAllNodesWithTag("ssh-hosts-empty").assertCountEquals(0)
        rule.onAllNodesWithTag("ssh-add-first-host").assertCountEquals(0)
        assertTrue(
            "group heading shows the unit count",
            rule.onAllNodesWithTag("group-count", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
        )
    }

    private fun cardPxLeft(dp: Float, density: Float): Int = (dp * density).toInt()
}
