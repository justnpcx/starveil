package com.justnpcx.starveil.core.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale

/** The static bar's width fraction when motion is off (A1: static bar). */
internal const val TOP_PROGRESS_STATIC_FRACTION = 0.35f

/**
 * The thin progress line shown above a cached list while it refreshes.
 *
 * Its slot is always the same height, whether or not it is visible, so the
 * content below never jumps (S1: 占位恒高不跳变). With motion on it is one
 * short segment sliding across the track on the 1200ms linear loop; with
 * reduced motion it becomes a still 35% bar (A1).
 */
@Composable
fun StarveilTopProgress(
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    val scale = effectiveMotionScale()
    val track = StarveilColors.line
    val fill = StarveilColors.ink2
    val animated = visible && scale > 0f
    val phase = if (animated) {
        val transition = rememberInfiniteTransition(label = "top-progress")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = Motion.standard(Motion.medium, scale),
                repeatMode = RepeatMode.Restart,
            ),
            label = "top-progress-phase",
        )
        value
    } else {
        0f
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(StarveilSpacing.topProgressHeight)
            .then(if (visible) Modifier.background(track) else Modifier),
    ) {
        // The 2dp slot stays reserved, but an invisible bar draws nothing:
        // reserved height is not a reason to keep a line on screen.
        if (!visible) return@Box
        if (!animated) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(TOP_PROGRESS_STATIC_FRACTION)
                    .height(StarveilSpacing.topProgressHeight)
                    .background(fill),
            )
        } else {
            // Sliding segment: 35% of the track, moving left to right and
            // wrapping around. Drawn directly so it adds no layout pass.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(StarveilSpacing.topProgressHeight)
                    .drawBehind {
                        val segment = size.width * TOP_PROGRESS_STATIC_FRACTION
                        val travel = size.width + segment
                        val startX = phase * travel - segment
                        drawRect(
                            color = fill,
                            topLeft = Offset(startX, 0f),
                            size = Size(segment, size.height),
                        )
                    },
            )
        }
    }
}
