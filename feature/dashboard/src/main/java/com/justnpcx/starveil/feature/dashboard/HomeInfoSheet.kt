package com.justnpcx.starveil.feature.dashboard

import android.view.ViewTreeObserver
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.runtime.SideEffect
import com.justnpcx.starveil.core.model.LatencyGrade
import com.justnpcx.starveil.core.model.NodeHealth
import com.justnpcx.starveil.core.model.SubscriptionUserInfo
import com.justnpcx.starveil.core.model.displayName
import com.justnpcx.starveil.core.model.isReliable
import com.justnpcx.starveil.core.model.latencyGrade
import com.justnpcx.starveil.core.ui.components.ChevronDirection
import com.justnpcx.starveil.core.ui.components.InlineChevron
import com.justnpcx.starveil.core.ui.components.LocalOverlayState
import com.justnpcx.starveil.core.ui.components.MiddleEllipsisText
import com.justnpcx.starveil.core.ui.components.StarveilLatencyPill
import com.justnpcx.starveil.core.ui.components.markOpenWhile
import com.justnpcx.starveil.core.ui.components.StarveilSkeletonBlock
import com.justnpcx.starveil.core.ui.components.StarveilSpinner
import com.justnpcx.starveil.core.ui.components.latencyColor
import com.justnpcx.starveil.core.ui.components.rememberSkeletonAlpha
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale
import com.justnpcx.starveil.core.ui.util.formatBytes
import com.justnpcx.starveil.core.ui.util.formatRateParts
import com.justnpcx.starveil.core.ui.util.RateParts
import com.justnpcx.starveil.core.ui.util.focusRing
import kotlin.math.abs

/** Exit readings older than this are called out as stale; a fresh one is not narrated. */
private const val EXIT_FRESH_MS = 60_000L

/** The quota shape of a subscription header. */
internal enum class SubscriptionQuota { UNLIMITED, LIMITED, NONE }

/** The expiry shape of a subscription header: never, a date, or not provided. */
internal enum class SubscriptionExpiry { NEVER, DATE, NOT_PROVIDED }

/**
 * What the info layer's subscription group knows, decided once and testable
 * without a Composable. `total = 0` is unlimited; a missing `total` is no
 * quota header; a missing `expire` is NOT_PROVIDED and must never be shown as
 * "no expiry".
 */
internal data class SubscriptionSummary(
    val quota: SubscriptionQuota,
    val remainingBytes: Long?,
    val progress: Float?,
    val daysLeft: Long?,
    val expired: Boolean,
    val expiry: SubscriptionExpiry,
    val todayUsed: Long?,
)

