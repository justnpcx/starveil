package com.justnpcx.starveil.feature.editor

import androidx.compose.ui.platform.testTag
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.justnpcx.starveil.core.ui.R as CoreR
import com.justnpcx.starveil.core.ui.components.ChainProxySheet
import com.justnpcx.starveil.core.ui.components.StarveilAutoMirroredIcon
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import com.justnpcx.starveil.core.ui.components.StarveilTopAppBar
import com.justnpcx.starveil.core.ui.components.StarveilTextField
import com.justnpcx.starveil.core.ui.components.StarveilChip
import com.justnpcx.starveil.core.ui.components.StarveilSwitch
import androidx.compose.material3.Scaffold
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.SecurityMode
import com.justnpcx.starveil.core.model.TransportType
import com.justnpcx.starveil.core.model.TuicCongestionControl
import com.justnpcx.starveil.core.model.TuicUdpRelayMode
import com.justnpcx.starveil.core.model.XhttpMode
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.components.StarveilPillAction
import com.justnpcx.starveil.core.ui.components.StarveilTextButton
import com.justnpcx.starveil.core.ui.util.focusRing
import com.justnpcx.starveil.core.ui.components.InlineChevron
import com.justnpcx.starveil.core.ui.components.ChevronDirection

/**
 * The node editor, shared by all seven protocols.
 *
 * Which blocks appear is decided by [EditorForm]'s `supports*` properties, not
 * by a `when` over the protocol in the layout — that is what keeps this from
 * being seven screens. Only the protocol-specific section switches on type.
 */
@Composable
fun ProfileEditorScreen(
    type: ProfileType,
    profileId: Long = 0L,
    onDone: () -> Unit = {},
    viewModel: ProfileEditorViewModel = hiltViewModel(),
) {
    LaunchedEffect(type, profileId) { viewModel.load(type, profileId) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) { if (state.saved) onDone() }
    ProfileEditorScreenContent(
        type = type,
        profileId = profileId,
        state = state,
        onDone = onDone,
        onType = viewModel::setType,
        onUpdate = viewModel::update,
        onPaste = viewModel::pasteLink,
        onUndo = viewModel::undoAutofill,
        onSave = viewModel::save,
    )
}

