package com.justnpcx.starveil.feature.settings

import com.justnpcx.starveil.core.ui.components.StarveilSheet

import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.ui.components.StarveilEmptyState
import com.justnpcx.starveil.core.ui.components.StarveilRadioRow
import com.justnpcx.starveil.core.ui.components.StarveilTextField
import com.justnpcx.starveil.core.model.AppRoute
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilSkeletonBlock
import com.justnpcx.starveil.core.ui.components.rememberSkeletonAlpha
import com.justnpcx.starveil.core.ui.components.NodeChoiceList
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilGroupHeading
import com.justnpcx.starveil.core.ui.components.MiddleEllipsisText
import com.justnpcx.starveil.core.ui.components.StarveilPillAction
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.util.focusRing
import com.justnpcx.starveil.core.ui.theme.StarveilType

/**
 * Choose where each app's traffic goes.
 *
 * Only apps that deviate are listed as configured; the tunnel is the default.
 * The explainer says when a change takes effect, because it does: the target
 * becomes a `package_name` route rule, and those are built when the tunnel is.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PerAppScreen(
    viewModel: PerAppViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // No bar of its own: the shell draws the title and the arrow back.
    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Text(
                text = stringResource(R.string.per_app_explainer),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
                modifier = Modifier.padding(
                    start = StarveilSpacing.pageMargin,
                    end = StarveilSpacing.pageMargin,
                    top = StarveilSpacing.secondaryTitleToContent,
                    bottom = StarveilSpacing.controlStack,
                ).testTag("perapp-explainer"),
            )
            StarveilTextField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                label = stringResource(R.string.per_app_search),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = StarveilSpacing.pageMargin,
                        end = StarveilSpacing.pageMargin,
                        bottom = StarveilSpacing.controlStack,
                    ),
            )

            when {
                // Static skeleton with the same 56dp row geometry as AppRow.
                state.loading -> PerAppLoadingState()

                state.visible.isEmpty() -> StarveilEmptyState(
                    title = stringResource(R.string.per_app_empty),
                    body = stringResource(R.string.per_app_empty_body),
                    icon = StarveilIcons.Search,
                    modifier = Modifier.padding(horizontal = StarveilSpacing.pageMargin),
                    action = {
                        StarveilPillAction(
                            text = stringResource(R.string.per_app_clear_search),
                            onClick = { viewModel.setQuery("") },
                        )
                    },
                )

                else -> {
                    // Two groups: the apps that have a rule, then everything
                    // else. One alphabetical list buried the handful of rows
                    // that were actually configured.
                    val configured = state.visible.filter { it.packageName in state.routes }
                    val others = state.visible.filter { it.packageName !in state.routes }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = StarveilSpacing.navContentInset),
                    ) {
                        if (configured.isNotEmpty()) {
                            item(key = "h-configured") {
                                val label = stringResource(
                                    if (state.routes.size == 1) R.string.per_app_group_configured_one else R.string.per_app_group_configured,
                                    state.routes.size,
                                )
                                StarveilGroupHeading(
                                    // The count is every configured package,
                                    // not just the ones this search shows.
                                    name = label,
                                    countText = "",
                                    a11y = label,
                                    modifier = Modifier.padding(horizontal = StarveilSpacing.pageMargin),
                                )
                            }
                            item(key = "configured") {
                                StarveilCard(
                                    modifier = Modifier
                                        .padding(
                                            start = StarveilSpacing.pageMargin,
                                            end = StarveilSpacing.pageMargin,
                                            top = StarveilSpacing.groupLabelToCard,
                                        ),
                                ) {
                                    configured.forEachIndexed { index, app ->
                                        if (index > 0) StarveilDivider(startInset = StarveilSpacing.cardInset)
                                        AppRow(
                                            app = app,
                                            target = targetLabel(state.routes[app.packageName], state.nodes),
                                            onEdit = { viewModel.edit(app.packageName) },
                                        )
                                    }
                                }
                            }
                        }
                        item(key = "h-all") {
                            if (configured.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(StarveilSpacing.groupGap))
                            }
                            StarveilGroupHeading(
                                name = stringResource(R.string.per_app_group_all),
                                countText = "",
                                a11y = stringResource(R.string.per_app_group_all),
                                modifier = Modifier.padding(horizontal = StarveilSpacing.pageMargin),
                            )
                        }
                        item(key = "all") {
                            StarveilCard(
                                modifier = Modifier.padding(
                                    start = StarveilSpacing.pageMargin,
                                    end = StarveilSpacing.pageMargin,
                                    top = StarveilSpacing.groupLabelToCard,
                                ),
                            ) {
                                others.forEachIndexed { index, app ->
                                    if (index > 0) StarveilDivider(startInset = StarveilSpacing.cardInset)
                                    AppRow(
                                        app = app,
                                        target = targetLabel(state.routes[app.packageName], state.nodes),
                                        onEdit = { viewModel.edit(app.packageName) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val editing = state.editing
    if (editing != null) {
        TargetDialog(
            title = state.apps.firstOrNull { it.packageName == editing }?.label ?: editing,
            selected = state.routes[editing],
            nodes = state.nodes,
            onSelect = { viewModel.setRoute(editing, it) },
            onDismiss = viewModel::dismiss,
        )
    }
}

@Composable
private fun PerAppLoadingState() {
    val alpha = rememberSkeletonAlpha()
    Column(modifier = Modifier.fillMaxWidth()) {
        repeat(3) { group ->
            StarveilSkeletonBlock(
                alpha = alpha,
                modifier = Modifier
                    .padding(
                        start = StarveilSpacing.pageMargin,
                        top = if (group == 0) StarveilSpacing.none else StarveilSpacing.groupGap,
                        bottom = StarveilSpacing.groupLabelToCard,
                    )
                    .width(StarveilSpacing.detailLabel)
                    .height(StarveilSpacing.skeletonLineHeight),
            )
            StarveilCard(modifier = Modifier.padding(horizontal = StarveilSpacing.pageMargin)) {
                repeat(if (group == 0) 2 else 4) { index ->
                    if (index > 0) StarveilDivider(startInset = StarveilSpacing.cardInset)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = StarveilSpacing.secondaryRowHeight)
                            .padding(horizontal = StarveilSpacing.cardInset),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            StarveilSkeletonBlock(
                                alpha = alpha,
                                modifier = Modifier
                                    .fillMaxWidth(if (index % 2 == 0) 0.42f else 0.30f)
                                    .height(StarveilSpacing.skeletonTitleHeight),
                            )
                            Spacer(modifier = Modifier.height(StarveilSpacing.dataMainSubGap))
                            StarveilSkeletonBlock(
                                alpha = alpha,
                                modifier = Modifier
                                    .fillMaxWidth(0.62f)
                                    .height(StarveilSpacing.skeletonLineHeight),
                            )
                        }
                        StarveilSkeletonBlock(
                            alpha = alpha,
                            modifier = Modifier
                                .width(StarveilSpacing.pillWidth)
                                .height(StarveilSpacing.skeletonLineHeight),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun AppRow(
    app: InstalledApp,
    target: String,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // A2: the target has no width cap. It stays in the right column of the
    // second line only while its intrinsic single-line width fits half the
    // content column (164dp); wider targets sink to a right-aligned third
    // line so the package keeps its tail and at least 120dp.
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val targetWidth = with(density) {
        measurer.measure(
            text = target,
            style = StarveilType.rowSub,
            maxLines = 1,
            softWrap = false,
        ).size.width.toDp()
    }
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        // A2/P2: the inline decision uses the actual content column width,
        // not just the 164dp intrinsic cap: on a narrow screen the target
        // sinks once the package can no longer keep its 120dp minimum.
        val available = (maxWidth - StarveilSpacing.cardInset * 2).coerceAtLeast(StarveilSpacing.none)
        val inlineLimit = minOf(
            StarveilSpacing.perAppTargetInlineMaxWidth,
            (available - StarveilSpacing.sm - StarveilSpacing.perAppPackageMinWidth)
                .coerceAtLeast(StarveilSpacing.none),
        )
        val inlineTarget = targetWidth <= inlineLimit
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.secondaryRowHeight)
                .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
                .clickable(onClick = onEdit, role = Role.Button)
                .padding(horizontal = StarveilSpacing.cardInset),
            verticalAlignment = Alignment.CenterVertically,
        ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.label,
                style = StarveilType.rowSub,
                color = StarveilColors.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.dataMainSubGap))
            // The second line carries both identifiers: the package keeps its
            // tail (the suffix is what tells two same-named apps apart) and
            // the target sits in its own content-width column when short
            // enough; otherwise it takes a right-aligned third line, full.
            if (inlineTarget) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MiddleEllipsisText(
                        text = app.packageName,
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink2,
                        modifier = Modifier.weight(1f).widthIn(min = StarveilSpacing.perAppPackageMinWidth),
                    )
                    Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                    Text(
                        text = target,
                        style = StarveilType.rowSub,
                        color = StarveilColors.selInk,
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                    )
                }
            } else {
                MiddleEllipsisText(
                    text = app.packageName,
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = target,
                    style = StarveilType.rowSub,
                    color = StarveilColors.selInk,
                    maxLines = 3,
                    softWrap = true,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        }
    }
}

/**
 * The route picker.
 *
 * "Tunnel default" is first and is the absence of an entry, not a third kind of
 * value — that keeps the stored map meaning exactly what it says.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun TargetDialog(
    title: String,
    selected: AppRoute?,
    nodes: List<Profile>,
    onSelect: (AppRoute?) -> Unit,
    onDismiss: () -> Unit,
) {
    // A choice, not a form: the bottom sheet is the app's one shape for
    // "pick one of these", and it opens at the partial anchor so the list is
    // reachable without covering the page it belongs to.
    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
    )
    StarveilSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sheet,
    ) {
        Column(
            modifier = Modifier
                .testTag("sheet-per-app")
                .fillMaxWidth()
                .fillMaxHeight(0.94f)
                .navigationBarsPadding()
                .padding(bottom = StarveilSpacing.lg)
        ) {
            Text(
                text = title,
                style = StarveilType.dialogTitle,
                color = StarveilColors.ink,
                modifier = Modifier.padding(
                    start = StarveilSpacing.pageMargin,
                    end = StarveilSpacing.pageMargin,
                    top = StarveilSpacing.md,
                    bottom = StarveilSpacing.sm,
                ),
            )
            Column(modifier = Modifier.padding(horizontal = StarveilSpacing.pageMargin)) {
                TargetOption(
                    label = stringResource(R.string.per_app_target_default),
                    selected = selected == null,
                    onSelect = { onSelect(null) },
                )
                TargetOption(
                    label = stringResource(R.string.per_app_target_direct),
                    selected = selected == AppRoute.Direct,
                    onSelect = { onSelect(AppRoute.Direct) },
                )
            }
            // The same searchable list the lock dialog uses: a node list
            // without a filter is a scroll, not a choice. It fills whatever
            // height the sheet leaves above its bottom edge.
            NodeChoiceList(
                profiles = nodes,
                isSelected = { selected == AppRoute.Node(it.id) },
                onSelect = { onSelect(AppRoute.Node(it.id)) },
                searchLabel = stringResource(R.string.per_app_node_search),
                emptyText = stringResource(R.string.per_app_empty),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = StarveilSpacing.pageMargin),
            )
        }
    }
}

@Composable
private fun TargetOption(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    StarveilRadioRow(
        label = label,
        selected = selected,
        onSelect = onSelect,
        inset = StarveilSpacing.none,
    )
}

@Composable
private fun targetLabel(route: AppRoute?, nodes: List<Profile>): String = when (route) {
    null -> stringResource(R.string.per_app_target_default)
    AppRoute.Direct -> stringResource(R.string.per_app_target_direct)
    is AppRoute.Node -> nodes.firstOrNull { it.id == route.profileId }?.name
        ?: stringResource(R.string.per_app_target_missing)
}