internal fun subscriptionSummary(
    usage: SubscriptionUserInfo?,
    todayUsed: Long?,
    nowEpochSeconds: Long,
): SubscriptionSummary {
    val total = usage?.totalBytes
    val quota = when {
        total == null -> SubscriptionQuota.NONE
        total <= 0L -> SubscriptionQuota.UNLIMITED
        else -> SubscriptionQuota.LIMITED
    }
    val remaining = if (quota == SubscriptionQuota.LIMITED && total != null) {
        (total - (usage?.usedBytes ?: 0L)).coerceAtLeast(0L)
    } else {
        null
    }
    val progress = if (quota == SubscriptionQuota.LIMITED && total != null && remaining != null) {
        (remaining.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    } else {
        null
    }
    val expireSeconds = usage?.expireEpochSeconds
    val expiry = when {
        usage == null -> SubscriptionExpiry.NOT_PROVIDED
        usage.expireNever -> SubscriptionExpiry.NEVER
        expireSeconds != null && expireSeconds > 0L -> SubscriptionExpiry.DATE
        else -> SubscriptionExpiry.NOT_PROVIDED
    }
    val days = if (expiry == SubscriptionExpiry.DATE) {
        usage?.daysLeft(nowEpochSeconds)
    } else {
        null
    }
    return SubscriptionSummary(
        quota = quota,
        remainingBytes = remaining,
        progress = progress,
        daysLeft = days,
        expired = expiry == SubscriptionExpiry.DATE && days == null,
        expiry = expiry,
        todayUsed = todayUsed,
    )
}

/**
 * Z12 §4: the half sheet that slides up over Home.
 *
 * A Dialog-backed full-window overlay rather than Material's ModalBottomSheet
 * so the backdrop, the 28dp top corners, the 92% raised surface, the drag-to-
 * dismiss and the reduced-motion entrance are all under our own tokens. The
 * content is a column of four groups: current node, rates, subscription and
 * recent nodes; nothing here uses a brand colour.
 */
@Composable
internal fun HomeInfoSheet(
    visible: Boolean,
    state: DashboardUiState,
    connected: Boolean,
    nowMs: Long,
    onDismiss: () -> Unit,
    onSelectRecent: (Long) -> Unit,
    onRefresh: () -> Unit,
    onCopyIp: (String) -> Unit,
) {
    // The dock's words would ghost through the sheet's 92% surface, so they
    // stop drawing while the layer is up. The bar keeps its height.
    LocalOverlayState.current.markOpenWhile(visible)
    if (!visible) return
    val motionScale = effectiveMotionScale()
    val animations = motionScale > 0f
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        // The scrim is ours; the platform dialog's own dim would double it.
        val view = LocalView.current
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)
        }
        var entered by remember { mutableStateOf(!animations) }
        LaunchedEffect(Unit) { entered = true }
        AnimatedVisibility(
            visible = entered,
            enter = if (animations) {
                slideInVertically(Motion.enter(Motion.medium, motionScale)) { it } +
                    fadeIn(Motion.enter(Motion.short, motionScale))
            } else {
                EnterTransition.None
            },
            exit = ExitTransition.None,
            modifier = Modifier.fillMaxSize(),
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val maxSheetHeight = maxHeight * StarveilSpacing.sheetMaxHeightFraction
                val scrollState = rememberScrollState()
                val dismissPx = with(LocalDensity.current) {
                    StarveilSpacing.sheetDismissDrag.toPx()
                }
                val sheetFocus = remember { FocusRequester() }
                val scrimFocus = remember { FocusRequester() }
                var sheetTopPx by remember { mutableStateOf(0f) }
                // The controls a D-pad can land on: the exit row (copy IP),
                // the subscription refresh action, and the recent node rows.
                val manual = state.subscriptionGroupId == null
                val hasSheetFocusable = !state.initialLoading && (
                    (!manual && connected && state.exit != null) ||
                        (
                            state.subscriptionName != null &&
                                state.subscriptionRefreshable &&
                                !state.subscriptionRefreshing
                            ) ||
                        state.recentNodes.isNotEmpty()
                    )
                // Initial focus goes to the sheet's first focusable control;
                // when the sheet has none (loading skeleton) it falls to the
                // scrim, so the dialog is never without a focus target. The
                // request is retried once the dialog window actually gains
                // focus (a request before that is dropped by the platform).
                val sheetFocusableNow by rememberUpdatedState(hasSheetFocusable)
                DisposableEffect(view) {
                    fun applyInitialFocus() {
                        runCatching {
                            if (sheetFocusableNow) {
                                sheetFocus.requestFocus()
                            } else {
                                scrimFocus.requestFocus()
                            }
                        }
                    }
                    // The platform drops a focus request made before the dialog
                    // window has focus, so retry when the window gains it.
                    val listener = ViewTreeObserver.OnWindowFocusChangeListener { focused ->
                        if (focused) view.post { applyInitialFocus() }
                    }
                    view.viewTreeObserver.addOnWindowFocusChangeListener(listener)
                    view.post { applyInitialFocus() }
                    onDispose { view.viewTreeObserver.removeOnWindowFocusChangeListener(listener) }
                }
                // The sheet is composed before the scrim so D-pad focus enters
                // the sheet's first control; the scrim is drawn behind with
                // zIndex(-1) and therefore sits last in the focus order.
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .onGloballyPositioned { sheetTopPx = it.positionInParent().y }
                        .focusRequester(sheetFocus)
                        .focusGroup()
                        .heightIn(max = maxSheetHeight)
                        .clip(StarveilShapes.sheet)
                        .background(
                            StarveilColors.raised.copy(alpha = StarveilSpacing.sheetBackgroundAlpha),
                        )
                        .pointerInput(dismissPx, scrollState) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                var dragging = false
                                var total = 0f
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    val dy = change.positionChange().y
                                    if (!dragging && abs(dy) > viewConfiguration.touchSlop) {
                                        dragging = true
                                    }
                                    if (dragging) {
                                        total += dy
                                        if (total > 0f && scrollState.value == 0) {
                                            change.consume()
                                        }
                                    }
                                }
                                if (total > dismissPx) onDismiss()
                            }
                        }
                        .verticalScroll(scrollState)
                        .navigationBarsPadding()
                        .padding(horizontal = StarveilSpacing.xl)
                        .padding(
                            top = StarveilSpacing.md,
                            bottom = StarveilSpacing.sheetBottomInset,
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .width(StarveilSpacing.sheetHandleWidth)
                            .height(StarveilSpacing.sheetHandleHeight)
                            .clip(StarveilShapes.chip)
                            .background(StarveilColors.line),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.lg))
                    if (state.initialLoading) {
                        InfoSkeleton()
                    } else {
                        HomeInfoContent(
                            state = state,
                            connected = connected,
                            nowMs = nowMs,
                            onSelectRecent = onSelectRecent,
                            onDismiss = onDismiss,
                            onRefresh = onRefresh,
                            onCopyIp = onCopyIp,
                            trailingFocus = scrimFocus,
                        )
                    }
                }
                val scrimInteraction = remember { MutableInteractionSource() }
                val closeLabel = stringResource(R.string.dashboard_info_close)
                var scrimFocused by remember { mutableStateOf(false) }
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .zIndex(-1f)
                        .focusRequester(scrimFocus),
                ) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                StarveilColors.shadowTint.copy(alpha = StarveilSpacing.sheetScrimAlpha),
                            )
                            .onFocusChanged { scrimFocused = it.isFocused }
                            .clickable(
                                interactionSource = scrimInteraction,
                                indication = null,
                                role = Role.Button,
                                onClick = onDismiss,
                            )
                            .semantics {
                                contentDescription = closeLabel
                                traversalIndex = 1f
                            }
                            .testTag("home-info-scrim"),
                    )
                }
                // The ring follows the scrim's visible area above the sheet,
                // so its bottom edge is never covered by the sheet surface.
                if (scrimFocused && sheetTopPx > 0f) {
                    val visibleHeight = with(LocalDensity.current) { sheetTopPx.toDp() }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth()
                            .height(visibleHeight)
                            .focusRing(
                                true,
                                StarveilSpacing.focusRingRadius,
                                StarveilColors.accent,
                            )
                            .testTag("home-info-scrim-ring"),
                    )
                }
            }
        }
    }
}

