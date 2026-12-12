package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.displayName
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType

/**
 * One searchable node list, for every place that asks "which node?".
 *
 * The lock dialog, the per-app dialog and the scene editor all need the same
 * two things: a filter over name and address, and a row that says which one is
 * chosen. Three copies drifted — one cut the list at eight, one had no search —
 * so the list lives here now.
 */
@Composable
fun NodeChoiceList(
    profiles: List<Profile>,
    isSelected: (Profile) -> Boolean,
    onSelect: (Profile) -> Unit,
    searchLabel: String,
    emptyText: String,
    modifier: Modifier = Modifier,
    height: Dp = 260.dp,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(profiles, query) {
        if (query.isBlank()) {
            profiles
        } else {
            profiles.filter {
                it.name.contains(query, ignoreCase = true) ||
                    it.server.contains(query, ignoreCase = true)
            }
        }
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(StarveilSpacing.xs)) {
        StarveilTextField(
            value = query,
            onValueChange = { query = it },
            label = searchLabel,
            modifier = Modifier.fillMaxWidth(),
        )
        if (filtered.isEmpty()) {
            Text(
                text = emptyText,
                style = StarveilType.label,
                color = StarveilColors.ink2,
                modifier = Modifier.padding(vertical = StarveilSpacing.sm),
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth().height(height)) {
                items(filtered, key = { it.id }) { profile ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { onSelect(profile) }
                            .padding(vertical = StarveilSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile.displayName(),
                                style = StarveilType.body,
                                color = StarveilColors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = profile.server + ":" + profile.port,
                                style = StarveilType.techSmall,
                                color = StarveilColors.ink3,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (isSelected(profile)) StarveilSelectedBadge(size = 18.dp)
                    }
                }
            }
        }
    }
}
