package com.justnpcx.starveil.feature.ssh.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.ThemeColor
import com.justnpcx.starveil.core.ui.theme.ProvideTerminalTheme
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.ssh.data.SshHostEntity
import com.justnpcx.starveil.feature.ssh.data.SshKeyEntity
import com.justnpcx.starveil.feature.ssh.data.SshSnippetEntity
import com.justnpcx.starveil.feature.ssh.sftp.SftpEntry
import com.justnpcx.starveil.feature.ssh.ui.terminal.TerminalTopBar
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * z71 I1: SSH surfaces keep long names, commands, file names and addresses on
 * one line with an ellipsis (tail for names, middle for addresses) while the
 * trailing chevron/actions/disconnect stay pinned and row heights do not grow.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class I1SshEllipsisTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val root: File by lazy {
        File(System.getProperty("starveil.rootDir") ?: error("starveil.rootDir is not set"))
    }

    private val outDir: File by lazy {
        File(root, "docs/recordings/1.0.22-i-20261229").apply { mkdirs() }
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

    private fun bounds(tag: String) = rule.onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot()

    private fun textLayout(tag: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithTag(tag, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.first()
    }

    private fun fullText(tag: String): String {
        val node = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
        val described = node.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }
        if (described.isNotEmpty()) return described.joinToString("")
        return node.config.getOrElse(SemanticsProperties.Text) { emptyList() }.joinToString("") { it.text }
    }

    private fun host(uuid: String, name: String, address: String) = SshHostEntity(
        uuid = uuid,
        name = name,
        address = address,
        username = "deploy",
        groupUuid = null,
        lastConnectedAt = null,
        route = "node",
        nodeName = "Tokyo-Edge-01",
    )

    private fun renderHosts(
        hosts: List<SshHostEntity>,
        scale: Float = 1f,
        dark: Boolean = false,
        black: Boolean = false,
        theme: ThemeColor = ThemeColor.INK_BLUE,
        rtl: Boolean = false,
    ) {
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = dark, pureBlack = black, themeColor = theme) {
                CompositionLocalProvider(
                    LocalDensity provides Density(base.density, scale),
                    LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                ) {
                    Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        HostListContent(
                            hosts = hosts,
                            groups = emptyList(),
                            keyCount = 1,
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
        rule.waitForIdle()
    }

    @Test
    fun `host rows keep long names and addresses on one line with stable height`() {
        val long = host(
            "long",
            "prod-web-超长主机名用于验证单行省略与尾部箭头固定",
            "edge-gateway-very-long-internal-hostname.example.com",
        )
        val short = host("short", "生产数据库", "10.0.0.11")
        renderHosts(listOf(short, long))

        val longRow = bounds("ssh-host-row-long")
        val shortRow = bounds("ssh-host-row-short")
        assertEquals(
            "long and short host rows share one height",
            (shortRow.bottom - shortRow.top).value,
            (longRow.bottom - longRow.top).value,
            0.6f,
        )
        val name = textLayout("ssh-host-name-long")
        assertEquals("host name one line", 1, name.lineCount)
        assertTrue("host name tail ellipsis", name.isLineEllipsized(0))
        val subtitle = textLayout("ssh-host-subtitle-text-long")
        assertEquals("host subtitle one line", 1, subtitle.lineCount)
        val shown = subtitle.layoutInput.text.text
        val full = fullText("ssh-host-subtitle-text-long")
        assertTrue("subtitle middle ellipsis: $shown", shown.contains("…"))
        assertTrue("subtitle keeps the address head: $shown", shown.startsWith("deploy@edge"))
        assertTrue("subtitle keeps the time tail: $shown", shown.endsWith(full.takeLast(4)))
        capture("i1-host-row-1.0-zh-Hans-ltr-light-inkblue")
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
    fun `host rows capture english dark`() {
        renderHosts(
            listOf(host("long", "prod-web-with-a-very-long-display-name-for-ellipsis", "edge-gateway-very-long-internal-hostname.example.com")),
            dark = true,
        )
        capture("i1-host-row-1.0-en-ltr-dark-inkblue")
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
    fun `host rows capture zh Hant pure black clay`() {
        renderHosts(
            listOf(host("long", "正式環境-超長主機名稱用於驗證單行省略與尾端箭頭", "edge-gateway-very-long-internal-hostname.example.com")),
            black = true,
            theme = ThemeColor.CLAY,
        )
        capture("i1-host-row-1.0-zh-Hant-ltr-black-clay")
    }

    @Test
    fun `host rows capture forced rtl moss green`() {
        renderHosts(
            listOf(host("long", "prod-web-超长主机名用于验证单行省略与尾部箭头固定", "edge-gateway-very-long-internal-hostname.example.com")),
            theme = ThemeColor.MOSS_GREEN,
            rtl = true,
        )
        capture("i1-host-row-1.0-zh-Hans-rtl-light-mossgreen")
    }

    @Test
    fun `keyvault key names and metadata stay one line with ellipsis and stable height`() {
        val shortKey = SshKeyEntity(
            uuid = "short",
            name = "工作笔记本",
            algorithm = "ed25519",
            publicKey = "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAITest",
            fingerprint = "SHA256:abcdef",
            createdAt = 1L,
        )
        val longKey = SshKeyEntity(
            uuid = "long",
            name = "工作笔记本-超长密钥名称用于验证单行省略与元数据行高稳定",
            algorithm = "ed25519",
            publicKey = "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAITestKeyMaterialVeryLongValue",
            fingerprint = "SHA256:abcdef1234567890abcdef1234567890abcdef1234567890",
            createdAt = 2L,
        )
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    KeyvaultContent(
                        keys = listOf(shortKey, longKey),
                        hosts = emptyList(),
                        onGenerate = { _, _, done -> done(true) },
                        onDelete = { _, done -> done(true) },
                    )
                }
            }
        }
        rule.waitForIdle()
        val shortRow = bounds("ssh-key-row-short")
        val longRow = bounds("ssh-key-row-long")
        assertEquals(
            "key row height stays stable",
            (shortRow.bottom - shortRow.top).value,
            (longRow.bottom - longRow.top).value,
            0.6f,
        )
        val name = textLayout("ssh-key-name-long")
        assertEquals("key name one line", 1, name.lineCount)
        assertTrue("key name tail ellipsis", name.isLineEllipsized(0))
        val meta = textLayout("ssh-key-meta-long")
        assertEquals("key metadata one line", 1, meta.lineCount)
        assertTrue("key metadata ellipsized", meta.isLineEllipsized(0))
        capture("i1-keyvault-1.0-zh-Hans-ltr-light-inkblue")
    }

    @Test
    fun `command names and command text stay one line with tag pinned`() {
        val short = SshSnippetEntity(uuid = "short", name = "ls", command = "ls -la", scope = "global")
        val long = SshSnippetEntity(
            uuid = "long",
            name = "常用命令-超长名称用于验证单行省略与标签胶囊固定",
            command = "journalctl -u starveil-kernel --since '2 hours ago' --no-pager | tail -n 200",
            scope = "global",
        )
        rule.setContent {
            StarveilTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    SshCommandsSheet(
                        snippets = listOf(short, long),
                        hostUuid = null,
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
        val shortRow = bounds("ssh-command-row-short")
        val longRow = bounds("ssh-command-row-long")
        assertEquals(
            "command row height stays stable",
            (shortRow.bottom - shortRow.top).value,
            (longRow.bottom - longRow.top).value,
            0.6f,
        )
        val name = textLayout("ssh-command-name-long")
        assertEquals("command name one line", 1, name.lineCount)
        assertTrue("command name tail ellipsis", name.isLineEllipsized(0))
        val text = textLayout("ssh-command-text-long")
        assertEquals("command text one line", 1, text.lineCount)
        assertTrue("command text ellipsized", text.isLineEllipsized(0))
        val tag = bounds("ssh-command-tag-long")
        assertTrue("tag capsule stays inside the row", tag.right.value <= longRow.right.value + 0.6f)
        capture("i1-commands-1.0-zh-Hans-ltr-light-inkblue")
    }

    @Test
    fun `sftp long file names and breadcrumb stay single line with actions pinned`() {
        val shortFile = SftpEntry("a.txt", isDirectory = false, size = 10L)
        val longFile = SftpEntry(
            "release-build-artifacts-very-long-file-name-2026-12-29.tar.gz",
            isDirectory = false,
            size = 4096L,
        )
        rule.setContent {
            ProvideTerminalTheme("dark") {
                Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    SftpScreenContent(
                        state = SftpUiState(
                            hostName = "target",
                            connected = true,
                            path = "/home/deploy/projects/starveil/very-long-directory-name/builds/current",
                            entries = listOf(shortFile, longFile),
                        ),
                        onBack = {},
                        onRetry = {},
                        onEnter = {},
                        onNavigate = {},
                        onUp = {},
                        onToggleHidden = {},
                        onUpload = {},
                        onDownload = { _, _ -> },
                        onMkdir = {},
                        onRename = { _, _ -> },
                        onDelete = {},
                        onCancelTransfer = {},
                        onConfirmOverwrite = {},
                        onDismissError = {},
                    )
                }
            }
        }
        rule.waitForIdle()
        val shortRow = bounds("ssh-sftp-entry-a.txt")
        val longRow = bounds("ssh-sftp-entry-${longFile.name}")
        assertEquals(
            "sftp row height stays stable",
            (shortRow.bottom - shortRow.top).value,
            (longRow.bottom - longRow.top).value,
            0.6f,
        )
        val name = textLayout("ssh-sftp-entry-name-${longFile.name}")
        assertEquals("sftp file name one line", 1, name.lineCount)
        assertTrue("sftp file name tail ellipsis", name.isLineEllipsized(0))
        val action = bounds("ssh-sftp-action-${longFile.name}")
        assertTrue("row action stays inside the row", action.right.value <= longRow.right.value + 0.6f)
        val crumbRoots = rule.onAllNodes(hasTestTag("ssh-sftp-crumb-0"), useUnmergedTree = true)
            .fetchSemanticsNodes().size
        assertEquals("breadcrumb starts with its root crumb", 1, crumbRoots)
        val crumb = textLayout("ssh-sftp-crumb-1")
        assertEquals("breadcrumb crumb stays one line", 1, crumb.lineCount)
        capture("i1-sftp-1.0-zh-Hans-ltr-light-inkblue")
    }

    @Test
    fun `terminal top bar title stays single line with disconnect pinned`() {
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                ProvideTerminalTheme("dark") {
                    Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        TerminalTopBar(
                            hostName = "prod-web-超长主机名用于验证顶栏标题单行省略",
                            statusText = "已连接",
                            connected = true,
                            routeText = "指定节点 · Tokyo-Edge-01",
                            userAtAddress = "deploy@edge-gateway-very-long-internal-hostname.example.com",
                            hasSession = true,
                            onBack = {},
                            onDisconnect = {},
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val title = textLayout("ssh-terminal-hostname")
        assertEquals("terminal title one line", 1, title.lineCount)
        assertTrue("terminal title tail ellipsis", title.isLineEllipsized(0))
        val sub = textLayout("ssh-terminal-subline")
        assertEquals("terminal subline one line", 1, sub.lineCount)
        assertTrue("terminal subline ellipsized", sub.isLineEllipsized(0))
        val bar = bounds("ssh-terminal-topbar")
        val disconnect = bounds("ssh-top-disconnect")
        assertTrue("disconnect stays inside the bar", disconnect.right.value <= bar.right.value + 0.6f)
        assertEquals("terminal bar stays 52dp at 1.0", 52f, (bar.bottom - bar.top).value, 0.6f)
        capture("i1-terminal-1.0-zh-Hans-ltr-light-inkblue")
    }
}