/** The sheet's four groups, in the order §4.2 fixes. */
@Composable
internal fun HomeInfoContent(
    state: DashboardUiState,
    connected: Boolean,
    nowMs: Long,
    onSelectRecent: (Long) -> Unit,
    onRefresh: () -> Unit,
    onCopyIp: (String) -> Unit,
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit = {},
    trailingFocus: FocusRequester? = null,
) {
    val hasRecent = state.recentNodes.isNotEmpty()
    val manual = state.subscriptionGroupId == null
    val refreshable = state.subscriptionName != null &&
        state.subscriptionRefreshable &&
        !state.subscriptionRefreshing
    val exitFocusable = !manual && connected && state.exit != null
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.Start,
    ) {
        NodeInfoGroup(
            state = state,
            connected = connected,
            nowMs = nowMs,
            onCopyIp = onCopyIp,
            trailingFocus = if (!hasRecent && !refreshable && exitFocusable) trailingFocus else null,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.sheetGroupGap))
        RateInfoRow(
            downlinkRate = state.stats.downlinkRate,
            uplinkRate = state.stats.uplinkRate,
            connected = connected,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.sheetGroupGap))
        SubscriptionInfoGroup(
            state = state,
            nowMs = nowMs,
            onRefresh = onRefresh,
            trailingFocus = if (!hasRecent && refreshable) trailingFocus else null,
        )
        if (hasRecent) {
            Spacer(modifier = Modifier.height(StarveilSpacing.sheetGroupGap))
            HistoryInfoGroup(
                nodes = state.recentNodes,
                onSelectRecent = onSelectRecent,
                onDismiss = onDismiss,
                trailingFocus = trailingFocus,
            )
        }
    }
}

