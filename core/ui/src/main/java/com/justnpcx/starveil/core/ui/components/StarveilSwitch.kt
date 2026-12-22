package com.justnpcx.starveil.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled

/**
 * Z13 §5 switch C: soft ink when on, hollow outline when off.
 *
 * Geometry stays 52×32 (on thumb 24dp at the right, off thumb 16dp hollow at
 * the left). On is a soft-ink track (ink at 85% in the day, a deep neutral at
 * night) with the thumb in the mode's own ink — white in the day, ink at
 * night, both clearing 4.5:1 on the track; off is a neutral outline track
 * with a hollow ball. Never pure black, never brand blue, never the theme
 * accent. Every switch in the app uses this component.
 */
@Composable
fun StarveilSwitch(
    checked: Boolean,
    /** Null when the whole row is the target: the switch must not also be one. */
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val haptics = LocalHapticFeedback.current
    val animations = LocalAnimationsEnabled.current
    val duration = if (animations) 180 else 0
    val track by animateColorAsState(
        targetValue = if (checked) StarveilColors.swOnTrack else Color.Transparent,
        animationSpec = tween(duration),
        label = "sw-track",
    )
    val outline by animateColorAsState(
        targetValue = if (checked) Color.Transparent else StarveilColors.swOut,
        animationSpec = tween(duration),
        label = "sw-outline",
    )
    val thumbFill by animateColorAsState(
        targetValue = if (checked) StarveilColors.swOnTh else Color.Transparent,
        animationSpec = tween(duration),
        label = "sw-thumb",
    )
    val centerX by animateDpAsState(
        targetValue = if (checked) 36.dp else 16.dp,
        animationSpec = tween(duration),
        label = "sw-x",
    )
    val radius by animateDpAsState(
        targetValue = if (checked) 12.dp else 8.dp,
        animationSpec = tween(duration),
        label = "sw-r",
    )
    val alpha = if (enabled) 1f else 0.45f

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(52.dp, 32.dp)
            .then(
                if (onCheckedChange != null) {
                    Modifier.toggleable(
                        value = checked,
                        enabled = enabled,
                        role = Role.Switch,
                        onValueChange = { next ->
                            if (animations) {
                                haptics.performHapticFeedback(
                                    if (next) {
                                        HapticFeedbackType.Confirm
                                    } else {
                                        HapticFeedbackType.ToggleOff
                                    },
                                )
                            }
                            onCheckedChange(next)
                        },
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val trackHeight = size.height
            val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            drawRoundRect(
                color = track.copy(alpha = track.alpha * alpha),
                cornerRadius = corner,
            )
            if (outline.alpha > 0.01f) {
                val stroke = 1.5.dp.toPx()
                drawRoundRect(
                    color = outline.copy(alpha = outline.alpha * alpha),
                    cornerRadius = corner,
                    style = Stroke(stroke),
                )
            }
            val thumbCenter = Offset(centerX.toPx(), size.height / 2f)
            val thumbRadius = radius.toPx()
            if (thumbFill.alpha > 0.01f) {
                drawCircle(
                    color = thumbFill.copy(alpha = thumbFill.alpha * alpha),
                    radius = thumbRadius,
                    center = thumbCenter,
                )
            } else if (outline.alpha > 0.01f) {
                drawCircle(
                    color = outline.copy(alpha = outline.alpha * alpha),
                    radius = thumbRadius,
                    center = thumbCenter,
                    style = Stroke(1.5.dp.toPx()),
                )
            }
        }
    }
}
