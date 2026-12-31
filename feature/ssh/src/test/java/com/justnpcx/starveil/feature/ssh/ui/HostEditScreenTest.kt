package com.justnpcx.starveil.feature.ssh.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.EditText
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.NodeRef
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.VlessSettings
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.data.HostSaveRequest
import com.justnpcx.starveil.feature.ssh.data.SaveOutcome
import com.justnpcx.starveil.feature.ssh.data.SshGroupEntity
import com.justnpcx.starveil.feature.ssh.data.SshHostEntity
import com.justnpcx.starveil.feature.ssh.data.SshKeyEntity
import com.justnpcx.starveil.feature.ssh.data.SshKnownHostEntity
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class HostEditScreenTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/evidence/ssh/A/screenshots").apply { mkdirs() }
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

    private fun setEdit(
        initialHost: SshHostEntity? = null,
        allHosts: List<SshHostEntity>? = null,
        groups: List<SshGroupEntity> = emptyList(),
        keys: List<SshKeyEntity> = emptyList(),
        knownHosts: List<SshKnownHostEntity> = emptyList(),
        nodes: List<NodeRef> = emptyList(),
        onSave: (HostSaveRequest, (Result<SaveOutcome>) -> Unit) -> Unit = { req, done ->
            done(Result.success(SaveOutcome(req.uuid ?: "new", true, false)))
        },
        onDelete: () -> Unit = {},
        onClearKnownHosts: (String, (Boolean) -> Unit) -> Unit = { _, done -> done(true) },
        scale: Float = 1f,
    ) {
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg),
                    ) {
                        HostEditContent(
                            initialHost = initialHost,
                            groups = groups,
                            keys = keys,
                            allHosts = allHosts ?: listOfNotNull(initialHost),
                            knownHosts = knownHosts,
                            nodes = nodes,
                            onOpenKeyvault = {},
                            onSave = onSave,
                            onDelete = onDelete,
                            onCreateGroup = { _, done -> done(true, null) },
                            onClearKnownHosts = onClearKnownHosts,
                        )
                    }
                }
            }
        }
    }

    private fun findEditText(view: View): EditText? {
        if (view is EditText) return view
        if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) {
                findEditText(view.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    private fun typePassword(text: String) {
        rule.runOnUiThread {
            val edit = findEditText(rule.activity.window.decorView)
                ?: error("no EditText in password field")
            edit.setText(text)
            edit.setSelection(text.length)
        }
        rule.waitForIdle()
    }

    private fun fillRequired() {
        rule.onNodeWithTag("ssh-edit-name").performTextInput("prod")
        rule.onNodeWithTag("ssh-edit-address").performTextInput("10.0.0.10")
        rule.onNodeWithTag("ssh-edit-username").performTextInput("root")
    }

    private fun saveButton() = rule.onNodeWithTag("ssh-edit-save").performScrollTo()

    @Test
    fun `empty form shows field errors under each field and does not save`() {
        var saved: HostSaveRequest? = null
        setEdit(onSave = { req, _ -> saved = req })
        saveButton().performClick()
        rule.waitForIdle()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_error_name_required)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_error_address_required)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_error_username_required)).assertExists()
        assertNull(saved)
        capture("host-edit-new-validation-en-360dp")

        fillRequired()
        saveButton().performClick()
        rule.waitForIdle()
        val req = saved!!
        assertEquals("prod", req.name)
        assertEquals("10.0.0.10", req.address)
        assertEquals(22, req.port)
        assertEquals("root", req.username)
        assertEquals("direct", req.route)
        assertEquals("password", req.authMethod)
        assertFalse(req.passwordSaveIntent)
        assertFalse(req.passwordSyncIntent)
    }

    private fun node(name: String, server: String, port: Int = 443, group: String? = null): NodeRef {
        val profile = Profile(
            name = name,
            type = ProfileType.VLESS,
            server = server,
            port = port,
            settings = VlessSettings(uuid = "11111111-2222-3333-4444-555555555555"),
        )
        return NodeRef(name, profile.nodeKey, groupName = group)
    }

    @Test
    fun `route segmented enables specific node and selects split`() {
        var saved: HostSaveRequest? = null
        setEdit(onSave = { req, _ -> saved = req })
        fillRequired()
        rule.onNodeWithTag("ssh-route-option-2").assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_route_node_footnote)).assertExists()

        rule.onNodeWithTag("ssh-route-option-1").performClick()
        saveButton().performClick()
        rule.waitForIdle()
        assertEquals("split", saved!!.route)
    }

    @Test
    fun `specific node picker shows group counts selects node with tick and saves node fields`() {
        var saved: HostSaveRequest? = null
        val nodes = listOf(
            node("Tokyo", "1.2.3.4", group = "Asia"),
            node("Osaka", "5.6.7.8", group = "Asia"),
            node("Frankfurt", "9.9.9.9", group = null),
        )
        setEdit(nodes = nodes, onSave = { req, _ -> saved = req })
        fillRequired()
        rule.onNodeWithTag("ssh-route-option-2").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-node-picker-dialog").assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_node_group_count, "Asia", 2)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_node_group_count, "Ungrouped", 1)).assertExists()

        rule.onNodeWithText("Tokyo").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-edit-node-row").assertExists()
        saveButton().performClick()
        rule.waitForIdle()
        val req = saved!!
        assertEquals("node", req.route)
        assertEquals("Tokyo", req.nodeName)
        assertEquals("1.2.3.4", req.nodeServer)
        assertEquals(443, req.nodePort)
    }

    @Test
    fun `existing node host shows unavailable explicitly when node is gone`() {
        val gone = SshHostEntity(
            uuid = "h-node",
            name = "legacy",
            address = "10.0.0.20",
            username = "root",
            route = "node",
            nodeName = "Gone",
            nodeServer = "8.8.8.8",
            nodePort = 443,
            authMethod = "password",
        )
        setEdit(initialHost = gone, nodes = listOf(node("Tokyo", "1.2.3.4")))
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_route_node_unavailable_note)).assertExists()
        rule.onNodeWithTag("ssh-edit-node-row").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-node-picker-unavailable").assertExists()
    }

    @Test
    fun `password save and sync switches are linked and require a password`() {
        var saved: HostSaveRequest? = null
        setEdit(onSave = { req, _ -> saved = req })
        fillRequired()

        // Turning sync on without a stored password forces save on and asks for a password.
        rule.onNodeWithTag("ssh-edit-sync-password").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-password-input").assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_error_password_required)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_save_password_intent_only_sub)).assertExists()
        capture("host-edit-password-mismatch-en-360dp")

        typePassword("s3cret")
        rule.onNodeWithTag("ssh-edit-sync-password").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_sync_password_on_sub)).assertExists()

        saveButton().performClick()
        rule.waitForIdle()
        val req = saved!!
        assertTrue(req.passwordSaveIntent)
        assertTrue(req.passwordSyncIntent)
        assertTrue(req.passwordSyncEffective)
        assertEquals("s3cret", req.newPassword)
    }

    @Test
    fun `turning save off with a stored password asks before clearing`() {
        val host = SshHostEntity(
            uuid = "h1",
            name = "prod",
            address = "10.0.0.10",
            username = "root",
            authMethod = "password",
            passwordSaveIntent = 1,
            passwordCiphertext = byteArrayOf(1, 2, 3),
            secretRev = "r1",
            secretRevLocal = "r1",
        )
        var saved: HostSaveRequest? = null
        setEdit(initialHost = host, onSave = { req, _ -> saved = req })
        rule.onNodeWithTag("ssh-password-input").assertExists()
        rule.onNodeWithTag("ssh-edit-save-password").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_confirm_turn_off_save)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_confirm)).performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-password-input").assertDoesNotExist()
        saveButton().performClick()
        rule.waitForIdle()
        val req = saved!!
        assertTrue(req.clearStoredPassword)
        assertFalse(req.passwordSaveIntent)
        assertFalse(req.passwordSyncIntent)
        assertFalse(req.passwordSyncEffective)
    }

    @Test
    fun `intent-only and local-only mismatch states show their own copy`() {
        val intentOnly = SshHostEntity(
            uuid = "h1",
            name = "prod",
            address = "10.0.0.10",
            username = "root",
            authMethod = "password",
            passwordSaveIntent = 1,
        )
        setEdit(initialHost = intentOnly)
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_save_password_intent_only_sub)).assertExists()
        rule.onNodeWithTag("ssh-password-input").assertExists()
        capture("host-edit-intent-only-en-360dp")
    }

    @Test
    fun `local-only mismatch keeps the clear row visible`() {
        val localOnly = SshHostEntity(
            uuid = "h1",
            name = "prod",
            address = "10.0.0.10",
            username = "root",
            authMethod = "password",
            passwordSaveIntent = 0,
            passwordCiphertext = byteArrayOf(1, 2, 3),
            secretRev = "r1",
            secretRevLocal = "r1",
        )
        setEdit(initialHost = localOnly)
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_save_password_local_only_sub)).assertExists()
        rule.onNodeWithTag("ssh-clear-saved-password-row").performScrollTo().assertExists()
        rule.onNodeWithTag("ssh-password-input").assertDoesNotExist()
        capture("host-edit-local-only-en-360dp")
    }

    @Test
    fun `stale secret rev shows the old password copy`() {
        val stale = SshHostEntity(
            uuid = "h1",
            name = "prod",
            address = "10.0.0.10",
            username = "root",
            authMethod = "password",
            passwordSaveIntent = 1,
            passwordCiphertext = byteArrayOf(1, 2, 3),
            secretRev = "r2",
            secretRevLocal = "r1",
        )
        setEdit(initialHost = stale)
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_save_password_stale_sub)).assertExists()
    }

    @Test
    fun `group picker selects an existing group and shows ungrouped`() {
        val groups = listOf(
            SshGroupEntity(uuid = "g1", name = "Work"),
            SshGroupEntity(uuid = "g2", name = "Home"),
        )
        var saved: HostSaveRequest? = null
        setEdit(groups = groups, onSave = { req, _ -> saved = req })
        fillRequired()
        rule.onNodeWithTag("ssh-edit-group-row").performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText(rule.activity.getString(R.string.ssh_group_ungrouped)).onLast().assertExists()
        rule.onNodeWithText("Work").assertExists()
        rule.onNodeWithText("Home").assertExists()
        rule.onNodeWithText("Work").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Work").assertExists()
        saveButton().performClick()
        rule.waitForIdle()
        assertEquals("g1", saved!!.groupUuid)
    }

    @Test
    fun `delete host shows the cascade copy and calls back`() {
        val host = SshHostEntity(
            uuid = "h1",
            name = "prod",
            address = "10.0.0.10",
            username = "root",
            authMethod = "password",
        )
        var deleted = false
        setEdit(initialHost = host, onDelete = { deleted = true })
        rule.onNodeWithTag("ssh-edit-delete").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_delete_host_confirm)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_delete)).performClick()
        rule.waitForIdle()
        assertTrue(deleted)
    }

    @Test
    fun `edit page renders at 1_3 font scale`() {
        setEdit(scale = 1.3f)
        capture("host-edit-new-en-360dp-1.3")
        rule.onNodeWithTag("ssh-edit-name").assertExists()
    }

    @Test
    fun `edit page renders at 1_0 for screenshot`() {
        setEdit()
        capture("host-edit-new-en-360dp-1.0")
        rule.onNodeWithTag("ssh-edit-route").assertExists()
    }

    @Test
    fun `osc52 pending intent shows effective switch and confirms on tap`() {
        val host = SshHostEntity(
            uuid = "h1",
            name = "prod",
            address = "10.0.0.10",
            username = "root",
            authMethod = "password",
            passwordSaveIntent = 1,
            passwordCiphertext = byteArrayOf(1, 2, 3),
            secretRev = "r1",
            secretRevLocal = "r1",
            osc52Enabled = 1,
            osc52Effective = 0,
        )
        var saved: HostSaveRequest? = null
        setEdit(initialHost = host, onSave = { req, _ -> saved = req })
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_osc52_pending_sub)).assertExists()
        rule.onNodeWithTag("ssh-edit-osc52").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_osc52_on_sub)).assertExists()
        saveButton().performClick()
        rule.waitForIdle()
        assertTrue(saved!!.osc52Intent)
        assertTrue(saved!!.osc52Effective)
    }

    @Test
    fun `jump picker selects chain up to three hops and blocks fourth`() {
        val host = SshHostEntity(
            uuid = "t1",
            name = "target",
            address = "10.0.0.10",
            username = "root",
            authMethod = "password",
        )
        val u1 = "11111111-1111-4111-8111-111111111111"
        val u2 = "22222222-2222-4222-8222-222222222222"
        val u3 = "33333333-3333-4333-8333-333333333333"
        val u4 = "44444444-4444-4444-8444-444444444444"
        val jumps = listOf(
            SshHostEntity(uuid = u1, name = "jump1", address = "10.0.0.1", username = "root", authMethod = "password"),
            SshHostEntity(uuid = u2, name = "jump2", address = "10.0.0.2", username = "root", authMethod = "password"),
            SshHostEntity(uuid = u3, name = "jump3", address = "10.0.0.3", username = "root", authMethod = "password"),
            SshHostEntity(uuid = u4, name = "jump4", address = "10.0.0.4", username = "root", authMethod = "password"),
        )
        var saved: HostSaveRequest? = null
        setEdit(
            initialHost = host,
            allHosts = listOf(host) + jumps,
            onSave = { req, done ->
                saved = req
                done(Result.success(SaveOutcome(req.uuid ?: "new", true, false)))
            },
        )
        rule.onNodeWithTag("ssh-edit-jump-row").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-jump-option-$u1").performClick()
        rule.onNodeWithTag("ssh-jump-option-$u2").performClick()
        rule.onNodeWithTag("ssh-jump-option-$u3").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("3 / 3 hops").assertExists()
        rule.onNodeWithTag("ssh-jump-option-$u4").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-jump-picker-error").assertExists()
        rule.onAllNodesWithText(rule.activity.getString(R.string.ssh_jump_err_too_long))[0].assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_close)).performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-jump-remove-1").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("2 / 3 hops").assertExists()
        saveButton().performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(u1, saved!!.jumpHostUuid)
        assertEquals("[\"$u3\"]", saved!!.jumpChainJson)
    }

    @Test
    fun `jump picker reports cycle when a jump host points back`() {
        val u1 = "11111111-1111-4111-8111-111111111111"
        val u2 = "22222222-2222-4222-8222-222222222222"
        val host = SshHostEntity(
            uuid = u1,
            name = "a",
            address = "10.0.0.1",
            username = "root",
            authMethod = "password",
        )
        val b = SshHostEntity(
            uuid = u2,
            name = "b",
            address = "10.0.0.2",
            username = "root",
            authMethod = "password",
            jumpHostUuid = u1,
        )
        setEdit(initialHost = host, allHosts = listOf(host, b))
        rule.onNodeWithTag("ssh-edit-jump-row").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-jump-option-$u2").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-jump-picker-error").assertExists()
        rule.onAllNodesWithText(rule.activity.getString(R.string.ssh_jump_err_cycle))[0].assertExists()
    }

    @Test
    fun `form draft survives opening key vault and auto-selects the sole imported key`() {
        val draft = HostEditFormState(HostForm.from(null))
        var visible by mutableStateOf(true)
        var keys by mutableStateOf(emptyList<SshKeyEntity>())
        var saved: HostSaveRequest? = null
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                if (visible) {
                    HostEditContent(
                        initialHost = null,
                        groups = emptyList(),
                        keys = keys,
                        allHosts = emptyList(),
                        knownHosts = emptyList(),
                        onOpenKeyvault = { visible = false },
                        onSave = { req, done ->
                            saved = req
                            done(Result.success(SaveOutcome(req.uuid ?: "new", true, false)))
                        },
                        onDelete = {},
                        onCreateGroup = { _, done -> done(true, null) },
                        onClearKnownHosts = { _, done -> done(true) },
                        formState = draft,
                    )
                }
            }
        }
        rule.onNodeWithTag("ssh-edit-name").performTextInput("prod")
        rule.onNodeWithTag("ssh-edit-address").performTextInput("10.0.0.10")
        rule.onNodeWithTag("ssh-edit-username").performTextInput("ubuntu")
        rule.onNodeWithTag("ssh-edit-login-method").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_login_key_section)).performClick()
        rule.waitForIdle()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_login_open_keyvault)).performClick()
        rule.waitForIdle()
        assertFalse(visible)

        keys = listOf(
            SshKeyEntity(
                uuid = "k-rsa",
                name = "orace",
                algorithm = "rsa",
                publicKey = "ssh-rsa AAAAB3NzaC1yc2EAAAADAQABAAABAQTest",
                fingerprint = "SHA256:testfingerprint",
                createdAt = 100,
            ),
        )
        visible = true
        rule.waitForIdle()

        rule.onNodeWithText(rule.activity.getString(R.string.ssh_login_key, "orace")).assertExists()
        saveButton().performClick()
        rule.waitForIdle()
        val req = saved!!
        assertEquals("prod", req.name)
        assertEquals("10.0.0.10", req.address)
        assertEquals("ubuntu", req.username)
        assertEquals("key", req.authMethod)
        assertEquals("k-rsa", req.keyUuid)
    }
}
