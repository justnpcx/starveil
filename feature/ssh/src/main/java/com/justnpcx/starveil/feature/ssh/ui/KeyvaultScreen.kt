package com.justnpcx.starveil.feature.ssh.ui

import com.justnpcx.starveil.core.ui.components.StarveilDialog

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.ui.components.StarveilEmptyState
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilRadioRow
import com.justnpcx.starveil.core.ui.components.StarveilSwitch
import com.justnpcx.starveil.core.ui.components.StarveilTextAction
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.writeClipboard
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.crypto.JcaKeyAuthCipher
import com.justnpcx.starveil.feature.ssh.crypto.SshKeyAlgorithm
import com.justnpcx.starveil.feature.ssh.crypto.SshKeyImportError
import com.justnpcx.starveil.feature.ssh.crypto.SshKeyParser
import com.justnpcx.starveil.feature.ssh.data.KeyImportOutcome
import com.justnpcx.starveil.feature.ssh.data.SshHostEntity
import com.justnpcx.starveil.feature.ssh.data.SshKeyEntity
import java.io.ByteArrayOutputStream
import java.io.InputStream
import javax.crypto.Cipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_IMPORT_KEY_BYTES = 1024 * 1024

@Composable
fun KeyvaultScreen(
    viewModel: KeyvaultViewModel = hiltViewModel(),
) {
    val keys by viewModel.keys.collectAsStateWithLifecycle()
    val hosts by viewModel.hosts.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exportingKeyUuid by remember { mutableStateOf<String?>(null) }
    var exportAuthCipher by remember { mutableStateOf<Cipher?>(null) }

    suspend fun gate(prompt: String, cipher: Cipher? = null): AuthGateResult {
        val activity = context.findFragmentActivity() ?: return AuthGateResult.UNAVAILABLE
        return authenticateWithBiometric(
            activity = activity,
            title = context.getString(R.string.ssh_key_gate_title),
            subtitle = prompt,
            cipher = cipher,
        )
    }

    fun showGateResult(result: AuthGateResult) {
        val text = when (result) {
            AuthGateResult.SUCCESS -> return
            AuthGateResult.UNAVAILABLE -> R.string.ssh_key_gate_unavailable
            AuthGateResult.LOCKED -> R.string.ssh_key_gate_locked
            AuthGateResult.CANCELLED -> R.string.ssh_key_gate_cancelled
            AuthGateResult.ERROR -> R.string.ssh_key_gate_failed
        }
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }

    fun closeExport() {
        exportingKeyUuid = null
        exportAuthCipher = null
    }

    val exportingKey = exportingKeyUuid?.let { uuid -> keys.firstOrNull { it.uuid == uuid } }
    if (exportingKey != null) {
        BackHandler { closeExport() }
        val authCipher = exportAuthCipher?.let { JcaKeyAuthCipher(it, encrypt = false) }
        KeyExportScreen(
            key = exportingKey,
            onBack = { closeExport() },
            onExport = { original, exportPassphrase ->
                viewModel.exportKey(exportingKey, original, exportPassphrase, authCipher)
            },
        )
        return
    }

    KeyvaultContent(
        keys = keys,
        hosts = hosts,
        onGenerate = { name, algorithm, done ->
            scope.launch {
                val r = viewModel.generateKey(name, algorithm)
                if (r.isSuccess) {
                    Toast.makeText(context, R.string.ssh_key_created, Toast.LENGTH_SHORT).show()
                }
                done(r.isSuccess)
            }
        },
        onDelete = { uuid, done ->
            scope.launch {
                val g = gate(context.getString(R.string.ssh_key_delete_gate))
                if (g != AuthGateResult.SUCCESS) {
                    showGateResult(g)
                    done(false)
                    return@launch
                }
                val r = viewModel.deleteKey(uuid)
                done(r.isSuccess)
            }
        },
        onImport = { name, bytes, passphrase, done ->
            scope.launch {
                val outcome = try {
                    viewModel.importKey(name, bytes, passphrase)
                        .getOrElse { KeyImportOutcome.Rejected(SshKeyImportError.InvalidKey(it.message)) }
                } finally {
                    bytes.fill(0)
                }
                done(outcome)
            }
        },
        onRename = { uuid, name, done ->
            scope.launch {
                val r = viewModel.renameKey(uuid, name)
                if (r.isSuccess) {
                    Toast.makeText(context, R.string.ssh_key_renamed, Toast.LENGTH_SHORT).show()
                }
                done(r.isSuccess)
            }
        },
        onSetSyncOptIn = { uuid, enabled, done ->
            scope.launch {
                val g = gate(context.getString(R.string.ssh_key_sync_gate))
                if (g != AuthGateResult.SUCCESS) {
                    showGateResult(g)
                    done(false)
                    return@launch
                }
                val r = viewModel.setSyncOptIn(uuid, enabled)
                done(r.isSuccess)
            }
        },
        onExportStart = { key, done ->
            scope.launch {
                val needsAuth = viewModel.keyMaterialRequiresAuth(key)
                val cipher = if (needsAuth) viewModel.newAuthCipher(key, encrypt = false) else null
                if (needsAuth && cipher == null) {
                    Toast.makeText(context, R.string.ssh_key_gate_failed, Toast.LENGTH_SHORT).show()
                    done(false)
                    return@launch
                }
                val g = gate(context.getString(R.string.ssh_key_export_gate), cipher)
                if (g != AuthGateResult.SUCCESS) {
                    showGateResult(g)
                    done(false)
                    return@launch
                }
                exportAuthCipher = cipher
                exportingKeyUuid = key.uuid
                done(true)
            }
        },
        onSetRequireAuth = { key, enabled, done ->
            scope.launch {
                val cipher = viewModel.newAuthCipher(key, encrypt = enabled)
                if (cipher == null) {
                    Toast.makeText(context, R.string.ssh_key_gate_failed, Toast.LENGTH_SHORT).show()
                    done(false)
                    return@launch
                }
                val g = gate(context.getString(R.string.ssh_key_auth_gate_title), cipher)
                if (g != AuthGateResult.SUCCESS) {
                    showGateResult(g)
                    done(false)
                    return@launch
                }
                val r = viewModel.setRequireAuthEachConnect(
                    uuid = key.uuid,
                    enabled = enabled,
                    authCipher = JcaKeyAuthCipher(cipher, enabled),
                )
                if (r.isSuccess) {
                    Toast.makeText(context, R.string.ssh_key_auth_changed, Toast.LENGTH_SHORT).show()
                }
                done(r.isSuccess)
            }
        },
    )
}