/** The editor body without the ViewModel wiring, so screenshots can drive any form. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileEditorScreenContent(
    type: ProfileType,
    profileId: Long,
    state: EditorUiState,
    onDone: () -> Unit,
    onType: (ProfileType) -> Unit,
    onUpdate: (EditorForm) -> Unit,
    onPaste: (String) -> Boolean,
    onUndo: () -> Unit,
    onSave: () -> Unit,
    initialAdvancedOpen: Boolean = false,
) {
    var showChainEditor by rememberSaveable { mutableStateOf(false) }
    val form = state.form
    val titleText = stringResource(
        if (profileId == 0L) R.string.editor_title_new else R.string.editor_title_edit,
        type.displayName(),
    )
    val cancelText = stringResource(R.string.editor_cancel)
    val largeFont = LocalDensity.current.fontScale >= 1.5f
    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = {
            if (!largeFont) {
                StarveilTopAppBar(
                    modifier = Modifier.testTag("profile-editor-topbar"),
                    title = { Text(titleText) },
                    navigationIcon = {
                        StarveilPillAction(
                            text = cancelText,
                            onClick = onDone,
                            modifier = Modifier.testTag("profile-editor-cancel"),
                        )
                    },
                )
            } else {
                // A3: at >= 1.5 the title owns the full width and wraps whole;
                // the Cancel pill moves to a fixed row below it, still outside
                // the page scroll, with the same pill shape and 48dp target.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StarveilColors.bg)
                        .statusBarsPadding()
                        .testTag("profile-editor-topbar")
                        .padding(horizontal = StarveilSpacing.xs),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = StarveilSpacing.secondaryTopBarHeight)
                            .testTag("profile-editor-title-row"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = StarveilSpacing.pageMargin - StarveilSpacing.xs),
                        ) {
                            Text(
                                text = titleText,
                                style = StarveilType.subPageTitle,
                                color = StarveilColors.ink,
                                maxLines = Int.MAX_VALUE,
                                softWrap = true,
                            )
                        }
                    }
                    // A (z45①): Cancel is the first element under the title
                    // slot; its 36dp capsule sits 6dp inside the 48dp touch
                    // row, so a 6dp spacer puts the visual edge at 12dp.
                    Spacer(
                        modifier = Modifier.height(
                            StarveilSpacing.secondaryTitleToContent -
                                (StarveilSpacing.touchTarget - StarveilSpacing.pillActionHeight) / 2,
                        ),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = StarveilSpacing.touchTarget)
                            // C3: the fixed action row sits on the content
                            // column's page margin (A3 Cancel same law).
                            .padding(
                                start = StarveilSpacing.pageMargin - StarveilSpacing.xs,
                                end = StarveilSpacing.xs,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StarveilPillAction(
                            text = cancelText,
                            onClick = onDone,
                            modifier = Modifier.testTag("profile-editor-cancel"),
                        )
                    }
                }
            }
        },
    ) { padding ->
        if (form == null) {
            Text(
                text = stringResource(
                    if (state.missing) R.string.editor_missing else R.string.editor_title_new,
                    type.displayName(),
                ),
                color = StarveilColors.ink,
                modifier = Modifier
                    .padding(padding)
                    .padding(
                        start = StarveilSpacing.pageMargin,
                        end = StarveilSpacing.pageMargin,
                        top = StarveilSpacing.secondaryTitleToContent,
                    )
                    .testTag("editor-missing"),
            )
            return@Scaffold
        }

        val requesters = remember {
            EditorField.entries.associateWith { FocusRequester() }
        }
        var advancedOpen by rememberSaveable { mutableStateOf(initialAdvancedOpen) }
        val errors = form.validate()

        Column(modifier = Modifier.fillMaxSize().padding(padding).imePadding()) {
            CompositionLocalProvider(LocalFieldFocus provides requesters) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = StarveilSpacing.pageMargin,
                            end = StarveilSpacing.pageMargin,
                            top = StarveilSpacing.secondaryTitleToContent,
                            bottom = StarveilSpacing.pageMargin,
                        ),
                    verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
                ) {
                    // One card per question, like the rest of the app: quick
                    // fill, the shared fields, the protocol's own fields, the
                    // chain, then security and transport behind the fold.
                    EditorCard(
                        title = stringResource(R.string.editor_section_quick),
                        modifier = Modifier.testTag("editor-first-card"),
                    ) {
                        // The protocol is a chip in a row, not a page: switching
                        // it swaps the field set and leaves the shared fields
                        // alone.
                        ProtocolChips(selected = form.type, onSelect = onType)
                        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                        PasteLinkRow(
                            autofilled = state.autofilled,
                            onPaste = onPaste,
                            onUndo = onUndo,
                        )
                    }

                    EditorCard(stringResource(R.string.editor_section_basic)) {
                        BasicFields(form, state.errors, onUpdate)
                    }

                    val currentFront = state.allProfiles.firstOrNull { it.nodeKey == form.frontNodeKey }
                    EditorCard(stringResource(CoreR.string.core_chain_field)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
                                .clickable(role = Role.Button) { showChainEditor = true }
                                .padding(vertical = StarveilSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = currentFront?.name ?: stringResource(CoreR.string.core_chain_none),
                                style = StarveilType.rowSub,
                                color = if (currentFront == null) StarveilColors.ink2 else StarveilColors.ink,
                                modifier = Modifier.weight(1f).alignByBaseline(),
                            )
                            InlineChevron(
                                size = StarveilSpacing.chevronRowEnd,
                                direction = ChevronDirection.Right,
                                tint = StarveilColors.ink2,
                                textSize = StarveilType.rowSub.fontSize,
                                modifier = Modifier.alignByBaseline(),
                            )
                        }
                    }

                    if (form.type == ProfileType.WIREGUARD) {
                        // Two cards of its own: a WireGuard config is this
                        // device's key and address, and the peer it dials.
                        WireGuardFields(form, state.errors, onUpdate)
                    } else {
                        EditorCard(stringResource(R.string.editor_section_protocol, form.type.displayName())) {
                            ProtocolFields(form, state.errors, onUpdate)
                        }
                    }

                    // Everything a working link already carries is behind one
                    // row: the common case is name, address, port and a
                    // credential, and a wall of transport options in front of
                    // that is what made this page feel long.
                    if (form.supportsSecurity || form.supportsTransport) {
                        AdvancedHeader(
                            open = advancedOpen,
                            onToggle = { advancedOpen = !advancedOpen },
                        )
                        val motionScale =
                            com.justnpcx.starveil.core.ui.util.effectiveMotionScale()
                        val animationsEnabled = motionScale > 0f
                        AnimatedVisibility(
                            visible = advancedOpen,
                            enter = if (animationsEnabled) {
                                expandVertically(
                                    animationSpec = Motion.enter(Motion.medium, motionScale),
                                ) + fadeIn(
                                    animationSpec = Motion.enter(Motion.medium, motionScale),
                                )
                            } else {
                                EnterTransition.None
                            },
                            exit = if (animationsEnabled) {
                                shrinkVertically(
                                    animationSpec = Motion.exit(Motion.medium, motionScale),
                                ) + fadeOut(
                                    animationSpec = Motion.exit(Motion.medium, motionScale),
                                )
                            } else {
                                ExitTransition.None
                            },
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm)) {
                                if (form.supportsSecurity) {
                                    EditorCard(stringResource(R.string.editor_section_security)) {
                                        SecurityFields(form, state.errors, onUpdate)
                                    }
                                }
                                if (form.supportsTransport) {
                                    EditorCard(stringResource(R.string.editor_section_transport)) {
                                        TransportFields(form, errors, onUpdate)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Sticky: the save action does not scroll away, and the line beside
            // it says what is still missing instead of greying the button out
            // and saying nothing.
            val firstMissing = EditorField.entries.firstOrNull { it in errors }
            SaveBar(
                missing = firstMissing,
                saving = state.saving,
                onCancel = onDone,
                onSave = {
                    if (firstMissing == null) {
                        onSave()
                    } else {
                        if (firstMissing in ADVANCED_FIELDS) advancedOpen = true
                        runCatching { requesters[firstMissing]?.requestFocus() }
                    }
                },
            )
        }
        if (showChainEditor) {
            ChainProxySheet(
                exit = Profile(
                    id = form.id,
                    name = form.name.ifBlank { form.server },
                    type = form.type,
                    server = form.server,
                    port = form.port.toIntOrNull() ?: 0,
                    groupId = form.groupId,
                    frontNodeKey = form.frontNodeKey,
                ),
                all = state.allProfiles,
                groupNames = state.groupNames,
                onPick = { front ->
                    onUpdate(form.copy(frontNodeKey = front?.nodeKey))
                    showChainEditor = false
                },
                onDismiss = { showChainEditor = false },
            )
        }
    }
}

// --- shared blocks --------------------------------------------------------

@Composable
private fun BasicFields(
    form: EditorForm,
    errors: Map<EditorField, EditorError>,
    onChange: (EditorForm) -> Unit,
) {
    Field(
        label = R.string.editor_field_name,
        value = form.name,
        onValueChange = { onChange(form.copy(name = it)) },
    )
    Field(
        label = R.string.editor_field_server,
        value = form.server,
        error = errors[EditorField.SERVER],
        onValueChange = { onChange(form.copy(server = it)) },
    )
    Field(
        label = R.string.editor_field_port,
        value = form.port,
        error = errors[EditorField.PORT],
        onValueChange = { onChange(form.copy(port = it)) },
    )
}

@Composable
private fun SecurityFields(
    form: EditorForm,
    errors: Map<EditorField, EditorError>,
    onChange: (EditorForm) -> Unit,
) {
    ChipRow(
        // Hysteria2 and TUIC are QUIC: TLS is not something you can turn off,
        // so "None" is not offered for them; REALITY only applies to the
        // transports that can carry it (VLESS / VMess / Trojan).
        options = SecurityMode.entries.filter { mode ->
            (form.allowsNoSecurity || mode != SecurityMode.NONE) &&
                (form.supportsReality || mode != SecurityMode.REALITY)
        },
        selected = form.security,
        label = { stringResource(it.labelRes()) },
        onSelect = { onChange(form.copy(security = it)) },
    )

    if (form.security != SecurityMode.NONE) {
        Field(
            label = R.string.editor_field_sni,
            value = form.sni,
            error = errors[EditorField.SNI],
            onValueChange = { onChange(form.copy(sni = it)) },
        )
        Field(
            label = R.string.editor_field_fingerprint,
            value = form.fingerprint,
            error = errors[EditorField.FINGERPRINT],
            onValueChange = { onChange(form.copy(fingerprint = it)) },
        )
        Toggle(
            label = R.string.editor_field_allow_insecure,
            checked = form.allowInsecure,
            onCheckedChange = { onChange(form.copy(allowInsecure = it)) },
        )
    }

    if (form.security == SecurityMode.REALITY && form.supportsReality) {
        Field(
            label = R.string.editor_field_reality_public_key,
            value = form.realityPublicKey,
            error = errors[EditorField.REALITY_PUBLIC_KEY],
            onValueChange = { onChange(form.copy(realityPublicKey = it)) },
        )
        Field(
            label = R.string.editor_field_reality_short_id,
            value = form.realityShortId,
            error = errors[EditorField.REALITY_SHORT_ID],
            onValueChange = { onChange(form.copy(realityShortId = it)) },
        )
        Toggle(
            label = R.string.editor_field_reality_mlkem,
            checked = form.realityMlKem,
            onCheckedChange = { onChange(form.copy(realityMlKem = it)) },
        )
    }
}

@Composable
private fun TransportFields(
    form: EditorForm,
    errors: Map<EditorField, EditorError>,
    onChange: (EditorForm) -> Unit,
) {
    ChipRow(
        options = TransportType.entries,
        selected = form.transport,
        label = { stringResource(it.labelRes()) },
        onSelect = { onChange(form.copy(transport = it)) },
    )
    when (form.transport) {
        // TCP emits no transport block at all.
        TransportType.TCP -> Unit

        TransportType.GRPC -> Field(
            label = R.string.editor_field_transport_service,
            value = form.transportServiceName,
            onValueChange = { onChange(form.copy(transportServiceName = it)) },
        )

        // ws / http / xhttp: a path, and an optional host. For xhttp the host
        // travels as a Host header, which is the emitter's concern.
        else -> {
            Field(
                label = R.string.editor_field_transport_path,
                value = form.transportPath,
                error = errors[EditorField.TRANSPORT_PATH],
                onValueChange = { onChange(form.copy(transportPath = it)) },
            )
            Field(
                label = R.string.editor_field_transport_host,
                value = form.transportHost,
                error = errors[EditorField.TRANSPORT_HOST],
                onValueChange = { onChange(form.copy(transportHost = it)) },
            )
        }
    }

    // xhttp only: how the two directions are split. Null is "auto" — the core
    // picks, and it treats an absent mode and `auto` the same way.
    if (form.transport == TransportType.XHTTP) {
        ChipRow(
            options = listOf<XhttpMode?>(null) + XhttpMode.entries,
            selected = form.transportMode,
            label = { it?.wireName ?: stringResource(R.string.editor_mode_auto) },
            onSelect = { onChange(form.copy(transportMode = it)) },
        )
    }
}

@Composable
private fun ProtocolFields(
    form: EditorForm,
    errors: Map<EditorField, EditorError>,
    onChange: (EditorForm) -> Unit,
) {
    when (form.type) {
        ProfileType.VLESS -> {
            UuidField(form, errors, onChange)
            Field(
                label = R.string.editor_field_flow,
                value = form.flow,
                error = errors[EditorField.FLOW],
                onValueChange = { onChange(form.copy(flow = it)) },
            )
        }

        ProfileType.VMESS -> {
            UuidField(form, errors, onChange)
            Field(
                label = R.string.editor_field_alter_id,
                value = form.alterId,
                error = errors[EditorField.ALTER_ID],
                onValueChange = { onChange(form.copy(alterId = it)) },
            )
            Field(
                label = R.string.editor_field_vmess_security,
                value = form.vmessSecurity,
                error = errors[EditorField.VMESS_SECURITY],
                onValueChange = { onChange(form.copy(vmessSecurity = it)) },
            )
        }

        ProfileType.TROJAN -> PasswordField(form, errors, onChange)

        ProfileType.SHADOWSOCKS -> {
            Field(
                label = R.string.editor_field_method,
                value = form.ssMethod,
                error = errors[EditorField.METHOD],
                onValueChange = { onChange(form.copy(ssMethod = it)) },
            )
            PasswordField(form, errors, onChange)
        }

        ProfileType.HYSTERIA2 -> {
            PasswordField(form, errors, onChange)
            ChipRow(
                options = listOf("", "salamander", "gecko"),
                selected = form.obfsType,
                label = { if (it.isEmpty()) stringResource(R.string.editor_obfs_none) else it },
                onSelect = { onChange(form.copy(obfsType = it)) },
            )
            if (form.obfsType.isNotEmpty()) {
                Field(
                    label = R.string.editor_field_obfs_password,
                    value = form.obfsPassword,
                    error = errors[EditorField.OBFS_PASSWORD],
                    onValueChange = { onChange(form.copy(obfsPassword = it)) },
                )
            }
            Field(
                label = R.string.editor_field_up_mbps,
                value = form.upMbps,
                error = errors[EditorField.UP_MBPS],
                onValueChange = { onChange(form.copy(upMbps = it)) },
            )
            Field(
                label = R.string.editor_field_down_mbps,
                value = form.downMbps,
                error = errors[EditorField.DOWN_MBPS],
                onValueChange = { onChange(form.copy(downMbps = it)) },
            )
        }

        ProfileType.TUIC -> {
            UuidField(form, errors, onChange)
            PasswordField(form, errors, onChange)
            ChipRow(
                options = listOf<TuicCongestionControl?>(null) + TuicCongestionControl.entries,
                selected = form.tuicCongestion,
                label = { it?.wireName ?: "auto" },
                onSelect = { onChange(form.copy(tuicCongestion = it)) },
            )
            ChipRow(
                options = listOf<TuicUdpRelayMode?>(null) + TuicUdpRelayMode.entries,
                selected = form.tuicUdpRelay,
                label = { it?.wireName ?: "auto" },
                onSelect = { onChange(form.copy(tuicUdpRelay = it)) },
            )
        }

        ProfileType.WIREGUARD -> WireGuardFields(form, errors, onChange)

        ProfileType.OTHER -> Text(
            text = stringResource(R.string.editor_missing),
            style = StarveilType.rowSub,
            color = StarveilColors.ink,
        )
    }
}

@Composable
private fun WireGuardFields(
    form: EditorForm,
    errors: Map<EditorField, EditorError>,
    onChange: (EditorForm) -> Unit,
) {
    // WireGuard is an endpoint in sing-box 1.13+, not an outbound; the hint is
    // here because "why is this not in the outbound list" is the obvious
    // question when reading the generated config.
    Text(
        text = stringResource(R.string.editor_hint_wireguard),
        style = StarveilType.rowSub,
        color = StarveilColors.ink2,
    )
    EditorCard(stringResource(R.string.editor_section_wg_local)) {
        Field(
            label = R.string.editor_field_wg_private_key,
            value = form.wgPrivateKey,
            error = errors[EditorField.WG_PRIVATE_KEY],
            onValueChange = { onChange(form.copy(wgPrivateKey = it)) },
        )
        Field(
            label = R.string.editor_field_wg_address,
            value = form.wgAddress,
            error = errors[EditorField.WG_ADDRESS],
            onValueChange = { onChange(form.copy(wgAddress = it)) },
        )
        Field(
            label = R.string.editor_field_wg_dns,
            value = form.wgDns,
            error = errors[EditorField.WG_DNS],
            onValueChange = { onChange(form.copy(wgDns = it)) },
        )
        Field(
            label = R.string.editor_field_wg_mtu,
            value = form.wgMtu,
            error = errors[EditorField.WG_MTU],
            onValueChange = { onChange(form.copy(wgMtu = it)) },
        )
    }
    EditorCard(stringResource(R.string.editor_section_wg_peer)) {
        Field(
            label = R.string.editor_field_wg_peer_public_key,
            value = form.wgPeerPublicKey,
            error = errors[EditorField.WG_PEER_PUBLIC_KEY],
            onValueChange = { onChange(form.copy(wgPeerPublicKey = it)) },
        )
        Field(
            label = R.string.editor_field_wg_peer_endpoint,
            value = form.wgPeerEndpoint,
            error = errors[EditorField.WG_PEER_ENDPOINT],
            onValueChange = { onChange(form.copy(wgPeerEndpoint = it)) },
        )
        Field(
            label = R.string.editor_field_wg_peer_port,
            value = form.wgPeerPort,
            error = errors[EditorField.WG_PEER_PORT],
            onValueChange = { onChange(form.copy(wgPeerPort = it)) },
        )
        Field(
            label = R.string.editor_field_wg_allowed_ips,
            value = form.wgAllowedIps,
            error = errors[EditorField.WG_ALLOWED_IPS],
            onValueChange = { onChange(form.copy(wgAllowedIps = it)) },
        )
    }
}

@Composable
private fun UuidField(
    form: EditorForm,
    errors: Map<EditorField, EditorError>,
    onChange: (EditorForm) -> Unit,
) {
    Field(
        label = R.string.editor_field_uuid,
        value = form.uuid,
        error = errors[EditorField.UUID],
        onValueChange = { onChange(form.copy(uuid = it)) },
    )
}

@Composable
private fun PasswordField(
    form: EditorForm,
    errors: Map<EditorField, EditorError>,
    onChange: (EditorForm) -> Unit,
) {
    Field(
        label = R.string.editor_field_password,
        value = form.password,
        error = errors[EditorField.PASSWORD],
        onValueChange = { onChange(form.copy(password = it)) },
    )
}

// --- small pieces ---------------------------------------------------------

/**
 * One card per question, the same grammar as the rest of the app: a small
 * technical title and the fields under it. The page used to be bare sections
 * in one column, which read as a different product from every other screen.
 */
