package com.justnpcx.starveil.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.semantics
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** §5.2: how far an appearing row travels. */
private val APPEAR_TRAVEL = StarveilSpacing.sm

/** Test hook: true once the row's fade/translate has started becoming visible. */
internal val AppearVisibleKey = SemanticsPropertyKey<Boolean>("AppearVisible")
internal var SemanticsPropertyReceiver.appearVisible by AppearVisibleKey

/**
 * E-G2: the first-show stagger gate.
 *
 * The remembered set still carries which keys have appeared, and it is still
 * saved across navigation; the gate additionally records that the list's very
 * first composition has passed. Only rows composed on that first frame may
 * play the stagger. Rows composed later (scroll, filter, refresh, back) are
 * stamped into the set but never play.
 */
internal class AppearanceSet(
    gateOpen: Boolean = true,
    private val backing: MutableSet<Any> = mutableSetOf(),
) : MutableSet<Any> by backing {
    internal var gateOpen: Boolean = gateOpen

    fun claim(key: Any, play: Boolean): Boolean {
        val added = add(key)
        return added && play && gateOpen
    }

    fun closeGate() {
        gateOpen = false
    }
}

/**
 * Remembers which rows have already made their entrance.
 *
 * Hoist this above the list. A LazyColumn disposes rows that scroll out of
 * view, so state kept inside a row would replay its entrance every time it
 * came back.
 *
 * E-G2: the gate closes after the list's first frame (including a skeleton's
 * first frame, because this is called before any skeleton/content branch).
 */
@Composable
fun rememberAppearance(): MutableSet<Any> {
    // rememberSaveable: navigating away and back keeps the set and the closed
    // gate, so a list does not replay its first-show stagger on every tab
    // switch or back navigation.
    val saver = listSaver<AppearanceSet, String>(
        save = { set ->
            listOf(if (set.gateOpen) GATE_OPEN else GATE_CLOSED) +
                set.map { it.toString() }
        },
        restore = { saved ->
            AppearanceSet(
                gateOpen = saved.firstOrNull() != GATE_CLOSED,
                backing = saved.drop(1).toMutableSet(),
            )
        },
    )
    val state = rememberSaveable(saver = saver) { AppearanceSet() }
    LaunchedEffect(state) {
        if (state.gateOpen) {
            // Frame 1's composition/layout composes the visible rows; close
            // the gate at the start of the next frame, before frame 2 can
            // compose anything new.
            withFrameNanos { }
            state.closeGate()
        }
    }
    return state
}

private const val GATE_OPEN = "open"
private const val GATE_CLOSED = "closed"

/**
 * §5.2: a list row fades and slides into place the first time it is shown, one
 * after another rather than all at once.
 *
 * [key] identifies the row; [seen] is the hoisted set from [rememberAppearance].
 * [index] is its position; the stagger is [Motion.staggerDelay] (capped at
 * 100ms so deep rows never wait).
 *
 * E-G2: the row always reserves its full height — the entrance only animates
 * alpha and translation, so appearing never opens a 0dp gap and pushes the
 * rows below down.
 */
@Composable
fun AppearOnFirstShow(
    key: Any,
    index: Int,
    seen: MutableSet<Any>,
    modifier: Modifier = Modifier,
    /** False when the list arrived after a skeleton: skeleton → content does not replay. */
    play: Boolean = true,
    content: @Composable () -> Unit,
) {
    // Recorded during composition on purpose: the first frame has to know
    // whether this row is new, or it would flash in before the entrance starts.
    val animations = LocalAnimationsEnabled.current
    val isNew = remember(key) {
        val gateOpen = (seen as? AppearanceSet)?.gateOpen ?: true
        val added = seen.add(key)
        added && play && gateOpen
    }
    val motionScale = effectiveMotionScale()
    val travelPx = with(LocalDensity.current) { APPEAR_TRAVEL.roundToPx() }
    val alpha = remember(key) {
        Animatable(if (isNew && animations) 0f else 1f)
    }
    val offsetY = remember(key) {
        Animatable(if (isNew && animations) travelPx.toFloat() else 0f)
    }
    LaunchedEffect(key, animations) {
        if (isNew) {
            if (animations) {
                // M1: stagger = min(index × 25, 100) ms, scaled by the system
                // motion scale; reduced motion lands on the same frame.
                delay(Motion.duration(Motion.staggerDelay(index), motionScale).toLong())
                coroutineScope {
                    launch { alpha.animateTo(1f, Motion.enter(Motion.short, motionScale)) }
                    launch { offsetY.animateTo(0f, Motion.enter(Motion.short, motionScale)) }
                }
            } else {
                alpha.snapTo(1f)
                offsetY.snapTo(0f)
            }
        }
    }
    val visible by remember(key) { derivedStateOf { alpha.value > 0.01f } }
    Box(
        modifier = modifier
            .graphicsLayer {
                this.alpha = alpha.value
                translationY = offsetY.value
            }
            .semantics { appearVisible = visible },
    ) {
        content()
    }
}
