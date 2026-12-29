package com.justnpcx.starveil.feature.ssh.ui

import android.net.Uri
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
import com.justnpcx.starveil.core.ui.theme.ProvideTerminalTheme
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.sftp.SftpEntry
import com.justnpcx.starveil.feature.ssh.sftp.SftpErrorKind
import com.justnpcx.starveil.feature.ssh.sftp.SftpException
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
}
