package com.justnpcx.starveil.feature.ssh.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.data.SnippetSaveRequest
import com.justnpcx.starveil.feature.ssh.data.SshSnippetEntity
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
class SshCommandsSheetTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun snippet(
        uuid: String,
        name: String,
        command: String,
        origin: String = "user",
        scope: String = "global",
        hostUuid: String? = null,
        enabled: Int = 1,
        builtinKey: String? = null,
    ) = SshSnippetEntity(
        uuid = uuid,
        name = name,
        command = command,
        scope = scope,
        hostUuid = hostUuid,
        enabled = enabled,
        origin = origin,
        builtinKey = builtinKey,
    )

    private val snippets = listOf(
        snippet("b1", "列出文件", "ls -la", origin = "builtin", builtinKey = "list_files"),
        snippet("u1", "My global", "uptime"),
        snippet("u2", "My host", "df -h", scope = "host", hostUuid = "h1"),
        snippet("u3", "Dangling host", "free -h", scope = "host", hostUuid = "gone"),
        snippet("d1", "Disabled one", "echo off", enabled = 0),
    )

    private fun setSheet(
        guideSeen: Boolean = false,
        onGuideDismiss: () -> Unit = {},
        onInsert: (SshSnippetEntity) -> Unit = {},
        onSave: (SnippetSaveRequest) -> Unit = {},
        onToggle: (SshSnippetEntity, Boolean) -> Unit = { _, _ -> },
        onDelete: (SshSnippetEntity) -> Unit = {},
    ) {
        rule.setContent {
            StarveilTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    SshCommandsSheet(
                        snippets = snippets,
                        hostUuid = "h1",
                        guideSeen = guideSeen,
                        onGuideDismiss = onGuideDismiss,
                        onInsert = onInsert,
                        onSave = onSave,
                        onToggle = onToggle,
                        onDelete = onDelete,
                        onDismiss = {},
                    )
                }
            }
        }
    }

    @Test
    fun `sheet shows subtitle guide tags active and disabled sections`() {
        setSheet()
        rule.onNodeWithTag("ssh-commands-sheet").assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_commands_subtitle)).assertExists()
        rule.onNodeWithTag("ssh-commands-guide").assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_commands_tag_builtin_global)).assertExists()
        // Both the active user global row and the disabled user global row carry this tag.
        rule.onAllNodesWithText(rule.activity.getString(R.string.ssh_commands_tag_user_global))
            .assertCountEquals(2)
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_commands_tag_user_host)).assertExists()
        // Dangling host-scoped row is hidden.
        rule.onNodeWithTag("ssh-command-row-u3").assertDoesNotExist()
        rule.onNodeWithTag("ssh-commands-disabled-header").assertExists()
        rule.onNodeWithTag("ssh-command-row-d1").assertExists()
        rule.onNodeWithTag("ssh-command-row-b1").assertExists()
    }

    @Test
    fun `tapping active inserts and tapping disabled does not`() {
        val inserted = AtomicReference<String?>(null)
        setSheet(onInsert = { inserted.set(it.uuid) })
        rule.onNodeWithTag("ssh-command-row-b1").performClick()
        assertEquals("b1", inserted.get())
        inserted.set(null)
        rule.onNodeWithTag("ssh-command-row-d1").performClick()
        assertNull(inserted.get())
    }

    @Test
    fun `long press menu toggles and deletes`() {
        var toggled: Pair<String, Boolean>? = null
        var deleted: String? = null
        setSheet(
            onToggle = { s, en -> toggled = s.uuid to en },
            onDelete = { deleted = it.uuid },
        )
        rule.onNodeWithTag("ssh-command-row-b1").performTouchInput { longClick() }
        rule.onNodeWithTag("ssh-command-menu-toggle").performClick()
        assertEquals("b1" to false, toggled)
        rule.onNodeWithTag("ssh-command-row-b1").performTouchInput { longClick() }
        rule.onNodeWithTag("ssh-command-menu-delete").performClick()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_commands_delete_confirm_ok)).performClick()
        assertEquals("b1", deleted)
    }

    @Test
    fun `new command validates required fields and control characters then saves`() {
        val saved = AtomicReference<SnippetSaveRequest?>(null)
        setSheet(onSave = { saved.set(it) })
        rule.onNodeWithTag("ssh-commands-new").performScrollTo().performClick()
        rule.onNodeWithTag("ssh-command-save").performClick()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_commands_name_required)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_commands_command_required)).assertExists()
        assertNull(saved.get())

        rule.onNodeWithTag("ssh-command-name-field").performTextInput("tail")
        rule.onNodeWithTag("ssh-command-command-field").performTextInput("tail\u0007 -f x")
        rule.onNodeWithTag("ssh-command-save").performClick()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_commands_command_control)).assertExists()
        assertNull(saved.get())

        rule.onNodeWithTag("ssh-command-command-field").performTextInput(" -n 5 /var/log/x")
        // The control char from the earlier input is still present, so clearing is needed via cancel + retry.
        rule.onNodeWithTag("ssh-command-cancel").performClick()
        rule.onNodeWithTag("ssh-commands-new").performScrollTo().performClick()
        rule.onNodeWithTag("ssh-command-name-field").performTextInput("tail")
        rule.onNodeWithTag("ssh-command-command-field").performTextInput("tail -f /var/log/x")
        rule.onNodeWithTag("ssh-command-save").performClick()
        assertNotNull(saved.get())
        assertEquals("tail", saved.get()!!.name)
        assertEquals("tail -f /var/log/x", saved.get()!!.command)
        assertEquals("global", saved.get()!!.scope)
    }
}