@Composable
internal fun KeyvaultContent(
    keys: List<SshKeyEntity>,
    hosts: List<SshHostEntity>,
    onGenerate: (String, SshKeyAlgorithm, (Boolean) -> Unit) -> Unit,
    onDelete: (String, (Boolean) -> Unit) -> Unit,
    onImport: (String, ByteArray, String?, (KeyImportOutcome) -> Unit) -> Unit = { _, bytes, _, done ->
        bytes.fill(0)
        done(KeyImportOutcome.Rejected(SshKeyImportError.InvalidKey()))
    },
    onRename: (String, String, (Boolean) -> Unit) -> Unit = { _, _, done -> done(true) },
    onSetSyncOptIn: (String, Boolean, (Boolean) -> Unit) -> Unit = { _, _, done -> done(true) },
    onExportStart: (SshKeyEntity, (Boolean) -> Unit) -> Unit = { _, done -> done(true) },
    onSetRequireAuth: (SshKeyEntity, Boolean, (Boolean) -> Unit) -> Unit = { _, _, done -> done(true) },
) {
    val context = LocalContext.current
    var showGenerate by remember { mutableStateOf(false) }
    var showImport by remember { mutableStateOf(false) }
    var selectedUuid by remember { mutableStateOf<String?>(null) }
    var pendingDeleteUuid by remember { mutableStateOf<String?>(null) }
    var showRename by remember { mutableStateOf(false) }
    var showAuthEnableConfirm by remember { mutableStateOf(false) }

    val selectedKey = selectedUuid?.let { uuid -> keys.firstOrNull { it.uuid == uuid } }
    val pendingDelete = pendingDeleteUuid?.let { uuid -> keys.firstOrNull { it.uuid == uuid } }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = StarveilSpacing.pageMargin),
        ) {
            Spacer(modifier = Modifier.height(StarveilSpacing.secondaryTitleToContent))
            if (keys.isEmpty()) {
                StarveilEmptyState(
                    icon = StarveilIcons.Lock,
                    title = stringResource(R.string.ssh_keyvault_empty_title),
                    body = stringResource(R.string.ssh_keyvault_empty_body),
                    modifier = Modifier.testTag("ssh-keyvault-empty"),
                )
            } else {
                StarveilCard(
                    shape = StarveilShapes.sshCard,
                    modifier = Modifier.testTag("ssh-keyvault-list"),
                ) {
                    keys.forEachIndexed { index, key ->
                        if (index > 0) StarveilDivider(startInset = StarveilSpacing.cardInset)
                        KeyListRow(
                            key = key,
                            onClick = { selectedUuid = key.uuid },
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.lg))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = StarveilSpacing.pageMargin, vertical = StarveilSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.md),
        ) {
            StarveilButton(
                text = stringResource(R.string.ssh_import_key),
                onClick = { showImport = true },
                secondary = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-keyvault-import"),
            )
            StarveilButton(
                text = stringResource(R.string.ssh_generate_key),
                onClick = { showGenerate = true },
                confirm = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-keyvault-generate"),
            )
        }
    }

    if (showGenerate) {
        GenerateKeyDialog(
            onDismiss = { showGenerate = false },
            onGenerate = { name, algorithm ->
                onGenerate(name, algorithm) { ok ->
                    if (ok) showGenerate = false
                }
            },
        )
    }

    if (showImport) {
        ImportKeyDialog(
            onDismiss = { showImport = false },
            onOpenExisting = { uuid ->
                showImport = false
                selectedUuid = uuid
            },
            onImport = { name, bytes, passphrase, done ->
                onImport(name, bytes, passphrase) { outcome ->
                    done(outcome)
                }
            },
        )
    }

    selectedKey?.let { key ->
        val refHosts = hosts.filter { it.keyUuid == key.uuid }
        StarveilDialog(
            onDismissRequest = { selectedUuid = null },
            containerColor = StarveilColors.card,
            shape = StarveilShapes.sshDialog,
            title = {
                Text(
                    stringResource(R.string.ssh_key_detail_title),
                    style = StarveilType.dialogTitle,
                    color = StarveilColors.ink,
                )
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = key.name,
                        style = StarveilType.rowTitle,
                        color = StarveilColors.ink,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("ssh-key-detail-name"),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    KeyValue(stringResource(R.string.ssh_key_algorithm), key.algorithm)
                    KeyValue(stringResource(R.string.ssh_key_fingerprint), key.fingerprint)
                    KeyValue(
                        stringResource(R.string.ssh_key_detail_source),
                        stringResource(
                            if (key.source == "imported") {
                                R.string.ssh_key_source_imported
                            } else {
                                R.string.ssh_key_source_generated
                            },
                        ),
                    )
                    KeyValue(
                        stringResource(R.string.ssh_key_detail_created),
                        formatDateTime(key.createdAt),
                    )
                    KeyValue(stringResource(R.string.ssh_key_public), key.publicKey)
                    if (key.privateEncrypted != 0) {
                        Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                        Text(
                            text = stringResource(R.string.ssh_key_passphrase_note),
                            style = StarveilType.rowSub,
                            color = StarveilColors.ink2,
                        )
                    }
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    StarveilTextAction(
                        text = stringResource(R.string.ssh_copy_public_key),
                        onClick = {
                            writeClipboard(context, key.publicKey, "SSH public key")
                            Toast.makeText(
                                context,
                                context.getString(R.string.ssh_copied_public_key),
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                        modifier = Modifier.testTag("ssh-key-copy-public"),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                    StarveilTextAction(
                        text = stringResource(R.string.ssh_key_copy_authorized),
                        onClick = {
                            val line = SshKeyParser.authorizedKeysLine(key.publicKey, key.name)
                            writeClipboard(context, line, "SSH authorized_keys")
                            Toast.makeText(
                                context,
                                context.getString(R.string.ssh_copied_authorized),
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                        modifier = Modifier.testTag("ssh-key-copy-authorized"),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    Text(
                        text = stringResource(R.string.ssh_key_detail_referencing_hosts),
                        style = SshLabelStyle,
                        color = StarveilColors.ink2,
                    )
                    if (refHosts.isEmpty()) {
                        Text(
                            text = stringResource(R.string.ssh_key_detail_no_hosts),
                            style = StarveilType.rowSub,
                            color = StarveilColors.ink2,
                        )
                    } else {
                        refHosts.forEach { host ->
                            Text(
                                text = "${host.name} · ${host.address}",
                                style = StarveilType.rowSub,
                                color = StarveilColors.ink,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    StarveilTextAction(
                        text = stringResource(R.string.ssh_key_rename),
                        onClick = { showRename = true },
                        modifier = Modifier.testTag("ssh-key-rename"),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    if (key.source == "imported") {
                        val syncOn = key.syncOptInEffective == 1
                        val syncPending = key.syncOptIn == 1 && key.syncOptInEffective == 0
                        SshSwitchRow(
                            title = stringResource(R.string.ssh_key_sync_switch_title),
                            subtitle = stringResource(
                                when {
                                    syncOn -> R.string.ssh_key_sync_switch_on_sub
                                    syncPending -> R.string.ssh_key_sync_switch_pending_sub
                                    else -> R.string.ssh_key_sync_switch_off_sub
                                },
                            ),
                            checked = syncOn,
                            onCheckedChange = { next -> onSetSyncOptIn(key.uuid, next) {} },
                            modifier = Modifier.testTag("ssh-key-sync-switch"),
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.ssh_key_sync_generated_note),
                            style = StarveilType.rowSub,
                            color = StarveilColors.ink2,
                        )
                    }
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    val authOn = key.requireAuthEachConnect == 1
                    SshSwitchRow(
                        title = stringResource(R.string.ssh_key_auth_toggle_title),
                        subtitle = stringResource(
                            if (authOn) {
                                R.string.ssh_key_auth_toggle_on_sub
                            } else {
                                R.string.ssh_key_auth_toggle_off_sub
                            },
                        ),
                        checked = authOn,
                        onCheckedChange = { next ->
                            if (next) {
                                showAuthEnableConfirm = true
                            } else {
                                onSetRequireAuth(key, false) {}
                            }
                        },
                        modifier = Modifier.testTag("ssh-key-require-auth-switch"),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    StarveilTextAction(
                        text = stringResource(R.string.ssh_key_export),
                        onClick = {
                            onExportStart(key) { ok -> if (ok) selectedUuid = null }
                        },
                        modifier = Modifier.testTag("ssh-key-export"),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = StarveilSpacing.buttonHeight)
                            .clip(StarveilShapes.sshButton)
                            .background(StarveilColors.segBg)
                            .clickable(role = Role.Button) { pendingDeleteUuid = key.uuid }
                            .testTag("ssh-key-delete"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.ssh_delete_key),
                            style = StarveilType.button,
                            color = sshErrorColor(),
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                StarveilButton(
                    text = stringResource(R.string.ssh_close),
                    onClick = { selectedUuid = null },
                    secondary = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight),
                )
            },
        )

        if (showRename) {
            var renameValue by remember(key.uuid) { mutableStateOf(key.name) }
            var renameError by remember(key.uuid) { mutableStateOf<String?>(null) }
            val required = stringResource(R.string.ssh_key_name_required)
            SshPromptDialog(
                title = stringResource(R.string.ssh_key_rename_title),
                label = stringResource(R.string.ssh_key_name),
                value = renameValue,
                onValueChange = {
                    renameValue = it
                    renameError = null
                },
                error = renameError,
                confirmLabel = stringResource(R.string.ssh_save),
                onConfirm = {
                    if (renameValue.trim().isEmpty()) {
                        renameError = required
                    } else {
                        onRename(key.uuid, renameValue.trim()) { ok ->
                            if (ok) showRename = false else renameError = required
                        }
                    }
                },
                onDismiss = { showRename = false },
            )
        }

        if (showAuthEnableConfirm) {
            SshConfirmDialog(
                title = stringResource(R.string.ssh_key_auth_enable_title),
                text = stringResource(R.string.ssh_key_auth_enable_body),
                confirmLabel = stringResource(R.string.ssh_confirm),
                onConfirm = {
                    showAuthEnableConfirm = false
                    onSetRequireAuth(key, true) {}
                },
                onDismiss = { showAuthEnableConfirm = false },
            )
        }
    }

    pendingDelete?.let { key ->
        val refHosts = hosts.filter { it.keyUuid == key.uuid }
        val count = refHosts.size
        StarveilDialog(
            onDismissRequest = { pendingDeleteUuid = null },
            containerColor = StarveilColors.card,
            shape = StarveilShapes.sshDialog,
            title = {
                Text(
                    stringResource(R.string.ssh_delete_key),
                    style = StarveilType.dialogTitle,
                    color = StarveilColors.ink,
                )
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = if (count > 0) {
                            stringResource(R.string.ssh_delete_key_confirm, count)
                        } else {
                            stringResource(R.string.ssh_delete_key_confirm_zero)
                        },
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink2,
                    )
                    if (refHosts.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                        Text(
                            text = stringResource(R.string.ssh_key_delete_hosts_heading),
                            style = SshLabelStyle,
                            color = StarveilColors.ink2,
                        )
                        refHosts.forEach { host ->
                            Text(
                                text = host.name,
                                style = StarveilType.rowSub,
                                color = StarveilColors.ink,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                StarveilButton(
                    text = stringResource(R.string.ssh_delete),
                    onClick = {
                        pendingDeleteUuid = null
                        selectedUuid = null
                        onDelete(key.uuid) {}
                    },
                    destructive = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight),
                )
            },
            dismissButton = {
                StarveilButton(
                    text = stringResource(R.string.ssh_cancel),
                    onClick = { pendingDeleteUuid = null },
                    secondary = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight),
                )
            },
        )
    }
}

@Composable
private fun KeyListRow(
    key: SshKeyEntity,
    onClick: () -> Unit,
) {
    val source = stringResource(
        if (key.source == "imported") R.string.ssh_key_source_imported
        else R.string.ssh_key_source_generated,
    )
    val sync = when {
        key.source != "imported" -> stringResource(R.string.ssh_key_sync_public_only)
        key.syncOptInEffective == 1 -> stringResource(R.string.ssh_key_sync_on)
        key.syncOptIn == 1 -> stringResource(R.string.ssh_key_sync_pending)
        else -> stringResource(R.string.ssh_key_sync_off)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.sshRowMinHeight)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.md)
            .testTag("ssh-key-row-${key.uuid}"),
    ) {
        Text(
            text = key.name,
            style = StarveilType.rowTitle,
            color = StarveilColors.ink,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("ssh-key-name-${key.uuid}"),
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
        Text(
            text = "${key.algorithm} · ${key.fingerprint}",
            style = StarveilType.rowSub,
            color = StarveilColors.ink2,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("ssh-key-meta-${key.uuid}"),
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
        Text(
            text = "$source · $sync",
            style = StarveilType.rowSub,
            color = StarveilColors.ink2,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GenerateKeyDialog(
    onDismiss: () -> Unit,
    onGenerate: (String, SshKeyAlgorithm) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var algorithm by remember { mutableStateOf(SshKeyAlgorithm.ED25519) }
    var error by remember { mutableStateOf<String?>(null) }
    val required = stringResource(R.string.ssh_key_name_required)
    StarveilDialog(
        onDismissRequest = onDismiss,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        modifier = Modifier.testTag("ssh-key-generate-dialog"),
        title = {
            Text(
                stringResource(R.string.ssh_generate_key),
                style = StarveilType.dialogTitle,
                color = StarveilColors.ink,
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                SshField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    label = stringResource(R.string.ssh_key_name),
                    error = error,
                    testTag = "ssh-key-generate-name",
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                Text(
                    text = stringResource(R.string.ssh_key_generate_algorithm_label),
                    style = SshLabelStyle,
                    color = StarveilColors.ink2,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                StarveilCard(shape = StarveilShapes.sshCard) {
                    StarveilRadioRow(
                        label = stringResource(R.string.ssh_key_generate_alg_ed25519),
                        selected = algorithm == SshKeyAlgorithm.ED25519,
                        onSelect = { algorithm = SshKeyAlgorithm.ED25519 },
                        modifier = Modifier.testTag("ssh-key-alg-ed25519"),
                    )
                    StarveilDivider(startInset = StarveilSpacing.cardInset)
                    StarveilRadioRow(
                        label = stringResource(R.string.ssh_key_generate_alg_ecdsa),
                        selected = algorithm == SshKeyAlgorithm.ECDSA_P256,
                        onSelect = { algorithm = SshKeyAlgorithm.ECDSA_P256 },
                        modifier = Modifier.testTag("ssh-key-alg-ecdsa"),
                    )
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                Text(
                    text = stringResource(R.string.ssh_key_generate_rsa_note),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                Text(
                    text = stringResource(R.string.ssh_key_generate_register_hint),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
            }
        },
        confirmButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_generate_key),
                onClick = {
                    if (name.trim().isEmpty()) {
                        error = required
                    } else {
                        onGenerate(name.trim(), algorithm)
                    }
                },
                confirm = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-key-generate-confirm"),
            )
        },
        dismissButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_cancel),
                onClick = onDismiss,
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight),
            )
        },
    )
}

@Composable
private fun ImportKeyDialog(
    onDismiss: () -> Unit,
    onOpenExisting: (String) -> Unit,
    onImport: (String, ByteArray, String?, (KeyImportOutcome) -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var pasted by remember { mutableStateOf("") }
    var passphrase by remember { mutableStateOf("") }
    var passphraseVisible by remember { mutableStateOf(false) }
    var selectedBytes by remember { mutableStateOf<ByteArray?>(null) }
    var selectedName by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var duplicateUuid by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun clearSecrets() {
        pasted = ""
        passphrase = ""
        selectedBytes?.fill(0)
        selectedBytes = null
        selectedName = null
        passphraseVisible = false
    }

    fun dismiss() {
        clearSecrets()
        onDismiss()
    }

    SecureScreenEffect()

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val read = readPrivateKeyFile(context, uri)
        if (read == null) {
            error = context.getString(R.string.ssh_import_file_read_failed)
        } else {
            selectedBytes?.fill(0)
            selectedBytes = read.bytes
            selectedName = read.name
            if (name.isBlank()) {
                name = read.name.substringBeforeLast('.')
            }
            error = null
            duplicateUuid = null
        }
    }

    StarveilDialog(
        onDismissRequest = { dismiss() },
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        modifier = Modifier.testTag("ssh-key-import-dialog"),
        title = {
            Text(
                stringResource(R.string.ssh_import_title),
                style = StarveilType.dialogTitle,
                color = StarveilColors.ink,
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                SshField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    label = stringResource(R.string.ssh_import_name_label),
                    testTag = "ssh-key-import-name",
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StarveilButton(
                        text = stringResource(R.string.ssh_import_choose_file),
                        onClick = {
                            try {
                                filePicker.launch(arrayOf("*/*"))
                            } catch (e: ActivityNotFoundException) {
                                error = context.getString(R.string.ssh_file_picker_unavailable)
                            }
                        },
                        secondary = true,
                        shape = StarveilShapes.sshButton,
                        modifier = Modifier
                            .heightIn(min = StarveilSpacing.buttonHeight)
                            .testTag("ssh-key-import-file"),
                    )
                    Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                    Text(
                        text = selectedName ?: stringResource(R.string.ssh_import_no_file),
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink2,
                    )
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                Text(
                    text = stringResource(R.string.ssh_import_paste_label),
                    style = SshLabelStyle,
                    color = StarveilColors.ink2,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                SshSecretMultilineField(
                    value = pasted,
                    onValueChange = {
                        pasted = it
                        error = null
                        duplicateUuid = null
                    },
                    modifier = Modifier.testTag("ssh-key-import-paste"),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                SshPasswordField(
                    value = passphrase,
                    onValueChange = {
                        passphrase = it
                        error = null
                    },
                    label = stringResource(R.string.ssh_import_passphrase_label),
                    visible = passphraseVisible,
                    onToggleVisible = { passphraseVisible = !passphraseVisible },
                )
                error?.let {
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    Text(
                        text = it,
                        style = StarveilType.rowSub,
                        color = sshErrorColor(),
                        modifier = Modifier.testTag("ssh-key-import-error"),
                    )
                }
                duplicateUuid?.let { uuid ->
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    Text(
                        text = stringResource(R.string.ssh_import_duplicate),
                        style = StarveilType.rowSub,
                        color = sshErrorColor(),
                        modifier = Modifier.testTag("ssh-key-import-duplicate"),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                    StarveilTextAction(
                        text = stringResource(R.string.ssh_import_duplicate_open),
                        onClick = {
                            clearSecrets()
                            onOpenExisting(uuid)
                        },
                        modifier = Modifier.testTag("ssh-key-import-open-existing"),
                    )
                }
            }
        },
        confirmButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_import_confirm),
                onClick = {
                    if (busy) return@StarveilButton
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        error = context.getString(R.string.ssh_key_name_required)
                        return@StarveilButton
                    }
                    val bytes = selectedBytes?.copyOf() ?: pasted.toByteArray(Charsets.UTF_8)
                    if (bytes.isEmpty() || bytes.all { it == 0.toByte() }) {
                        bytes.fill(0)
                        error = context.getString(R.string.ssh_import_error_empty)
                        return@StarveilButton
                    }
                    busy = true
                    val pass = passphrase.takeIf { it.isNotEmpty() }
                    onImport(trimmed, bytes, pass) { outcome ->
                        busy = false
                        when (outcome) {
                            is KeyImportOutcome.Created -> {
                                Toast.makeText(
                                    context,
                                    R.string.ssh_import_created,
                                    Toast.LENGTH_SHORT,
                                ).show()
                                clearSecrets()
                                onDismiss()
                            }
                            is KeyImportOutcome.Duplicate -> {
                                duplicateUuid = outcome.existingUuid
                                error = null
                                Toast.makeText(
                                    context,
                                    R.string.ssh_import_duplicate,
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                            is KeyImportOutcome.Rejected -> {
                                error = importErrorText(context, outcome.error)
                                duplicateUuid = null
                            }
                        }
                    }
                },
                confirm = true,
                enabled = !busy,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-key-import-confirm"),
            )
        },
        dismissButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_cancel),
                onClick = { dismiss() },
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight),
            )
        },
    )
}

private data class ImportedFile(val name: String, val bytes: ByteArray)

private fun readPrivateKeyFile(context: Context, uri: Uri): ImportedFile? {
    val name = queryDisplayName(context, uri) ?: "key"
    val bytes = try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            readLimited(input, MAX_IMPORT_KEY_BYTES)
        }
    } catch (e: Exception) {
        null
    }
    if (bytes == null) {
        Toast.makeText(context, R.string.ssh_import_file_too_large, Toast.LENGTH_SHORT).show()
        return null
    }
    return ImportedFile(name, bytes)
}

private fun readLimited(input: InputStream, max: Int): ByteArray? {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    var total = 0
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        total += read
        if (total > max) return null
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

private fun queryDisplayName(context: Context, uri: Uri): String? =
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }.getOrNull()

private fun importErrorText(context: Context, error: SshKeyImportError): String = when (error) {
    SshKeyImportError.Empty -> context.getString(R.string.ssh_import_error_empty)
    SshKeyImportError.NotPrivateKey -> context.getString(R.string.ssh_import_error_not_private)
    SshKeyImportError.PassphraseRequired ->
        context.getString(R.string.ssh_import_error_passphrase_required)
    SshKeyImportError.WrongPassphrase ->
        context.getString(R.string.ssh_import_error_wrong_passphrase)
    is SshKeyImportError.UnsupportedCertificate ->
        context.getString(R.string.ssh_import_error_certificate)
    is SshKeyImportError.UnsupportedEcdsaCurve -> {
        val curve = when (error.curve) {
            "nistp384" -> "P-384"
            "nistp521" -> "P-521"
            else -> error.curve
        }
        context.getString(R.string.ssh_import_error_curve, curve)
    }
    is SshKeyImportError.RsaTooSmall ->
        context.getString(R.string.ssh_import_error_rsa_small, error.bits)
    is SshKeyImportError.UnsupportedRsaSize ->
        context.getString(R.string.ssh_import_error_rsa_size, error.bits)
    is SshKeyImportError.UnsupportedKeyType ->
        context.getString(R.string.ssh_import_error_unsupported_type, error.keyType)
    is SshKeyImportError.InvalidKey -> context.getString(R.string.ssh_import_error_invalid)
}

/** Multiline credential field: Android EditText so NO_PERSONALIZED_LEARNING is set. */
@Composable
private fun SshSecretMultilineField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ink = StarveilColors.ink
    val ink2 = StarveilColors.ink2
    val card = StarveilColors.fieldBg
    val bodySp = StarveilType.body.fontSize.value
    val border = StarveilColors.line
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.detailLabel)
            .clip(StarveilShapes.input)
            .background(card)
            .border(StarveilSpacing.hairline, border, StarveilShapes.input)
            .padding(horizontal = StarveilSpacing.md, vertical = StarveilSpacing.xs),
    ) {
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.sshRowMinHeight + StarveilSpacing.lg),
            factory = { ctx ->
                EditText(ctx).apply {
                    background = null
                    setPadding(0, 0, 0, 0)
                    isSingleLine = false
                    minLines = 3
                    gravity = android.view.Gravity.TOP or android.view.Gravity.START
                    setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, bodySp)
                    imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                    inputType = android.text.InputType.TYPE_CLASS_TEXT or
                        android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                        android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    setTextColor(ink.toArgbInt())
                    setHintTextColor(ink2.toArgbInt())
                    addTextChangedListener(
                        object : android.text.TextWatcher {
                            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {
                                val next = s?.toString().orEmpty()
                                if (next != value) onValueChange(next)
                            }
                            override fun afterTextChanged(s: android.text.Editable?) = Unit
                        },
                    )
                }
            },
            update = { view ->
                if (view.text.toString() != value) {
                    view.setText(value)
                    view.setSelection(value.length)
                }
                view.setTextColor(ink.toArgbInt())
                view.setHintTextColor(ink2.toArgbInt())
                view.imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            },
        )
    }
}

