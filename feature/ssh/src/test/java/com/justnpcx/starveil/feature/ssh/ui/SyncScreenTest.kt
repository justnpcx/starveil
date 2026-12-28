package com.justnpcx.starveil.feature.ssh.ui

import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.data.SshDatabaseGate
import com.justnpcx.starveil.feature.ssh.data.SshDeviceEntity
import com.justnpcx.starveil.feature.ssh.data.SshKeyEntity
import com.justnpcx.starveil.feature.ssh.sync.ConflictChoice
import com.justnpcx.starveil.feature.ssh.sync.ConflictKey
import com.justnpcx.starveil.feature.ssh.sync.ConflictKind
import com.justnpcx.starveil.feature.ssh.sync.SyncConflict
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SyncScreenTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @After
    fun resetGate() {
        SshDatabaseGate.markDowngrade(false)
    }

    private fun show(content: @Composable () -> Unit) {
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg),
                ) {
                    content()
                }
            }
        }
    }

    private fun key(
        uuid: String,
        name: String,
        source: String,
        optIn: Int = 0,
        effective: Int = 0,
    ) = SshKeyEntity(
        uuid = uuid,
        name = name,
        algorithm = "ed25519",
        publicKey = "ssh-ed25519 AAAATest",
        fingerprint = "SHA256:test",
        source = source,
        syncOptIn = optIn,
        syncOptInEffective = effective,
        createdAt = 1_000L,
    )

    @Test
    fun `unconfigured content shows setup and static groups`() {
        var setup = 0
        show {
            SyncScreenContent(
                ui = SyncViewModel.UiState(configured = false),
                onSetup = { setup++ },
            )
        }
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_sync_status_unconfigured_title)).assertExists()
        rule.onNodeWithTag("ssh-sync-setup").performClick()
        assertEquals(1, setup)
        rule.onNodeWithTag("ssh-sync-backup-group").assertExists()
        rule.onNodeWithTag("ssh-sync-default-group").assertExists()
        rule.onNodeWithTag("ssh-sync-optin-group").assertExists()
        rule.onNodeWithTag("ssh-sync-footnote").assertExists()
        rule.onNodeWithText(
            rule.activity.getString(R.string.ssh_sync_footnote),
        ).assertExists()
        rule.onNodeWithTag("ssh-sync-export").assertExists()
        rule.onNodeWithTag("ssh-sync-import").assertExists()
        rule.onNodeWithTag("ssh-sync-view-recovery").assertExists()
        rule.onNodeWithTag("ssh-sync-reenter").assertDoesNotExist()
        rule.onNodeWithTag("ssh-sync-change-passphrase").assertDoesNotExist()
    }

    @Test
    fun `locked content shows locked status pending and reentry banner`() {
        show {
            SyncScreenContent(
                ui = SyncViewModel.UiState(
                    configured = true,
                    unlocked = false,
                    pendingUpload = true,
                    maxSeenRev = 3,
                    recoveryKeyViewable = false,
                ),
                reentryNeeded = true,
            )
        }
        rule.onNodeWithTag("ssh-sync-locked-title").assertExists()
        rule.onNodeWithTag("ssh-sync-unlock").assertExists()
        rule.onNodeWithTag("ssh-sync-lock").assertDoesNotExist()
        rule.onNodeWithTag("ssh-sync-pending").assertDoesNotExist()
        rule.onNodeWithTag("ssh-sync-reentry-banner").assertDoesNotExist()
    }

    @Test
    fun `unlocked content renders status switches and device rows`() {
        var subToggle: Boolean? = null
        var keyToggle: Pair<String, Boolean>? = null
        var revoked: String? = null
        val imported = key("k-imported", "Imported key", "imported")
        val generated = key("k-generated", "Generated key", "generated")
        val self = SshDeviceEntity("d-self", "This phone", 1L, 2L, isSelf = 1)
        val other = SshDeviceEntity("d-other", "Tablet", 1L, 3L, isSelf = 0)
        show {
            SyncScreenContent(
                ui = SyncViewModel.UiState(
                    configured = true,
                    unlocked = true,
                    lastSyncAt = 1_700_000_000_000L,
                    maxSeenRev = 7,
                    pendingUpload = true,
                    subscriptionSyncEnabled = false,
                    recoveryKeyViewable = true,
                    devices = listOf(self, other),
                    keys = listOf(imported, generated),
                ),
                reentryNeeded = true,
                onSubscriptionToggle = { subToggle = it },
                onKeySyncToggle = { k, on -> keyToggle = k.uuid to on },
                onRevokeDevice = { revoked = it.deviceId },
            )
        }
        rule.onNodeWithTag("ssh-sync-status-text").assertTextContains("rev 7", substring = true)
        rule.onNodeWithTag("ssh-sync-pending").assertExists()
        rule.onNodeWithTag("ssh-sync-reentry-banner").assertExists()
        rule.onNodeWithTag("ssh-sync-subscription-switch").performScrollTo().performClick()
        assertEquals(true, subToggle)
        rule.onNodeWithTag("ssh-sync-key-switch-k-imported").performScrollTo().performClick()
        assertEquals("k-imported" to true, keyToggle)
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_sync_key_generated_note)).assertExists()
        rule.onNodeWithTag("ssh-sync-device-self").performScrollTo().assertExists()
        rule.onNodeWithTag("ssh-sync-device-d-other").performScrollTo().performClick()
        assertEquals("d-other", revoked)
    }

    @Test
    fun `downgrade guard blocks ssh content and back closes`() {
        SshDatabaseGate.markDowngrade(true)
        var back = 0
        show {
            SshDbGuard(onBack = { back++ }) {
                androidx.compose.material3.Text("ssh-child")
            }
        }
        rule.onNodeWithTag("ssh-db-upgrade-screen").assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_db_upgrade_title)).assertExists()
        rule.onNodeWithText("ssh-child").assertDoesNotExist()
        rule.onNodeWithTag("ssh-db-upgrade-back").performClick()
        assertEquals(1, back)
    }

    @Test
    fun `downgrade guard passes content when no newer database detected`() {
        SshDatabaseGate.markDowngrade(false)
        show {
            SshDbGuard(onBack = {}) {
                androidx.compose.material3.Text("ssh-child-ok")
            }
        }
        rule.onNodeWithText("ssh-child-ok").assertExists()
    }

    @Test
    fun `passphrase dialog validates length mismatch and confirms`() {
        var confirmed: String? = null
        show {
            SyncPassphraseDialog(
                title = "Setup",
                body = "Body",
                confirmLabel = "OK",
                onDismiss = {},
                onConfirm = { confirmed = it },
            )
        }
        rule.onNodeWithTag("ssh-sync-passphrase-confirm").performClick()
        rule.onNodeWithTag("ssh-sync-dialog-error")
            .assertTextContains(rule.activity.getString(R.string.ssh_sync_passphrase_too_short))
        setPassword(0, "short")
        setPassword(1, "short")
        rule.onNodeWithTag("ssh-sync-passphrase-confirm").performClick()
        rule.onNodeWithTag("ssh-sync-dialog-error")
            .assertTextContains(rule.activity.getString(R.string.ssh_sync_passphrase_too_short))
        setPassword(0, "more123456")
        setPassword(1, "more123456")
        rule.onNodeWithTag("ssh-sync-passphrase-confirm").performClick()
        assertEquals("more123456", confirmed)
    }

    @Test
    fun `conflict dialog requires a choice and applies or cancels`() {
        val conflict = SyncConflict(
            key = ConflictKey("host", "h-1"),
            kind = ConflictKind.RECORD_FORK,
            localDeleted = false,
            incomingDeleted = false,
            localUpdatedAt = 100L,
            incomingUpdatedAt = 200L,
            localSummary = "local",
            incomingSummary = "incoming",
            redFrame = false,
        )
        var applied: Map<ConflictKey, ConflictChoice>? = null
        var cancelled = 0
        show {
            SyncConflictDialog(
                conflicts = listOf(conflict),
                error = null,
                onApply = { applied = it },
                onCancel = { cancelled++ },
            )
        }
        rule.onNodeWithTag("ssh-sync-conflict-apply").performClick()
        rule.onNodeWithTag("ssh-sync-dialog-error")
            .assertTextContains(rule.activity.getString(R.string.ssh_sync_conflict_missing_choice))
        rule.onNodeWithTag("ssh-sync-conflict-use-incoming-h-1").performClick()
        rule.onNodeWithTag("ssh-sync-conflict-apply").performClick()
        assertEquals(ConflictChoice.USE_INCOMING, applied!![ConflictKey("host", "h-1")])
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_sync_conflict_cancel_import)).performClick()
        assertEquals(1, cancelled)
    }

    @Test
    fun `recovery dialog shows key invalidated state and confirm regenerate`() {
        var regenerated = 0
        show {
            RecoveryKeyDialog(
                text = "ABCD-EFGH-IJKL",
                invalidated = false,
                canRegenerate = true,
                onDismiss = {},
                onRegenerate = { regenerated++ },
            )
        }
        rule.onNodeWithTag("ssh-sync-recovery-key").assertTextContains("ABCD-EFGH-IJKL")
        rule.onNodeWithTag("ssh-sync-recovery-regenerate").performClick()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_sync_recovery_regenerate_confirm)).assertExists()
        rule.onNode(hasText(rule.activity.getString(R.string.ssh_sync_recovery_regenerate)) and hasClickAction())
            .performClick()
        assertEquals(1, regenerated)
    }

    @Test
    fun `recovery dialog invalidated hides key text`() {
        show {
            RecoveryKeyDialog(
                text = "",
                invalidated = true,
                canRegenerate = true,
                onDismiss = {},
                onRegenerate = {},
            )
        }
        rule.onNodeWithTag("ssh-sync-recovery-invalidated").assertExists()
        rule.onNodeWithTag("ssh-sync-recovery-key").assertDoesNotExist()
        rule.onNodeWithTag("ssh-sync-recovery-regenerate").assertExists()
    }

    @Test
    fun `revoke dialog enforces checklist and passphrase`() {
        var result: Triple<String, String?, Boolean>? = null
        val device = SshDeviceEntity("d-other", "Tablet", 1L, 2L, isSelf = 0)
        show {
            RevokeDeviceDialog(
                device = device,
                webdavConfigured = true,
                unlocked = true,
                error = null,
                onDismiss = {},
                onConfirm = { p, old, ack -> result = Triple(p, old, ack) },
            )
        }
        rule.onNodeWithTag("ssh-sync-revoke-confirm").performClick()
        rule.onNodeWithTag("ssh-sync-dialog-error")
            .assertTextContains(rule.activity.getString(R.string.ssh_sync_passphrase_too_short))
        setPassword(0, "newpassphrase1")
        rule.onNodeWithTag("ssh-sync-revoke-confirm").performClick()
        rule.onNodeWithTag("ssh-sync-dialog-error")
            .assertTextContains(rule.activity.getString(R.string.ssh_sync_revoke_webdav_required))
        rule.onNodeWithTag("ssh-sync-revoke-webdav-ack").performClick()
        rule.onNodeWithTag("ssh-sync-revoke-confirm").performClick()
        assertEquals(Triple("newpassphrase1", null, true), result)
    }

    private fun setPassword(index: Int, value: String) {
        rule.runOnUiThread {
            val dialog = ShadowDialog.getLatestDialog()
            val root = dialog?.window?.decorView ?: rule.activity.window.decorView
            val edits = mutableListOf<EditText>()
            fun walk(view: View) {
                if (view is EditText) edits.add(view)
                if (view is ViewGroup) {
                    for (i in 0 until view.childCount) walk(view.getChildAt(i))
                }
            }
            walk(root)
            edits[index].setText(value)
        }
        rule.waitForIdle()
    }
}
