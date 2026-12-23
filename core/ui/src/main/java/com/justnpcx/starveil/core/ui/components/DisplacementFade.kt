package com.justnpcx.starveil.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale
import kotlin.math.abs

/**
 * M2-4: a row displaced by more than three places fades to [Motion.fadeDim]
 * during its placement and settles back to full ink on arrival. Rows that
 * move a shorter distance keep their normal placement without a dim.
 */
@Composable
fun rememberDisplacementAlpha(key: Any, index: Int): Float {
    val motionScale = effectiveMotionScale()
    val alpha = remember { Animatable(1f) }
    val previous = remember(key) { mutableStateOf(index) }
    LaunchedEffect(key, index, motionScale) {
        val delta = abs(index - previous.value)
        previous.value = index
        if (delta > 3 && motionScale > 0f) {
            alpha.animateTo(Motion.fadeDim, Motion.standard(Motion.medium, motionScale))
            alpha.animateTo(1f, Motion.enter(Motion.short, motionScale))
        } else {
            alpha.snapTo(1f)
        }
    }
    return alpha.value
}