private fun Color.toArgbInt(): Int = android.graphics.Color.argb(
    (alpha * 255f + 0.5f).toInt(),
    (red * 255f + 0.5f).toInt(),
    (green * 255f + 0.5f).toInt(),
    (blue * 255f + 0.5f).toInt(),
)

@Composable
internal fun KeyExportScreen(
    key: SshKeyEntity,
    onBack: () -> Unit,
    onExport: suspend (String?, String) -> Result<String>,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val memory = remember { ExportMemory() }
    var originalVisible by remember { mutableStateOf(false) }
    var newVisible by remember { mutableStateOf(false) }
    var confirmVisible by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    SecureScreenEffect()
    DisposableEffect(Unit) {
        onDispose {
            memory.clear()
            originalVisible = false
            newVisible = false
            confirmVisible = false
            error = null
        }
    }

    val createDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri: Uri? ->
        if (uri == null) {
            Toast.makeText(
                context,
                R.string.ssh_key_export_choose_cancel,
                Toast.LENGTH_SHORT,
            ).show()
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            busy = true
            val result = onExport(
                memory.original.takeIf { it.isNotEmpty() },
                memory.newPass,
            )
            result.onSuccess { text ->
                val bytes = text.toByteArray(Charsets.UTF_8)
                val written = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                            out.write(bytes)
                            out.flush()
                            true
                        } ?: false
                    }.getOrDefault(false)
                }
                bytes.fill(0)
                busy = false
                if (written) {
                    memory.clear()
                    Toast.makeText(
                        context,
                        R.string.ssh_key_export_done,
                        Toast.LENGTH_SHORT,
                    ).show()
                    onBack()
                } else {
                    error = context.getString(R.string.ssh_key_export_failed)
                }
            }.onFailure { e ->
                busy = false
                error = exportErrorText(context, e)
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StarveilTextAction(
                text = stringResource(R.string.ssh_key_export_back),
                onClick = {
                    memory.clear()
                    onBack()
                },
                modifier = Modifier.testTag("ssh-key-export-back"),
            )
            Spacer(modifier = Modifier.width(StarveilSpacing.md))
            Text(
                text = stringResource(R.string.ssh_key_export_screen_title),
                style = StarveilType.pageTitle,
                color = StarveilColors.ink,
            )
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.md))
        Text(
            text = "${key.name} · ${key.algorithm} · ${key.fingerprint}",
            style = StarveilType.rowSub,
            color = StarveilColors.ink2,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.md))
        StarveilCard(
            shape = StarveilShapes.sshCard,
            modifier = Modifier
                .fillMaxWidth()
                .border(StarveilSpacing.hairline, sshErrorColor(), StarveilShapes.sshCard)
                .testTag("ssh-key-export-warning"),
        ) {
            Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
                Text(
                    text = stringResource(R.string.ssh_key_export_warning_title),
                    style = StarveilType.rowTitle,
                    color = sshErrorColor(),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                Text(
                    text = stringResource(R.string.ssh_key_export_warning_body),
                    style = StarveilType.rowSub,
                    color = sshErrorColor(),
                )
            }
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.md))
        if (key.privateEncrypted != 0) {
            Text(
                text = stringResource(R.string.ssh_key_passphrase_note),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            SshPasswordField(
                value = memory.original,
                onValueChange = {
                    memory.original = it
                    error = null
                },
                label = stringResource(R.string.ssh_key_export_original_passphrase),
                visible = originalVisible,
                onToggleVisible = { originalVisible = !originalVisible },
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
        }
        SshPasswordField(
            value = memory.newPass,
            onValueChange = {
                memory.newPass = it
                error = null
            },
            label = stringResource(R.string.ssh_key_export_new_passphrase),
            visible = newVisible,
            onToggleVisible = { newVisible = !newVisible },
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.md))
        SshPasswordField(
            value = memory.confirmPass,
            onValueChange = {
                memory.confirmPass = it
                error = null
            },
            label = stringResource(R.string.ssh_key_export_confirm_passphrase),
            visible = confirmVisible,
            onToggleVisible = { confirmVisible = !confirmVisible },
        )
        error?.let {
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            Text(
                text = it,
                style = StarveilType.rowSub,
                color = sshErrorColor(),
                modifier = Modifier.testTag("ssh-key-export-error"),
            )
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.md))
        Text(
            text = stringResource(R.string.ssh_key_export_memory_note),
            style = StarveilType.rowSub,
            color = StarveilColors.ink2,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.lg))
        StarveilButton(
            text = stringResource(R.string.ssh_key_export_save),
            onClick = {
                if (busy) return@StarveilButton
                when {
                    key.privateEncrypted != 0 && memory.original.isEmpty() -> {
                        error = context.getString(R.string.ssh_key_export_original_required)
                    }
                    memory.newPass.isEmpty() -> {
                        error = context.getString(R.string.ssh_key_export_passphrase_required)
                    }
                    memory.newPass != memory.confirmPass -> {
                        error = context.getString(R.string.ssh_key_export_passphrase_mismatch)
                    }
                    else -> {
                        error = null
                        try {
                            createDocument.launch(suggestedExportName(key.name))
                        } catch (e: ActivityNotFoundException) {
                            error = context.getString(R.string.ssh_file_picker_unavailable)
                        }
                    }
                }
            },
            confirm = true,
            enabled = !busy,
            shape = StarveilShapes.sshButton,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.buttonHeight)
                .testTag("ssh-key-export-save"),
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.xxl))
    }
}

