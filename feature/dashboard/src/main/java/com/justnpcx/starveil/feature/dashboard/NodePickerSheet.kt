package com.justnpcx.starveil.feature.dashboard

import com.justnpcx.starveil.core.ui.components.StarveilSheet

import androidx.compose.ui.platform.testTag
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.justnpcx.starveil.core.model.ProxyGroup
import com.justnpcx.starveil.core.model.isReliable
import com.justnpcx.starveil.core.model.displayName
import com.justnpcx.starveil.core.ui.components.StarveilEmptyState
import com.justnpcx.starveil.core.ui.components.NodeChoiceList
import com.justnpcx.starveil.core.ui.components.NodeChoiceSection
import com.justnpcx.starveil.core.ui.components.StarveilAutoRow
import com.justnpcx.starveil.core.ui.components.StarveilAutoMirroredIcon
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilLatencyPill
import com.justnpcx.starveil.core.ui.components.StarveilSelectedBadge
import com.justnpcx.starveil.core.ui.components.latencyColor
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.theme.withWeight
import com.justnpcx.starveil.core.ui.components.InlineChevron
import com.justnpcx.starveil.core.ui.components.ChevronDirection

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
    testingNodeIds: Set<Long> = emptySet(),
    onRetest: (Long) -> Unit = {},
    onFavorite: (Long) -> Unit = {},
) {
    val television = LocalConfiguration.current.uiMode and
        Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION
    val screenHeight = LocalConfiguration.current.screenHeightDp
    val maxHeight = (screenHeight * 0.6f).dp

    if (television) {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                shape = StarveilShapes.dialog,
                color = StarveilColors.card,
                modifier = Modifier
                    .width(StarveilSpacing.nodePickerWidth)
                    .heightIn(max = maxHeight),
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
                    onDismiss = onDismiss,
                    testingNodeIds = testingNodeIds,
                    onRetest = onRetest,
                    onFavorite = onFavorite,
                )
            }
        }
        return
    }

    // Six tenths of the screen (480dp on a 360×800 phone), not Material's
    // half anchor. The content owns the height: short lists open short, and
    // the cap keeps a long list scrollable inside the sheet.
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    StarveilSheet(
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
            onDismiss = onDismiss,
            testingNodeIds = testingNodeIds,
            onRetest = onRetest,
            onFavorite = onFavorite,
            modifier = Modifier
                .testTag("sheet-picker")
                .heightIn(max = maxHeight)
                .navigationBarsPadding()
                .padding(bottom = StarveilSpacing.lg)
        )
    }
}

@Composable
internal fun PickerContent(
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
    onDismiss: () -> Unit = {},
    testingNodeIds: Set<Long> = emptySet(),
    onRetest: (Long) -> Unit = {},
    onFavorite: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // One list component for every "which node?" in the app. The picker keeps
    // its Auto row, its recent band, its folder bands and its latency reading
    // through the optional slots, so a fix to the row or the filter reaches
    // the lock and per-app dialogs too.
    val byId = remember(nodes) { nodes.associateBy { it.profile.id } }
    val listed = remember(nodes, recent) {
        val seen = recent.map { it.profile.id }.toSet()
        nodes.filterNot { it.profile.id in seen }
    }
    Column(modifier = modifier.fillMaxWidth()) {
        // The list is inset with the rest of the page: the rows used to carry
        // the margin themselves and the shared component does not.
        NodeChoiceList(
            profiles = nodes.map { it.profile },
            isSelected = { it.id == selectedId },
            onSelect = { onSelect(it.id) },
            searchLabel = stringResource(R.string.dashboard_picker_search),
            emptyText = stringResource(R.string.dashboard_picker_no_match_plain),
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(horizontal = StarveilSpacing.pageMargin),
            emptyContent = {
                PickerEmptyState(onAdd = onManage, onClose = onDismiss)
            },
            auto = {
                AutoRow(
                    auto = auto,
                    label = autoLabel,
                    ms = autoMs,
                    onClick = onAuto,
                )
            },
            recent = recent.map { it.profile },
            recentLabel = stringResource(R.string.dashboard_picker_recent),
            sections = groups.map { group ->
                NodeChoiceSection(
                    title = group.name,
                    profiles = listed.filter { it.profile.groupId == group.id }.map { it.profile },
                )
            } + NodeChoiceSection(
                title = stringResource(R.string.dashboard_picker_group_none),
                profiles = listed
                    .filter { node -> groups.none { it.id == node.profile.groupId } }
                    .map { it.profile },
            ),
            trailing = { profile, selected ->
                byId[profile.id]?.let { node ->
                    LatencyPill(
                        node = node,
                        selected = selected,
                        testing = node.profile.id in testingNodeIds,
                        onRetest = { onRetest(node.profile.id) },
                    )
                }
            },
            favorite = { it.favorite },
            onFavorite = { onFavorite(it.id) },
        )

        // What the number is: a direct TCP handshake, not a tunnel round
        // trip. One line, under the list, where it explains every pill.
        if (nodes.isNotEmpty()) {
            Text(
                text = stringResource(R.string.dashboard_latency_note),
                style = StarveilType.tech,
                color = StarveilColors.ink2,
                modifier = Modifier.padding(
                    start = StarveilSpacing.pageMargin,
                    end = StarveilSpacing.pageMargin,
                    top = StarveilSpacing.xs,
                ),
            )
            StarveilDivider(
                startInset = StarveilSpacing.pageMargin,
                modifier = Modifier.padding(top = StarveilSpacing.xs),
            )
        }
        var manageFocused by remember { mutableStateOf(false) }
        val manageInteraction = remember { MutableInteractionSource() }
        if (nodes.isNotEmpty()) Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = StarveilSpacing.pageMargin)
                .clip(StarveilShapes.field)
                .onFocusChanged { manageFocused = it.isFocused }
                .clickable(
                    interactionSource = manageInteraction,
                    indication = null,
                    role = Role.Button,
                    onClick = onManage,
                )
                .drawFocusRing(manageFocused, StarveilSpacing.focusRingRadius, StarveilColors.accent)
                .padding(
                    horizontal = StarveilSpacing.sm,
                    vertical = StarveilSpacing.md,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.dashboard_picker_manage),
                style = StarveilType.rowSub.withWeight(FontWeight(600)),
                color = StarveilColors.selInk,
                modifier = Modifier.weight(1f).alignByBaseline(),
            )
            InlineChevron(
                size = StarveilSpacing.chevronRowEnd,
                direction = ChevronDirection.Right,
                tint = StarveilColors.selInk,
                textSize = StarveilType.rowSub.fontSize,
                modifier = Modifier.alignByBaseline(),
            )
        }
    }
}