@Composable
private fun NodeInfoGroup(
    state: DashboardUiState,
    connected: Boolean,
    nowMs: Long,
    onCopyIp: (String) -> Unit,
    trailingFocus: FocusRequester? = null,
) {
    val rawName = state.selectedNodeName
    val nodeName = if (rawName == null) {
        stringResource(R.string.dashboard_no_node)
    } else {
        // The country is written out in the subline, so the flag emoji is
        // dropped here: every glyph in this layer is neutral.
        splitNodeFlag(rawName).second
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiddleEllipsisText(
            text = nodeName,
            style = StarveilType.dialogTitle,
            color = StarveilColors.ink,
            modifier = Modifier.weight(1f),
            ellipsis = { value, keep -> nodeNameMiddleEllipsis(value, keep) },
        )
        Spacer(modifier = Modifier.width(StarveilSpacing.sm))
        LatencyReadingPill(health = state.health)
    }
    Spacer(modifier = Modifier.height(StarveilSpacing.sheetSublineGap))
    val manual = state.subscriptionGroupId == null
    val exit = state.exit
    val stale = exit != null && (nowMs - exit.atEpochMs) >= EXIT_FRESH_MS
    when {
        manual -> Text(
            text = stringResource(R.string.dashboard_sub_source_manual),
            style = StarveilType.rowSub,
            color = StarveilColors.ink2,
        )
        !connected -> Text(
            text = stringResource(R.string.dashboard_node_unconnected),
            style = StarveilType.rowSub,
            color = StarveilColors.ink2,
        )
        state.exitProbeFailed && exit == null -> Text(
            text = stringResource(R.string.dashboard_node_exit_failed),
            style = StarveilType.rowSub,
            color = StarveilColors.warn,
        )
        exit == null -> Text(
            text = stringResource(R.string.dashboard_node_probing),
            style = StarveilType.rowSub,
            color = StarveilColors.ink2,
        )
        else -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRing(StarveilSpacing.focusRingRadius, StarveilColors.accent)
                    .then(
                        if (trailingFocus != null) {
                            Modifier.focusProperties {
                                down = trailingFocus
                                next = trailingFocus
                            }
                        } else {
                            Modifier
                        },
                    )
                    .clickable(role = Role.Button) { onCopyIp(exit.address) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val country = state.exitCountry?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
                if (country != null) {
                    Text(
                        text = country,
                        style = StarveilType.mono,
                        color = StarveilColors.ink2,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = " · ",
                        style = StarveilType.mono,
                        color = StarveilColors.ink2,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                AdaptiveExitAddress(
                    address = exit.address,
                    modifier = Modifier.weight(1f),
                )
            }
            val warning = when {
                state.exitProbeFailed -> stringResource(R.string.dashboard_node_exit_failed)
                stale -> stringResource(R.string.dashboard_exit_stale)
                else -> null
            }
            if (warning != null) {
                Spacer(modifier = Modifier.height(StarveilSpacing.sheetSublineGap))
                Text(
                    text = warning,
                    style = StarveilType.rowSub,
                    color = StarveilColors.warn,
                )
            }
        }
    }
}

@Composable
private fun LatencyReadingPill(health: NodeHealth?) {
    val ms = health?.emaMs
    // Z13 §9.2: only a real timeout wears red; an unmeasured reading is a
    // neutral dash on no bed.
    val timedOut = ms == null && health?.latest?.reachable == false
    val unknown = ms == null && !timedOut
    val tone = when {
        ms != null -> latencyColor(latencyGrade(ms, health?.isReliable() ?: true))
        timedOut -> StarveilColors.err
        else -> StarveilColors.ink2
    }
    StarveilLatencyPill(
        label = ms?.let { stringResource(R.string.dashboard_recent_health, it) }
            ?: if (timedOut) {
                stringResource(R.string.dashboard_latency_timeout)
            } else {
                stringResource(R.string.dashboard_latency_unknown)
            },
        tone = tone,
        width = StarveilSpacing.pillWidth,
        tinted = true,
        failure = timedOut,
        unknown = unknown,
    )
}

/**
 * The exit address: 13.5sp down to the 12.5sp floor, then a middle ellipsis
 * that keeps both head and tail. Never wraps, never tail-clips.
 */
@Composable
private fun AdaptiveExitAddress(
    address: String,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val maxWidthPx = constraints.maxWidth
        val style13 = StarveilType.mono
        val style12 = StarveilType.mono
        val (shown, style) = remember(address, maxWidthPx, density.fontScale) {
            if (!constraints.hasBoundedWidth || maxWidthPx <= 0) {
                address to style13
            } else {
                val width13 = measurer.measure(
                    address,
                    style13,
                    maxLines = 1,
                    softWrap = false,
                ).size.width
                if (width13 <= maxWidthPx) {
                    address to style13
                } else {
                    val width12 = measurer.measure(
                        address,
                        style12,
                        maxLines = 1,
                        softWrap = false,
                    ).size.width
                    if (width12 <= maxWidthPx) {
                        address to style12
                    } else {
                        val count = address.codePointCount(0, address.length)
                        var result = "…"
                        for (keep in count downTo 2) {
                            val candidate = middleEllipsis(address, keep)
                            val width = measurer.measure(
                                candidate,
                                style12,
                                maxLines = 1,
                                softWrap = false,
                            ).size.width
                            if (width <= maxWidthPx) {
                                result = candidate
                                break
                            }
                        }
                        result to style12
                    }
                }
            }
        }
        Text(
            text = shown,
            style = style,
            color = StarveilColors.ink,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            modifier = Modifier.tileLineHeight(style),
        )
    }
}