@Composable
private fun EditorCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    StarveilCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(StarveilSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
        ) {
            Text(
                text = title.uppercase(),
                style = StarveilType.tech,
                color = StarveilColors.ink2,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            content()
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(
        text = title,
        style = StarveilType.rowTitle,
        color = StarveilColors.ink,
        modifier = Modifier.padding(top = StarveilSpacing.md),
    )
}

@Composable
private fun Field(
    label: Int,
    value: String,
    error: EditorError? = null,
    onValueChange: (String) -> Unit,
) {
    // The focus target is looked up from the label, so a field can be scrolled
    // to and focused without threading a requester through every call site.
    val field = fieldFor(label)
    val requester = field?.let { LocalFieldFocus.current[it] }
    // The keyboard should match the value: a port is digits, and a password
    // is masked. Everything else keeps the text keyboard.
    val numeric = field in NUMERIC_FIELDS
    val secret = field in SECRET_FIELDS
    StarveilTextField(
        value = value,
        onValueChange = onValueChange,
        label = stringResource(label),
        isError = error != null,
        supportingText = error?.let { stringResource(it.messageRes()) },
        visualTransformation = if (secret) {
            PasswordVisualTransformation()
        } else {
            VisualTransformation.None
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text,
            imeAction = ImeAction.Next,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (requester != null) Modifier.focusRequester(requester) else Modifier),
    )
}

private val NUMERIC_FIELDS = setOf(
    EditorField.PORT,
    EditorField.ALTER_ID,
    EditorField.UP_MBPS,
    EditorField.DOWN_MBPS,
    EditorField.WG_PEER_PORT,
    EditorField.WG_MTU,
)

private val SECRET_FIELDS = setOf(
    EditorField.PASSWORD,
    EditorField.OBFS_PASSWORD,
    EditorField.WG_PRIVATE_KEY,
)

/** Which field a given label renders, for the focus lookup. */
private fun fieldFor(label: Int): EditorField? = when (label) {
    R.string.editor_field_server -> EditorField.SERVER
    R.string.editor_field_port -> EditorField.PORT
    R.string.editor_field_uuid -> EditorField.UUID
    R.string.editor_field_password -> EditorField.PASSWORD
    R.string.editor_field_reality_public_key -> EditorField.REALITY_PUBLIC_KEY
    R.string.editor_field_method -> EditorField.METHOD
    R.string.editor_field_alter_id -> EditorField.ALTER_ID
    R.string.editor_field_up_mbps -> EditorField.UP_MBPS
    R.string.editor_field_down_mbps -> EditorField.DOWN_MBPS
    R.string.editor_field_wg_private_key -> EditorField.WG_PRIVATE_KEY
    R.string.editor_field_wg_address -> EditorField.WG_ADDRESS
    R.string.editor_field_wg_peer_public_key -> EditorField.WG_PEER_PUBLIC_KEY
    R.string.editor_field_wg_peer_endpoint -> EditorField.WG_PEER_ENDPOINT
    R.string.editor_field_wg_peer_port -> EditorField.WG_PEER_PORT
    R.string.editor_field_wg_mtu -> EditorField.WG_MTU
    R.string.editor_field_wg_dns -> EditorField.WG_DNS
    R.string.editor_field_flow -> EditorField.FLOW
    R.string.editor_field_vmess_security -> EditorField.VMESS_SECURITY
    R.string.editor_field_sni -> EditorField.SNI
    R.string.editor_field_fingerprint -> EditorField.FINGERPRINT
    R.string.editor_field_transport_path -> EditorField.TRANSPORT_PATH
    R.string.editor_field_transport_host -> EditorField.TRANSPORT_HOST
    R.string.editor_field_wg_allowed_ips -> EditorField.WG_ALLOWED_IPS
    R.string.editor_field_obfs_password -> EditorField.OBFS_PASSWORD
    R.string.editor_field_reality_short_id -> EditorField.REALITY_SHORT_ID
    else -> null
}

/** The fields that live behind "advanced", so a failed save can open the drawer. */
private val ADVANCED_FIELDS = setOf(
    EditorField.REALITY_PUBLIC_KEY,
    EditorField.REALITY_SHORT_ID,
    EditorField.SNI,
    EditorField.FINGERPRINT,
    EditorField.TRANSPORT_PATH,
    EditorField.TRANSPORT_HOST,
)

/** Where each field's focus target lives, provided once for the whole form. */
private val LocalFieldFocus = androidx.compose.runtime.compositionLocalOf<
    Map<EditorField, FocusRequester>,
    > { emptyMap() }

/**
 * All protocols in a 4-column equal-width grid, 48dp cells with 8dp gaps.
 * The last row keeps the same column width (7 = 4 + 3, left aligned) instead
 * of stretching its three cells. Switching only swaps the field set.
 */
@Composable
private fun ProtocolChips(selected: ProfileType, onSelect: (ProfileType) -> Unit) {
    val types = ProfileType.entries.filter { it != ProfileType.OTHER }
    Column(verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm)) {
        types.chunked(4).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
            ) {
                row.forEach { type ->
                    ProtocolCell(
                        label = type.displayName(),
                        selected = type == selected,
                        onClick = { onSelect(type) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(4 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ProtocolCell(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .height(StarveilSpacing.touchTarget)
            .semantics { this.selected = selected },
        shape = StarveilShapes.field,
        color = if (selected) StarveilColors.accentStrong else StarveilColors.card,
        contentColor = if (selected) StarveilColors.onAccent else StarveilColors.ink2,
        border = BorderStroke(
            StarveilSpacing.hairline,
            if (selected) StarveilColors.accentStrong else StarveilColors.chipB,
        ),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().padding(horizontal = StarveilSpacing.xs),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = StarveilType.rowSub,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = 9.5.sp,
                    maxFontSize = StarveilType.rowSub.fontSize,
                ),
            )
        }
    }
}

/**
 * Paste a link, fill the form.
 *
 * Once it has filled, the input collapses into a one-line receipt with an undo:
 * a paste that silently rewrote six fields is a paste the user will want to
 * take back.
 */
@Composable
private fun PasteLinkRow(
    autofilled: Boolean,
    onPaste: (String) -> Boolean,
    onUndo: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }
    var rejected by remember { mutableStateOf(false) }

    if (autofilled) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = StarveilSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.editor_paste_filled),
                style = StarveilType.rowSub,
                color = StarveilColors.selInk,
                modifier = Modifier.weight(1f),
            )
            StarveilTextButton(onClick = onUndo) { Text(stringResource(R.string.editor_paste_undo)) }
        }
        return
    }

    Column(modifier = Modifier.fillMaxWidth().padding(top = StarveilSpacing.sm)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
        ) {
            StarveilTextField(
                value = text,
                onValueChange = {
                    text = it
                    rejected = false
                },
                label = null,
                placeholder = stringResource(R.string.editor_paste_hint),
                isError = rejected,
                shape = StarveilShapes.field,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(StarveilSpacing.buttonHeight),
            )
            StarveilButton(
                text = stringResource(R.string.editor_paste_fill),
                enabled = text.isNotBlank(),
                shape = StarveilShapes.field,
                modifier = Modifier.height(StarveilSpacing.buttonHeight),
                onClick = {
                    if (onPaste(text)) {
                        text = ""
                        rejected = false
                    } else {
                        rejected = true
                    }
                },
            )
        }
        if (rejected) {
            Text(
                text = stringResource(R.string.editor_paste_failed),
                style = StarveilType.footnote,
                color = StarveilColors.warn,
                modifier = Modifier.padding(top = StarveilSpacing.xs),
            )
        }
    }
}

