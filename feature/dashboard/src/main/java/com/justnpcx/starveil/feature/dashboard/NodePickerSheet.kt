package com.justnpcx.starveil.feature.dashboard

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.justnpcx.starveil.core.model.ProxyGroup
import com.justnpcx.starveil.core.model.displayName
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilSelectedBadge
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType

/** Above this many nodes the picker grows a search field. */
private const val SEARCH_THRESHOLD = 8

/**
 * Change the node without leaving the page.
 *
 * A sheet on a phone, a dialog on a television: the same content, but a
 * bottom sheet on a 16:9 screen covers half of it and reads as a phone
 * artefact. Switching is a light decision made often, so it happens in place;
 * the Nodes page stays the place where nodes are searched, tested and edited.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NodePickerSheet(
    nodes: List<PickerNodeUi>,
    groups: List<ProxyGroup>,
    recent: List<RecentNodeUi>,
    selectedId: Long?,
    auto: Boolean,
    autoLabel: String?,
    autoMs: Long?,
    onSelect: (Long) -> Unit,
    onAuto: () -> Unit,
    onManage: () -> Unit,
    onDismiss: () -> Unit,
) {
    val television = LocalConfiguration.current.uiMode and
        Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION

    if (television) {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = StarveilColors.card,
                modifier = Modifier
                    .width(560.dp)
                    .heightIn(max = 640.dp),
            ) {
                PickerContent(
                    nodes = nodes,
                    groups = groups,
                    recent = recent,
                    selectedId = selectedId,
                    auto = auto,
                    autoLabel = autoLabel,
                    autoMs = autoMs,
                    onSelect = onSelect,
                    onAuto = onAuto,
                    onManage = onManage,
                )
            }
        }
        return
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sheet,
    ) {
        PickerContent(
            nodes = nodes,
            groups = groups,
            recent = recent,
            selectedId = selectedId,
            auto = auto,
            autoLabel = autoLabel,
            autoMs = autoMs,
            onSelect = onSelect,
            onAuto = onAuto,
            onManage = onManage,
            modifier = Modifier.navigationBarsPadding(),
        )
    }
}

@Composable
private fun PickerContent(
    nodes: List<PickerNodeUi>,
    groups: List<ProxyGroup>,
    recent: List<RecentNodeUi>,
    selectedId: Long?,
    auto: Boolean,
    autoLabel: String?,
    autoMs: Long?,
    onSelect: (Long) -> Unit,
    onAuto: () -> Unit,
    onManage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    val searching = query.isNotBlank()
    val matches = remember(nodes, query) {
        val needle = query.trim()
        if (needle.isEmpty()) {
            nodes
        } else {
            nodes.filter {
                it.profile.name.contains(needle, ignoreCase = true) ||
                    it.profile.server.contains(needle, ignoreCase = true)
            }
        }
    }

    // A node that is already in the recent shelf is not repeated under its
    // folder: the picker is a list of choices, not a list of mentions, and the
    // check mark would appear twice for the same node.
    val listed = remember(nodes, recent) {
        val seen = recent.map { it.profile.id }.toSet()
        nodes.filterNot { it.profile.id in seen }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.dashboard_picker_title),
            style = StarveilType.headline,
            color = StarveilColors.ink,
            modifier = Modifier.padding(
                start = StarveilSpacing.pageMargin,
                end = StarveilSpacing.pageMargin,
                top = StarveilSpacing.sm,
                bottom = StarveilSpacing.xs,
            ),
        )

        if (nodes.size > SEARCH_THRESHOLD) {
            PickerSearch(
                query = query,
                onQueryChange = { query = it },
                modifier = Modifier.padding(
                    start = StarveilSpacing.pageMargin,
                    end = StarveilSpacing.pageMargin,
                    top = StarveilSpacing.xs,
                    bottom = StarveilSpacing.xs,
                ),
            )
        }

        if (searching) {
            if (matches.isEmpty()) {
                Text(
                    text = stringResource(R.string.dashboard_picker_no_match, query.trim()),
                    style = StarveilType.label,
                    color = StarveilColors.ink3,
                    modifier = Modifier.padding(
                        start = StarveilSpacing.pageMargin,
                        end = StarveilSpacing.pageMargin,
                        top = StarveilSpacing.md,
                        bottom = StarveilSpacing.lg,
                    ),
                )
            } else {
                LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                    items(matches, key = { it.profile.id }) { node ->
                        PickerRow(
                            node = node,
                            selected = node.profile.id == selectedId,
                            onClick = { onSelect(node.profile.id) },
                        )
                    }
                }
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                item(key = "auto") {
                    AutoRow(
                        auto = auto,
                        label = autoLabel,
                        ms = autoMs,
                        onClick = onAuto,
                    )
                }
                if (recent.isNotEmpty()) {
                    item(key = "recent-cap") {
                        PickerSection(
                            title = stringResource(R.string.dashboard_picker_recent),
                            count = recent.size,
                        )
                    }
                    items(recent, key = { "r-" + it.profile.id }) { node ->
                        PickerRow(
                            node = PickerNodeUi(node.profile, node.health),
                            selected = node.profile.id == selectedId,
                            onClick = { onSelect(node.profile.id) },
                        )
                    }
                }
                groups.forEach { group ->
                    val members = listed.filter { it.profile.groupId == group.id }
                    if (members.isNotEmpty()) {
                        item(key = "g-" + group.id) {
                            PickerSection(title = group.name, count = members.size)
                        }
                        items(members, key = { "m-" + it.profile.id }) { node ->
                            PickerRow(
                                node = node,
                                selected = node.profile.id == selectedId,
                                onClick = { onSelect(node.profile.id) },
                            )
                        }
                    }
                }
                val ungrouped = listed.filter { node ->
                    groups.none { it.id == node.profile.groupId }
                }
                if (ungrouped.isNotEmpty()) {
                    item(key = "ungrouped-cap") {
                        PickerSection(
                            title = stringResource(R.string.dashboard_picker_group_none),
                            count = ungrouped.size,
                        )
                    }
                    items(ungrouped, key = { "u-" + it.profile.id }) { node ->
                        PickerRow(
                            node = node,
                            selected = node.profile.id == selectedId,
                            onClick = { onSelect(node.profile.id) },
                        )
                    }
                }
            }
        }

        StarveilDivider(
            startInset = StarveilSpacing.pageMargin,
            modifier = Modifier.padding(top = StarveilSpacing.xs),
        )
        var manageFocused by remember { mutableStateOf(false) }
        val manageInteraction = remember { MutableInteractionSource() }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = StarveilSpacing.pageMargin)
                .clip(RoundedCornerShape(12.dp))
                .onFocusChanged { manageFocused = it.isFocused }
                .clickable(
                    interactionSource = manageInteraction,
                    indication = null,
                    role = Role.Button,
                    onClick = onManage,
                )
                .drawFocusRing(manageFocused, 12.dp, StarveilColors.accent)
                .padding(
                    horizontal = StarveilSpacing.sm,
                    vertical = StarveilSpacing.md,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.dashboard_picker_manage),
                style = StarveilType.body.copy(fontWeight = FontWeight.SemiBold),
                color = StarveilColors.accentText,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = StarveilIcons.Chevron,
                contentDescription = null,
                tint = StarveilColors.accentText,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/** A rounded search field: the page's own grammar, not an outlined form field. */
