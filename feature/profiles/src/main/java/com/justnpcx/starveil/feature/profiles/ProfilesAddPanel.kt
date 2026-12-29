package com.justnpcx.starveil.feature.profiles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import com.justnpcx.starveil.core.subscription.LinkPreview
import com.justnpcx.starveil.core.ui.components.AddResultLine
import com.justnpcx.starveil.core.ui.components.EmptyState
import com.justnpcx.starveil.core.ui.components.AddSuggestionCard
import com.justnpcx.starveil.core.ui.components.AddTile
import com.justnpcx.starveil.core.ui.components.AddTileRow
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilIconAction
import com.justnpcx.starveil.core.ui.components.StarveilStar
import com.justnpcx.starveil.core.ui.components.StarveilTextField
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.readClipboardText
import com.justnpcx.starveil.core.ui.components.StarveilDialogActions
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilTextButton
import com.justnpcx.starveil.core.ui.util.focusRing
import com.justnpcx.starveil.core.ui.components.StarveilChevronAction
import com.justnpcx.starveil.core.ui.components.ChevronDirection

/**
 * The add panel's content on the nodes page.
 *
 * Three channels in one row — scanning a code, taking what is on the clipboard,
 * and typing a node by hand are the same size of decision, so they get the same
 * size of control. A subscription sits below the line, because "several nodes
 * at once" is a variation on importing rather than a fourth peer.
 *
 * One door per path. When the clipboard already holds something importable,
 * the card at the top is the import and the tile that leads to the same import
 * is gone; when it does not, the card has nothing to offer and the tile is the
 * only way in, which is the form for typing or pasting a link.
 */
