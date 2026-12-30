package com.justnpcx.starveil.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale
import com.justnpcx.starveil.core.ui.util.focusRing
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** M2-8: dwell after the entry animation finishes. */
internal const val SNACKBAR_DWELL_NORMAL_MS = 3_000L
internal const val SNACKBAR_DWELL_UNDO_MAX_MS = 5_000L

/**
 * The app's message bar, drawn from the host state rather than by Material's
 * stock SnackbarHost.
 *
 * Why not the stock one: on the nodes page it composed, it was handed the
 * message — showSnackbar blocked for its full four seconds, which only happens
 * when a message is on screen — and it drew nothing, while the identical
 * component in the shell drew its undo bar fine. Rather than keep guessing at
 * the animation inside Material's host, this one renders whatever the state
 * holds: if there is a message, there is a bar. It keeps the same state class,
 * so callers still call showSnackbar and still get the same timeout, action
 * and dismissal behaviour.
 *
 * M2-8: in on short+enter (translateY 16dp→0 + fade), out on 140+exit, and
 * dwell is counted from entry completion: 3s for normal messages and at most
 * 5s for undo-class ones. A new message replaces the old one immediately.
 */
@Composable
fun StarveilSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val current = hostState.currentSnackbarData
    val motionScale = effectiveMotionScale()
    val travelPx = with(LocalDensity.current) { StarveilSpacing.lg.toPx() }
    val alpha = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }
    var shown by remember { mutableStateOf<SnackbarData?>(null) }

    LaunchedEffect(current, motionScale) {
        if (current == null) {
            if (shown == null) return@LaunchedEffect
            if (motionScale > 0f) {
                coroutineScope {
                    launch { alpha.animateTo(0f, Motion.exit(Motion.short, motionScale)) }
                    launch {
                        offsetY.animateTo(
                            travelPx,
                            Motion.exit(Motion.short, motionScale),
                        )
                    }
                }
            } else {
                alpha.snapTo(0f)
                offsetY.snapTo(travelPx)
            }
            shown = null
            return@LaunchedEffect
        }
        val wasShowing = shown != null
        shown = current
        if (wasShowing) {
            alpha.snapTo(1f)
            offsetY.snapTo(0f)
        } else {
            alpha.snapTo(0f)
            offsetY.snapTo(travelPx)
            if (motionScale > 0f) {
                coroutineScope {
                    launch { alpha.animateTo(1f, Motion.enter(Motion.short, motionScale)) }
                    launch { offsetY.animateTo(0f, Motion.enter(Motion.short, motionScale)) }
                }
            } else {
                alpha.snapTo(1f)
                offsetY.snapTo(0f)
            }
        }
        // Dwell starts once the entry animation has completed. Indefinite is
        // the caller's contract — the host must not quietly turn it into 5s.
        val dwellMs = when (current.visuals.duration) {
            SnackbarDuration.Short -> SNACKBAR_DWELL_NORMAL_MS
            SnackbarDuration.Long -> SNACKBAR_DWELL_UNDO_MAX_MS
            SnackbarDuration.Indefinite -> null
        }
        if (dwellMs != null) {
            delay(dwellMs)
            if (hostState.currentSnackbarData === current) {
                current.dismiss()
            }
        }
    }

    val data = shown ?: return
    Box(
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite }
            .graphicsLayer {
                this.alpha = alpha.value
                translationY = offsetY.value
            }
            .padding(horizontal = StarveilSpacing.pageMargin, vertical = StarveilSpacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = StarveilShapes.snackbar,
            color = StarveilColors.ink,
            contentColor = StarveilColors.card,
            shadowElevation = StarveilSpacing.none,
        ) {
            Row(
                modifier = Modifier.padding(
                    horizontal = StarveilSpacing.lg,
                    vertical = StarveilSpacing.md,
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start,
            ) {
                Text(
                    text = data.visuals.message,
                    style = StarveilType.rowSub,
                    color = StarveilColors.card,
                    modifier = Modifier.weight(1f, fill = false),
                )
                val action = data.visuals.actionLabel
                if (action != null) {
                    Spacer(modifier = Modifier.width(StarveilSpacing.lg))
                    Box(
                        modifier = Modifier
                            .heightIn(min = StarveilSpacing.touchTarget)
                            .widthIn(min = StarveilSpacing.touchTarget)
                            .focusRing(StarveilSpacing.focusRingRadius, StarveilColors.accent)
                            // P2: ripple stays inside the snackbar shape.
                            .clip(StarveilShapes.snackbar)
                            .clickable(role = Role.Button) { data.performAction() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = action,
                            style = StarveilType.rowSub,
                            color = StarveilColors.card,
                        )
                    }
                }
            }
        }
    }
}
