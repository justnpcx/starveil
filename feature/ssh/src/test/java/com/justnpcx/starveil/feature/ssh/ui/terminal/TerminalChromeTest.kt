package com.justnpcx.starveil.feature.ssh.ui.terminal

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.ProvideTerminalTheme
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.ui.SshHelpScreen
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
class TerminalChromeTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun show(fontScale: Float = 1f, content: @Composable () -> Unit) {
        rule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                StarveilTheme(darkTheme = false) {
                    ProvideTerminalTheme("dark") {
                        Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                            content()
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `top bar is 64dp tall with 48dp back target and subline`() {
        var back = 0
        var disconnect = 0
        show {
            TerminalTopBar(
                hostName = "prod-web",
                statusText = "Connected",
                connected = true,
                routeText = "Direct",
                userAtAddress = "root@10.0.0.10",
                hasSession = true,
                onBack = { back++ },
                onDisconnect = { disconnect++ },
            )
        }
        val bar = rule.onNodeWithTag("ssh-terminal-topbar").getUnclippedBoundsInRoot()
        assertEquals(64f, (bar.bottom - bar.top).value, 0.5f)
        val backBounds = rule.onNodeWithTag("ssh-terminal-back").getUnclippedBoundsInRoot()
        assertEquals(48f, (backBounds.right - backBounds.left).value, 0.5f)
        assertEquals(48f, (backBounds.bottom - backBounds.top).value, 0.5f)
        rule.onNodeWithTag("ssh-terminal-subline").assertExists()
        rule.onNodeWithTag("ssh-top-disconnect").performClick()
        rule.onNodeWithTag("ssh-terminal-back").performClick()
        assertEquals(1, back)
        assertEquals(1, disconnect)
    }

    @Test
    fun `toolbar stays one 56dp row at default scale`() {
        show {
            TerminalToolbar(
                sessionsText = "Sessions · 2",
                onSessions = {},
                onCommands = {},
                onFontSize = {},
                onSettings = {},
                menuOpen = false,
                onMenuOpen = {},
                onMenuDismiss = {},
                moreMenu = {},
            )
        }
        val bar = rule.onNodeWithTag("ssh-terminal-toolbar").getUnclippedBoundsInRoot()
        assertEquals(56f, (bar.bottom - bar.top).value, 0.5f)
        for (tag in listOf(
            "ssh-sessions-open", "ssh-toolbar-commands", "ssh-toolbar-aa",
            "ssh-toolbar-settings", "ssh-terminal-more",
        )) {
            rule.onNodeWithTag(tag).assertExists()
        }
    }

    @Test
    fun `toolbar wraps to two rows at font scale 2 without shrinking`() {
        show(fontScale = 2f) {
            TerminalToolbar(
                sessionsText = "Sessions · 2",
                onSessions = {},
                onCommands = {},
                onFontSize = {},
                onSettings = {},
                menuOpen = false,
                onMenuOpen = {},
                onMenuDismiss = {},
                moreMenu = {},
            )
        }
        val bar = rule.onNodeWithTag("ssh-terminal-toolbar").getUnclippedBoundsInRoot()
        assertTrue("wrapped height=${(bar.bottom - bar.top).value}", (bar.bottom - bar.top).value > 56f)
        for (tag in listOf(
            "ssh-sessions-open", "ssh-toolbar-commands", "ssh-toolbar-aa",
            "ssh-toolbar-settings", "ssh-terminal-more",
        )) {
            rule.onNodeWithTag(tag).assertExists()
        }
    }

    @Test
    fun `guide close invokes dismiss`() {
        var dismissed = 0
        show { TerminalGuideRow(onDismiss = { dismissed++ }) }
        rule.onNodeWithTag("ssh-terminal-guide").assertExists()
        rule.onNodeWithTag("ssh-terminal-guide-close").performClick()
        assertEquals(1, dismissed)
    }

    @Test
    fun `link dialog shows full url and warns on osc 8 anchor mismatch`() {
        var opened: String? = null
        var dismissed = 0
        show {
            TerminalLinkDialog(
                target = LinkTarget("https://example.com/a/very/long/path?x=1", "Example"),
                onDismiss = { dismissed++ },
                onOpen = { opened = it },
            )
        }
        rule.onNodeWithTag("ssh-link-url").assertExists()
        rule.onNodeWithText("https://example.com/a/very/long/path?x=1").assertExists()
        rule.onNodeWithTag("ssh-link-warning").assertExists()
        rule.onNodeWithTag("ssh-link-open").performClick()
        assertEquals("https://example.com/a/very/long/path?x=1", opened)
        rule.onNodeWithTag("ssh-link-cancel").performClick()
        assertEquals(1, dismissed)
    }

    @Test
    fun `link dialog hides warning when anchor matches url`() {
        show {
            TerminalLinkDialog(
                target = LinkTarget("https://example.com", "https://example.com"),
                onDismiss = {},
                onOpen = {},
            )
        }
        rule.onNodeWithTag("ssh-link-url").assertExists()
        rule.onNodeWithTag("ssh-link-warning").assertDoesNotExist()
    }

    @Test
    fun `help screen contains the terminal guidance sections`() {
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    SshHelpScreen()
                }
            }
        }
        rule.onNodeWithTag("ssh-help-screen").assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_help_section_keys)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_help_section_copy)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_help_section_display)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_help_section_sync)).assertExists()
    }
}
