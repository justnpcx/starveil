package com.justnpcx.starveil.core.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale
import kotlinx.coroutines.delay

/** §5.2: how far an appearing row travels. */
private val APPEAR_TRAVEL = StarveilSpacing.sm

/**
 * Remembers which rows have already made their entrance.
 *
 * Hoist this above the list. A LazyColumn disposes rows that scroll out of
 * view, so state kept inside a row would replay its entrance every time it
 * came back.
 */
@Composable
fun rememberAppearance(): MutableSet<Any> = remember { mutableSetOf() }

/**
 * §5.2: a list row fades and slides into place the first time it is shown, one
 * after another rather than all at once.
 *
 * [key] identifies the row; [seen] is the hoisted set from [rememberAppearance].
 * [index] is its position; the stagger is [Motion.staggerDelay] (capped at
 * 100ms so deep rows never wait).
 */
@Composable
fun AppearOnFirstShow(
    key: Any,
    index: Int,
    seen: MutableSet<Any>,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    // Recorded during composition on purpose: the first frame has to know
    // whether this row is new, or it would flash in before the entrance starts.
    val isNew = remember(key) { seen.add(key) }
    var shown by remember(key) { mutableStateOf(!isNew) }

    val animations = LocalAnimationsEnabled.current
    val motionScale = effectiveMotionScale()
    LaunchedEffect(key, animations) {
        if (isNew) {
            if (animations) {
                // M1: stagger = min(index × 25, 100) ms, scaled by the system
                // motion scale; reduced motion lands on the same frame.
                delay(Motion.duration(Motion.staggerDelay(index), motionScale).toLong())
            }
            shown = true
        }
    }

    val travelPx = with(LocalDensity.current) { APPEAR_TRAVEL.roundToPx() }

    AnimatedVisibility(
        visible = shown,
        enter = if (animations) {
            fadeIn(animationSpec = Motion.enter(Motion.short, motionScale)) +
                slideInVertically(
                    animationSpec = Motion.enter(Motion.short, motionScale),
                    initialOffsetY = { travelPx },
                )
        } else {
            EnterTransition.None
        },
        exit = if (animations) {
            fadeOut(animationSpec = Motion.exit(Motion.short, motionScale))
        } else {
            ExitTransition.None
        },
        modifier = modifier,
    ) {
        content()
    }
}
