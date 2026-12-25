package com.justnpcx.starveil.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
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

/** One collapsing ghost row: the deleted row's content frozen at its bounds. */
internal data class GhostEntry(
    val token: Long,
    val topPx: Int,
    val heightPx: Int,
    val content: @Composable () -> Unit,
)

/**
 * E-G3: screen-owned ghost row state.
 *
 * The ghost lives with the screen (remember, not saveable): switching pages or
 * recycling the screen drops it immediately while the ViewModel's delete keeps
 * going. Showing a new ghost replaces the old one immediately (double delete).
 */
@Stable
class SwipeDeleteGhostState {
    internal var ghost by mutableStateOf<GhostEntry?>(null)
        private set
    private var nextToken by mutableLongStateOf(0L)

    internal fun show(entry: GhostEntry) {
        nextToken += 1
        ghost = entry.copy(token = nextToken)
    }

    /** Page switch / recycle: the ghost is removed; the delete is not rolled back. */
    fun clear() {
        ghost = null
    }
}

@Composable
fun rememberSwipeDeleteGhost(): SwipeDeleteGhostState = remember { SwipeDeleteGhostState() }

/**
 * E-G3: where a deleted row's ghost plays its 300ms collapse.
 *
 * Place this over the list area (a full-size overlay inside the page's root
 * Box). It reads the row's root-relative top captured at release time and
 * renders the snapshot content collapsing to zero height over Motion.medium.
 */
@Composable
fun SwipeDeleteGhostHost(
    state: SwipeDeleteGhostState,
    modifier: Modifier = Modifier,
) {
    var hostTopPx by remember { mutableStateOf(0f) }
    DisposableEffect(state) {
        onDispose { state.clear() }
    }
    Box(
        modifier = modifier
            .onGloballyPositioned { hostTopPx = it.positionInRoot().y },
    ) {
        val ghost = state.ghost ?: return@Box
        val motionScale = effectiveMotionScale()
        val collapse = remember(ghost.token) { Animatable(1f) }
        LaunchedEffect(ghost.token, motionScale) {
            if (motionScale > 0f) {
                collapse.animateTo(0f, Motion.standard(Motion.medium, motionScale))
            } else {
                collapse.snapTo(0f)
            }
            if (state.ghost?.token == ghost.token) state.clear()
        }
        val density = LocalDensity.current
        val top = (ghost.topPx - hostTopPx).roundToInt().coerceAtLeast(0)
        val heightPx = (ghost.heightPx * collapse.value).roundToInt().coerceAtLeast(0)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(0, top) }
                .height(with(density) { heightPx.toDp() })
                .clipToBounds()
                .pointerInput(ghost.token) {
                    // Inert while collapsing: taps do not reach the list below.
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Initial).changes.forEach {
                                it.consume()
                            }
                        }
                    }
                },
        ) {
            Box(
                modifier = Modifier.requiredHeight(with(density) { ghost.heightPx.toDp() }),
            ) {
                ghost.content()
            }
        }
    }
}

/**
 * G1: swipe-to-delete with a 1:1 reveal, a 72dp commit and a spring-return.
 *
 * The red zone sits behind the row; the row translates by the finger's travel
 * (1:1), so the revealed width is always the travel. Releasing past the
 * threshold triggers [onDelete] immediately (E-G3) while the row stays
 * collapsed with no rebound; a ghost row plays the 300ms collapse in
 * [SwipeDeleteGhostHost]. Shorter travel springs back with
 * [Motion.springReturn]. A diagonal steeper than 30° is a scroll, not a delete,
 * and the system back edge belongs to the system. RTL mirrors both the
 * direction and the red zone.
 */
@Composable
fun SwipeDeleteRow(
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    deleteLabel: String = stringResource(R.string.core_delete),
    /** E-G3: screen-level host state for the collapsing ghost row. */
    ghost: SwipeDeleteGhostState? = null,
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
    val latestGhost by rememberUpdatedState(ghost)

    var offsetX by remember { mutableFloatStateOf(0f) }
    var deleting by remember { mutableStateOf(false) }
    var reboundJob by remember { mutableStateOf<Job?>(null) }
    var rowTopPx by remember { mutableIntStateOf(0) }
    var rowHeightPx by remember { mutableIntStateOf(0) }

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

    fun triggerDelete() {
        if (deleting) return
        deleting = true
        // Snapshot the row's content/bounds before the list removes it; the
        // delete itself (snapshot read + hard delete + undo entry) starts now.
        latestGhost?.show(
            GhostEntry(
                token = 0L,
                topPx = rowTopPx,
                heightPx = rowHeightPx,
                content = content,
            ),
        )
        latestDelete()
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                if (!deleting) {
                    rowTopPx = coords.positionInRoot().y.roundToInt()
                    rowHeightPx = coords.size.height
                }
            }
            .clipToBounds()
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                // Collapsed means height 0 and no rebound while the async
                // snapshot read finishes; the ghost is what the eye sees.
                val height = if (deleting) 0 else placeable.height
                layout(placeable.width, height) { placeable.place(0, 0) }
            },
    ) {
        if (offsetX != 0f && !deleting) {
            Box(
                modifier = Modifier.matchParentSize().background(StarveilColors.err).testTag("swipe-delete-zone"),
                // B3: the revealed side is always the layout's end side — right
                // in LTR (row slides left) and left in RTL (row slides right).
                // CenterStart flipped to the covered side in RTL.
                contentAlignment = Alignment.CenterEnd,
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
                        modifier = Modifier.size(StarveilSpacing.stateIconSize).testTag("swipe-delete-icon"),
                    )
                    Text(
                        text = deleteLabel,
                        style = StarveilType.rowSub,
                        color = zoneInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("swipe-delete-label"),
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
                            if (deleting) return@detectHorizontalDragGestures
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
                            if (!dragging || blocked || deleting) {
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
                                triggerDelete()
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
