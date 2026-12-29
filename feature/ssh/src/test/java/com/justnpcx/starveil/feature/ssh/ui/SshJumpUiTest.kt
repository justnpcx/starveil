package com.justnpcx.starveil.feature.ssh.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.connect.AuthFailure
import com.justnpcx.starveil.feature.ssh.connect.JumpReason
import com.justnpcx.starveil.feature.ssh.connect.RouteSnapshot
import com.justnpcx.starveil.feature.ssh.connect.SshRoute
import com.justnpcx.starveil.feature.ssh.session.ConnectStep
import com.justnpcx.starveil.feature.ssh.session.SessionError
import com.justnpcx.starveil.feature.ssh.session.SessionPhase
import com.justnpcx.starveil.feature.ssh.session.SessionUi
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SshJumpUiTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun render(error: SessionError, onEdit: () -> Unit = {}) {
        val session = SessionUi(
            uuid = "s1",
            hostUuid = "h1",
            hostName = "target",
            hostAddress = "10.0.0.10",
            username = "user",
            authMethod = "password",
            tmuxName = "starveil",
            ordinal = 1,
            route = SshRoute.DIRECT,
            routeSnapshot = RouteSnapshot(SshRoute.DIRECT),
            jumpHostNames = listOf("jump-a"),
            phase = SessionPhase.FAILED,
            error = error,
            permanent = true,
            isCurrent = true,
        )
        rule.setContent {
            StarveilTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    TerminalContent(
                        session = session,
                        notificationsEnabled = true,
                        onShowInteraction = {},
                        onCancelReconnect = {},
                        onImmediateReconnect = {},
                        onManualRetry = {},
                        onRetry = {},
                        onRestore = {},
                        onAbandon = {},
                        onEndSession = {},
                        onSendLine = { _, _ -> },
                        onOpenNotificationSettings = {},
                        onOpenEdit = { onEdit() },
                    )
                }
            }
        }
    }

    @Test
    fun `jump blocked error guides to edit host`() {
        var edited = false
        render(
            SessionError.JumpBlocked(JumpReason.MISSING, 1, null, "deleted-uuid"),
            onEdit = { edited = true },
        )
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_error_jump_title)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_jump_err_missing)).assertExists()
        rule.onNodeWithTag("ssh-error-edit").performClick()
        rule.waitForIdle()
        assertTrue(edited)
    }

    @Test
    fun `hop failure names hop and step plus cause`() {
        render(
            SessionError.HopFailure(
                hopIndex = 2,
                hopName = "jump-b",
                step = ConnectStep.AUTH,
                cause = SessionError.Auth(AuthFailure.ServerRejected),
            ),
        )
        rule.onNodeWithText("Hop 2 (jump-b) failed").assertExists()
        rule.onNodeWithTag("ssh-error-detail").assertExists()
    }
}
