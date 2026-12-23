package com.justnpcx.starveil.core.ui.theme

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import kotlin.math.roundToInt

/**
 * The one motion ruler (M1).
 *
 * Every animation in the app names a token here: durations, the three easing
 * curves, the two springs, the single loop period, the list stagger and the
 * press scales. Nothing outside this file writes a duration, an easing or a
 * spring. Reduced motion is applied here too: a system scale of zero turns
 * every token into a cut, a scale below one multiplies the duration and a
 * scale above one is capped at two.
 */
object Motion {
    /** 80ms — star press. */
    const val press = 80

    /** 100ms — ring accept scale. */
    const val accept = 100

    /** 120ms — press feedback, chip select, status word change ceiling. */
    const val micro = 120

    /** 150ms — tab weight/colour sync. */
    const val colorSync = 150

    /** 200ms — tab indicator, switch, menu/toast in, node name fade. */
    const val short = 200

    /** 300ms — secondary push, list placement, linked expansion, swipe collapse. */
    const val medium = 300

    /** 450ms — ring halo settle (the only use). */
    const val long = 450

    /** 1200ms — the one loop: connecting arc and power pulse. */
    const val loop = 1200

    /** Stagger: min(index × 25, 100) ms. */
    const val staggerStep = 25
    const val staggerCap = 100

    /** 100ms — the connected node name row's fade delay. */
    const val nameDelay = 100

    /** Scrim and fade-dim alpha tokens. */
    const val scrim = 0.32f
    const val fadeDim = 0.6f

    /** Press scales: tab, star, cancel star, ring, long-press row. */
    const val scaleTab = 0.92f
    const val scaleStar = 0.85f
    const val scaleUnstar = 0.9f
    const val scaleRing = 0.97f
    const val scaleLongPressRow = 0.98f

    /** The three curves. */
    val enterCurve = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val exitCurve = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    val standardCurve = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** Springs: star overshoot (~9.5%), swipe/back return. */
    val springStar: SpringSpec<Float> = spring(dampingRatio = 0.6f, stiffness = 500f)
    val springReturn: SpringSpec<Float> = spring(dampingRatio = 0.9f, stiffness = 450f)

    /** Exit duration is always enter × 0.7. */
    fun exitMs(enterMs: Int): Int = (enterMs * 0.7f).roundToInt()

    /** List stagger delay in milliseconds. */
    fun staggerDelay(index: Int): Int = minOf(index.coerceAtLeast(0) * staggerStep, staggerCap)

    /**
     * The effective duration scale from the system animator scale.
     *
     * Zero means no motion; a fraction scales the token; above one is capped
     * at two. Negative/NaN input is treated as no motion.
     */
    fun durationScale(raw: Float): Float = when {
        raw.isNaN() || raw <= 0f -> 0f
        raw < 1f -> raw
        raw > 1f -> raw.coerceAtMost(2f)
        else -> 1f
    }

    /** A token duration under the system scale. */
    fun duration(ms: Int, scale: Float = 1f): Int {
        val effective = durationScale(scale)
        if (effective <= 0f) return 0
        return (ms * effective).roundToInt()
    }

    /** Enter curve. */
    fun <T> enter(ms: Int, scale: Float = 1f, delayMs: Int = 0): TweenSpec<T> =
        tween(durationMillis = duration(ms, scale), delayMillis = delayMs, easing = enterCurve)

    /** Exit curve; the duration is the matching enter duration × 0.7. */
    fun <T> exit(enterMs: Int, scale: Float = 1f, delayMs: Int = 0): TweenSpec<T> =
        tween(durationMillis = duration(exitMs(enterMs), scale), delayMillis = delayMs, easing = exitCurve)

    /** Standard curve. */
    fun <T> standard(ms: Int, scale: Float = 1f, delayMs: Int = 0): TweenSpec<T> =
        tween(durationMillis = duration(ms, scale), delayMillis = delayMs, easing = standardCurve)

    /** The one linear curve, for the connecting loop. */
    fun <T> linear(ms: Int, scale: Float = 1f, delayMs: Int = 0): TweenSpec<T> =
        tween(durationMillis = duration(ms, scale), delayMillis = delayMs, easing = LinearEasing)

    /** A spring, or a cut when motion is off. */
    fun <T> springOrSnap(spec: SpringSpec<T>, scale: Float = 1f): AnimationSpec<T> =
        if (durationScale(scale) <= 0f) tween(0) else spec
}
