package com.justnpcx.starveil.feature.ssh.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType

/** Three-option route control with the third option disabled (45%, not clickable). */
@Composable
internal fun SshRouteSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.sshSegmentContainerHeight)
            .clip(StarveilShapes.sshSegmentContainer)
            .background(StarveilColors.segBg)
            .selectableGroup()
            .padding(StarveilSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = StarveilSpacing.sshSegmentMinHeight)
                    .selectable(
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = { onSelect(index) },
                    )
                    .testTag("ssh-route-option-$index")
                    .then(
                        if (selected) {
                            Modifier.shadow(
                                StarveilSpacing.sshSegmentShadow,
                                StarveilShapes.sshSegmentThumb,
                                clip = false,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .clip(StarveilShapes.sshSegmentThumb)
                    .background(if (selected) StarveilColors.card else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = StarveilType.rowSub,
                    color = if (selected) StarveilColors.ink else StarveilColors.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
