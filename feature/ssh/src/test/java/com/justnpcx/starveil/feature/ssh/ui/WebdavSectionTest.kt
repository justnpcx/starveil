package com.justnpcx.starveil.feature.ssh.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.sync.WebdavBlockReason
import com.justnpcx.starveil.feature.ssh.sync.WebdavRoute
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WebdavSectionTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun show(scroll: Boolean = true, content: @Composable () -> Unit) {
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg),
                ) {
                    if (scroll) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                        ) {
                            content()
                        }
                    } else {
                        content()
                    }
                }
            }
        }
    }

    @Test
    fun `webdav group renders config status route and actions`() {
        var edit = 0
        var test = 0
        var syncNow = 0
        var autoToggle: Boolean? = null
        var clearOld = 0
        show {
            WebdavSection(
                ui = SyncViewModel.UiState(
                    configured = true,
                    unlocked = true,
                    webdavConfigured = true,
                    webdavUrl = "https://dav.example.com/dav",
                    webdavUsername = "alice",
                    webdavAutoSync = true,
                    webdavLastSyncAt = 1_700_000_000_000L,
                    webdavLastResult = "ok@direct",
                    webdavHeadRev = 4,
                    webdavRoute = WebdavRoute.Direct,
                ),
                busy = false,
                onEditConfig = { edit++ },
                onTest = { test++ },
                onSyncNow = { syncNow++ },
                onAutoSyncToggle = { autoToggle = it },
                onForcePull = {},
                onForceUpload = {},
                onClearOld = { clearOld++ },
            )
        }
        rule.onNodeWithTag("ssh-webdav-group").assertExists()
        rule.onNodeWithTag("ssh-webdav-url").assertTextContains("https://dav.example.com/dav", substring = true)
        rule.onNodeWithTag("ssh-webdav-username").assertTextContains("alice", substring = true)
        rule.onNodeWithTag("ssh-webdav-password")
            .assertTextContains(rule.activity.getString(R.string.ssh_webdav_password_saved), substring = true)
        rule.onNodeWithTag("ssh-webdav-status-text").assertTextContains("rev 4", substring = true)
        rule.onNodeWithTag("ssh-webdav-route").performScrollTo()
            .assertTextContains(rule.activity.getString(R.string.ssh_webdav_route_direct))
        rule.onNodeWithTag("ssh-webdav-footnote").performScrollTo().assertExists()
        rule.onNodeWithTag("ssh-webdav-url").performScrollTo().performClick()
        assertEquals(1, edit)
        rule.onNodeWithTag("ssh-webdav-test").performScrollTo().performClick()
        assertEquals(1, test)
        rule.onNodeWithTag("ssh-webdav-sync-now").performScrollTo().performClick()
        assertEquals(1, syncNow)
        rule.onNodeWithTag("ssh-webdav-auto-switch").performScrollTo().performClick()
        assertEquals(false, autoToggle)
        rule.onNodeWithTag("ssh-webdav-clear-old").performScrollTo().performClick()
        assertEquals(1, clearOld)
    }

    @Test
    fun `blocked route shows explicit matrix message`() {
        show {
            WebdavSection(
                ui = SyncViewModel.UiState(
                    configured = true,
                    unlocked = true,
                    webdavConfigured = true,
                    webdavLastResult = "failed:blocked@blocked",
                    webdavFailed = true,
                    webdavRoute = WebdavRoute.Blocked(WebdavBlockReason.KS_BLOCKED_NO_PROXY),
                ),
                busy = false,
                onEditConfig = {},
                onTest = {},
                onSyncNow = {},
                onAutoSyncToggle = {},
                onForcePull = {},
                onForceUpload = {},
                onClearOld = {},
            )
        }
        rule.onNodeWithTag("ssh-webdav-route").performScrollTo()
            .assertTextContains(rule.activity.getString(R.string.ssh_webdav_route_blocked_ks))
        rule.onNodeWithTag("ssh-webdav-status-text")
            .assertTextContains(rule.activity.getString(R.string.ssh_webdav_fail_blocked), substring = true)
        rule.onNodeWithTag("ssh-webdav-paused-card").assertDoesNotExist()
    }

    @Test
    fun `paused card shows explicit warning reason and both actions`() {
        var forcePull = 0
        var forceUpload = 0
        show {
            WebdavSection(
                ui = SyncViewModel.UiState(
                    configured = true,
                    unlocked = true,
                    webdavConfigured = true,
                    webdavLastResult = "paused:rollback@direct",
                    pausedHeadRev = 2,
                    pausedHeadHash = "a".repeat(64),
                    pausedReason = "rollback",
                    webdavRoute = WebdavRoute.Direct,
                ),
                busy = false,
                onEditConfig = {},
                onTest = {},
                onSyncNow = {},
                onAutoSyncToggle = {},
                onForcePull = { forcePull++ },
                onForceUpload = { forceUpload++ },
                onClearOld = {},
            )
        }
        rule.onNodeWithTag("ssh-webdav-paused-card").performScrollTo().assertExists()
        rule.onNodeWithTag("ssh-webdav-paused-body")
            .assertTextContains(rule.activity.getString(R.string.ssh_webdav_paused_body))
        rule.onNodeWithTag("ssh-webdav-paused-reason")
            .assertTextContains(rule.activity.getString(R.string.ssh_webdav_paused_reason_rollback))
        rule.onNodeWithTag("ssh-webdav-force-pull").performScrollTo().performClick()
        assertEquals(1, forcePull)
        rule.onNodeWithTag("ssh-webdav-force-upload").performScrollTo().performClick()
        assertEquals(1, forceUpload)
    }

    @Test
    fun `object missing paused state hides forced pull and keeps forced upload`() {
        show {
            WebdavSection(
                ui = SyncViewModel.UiState(
                    configured = true,
                    unlocked = true,
                    webdavConfigured = true,
                    pausedHeadRev = 2,
                    pausedHeadHash = "b".repeat(64),
                    pausedReason = "object_missing",
                    webdavRoute = WebdavRoute.Direct,
                ),
                busy = false,
                onEditConfig = {},
                onTest = {},
                onSyncNow = {},
                onAutoSyncToggle = {},
                onForcePull = {},
                onForceUpload = {},
                onClearOld = {},
            )
        }
        rule.onNodeWithTag("ssh-webdav-force-pull").assertDoesNotExist()
        rule.onNodeWithTag("ssh-webdav-force-pull-unavailable").performScrollTo().assertExists()
        rule.onNodeWithTag("ssh-webdav-force-upload").performScrollTo().assertExists()
    }

    @Test
    fun `config form shows error and edits url username`() {
        val url = mutableStateOf("https://dav.example.com/dav")
        val username = mutableStateOf("alice")
        val password = mutableStateOf("")
        var toggled = 0
        show(scroll = false) {
            WebdavConfigForm(
                url = url.value,
                username = username.value,
                password = password.value,
                visible = false,
                error = "invalid",
                onUrlChange = { url.value = it },
                onUsernameChange = { username.value = it },
                onPasswordChange = { password.value = it },
                onToggleVisible = { toggled++ },
            )
        }
        rule.onNodeWithTag("ssh-webdav-config-error").assertTextContains("invalid")
        rule.onNodeWithTag("ssh-webdav-config-url").assertTextContains("https://dav.example.com/dav")
        rule.onNodeWithTag("ssh-webdav-config-username").assertTextContains("alice")
        rule.onNodeWithTag("ssh-webdav-config-url").performTextReplacement("https://new.example/dav")
        rule.onNodeWithTag("ssh-webdav-config-username").performTextReplacement("bob")
        assertEquals("https://new.example/dav", url.value)
        assertEquals("bob", username.value)
        rule.onNodeWithTag("ssh-password-toggle").performClick()
        assertEquals(1, toggled)
        assertEquals(null, webdavSavePassword(""))
        assertEquals("secret", webdavSavePassword("secret"))
    }
}