/** The one row that hides the transport and TLS blocks. */
@Composable
internal fun AdvancedHeader(open: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
            .clickable(role = Role.Button, onClick = onToggle)
            .padding(vertical = StarveilSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.editor_advanced),
            style = StarveilType.rowTitle,
            color = StarveilColors.ink,
            modifier = Modifier.weight(1f).alignByBaseline(),
        )
        InlineChevron(
            size = StarveilSpacing.chevronRowEnd,
            expanded = open,
            tint = StarveilColors.ink2,
            modifier = Modifier.alignByBaseline(),
        )
    }
}

/**
 * The save bar.
 *
 * The button is never disabled: a dead button with no explanation is the thing
 * that makes a form feel broken. Pressing it with something missing scrolls to
 * that field and focuses it.
 */
@Composable
private fun SaveBar(
    missing: EditorField?,
    saving: Boolean,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(StarveilColors.card)
            .navigationBarsPadding(),
    ) {
        // The hint sits just above the 52dp strip so the cancel:save 1:2
        // width ratio is never disturbed by a variable-length message.
        if (missing != null) {
            Text(
                text = stringResource(R.string.editor_missing_field, stringResource(missing.labelRes())),
                style = StarveilType.footnote,
                color = StarveilColors.ink2,
                modifier = Modifier.padding(
                    horizontal = StarveilSpacing.pageMargin,
                    vertical = StarveilSpacing.xs,
                ),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(StarveilSpacing.buttonHeight)
                .padding(horizontal = StarveilSpacing.pageMargin),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
        ) {
            StarveilButton(
                text = stringResource(R.string.editor_cancel),
                secondary = true,
                shape = StarveilShapes.field,
                modifier = Modifier.weight(1f).height(StarveilSpacing.buttonHeight),
                onClick = onCancel,
            )
            StarveilButton(
                text = stringResource(R.string.editor_save),
                enabled = !saving,
                confirm = true,
                shape = StarveilShapes.field,
                modifier = Modifier.weight(2f).height(StarveilSpacing.buttonHeight),
                onClick = onSave,
            )
        }
    }
}

