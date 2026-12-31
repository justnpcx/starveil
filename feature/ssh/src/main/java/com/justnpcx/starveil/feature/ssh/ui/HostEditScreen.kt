package com.justnpcx.starveil.feature.ssh.ui

import com.justnpcx.starveil.core.ui.components.StarveilDialog

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilRadioRow
import com.justnpcx.starveil.core.ui.components.StarveilTextAction
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.components.StarveilGroupHeading
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.connect.JumpChain
import com.justnpcx.starveil.feature.ssh.connect.NodeResolution
import com.justnpcx.starveil.feature.ssh.connect.NodeResolver
import com.justnpcx.starveil.feature.ssh.data.HostSaveRequest
import com.justnpcx.starveil.feature.ssh.data.SaveOutcome
import com.justnpcx.starveil.feature.ssh.data.SshGroupEntity
import com.justnpcx.starveil.feature.ssh.data.SshHostEntity
import com.justnpcx.starveil.feature.ssh.data.SshKeyEntity
import com.justnpcx.starveil.feature.ssh.data.SshKnownHostEntity
import com.justnpcx.starveil.feature.ssh.data.SshStore
import com.justnpcx.starveil.feature.ssh.data.SshValidationException
import com.justnpcx.starveil.core.model.NodeRef
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun HostEditScreen(
    onDone: () -> Unit,
    onOpenKeyvault: () -> Unit,
    viewModel: HostEditViewModel = hiltViewModel(),
) {
    val loaded by viewModel.loaded.collectAsStateWithLifecycle()
    val host by viewModel.host.collectAsStateWithLifecycle()
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val keys by viewModel.keys.collectAsStateWithLifecycle()
    val hosts by viewModel.hosts.collectAsStateWithLifecycle()
    val knownHosts by viewModel.knownHosts.collectAsStateWithLifecycle()
    val nodes = viewModel.nodes()
    val scope = rememberCoroutineScope()

    if (!loaded) return
    HostEditContent(
        initialHost = host,
        groups = groups,
        keys = keys,
        allHosts = hosts,
        knownHosts = knownHosts,
        nodes = nodes,
        onOpenKeyvault = onOpenKeyvault,
        formState = viewModel.formState(host),
        onSave = { req, done ->
            scope.launch {
                val result = viewModel.save(req)
                done(result)
                if (result.isSuccess) onDone()
            }
        },
        onDelete = {
            scope.launch {
                viewModel.deleteHost()
                onDone()
            }
        },
        onCreateGroup = { name, done ->
            scope.launch {
                val r = viewModel.createGroup(name)
                done(r.isSuccess, r.getOrNull())
            }
        },
        onClearKnownHosts = { address, done ->
            scope.launch {
                val r = viewModel.clearKnownHosts(address)
                done(r.isSuccess)
            }
        },
        onClearMultiplexerProbe = { viewModel.clearMultiplexerProbe() },
    )
}

internal data class HostForm(
    val uuid: String?,
    val name: String,
    val address: String,
    val port: String,
    val username: String,
    val groupUuid: String?,
    val route: String,
    val nodeName: String?,
    val nodeServer: String?,
    val nodePort: Int?,
    val authMethod: String,
    val keyUuid: String?,
    val savePassword: Boolean,
    val syncPasswordIntent: Boolean,
    val syncPasswordEffective: Boolean,
    val passwordInput: String,
    val hasStoredPassword: Boolean,
    val secretRev: String?,
    val secretRevLocal: String?,
    val clearStoredPassword: Boolean,
    val tmuxEnabled: Boolean,
    val tmuxSession: String,
    val tmuxExclusive: Boolean,
    val osc52Intent: Boolean,
    val osc52Effective: Boolean,
    val fontSizeDp: Double?,
    val fontFamily: String?,
    val colorScheme: String?,
    val jumpChain: List<String>,
) {
    companion object {
        fun from(host: SshHostEntity?): HostForm = if (host == null) {
            HostForm(
                uuid = null,
                name = "",
                address = "",
                port = "22",
                username = "",
                groupUuid = null,
                route = "direct",
                nodeName = null,
                nodeServer = null,
                nodePort = null,
                authMethod = "password",
                keyUuid = null,
                savePassword = false,
                syncPasswordIntent = false,
                syncPasswordEffective = false,
                passwordInput = "",
                hasStoredPassword = false,
                secretRev = null,
                secretRevLocal = null,
                clearStoredPassword = false,
                tmuxEnabled = true,
                tmuxSession = "starveil",
                tmuxExclusive = false,
                osc52Intent = false,
                osc52Effective = false,
                fontSizeDp = null,
                fontFamily = null,
                colorScheme = null,
                jumpChain = emptyList(),
            )
        } else {
            HostForm(
                uuid = host.uuid,
                name = host.name,
                address = host.address,
                port = host.port.toString(),
                username = host.username,
                groupUuid = host.groupUuid,
                route = host.route,
                nodeName = host.nodeName,
                nodeServer = host.nodeServer,
                nodePort = host.nodePort,
                authMethod = host.authMethod,
                keyUuid = host.keyUuid,
                savePassword = host.passwordSaveIntent == 1,
                syncPasswordIntent = host.passwordSync == 1,
                syncPasswordEffective = host.passwordSyncEffective == 1,
                passwordInput = "",
                hasStoredPassword = host.passwordCiphertext != null,
                secretRev = host.secretRev,
                secretRevLocal = host.secretRevLocal,
                clearStoredPassword = false,
                tmuxEnabled = host.tmuxEnabled == 1,
                tmuxSession = host.tmuxSession,
                tmuxExclusive = host.tmuxExclusive == 1,
                osc52Intent = host.osc52Enabled == 1,
                osc52Effective = host.osc52Effective == 1,
                fontSizeDp = host.fontSizeDp,
                fontFamily = host.fontFamily,
                colorScheme = host.colorScheme,
                jumpChain = JumpChain.chainUuids(host),
            )
        }
    }
}

internal class HostEditFormState(initial: HostForm) {
    val formState = mutableStateOf(initial)
}

