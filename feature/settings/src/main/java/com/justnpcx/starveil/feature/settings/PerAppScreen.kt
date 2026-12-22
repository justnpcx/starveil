package com.justnpcx.starveil.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.ui.components.StarveilTextField
import com.justnpcx.starveil.core.model.AppRoute
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.NodeChoiceList
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.components.StarveilTextButton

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
                    top = StarveilSpacing.sm,
                    bottom = StarveilSpacing.sm,
                ),
            )
            StarveilTextField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                label = stringResource(R.string.per_app_search),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = StarveilSpacing.pageMargin),
            )

            when {
                state.loading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }

                state.visible.isEmpty() -> Text(
                    text = stringResource(R.string.per_app_empty),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                    modifier = Modifier.padding(StarveilSpacing.pageMargin),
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
                                GroupLabel(
                                    // The count is every configured package,
                                    // not just the ones this search shows.
                                    text = stringResource(
                                        R.string.per_app_group_configured,
                                        state.routes.size,
                                    ),
                                )
                            }
                            item(key = "configured") {
                                StarveilCard(modifier = Modifier.padding(horizontal = StarveilSpacing.pageMargin)) {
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
                            GroupLabel(text = stringResource(R.string.per_app_group_all))
                        }
                        item(key = "all") {
                            StarveilCard(modifier = Modifier.padding(horizontal = StarveilSpacing.pageMargin)) {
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
private fun GroupLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = StarveilType.tech,
        color = StarveilColors.ink2,
        modifier = Modifier.padding(
            start = StarveilSpacing.pageMargin,
            end = StarveilSpacing.pageMargin,
            top = StarveilSpacing.groupGap,
            bottom = StarveilSpacing.groupTitleToCard,
        ),
    )
}

@Composable
private fun AppRow(
    app: InstalledApp,
    target: String,
    onEdit: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(StarveilSpacing.secondaryRowHeight)
            .clickable(onClick = onEdit, role = Role.Button)
            .padding(horizontal = StarveilSpacing.cardInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.label,
                style = StarveilType.rowSub,
                color = StarveilColors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.dataMainSubGap))
            Text(
                text = app.packageName,
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = target,
            style = StarveilType.rowSub,
            color = StarveilColors.accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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
        skipPartiallyExpanded = false,
    )
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sheet,
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding(),
        ) {
            Text(
                text = title,
                style = StarveilType.pageTitle,
                color = StarveilColors.ink,
                modifier = Modifier.padding(
                    start = StarveilSpacing.pageMargin,
                    end = StarveilSpacing.pageMargin,
                    top = StarveilSpacing.md,
                    bottom = StarveilSpacing.sm,
                ),
            )
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = StarveilSpacing.pageMargin),
            ) {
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
                // The same searchable list the lock dialog uses: a node list
                // without a filter is a scroll, not a choice.
                NodeChoiceList(
                    profiles = nodes,
                    isSelected = { selected == AppRoute.Node(it.id) },
                    onSelect = { onSelect(AppRoute.Node(it.id)) },
                    searchLabel = stringResource(R.string.per_app_node_search),
                    emptyText = stringResource(R.string.per_app_empty),
                    height = 260.dp,
                )
            }
        }
    }
}

@Composable
private fun TargetOption(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = StarveilSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = StarveilColors.accent,
                unselectedColor = StarveilColors.ink2,
            ),
        )
        Text(
            text = label,
            style = StarveilType.rowSub,
            color = StarveilColors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun targetLabel(route: AppRoute?, nodes: List<Profile>): String = when (route) {
    null -> stringResource(R.string.per_app_target_default)
    AppRoute.Direct -> stringResource(R.string.per_app_target_direct)
    is AppRoute.Node -> nodes.firstOrNull { it.id == route.profileId }?.name
        ?: stringResource(R.string.per_app_target_missing)
}