@Composable
private fun RateInfoRow(
    downlinkRate: Long,
    uplinkRate: Long,
    connected: Boolean,
) {
    val down = formatRateParts(if (connected) downlinkRate else 0L)
    val up = formatRateParts(if (connected) uplinkRate else 0L)
    Row(modifier = Modifier.fillMaxWidth()) {
        RateSlot(
            direction = ChevronDirection.Down,
            parts = down,
            modifier = Modifier.weight(1f),
        )
        RateSlot(
            direction = ChevronDirection.Up,
            parts = up,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun RateSlot(
    direction: ChevronDirection,
    parts: RateParts,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InlineChevron(
            size = StarveilSpacing.chevronInline,
            direction = direction,
            tint = StarveilColors.ink2,
            textSize = StarveilType.mono.fontSize,
            modifier = Modifier.alignByBaseline(),
        )
        Spacer(modifier = Modifier.width(StarveilSpacing.xs))
        Text(
            text = "${parts.value} ${parts.unit}",
            style = StarveilType.mono,
            color = StarveilColors.ink,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.alignByBaseline(),
        )
    }
}

@Composable
private fun SubscriptionInfoGroup(
    state: DashboardUiState,
    nowMs: Long,
    onRefresh: () -> Unit,
    trailingFocus: FocusRequester? = null,
) {
    val hasSubscription = state.subscriptionName != null
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.dashboard_sub_usage_title),
                style = StarveilType.groupLabel,
                color = StarveilColors.ink2,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (hasSubscription) {
                val refreshedAt = state.subscriptionRefreshedAt
                val stamp = if (refreshedAt != null && refreshedAt > 0L) {
                    stringResource(
                        R.string.dashboard_sub_updated_at,
                        formatUpdatedAt(refreshedAt),
                    )
                } else {
                    stringResource(R.string.dashboard_sub_never_refreshed)
                }
                Text(
                    text = stamp,
                    style = StarveilType.mono,
                    color = StarveilColors.ink2,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.width(StarveilSpacing.xs))
                RefreshAction(
                    enabled = state.subscriptionRefreshable && !state.subscriptionRefreshing,
                    refreshing = state.subscriptionRefreshing,
                    onRefresh = onRefresh,
                    trailingFocus = trailingFocus,
                )
            }
        }
        if (!hasSubscription) {
            Spacer(modifier = Modifier.height(StarveilSpacing.sheetSublineGap))
            Text(
                text = stringResource(R.string.dashboard_sub_not_added),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
            )
            return@Column
        }
        val summary = remember(
            state.subscriptionUsage,
            state.todayUsedBytes,
            nowMs,
        ) {
            subscriptionSummary(
                usage = state.subscriptionUsage,
                todayUsed = state.todayUsedBytes,
                nowEpochSeconds = nowMs / 1_000L,
            )
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.sheetSublineGap))
        when (summary.quota) {
            SubscriptionQuota.UNLIMITED -> {
                if (summary.expiry == SubscriptionExpiry.NEVER) {
                    Text(
                        text = stringResource(R.string.dashboard_sub_unlimited_never),
                        style = StarveilType.rowTitle,
                        color = StarveilColors.ink,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.dashboard_sub_unlimited),
                        style = StarveilType.rowTitle,
                        color = StarveilColors.ink,
                    )
                    ExpiryLine(summary)
                }
            }
            SubscriptionQuota.LIMITED -> {
                Text(
                    text = stringResource(
                        R.string.dashboard_sub_remaining_value,
                        formatBytes(summary.remainingBytes ?: 0L),
                    ),
                    style = StarveilType.rowTitle,
                    color = StarveilColors.ink,
                )
                ExpiryLine(summary)
                summary.progress?.let { ProgressLine(it) }
            }
            SubscriptionQuota.NONE -> {
                val used = summary.todayUsed?.let { formatBytes(it) }
                    ?: stringResource(R.string.dashboard_latency_unknown)
                Text(
                    text = stringResource(R.string.dashboard_sub_today_used, used),
                    style = StarveilType.rowTitle,
                    color = StarveilColors.ink,
                )
                if (state.subscriptionUsage != null) {
                    ExpiryLine(summary)
                }
            }
        }
    }
}

