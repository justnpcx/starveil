package com.justnpcx.starveil.feature.ssh.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.ssh.R
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlaceholdersTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun show(content: @Composable (onBack: () -> Unit) -> Unit, onBack: () -> Unit = {}) {
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg),
                ) {
                    content(onBack)
                }
            }
        }
    }

    @Test
    fun `sync placeholder states the later segment and closes`() {
        var closed = false
        show({ SyncPlaceholderScreen(onBack = { closed = true }) })
        rule.onNodeWithTag("ssh-placeholder-body").assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_placeholder_sync_title)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_close)).performClick()
        assertTrue(closed)
    }

    @Test
    fun `connect placeholder states the later segment`() {
        show({ ConnectPlaceholderScreen(onBack = {}) })
        rule.onNodeWithTag("ssh-placeholder-body").assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_placeholder_connect_title)).assertExists()
    }

    @Test
    fun `keepalive help and terminal settings placeholders render`() {
        show({ KeepAlivePlaceholderScreen(onBack = {}) })
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_placeholder_keepalive_title)).assertExists()
    }

    @Test
    fun `help placeholder renders`() {
        show({ HelpPlaceholderScreen(onBack = {}) })
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_placeholder_help_title)).assertExists()
    }

    @Test
    fun `terminal settings placeholder renders`() {
        show({ TerminalSettingsPlaceholderScreen(onBack = {}) })
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_placeholder_terminal_settings_title)).assertExists()
    }
}
