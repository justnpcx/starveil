package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
@Composable
fun NodeChoiceList(
    profiles: List<Profile>,
    isSelected: (Profile) -> Boolean,
    onSelect: (Profile) -> Unit,
    searchLabel: String,
    emptyText: String,
    modifier: Modifier = Modifier,
    height: Dp? = 260.dp,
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
                style = StarveilType.label,
                color = StarveilColors.ink2,
                modifier = Modifier.padding(vertical = StarveilSpacing.sm),
            )
            return@Column
        }
        val listModifier = if (height != null) {
            Modifier.fillMaxWidth().height(height)
        } else {
            Modifier.fillMaxWidth()
        }
        LazyColumn(
            modifier = listModifier,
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
                            style = StarveilType.label,
                            color = StarveilColors.ink2,
                            modifier = Modifier.padding(vertical = StarveilSpacing.sm),
                        )
                    }
                } else {
                    items(matches, key = { it.id }) { profile ->
                        NodeChoiceRow(profile, isSelected(profile), onSelect, leading, trailing, favorite, onFavorite, onMenu)
                    }
                }
                return@LazyColumn
            }
            if (auto != null) item(key = "auto") { auto() }
            if (recent.isNotEmpty() && recentLabel != null) {
                item(key = "recent-cap") { SectionLabel(recentLabel, recent.size) }
                items(recent, key = { "r-" + it.id }) { profile ->
                    NodeChoiceRow(profile, isSelected(profile), onSelect, leading, trailing, favorite, onFavorite, onMenu)
                }
            }
            val shown = mutableSetOf<Long>()
            sections.forEach { section ->
                val members = section.profiles.filter { shown.add(it.id) }
                if (members.isNotEmpty()) {
                    item(key = "s-" + section.title) { SectionLabel(section.title, members.size) }
                    items(members, key = { "m-" + it.id }) { profile ->
                        NodeChoiceRow(profile, isSelected(profile), onSelect, leading, trailing, favorite, onFavorite, onMenu)
                    }
                }
            }
            // Recent nodes were already listed above; the remainder must not
            // repeat them under a second heading.
            val recentIds = recent.map { it.id }.toSet()
            val rest = matches.filter { it.id !in recentIds && shown.add(it.id) }
            if (rest.isNotEmpty()) {
                item(key = "rest-cap") { SectionLabel(null, rest.size) }
                items(rest, key = { "u-" + it.id }) { profile ->
                    NodeChoiceRow(profile, isSelected(profile), onSelect, leading, trailing, favorite, onFavorite, onMenu)
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(title: String?, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = StarveilSpacing.sm, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (title != null) {
            Text(
                text = title,
                style = StarveilType.tech,
                color = StarveilColors.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        } else {
            Row(modifier = Modifier.weight(1f)) {}
        }
        Text(text = count.toString(), style = StarveilType.techSmall, color = StarveilColors.ink2)
    }
}

/**
 * One node, in the list's one geometry.
 *
 * Left column: a 36dp slot, the same width as the Auto row's icon container,
 * with the flag centred in it. Middle: the name (both ends kept) and the
 * endpoint. Right column: one fixed 64dp slot, right-aligned, for the reading
 * only. Selection is the row's wash and the pill's fill — never a check mark
 * in a reserved column, which left 24dp of blank on every unselected row.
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
    if (leading == null) {
        StarveilNodeRow(
            profile = profile,
            selected = selected,
            onClick = { onSelect(profile) },
            favorite = favorite(profile),
            onFavorite = onFavorite?.let { callback -> { callback(profile) } },
            onMenu = onMenu?.let { callback -> { callback(profile) } },
            trailing = trailing?.let { slot -> { slot(profile, selected) } },
        )
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.nodeCardHeight)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) StarveilColors.selBg else Color.Transparent)
            .clickable(role = Role.Button) { onSelect(profile) }
            .padding(
                start = StarveilSpacing.md,
                end = StarveilSpacing.sm,
                top = 6.dp,
                bottom = 6.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The caller's own indicator, when it has one: the scene sheet uses a
        // radio on the left to match the preset rows above its target list.
        Box(
            modifier = Modifier.size(36.dp),
            contentAlignment = Alignment.Center,
        ) {
            leading(profile)
        }
        Spacer(modifier = Modifier.width(StarveilSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            MiddleEllipsisText(
                text = profile.name,
                style = StarveilType.rowTitle,
                color = StarveilColors.ink,
            )
            Text(
                text = profile.server + ":" + profile.port,
                style = StarveilType.labelSmall,
                color = StarveilColors.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(StarveilSpacing.sm))
        Box(
            modifier = Modifier.width(64.dp),
            contentAlignment = Alignment.CenterEnd,
        ) {
            trailing?.invoke(profile, selected)
        }
    }
}