@Composable
private fun ExpiryLine(summary: SubscriptionSummary) {
    val text = when (summary.expiry) {
        SubscriptionExpiry.NEVER -> stringResource(R.string.dashboard_sub_expire_never)
        SubscriptionExpiry.DATE -> if (summary.expired) {
            stringResource(R.string.dashboard_sub_expired)
        } else {
            stringResource(R.string.dashboard_sub_days_left, (summary.daysLeft ?: 0L).toInt())
        }
        SubscriptionExpiry.NOT_PROVIDED ->
            stringResource(R.string.dashboard_sub_expire_not_provided)
    }
    Spacer(modifier = Modifier.height(StarveilSpacing.sheetSublineGap))
    Text(
        text = text,
        style = StarveilType.rowSub,
        color = StarveilColors.ink2,
    )
}

@Composable
private fun ProgressLine(fraction: Float) {
    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(StarveilSpacing.sheetProgressHeight)
            .clip(StarveilShapes.chip)
            .background(StarveilColors.line),
    ) {
        if (fraction > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .background(StarveilColors.ink),
            )
        }
    }
}

@Composable
private fun RefreshAction(
    enabled: Boolean,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    trailingFocus: FocusRequester? = null,
) {
    val description = stringResource(R.string.dashboard_sub_refresh)
    Box(
        modifier = Modifier
            .size(StarveilSpacing.sheetRefreshTouch)
            .clip(CircleShape)
            .focusRing(StarveilSpacing.focusRingRadiusPill, StarveilColors.accent)
            .then(
                if (trailingFocus != null) {
                    Modifier.focusProperties {
                        down = trailingFocus
                        next = trailingFocus
                    }
                } else {
                    Modifier
                },
            )
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onRefresh,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (refreshing) {
            StarveilSpinner(
                modifier = Modifier.size(StarveilSpacing.sheetRefreshGlyph),
                color = StarveilColors.ink2,
                strokeWidth = StarveilSpacing.hairline,
            )
        } else {
            Icon(
                imageVector = StarveilIcons.Refresh,
                contentDescription = null,
                tint = if (enabled) {
                    StarveilColors.ink2
                } else {
                    StarveilColors.ink2.copy(alpha = 0.35f)
                },
                modifier = Modifier.size(StarveilSpacing.sheetRefreshGlyph),
            )
        }
    }
}