@Composable
private fun PickerSearch(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(CircleShape)
            .background(StarveilColors.sunken)
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = StarveilIcons.Search,
            contentDescription = null,
            tint = StarveilColors.ink3,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = stringResource(R.string.dashboard_picker_search),
                    style = StarveilType.label,
                    color = StarveilColors.ink3,
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = StarveilColors.ink,
                    fontSize = 12.sp,
                ),
                cursorBrush = SolidColor(StarveilColors.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Automatic selection, pinned above the list so it is never a one-way door. */
@Composable
private fun AutoRow(
    auto: Boolean,
    label: String?,
    ms: Long?,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val accent = StarveilColors.accent
    // The title says "Auto — fastest"; the line under it must say which of
    // the two the app is actually doing. "By hand" under an auto title was
    // the contradiction this replaced.
    val sub = when {
        !auto -> stringResource(R.string.dashboard_picker_manual_sub)
        label == null -> stringResource(R.string.dashboard_no_node)
        ms != null -> stringResource(R.string.dashboard_picker_auto_sub_named, label, ms)
        else -> stringResource(R.string.dashboard_picker_auto_sub)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = StarveilSpacing.pageMargin,
                end = StarveilSpacing.pageMargin,
                top = StarveilSpacing.sm,
                bottom = StarveilSpacing.xs,
            )
            .clip(RoundedCornerShape(18.dp))
            .background(StarveilColors.accentSoft)
            .onFocusChanged { focused = it.isFocused }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .drawFocusRing(focused, 18.dp, accent)
            .padding(horizontal = StarveilSpacing.md, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(StarveilColors.card),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = StarveilIcons.Bolt,
                contentDescription = null,
                tint = StarveilColors.accent,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(modifier = Modifier.width(StarveilSpacing.sm + 2.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.dashboard_picker_auto),
                style = StarveilType.body.copy(fontWeight = FontWeight.SemiBold),
                color = StarveilColors.ink,
                maxLines = 1,
            )
            Text(
                text = sub,
                style = StarveilType.labelSmall,
                color = StarveilColors.ink3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (auto) {
            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
            StarveilSelectedBadge(size = 20.dp)
        }
    }
}

/** A quiet caption over a run of rows: the folder's name and how many it holds. */
@Composable
private fun PickerSection(title: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = StarveilSpacing.pageMargin,
                end = StarveilSpacing.pageMargin,
                top = StarveilSpacing.md,
                bottom = 2.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title.uppercase(),
            style = StarveilType.techSmall.copy(letterSpacing = 1.sp),
            color = StarveilColors.ink3,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = count.toString(),
            style = StarveilType.techSmall.copy(letterSpacing = 0.4.sp),
            color = StarveilColors.ink3,
            maxLines = 1,
        )
    }
}

