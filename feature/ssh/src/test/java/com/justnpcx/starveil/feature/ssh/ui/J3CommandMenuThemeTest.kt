package com.justnpcx.starveil.feature.ssh.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import android.view.View
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.ThemeColor
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.ssh.data.SshSnippetEntity
import java.io.File
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** z71 J3: the command-row menu reads its surface and ink from palette tokens in every theme. */
@RunWith(AndroidJUnit4::class)
@Config(
    sdk = [34],
    qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi",
    application = android.app.Application::class,
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class J3CommandMenuThemeTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir") ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.22-j-20261230").apply { mkdirs() }
    }

    private val snippets = listOf(
        SshSnippetEntity(
            uuid = "b1",
            name = "列出文件",
            command = "ls -la",
            scope = "global",
            hostUuid = null,
            enabled = 1,
            origin = "builtin",
            builtinKey = "list_files",
        ),
        SshSnippetEntity(
            uuid = "u1",
            name = "My global",
            command = "uptime",
            scope = "global",
            hostUuid = null,
            enabled = 1,
            origin = "user",
            builtinKey = null,
        ),
    )

    private fun openMenu(
        name: String,
        dark: Boolean,
        pureBlack: Boolean,
        themeColor: ThemeColor,
    ) {
        var cardArgb = 0
        rule.setContent {
            StarveilTheme(darkTheme = dark, pureBlack = pureBlack, themeColor = themeColor) {
                cardArgb = StarveilColors.card.toArgb()
                Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    SshCommandsSheet(
                        snippets = snippets,
                        hostUuid = "h1",
                        guideSeen = true,
                        onGuideDismiss = {},
                        onInsert = {},
                        onSave = {},
                        onToggle = { _, _ -> },
                        onDelete = {},
                        onDismiss = {},
                    )
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-command-row-u1").performTouchInput { longClick() }
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-command-menu-edit").assertExists()
        rule.onNodeWithTag("ssh-command-menu-toggle").assertExists()
        rule.onNodeWithTag("ssh-command-menu-delete").assertExists()

        // The sheet lives in a dialog window and the menu in a popup window;
        // compose every window root onto the activity frame for one screenshot.
        val base = rule.activity.window.decorView
        val width = base.width.takeIf { it > 0 } ?: 1080
        val height = base.height.takeIf { it > 0 } ?: 2400
        val full = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(full)
        base.draw(canvas)
        val baseLoc = IntArray(2).also { base.getLocationOnScreen(it) }
        val roots = windowRoots()
        val dialogRoot = roots.firstOrNull {
            it !== base && it.width > 0 && !it.javaClass.simpleName.contains("PopupLayout")
        }
        val dialogDx = if (dialogRoot != null) (width - dialogRoot.width) / 2f else 0f
        val dialogDy = if (dialogRoot != null) (height - dialogRoot.height) / 2f else 0f
        roots.filter { it !== base && it.width > 0 && it.height > 0 }
            .forEach { root ->
                val isPopup = root.javaClass.simpleName.contains("PopupLayout")
                val loc = IntArray(2).also { root.getLocationOnScreen(it) }
                val dx = if (isPopup) dialogDx + loc[0] else dialogDx
                val dy = if (isPopup) dialogDy + loc[1] else dialogDy
                canvas.save()
                canvas.translate(dx, dy)
                root.draw(canvas)
                canvas.restore()
            }
        File(outDir, "$name.png").outputStream().use {
            full.compress(Bitmap.CompressFormat.PNG, 100, it)
        }

        // Sample the menu's own surface just inside its leading padding.
        val popup = roots.firstOrNull { it.javaClass.simpleName.contains("PopupLayout") }
            ?: error("popup root not found: ${roots.map { it.javaClass.name }}")
        val popupBitmap = Bitmap.createBitmap(popup.width, popup.height, Bitmap.Config.ARGB_8888)
        popup.draw(Canvas(popupBitmap))
        val density = rule.density.density
        val bounds = rule.onNodeWithTag("ssh-command-menu-edit").getUnclippedBoundsInRoot()
        val x = ((bounds.left.value + 2f) * density).roundToInt()
            .coerceIn(0, popupBitmap.width - 1)
        val y = (((bounds.top.value + bounds.bottom.value) / 2f) * density).roundToInt()
            .coerceIn(0, popupBitmap.height - 1)
        assertEquals("menu surface uses the card token", cardArgb, popupBitmap.getPixel(x, y))
    }

    private fun windowRoots(): List<View> {
        val cls = Class.forName("android.view.WindowManagerGlobal")
        val inst = cls.getMethod("getInstance").invoke(null)
        val field = cls.getDeclaredField("mViews")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        return (field.get(inst) as List<View>).toList()
    }

    @Test
    fun `command menu uses tokens on ink blue light`() {
        openMenu(
            name = "j3-command-menu-inkblue-light-1.0-zh-Hans-ltr-light",
            dark = false,
            pureBlack = false,
            themeColor = ThemeColor.INK_BLUE,
        )
    }

    @Test
    fun `command menu uses tokens on moss green dark`() {
        openMenu(
            name = "j3-command-menu-mossgreen-dark-1.0-zh-Hans-ltr-dark",
            dark = true,
            pureBlack = false,
            themeColor = ThemeColor.MOSS_GREEN,
        )
    }

    @Test
    fun `command menu uses tokens on pure black`() {
        openMenu(
            name = "j3-command-menu-pureblack-1.0-zh-Hans-ltr-pureblack",
            dark = true,
            pureBlack = true,
            themeColor = ThemeColor.MIST_PURPLE,
        )
    }
}
