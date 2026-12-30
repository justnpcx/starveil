package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.ui.R
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale

/** Below this many rows the list is short enough to read without a filter. */
private const val SEARCH_THRESHOLD = 8

/** One titled band of the list: a folder, or the ungrouped remainder. */
data class NodeChoiceSection(val title: String, val profiles: List<Profile>)

/**
 * One searchable node list, for every place that asks "which node?".
 *
 * The lock dialog and the per-app dialog use the plain form. The home picker
 * adds an Auto row, a recent band, folder bands and a trailing reading; the
 * scene sheet pins options that are not nodes — "keep the current node" and
 * the groups — above the list and puts a radio in the leading slot. Those are
 * optional slots rather than a second component, so a fix to the row or the
 * filter reaches every caller.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NodeChoiceList(
    profiles: List<Profile>,
    isSelected: (Profile) -> Boolean,
    onSelect: (Profile) -> Unit,
    searchLabel: String,
    emptyText: String,
    modifier: Modifier = Modifier,
    /** Replaces the list when there are no nodes at all (picker: add + close). */
    emptyContent: (@Composable () -> Unit)? = null,
    /** The reason line under a search with no match; defaults to a clear hint. */
    noMatchBody: String? = null,
    header: (@Composable () -> Unit)? = null,
    auto: (@Composable () -> Unit)? = null,
    recent: List<Profile> = emptyList(),
    recentLabel: String? = null,
    sections: List<NodeChoiceSection> = emptyList(),
    leading: (@Composable (Profile) -> Unit)? = null,
    trailing: (@Composable (Profile, Boolean) -> Unit)? = null,
    favorite: (Profile) -> Boolean = { it.favorite },
    onFavorite: ((Profile) -> Unit)? = null,
    /** Width reserved for the trailing slot (56dp pill, 20dp site-lock check). */
    trailingWidth: Dp = StarveilSpacing.nodePillWidth,
) {
    var query by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    var followId by remember { mutableStateOf<Long?>(null) }
    var followToken by remember { mutableIntStateOf(0) }
    val itemHeightPx = with(LocalDensity.current) {
        StarveilSpacing.nodeCardHeight.roundToPx()
    }
    val motionScale = effectiveMotionScale()
    val searching = query.isNotBlank()
    val matches = remember(profiles, query) {
        if (!searching) {
            profiles
        } else {
            profiles.filter {
                it.name.contains(query.trim(), ignoreCase = true) ||
                    it.server.contains(query.trim(), ignoreCase = true)
            }
        }
    }

    // A filter over six rows is furniture; over a subscription it is the
    // difference between scrolling and typing. It appears when it earns its
    // line.
    // The row's real place in the whole list, not its index inside one band:
    // a favourite that jumps from a folder into Recent moves across bands, and
    // the >3-row fade must see the full displacement (P1: global index).
    val globalIndex = remember(searching, matches, recent, sections, auto, header, recentLabel) {
        val map = mutableMapOf<Long, Int>()
        var pos = 0
        if (header != null) pos++
        if (searching) {
            matches.forEach { map[it.id] = pos; pos++ }
        } else {
            if (auto != null) pos++
            val recentIds = recent.map { it.id }.toSet()
            if (recent.isNotEmpty() && recentLabel != null) {
                pos++ // caption
                recent.forEach { map[it.id] = pos; pos++ }
            }
            val shown = mutableSetOf<Long>()
            sections.forEach { section ->
                val members = section.profiles.filter { it.id !in recentIds && shown.add(it.id) }
                if (members.isNotEmpty()) {
                    pos++ // section label
                    members.forEach { map[it.id] = pos; pos++ }
                }
            }
            matches.filter { it.id !in recentIds && shown.add(it.id) }
                .forEach { map[it.id] = pos; pos++ }
        }
        map
    }
    val searchable = profiles.size > SEARCH_THRESHOLD || query.isNotBlank()
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(StarveilSpacing.xs)) {
        if (searchable) {
            StarveilTextField(
                value = query,
                onValueChange = { query = it },
                label = searchLabel,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (searching && matches.isEmpty() && header == null) {
            ChoiceEmpty(
                icon = StarveilIcons.Search,
                title = emptyText,
                body = noMatchBody ?: stringResource(R.string.core_search_no_match_body),
                onClear = { query = "" },
            )
            return@Column
        }
        if (profiles.isEmpty() && !searching && header == null) {
            if (emptyContent != null) {
                emptyContent()
            } else {
                ChoiceEmpty(
                    icon = StarveilIcons.Nodes,
                    title = stringResource(R.string.core_no_nodes),
                    body = stringResource(R.string.core_no_nodes_body),
                )
            }
            return@Column
        }
        // A favourite tap re-sorts the list; the row the finger touched is
        // followed to its new place and brought fully into the viewport only
        // when it is not already fully visible.
        LaunchedEffect(followToken, profiles, searching, sections, recent) {
            val id = followId ?: return@LaunchedEffect
            val candidates = buildList {
                if (header != null) add("header")
                if (!searching) {
                    if (auto != null) add("auto")
                    val recentIds = recent.map { it.id }.toSet()
                    if (recent.isNotEmpty() && recentLabel != null) {
                        add("recent-cap")
                        recent.forEach { add(it.id.toString()) }
                    }
                    val shown = mutableSetOf<Long>()
                    sections.forEach { section ->
                        val members = section.profiles.filter {
                            it.id !in recentIds && shown.add(it.id)
                        }
                        if (members.isNotEmpty()) {
                            add("s-${section.title}")
                            members.forEach { add(it.id.toString()) }
                        }
                    }
                    matches.filter { it.id !in recentIds && shown.add(it.id) }
                        .forEach { add(it.id.toString()) }
                } else {
                    matches.forEach { add(it.id.toString()) }
                }
            }
            val index = candidates.indexOfFirst { it == id.toString() }
            if (index < 0) return@LaunchedEffect
            listState.animateToNearestFullyVisible(index, itemHeightPx, motionScale)
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(StarveilSpacing.nodeCardGap),
        ) {
            // Pinned options are not nodes, so a node search must not hide
            // them: "keep the current node" stays reachable while filtering.
            if (header != null) item(key = "header") { header() }
            if (searching) {
                if (matches.isEmpty()) {
                    item(key = "empty") {
                        ChoiceEmpty(
                            icon = StarveilIcons.Search,
                            title = emptyText,
                            body = noMatchBody
                                ?: stringResource(R.string.core_search_no_match_body),
                            onClear = { query = "" },
                        )
                    }
                } else {
                    itemsIndexed(matches, key = { _, it -> it.id }) { index, profile ->
                        val fadeAlpha = rememberDisplacementAlpha(profile.id, globalIndex[profile.id] ?: index)
                        Box(
                            Modifier
                                .graphicsLayer { alpha = fadeAlpha }
                                .animateItem(
                                    placementSpec = Motion.standard(Motion.medium, motionScale),
                                    fadeInSpec = Motion.enter(Motion.short, motionScale),
                                    fadeOutSpec = Motion.exit(Motion.short, motionScale),
                                ),
                        ) {
                            NodeChoiceRow(
                                profile, isSelected(profile), onSelect, leading, trailing, favorite,
                                onFavorite = onFavorite?.let { cb ->
                                    {
                                        cb(profile)
                                        followId = profile.id
                                        followToken++
                                    }
                                },
                                trailingWidth = trailingWidth,
                            )
                        }
                    }
                }
                return@LazyColumn
            }
            if (auto != null) item(key = "auto") { auto() }
            if (recent.isNotEmpty() && recentLabel != null) {
                item(key = "recent-cap") {
                    val label = recentLabel ?: return@item
                    val countText = stringResource(
                        if (recent.size == 1) R.string.core_node_count_one else R.string.core_node_count,
                        recent.size,
                    )
                    StarveilGroupHeading(
                        name = label,
                        countText = countText,
                        a11y = "$label $countText",
                        modifier = Modifier.padding(top = StarveilSpacing.sm, bottom = StarveilSpacing.xxs),
                    )
                }
                itemsIndexed(recent, key = { _, it -> it.id }) { index, profile ->
                    val fadeAlpha = rememberDisplacementAlpha(profile.id, globalIndex[profile.id] ?: index)
                    Box(
                        Modifier
                            .graphicsLayer { alpha = fadeAlpha }
                            .animateItem(
                                placementSpec = Motion.standard(Motion.medium, motionScale),
                                fadeInSpec = Motion.enter(Motion.short, motionScale),
                                fadeOutSpec = Motion.exit(Motion.short, motionScale),
                            ),
                    ) {
                        NodeChoiceRow(
                            profile, isSelected(profile), onSelect, leading, trailing, favorite,
                            onFavorite = onFavorite?.let { cb ->
                                {
                                    cb(profile)
                                    followId = profile.id
                                    followToken++
                                }
                            },
                            trailingWidth = trailingWidth,
                        )
                    }
                }
            }
            val shown = mutableSetOf<Long>()
            val recentIds = recent.map { it.id }.toSet()
            sections.forEach { section ->
                val members = section.profiles.filter { it.id !in recentIds && shown.add(it.id) }
                if (members.isNotEmpty()) {
                    item(key = "s-" + section.title) {
                        val countText = stringResource(
                            if (members.size == 1) R.string.core_node_count_one else R.string.core_node_count,
                            members.size,
                        )
                        StarveilGroupHeading(
                            name = section.title,
                            countText = countText,
                            a11y = "${section.title} $countText",
                            modifier = Modifier.padding(top = StarveilSpacing.sm, bottom = StarveilSpacing.xxs),
                        )
                    }
                    itemsIndexed(members, key = { _, it -> it.id }) { index, profile ->
                        val fadeAlpha = rememberDisplacementAlpha(profile.id, globalIndex[profile.id] ?: index)
                        Box(
                            Modifier
                                .graphicsLayer { alpha = fadeAlpha }
                                .animateItem(
                                    placementSpec = Motion.standard(Motion.medium, motionScale),
                                    fadeInSpec = Motion.enter(Motion.short, motionScale),
                                    fadeOutSpec = Motion.exit(Motion.short, motionScale),
                                ),
                        ) {
                            NodeChoiceRow(
                                profile, isSelected(profile), onSelect, leading, trailing, favorite,
                                onFavorite = onFavorite?.let { cb ->
                                    {
                                        cb(profile)
                                        followId = profile.id
                                        followToken++
                                    }
                                },
                                trailingWidth = trailingWidth,
                            )
                        }
                    }
                }
            }
            // Recent nodes were already listed above; the remainder must not
            // repeat them under a second heading.
            val rest = matches.filter { it.id !in recentIds && shown.add(it.id) }
            if (rest.isNotEmpty()) {
                itemsIndexed(rest, key = { _, it -> it.id }) { index, profile ->
                    val fadeAlpha = rememberDisplacementAlpha(profile.id, globalIndex[profile.id] ?: index)
                    Box(
                        Modifier
                            .graphicsLayer { alpha = fadeAlpha }
                            .animateItem(
                                placementSpec = Motion.standard(Motion.medium, motionScale),
                                fadeInSpec = Motion.enter(Motion.short, motionScale),
                                fadeOutSpec = Motion.exit(Motion.short, motionScale),
                            ),
                    ) {
                        NodeChoiceRow(
                            profile, isSelected(profile), onSelect, leading, trailing, favorite,
                            onFavorite = onFavorite?.let { cb ->
                                {
                                    cb(profile)
                                    followId = profile.id
                                    followToken++
                                }
                            },
                            trailingWidth = trailingWidth,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChoiceEmpty(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String,
    onClear: (() -> Unit)? = null,
) {
    StarveilEmptyState(
        title = title,
        body = body,
        icon = icon,
        action = onClear?.let { clear ->
            {
                StarveilPillAction(
                    text = stringResource(R.string.core_search_clear),
                    onClick = clear,
                )
            }
        },
    )
}

/**
 * One node row: the shared [StarveilNodeRow] geometry.
 *
 * The optional leading slot is for the scene editor's radio; everything else
 * is the same 72dp two-row card the Nodes page and the home picker use.
 */
@Composable
private fun NodeChoiceRow(
    profile: Profile,
    selected: Boolean,
    onSelect: (Profile) -> Unit,
    leading: (@Composable (Profile) -> Unit)?,
    trailing: (@Composable (Profile, Boolean) -> Unit)?,
    favorite: (Profile) -> Boolean,
    onFavorite: ((Profile) -> Unit)?,
    trailingWidth: Dp,
) {
    StarveilNodeRow(
        profile = profile,
        selected = selected,
        onClick = { onSelect(profile) },
        leading = leading?.let { slot -> { slot(profile) } },
        leadingSize = if (leading != null) StarveilSpacing.nodeChoiceLeading else StarveilSpacing.nodeFlagSize,
        favorite = favorite(profile),
        onFavorite = onFavorite?.let { callback -> { callback(profile) } },
        trailing = trailing?.let { slot -> { slot(profile, selected) } },
        trailingWidth = trailingWidth,
    )
}
