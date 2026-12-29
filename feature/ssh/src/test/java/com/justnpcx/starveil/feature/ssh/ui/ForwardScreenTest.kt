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
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.ProvideTerminalTheme
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.ssh.data.ForwardRuleSaveRequest
import com.justnpcx.starveil.feature.ssh.data.SshForwardRuleEntity
import com.justnpcx.starveil.feature.ssh.data.SyncColumns
import com.justnpcx.starveil.feature.ssh.forward.ForwardErrors
import com.justnpcx.starveil.feature.ssh.forward.ForwardRuleStatus
import com.justnpcx.starveil.feature.ssh.forward.ForwardRules
import com.justnpcx.starveil.feature.ssh.forward.ForwardRunState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ForwardScreenTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun entity(
        uuid: String,
        type: String = ForwardRules.LOCAL,
        listenAddress: String = "127.0.0.1",
        listenPort: Int = 8080,
        targetAddress: String? = "10.0.0.5",
        targetPort: Int? = 80,
        enabled: Int = 1,
        bindLan: Int = 0,
        bindLanEffective: Int = 0,
    ) = SshForwardRuleEntity(
        uuid = uuid,
        hostUuid = "host-1",
        type = type,
        listenAddress = listenAddress,
        listenPort = listenPort,
        targetAddress = targetAddress,
        targetPort = targetPort,
        enabled = enabled,
        bindLan = bindLan,
        bindLanEffective = bindLanEffective,
        sync = SyncColumns(contentHash = "hash-$uuid"),
    )

    private fun render(
        state: ForwardUiState,
        onBack: () -> Unit = {},
        onSave: (ForwardRuleSaveRequest) -> Unit = {},
        onToggleEnabled: (String, Boolean) -> Unit = { _, _ -> },
        onSetBindLan: (String, Boolean) -> Unit = { _, _ -> },
        onDelete: (String) -> Unit = {},
        onClearError: () -> Unit = {},
    ) {
        rule.setContent {
            StarveilTheme(darkTheme = true) {
                ProvideTerminalTheme("dark") {
                    Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        ForwardScreenContent(
                            hostUuid = "host-1",
                            state = state,
                            onBack = onBack,
                            onSave = onSave,
                            onToggleEnabled = onToggleEnabled,
                            onSetBindLan = onSetBindLan,
                            onDelete = onDelete,
                            onClearError = onClearError,
                        )
                    }
                }
            }
        }
    }

    // A text field inside AlertDialog never idles under Robolectric, so the
    // dialog form body is exercised directly without the dialog window.
    private fun renderFormBody(form: ForwardRuleFormState) {
        rule.setContent {
            StarveilTheme(darkTheme = true) {
                ProvideTerminalTheme("dark") {
                    Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        ForwardRuleFormBody(
                            form = form,
                            portInvalid = "Port must be 1–65535",
                            addressInvalid = "Invalid address",
                            targetRequired = "Target address and port are required",
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `renders rules with type labels target and statuses`() {
        var confirmedLan: String? = null
        var keptLoopback: String? = null
        val active = entity("r1")
        val busy = entity("r2", type = ForwardRules.REMOTE, listenPort = 9000, targetAddress = "127.0.0.1", targetPort = 3000)
        val denied = entity("r3", type = ForwardRules.REMOTE, listenAddress = "0.0.0.0", listenPort = 9001, bindLan = 1, bindLanEffective = 1)
        val degraded = entity("r4", listenAddress = "0.0.0.0", listenPort = 8082, bindLan = 1, bindLanEffective = 0)
        render(
            ForwardUiState(
                hostName = "box",
                connected = true,
                rules = listOf(
                    ForwardRuleUi(active, ForwardRuleStatus("r1", "host-1", ForwardRunState.ACTIVE, "127.0.0.1", 8080)),
                    ForwardRuleUi(busy, ForwardRuleStatus("r2", "host-1", ForwardRunState.ERROR, errorCode = ForwardErrors.PORT_IN_USE)),
                    ForwardRuleUi(denied, ForwardRuleStatus("r3", "host-1", ForwardRunState.ERROR, errorCode = ForwardErrors.REMOTE_DENIED)),
                    ForwardRuleUi(degraded, ForwardRuleStatus("r4", "host-1", ForwardRunState.STOPPED)),
                ),
            ),
            onSetBindLan = { uuid, enabled ->
                if (enabled) confirmedLan = uuid else keptLoopback = uuid
            },
        )
        rule.onNodeWithTag("ssh-forward-type-r1", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("127.0.0.1:8080 → 10.0.0.5:80").assertExists()
        rule.onNodeWithText("Forwarding · 127.0.0.1:8080").assertExists()
        rule.onNodeWithText("Port occupied: 127.0.0.1:9000 (R Remote)").assertExists()
        rule.onNodeWithText("Remote forwarding rejected by server. Set GatewayPorts yes (or clientspecified) in sshd_config and restart sshd.").assertExists()
        rule.onNodeWithTag("ssh-forward-degraded-r4", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("ssh-forward-confirm-lan-r4", useUnmergedTree = true).performClick()
        assertEquals("r4", confirmedLan)
        rule.onNodeWithTag("ssh-forward-keep-loopback-r4", useUnmergedTree = true).performClick()
        assertEquals("r4", keptLoopback)
    }

    @Test
    fun `toggle switch invokes callback`() {
        var toggled: Pair<String, Boolean>? = null
        render(
            ForwardUiState(
                hostName = "box",
                connected = true,
                rules = listOf(ForwardRuleUi(entity("r1"), null)),
            ),
            onToggleEnabled = { uuid, enabled -> toggled = uuid to enabled },
        )
        rule.onNodeWithTag("ssh-forward-switch-r1").performClick()
        assertEquals("r1" to false, toggled)
    }

    @Test
    fun `add dialog saves dynamic rule with loopback default`() {
        val form = ForwardRuleFormState(null)
        renderFormBody(form)
        rule.onNodeWithTag("ssh-forward-type-dynamic").performClick()
        rule.onNodeWithTag("ssh-forward-listen-port").performTextInput("1080")
        rule.onNodeWithTag("ssh-forward-dynamic-hint", useUnmergedTree = true).assertExists()
        val (failure, request) = form.toRequest(null)
        assertNull(failure)
        assertNotNull(request)
        assertEquals(ForwardRules.DYNAMIC, request!!.type)
        assertEquals(1080, request.listenPort)
        assertEquals("127.0.0.1", request.listenAddress)
        assertNull(request.targetAddress)
        assertNull(request.targetPort)
        assertEquals(false, request.bindLanIntent)
        assertEquals(false, request.bindLanEffective)
    }

    @Test
    fun `add dialog validates port and target before saving`() {
        val form = ForwardRuleFormState(null)
        assertEquals(ForwardRuleFormError.PORT_INVALID, form.toRequest(null).first)
        form.listenPort = "8080"
        assertEquals(ForwardRuleFormError.TARGET_REQUIRED, form.toRequest(null).first)
        form.targetAddress = "10.0.0.5"
        form.targetPort = "80"
        val (failure, request) = form.toRequest(null)
        assertNull(failure)
        assertNotNull(request)
        assertEquals(ForwardRules.LOCAL, request!!.type)
        assertEquals(8080, request.listenPort)
        assertEquals("10.0.0.5", request.targetAddress)
        assertEquals(80, request.targetPort)
    }

    @Test
    fun `rule form shows error and bind lan requires local confirmation`() {
        val form = ForwardRuleFormState(null)
        form.error = "Port must be 1–65535"
        renderFormBody(form)
        rule.onNodeWithText("Port must be 1–65535").assertExists()
        rule.onNodeWithTag("ssh-forward-bind-lan").performScrollTo().performClick()
        assertTrue(form.bindLan)
        assertNull(form.error)
        form.listenPort = "8080"
        form.targetAddress = "10.0.0.5"
        form.targetPort = "80"
        val (failure, request) = form.toRequest(null)
        assertNull(failure)
        assertTrue(request!!.bindLanIntent)
        assertTrue(request.bindLanEffective)
        assertEquals("0.0.0.0", request.listenAddress)
    }

    @Test
    fun `add button opens the edit dialog`() {
        render(ForwardUiState(hostName = "box", connected = true))
        // A text field inside AlertDialog never idles under Robolectric, so
        // assert the dialog window without Compose queries after it opens.
        rule.onNodeWithTag("ssh-forward-add").performClick()
        rule.mainClock.autoAdvance = false
        repeat(10) { rule.mainClock.advanceTimeByFrame() }
        ShadowLooper.idleMainLooper()
        repeat(10) { rule.mainClock.advanceTimeByFrame() }
        assertNotNull(ShadowDialog.getLatestDialog())
    }

    @Test
    fun `rule action dialog deletes after confirmation`() {
        var deleted: String? = null
        render(
            ForwardUiState(
                hostName = "box",
                connected = true,
                rules = listOf(ForwardRuleUi(entity("r1"), null)),
            ),
            onDelete = { deleted = it },
        )
        rule.onNodeWithTag("ssh-forward-row-r1").performClick()
        rule.onNodeWithTag("ssh-forward-action-delete").performClick()
        rule.onNodeWithText("Delete").performClick()
        rule.waitForIdle()
        assertEquals("r1", deleted)
    }
}