/** The label a field is known by, for the "still missing: port" line. */
private fun EditorField.labelRes(): Int = when (this) {
    EditorField.SERVER -> R.string.editor_field_server
    EditorField.PORT -> R.string.editor_field_port
    EditorField.UUID -> R.string.editor_field_uuid
    EditorField.PASSWORD -> R.string.editor_field_password
    EditorField.REALITY_PUBLIC_KEY -> R.string.editor_field_reality_public_key
    EditorField.METHOD -> R.string.editor_field_method
    EditorField.ALTER_ID -> R.string.editor_field_alter_id
    EditorField.UP_MBPS -> R.string.editor_field_up_mbps
    EditorField.DOWN_MBPS -> R.string.editor_field_down_mbps
    EditorField.WG_PRIVATE_KEY -> R.string.editor_field_wg_private_key
    EditorField.WG_ADDRESS -> R.string.editor_field_wg_address
    EditorField.WG_PEER_PUBLIC_KEY -> R.string.editor_field_wg_peer_public_key
    EditorField.WG_PEER_ENDPOINT -> R.string.editor_field_wg_peer_endpoint
    EditorField.WG_PEER_PORT -> R.string.editor_field_wg_peer_port
    EditorField.WG_MTU -> R.string.editor_field_wg_mtu
    EditorField.WG_DNS -> R.string.editor_field_wg_dns
    EditorField.FLOW -> R.string.editor_field_flow
    EditorField.VMESS_SECURITY -> R.string.editor_field_vmess_security
    EditorField.SNI -> R.string.editor_field_sni
    EditorField.FINGERPRINT -> R.string.editor_field_fingerprint
    EditorField.TRANSPORT_PATH -> R.string.editor_field_transport_path
    EditorField.TRANSPORT_HOST -> R.string.editor_field_transport_host
    EditorField.WG_ALLOWED_IPS -> R.string.editor_field_wg_allowed_ips
    EditorField.OBFS_PASSWORD -> R.string.editor_field_obfs_password
    EditorField.OBFS_TYPE -> R.string.editor_field_obfs_type
    EditorField.REALITY_SHORT_ID -> R.string.editor_field_reality_short_id
}

