package com.justnpcx.starveil.feature.ssh.ui.terminal

import com.justnpcx.starveil.core.ui.theme.runtimeSp
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.theme.MonoFamily
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.TerminalColors
import com.justnpcx.starveil.core.ui.theme.TerminalColorsAccess
import com.justnpcx.starveil.core.ui.theme.TerminalDimens
import com.justnpcx.starveil.core.ui.theme.TerminalShapes
import com.justnpcx.starveil.feature.ssh.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The single-row terminal key bar (z54): fixed keys on both sides, paged
 * middle keys driven by [KeybarPresets], indicator dots, sticky Ctrl/Alt,
 * swipe-up second keys, long-press repeat and no focusable keys (so the IME
 * stays up).
 */
@Composable
internal fun TerminalKeyBar(
    preset: KeybarPreset,
    ctrlB: Boolean,
    alt: Boolean,
    modifiers: ModifierState,
    onTapCtrl: () -> Unit,
    onLongPressCtrl: () -> Unit,
    onTapAlt: () -> Unit,
    onSendKey: (KeyId) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "ssh-keybar",
    initialAnchor: KeyId? = null,
    initialPreviousIds: List<KeyId>? = null,
    onAnchorChanged: (KeyId?, List<KeyId>) -> Unit = { _, _ -> },
) {
    val colors = TerminalColorsAccess.current
    val density = LocalDensity.current
    val keyIds = remember(preset, ctrlB, alt) {
        KeybarPresets.middleKeyIds(preset, ctrlB, alt)
    }
    // Width is resolved by the parent through BoxWithConstraints-like width:
    // the key bar fills the screen width, so read it from the root layout.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraintsCompat(modifier = modifier.fillMaxWidth().background(colors.keyBarBg).testTag(testTag)) { widthDp ->
        val metrics = remember(keyIds.size, widthDp) { KeybarMath.metrics(keyIds.size, widthDp) }
        val scroll = rememberScrollState()
        val scope = rememberCoroutineScope()
        val offsets = remember(keyIds.size, metrics.pageSize, metrics.paged) {
            KeybarMath.pageOffsets(keyIds.size, metrics)
        }
        // Anchor state is owned by the caller (TerminalViewModel) so a trip to
        // terminal settings — including a reconnect — applies the switch change
        // and re-anchors to the first visible key (or the next surviving key
        // when that one was removed).
        var anchorKey by remember { mutableStateOf(initialAnchor) }
        var previousIds by remember { mutableStateOf(initialPreviousIds ?: keyIds) }
        var currentPage by rememberSaveable { mutableStateOf(0) }
        val pageStepPx = with(density) { TerminalDimens.keybarPageStep.toPx() }

        // Re-anchor when the preset/switch order or width changes.
        LaunchedEffect(keyIds, metrics.pageSize, metrics.middleWidth) {
            val oldIds = previousIds
            val anchor = if (oldIds == keyIds) {
                anchorKey ?: keyIds.firstOrNull()
            } else {
                KeybarPresets.anchorAfterChange(oldIds, keyIds, anchorKey ?: oldIds.firstOrNull())
            }
            anchorKey = anchor
            previousIds = keyIds
            onAnchorChanged(anchor, keyIds)
            val index = anchor?.let { keyIds.indexOf(it) }?.takeIf { it >= 0 } ?: 0
            val page = KeybarMath.pageForKeyIndex(index, metrics.pageSize).coerceIn(0, offsets.lastIndex)
            val targetDp = offsets.getOrElse(page) { 0f }
            val targetPx = with(density) { targetDp.dp.toPx() }.toInt()
            // Wait one frame for the new content width to be measured. The
            // scroll call runs in its own job so a competing scroll cancels
            // only the snap, not this effect or the settle collector below.
            // A programmatic scrollTo is instantaneous, so snapshotFlow does
            // not observe it; publish the resulting page/anchor here.
            withFrameCompat {
                scope.launch {
                    scroll.scrollTo(targetPx.coerceIn(0, scroll.maxValue))
                    currentPage = page
                    anchorKey = anchor
                    onAnchorChanged(anchor, keyIds)
                }
            }
        }

        // Snap to the nearest page when a drag settles, and remember the
        // first visible key as the anchor for the next order change.
        LaunchedEffect(scroll, offsets, pageStepPx) {
            // Ignore the initial idle emission: the re-anchor effect above
            // owns the starting page. Only real scroll gestures/animations
            // (true -> false) settle and update the anchor.
            var sawScroll = false
            snapshotFlow { scroll.isScrollInProgress }.collect { scrolling ->
                if (scrolling) {
                    sawScroll = true
                } else if (sawScroll) {
                    sawScroll = false
                    val offsetDp = with(density) { scroll.value.toDp().value }
                    val page = KeybarMath.nearestPage(offsetDp, offsets)
                    currentPage = page
                    val target = with(density) { offsets[page].dp.roundToPx() }
                    if (kotlin.math.abs(target - scroll.value) > 1) {
                        scope.launch {
                            scroll.animateScrollTo(
                                value = target.coerceIn(0, scroll.maxValue),
                                animationSpec = Motion.standard(Motion.short),
                            )
                        }
                    }
                    if (keyIds.isNotEmpty()) {
                        val first = ((scroll.value + pageStepPx / 2f) / pageStepPx)
                            .toInt()
                            .coerceIn(0, keyIds.lastIndex)
                        anchorKey = keyIds[first]
                        onAnchorChanged(anchorKey, keyIds)
                    }
                }
            }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(TerminalDimens.keybarHeight)
                    .padding(horizontal = TerminalDimens.keybarSidePad),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Left fixed keys: ESC / CTRL / ^C (108dp = 3*34 + 2*3).
                Row(
                    horizontalArrangement = Arrangement.spacedBy(TerminalDimens.keyGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    KeyCatalog.leftFixed.forEach { def ->
                        FixedKey(
                            def = def,
                            modifiers = modifiers,
                            onTap = {
                                when (def.id) {
                                    KeyId.CTRL -> onTapCtrl()
                                    else -> onSendKey(def.id)
                                }
                            },
                            onLongPress = if (def.id == KeyId.CTRL) onLongPressCtrl else null,
                            onSecond = def.second?.let { second -> { onSendKey(second) } },
                        )
                    }
                }
                Spacer(modifier = Modifier.width(TerminalDimens.keyGap))
                // Middle paged keys: width = screen - 193 (8 padding + 108 left + 71 right + 6 gaps).
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(TerminalDimens.keybarHeight),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(scroll),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(TerminalDimens.keyGap),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            keyIds.forEach { id ->
                                val def = KeyCatalog.def(id)
                                MiddleKey(
                                    def = def,
                                    modifiers = modifiers,
                                    onTap = { if (id == KeyId.ALT) onTapAlt() else onSendKey(id) },
                                    onRepeat = if (def.repeatable) ({ onSendKey(id) }) else null,
                                    onSecond = def.second?.let { second -> { onSendKey(second) } },
                                )
                            }
                        }
                        if (metrics.paged) {
                            val trailing = (metrics.middleWidth - metrics.onePageWidth).coerceAtLeast(0f)
                            Spacer(modifier = Modifier.width(trailing.dp))
                        }
                    }
                }
                Spacer(modifier = Modifier.width(TerminalDimens.keyGap))
                // Right fixed keys: ↑ / ↓ (71dp = 2*34 + 3).
                Row(
                    horizontalArrangement = Arrangement.spacedBy(TerminalDimens.keyGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    KeyCatalog.rightFixed.forEach { def ->
                        FixedKey(
                            def = def,
                            modifiers = modifiers,
                            onTap = { onSendKey(def.id) },
                            onLongPress = null,
                            onSecond = def.second?.let { second -> { onSendKey(second) } },
                        )
                    }
                }
            }
            if (metrics.paged) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(TerminalDimens.indicatorHeight),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(TerminalDimens.indicatorGap)) {
                        repeat(metrics.pageCount) { index ->
                            val active = index == currentPage
                            val pageLabel = stringResource(R.string.ssh_keybar_page, index + 1)
                            Box(
                                modifier = Modifier
                                    .size(TerminalDimens.indicatorDot)
                                    .clip(CircleShape)
                                    .background(if (active) colors.accent else colors.muted)
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = pageLabel
                                        onClick {
                                            scope.launch {
                                                val target = with(density) {
                                                    offsets[index].dp.roundToPx()
                                                }.coerceIn(0, scroll.maxValue)
                                                scroll.animateScrollTo(
                                                    value = target,
                                                    animationSpec = Motion.standard(Motion.short),
                                                )
                                            }
                                            true
                                        }
                                    }
                                    .pointerInput(index, offsets) {
                                        detectTapGestures {
                                            scope.launch {
                                                val target = with(density) {
                                                    offsets[index].dp.roundToPx()
                                                }.coerceIn(0, scroll.maxValue)
                                                scroll.animateScrollTo(
                                                    value = target,
                                                    animationSpec = Motion.standard(Motion.short),
                                                )
                                            }
                                        }
                                    }
                                    .testTag("ssh-keybar-dot-$index"),
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun FixedKey(
    def: KeyDef,
    modifiers: ModifierState,
    onTap: () -> Unit,
    onLongPress: (() -> Unit)?,
    onSecond: (() -> Unit)?,
) {
    val isCtrl = def.id == KeyId.CTRL
    val isAlt = def.id == KeyId.ALT
    val ctrlState = if (isCtrl) modifiers.ctrl else null
    val armed = (isCtrl && modifiers.ctrl != CtrlState.OFF) || (isAlt && modifiers.alt == AltState.ARMED)
    val locked = isCtrl && modifiers.ctrl == CtrlState.LOCKED
    val haptic = LocalHapticFeedback.current
    KeyFace(
        def = def,
        armed = armed,
        locked = locked,
        ctrlState = ctrlState,
        altArmed = isAlt && modifiers.alt == AltState.ARMED,
        onTap = {
            if (def.id == KeyId.CTRL_C) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            onTap()
        },
        onLongPress = onLongPress,
        onSecond = onSecond,
        onRepeat = if (def.repeatable) onTap else null,
        modifier = Modifier.testTag("ssh-key-${def.id.name.lowercase()}"),
    )
}

@Composable
private fun MiddleKey(
    def: KeyDef,
    modifiers: ModifierState,
    onTap: () -> Unit,
    onRepeat: (() -> Unit)?,
    onSecond: (() -> Unit)?,
) {
    val haptic = LocalHapticFeedback.current
    val altArmed = def.id == KeyId.ALT && modifiers.alt == AltState.ARMED
    KeyFace(
        def = def,
        armed = altArmed,
        locked = false,
        ctrlState = null,
        altArmed = altArmed,
        onTap = {
            if (def.id == KeyId.CTRL_C) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            onTap()
        },
        onLongPress = null,
        onRepeat = onRepeat,
        onSecond = onSecond,
        modifier = Modifier.testTag("ssh-key-${def.id.name.lowercase()}"),
    )
}

@Composable
private fun KeyFace(
    def: KeyDef,
    armed: Boolean,
    locked: Boolean,
    ctrlState: CtrlState?,
    altArmed: Boolean,
    onTap: () -> Unit,
    onLongPress: (() -> Unit)?,
    onSecond: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onRepeat: (() -> Unit)? = null,
) {
    val colors = TerminalColorsAccess.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    var pressed by remember { mutableStateOf(false) }
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    val currentOnRepeat by rememberUpdatedState(onRepeat)
    val currentOnSecond by rememberUpdatedState(onSecond)
    val faceSp = with(density) { runtimeSp(TerminalDimens.keyFaceSize.value / density.fontScale) }
    val badgeSp = with(density) {
        runtimeSp(TerminalDimens.keyFaceSize.value * 0.62f / density.fontScale)
    }
    val spoken = KeyBytes.spokenLabel(def.label)
    val ctrlStateText = when (ctrlState) {
        CtrlState.ARMED -> stringResource(R.string.ssh_key_ctrl_armed)
        CtrlState.LOCKED -> stringResource(R.string.ssh_key_ctrl_locked)
        else -> null
    }
    val bg = when {
        def.accent == KeyAccent.DANGER -> colors.ctrlCBg
        armed -> colors.keyArmedBg
        pressed -> colors.keyPressedBg
        else -> colors.keyBg
    }
    val fg = when {
        def.accent == KeyAccent.DANGER -> colors.ctrlCFg
        armed -> colors.keyArmedFg
        else -> colors.keyFg
    }
    val borderColor = if (locked) colors.keyLockedBorder else colors.keyBorder
    val borderWidth: Dp = if (locked) TerminalDimens.ctrlLockedStroke else TerminalDimens.dividerThickness
    val scope = rememberCoroutineScope()

    Box(
        modifier = modifier
            .size(width = TerminalDimens.keyWidth, height = TerminalDimens.keyHeight)
            .clip(TerminalShapes.key)
            .background(bg)
            .border(borderWidth, borderColor, TerminalShapes.key)
            .semantics {
                role = Role.Button
                contentDescription = spoken
                if (ctrlStateText != null) stateDescription = ctrlStateText
                onClick(label = spoken) {
                    currentOnTap()
                    true
                }
            }
            .pointerInput(def.id) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    var longTriggered = false
                    var upSwiped = false
                    var movedHoriz = false
                    var totalDy = 0f
                    var totalDx = 0f
                    val longJob = if (ctrlState != null || onRepeat != null) {
                        scope.launch {
                            val waitMs = if (ctrlState != null) {
                                TerminalSpec.CTRL_LOCK_MS
                            } else {
                                TerminalSpec.REPEAT_DELAY_MS
                            }
                            delay(maxOf(waitMs, Motion.press.toLong()))
                            if (!upSwiped && !movedHoriz) {
                                longTriggered = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (ctrlState != null) {
                                    currentOnLongPress?.invoke()
                                } else if (onRepeat != null) {
                                    while (isActive) {
                                        currentOnRepeat?.invoke()
                                        delay(maxOf(TerminalSpec.REPEAT_INTERVAL_MS, Motion.press.toLong()))
                                    }
                                }
                            }
                        }
                    } else {
                        null
                    }
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val delta = change.positionChange()
                            totalDy += delta.y
                            totalDx += delta.x
                            if (!longTriggered &&
                                kotlin.math.abs(totalDx) > slop &&
                                kotlin.math.abs(totalDx) > kotlin.math.abs(totalDy)
                            ) {
                                // Let the parent horizontal pager take over.
                                movedHoriz = true
                                break
                            }
                            if (!longTriggered && !movedHoriz && def.second != null &&
                                totalDy < -slop && kotlin.math.abs(totalDy) > kotlin.math.abs(totalDx)
                            ) {
                                upSwiped = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                currentOnSecond?.invoke()
                                change.consume()
                                break
                            }
                        }
                    } finally {
                        longJob?.cancel()
                        pressed = false
                    }
                    if (!upSwiped && !longTriggered && !movedHoriz) {
                        currentOnTap()
                    }
                }
            },
    ) {
        Text(
            text = def.label,
            style = TextStyle(
                fontFamily = MonoFamily,
                fontWeight = FontWeight.Medium,
                fontSize = faceSp,
                lineHeight = faceSp,
            ),
            color = fg,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.align(Alignment.Center),
        )
        val second = def.second
        if (second != null) {
            Text(
                text = KeyCatalog.def(second).label,
                style = TextStyle(
                    fontFamily = MonoFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = badgeSp,
                    lineHeight = badgeSp,
                ),
                color = if (def.accent == KeyAccent.DANGER) colors.ctrlCFg else colors.keySecondBadge,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = StarveilSpacing.xs, bottom = StarveilSpacing.xs),
            )
        }
        if (ctrlState != null) {
            when (ctrlState) {
                CtrlState.ARMED -> Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(StarveilSpacing.xs)
                        .size(TerminalDimens.ctrlDot)
                        .clip(CircleShape)
                        .background(colors.keyArmedFg),
                )
                CtrlState.LOCKED -> Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(StarveilSpacing.xs)
                        .size(TerminalDimens.ctrlSquare)
                        .background(colors.keyArmedFg),
                )
                CtrlState.OFF -> Unit
            }
        }
        if (altArmed) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(StarveilSpacing.xs)
                    .size(TerminalDimens.ctrlDot)
                    .clip(CircleShape)
                    .background(colors.keyArmedFg),
            )
        }
    }
}

/** Small wrapper around BoxWithConstraints that avoids a raw dp in callers. */
@Composable
private fun BoxWithConstraintsCompat(
    modifier: Modifier = Modifier,
    content: @Composable (Float) -> Unit,
) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier) {
        content(maxWidth.value)
    }
}

private suspend fun withFrameCompat(block: suspend () -> Unit) {
    androidx.compose.runtime.withFrameNanos { }
    block()
}

