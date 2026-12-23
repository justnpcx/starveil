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
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType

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
    header: (@Composable () -> Unit)? = null,
    auto: (@Composable () -> Unit)? = null,
    recent: List<Profile> = emptyList(),
    recentLabel: String? = null,
    sections: List<NodeChoiceSection> = emptyList(),
    leading: (@Composable (Profile) -> Unit)? = null,
    trailing: (@Composable (Profile, Boolean) -> Unit)? = null,
    favorite: (Profile) -> Boolean = { it.favorite },
    onFavorite: ((Profile) -> Unit)? = null,
    onMenu: ((Profile) -> Unit)? = null,
) {
    var query by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    var follow by remember { mutableStateOf<FollowTarget?>(null) }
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
            Text(
                text = emptyText,
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
                modifier = Modifier.padding(vertical = StarveilSpacing.sm),
            )
            return@Column
        }
        // A favourite tap re-sorts the list; the row the finger touched is
        // followed to its new place and brought fully into the viewport.
        LaunchedEffect(follow, profiles, searching, sections, recent) {
            val target = follow ?: return@LaunchedEffect
            delay(40)
            val id = target.id
            val candidates = buildList {
                if (header != null) add("header")
                if (!searching) {
                    if (auto != null) add("auto")
                    if (recent.isNotEmpty() && recentLabel != null) {
                        add("recent-cap")
                        recent.forEach { add("r-${it.id}") }
                    }
                    val shown = mutableSetOf<Long>()
                    sections.forEach { section ->
                        val members = section.profiles.filter { shown.add(it.id) }
                        if (members.isNotEmpty()) {
                            add("s-${section.title}")
                            members.forEach { add("m-${it.id}") }
                        }
                    }
                    val recentIds = recent.map { it.id }.toSet()
                    matches.filter { it.id !in recentIds && shown.add(it.id) }.forEach { add("u-${it.id}") }
                } else {
                    matches.forEach { add("${it.id}") }
                }
            }
            val index = candidates.indexOfFirst { it == id.toString() || it.endsWith("-$id") }
            if (index < 0) return@LaunchedEffect
            listState.animateScrollToItem(index)
            ensureFullyVisible(listState, index)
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
                        Text(
                            text = emptyText,
                            style = StarveilType.rowSub,
                            color = StarveilColors.ink2,
                            modifier = Modifier.padding(vertical = StarveilSpacing.sm),
                        )
                    }
                } else {
                    items(matches, key = { it.id }) { profile ->
                        Box(Modifier.animateItem()) {
                            NodeChoiceRow(
                                profile, isSelected(profile), onSelect, leading, trailing, favorite,
                                onFavorite = onFavorite?.let { cb ->
                                    {
                                        cb(profile)
                                        follow = FollowTarget(profile.id, (follow?.token ?: 0) + 1)
                                    }
                                },
                                onMenu = onMenu,
                            )
                        }
                    }
                }
                return@LazyColumn
            }
            if (auto != null) item(key = "auto") { auto() }
            if (recent.isNotEmpty() && recentLabel != null) {
                item(key = "recent-cap") { SectionLabel(recentLabel, recent.size) }
                items(recent, key = { "r-" + it.id }) { profile ->
                    Box(Modifier.animateItem()) {
                        NodeChoiceRow(
                            profile, isSelected(profile), onSelect, leading, trailing, favorite,
                            onFavorite = onFavorite?.let { cb ->
                                {
                                    cb(profile)
                                    follow = FollowTarget(profile.id, (follow?.token ?: 0) + 1)
                                }
                            },
                            onMenu = onMenu,
                        )
                    }
                }
            }
            val shown = mutableSetOf<Long>()
            sections.forEach { section ->
                val members = section.profiles.filter { shown.add(it.id) }
                if (members.isNotEmpty()) {
                    item(key = "s-" + section.title) { SectionLabel(section.title, members.size) }
                    items(members, key = { "m-" + it.id }) { profile ->
                        Box(Modifier.animateItem()) {
                            NodeChoiceRow(
                                profile, isSelected(profile), onSelect, leading, trailing, favorite,
                                onFavorite = onFavorite?.let { cb ->
                                    {
                                        cb(profile)
                                        follow = FollowTarget(profile.id, (follow?.token ?: 0) + 1)
                                    }
                                },
                                onMenu = onMenu,
                            )
                        }
                    }
                }
            }
            // Recent nodes were already listed above; the remainder must not
            // repeat them under a second heading.
            val recentIds = recent.map { it.id }.toSet()
            val rest = matches.filter { it.id !in recentIds && shown.add(it.id) }
            if (rest.isNotEmpty()) {
                items(rest, key = { "u-" + it.id }) { profile ->
                    Box(Modifier.animateItem()) {
                        NodeChoiceRow(
                            profile, isSelected(profile), onSelect, leading, trailing, favorite,
                            onFavorite = onFavorite?.let { cb ->
                                {
                                    cb(profile)
                                    follow = FollowTarget(profile.id, (follow?.token ?: 0) + 1)
                                }
                            },
                            onMenu = onMenu,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(title: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = StarveilSpacing.sm, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = StarveilType.tech,
            color = StarveilColors.ink2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(text = count.toString(), style = StarveilType.tech, color = StarveilColors.ink2)
    }
}

/** A favourite tap awaiting its row's new position. */
private data class FollowTarget(val id: Long, val token: Int)

/** Scrolls the least amount needed to bring [index] fully inside the viewport. */
internal suspend fun ensureFullyVisible(state: LazyListState, index: Int) {
    val info = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return
    val top = state.layoutInfo.viewportStartOffset
    val bottom = state.layoutInfo.viewportEndOffset
    val delta = when {
        info.offset < top -> info.offset - top
        info.offset + info.size > bottom -> info.offset + info.size - bottom
        else -> 0
    }
    if (delta != 0) state.scrollBy(delta.toFloat())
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
    onMenu: ((Profile) -> Unit)?,
) {
    StarveilNodeRow(
        profile = profile,
        selected = selected,
        onClick = { onSelect(profile) },
        leading = leading?.let { slot -> { slot(profile) } },
        leadingSize = if (leading != null) 36.dp else StarveilSpacing.nodeFlagSize,
        favorite = favorite(profile),
        onFavorite = onFavorite?.let { callback -> { callback(profile) } },
        onMenu = onMenu?.let { callback -> { callback(profile) } },
        trailing = trailing?.let { slot -> { slot(profile, selected) } },
    )
}