@Composable
internal fun ProfilesAddPanel(
    /** What the clipboard holds, or null when there is nothing importable. */
    clipboard: LinkPreview?,
    /** Resolves typed text without importing it, for the live count. */
    previewOf: (String) -> LinkPreview,
    /** Set once a subscription has been imported from this panel. */
    subscriptionImport: SubscriptionImported?,
    /** Set once links have been imported from this panel. */
    linkImport: LinkImported?,
    /** An import is in flight; the panel says so instead of looking idle. */
    importing: Boolean,
    /** Opened from the empty state's "import a subscription". */
    startWithSubscription: Boolean = false,
    onScan: () -> Unit,
    /** The clipboard card's one-tap import: no form, no confirmation. */
    onClipboard: () -> Unit,
    onManual: () -> Unit,
    onImportLinks: (String) -> Unit,
    onImportSubscription: (url: String, name: String) -> Unit,
    onViewSubscription: (Long) -> Unit,
    onViewNode: (Long) -> Unit,
    /** B1: closes the panel and opens the new-group dialog. */
    onCreateGroup: () -> Unit,
) {
    var page by remember {
        mutableStateOf(if (startWithSubscription) AddPage.SUBSCRIPTION else AddPage.CHANNELS)
    }
    var clipboardForm by remember { mutableStateOf(false) }
    var subscriptionUrl by remember { mutableStateOf("") }
    var subscriptionName by remember { mutableStateOf("") }

    LaunchedEffect(startWithSubscription) {
        if (startWithSubscription) page = AddPage.SUBSCRIPTION
    }

    when (page) {
        AddPage.SUBSCRIPTION -> SubscriptionForm(
            url = subscriptionUrl,
            name = subscriptionName,
            onUrlChange = { subscriptionUrl = it },
            onNameChange = { subscriptionName = it },
            onBack = { page = AddPage.CHANNELS },
            onImport = { onImportSubscription(subscriptionUrl, subscriptionName) },
        )

        AddPage.CHANNELS -> Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.add_panel_title_node),
                style = StarveilType.dialogTitle,
                color = StarveilColors.ink,
                modifier = Modifier.padding(bottom = StarveilSpacing.md),
            )

            // An import finishes here: the panel stays open and says what
            // arrived, with the one action that matters next.
            if (importing) {
                Text(
                    text = stringResource(R.string.add_importing),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                    modifier = Modifier.padding(bottom = StarveilSpacing.md),
                )
            }
            if (subscriptionImport != null) {
                AddResultLine(
                    text = stringResource(
                        R.string.add_subscription_done,
                        subscriptionImport.name,
                        subscriptionImport.count,
                    ),
                    action = stringResource(R.string.add_view),
                    onAction = { onViewSubscription(subscriptionImport.groupId) },
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
            } else if (linkImport != null) {
                AddResultLine(
                    text = stringResource(R.string.add_links_done, linkImport.count),
                    action = stringResource(R.string.add_view),
                    onAction = { onViewNode(linkImport.nodeId) },
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
            }

            // One door per path. With something importable on the clipboard the
            // card is the shorter way in and the tile that would do the same
            // import is gone; with a subscription on it, the subscription tile
            // goes too — the card already is that import.
            val subscriptionOnClipboard = clipboard?.subscriptionUrl != null
            if (clipboard != null) {
                AddSuggestionCard(
                    title = if (subscriptionOnClipboard) {
                        stringResource(R.string.add_clipboard_subscription_title)
                    } else {
                        stringResource(R.string.add_clipboard_title, clipboard.nodes.size)
                    },
                    detail = clipboard.describe(),
                    action = stringResource(R.string.add_action_import),
                    onAction = onClipboard,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
            }

            // Four channels, one grid. A subscription used to be a bare row
            // with a chevron that unfolded a form underneath — a second
            // language for the same kind of decision. It is a tile now, and it
            // leads to its own page, exactly like the manual form.
            val tiles: List<@Composable (Modifier) -> Unit> = buildList {
                add { m ->
                    AddTile(
                        icon = StarveilIcons.Scan,
                        title = stringResource(R.string.add_tile_scan),
                        subtitle = stringResource(R.string.add_tile_scan_sub),
                        modifier = m,
                        onClick = onScan,
                    )
                }
                if (clipboard == null) {
                    add { m ->
                        AddTile(
                            icon = StarveilIcons.Clipboard,
                            title = stringResource(R.string.add_tile_clipboard),
                            subtitle = stringResource(R.string.add_tile_clipboard_sub),
                            modifier = m,
                            onClick = { clipboardForm = true },
                        )
                    }
                }
                add { m ->
                    AddTile(
                        icon = StarveilIcons.Pencil,
                        title = stringResource(R.string.add_tile_manual),
                        subtitle = stringResource(R.string.add_tile_manual_sub),
                        modifier = m,
                        onClick = onManual,
                    )
                }
                if (!subscriptionOnClipboard) {
                    add { m ->
                        AddTile(
                            icon = StarveilIcons.Link,
                            title = stringResource(R.string.add_tile_subscription),
                            subtitle = stringResource(R.string.add_tile_subscription_sub),
                            modifier = m,
                            onClick = { page = AddPage.SUBSCRIPTION },
                        )
                    }
                }
            }

            if (tiles.size <= 3) {
                AddTileRow { tiles.forEach { tile -> tile(Modifier.weight(1f)) } }
            } else {
                // Four does not fit one row at phone width without shrinking
                // the subtitles to nothing, so the grid becomes two rows of two.
                Column(verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm)) {
                    AddTileRow {
                        tiles[0](Modifier.weight(1f))
                        tiles[1](Modifier.weight(1f))
                    }
                    AddTileRow {
                        tiles[2](Modifier.weight(1f))
                        tiles[3](Modifier.weight(1f))
                    }
                }
            }

            // B1: the old top-bar ⋮ only held this one item. It sits under the
            // channel tiles, with a rule above it, and closes the panel before
            // opening the group-name dialog.
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            StarveilDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StarveilSpacing.menuRowHeight)
                    .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
                    .clickable(role = Role.Button, onClick = onCreateGroup),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.profiles_group_new),
                    style = StarveilType.rowTitle,
                    color = StarveilColors.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    if (clipboardForm) {
        ClipboardImportDialog(
            previewOf = previewOf,
            onDismiss = { clipboardForm = false },
            onImport = { text ->
                clipboardForm = false
                onImportLinks(text)
            },
        )
    }
}

/** Which page of the panel is showing. */
private enum class AddPage { CHANNELS, SUBSCRIPTION }

/**
 * The subscription form, as its own page.
 *
 * The back arrow is the panel's own: the sheet is one surface, and a form that
 * replaced the tiles needs a way back that is not "dismiss the whole panel".
 */
