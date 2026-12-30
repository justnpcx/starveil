package com.justnpcx.starveil.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale
import com.justnpcx.starveil.core.ui.util.focusRing

/** R-08: the switch's capsule shape, shared with the press-ripple clip. */
internal val StarveilSwitchShape = CircleShape

/**
 * The app's one switch: Apple geometry, theme-coloured on track.
 *
 * 52×32 with a Ø26 white ball and a soft shadow in both states. On: the track
 * is always [StarveilColors.accentSolid] (the deep light value, including a
 * custom corrected colour — never a bright dark variant) and the thumb is
 * always white, in the dark too. Off: a solid grey track (light #E9E9EA, dark
 * #39393D, pure black #39393D) with the same white ball; no outline, no
 * border and no checkmark (C1: the 1dp inner edge was removed by user
 * decision — a ring on light read as a black circle). The ball shadow layer
 * sits outside the ripple clip so its 32.5dp bottom is not cut by the 32dp
 * capsule; the ripple still clips to the capsule. Disabled keeps the track
 * colour and the ball shadow. Every switch in the app uses this component.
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
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val targetX = if (checked) StarveilSpacing.switchThumbOnX else StarveilSpacing.switchThumbOffX
    val centerX by animateDpAsState(
        targetValue = if (rtl) StarveilSpacing.switchWidth - targetX else targetX,
        animationSpec = Motion.standard(Motion.short, motionScale),
        label = "sw-x",
    )
    val trackColor = if (enabled) track else StarveilColors.disabled
    val ballColor = StarveilColors.onAccent
    val shadowAlpha = if (enabled) 1f else 0.5f
    val shadow = StarveilColors.shadowTint

    Box {
        // R-08: the ripple is clipped to the 52×32 capsule; focusRing stays
        // outside the clip (before clip in the chain) and toggleable sits
        // after clip. The semantics node keeps the 48dp layout bounds.
        Box(
            modifier = modifier
                .minimumInteractiveComponentSize()
                .size(StarveilSpacing.switchWidth, StarveilSpacing.switchHeight)
                .focusRing(StarveilSpacing.switchHeight / 2, StarveilColors.accent)
                .clip(StarveilSwitchShape)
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
                    color = trackColor,
                    cornerRadius = corner,
                )
            }
        }
        // C1: the shadow + ball live outside the ripple clip in a sibling
        // layer (same outer bounds), so the shadow's bottom (32.5dp) is drawn
        // whole and is not cut by the 32dp capsule.
        Canvas(modifier = Modifier.matchParentSize()) {
            val thumbCenter = Offset(centerX.toPx(), size.height / 2f)
            val thumbRadius = StarveilSpacing.switchThumbRadius.toPx()
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        shadow.copy(alpha = StarveilSpacing.switchShadowOuterAlpha * shadowAlpha),
                        shadow.copy(alpha = StarveilSpacing.switchShadowInnerAlpha * shadowAlpha),
                        Color.Transparent,
                    ),
                    center = Offset(thumbCenter.x, thumbCenter.y + StarveilSpacing.switchShadowOffset.toPx()),
                    radius = thumbRadius + StarveilSpacing.switchShadowSpread.toPx(),
                ),
                radius = thumbRadius + StarveilSpacing.switchShadowSpread.toPx(),
                center = Offset(thumbCenter.x, thumbCenter.y + StarveilSpacing.switchShadowOffset.toPx()),
            )
            drawCircle(
                color = ballColor,
                radius = thumbRadius,
                center = thumbCenter,
            )
        }
    }
}
