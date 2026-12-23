package com.justnpcx.starveil.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale
import com.justnpcx.starveil.core.ui.util.focusRing

/**
 * The app's one switch: Apple geometry, theme-coloured on track.
 *
 * 52×32 with a Ø26 white ball and a soft shadow in both states. On: the track
 * is always [StarveilColors.accentSolid] (the deep light value, including a
 * custom corrected colour — never a bright dark variant) and the thumb is
 * always white, in the dark too. Off: a solid grey track (light #E9E9EA, dark
 * #39393D) with the same white ball; no hollow outline and no checkmark.
 * Every switch in the app uses this component.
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
    val motionScale = effectiveMotionScale()
    val animations = motionScale > 0f
    val track by animateColorAsState(
        targetValue = if (checked) StarveilColors.accentSolid else StarveilColors.swOff,
        animationSpec = Motion.standard(Motion.short, motionScale),
        label = "sw-track",
    )
    val centerX by animateDpAsState(
        targetValue = if (checked) 36.dp else 16.dp,
        animationSpec = Motion.standard(Motion.short, motionScale),
        label = "sw-x",
    )
    val trackColor = if (enabled) track else StarveilColors.disabled
    val ballColor = Color.White
    val shadowAlpha = if (enabled) 1f else 0.5f
    val shadow = StarveilColors.shadowTint

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(52.dp, 32.dp)
            .focusRing(16.dp, StarveilColors.accent)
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
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val trackHeight = size.height
            val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            drawRoundRect(
                color = trackColor,
                cornerRadius = corner,
            )
            val thumbCenter = Offset(centerX.toPx(), size.height / 2f)
            val thumbRadius = 13.dp.toPx()
            // Soft shadow under the white ball, drawn before the ball itself.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        shadow.copy(alpha = StarveilSpacing.switchShadowOuterAlpha * shadowAlpha),
                        shadow.copy(alpha = StarveilSpacing.switchShadowInnerAlpha * shadowAlpha),
                        Color.Transparent,
                    ),
                    center = Offset(thumbCenter.x, thumbCenter.y + 1.dp.toPx()),
                    radius = thumbRadius + 2.5.dp.toPx(),
                ),
                radius = thumbRadius + 2.5.dp.toPx(),
                center = Offset(thumbCenter.x, thumbCenter.y + 1.dp.toPx()),
            )
            drawCircle(
                color = ballColor,
                radius = thumbRadius,
                center = thumbCenter,
            )
        }
    }
}
