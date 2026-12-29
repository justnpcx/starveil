package com.justnpcx.starveil.feature.ssh.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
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
import com.justnpcx.starveil.core.ui.theme.ProvideTerminalTheme
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.crypto.SecretCipher
import com.justnpcx.starveil.feature.ssh.data.HostSaveRequest
import com.justnpcx.starveil.feature.ssh.data.SshDatabase
import com.justnpcx.starveil.feature.ssh.data.SshStore
import com.justnpcx.starveil.feature.ssh.prefs.TerminalPrefsStore
import com.justnpcx.starveil.feature.ssh.session.SshConnectionManager
import com.justnpcx.starveil.feature.ssh.session.SshSessionPlatform
import com.justnpcx.starveil.feature.ssh.sftp.SftpEntry
import com.justnpcx.starveil.feature.ssh.ui.terminal.TerminalSettingsScreen
import java.io.File
import java.net.Socket
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * z71 E1: the seven terminal pages share the secondary-page title law —
 * 52dp bar, bare 44×44 back chevron at x=4 (20dp container at x=16), title
 * at x=56 in 22sp SemiBold, and the first element 12dp below the bar.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    sdk = [34],
    qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi",
    application = android.app.Application::class,
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TerminalSubpagesETest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.22-e-20261229").apply { mkdirs() }
    }

    private lateinit var db: SshDatabase
    private lateinit var store: SshStore
    private lateinit var manager: SshConnectionManager
    private lateinit var prefsStore: TerminalPrefsStore
    private lateinit var hostUuid: String
    private lateinit var viewModel: TerminalViewModel

    private class EPlainCipher : SecretCipher {
        override fun wrap(plain: ByteArray): ByteArray = plain
        override fun unwrap(blob: ByteArray): ByteArray = blob
    }

    private class EProxy : SshProxyContract {
        override val proxyState = MutableStateFlow(SshProxyState.Stopped)
        override val ksMode = MutableStateFlow(SshKsMode.Off)
        override fun nodes(): List<NodeRef> = emptyList()
        override suspend fun requestStartProxy(): Boolean = false
        override fun protectSocket(socket: Socket): Boolean = true
    }

    private class EDial : SshDialContract {
        override fun sshInEndpoint(): SshInEndpoint? = null
    }

    private class EPlatform : SshSessionPlatform {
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
        store = SshStore(db, EPlainCipher(), clock = { 5_000L })
        manager = SshConnectionManager(store, EProxy(), EDial(), EPlatform())
        prefsStore = TerminalPrefsStore(File(context.cacheDir, "e-terminal-prefs-${System.nanoTime()}.preferences_pb"))
        hostUuid = runBlocking {
            store.saveHost(
                HostSaveRequest(
                    name = "prod-web",
                    address = "10.0.0.10",
                    port = 22,
                    username = "root",
                    authMethod = "password",
                    newPassword = "secret",
                ),
            ).uuid
        }
        viewModel = TerminalViewModel(
            manager = manager,
            store = store,
            prefsStore = prefsStore,
            savedStateHandle = SavedStateHandle(mapOf("hostUuid" to hostUuid)),
        )
    }

    @After
    fun tearDown() {
        runCatching { manager.shutdownForTest() }
        db.close()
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

    private fun assertNear(message: String, expected: Float, actual: Float) {
        assertEquals(message, expected, actual, 1f)
    }

    private fun titleLayout(tag: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithTag(tag, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.first()
    }

    private data class Page(
        val key: String,
        val barTag: String,
        val backTag: String,
        val titleTag: String,
        val firstTag: String? = null,
        val firstTextRes: Int? = null,
    )

    private val pages = listOf(
        Page("terminal", "ssh-terminal-topbar", "ssh-terminal-back", "ssh-terminal-hostname", firstTag = "ssh-terminal-toolbar"),
        Page("sftp", "ssh-subpage-topbar", "ssh-sftp-back", "ssh-subpage-title", firstTag = "ssh-sftp-breadcrumb"),
        Page("forward", "ssh-subpage-topbar", "ssh-forward-back", "ssh-subpage-title", firstTag = "ssh-forward-hint"),
        Page("pairing", "ssh-subpage-topbar", "ssh-pairing-back", "ssh-subpage-title", firstTag = "ssh-pairing-host-card"),
        Page("settings", "ssh-subpage-topbar", "ssh-settings-back", "ssh-subpage-title", firstTextRes = R.string.ssh_settings_group_clipboard),
        Page("keepalive", "ssh-subpage-topbar", "ssh-keepalive-back", "ssh-subpage-title", firstTag = "ssh-keepalive-first-card"),
        Page("help", "ssh-subpage-topbar", "ssh-help-back", "ssh-subpage-title", firstTag = "ssh-help-first-card"),
    )

    @Composable
    private fun pageContent(index: Int) {
        when (index) {
            0 -> TerminalScreen(viewModel = viewModel, onBack = {})
            1 -> SftpScreenContent(
                state = SftpUiState(
                    hostName = "prod-web",
                    connected = true,
                    path = "/home/svtest",
                    entries = listOf(
                        SftpEntry("docs", true, mtimeSeconds = 1_700_000_000),
                        SftpEntry("report.bin", false, size = 2048, mtimeSeconds = 1_700_000_000),
                    ),
                ),
                onBack = {},
                onRetry = {},
                onEnter = {},
                onNavigate = {},
                onUp = {},
                onToggleHidden = {},
                onUpload = { _: List<Uri> -> },
                onDownload = { _: Uri, _: SftpEntry -> },
                onMkdir = {},
                onRename = { _, _ -> },
                onDelete = {},
                onCancelTransfer = {},
                onConfirmOverwrite = {},
                onDismissError = {},
            )
            2 -> ForwardScreenContent(
                hostUuid = hostUuid,
                state = ForwardUiState(hostName = "prod-web", connected = true, rules = emptyList()),
                onBack = {},
                onSave = {},
                onToggleEnabled = { _, _ -> },
                onSetBindLan = { _, _ -> },
                onDelete = {},
                onClearError = {},
            )
            3 -> PairingScreenContent(state = PairingUiState(), onBack = {})
            4 -> TerminalSettingsScreen(viewModel = viewModel, onBack = {})
            5 -> SshKeepAliveScreen(onBack = {})
            else -> SshHelpScreen(onBack = {})
        }
    }

    @Test
    fun `seven terminal pages measure the 52 plus 12 title law`() {
        var index by mutableIntStateOf(0)
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                ProvideTerminalTheme("dark") {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        pageContent(index)
                    }
                }
            }
        }
        for (i in pages.indices) {
            val page = pages[i]
            index = i
            rule.waitForIdle()
            val bar = rule.onNodeWithTag(page.barTag).getUnclippedBoundsInRoot()
            assertNear("${page.key} bar height", 52f, (bar.bottom - bar.top).value)
            val back = rule.onNodeWithTag(page.backTag).getUnclippedBoundsInRoot()
            assertNear("${page.key} back hit left", 4f, back.left.value)
            assertNear("${page.key} back hit width", 44f, (back.right - back.left).value)
            assertNear("${page.key} back hit height", 44f, (back.bottom - back.top).value)
            val glyph = rule.onNodeWithTag("back-chevron", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            assertNear("${page.key} chevron container size", 20f, (glyph.right - glyph.left).value)
            assertNear("${page.key} chevron container x", 16f, glyph.left.value)
            val title = rule.onNodeWithTag(page.titleTag, useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            assertNear("${page.key} title x", 56f, title.left.value)
            val layout = titleLayout(page.titleTag)
            assertNear(
                "${page.key} title size",
                22f,
                layout.layoutInput.style.fontSize.value,
            )
            assertEquals(
                "${page.key} title weight",
                FontWeight.SemiBold,
                layout.layoutInput.style.fontWeight,
            )
            val first = if (page.firstTag != null) {
                rule.onNodeWithTag(page.firstTag).getUnclippedBoundsInRoot()
            } else {
                rule.onNodeWithText(rule.activity.getString(page.firstTextRes!!))
                    .getUnclippedBoundsInRoot()
            }
            assertNear("${page.key} bar→first gap", 12f, (first.top - bar.bottom).value)
            capture("e1-${page.key}-1.0-zh-Hans-ltr-dark")
            assertTrue("${page.key} captured", File(outDir, "e1-${page.key}-1.0-zh-Hans-ltr-light.png").exists())
        }
    }
}