/** One node: its name, its last reading, and the check if it is in force. */
@Composable
private fun PickerRow(
    node: PickerNodeUi,
    selected: Boolean,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(12.dp)
    val accent = StarveilColors.accent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = StarveilSpacing.pageMargin)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics { this.selected = selected }
            .drawFocusRing(focused, 12.dp, accent)
            .heightIn(min = 50.dp)
            .padding(horizontal = StarveilSpacing.sm, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = node.profile.displayName(),
            style = StarveilType.body,
            color = StarveilColors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(StarveilSpacing.sm))
        LatencyPill(node)
        if (selected) {
            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
            StarveilSelectedBadge(size = 18.dp)
        } else {
            Spacer(modifier = Modifier.width(18.dp))
        }
    }
}

/** The reading beside a node, graded. A stale profile value is still a reading. */
@Composable
private fun LatencyPill(node: PickerNodeUi) {
    val ms = node.health?.emaMs ?: node.profile.latencyMs.takeIf { it >= 0 }
    val (bed, ink, text) = when {
        ms == null -> Triple(
            StarveilColors.sunken,
            StarveilColors.ink2,
            stringResource(R.string.dashboard_recent_untested),
        )
        ms <= 90 -> Triple(
            StarveilColors.ok.copy(alpha = 0.12f),
            StarveilColors.ok,
            stringResource(R.string.dashboard_recent_health, ms),
        )
        ms <= 180 -> Triple(
            StarveilColors.warn.copy(alpha = 0.13f),
            StarveilColors.warn,
            stringResource(R.string.dashboard_recent_health, ms),
        )
        else -> Triple(
            StarveilColors.err.copy(alpha = 0.12f),
            StarveilColors.err,
            stringResource(R.string.dashboard_recent_health, ms),
        )
    }
    Text(
        text = text,
        style = StarveilType.techSmall.copy(letterSpacing = 0.2.sp),
        color = ink,
        maxLines = 1,
        modifier = Modifier
            .clip(CircleShape)
            .background(bed)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

/** A 2dp accent ring while a D-pad holds the row, drawn inside its bounds. */
private fun Modifier.drawFocusRing(
    focused: Boolean,
    radius: Dp,
    accent: Color,
): Modifier = this.then(
    if (!focused) {
        Modifier
    } else {
        Modifier.drawBehind {
            val stroke = 2.dp.toPx()
            drawRoundRect(
                color = accent,
                topLeft = Offset(stroke / 2, stroke / 2),
                size = Size(size.width - stroke, size.height - stroke),
                cornerRadius = CornerRadius(radius.toPx()),
                style = Stroke(stroke),
            )
        }
    },
)