@Composable
private fun Toggle(label: Int, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.secondaryRowHeight)
            .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(label),
            style = StarveilType.rowSub,
            color = StarveilColors.ink,
            modifier = Modifier.weight(1f),
        )
        StarveilSwitch(checked = checked, onCheckedChange = null)
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun <T> ChipRow(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    // Chips wrap onto as many lines as they need rather than hiding options
    // off the edge of a scrolling row.
    androidx.compose.foundation.layout.FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
    ) {
        options.forEach { option ->
            StarveilChip(
                label = label(option),
                selected = option == selected,
                onClick = { onSelect(option) },
            )
        }
    }
}

private fun EditorError.messageRes(): Int = when (this) {
    EditorError.REQUIRED -> R.string.editor_error_required
    EditorError.INVALID_NUMBER -> R.string.editor_error_number
    EditorError.INVALID_FORMAT -> R.string.editor_error_format
}

private fun SecurityMode.labelRes(): Int = when (this) {
    SecurityMode.NONE -> R.string.editor_security_none
    SecurityMode.TLS -> R.string.editor_security_tls
    SecurityMode.REALITY -> R.string.editor_security_reality
}

private fun TransportType.labelRes(): Int = when (this) {
    TransportType.TCP -> R.string.editor_transport_tcp
    TransportType.WS -> R.string.editor_transport_ws
    TransportType.GRPC -> R.string.editor_transport_grpc
    TransportType.HTTP -> R.string.editor_transport_http
    TransportType.XHTTP -> R.string.editor_transport_xhttp
}

private fun ProfileType.displayName(): String = when (this) {
    ProfileType.VLESS -> "VLESS"
    ProfileType.VMESS -> "VMess"
    ProfileType.TROJAN -> "Trojan"
    ProfileType.SHADOWSOCKS -> "Shadowsocks"
    ProfileType.HYSTERIA2 -> "Hysteria2"
    ProfileType.TUIC -> "TUIC"
    ProfileType.WIREGUARD -> "WireGuard"
    ProfileType.OTHER -> "Node"
}