@Composable
private fun HistoryInfoGroup(
    nodes: List<RecentNodeUi>,
    onSelectRecent: (Long) -> Unit,
    onDismiss: () -> Unit,
    trailingFocus: FocusRequester? = null,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.dashboard_info_recent_title),
            style = StarveilType.groupLabel,
            color = StarveilColors.ink2,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.sheetSublineGap))
        nodes.forEachIndexed { index, node ->
            HistoryInfoRow(
                node = node,
                onClick = {
                    onSelectRecent(node.profile.id)
                    onDismiss()
                },
                trailingFocus = if (index == nodes.lastIndex) trailingFocus else null,
            )
        }
    }
}

@Composable
private fun HistoryInfoRow(
    node: RecentNodeUi,
    onClick: () -> Unit,
    trailingFocus: FocusRequester? = null,
) {
    val label = node.profile.displayName().ifBlank { node.profile.name }
    val (_, rawName) = splitNodeFlag(label)
    val code = node.profile.country?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
        ?: protocolShortName(node.profile.type)
    val ms = node.health?.emaMs
    val tone = when {
        ms != null -> latencyColor(latencyGrade(ms, node.health.isReliable()))
        node.health?.latest?.reachable == false -> StarveilColors.err
        else -> StarveilColors.ink2
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.historyRowHeight)
            .focusRing(StarveilSpacing.focusRingRadius, StarveilColors.accent)
            .then(
                if (trailingFocus != null) {
                    Modifier.focusProperties {
                        down = trailingFocus
                        next = trailingFocus
                    }
                } else {
                    Modifier
                },
            )
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("info-history-${node.profile.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = code,
            style = StarveilType.mono,
            color = StarveilColors.ink2,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(StarveilSpacing.sheetCountryWidth),
        )
        MiddleEllipsisText(
            text = rawName,
            style = StarveilType.rowTitle,
            color = StarveilColors.ink,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(StarveilSpacing.xs))
        Text(
            text = ms?.let { stringResource(R.string.dashboard_recent_health, it) }
                ?: stringResource(R.string.dashboard_latency_unknown),
            style = StarveilType.mono,
            color = tone,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Loading-time placeholders: structure only, never an empty-state conclusion. */
@Composable
private fun InfoSkeleton() {
    val alpha = rememberSkeletonAlpha()
    val color = StarveilColors.line
    val corner = StarveilSpacing.sheetSkeletonCorner
    Column(modifier = Modifier.fillMaxWidth().testTag("info-skeleton")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StarveilSkeletonBlock(
                alpha = alpha,
                color = color,
                modifier = Modifier
                    .fillMaxWidth(0.55f)
                    .height(StarveilSpacing.lg),
                corner = corner,
            )
            Spacer(modifier = Modifier.weight(1f))
            StarveilSkeletonBlock(
                alpha = alpha,
                color = color,
                modifier = Modifier.size(
                    StarveilSpacing.pillWidth,
                    StarveilSpacing.homePillHeight,
                ),
                corner = corner,
            )
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        StarveilSkeletonBlock(
            alpha = alpha,
            color = color,
            modifier = Modifier
                .fillMaxWidth(0.4f)
                .height(StarveilSpacing.md),
            corner = corner,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.sheetGroupGap))
        Row(modifier = Modifier.fillMaxWidth()) {
            StarveilSkeletonBlock(
                alpha = alpha,
                color = color,
                modifier = Modifier
                    .weight(1f)
                    .height(StarveilSpacing.lg),
                corner = corner,
            )
            Spacer(modifier = Modifier.width(StarveilSpacing.md))
            StarveilSkeletonBlock(
                alpha = alpha,
                color = color,
                modifier = Modifier
                    .weight(1f)
                    .height(StarveilSpacing.lg),
                corner = corner,
            )
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.sheetGroupGap))
        StarveilSkeletonBlock(
            alpha = alpha,
            color = color,
            modifier = Modifier
                .fillMaxWidth(0.3f)
                .height(StarveilSpacing.md),
            corner = corner,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        StarveilSkeletonBlock(
            alpha = alpha,
            color = color,
            modifier = Modifier
                .fillMaxWidth(0.5f)
                .height(StarveilSpacing.lg),
            corner = corner,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        StarveilSkeletonBlock(
            alpha = alpha,
            color = color,
            modifier = Modifier
                .fillMaxWidth()
                .height(StarveilSpacing.sheetProgressHeight),
            corner = corner,
        )
    }
}