@Composable
private fun SubscriptionForm(
    url: String,
    name: String,
    onUrlChange: (String) -> Unit,
    onNameChange: (String) -> Unit,
    onBack: () -> Unit,
    onImport: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StarveilChevronAction(
                direction = ChevronDirection.Left,
                contentDescription = stringResource(R.string.add_back),
                onClick = onBack,
            )
            Text(
                text = stringResource(R.string.add_row_subscription),
                style = StarveilType.dialogTitle,
                color = StarveilColors.ink,
                modifier = Modifier.padding(start = StarveilSpacing.xs),
            )
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.md))
        Column(verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm)) {
            StarveilTextField(
                value = url,
                onValueChange = onUrlChange,
                label = stringResource(R.string.add_row_subscription_url),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
            StarveilTextField(
                value = name,
                onValueChange = onNameChange,
                label = stringResource(R.string.add_row_subscription_name),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                StarveilButton(
                    text = stringResource(R.string.add_action_import),
                    enabled = url.isNotBlank(),
                    onClick = onImport,
                )
            }
        }
    }
}

/**
 * The clipboard tile's form.
 *
 * A dialog rather than another expansion inside the sheet: the tile is only on
 * screen when the clipboard has nothing to offer, and what it opens is a
 * text area with its own keyboard — the one thing the sheet has no room for.
 * "Paste" reads the clipboard on the tap, which is also the moment Android
 * will hand it over.
 */
@Composable
private fun ClipboardImportDialog(
    previewOf: (String) -> LinkPreview,
    onDismiss: () -> Unit,
    onImport: (String) -> Unit,
) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    val detected = remember(text) { previewOf(text).nodes.size }
    AlertDialog(
        containerColor = StarveilColors.card,
        shape = StarveilShapes.dialog,
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.add_clipboard_form_title),
                style = StarveilType.dialogTitle,
                color = StarveilColors.ink,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = StarveilSpacing.dialogTextMaxHeight)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
            ) {
                StarveilTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = stringResource(R.string.add_link_hint),
                    singleLine = false,
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.add_clipboard_form_formats),
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink2,
                        modifier = Modifier.weight(1f),
                    )
                    StarveilTextButton(
                        onClick = {
                            // Empty clipboard is not an error: the field simply
                            // stays as it was.
                            readClipboardText(context)?.let { text = it }
                        },
                    ) {
                        Text(stringResource(R.string.add_clipboard_form_paste))
                    }
                }
                if (detected > 0) {
                    Text(
                        text = stringResource(
                            if (detected == 1) R.string.add_detected_one else R.string.add_detected,
                            detected,
                        ),
                        style = StarveilType.rowSub,
                        color = StarveilColors.selInk,
                    )
                }
            }
        },
        confirmButton = {
            StarveilDialogActions(
                confirmLabel = stringResource(R.string.add_action_import),
                onConfirm = { onImport(text) },
                confirmEnabled = text.isNotBlank(),
                dismissLabel = stringResource(R.string.add_cancel),
                onDismiss = onDismiss,
            )
        },
    )
}
/**
 * The card's second line: the protocol, a host fragment and the port.
 *
 * Deliberately not the link. A share link carries the node's credentials in its
 * user-info or its query, and a card that shows them puts a secret on screen to
 * be screenshotted; what identifies the node for the person importing it is the
 * protocol, the host and the port.
 */
internal fun LinkPreview.describe(): String {
    val node = nodes.firstOrNull()
    if (node == null) {
        // A subscription is identified by where it comes from, not by its path
        // or token: the host is enough to recognise it.
        val host = subscriptionUrl?.let {
            runCatching { java.net.URI(it).host }.getOrNull()
        }
        return host ?: middleEllipsis(subscriptionUrl.orEmpty(), max = 24)
    }
    val head = node.type.name.lowercase() + " · " + middleEllipsis(node.server, max = 22) +
        ":" + node.port
    return if (nodes.size > 1) head + " …" else head
}

/**
 * The nodes page with nothing on it.
 *
 * Centred, with the brand star drawn as an outline: an empty list is a state,
 * not an error, and the two ways out are both here rather than one of them
 * being a button in a corner.
 */
@Composable
internal fun NodesEmptyState(onAdd: () -> Unit, onImport: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().fillMaxHeight(),
        contentAlignment = Alignment.Center,
    ) {
        EmptyState(
            title = stringResource(R.string.profiles_empty_title),
            body = stringResource(R.string.profiles_empty_body),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = StarveilSpacing.pageMargin),
            centered = true,
            icon = StarveilIcons.Nodes,
            action = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
                ) {
                    StarveilButton(
                        text = stringResource(R.string.add_panel_title_node),
                        confirm = true,
                        onClick = onAdd,
                    )
                    StarveilButton(
                        text = stringResource(R.string.add_row_subscription),
                        secondary = true,
                        onClick = onImport,
                    )
                }
            },
        )
    }
}
