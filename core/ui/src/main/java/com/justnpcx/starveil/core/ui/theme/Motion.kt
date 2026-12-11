package com.justnpcx.starveil.core.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.Dp

/**
 * Motion spec — one source of truth for animation feel.
 *
 * The app has two kinds of motion and they are allowed different weights:
 *
 * - **State**: colour, alpha and the hero's own drawing move in 240–320ms,
 *   ease-out. A control that changes state must not move the layout under the
 *   reader's finger.
 * - **Selection and press**: the dock's pill, a segment's fill and a card's
 *   press may settle on a soft spring. These are small, local movements on
 *   shapes that do not own the page's geometry.
 *
 * The one decorative loop is the connection hero's halo, and it stops when the
 * system asks for reduced motion (see `rememberAnimationsEnabled`).
 */
object StarveilMotion {

    /** 260ms, ease-out: decisive without a snap. */
    private val STATE_EASING = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

    /**
     * A state transition, for whatever is being animated.
     *
     * [enabled] is the system's answer, not the component's: when the user has
     * asked for no motion, the duration is zero and the change lands as a cut.
     */
    fun <T> stateTransition(enabled: Boolean = true): TweenSpec<T> =
        if (enabled) tween(durationMillis = 260, easing = STATE_EASING) else tween(0)

    /** Press feedback: fast, and no spring. */
    fun <T> press(enabled: Boolean = true): TweenSpec<T> =
        if (enabled) tween(durationMillis = 120, easing = STATE_EASING) else tween(0)

    /**
     * A small, local settle: the dock's selection pill, a segment, a badge.
     *
     * Slightly under-damped so it lands with a touch of give. It is never used
     * on a size that carries layout.
     */
    val springSoft: SpringSpec<Float> = spring(
        dampingRatio = 0.78f,
        stiffness = 320f,
    )

    /** Quicker and a little livelier: press scale, icon pop, check marks. */
    val springSnappy: SpringSpec<Float> = spring(
        dampingRatio = 0.68f,
        stiffness = 560f,
    )

    /** [springSoft] for a size in dp: the dock's pill, a segment's fill. */
    val springSoftDp: SpringSpec<Dp> = spring(
        dampingRatio = 0.78f,
        stiffness = 320f,
    )

    /** Connecting rotation period (ms). */
    const val SPIN_PERIOD_MS = 1400

    /** How long the one-shot sweep after a successful connect takes. */
    const val CONNECT_SWEEP_MS = 720

    /** The halo's slow orbit. Long enough that it reads as breathing, not spinning. */
    const val HALO_PERIOD_MS = 24_000

    /** The connected hero's scale breath. */
    const val BREATH_PERIOD_MS = 7_000

    /** The ring's one-shot bloom after a successful connect. */
    const val BURST_MS = 900

    /** Scale while a control is pressed. */
    const val PRESSED_SCALE = 0.98f

    /** Scale the hero settles to under a finger. */
    const val CORE_PRESSED_SCALE = 0.97f
}
