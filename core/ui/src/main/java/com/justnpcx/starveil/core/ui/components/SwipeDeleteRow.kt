package com.justnpcx.starveil.core.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import com.justnpcx.starveil.core.ui.R
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.SwipeDelete
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * G1: swipe-to-delete with a 1:1 reveal, a 72dp commit and a spring-return.
 *
 * The red zone sits behind the row; the row translates by the finger's travel
 * (1:1), so the revealed width is always the travel. Releasing past the
 * threshold collapses the row over [Motion.medium] and then calls [onDelete];
 * shorter travel springs back with [Motion.springReturn]. A diagonal steeper
 * than 30° is a scroll, not a delete, and the system back edge belongs to the
 * system. RTL mirrors both the direction and the red zone.
 */
@Composable
fun SwipeDeleteRow(
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    deleteLabel: String = stringResource(R.string.core_delete),
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val motionScale = effectiveMotionScale()
    val scope = rememberCoroutineScope()
    // Dark tables use a pastel error ink, so the red zone's label uses the dark
    // card ink there (>=4.5:1) and white in the light table.
    val zoneInk = if (StarveilColors.isDark) StarveilColors.card else StarveilColors.onAccent
    val latestDelete by rememberUpdatedState(onDelete)

    var offsetX by remember { mutableFloatStateOf(0f) }
    var collapse by remember { mutableFloatStateOf(1f) }
    var collapsing by remember { mutableStateOf(false) }
    var reboundJob by remember { mutableStateOf<Job?>(null) }

    suspend fun settleBack() {
        if (motionScale <= 0f) {
            offsetX = 0f
            return
        }
        animate(
            initialValue = offsetX,
            targetValue = 0f,
            animationSpec = Motion.springOrSnap(Motion.springReturn, motionScale),
        ) { value, _ -> offsetX = value }
    }

    LaunchedEffect(collapsing, motionScale) {
        if (!collapsing) return@LaunchedEffect
        if (motionScale > 0f) {
            animate(
                initialValue = 1f,
                targetValue = 0f,
                animationSpec = Motion.standard(Motion.medium, motionScale),
            ) { value, _ -> collapse = value }
        } else {
            collapse = 0f
        }
        latestDelete()
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val height = (placeable.height * collapse).roundToInt().coerceAtLeast(0)
                layout(placeable.width, height) { placeable.place(0, 0) }
            },
    ) {
        if (offsetX != 0f || collapsing) {
            Box(
                modifier = Modifier.matchParentSize().background(StarveilColors.err),
                contentAlignment = if (isRtl) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = StarveilSpacing.lg),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
                ) {
                    Icon(
                        imageVector = StarveilIcons.Delete,
                        contentDescription = null,
                        tint = zoneInk,
                        modifier = Modifier.size(StarveilSpacing.stateIconSize),
                    )
                    Text(
                        text = deleteLabel,
                        style = StarveilType.rowSub,
                        color = zoneInk,
                        maxLines = 1,
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .graphicsLayer { translationX = offsetX }
                .pointerInput(enabled, isRtl, motionScale) {
                    if (!enabled) return@pointerInput
                    val pxPerDp = density.density
                    var startXDp = 0f
                    var widthDp = 0f
                    var startY = 0f
                    var totalDx = 0f
                    var blocked = false
                    var cancelled = false
                    var dragging = false
                    detectHorizontalDragGestures(
                        onDragStart = { position ->
                            if (collapsing) return@detectHorizontalDragGestures
                            reboundJob?.cancel()
                            startXDp = position.x / pxPerDp
                            widthDp = size.width / pxPerDp
                            startY = position.y
                            totalDx = 0f
                            blocked = SwipeDelete.isSystemBackEdge(startXDp, widthDp, isRtl)
                            cancelled = false
                            dragging = true
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            if (!dragging || blocked || collapsing) {
                                return@detectHorizontalDragGestures
                            }
                            totalDx += dragAmount
                            val totalDy = change.position.y - startY
                            if (!SwipeDelete.isHorizontalEnough(totalDx, totalDy)) {
                                cancelled = true
                                reboundJob?.cancel()
                                reboundJob = scope.launch { settleBack() }
                                return@detectHorizontalDragGestures
                            }
                            if (!SwipeDelete.isDeleteDirection(totalDx, isRtl)) return@detectHorizontalDragGestures
                            change.consume()
                            offsetX = if (isRtl) {
                                totalDx.coerceIn(0f, size.width.toFloat())
                            } else {
                                totalDx.coerceIn(-size.width.toFloat(), 0f)
                            }
                        },
                        onDragEnd = {
                            dragging = false
                            if (blocked || cancelled) {
                                reboundJob = scope.launch { settleBack() }
                            } else if (SwipeDelete.crossesThreshold(offsetX / pxPerDp)) {
                                collapsing = true
                            } else {
                                reboundJob = scope.launch { settleBack() }
                            }
                        },
                        onDragCancel = {
                            dragging = false
                            reboundJob = scope.launch { settleBack() }
                        },
                    )
                },
        ) {
            content()
        }
    }
}
