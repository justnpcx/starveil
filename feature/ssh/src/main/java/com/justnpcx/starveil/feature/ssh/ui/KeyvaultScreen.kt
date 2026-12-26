package com.justnpcx.starveil.feature.ssh.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.ui.components.EmptyState
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilTextAction
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.writeClipboard
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.data.SshHostEntity
import com.justnpcx.starveil.feature.ssh.data.SshKeyEntity
import kotlinx.coroutines.launch

@Composable
fun KeyvaultScreen(
    viewModel: KeyvaultViewModel = hiltViewModel(),
) {
    val keys by viewModel.keys.collectAsStateWithLifecycle()
    val hosts by viewModel.hosts.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    KeyvaultContent(
        keys = keys,
        hosts = hosts,
        onGenerate = { name, done ->
            scope.launch {
                val r = viewModel.generateKey(name)
                done(r.isSuccess)
            }
        },
        onDelete = { uuid, done ->
            scope.launch {
                val r = viewModel.deleteKey(uuid)
                done(r.isSuccess)
            }
        },
    )
}

@Composable
internal fun KeyvaultContent(
    keys: List<SshKeyEntity>,
    hosts: List<SshHostEntity>,
    onGenerate: (String, (Boolean) -> Unit) -> Unit,
    onDelete: (String, (Boolean) -> Unit) -> Unit,
) {
    val context = LocalContext.current
    var showGenerate by remember { mutableStateOf(false) }
    var selectedKey by remember { mutableStateOf<SshKeyEntity?>(null) }
    var pendingDelete by remember { mutableStateOf<SshKeyEntity?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = StarveilSpacing.pageMargin),
        ) {
            Spacer(modifier = Modifier.height(StarveilSpacing.secondaryTitleToContent))
            if (keys.isEmpty()) {
                EmptyState(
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
                        SshValueRow(
                            title = key.name,
                            subtitle = "${key.algorithm} · ${key.fingerprint}",
                            value = null,
                            onClick = { selectedKey = key },
                            modifier = Modifier.testTag("ssh-key-row-${key.uuid}"),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.lg))
        }
        StarveilButton(
            text = stringResource(R.string.ssh_generate_key),
            onClick = { showGenerate = true },
            confirm = true,
            shape = StarveilShapes.sshButton,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = StarveilSpacing.pageMargin, vertical = StarveilSpacing.md)
                .height(StarveilSpacing.buttonHeight)
                .testTag("ssh-keyvault-generate"),
        )
    }

    if (showGenerate) {
        var name by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        val required = stringResource(R.string.ssh_key_name_required)
        SshPromptDialog(
            title = stringResource(R.string.ssh_generate_key),
            label = stringResource(R.string.ssh_key_name),
            value = name,
            onValueChange = {
                name = it
                error = null
            },
            error = error,
            confirmLabel = stringResource(R.string.ssh_generate_key),
            onConfirm = {
                if (name.trim().isEmpty()) {
                    error = required
                } else {
                    onGenerate(name.trim()) { ok ->
                        if (ok) {
                            showGenerate = false
                            Toast.makeText(
                                context,
                                context.getString(R.string.ssh_key_created),
                                Toast.LENGTH_SHORT,
                            ).show()
                        } else {
                            error = required
                        }
                    }
                }
            },
            onDismiss = { showGenerate = false },
        )
    }

    selectedKey?.let { key ->
        AlertDialog(
            onDismissRequest = { selectedKey = null },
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
                    Text(key.name, style = StarveilType.rowTitle, color = StarveilColors.ink)
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    KeyValue(stringResource(R.string.ssh_key_algorithm), key.algorithm)
                    KeyValue(stringResource(R.string.ssh_key_fingerprint), key.fingerprint)
                    KeyValue(stringResource(R.string.ssh_key_public), key.publicKey)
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
                    Text(
                        text = stringResource(R.string.ssh_key_private_wrapped),
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink2,
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(StarveilSpacing.buttonHeight)
                            .clip(StarveilShapes.sshButton)
                            .background(StarveilColors.segBg)
                            .clickable(role = Role.Button) { pendingDelete = key }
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
                    onClick = { selectedKey = null },
                    secondary = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier.height(StarveilSpacing.buttonHeight),
                )
            },
        )
    }

    pendingDelete?.let { key ->
        val count = hosts.count { it.keyUuid == key.uuid }
        SshConfirmDialog(
            title = stringResource(R.string.ssh_delete_key),
            text = if (count > 0) {
                stringResource(R.string.ssh_delete_key_confirm, count)
            } else {
                stringResource(R.string.ssh_delete_key_confirm_zero)
            },
            confirmLabel = stringResource(R.string.ssh_delete),
            destructive = true,
            onConfirm = {
                pendingDelete = null
                selectedKey = null
                onDelete(key.uuid) {}
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun KeyValue(label: String, value: String) {
    Column(modifier = Modifier.padding(vertical = StarveilSpacing.xs)) {
        Text(text = label, style = SshLabelStyle, color = StarveilColors.ink2)
        Text(text = value, style = StarveilType.rowSub, color = StarveilColors.ink)
    }
}