private class ExportMemory {
    var original by mutableStateOf("")
    var newPass by mutableStateOf("")
    var confirmPass by mutableStateOf("")

    fun clear() {
        original = ""
        newPass = ""
        confirmPass = ""
    }
}

private fun suggestedExportName(keyName: String): String {
    val safe = keyName.trim().replace(Regex("[^A-Za-z0-9._-]+"), "_").ifEmpty { "key" }
    return "$safe.openssh"
}

private fun exportErrorText(context: Context, e: Throwable): String = when (e) {
    is com.justnpcx.starveil.feature.ssh.crypto.SshKeyParseException -> when (e.error) {
        SshKeyImportError.PassphraseRequired ->
            context.getString(R.string.ssh_key_export_original_required)
        SshKeyImportError.WrongPassphrase ->
            context.getString(R.string.ssh_import_error_wrong_passphrase)
        else -> context.getString(R.string.ssh_key_export_failed)
    }
    else -> context.getString(R.string.ssh_key_export_failed)
}

@Composable
private fun KeyValue(label: String, value: String) {
    Column(modifier = Modifier.padding(vertical = StarveilSpacing.xs)) {
        Text(text = label, style = SshLabelStyle, color = StarveilColors.ink2)
        Text(text = value, style = StarveilType.rowSub, color = StarveilColors.ink)
    }
}
