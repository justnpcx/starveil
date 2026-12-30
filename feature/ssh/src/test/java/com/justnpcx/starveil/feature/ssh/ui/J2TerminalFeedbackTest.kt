package com.justnpcx.starveil.feature.ssh.ui

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.NodeRef
import com.justnpcx.starveil.core.model.SshDialContract
import com.justnpcx.starveil.core.model.SshInEndpoint
import com.justnpcx.starveil.core.model.SshKsMode
import com.justnpcx.starveil.core.model.SshProxyContract
import com.justnpcx.starveil.core.model.SshProxyState
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.connect.RouteSnapshot
import com.justnpcx.starveil.feature.ssh.connect.SshRoute
import com.justnpcx.starveil.feature.ssh.crypto.SecretCipher
import com.justnpcx.starveil.feature.ssh.data.SshDatabase
import com.justnpcx.starveil.feature.ssh.data.SshStore
import com.justnpcx.starveil.feature.ssh.prefs.TerminalPrefsStore
import com.justnpcx.starveil.feature.ssh.session.SessionPhase
import com.justnpcx.starveil.feature.ssh.session.SessionUi
import com.justnpcx.starveil.feature.ssh.session.SshConnectionManager
import com.justnpcx.starveil.feature.ssh.session.SshSessionPlatform
import com.justnpcx.starveil.feature.ssh.ui.terminal.TerminalSettingsScreen
import java.io.File
import java.net.Socket
import org.connectbot.terminal.NoopTerminalEmulator
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * z71 J2: terminal disconnect / paste failures now surface as snackbars
 * instead of silent returns or toasts.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    sdk = [34],
    qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi",
    application = android.app.Application::class,
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class J2TerminalFeedbackTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir") ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.22-j-20261230").apply { mkdirs() }
    }

    private lateinit var db: SshDatabase
    private lateinit var manager: SshConnectionManager
    private lateinit var viewModel: TerminalViewModel

    private class PlainCipher : SecretCipher {
        override fun wrap(plain: ByteArray): ByteArray = plain
        override fun unwrap(blob: ByteArray): ByteArray = blob
    }

    private class Proxy : SshProxyContract {
        override val proxyState = MutableStateFlow(SshProxyState.Stopped)
        override val ksMode = MutableStateFlow(SshKsMode.Off)
        override fun nodes(): List<NodeRef> = emptyList()
        override suspend fun requestStartProxy(): Boolean = false
        override fun protectSocket(socket: Socket): Boolean = true
    }

    private class Dial : SshDialContract {
        override fun sshInEndpoint(): SshInEndpoint? = null
    }

    private class Platform : SshSessionPlatform {
        override fun startForegroundService() = Unit
        override suspend fun awaitNetworkAvailable() = Unit
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SshDatabase::class.java)
            .addCallback(SshDatabase.seedCallback("TestPhone", { 1_000L }))
            .allowMainThreadQueries()
            .build()
        val store = SshStore(db, PlainCipher(), clock = { 5_000L })
        manager = SshConnectionManager(store, Proxy(), Dial(), Platform())
        val prefsStore = TerminalPrefsStore(
            File(context.cacheDir, "j2-terminal-prefs-${System.nanoTime()}.preferences_pb"),
        )
        viewModel = TerminalViewModel(
            manager = manager,
            store = store,
            prefsStore = prefsStore,
            savedStateHandle = SavedStateHandle(mapOf("hostUuid" to "missing-host")),
        )
        manager.seedSessionForTest(
            SessionUi(
                uuid = "j2-session",
                hostUuid = "missing-host",
                hostName = "prod-web",
                hostAddress = "10.0.0.10",
                username = "root",
                authMethod = "password",
                tmuxName = "",
                ordinal = 0,
                route = SshRoute.DIRECT,
                routeSnapshot = RouteSnapshot(SshRoute.DIRECT),
                phase = SessionPhase.CONNECTED,
                isCurrent = true,
            ),
        )
    }

    @After
    fun tearDown() {
        runCatching { manager.shutdownForTest() }
        db.close()
    }

    private fun render() {
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        TerminalScreen(viewModel = viewModel, onBack = {}, emulatorOverride = NoopTerminalEmulator())
                    }
                }
            }
        }
        rule.waitForIdle()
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

    @Test
    fun `disconnect confirm shows a disconnected snackbar`() {
        render()
        rule.onNodeWithTag("ssh-top-disconnect").performClick()
        rule.waitForIdle()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_disconnect_confirm_ok))
            .performClick()
        val expected = rule.activity.getString(R.string.ssh_terminal_status_disconnected)
        rule.waitUntil(5_000) {
            rule.onAllNodesWithText(expected).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("ssh-terminal-snackbar").assertExists()
        capture("j2-terminal-disconnect-1.0-zh-Hans-ltr-light")
    }

    @Test
    fun `empty clipboard paste failure shows a snackbar instead of staying silent`() {
        val clipboard = rule.activity.getSystemService(ClipboardManager::class.java)
        clipboard?.clearPrimaryClip()
        render()
        rule.onNodeWithTag("ssh-terminal-more").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-menu-paste").performClick()
        val expected = rule.activity.getString(R.string.ssh_toast_nothing_paste)
        rule.waitUntil(5_000) {
            rule.onAllNodesWithText(expected).fetchSemanticsNodes().isNotEmpty()
        }
        capture("j2-terminal-paste-empty-1.0-zh-Hans-ltr-light")
    }

    @Test
    fun `terminal settings no longer has the dead font family row and every row responds`() {
        var keepAliveClicks = 0
        var helpClicks = 0
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    TerminalSettingsScreen(
                        viewModel = viewModel,
                        onBack = {},
                        onOpenKeepAlive = { keepAliveClicks++ },
                        onOpenHelp = { helpClicks++ },
                    )
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-settings-font-family").assertDoesNotExist()

        val rows = listOf(
            "ssh-settings-font-size",
            "ssh-settings-color-scheme",
            "ssh-settings-keybar-preset",
            "ssh-settings-keybar-ctrlb",
            "ssh-settings-keybar-alt",
            "ssh-settings-osc52",
            "ssh-settings-keepalive",
            "ssh-settings-help",
            "ssh-settings-input-mode",
        )
        rows.forEach { tag ->
            rule.onNodeWithTag(tag).performScrollTo().assertExists()
        }

        val close = rule.activity.getString(R.string.ssh_close)
        // font size -> bottom sheet
        rule.onNodeWithTag("ssh-settings-font-size").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-font-sheet").assertExists()
        rule.onNodeWithTag("ssh-font-done").performClick()
        rule.waitForIdle()
        // color scheme -> dialog
        rule.onNodeWithTag("ssh-settings-color-scheme").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-color-dialog").assertExists()
        rule.onNodeWithText(close).performClick()
        rule.waitForIdle()
        // key bar preset -> dialog
        rule.onNodeWithTag("ssh-settings-keybar-preset").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-keybar-preset-dialog").assertExists()
        rule.onNodeWithText(close).performClick()
        rule.waitForIdle()
        // switches are toggleable rows and accept the tap
        listOf(
            "ssh-settings-keybar-ctrlb",
            "ssh-settings-keybar-alt",
            "ssh-settings-osc52",
        ).forEach { tag ->
            val node = rule.onNodeWithTag(tag).performScrollTo()
            node.assert(
                androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(
                    androidx.compose.ui.semantics.SemanticsProperties.ToggleableState,
                ),
            )
            node.performClick()
        }
        // keepalive / help callbacks
        rule.onNodeWithTag("ssh-settings-keepalive").performScrollTo().performClick()
        rule.onNodeWithTag("ssh-settings-help").performScrollTo().performClick()
        assertEquals(1, keepAliveClicks)
        assertEquals(1, helpClicks)
        // input mode -> dialog
        rule.onNodeWithTag("ssh-settings-input-mode").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-input-mode-dialog").assertExists()
        rule.onNodeWithText(close).performClick()
        rule.waitForIdle()
        capture("j2-terminal-settings-rows-1.0-zh-Hans-ltr-light")
    }
}