/** Picker with no nodes: say why, then the two ways out (add one, or close). */
@Composable
private fun PickerEmptyState(onAdd: () -> Unit, onClose: () -> Unit) {
    StarveilEmptyState(
        title = stringResource(R.string.dashboard_picker_empty_title),
        body = stringResource(R.string.dashboard_picker_empty_body),
        icon = StarveilIcons.Nodes,
        action = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth(),
            ) {
                StarveilButton(
                    text = stringResource(R.string.dashboard_picker_add_node),
                    onClick = onAdd,
                    confirm = true,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                StarveilButton(
                    text = stringResource(R.string.dashboard_picker_close),
                    onClick = onClose,
                    secondary = true,
                )
            }
        },
    )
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
                top = StarveilSpacing.sm,
                bottom = StarveilSpacing.xs,
            )
            .clip(StarveilShapes.card)
            .background(if (auto) StarveilColors.accentSoft else Color.Transparent)
            .onFocusChanged { focused = it.isFocused }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .drawFocusRing(focused, StarveilSpacing.focusRingRadiusCard, accent)
            .padding(horizontal = StarveilSpacing.md, vertical = StarveilSpacing.pickerRowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StarveilAutoRow(
            title = stringResource(R.string.dashboard_picker_auto),
            subtitle = sub,
            selected = auto,
            iconSize = StarveilSpacing.autoRowIconSize,
            badgeSize = StarveilSpacing.autoRowBadgeSize,
        )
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
                bottom = StarveilSpacing.xs,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title.uppercase(),
            style = StarveilType.tech,
            color = StarveilColors.ink2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(
                if (count == 1) {
                    com.justnpcx.starveil.core.ui.R.string.core_node_count_one
                } else {
                    com.justnpcx.starveil.core.ui.R.string.core_node_count
                },
                count,
            ),
            style = StarveilType.tech,
            color = StarveilColors.ink2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The reading beside a node: the only thing in the right column.
 *
 * Selected is a filled star-blue pill; unselected is the same pill outlined.
 * No check mark and no reserved slot — the row's wash already says which one
 * is in force, and an empty check column cost 24dp on every other row.
 */
@Composable
private fun LatencyPill(
    node: PickerNodeUi,
    selected: Boolean,
    testing: Boolean,
    onRetest: () -> Unit,
) {
    val ms = node.health?.emaMs ?: node.profile.latencyMs.takeIf { it >= 0 }
    val grade = com.justnpcx.starveil.core.model.latencyGrade(
        ms,
        node.health?.isReliable() ?: true,
    )
    val timedOut = !testing && ms == null && node.health?.latest?.reachable == false
    val unknown = !testing && ms == null && !timedOut
    val failure = timedOut
    val tone = when {
        testing -> StarveilColors.ink2
        timedOut -> StarveilColors.err
        ms != null -> latencyColor(grade)
        else -> StarveilColors.ink2
    }
    StarveilLatencyPill(
        label = when {
            testing -> stringResource(R.string.dashboard_latency_testing)
            ms != null -> stringResource(R.string.dashboard_recent_health, ms)
            else -> stringResource(R.string.dashboard_latency_retest)
        },
        tone = tone,
        selected = selected,
        outline = !selected && !timedOut,
        tinted = false,
        failure = failure,
        unknown = unknown,
        width = StarveilSpacing.nodePillWidth,
        measuring = testing,
        onClick = if (testing) null else onRetest,
        // E-A5/G3: the picker's pill is tappable to retest, so its touch box
        // is 48dp tall; the visual capsule keeps its own height.
        hitHeight = StarveilSpacing.touchTarget,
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
            val stroke = StarveilSpacing.focusRingStroke.toPx()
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