@Composable
internal fun HostEditContent(
    initialHost: SshHostEntity?,
    groups: List<SshGroupEntity>,
    keys: List<SshKeyEntity>,
    allHosts: List<SshHostEntity>,
    knownHosts: List<SshKnownHostEntity>,
    nodes: List<NodeRef> = emptyList(),
    onOpenKeyvault: () -> Unit,
    onSave: (HostSaveRequest, (Result<SaveOutcome>) -> Unit) -> Unit,
    onDelete: () -> Unit,
    onCreateGroup: (String, (Boolean, String?) -> Unit) -> Unit,
    onClearKnownHosts: (String, (Boolean) -> Unit) -> Unit,
    onClearMultiplexerProbe: () -> Unit = {},
    formState: HostEditFormState? = null,
) {
    val context = LocalContext.current
    val state = formState ?: remember(initialHost?.uuid) {
        HostEditFormState(HostForm.from(initialHost))
    }
    var form by state.formState

    // Returning from the key vault after importing a key leaves Key auth
    // selected without a key id; pick the sole available key automatically.
    LaunchedEffect(keys, form.authMethod) {
        if (form.authMethod == "key" && form.keyUuid == null && keys.size == 1) {
            form = form.copy(keyUuid = keys.single().uuid)
        }
    }

    var nameError by remember { mutableStateOf<String?>(null) }
    var addressError by remember { mutableStateOf<String?>(null) }
    var portError by remember { mutableStateOf<String?>(null) }
    var usernameError by remember { mutableStateOf<String?>(null) }
    var sessionError by remember { mutableStateOf<String?>(null) }
    var keyError by remember { mutableStateOf<String?>(null) }
    var nodeError by remember { mutableStateOf<String?>(null) }
    var jumpError by remember { mutableStateOf<String?>(null) }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var passwordFocusRequest by remember { mutableStateOf(false) }

    var showLoginSheet by remember { mutableStateOf(false) }
    var showGroupPicker by remember { mutableStateOf(false) }
    var showNodePicker by remember { mutableStateOf(false) }
    var showJumpPicker by remember { mutableStateOf(false) }
    var showTrusted by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf(false) }
    var pendingClearPassword by remember { mutableStateOf(false) }
    var pendingClearTrusted by remember { mutableStateOf(false) }
    var showLoginPassword by remember { mutableStateOf(false) }

    val nameFocus = remember { FocusRequester() }
    val addressFocus = remember { FocusRequester() }
    val portFocus = remember { FocusRequester() }
    val usernameFocus = remember { FocusRequester() }
    val sessionFocus = remember { FocusRequester() }

    val nameRequired = stringResource(R.string.ssh_error_name_required)
    val addressRequired = stringResource(R.string.ssh_error_address_required)
    val addressDuplicate = stringResource(R.string.ssh_error_address_duplicate)
    val portRange = stringResource(R.string.ssh_error_port_range)
    val usernameRequired = stringResource(R.string.ssh_error_username_required)
    val sessionFormat = stringResource(R.string.ssh_error_session_format)
    val keyMissing = stringResource(R.string.ssh_error_key_missing)
    val nodeRequired = stringResource(R.string.ssh_error_node_required)
    val passwordRequired = stringResource(R.string.ssh_error_password_required)
    val jumpTooLong = stringResource(R.string.ssh_jump_err_too_long)
    val jumpSelf = stringResource(R.string.ssh_jump_err_self)
    val jumpCycle = stringResource(R.string.ssh_jump_err_cycle)
    val jumpDuplicate = stringResource(R.string.ssh_jump_err_duplicate)
    val jumpMissing = stringResource(R.string.ssh_jump_err_missing)
    val jumpInvalid = stringResource(R.string.ssh_jump_err_invalid)

    fun jumpMessage(code: String): String = when (code) {
        "too_long" -> jumpTooLong
        "self" -> jumpSelf
        "cycle" -> jumpCycle
        "duplicate" -> jumpDuplicate
        "missing" -> jumpMissing
        else -> jumpInvalid
    }

    val isPasswordAuth = form.authMethod == "password" || form.authMethod == "password_2fa"
    val keyResolved = form.keyUuid?.let { uuid -> keys.firstOrNull { it.uuid == uuid } }
    val keyIsMissing = form.authMethod == "key" && keyResolved == null
    val passwordRowVisible = isPasswordAuth && form.savePassword
    val clearStoredRowVisible = isPasswordAuth && !form.savePassword && form.hasStoredPassword
    val staleSecret = form.hasStoredPassword &&
        form.secretRev != null && form.secretRevLocal != null &&
        form.secretRev != form.secretRevLocal

    fun validate(): Boolean {
        var ok = true
        var first: FocusRequester? = null
        val name = form.name.trim()
        val address = form.address.trim()
        val username = form.username.trim()
        val port = form.port.trim().toIntOrNull()
        val session = form.tmuxSession.trim()

        nameError = if (name.isEmpty()) {
            ok = false
            if (first == null) first = nameFocus
            nameRequired
        } else null
        addressError = when {
            address.isEmpty() -> {
                ok = false
                if (first == null) first = addressFocus
                addressRequired
            }
            allHosts.any {
                it.uuid != form.uuid &&
                    it.address.trim().lowercase(Locale.ROOT) == address.lowercase(Locale.ROOT) &&
                    it.port == port &&
                    it.username.trim() == username
            } -> {
                ok = false
                if (first == null) first = addressFocus
                addressDuplicate
            }
            else -> null
        }
        portError = if (port == null || port !in 1..65535) {
            ok = false
            if (first == null) first = portFocus
            portRange
        } else null
        usernameError = if (username.isEmpty()) {
            ok = false
            if (first == null) first = usernameFocus
            usernameRequired
        } else null
        sessionError = if (!SshStore.SESSION_REGEX.matches(session)) {
            ok = false
            if (first == null) first = sessionFocus
            sessionFormat
        } else null
        keyError = if (keyIsMissing) {
            ok = false
            keyMissing
        } else null
        nodeError = if (
            form.route == "node" &&
            (form.nodeName.isNullOrBlank() || form.nodeServer.isNullOrBlank() || form.nodePort == null)
        ) {
            ok = false
            nodeRequired
        } else null
        passwordError = if (passwordRowVisible && !form.hasStoredPassword && form.passwordInput.isEmpty()) {
            ok = false
            passwordFocusRequest = true
            passwordRequired
        } else null
        val jumpCode = if (form.jumpChain.isEmpty()) {
            null
        } else {
            JumpChain.validateForSave(form.uuid, form.jumpChain, allHosts)
        }
        jumpError = jumpCode?.let { jumpMessage(it) }
        if (jumpCode != null) ok = false
        if (!ok) first?.requestFocus()
        return ok
    }

    fun buildRequest(): HostSaveRequest {
        val port = form.port.trim().toIntOrNull() ?: 22
        val route = if (form.route == "node") "node" else form.route
        return HostSaveRequest(
            uuid = form.uuid,
            name = form.name.trim(),
            address = form.address.trim(),
            port = port,
            username = form.username.trim(),
            groupUuid = form.groupUuid,
            route = route,
            nodeName = if (route == "node") form.nodeName else null,
            nodeServer = if (route == "node") form.nodeServer else null,
            nodePort = if (route == "node") form.nodePort else null,
            authMethod = form.authMethod,
            keyUuid = form.keyUuid,
            passwordSaveIntent = form.savePassword,
            passwordSyncIntent = form.syncPasswordIntent,
            passwordSyncEffective = form.syncPasswordEffective,
            newPassword = if (isPasswordAuth && passwordRowVisible) form.passwordInput else "",
            clearStoredPassword = form.clearStoredPassword,
            tmuxEnabled = form.tmuxEnabled,
            tmuxSession = form.tmuxSession.trim(),
            tmuxExclusive = form.tmuxExclusive,
            osc52Intent = form.osc52Intent,
            osc52Effective = form.osc52Effective,
            fontSizeDp = form.fontSizeDp,
            fontFamily = form.fontFamily,
            colorScheme = form.colorScheme,
            jumpHostUuid = form.jumpChain.firstOrNull(),
            jumpChainJson = JumpChain.encodeExtra(form.jumpChain.drop(1)),
        )
    }

    fun mapStoreError(e: Throwable) {
        val v = e as? SshValidationException ?: return
        when (v.field) {
            "name" -> nameError = nameRequired
            "address" -> addressError = if (v.code == "duplicate") addressDuplicate else addressRequired
            "port" -> portError = portRange
            "username" -> usernameError = usernameRequired
            "tmux_session" -> sessionError = sessionFormat
            "key" -> keyError = keyMissing
            "jump" -> jumpError = jumpMessage(v.code)
            "password" -> {
                passwordError = passwordRequired
                passwordFocusRequest = true
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = StarveilSpacing.pageMargin),
    ) {
        Spacer(modifier = Modifier.height(StarveilSpacing.secondaryTitleToContent))

        // ---- Host fields ---------------------------------------------------
        StarveilCard(
            shape = StarveilShapes.sshCard,
            modifier = Modifier.testTag("ssh-edit-fields-card"),
        ) {
            Column(
                modifier = Modifier.padding(
                    start = StarveilSpacing.cardInset,
                    end = StarveilSpacing.cardInset,
                    top = StarveilSpacing.md,
                    bottom = StarveilSpacing.md,
                ),
                verticalArrangement = Arrangement.spacedBy(StarveilSpacing.controlStack),
            ) {
                SshField(
                    value = form.name,
                    onValueChange = {
                        form = form.copy(name = it)
                        nameError = null
                    },
                    label = stringResource(R.string.ssh_field_name),
                    error = nameError,
                    focusRequester = nameFocus,
                    testTag = "ssh-edit-name",
                )
                SshField(
                    value = form.address,
                    onValueChange = {
                        form = form.copy(address = it)
                        addressError = null
                    },
                    label = stringResource(R.string.ssh_field_address),
                    error = addressError,
                    focusRequester = addressFocus,
                    testTag = "ssh-edit-address",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                SshField(
                    value = form.port,
                    onValueChange = {
                        form = form.copy(port = it)
                        portError = null
                    },
                    label = stringResource(R.string.ssh_field_port),
                    error = portError,
                    focusRequester = portFocus,
                    testTag = "ssh-edit-port",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                SshField(
                    value = form.username,
                    onValueChange = {
                        form = form.copy(username = it)
                        usernameError = null
                    },
                    label = stringResource(R.string.ssh_field_username),
                    error = usernameError,
                    focusRequester = usernameFocus,
                    testTag = "ssh-edit-username",
                )
            }
            StarveilDivider(startInset = StarveilSpacing.cardInset)
            SshValueRow(
                title = stringResource(R.string.ssh_field_group),
                value = groups.firstOrNull { it.uuid == form.groupUuid }?.name
                    ?: stringResource(R.string.ssh_group_ungrouped),
                onClick = { showGroupPicker = true },
                testTag = "ssh-edit-group-row",
            )
        }

        Spacer(modifier = Modifier.height(StarveilSpacing.xl))
        // ---- Route ---------------------------------------------------------
        StarveilGroupHeading(name = stringResource(R.string.ssh_section_route), countText = "", a11y = stringResource(R.string.ssh_section_route))
        Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
        SshRouteSegmented(
            options = listOf(
                stringResource(R.string.ssh_route_seg_direct),
                stringResource(R.string.ssh_route_seg_split),
                stringResource(R.string.ssh_route_seg_node),
            ),
            selectedIndex = when (form.route) {
                "split" -> 1
                "node" -> 2
                else -> 0
            },
            onSelect = { index ->
                if (index == 0) form = form.copy(route = "direct")
                if (index == 1) form = form.copy(route = "split")
                if (index == 2) {
                    form = form.copy(route = "node")
                    if (
                        form.nodeName.isNullOrBlank() ||
                        form.nodeServer.isNullOrBlank() ||
                        form.nodePort == null
                    ) {
                        showNodePicker = true
                    }
                }
            },
            modifier = Modifier.testTag("ssh-edit-route"),
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        Text(
            text = stringResource(R.string.ssh_route_node_footnote),
            style = StarveilType.rowSub,
            color = StarveilColors.ink2,
            modifier = Modifier.testTag("ssh-route-footnote"),
        )
        if (form.route == "node") {
            val resolution = NodeResolver.resolve(
                form.nodeName,
                form.nodeServer,
                form.nodePort,
                nodes,
            )
            val available = resolution as? NodeResolution.Available
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            SshValueRow(
                title = stringResource(R.string.ssh_node_picker_field),
                value = when {
                    form.nodeName.isNullOrBlank() -> stringResource(R.string.ssh_node_picker_select)
                    available != null -> form.nodeName
                    else -> stringResource(R.string.ssh_node_unavailable_short)
                },
                onClick = { showNodePicker = true },
                testTag = "ssh-edit-node-row",
            )
            if (!form.nodeName.isNullOrBlank() && available == null) {
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                Text(
                    text = stringResource(R.string.ssh_route_node_unavailable_note),
                    style = StarveilType.rowSub,
                    color = sshErrorColor(),
                    modifier = Modifier.testTag("ssh-route-node-note"),
                )
            }
            if (nodeError != null) {
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                Text(
                    text = nodeError!!,
                    style = StarveilType.rowSub,
                    color = sshErrorColor(),
                    modifier = Modifier.testTag("ssh-edit-node-error"),
                )
            }
        }

        Spacer(modifier = Modifier.height(StarveilSpacing.xl))
        // ---- Jump chain ----------------------------------------------------
        StarveilGroupHeading(name = stringResource(R.string.ssh_jump_section), countText = "", a11y = stringResource(R.string.ssh_jump_section))
        Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
        StarveilCard(
            shape = StarveilShapes.sshCard,
            modifier = Modifier.testTag("ssh-edit-jump-card"),
        ) {
            Column(
                modifier = Modifier.padding(
                    start = StarveilSpacing.cardInset,
                    end = StarveilSpacing.cardInset,
                    top = StarveilSpacing.md,
                    bottom = StarveilSpacing.md,
                ),
                verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
            ) {
                SshValueRow(
                    title = stringResource(R.string.ssh_jump_field),
                    value = if (form.jumpChain.isEmpty()) {
                        stringResource(R.string.ssh_jump_none)
                    } else {
                        stringResource(R.string.ssh_jump_hops_count, form.jumpChain.size)
                    },
                    onClick = {
                        jumpError = null
                        showJumpPicker = true
                    },
                    testTag = "ssh-edit-jump-row",
                )
                if (form.jumpChain.isNotEmpty()) {
                    StarveilDivider()
                    form.jumpChain.forEachIndexed { index, id ->
                        val name = allHosts.firstOrNull { it.uuid == id }?.name ?: id
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.ssh_jump_hop_order, index + 1, name),
                                style = StarveilType.rowTitle,
                                color = StarveilColors.ink,
                                modifier = Modifier.weight(1f),
                            )
                            StarveilTextAction(
                                text = stringResource(R.string.ssh_jump_remove),
                                onClick = {
                                    form = form.copy(jumpChain = form.jumpChain - id)
                                    jumpError = null
                                },
                                modifier = Modifier.testTag("ssh-jump-remove-$index"),
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.ssh_jump_footnote),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                    modifier = Modifier.testTag("ssh-jump-footnote"),
                )
                if (jumpError != null) {
                    Text(
                        text = jumpError!!,
                        style = StarveilType.rowSub,
                        color = sshErrorColor(),
                        modifier = Modifier.testTag("ssh-edit-jump-error"),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(StarveilSpacing.xl))
        // ---- Login & session ----------------------------------------------
        StarveilGroupHeading(name = stringResource(R.string.ssh_section_login), countText = "", a11y = stringResource(R.string.ssh_section_login))
        Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
        StarveilCard(
            shape = StarveilShapes.sshCard,
            modifier = Modifier.testTag("ssh-edit-login-card"),
        ) {
            SshValueRow(
                title = stringResource(R.string.ssh_login_method),
                value = when (form.authMethod) {
                    "key" -> if (keyResolved != null) {
                        stringResource(R.string.ssh_login_key, keyResolved.name)
                    } else {
                        stringResource(R.string.ssh_login_key_missing)
                    }
                    "password_2fa" -> stringResource(R.string.ssh_login_password_2fa)
                    else -> stringResource(R.string.ssh_login_password)
                },
                onClick = { showLoginSheet = true },
                testTag = "ssh-edit-login-method",
            )
            if (keyError != null) {
                Text(
                    text = keyError!!,
                    style = StarveilType.footnote,
                    color = sshErrorColor(),
                    modifier = Modifier
                        .padding(horizontal = StarveilSpacing.cardInset)
                        .padding(bottom = StarveilSpacing.sm)
                        .testTag("ssh-edit-key-error"),
                )
            }
            StarveilDivider(startInset = StarveilSpacing.cardInset)
            SshSwitchRow(
                title = stringResource(R.string.ssh_save_password),
                subtitle = when {
                    form.savePassword && !form.hasStoredPassword -> stringResource(R.string.ssh_save_password_intent_only_sub)
                    !form.savePassword && form.hasStoredPassword -> stringResource(R.string.ssh_save_password_local_only_sub)
                    form.hasStoredPassword && staleSecret -> stringResource(R.string.ssh_save_password_stale_sub)
                    form.savePassword -> stringResource(R.string.ssh_save_password_on_sub)
                    else -> stringResource(R.string.ssh_save_password_off_sub)
                },
                checked = form.savePassword,
                onCheckedChange = { on ->
                    if (on) {
                        form = form.copy(savePassword = true)
                    } else if (form.hasStoredPassword) {
                        pendingClearPassword = true
                    } else {
                        form = form.copy(
                            savePassword = false,
                            syncPasswordIntent = false,
                            syncPasswordEffective = false,
                            passwordInput = "",
                        )
                        passwordError = null
                    }
                },
                testTag = "ssh-edit-save-password",
            )
            StarveilDivider(startInset = StarveilSpacing.cardInset)
            SshSwitchRow(
                title = stringResource(R.string.ssh_sync_password),
                subtitle = when {
                    form.syncPasswordIntent && !form.syncPasswordEffective ->
                        stringResource(R.string.ssh_sync_password_pending_sub)
                    form.syncPasswordEffective -> stringResource(R.string.ssh_sync_password_on_sub)
                    else -> stringResource(R.string.ssh_sync_password_off_sub)
                },
                checked = form.syncPasswordEffective,
                onCheckedChange = { on ->
                    if (!on) {
                        form = form.copy(syncPasswordIntent = false, syncPasswordEffective = false)
                    } else {
                        // Enabling sync auto-enables save and requires a
                        // ciphertext (or a password typed in this form).
                        if (!form.hasStoredPassword && form.passwordInput.isEmpty()) {
                            form = form.copy(savePassword = true)
                            passwordError = passwordRequired
                            passwordFocusRequest = true
                        } else {
                            form = form.copy(
                                savePassword = true,
                                syncPasswordIntent = true,
                                syncPasswordEffective = true,
                            )
                        }
                    }
                },
                testTag = "ssh-edit-sync-password",
            )
            if (passwordRowVisible) {
                StarveilDivider(startInset = StarveilSpacing.cardInset)
                Column(
                    modifier = Modifier.padding(
                        horizontal = StarveilSpacing.cardInset,
                        vertical = StarveilSpacing.md,
                    ),
                ) {
                    SshPasswordField(
                        value = form.passwordInput,
                        onValueChange = {
                            form = form.copy(passwordInput = it)
                            passwordError = null
                        },
                        label = stringResource(R.string.ssh_password_label),
                        placeholder = if (form.hasStoredPassword) {
                            stringResource(R.string.ssh_password_placeholder)
                        } else {
                            null
                        },
                        error = passwordError,
                        visible = showLoginPassword,
                        onToggleVisible = { showLoginPassword = !showLoginPassword },
                        requestFocus = passwordFocusRequest,
                        onFocusRequested = { passwordFocusRequest = false },
                    )
                    if (form.hasStoredPassword) {
                        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                        StarveilTextAction(
                            text = stringResource(R.string.ssh_clear_saved_password),
                            onClick = { pendingClearPassword = true },
                            modifier = Modifier.testTag("ssh-clear-saved-password"),
                        )
                    }
                }
            } else if (clearStoredRowVisible) {
                StarveilDivider(startInset = StarveilSpacing.cardInset)
                SshValueRow(
                    title = stringResource(R.string.ssh_clear_saved_password),
                    value = null,
                    onClick = { pendingClearPassword = true },
                    testTag = "ssh-clear-saved-password-row",
                )
            }
            StarveilDivider(startInset = StarveilSpacing.cardInset)
            SshSwitchRow(
                title = stringResource(R.string.ssh_tmux_restore),
                subtitle = stringResource(R.string.ssh_tmux_restore_sub),
                checked = form.tmuxEnabled,
                onCheckedChange = { form = form.copy(tmuxEnabled = it) },
                testTag = "ssh-edit-tmux-enabled",
            )
            StarveilDivider(startInset = StarveilSpacing.cardInset)
            SshSwitchRow(
                title = stringResource(R.string.ssh_osc52),
                subtitle = when {
                    form.osc52Intent && !form.osc52Effective ->
                        stringResource(R.string.ssh_osc52_pending_sub)
                    form.osc52Effective -> stringResource(R.string.ssh_osc52_on_sub)
                    else -> stringResource(R.string.ssh_osc52_off_sub)
                },
                checked = form.osc52Effective,
                onCheckedChange = { on ->
                    form = form.copy(osc52Intent = on, osc52Effective = on)
                },
                testTag = "ssh-edit-osc52",
            )
            StarveilDivider(startInset = StarveilSpacing.cardInset)
            Column(
                modifier = Modifier.padding(
                    horizontal = StarveilSpacing.cardInset,
                    vertical = StarveilSpacing.md,
                ),
            ) {
                SshField(
                    value = form.tmuxSession,
                    onValueChange = {
                        form = form.copy(tmuxSession = it)
                        sessionError = null
                    },
                    label = stringResource(R.string.ssh_tmux_session),
                    error = sessionError,
                    focusRequester = sessionFocus,
                    testTag = "ssh-edit-session-name",
                )
            }
            StarveilDivider(startInset = StarveilSpacing.cardInset)
            SshSwitchRow(
                title = stringResource(R.string.ssh_tmux_exclusive),
                subtitle = stringResource(R.string.ssh_tmux_exclusive_sub),
                checked = form.tmuxExclusive,
                onCheckedChange = { form = form.copy(tmuxExclusive = it) },
                testTag = "ssh-edit-tmux-exclusive",
            )
            if (form.uuid != null) {
                StarveilDivider(startInset = StarveilSpacing.cardInset)
                SshValueRow(
                    title = stringResource(R.string.ssh_tmux_reprobe),
                    subtitle = stringResource(R.string.ssh_tmux_reprobe_sub),
                    value = null,
                    onClick = {
                        onClearMultiplexerProbe()
                        Toast.makeText(
                            context,
                            context.getString(R.string.ssh_tmux_reprobe_done),
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                    testTag = "ssh-edit-tmux-reprobe",
                )
            }
            StarveilDivider(startInset = StarveilSpacing.cardInset)
            SshValueRow(
                title = stringResource(R.string.ssh_trusted_fingerprints),
                value = stringResource(R.string.ssh_trusted_count, knownHosts.size),
                onClick = { showTrusted = true },
                testTag = "ssh-edit-trusted-row",
            )
        }

        Spacer(modifier = Modifier.height(StarveilSpacing.xl))
        StarveilButton(
            text = stringResource(R.string.ssh_save),
            onClick = {
                if (validate()) {
                    onSave(buildRequest()) { result ->
                        result.exceptionOrNull()?.let { mapStoreError(it) }
                    }
                }
            },
            confirm = true,
            shape = StarveilShapes.sshButton,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.buttonHeight)
                .testTag("ssh-edit-save"),
        )
        if (form.uuid != null) {
            Spacer(modifier = Modifier.height(StarveilSpacing.controlStack))
            SshDangerTextButton(
                text = stringResource(R.string.ssh_delete_host),
                onClick = { pendingDelete = true },
                modifier = Modifier.testTag("ssh-edit-delete"),
            )
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.xl))
    }

    // ---- Login method dialog ----------------------------------------------
    if (showLoginSheet) {
        StarveilDialog(
            onDismissRequest = { showLoginSheet = false },
            containerColor = StarveilColors.card,
            shape = StarveilShapes.sshDialog,
            title = {
                Text(
                    stringResource(R.string.ssh_login_sheet_title),
                    style = StarveilType.dialogTitle,
                    color = StarveilColors.ink,
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = StarveilSpacing.sshDialogMaxHeight)
                        .verticalScroll(rememberScrollState()),
                ) {
                    StarveilRadioRow(
                        label = stringResource(R.string.ssh_login_key_section),
                        selected = form.authMethod == "key",
                        onSelect = {
                            val keep = form.keyUuid?.takeIf { id -> keys.any { it.uuid == id } }
                                ?: keys.singleOrNull()?.uuid
                            form = form.copy(authMethod = "key", keyUuid = keep)
                            keyError = null
                            if (keep != null) showLoginSheet = false
                        },
                    )
                    StarveilRadioRow(
                        label = stringResource(R.string.ssh_login_password),
                        selected = form.authMethod == "password",
                        onSelect = {
                            form = form.copy(authMethod = "password", keyUuid = null)
                            keyError = null
                            showLoginSheet = false
                        },
                    )
                    StarveilRadioRow(
                        label = stringResource(R.string.ssh_login_password_2fa),
                        selected = form.authMethod == "password_2fa",
                        onSelect = {
                            form = form.copy(authMethod = "password_2fa", keyUuid = null)
                            keyError = null
                            showLoginSheet = false
                        },
                    )
                    if (form.authMethod == "key") {
                        StarveilDivider(startInset = StarveilSpacing.cardInset)
                        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                        Text(
                            text = stringResource(R.string.ssh_login_key_section),
                            style = SshLabelStyle,
                            color = StarveilColors.ink2,
                            modifier = Modifier.padding(horizontal = StarveilSpacing.cardInset),
                        )
                        if (keys.isEmpty()) {
                            Text(
                                text = stringResource(R.string.ssh_login_no_keys),
                                style = StarveilType.rowSub,
                                color = StarveilColors.ink2,
                                modifier = Modifier.padding(StarveilSpacing.cardInset),
                            )
                        } else {
                            keys.forEach { key ->
                                StarveilRadioRow(
                                    label = key.name,
                                    description = key.fingerprint,
                                    selected = form.keyUuid == key.uuid,
                                    onSelect = {
                                        form = form.copy(keyUuid = key.uuid)
                                        keyError = null
                                        showLoginSheet = false
                                    },
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                        StarveilTextAction(
                            text = stringResource(R.string.ssh_login_open_keyvault),
                            onClick = {
                                showLoginSheet = false
                                onOpenKeyvault()
                            },
                            modifier = Modifier.padding(horizontal = StarveilSpacing.cardInset),
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                StarveilButton(
                    text = stringResource(R.string.ssh_close),
                    onClick = { showLoginSheet = false },
                    secondary = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight),
                )
            },
        )
    }

    // ---- Group picker dialog ----------------------------------------------
    if (showGroupPicker) {
        var newGroupMode by remember { mutableStateOf(false) }
        var newGroupName by remember { mutableStateOf("") }
        var newGroupError by remember { mutableStateOf<String?>(null) }
        val requiredMsg = stringResource(R.string.ssh_group_name_required)
        val duplicateMsg = stringResource(R.string.ssh_group_name_duplicate)
        StarveilDialog(
            onDismissRequest = { showGroupPicker = false },
            containerColor = StarveilColors.card,
            shape = StarveilShapes.sshDialog,
            title = {
                Text(
                    stringResource(R.string.ssh_field_group),
                    style = StarveilType.dialogTitle,
                    color = StarveilColors.ink,
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = StarveilSpacing.sshDialogMaxHeight)
                        .verticalScroll(rememberScrollState()),
                ) {
                    StarveilRadioRow(
                        label = stringResource(R.string.ssh_group_ungrouped),
                        selected = form.groupUuid == null,
                        onSelect = {
                            form = form.copy(groupUuid = null)
                            showGroupPicker = false
                        },
                    )
                    groups.forEach { group ->
                        StarveilRadioRow(
                            label = group.name,
                            selected = form.groupUuid == group.uuid,
                            onSelect = {
                                form = form.copy(groupUuid = group.uuid)
                                showGroupPicker = false
                            },
                        )
                    }
                    StarveilDivider(startInset = StarveilSpacing.cardInset)
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    if (!newGroupMode) {
                        StarveilTextAction(
                            text = stringResource(R.string.ssh_new_group_title),
                            onClick = {
                                newGroupMode = true
                                newGroupName = ""
                                newGroupError = null
                            },
                            modifier = Modifier
                                .padding(horizontal = StarveilSpacing.cardInset)
                                .testTag("ssh-edit-new-group"),
                        )
                    } else {
                        Column(
                            modifier = Modifier.padding(horizontal = StarveilSpacing.cardInset),
                        ) {
                            SshField(
                                value = newGroupName,
                                onValueChange = {
                                    newGroupName = it
                                    newGroupError = null
                                },
                                label = stringResource(R.string.ssh_group_name_label),
                                error = newGroupError,
                                testTag = "ssh-edit-new-group-input",
                            )
                            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                            Row(horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm)) {
                                StarveilButton(
                                    text = stringResource(R.string.ssh_cancel),
                                    onClick = { newGroupMode = false },
                                    secondary = true,
                                    wide = true,
                                    shape = StarveilShapes.sshButton,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = StarveilSpacing.buttonHeight),
                                )
                                StarveilButton(
                                    text = stringResource(R.string.ssh_save),
                                    onClick = {
                                        val trimmed = newGroupName.trim()
                                        when {
                                            trimmed.isEmpty() -> newGroupError = requiredMsg
                                            groups.any {
                                                it.name.equals(trimmed, ignoreCase = true)
                                            } -> newGroupError = duplicateMsg
                                            else -> onCreateGroup(trimmed) { ok, uuid ->
                                                if (ok && uuid != null) {
                                                    form = form.copy(groupUuid = uuid)
                                                    showGroupPicker = false
                                                } else {
                                                    newGroupError = duplicateMsg
                                                }
                                            }
                                        }
                                    },
                                    confirm = true,
                                    wide = true,
                                    shape = StarveilShapes.sshButton,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = StarveilSpacing.buttonHeight)
                                        .testTag("ssh-edit-new-group-save"),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                StarveilButton(
                    text = stringResource(R.string.ssh_close),
                    onClick = { showGroupPicker = false },
                    secondary = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight),
                )
            },
        )
    }

    // ---- Jump picker dialog ------------------------------------------------
    if (showJumpPicker) {
        val candidates = allHosts.filter { it.uuid != form.uuid }
        fun toggleJump(id: String) {
            val next = if (id in form.jumpChain) {
                form.jumpChain - id
            } else {
                form.jumpChain + id
            }
            val code = if (next.isEmpty()) null else JumpChain.validateForSave(form.uuid, next, allHosts)
            if (code != null) {
                jumpError = jumpMessage(code)
            } else {
                form = form.copy(jumpChain = next)
                jumpError = null
            }
        }
        StarveilDialog(
            onDismissRequest = { showJumpPicker = false },
            containerColor = StarveilColors.card,
            shape = StarveilShapes.sshDialog,
            modifier = Modifier.testTag("ssh-jump-picker-dialog"),
            title = {
                Text(
                    stringResource(R.string.ssh_jump_picker_title),
                    style = StarveilType.dialogTitle,
                    color = StarveilColors.ink,
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = StarveilSpacing.sshDialogMaxHeight)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (jumpError != null) {
                        Text(
                            text = jumpError!!,
                            style = StarveilType.rowSub,
                            color = sshErrorColor(),
                            modifier = Modifier
                                .padding(horizontal = StarveilSpacing.cardInset)
                                .testTag("ssh-jump-picker-error"),
                        )
                        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    }
                    if (candidates.isEmpty()) {
                        Text(
                            text = stringResource(R.string.ssh_jump_picker_empty),
                            style = StarveilType.rowSub,
                            color = StarveilColors.ink2,
                            modifier = Modifier.padding(horizontal = StarveilSpacing.cardInset),
                        )
                    } else {
                        candidates.forEach { h ->
                            val idx = form.jumpChain.indexOf(h.uuid)
                            JumpPickerRow(
                                label = h.name,
                                description = "${h.username}@${h.address}:${h.port}",
                                selected = idx >= 0,
                                order = if (idx >= 0) idx + 1 else null,
                                onClick = { toggleJump(h.uuid) },
                                testTag = "ssh-jump-option-${h.uuid}",
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                StarveilButton(
                    text = stringResource(R.string.ssh_close),
                    onClick = { showJumpPicker = false },
                    secondary = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight),
                )
            },
        )
    }

    // ---- Node picker dialog ------------------------------------------------
    if (showNodePicker) {
        val ungroupedLabel = stringResource(R.string.ssh_group_ungrouped)
        val sections = remember(nodes, ungroupedLabel) {
            val map = LinkedHashMap<String, MutableList<NodeRef>>()
            nodes.forEach { node ->
                val key = node.groupName?.takeIf { it.isNotBlank() } ?: ungroupedLabel
                map.getOrPut(key) { mutableListOf() }.add(node)
            }
            map.toList()
        }
        val current = NodeResolver.resolve(form.nodeName, form.nodeServer, form.nodePort, nodes)
        val selectedDefinition = (current as? NodeResolution.Available)?.node?.definitionId
        StarveilDialog(
            onDismissRequest = { showNodePicker = false },
            containerColor = StarveilColors.card,
            shape = StarveilShapes.sshDialog,
            modifier = Modifier.testTag("ssh-node-picker-dialog"),
            title = {
                Text(
                    stringResource(R.string.ssh_node_picker_title),
                    style = StarveilType.dialogTitle,
                    color = StarveilColors.ink,
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = StarveilSpacing.sshDialogMaxHeight)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (!form.nodeName.isNullOrBlank() && current !is NodeResolution.Available) {
                        Text(
                            text = stringResource(R.string.ssh_node_picker_unavailable),
                            style = StarveilType.rowSub,
                            color = sshErrorColor(),
                            modifier = Modifier
                                .padding(horizontal = StarveilSpacing.cardInset)
                                .testTag("ssh-node-picker-unavailable"),
                        )
                        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    }
                    if (nodes.isEmpty()) {
                        Text(
                            text = stringResource(R.string.ssh_node_picker_empty),
                            style = StarveilType.rowSub,
                            color = StarveilColors.ink2,
                            modifier = Modifier.padding(horizontal = StarveilSpacing.cardInset),
                        )
                    } else {
                        sections.forEachIndexed { sectionIndex, (title, members) ->
                            if (sectionIndex > 0) StarveilDivider(startInset = StarveilSpacing.cardInset)
                            Text(
                                text = stringResource(R.string.ssh_node_group_count, title, members.size),
                                style = SshLabelStyle,
                                color = StarveilColors.ink2,
                                modifier = Modifier
                                    .padding(horizontal = StarveilSpacing.cardInset)
                                    .padding(top = StarveilSpacing.sm, bottom = StarveilSpacing.xs)
                                    .testTag("ssh-node-group-$sectionIndex"),
                            )
                            members.forEach { node ->
                                NodePickerRow(
                                    label = node.name,
                                    description = node.definitionServer?.let { server ->
                                        node.definitionPort?.let { port -> "$server:$port" }
                                    },
                                    selected = selectedDefinition == node.definitionId,
                                    onClick = {
                                        form = form.copy(
                                            route = "node",
                                            nodeName = node.name,
                                            nodeServer = node.definitionServer,
                                            nodePort = node.definitionPort,
                                        )
                                        nodeError = null
                                        showNodePicker = false
                                    },
                                    testTag = "ssh-node-option-${node.definitionId}",
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                StarveilButton(
                    text = stringResource(R.string.ssh_close),
                    onClick = { showNodePicker = false },
                    secondary = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight),
                )
            },
        )
    }

    // ---- Trusted fingerprints dialog --------------------------------------
    if (showTrusted) {
        StarveilDialog(
            onDismissRequest = { showTrusted = false },
            containerColor = StarveilColors.card,
            shape = StarveilShapes.sshDialog,
            title = {
                Text(
                    stringResource(R.string.ssh_trusted_fingerprints),
                    style = StarveilType.dialogTitle,
                    color = StarveilColors.ink,
                )
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    if (knownHosts.isEmpty()) {
                        Text(
                            text = stringResource(R.string.ssh_trusted_empty),
                            style = StarveilType.rowSub,
                            color = StarveilColors.ink2,
                        )
                    } else {
                        knownHosts.forEach { kh ->
                            Column(modifier = Modifier.padding(vertical = StarveilSpacing.sm)) {
                                Text(
                                    text = "${kh.algorithm} · ${kh.port}",
                                    style = StarveilType.rowTitle,
                                    color = StarveilColors.ink,
                                )
                                Text(
                                    text = kh.fingerprint,
                                    style = StarveilType.rowSub,
                                    color = StarveilColors.ink2,
                                )
                            }
                            StarveilDivider(startInset = StarveilSpacing.none)
                        }
                        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                        SshDangerTextButton(
                            text = stringResource(R.string.ssh_trusted_clear),
                            onClick = { pendingClearTrusted = true },
                            modifier = Modifier.testTag("ssh-trusted-clear"),
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                StarveilButton(
                    text = stringResource(R.string.ssh_close),
                    onClick = { showTrusted = false },
                    secondary = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight),
                )
            },
        )
    }

    if (pendingClearTrusted) {
        val address = form.address.trim()
        val keyguard = remember { context.getSystemService(KeyguardManager::class.java) }
        val launcher = rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult(),
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                onClearKnownHosts(address) { ok ->
                    if (ok) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.ssh_trusted_cleared),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            }
            pendingClearTrusted = false
        }
        SshConfirmDialog(
            title = stringResource(R.string.ssh_trusted_fingerprints),
            text = stringResource(R.string.ssh_trusted_clear_confirm),
            confirmLabel = stringResource(R.string.ssh_trusted_clear),
            destructive = true,
            onConfirm = {
                if (address.isNotEmpty() && keyguard?.isDeviceSecure == true) {
                    val intent = keyguard.createConfirmDeviceCredentialIntent(
                        context.getString(R.string.ssh_trusted_fingerprints),
                        context.getString(R.string.ssh_trusted_clear_confirm),
                    )
                    if (intent != null) {
                        launcher.launch(intent)
                    } else {
                        onClearKnownHosts(address) { ok ->
                            if (ok) {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.ssh_trusted_cleared),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                        pendingClearTrusted = false
                    }
                } else {
                    if (address.isNotEmpty()) {
                        onClearKnownHosts(address) { ok ->
                            if (ok) {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.ssh_trusted_cleared),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    }
                    pendingClearTrusted = false
                    showTrusted = false
                }
            },
            onDismiss = { pendingClearTrusted = false },
        )
    }

    if (pendingDelete) {
        SshConfirmDialog(
            title = stringResource(R.string.ssh_delete_host),
            text = stringResource(R.string.ssh_delete_host_confirm),
            confirmLabel = stringResource(R.string.ssh_delete),
            destructive = true,
            onConfirm = {
                pendingDelete = false
                onDelete()
            },
            onDismiss = { pendingDelete = false },
        )
    }

    if (pendingClearPassword) {
        val turningOffSave = form.savePassword
        SshConfirmDialog(
            title = stringResource(R.string.ssh_clear_saved_password),
            text = stringResource(
                if (turningOffSave) R.string.ssh_confirm_turn_off_save
                else R.string.ssh_clear_saved_confirm,
            ),
            confirmLabel = stringResource(R.string.ssh_confirm),
            destructive = true,
            onConfirm = {
                pendingClearPassword = false
                form = form.copy(
                    savePassword = false,
                    syncPasswordIntent = false,
                    syncPasswordEffective = false,
                    hasStoredPassword = false,
                    passwordInput = "",
                    secretRev = null,
                    secretRevLocal = null,
                    clearStoredPassword = true,
                )
                passwordError = null
            },
            onDismiss = { pendingClearPassword = false },
        )
    }
}

@Composable
private fun NodePickerRow(
    label: String,
    description: String?,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.secondaryRowHeight)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.xs)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = StarveilType.rowTitle, color = StarveilColors.ink)
            if (description != null) {
                Text(text = description, style = StarveilType.rowSub, color = StarveilColors.ink2)
            }
        }
        if (selected) {
            Icon(
                imageVector = StarveilIcons.Check,
                contentDescription = stringResource(R.string.ssh_node_selected),
                tint = StarveilColors.accent,
                modifier = Modifier.size(StarveilSpacing.sshGlyphSize),
            )
        }
    }
}

@Composable
private fun JumpPickerRow(
    label: String,
    description: String?,
    selected: Boolean,
    order: Int?,
    onClick: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.secondaryRowHeight)
            .selectable(selected = selected, role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.xs)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = StarveilType.rowTitle, color = StarveilColors.ink)
            if (description != null) {
                Text(text = description, style = StarveilType.rowSub, color = StarveilColors.ink2)
            }
        }
        if (selected) {
            Text(
                text = stringResource(R.string.ssh_jump_hop_order, order ?: 0, label),
                style = StarveilType.rowSub,
                color = StarveilColors.accent,
            )
            Spacer(modifier = Modifier.width(StarveilSpacing.xs))
            Icon(
                imageVector = StarveilIcons.Check,
                contentDescription = stringResource(R.string.ssh_node_selected),
                tint = StarveilColors.accent,
                modifier = Modifier.size(StarveilSpacing.sshGlyphSize),
            )
        }
    }
}

@Composable
private fun SshDangerTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.buttonHeight)
            .clip(StarveilShapes.sshButton)
            .background(StarveilColors.segBg)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = StarveilType.button.copy(fontWeight = FontWeight(600)),
            color = sshErrorColor(),
        )
    }
}
