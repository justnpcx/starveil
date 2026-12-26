package com.justnpcx.starveil.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.R
import com.justnpcx.starveil.SSH_FEATURE_ENABLED
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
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
 * A-1: the Hub remote-tools group is flag-gated.
 *
 * Off: neither the label nor the card renders and the two baseline groups keep
 * their order. On: remote tools is the first group, its two rows are in the
 * required order, subtitles are driven by the caller, and every row's icon bed
 * measures 30x30dp with a rounded corner.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SshHubFlagTest {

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

    @Composable
    private fun Hub(sshEnabled: Boolean, sshSub: String = "", syncSub: String = "") {
        StarveilTheme(darkTheme = false) {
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
                    sshEnabled = sshEnabled,
                    sshHostSubtitle = sshSub,
                    sshSyncSubtitle = syncSub,
                )
            }
        }
    }

    @Test
    fun `shipped flag is off`() {
        assertFalse("SSH_FEATURE_ENABLED must ship false in segment A", SSH_FEATURE_ENABLED)
        val root = File(System.getProperty("starveil.rootDir") ?: error("starveil.rootDir is not set"))
        val flagSource = File(root, "app/src/main/java/com/justnpcx/starveil/SshFeatureFlag.kt").readText()
        assertTrue(
            "flag source must declare const val SSH_FEATURE_ENABLED: Boolean = false",
            Regex("""const\s+val\s+SSH_FEATURE_ENABLED\s*:\s*Boolean\s*=\s*false\b""").containsMatchIn(flagSource),
        )
        val navSource = File(root, "app/src/main/java/com/justnpcx/starveil/ui/StarveilNavHost.kt").readText()
        assertTrue(
            "NavHost must default sshEnabled to SSH_FEATURE_ENABLED",
            navSource.contains("sshEnabled: Boolean = SSH_FEATURE_ENABLED"),
        )
        assertTrue(
            "NavHost must register the SSH graph only when sshEnabled",
            Regex("""if\s*\(\s*sshEnabled\s*\)\s*\{\s*navigation\s*\(""").containsMatchIn(navSource),
        )
        assertTrue(
            "NavHost must redirect any ssh* route to the Hub while the flag is off",
            navSource.contains("if (!sshEnabled && currentRoute != null && currentRoute.startsWith(\"ssh\"))"),
        )
        val hubSource = File(root, "app/src/main/java/com/justnpcx/starveil/ui/HubScreen.kt").readText()
        assertTrue(
            "HubScreen must default sshEnabled to SSH_FEATURE_ENABLED",
            hubSource.contains("sshEnabled: Boolean = SSH_FEATURE_ENABLED"),
        )
        val moduleSource = File(root, "feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/di/SshModule.kt").readText()
        assertEquals(
            "every SshModule provider must be @Singleton (lazy: no injection means no database)",
            Regex("@Provides").findAll(moduleSource).count(),
            Regex("@Singleton").findAll(moduleSource).count(),
        )
        val dbBuilders = File(root, "feature/ssh/src/main").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { it.readText().contains("SshDatabase.build(") }
            .map { it.name }
            .toList()
        assertEquals("only SshModule constructs the database", listOf("SshModule.kt"), dbBuilders)
    }

    @Test
    fun `flag off hides the remote group and keeps the baseline order`() {
        rule.setContent { Hub(sshEnabled = false) }
        rule.waitForIdle()

        rule.onNodeWithTag("hub-remote-label").assertDoesNotExist()
        rule.onNodeWithTag("hub-remote-card").assertDoesNotExist()
        rule.onNodeWithText("Remote tools").assertDoesNotExist()
        rule.onNodeWithText("SSH terminal").assertDoesNotExist()
        rule.onNodeWithText("Encrypted sync").assertDoesNotExist()

        val tools = rule.onNodeWithTag("hub-tools-label").getUnclippedBoundsInRoot()
        val toolsCard = rule.onNodeWithTag("hub-tools-card").getUnclippedBoundsInRoot()
        val app = rule.onNodeWithTag("hub-app-label").getUnclippedBoundsInRoot()
        val appCard = rule.onNodeWithTag("hub-app-card").getUnclippedBoundsInRoot()
        assertTrue("Diagnostic tools above its card", tools.top < toolsCard.top)
        assertTrue("Diagnostic tools card above App", toolsCard.top < app.top)
        assertTrue("App above its card", app.top < appCard.top)

        capture("hub-flag-off-en-360dp")
    }

    @Test
    fun `flag on puts remote tools first with the two rows in order`() {
        var sshClicks = 0
        var syncClicks = 0
        rule.setContent {
            StarveilTheme(darkTheme = false) {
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
                        onOpenSsh = { sshClicks++ },
                        onOpenSshSync = { syncClicks++ },
                    )
                }
            }
        }
        rule.waitForIdle()

        val remote = rule.onNodeWithTag("hub-remote-label").getUnclippedBoundsInRoot()
        val remoteCard = rule.onNodeWithTag("hub-remote-card").getUnclippedBoundsInRoot()
        val tools = rule.onNodeWithTag("hub-tools-label").getUnclippedBoundsInRoot()
        val app = rule.onNodeWithTag("hub-app-label").getUnclippedBoundsInRoot()
        assertTrue("Remote tools is the first group", remote.top < remoteCard.top)
        assertTrue("Remote tools card above Diagnostic tools", remoteCard.top < tools.top)
        assertTrue("Diagnostic tools above App", tools.top < app.top)

        val sshRow = rule.onNodeWithText("SSH terminal").getUnclippedBoundsInRoot()
        val syncRow = rule.onNodeWithText("Encrypted sync").getUnclippedBoundsInRoot()
        assertTrue("SSH row above Encrypted sync row", sshRow.top < syncRow.top)
        assertTrue("SSH row inside the remote card", sshRow.top >= remoteCard.top && sshRow.bottom <= remoteCard.bottom)
        assertTrue("Sync row inside the remote card", syncRow.top >= remoteCard.top && syncRow.bottom <= remoteCard.bottom)

        rule.onNodeWithText("3 hosts").assertExists()
        rule.onNodeWithText("Not set").assertExists()
        rule.onNodeWithTag("hub-tools-label").assertExists()
        rule.onNodeWithTag("hub-app-label").assertExists()

        rule.onNodeWithText("SSH terminal").performClick()
        rule.onNodeWithText("Encrypted sync").performClick()
        rule.waitForIdle()
        assertEquals(1, sshClicks)
        assertEquals(1, syncClicks)

        capture("hub-flag-on-en-360dp")
    }

    @Test
    fun `flag on renders the three ssh subtitle states passed by the hub`() {
        val states = listOf(
            "Add your first host",
            "3 hosts",
            "3 hosts · 1 sessions active",
        )
        var index by mutableIntStateOf(0)
        rule.setContent {
            Hub(sshEnabled = true, sshSub = states[index], syncSub = "Not set")
        }
        for (i in states.indices) {
            rule.runOnIdle { index = i }
            rule.waitForIdle()
            rule.onNodeWithText(states[i]).assertExists()
            rule.onNodeWithText("Encrypted sync").assertExists()
        }
    }

    @Test
    fun `hub icon bed measures 30x30dp with radius 9 and role colours`() {
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg)
                        .testTag("bed-probe"),
                ) {
                    HubRow(
                        icon = StarveilIcons.SshTerminal,
                        title = "Probe",
                        subtitle = "sub",
                        onClick = {},
                    )
                }
            }
        }
        rule.waitForIdle()

        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))

        val bed = AndroidColor.parseColor("#E9E9EA")
        val ink = AndroidColor.parseColor("#636366")
        var minX = Int.MAX_VALUE
        var minY = Int.MAX_VALUE
        var maxX = -1
        var maxY = -1
        var inkPixels = 0
        for (y in 0 until height) {
            for (x in 0 until width) {
                val p = bitmap.getPixel(x, y)
                if (p == bed) {
                    if (x < minX) minX = x
                    if (y < minY) minY = y
                    if (x > maxX) maxX = x
                    if (y > maxY) maxY = y
                } else if (p == ink) {
                    inkPixels++
                }
            }
        }
        assertTrue("icon bed background must be drawn (#E9E9EA)", maxX >= minX && maxY >= minY)
        val density = rule.activity.resources.displayMetrics.density
        val expectedPx = 30f * density
        val w = maxX - minX + 1
        val h = maxY - minY + 1
        assertEquals("bed width 30dp", expectedPx, w.toFloat(), 1.5f)
        assertEquals("bed height 30dp", expectedPx, h.toFloat(), 1.5f)
        // Radius 9dp on a 30dp square: the four extreme corner pixels are page
        // background, not bed fill, while the centre and edge midpoints are bed.
        val bg = AndroidColor.parseColor("#F2F2F7")
        assertEquals("corner outside the rounded bed is page background", bg, bitmap.getPixel(minX, minY))
        assertTrue("top-left corner is rounded", bitmap.getPixel(minX, minY) != bed)
        assertTrue("top-right corner is rounded", bitmap.getPixel(maxX, minY) != bed)
        assertTrue("bottom-left corner is rounded", bitmap.getPixel(minX, maxY) != bed)
        assertTrue("bottom-right corner is rounded", bitmap.getPixel(maxX, maxY) != bed)
        assertEquals("bed centre is bed fill", bed, bitmap.getPixel((minX + maxX) / 2, minY + 2))
        assertEquals("bed left edge midpoint is bed fill", bed, bitmap.getPixel(minX, (minY + maxY) / 2))
        assertTrue("icon ink #636366 is drawn on the bed", inkPixels > 0)

        // Dark-mode role values from the palette contract (task book §设计律 49).
        val darkBed = StarveilThemeTestAccess.darkIconBed
        val darkInk = StarveilThemeTestAccess.darkIconInk
        assertEquals(AndroidColor.parseColor("#3A3A3C"), darkBed.toArgb())
        assertEquals(AndroidColor.parseColor("#AEAEB2"), darkInk.toArgb())
        assertEquals(AndroidColor.parseColor("#E9E9EA"), StarveilThemeTestAccess.lightIconBed.toArgb())
        assertEquals(AndroidColor.parseColor("#636366"), StarveilThemeTestAccess.lightIconInk.toArgb())
    }
}

/** Reads the palette role values without a Compose context. */
private object StarveilThemeTestAccess {
    val lightIconBed = com.justnpcx.starveil.core.ui.theme.LightPalette.iconBedBg
    val lightIconInk = com.justnpcx.starveil.core.ui.theme.LightPalette.iconBedInk
    val darkIconBed = com.justnpcx.starveil.core.ui.theme.DarkPalette.iconBedBg
    val darkIconInk = com.justnpcx.starveil.core.ui.theme.DarkPalette.iconBedInk
}
