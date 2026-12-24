package com.justnpcx.starveil.core.ui.components

import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.justnpcx.starveil.core.ui.icons.isDirectional

/**
 * R-06: the one RTL-aware icon entry point.
 *
 * Horizontal-direction glyphs (Back, Chevron, External, Swap) are mirrored in
 * RTL with a graphicsLayer scaleX; vertical (Up/Down/ChevronDown) and
 * non-directional glyphs pass through untouched. In LTR the layer scale is 1,
 * so the pixels are unchanged.
 */
@Composable
fun StarveilAutoMirroredIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val mirrored = isRtl && imageVector.isDirectional()
    Icon(
        imageVector = imageVector,
        contentDescription = contentDescription,
        tint = tint,
        modifier = if (mirrored) {
            modifier.graphicsLayer { scaleX = iconMirrorScaleX(isRtl = true) }
        } else {
            modifier
        },
    )
}

/** R-06: pure scale rule, unit-testable without a composition. */
fun iconMirrorScaleX(isRtl: Boolean): Float = if (isRtl) -1f else 1f
