package com.justnpcx.starveil.feature.ssh.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.connect.RouteSnapshot
import com.justnpcx.starveil.feature.ssh.connect.SshRoute
import com.justnpcx.starveil.feature.ssh.session.ConnectStep
import com.justnpcx.starveil.feature.ssh.session.SessionPhase
import com.justnpcx.starveil.feature.ssh.session.SessionUi
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * C-6 supplementary renders for the transient connecting frames that cannot be
 * frozen on a real device: PREFLIGHT only waits while a modal password dialog
 * covers the card, and the KEY / 2FA auth branches need key vault / 2FA hosts.
 * The remaining connecting steps and all exception/session frames were captured
 * on the Fire TV (see docs/evidence/ssh/C/evidence.md [C-6]).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SshStateFramesTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/evidence/ssh/C/c6").apply { mkdirs() }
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

    private fun session(authMethod: String, step: ConnectStep) = SessionUi(
        uuid = "s1",
        hostUuid = "h1",
        hostName = "example.com",
        hostAddress = "example.com",
        username = "user",
        authMethod = authMethod,
        tmuxName = "starveil",
        ordinal = 1,
        route = SshRoute.DIRECT,
        routeSnapshot = RouteSnapshot(SshRoute.DIRECT),
        phase = SessionPhase.CONNECTING,
        step = step,
        isCurrent = true,
    )

    private fun render(session: SessionUi) {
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
                    )
                }
            }
        }
    }

    @Test
    fun `preflight frame marks step one active for password hosts`() {
        render(session("password", ConnectStep.PREFLIGHT))
        rule.onNodeWithTag("ssh-connecting-frame").assertExists()
        rule.onNodeWithTag("ssh-step-preflight").assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_auth_branch_password)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_connecting_title)).assertExists()
        capture("connect-step-preflight-password-en-360dp")
    }

    @Test
    fun `key login branch names public key verification without password wording`() {
        render(session("key", ConnectStep.AUTH))
        val branch = rule.activity.getString(R.string.ssh_auth_branch_key)
        rule.onNodeWithText(branch).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_auth_branch_password)).assertDoesNotExist()
        capture("connect-step-auth-key-branch-en-360dp")
    }

    @Test
    fun `password plus 2fa branch mentions both prompts`() {
        render(session("password_2fa", ConnectStep.AUTH))
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_auth_branch_2fa)).assertExists()
        capture("connect-step-auth-2fa-branch-en-360dp")
    }
}
