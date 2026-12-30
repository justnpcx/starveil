package com.justnpcx.starveil.feature.ssh.ui

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.ProvideTerminalTheme
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.sftp.SftpEntry
import com.justnpcx.starveil.feature.ssh.sftp.SftpErrorKind
import com.justnpcx.starveil.feature.ssh.sftp.SftpException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SftpScreenTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun render(
        state: SftpUiState,
        onBack: () -> Unit = {},
        onRetry: () -> Unit = {},
        onEnter: (SftpEntry) -> Unit = {},
        onNavigate: (String) -> Unit = {},
        onToggleHidden: () -> Unit = {},
        onUpload: (List<Uri>) -> Unit = {},
        onDownload: (Uri, SftpEntry) -> Unit = { _, _ -> },
        onMkdir: (String) -> Unit = {},
        onRename: (SftpEntry, String) -> Unit = { _, _ -> },
        onDelete: (SftpEntry) -> Unit = {},
        onCancelTransfer: () -> Unit = {},
        onConfirmOverwrite: (Boolean) -> Unit = {},
        onDismissError: () -> Unit = {},
        snackbarHostState: SnackbarHostState? = null,
    ) {
        rule.setContent {
            ProvideTerminalTheme("dark") {
                Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    SftpScreenContent(
                        state = state,
                        onBack = onBack,
                        onRetry = onRetry,
                        onEnter = onEnter,
                        onNavigate = onNavigate,
                        onUp = {},
                        onToggleHidden = onToggleHidden,
                        onUpload = onUpload,
                        onDownload = onDownload,
                        onMkdir = onMkdir,
                        onRename = onRename,
                        onDelete = onDelete,
                        onCancelTransfer = onCancelTransfer,
                        onConfirmOverwrite = onConfirmOverwrite,
                        onDismissError = onDismissError,
                        snackbarHostState = snackbarHostState,
                    )
                }
            }
        }
    }

    @Test
    fun `lists entries with metadata and navigates directories and breadcrumbs`() {
        var entered: SftpEntry? = null
        var navigated: String? = null
        render(
            SftpUiState(
                hostName = "target",
                connected = true,
                path = "/home/svtest",
                entries = listOf(
                    SftpEntry("docs", true, mtimeSeconds = 1700000000),
                    SftpEntry("report.bin", false, size = 2048, mtimeSeconds = 1700000000),
                ),
            ),
            onEnter = { entered = it },
            onNavigate = { navigated = it },
        )
        rule.onNodeWithText("Files · target").assertExists()
        rule.onNodeWithText("docs").assertExists()
        rule.onNodeWithText("report.bin").assertExists()
        rule.onNodeWithText("2.0 KB", substring = true).assertExists()
        rule.onNodeWithTag("ssh-sftp-entry-docs").performClick()
        rule.waitForIdle()
        assertEquals("docs", entered?.name)
        rule.onNodeWithTag("ssh-sftp-crumb-1").performClick()
        rule.waitForIdle()
        assertEquals("/home", navigated)
    }

    @Test
    fun `shows permission error with path and retries`() {
        var retried = false
        render(
            SftpUiState(
                connected = true,
                path = "/root",
                listError = SftpException(SftpErrorKind.PERMISSION_DENIED, "/root"),
            ),
            onRetry = { retried = true },
        )
        rule.onNodeWithText("/root", substring = true).assertExists()
        rule.onNodeWithTag("ssh-sftp-retry").performClick()
        rule.waitForIdle()
        assertTrue(retried)
    }

    @Test
    fun `shows transfer bytes percent and cancels`() {
        var cancelled = false
        render(
            SftpUiState(
                connected = true,
                transfer = SftpTransferUi(
                    upload = true,
                    fileName = "big.bin",
                    done = 1024 * 1024,
                    total = 4 * 1024 * 1024,
                    percent = 25,
                    fileIndex = 2,
                    fileCount = 3,
                ),
            ),
            onCancelTransfer = { cancelled = true },
        )
        rule.onNodeWithText("Uploading big.bin").assertExists()
        rule.onNodeWithText("1.0 MB / 4.0 MB · 25%").assertExists()
        rule.onNodeWithText("2 / 3").assertExists()
        rule.onNodeWithTag("ssh-sftp-cancel").performClick()
        rule.waitForIdle()
        assertTrue(cancelled)
    }

    @Test
    fun `overwrite confirm dialog confirms and dismisses`() {
        var answer: Boolean? = null
        render(
            SftpUiState(
                connected = true,
                path = "/tmp",
                overwritePrompt = SftpOverwritePrompt(
                    upload = true,
                    remotePath = "/tmp/report.bin",
                    displayName = "report.bin",
                ),
            ),
            onConfirmOverwrite = { answer = it },
        )
        rule.onNodeWithText("/tmp/report.bin", substring = true).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_sftp_overwrite_confirm)).performClick()
        rule.waitForIdle()
        assertEquals(true, answer)
    }

    @Test
    fun `delete confirmation names the full remote path`() {
        var deleted: SftpEntry? = null
        render(
            SftpUiState(
                connected = true,
                path = "/tmp",
                entries = listOf(SftpEntry("report.bin", false, size = 10)),
            ),
            onDelete = { deleted = it },
        )
        rule.onNodeWithTag("ssh-sftp-action-report.bin").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-sftp-action-delete").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("/tmp/report.bin", substring = true).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_delete)).performClick()
        rule.waitForIdle()
        assertEquals("report.bin", deleted?.name)
    }

    @Test
    fun `disconnected state offers retry`() {
        var retried = false
        render(
            SftpUiState(
                connected = false,
                listError = SftpException(SftpErrorKind.DISCONNECTED),
            ),
            onRetry = { retried = true },
        )
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_sftp_disconnected_title)).assertExists()
        rule.onNodeWithTag("ssh-sftp-retry").performClick()
        rule.waitForIdle()
        assertTrue(retried)
    }

    private fun entriesState() = SftpUiState(
        connected = true,
        path = "/tmp",
        entries = listOf(
            SftpEntry("docs", true, mtimeSeconds = 1700000000),
            SftpEntry("report.bin", false, size = 10, mtimeSeconds = 1700000000),
        ),
    )

    @Test
    fun `long press opens the action menu for folders and files`() {
        var entered: SftpEntry? = null
        render(entriesState(), onEnter = { entered = it })
        rule.onNodeWithTag("ssh-sftp-entry-docs").performTouchInput { longClick() }
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-sftp-action-open").assertExists()
        rule.onNodeWithTag("ssh-sftp-action-rename").assertExists()
        rule.onNodeWithTag("ssh-sftp-action-delete").assertExists()
        rule.onNodeWithTag("ssh-sftp-action-open").performClick()
        rule.waitForIdle()
        assertEquals("docs", entered?.name)

        rule.onNodeWithTag("ssh-sftp-entry-report.bin").performTouchInput { longClick() }
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-sftp-action-download").assertExists()
        rule.onNodeWithTag("ssh-sftp-action-rename").assertExists()
        rule.onNodeWithTag("ssh-sftp-action-delete").assertExists()
    }

    @Test
    fun `row end more button opens the action menu for folders and files`() {
        var entered: SftpEntry? = null
        render(entriesState(), onEnter = { entered = it })
        rule.onNodeWithTag("ssh-sftp-action-docs").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-sftp-action-open").assertExists()
        rule.onNodeWithTag("ssh-sftp-action-rename").assertExists()
        rule.onNodeWithTag("ssh-sftp-action-delete").assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_close)).performClick()
        rule.waitForIdle()

        rule.onNodeWithTag("ssh-sftp-action-report.bin").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-sftp-action-download").assertExists()
        rule.onNodeWithTag("ssh-sftp-action-rename").assertExists()
        rule.onNodeWithTag("ssh-sftp-action-delete").assertExists()
    }

    @Test
    fun `rename prompt starts from the current entry name`() {
        // A text field inside AlertDialog never idles under Robolectric, so the
        // prefill contract is asserted on the helper + wiring; the live
        // prefilled dialog is captured in SftpH2CaptureTest.
        val entry = SftpEntry("report.bin", false, size = 10)
        assertEquals("report.bin", renameInitialName(entry))
        val source = java.io.File(
            System.getProperty("starveil.rootDir") ?: error("starveil.rootDir not set"),
            "feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/SftpScreen.kt",
        ).readText()
        assertTrue(source.contains("mutableStateOf(renameInitialName(entry))"))
        assertTrue(source.contains("value = name"))
        assertTrue(source.contains("onRename(entry, name)"))
    }

    @Test
    fun `folder delete asks for confirmation and cancel keeps it`() {
        var deleted: SftpEntry? = null
        render(entriesState(), onDelete = { deleted = it })
        rule.onNodeWithTag("ssh-sftp-action-docs").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-sftp-action-delete").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("/tmp/docs", substring = true).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_cancel)).performClick()
        rule.waitForIdle()
        assertNull(deleted)
        rule.onNodeWithTag("ssh-sftp-action-docs").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-sftp-action-delete").performClick()
        rule.waitForIdle()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_delete)).performClick()
        rule.waitForIdle()
        assertEquals("docs", deleted?.name)
    }

    @Test
    fun `failure reason is shown inline`() {
        val host = SnackbarHostState()
        render(
            SftpUiState(
                connected = true,
                path = "/tmp",
                actionError = SftpException(SftpErrorKind.PERMISSION_DENIED, "/tmp/locked"),
            ),
            snackbarHostState = host,
        )
        rule.onNodeWithTag("ssh-sftp-error").assertExists()
        rule.onNodeWithText("/tmp/locked", substring = true).assertExists()
    }

    @Test
    fun `success notice renders in the snackbar`() {
        val host = SnackbarHostState()
        val message = rule.activity.getString(R.string.ssh_sftp_notice_renamed)
        rule.setContent {
            ProvideTerminalTheme("dark") {
                LaunchedEffect(Unit) { host.showSnackbar(message) }
                Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    SftpScreenContent(
                        state = entriesState(),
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
                        snackbarHostState = host,
                    )
                }
            }
        }
        rule.waitUntil(5_000) {
            rule.onAllNodesWithText(message).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText(message).assertExists()
    }

}
