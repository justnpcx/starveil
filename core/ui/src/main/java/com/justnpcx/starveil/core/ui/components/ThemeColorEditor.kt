package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.model.ThemeRgb
import com.justnpcx.starveil.core.model.hslToRgb
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.util.focusRing
import kotlin.math.roundToInt

/** The saturation ceiling the correction algorithm enforces. */
private const val MAX_SATURATION = 0.50

/**
 * A theme colour dot: the face, with the selected state drawn as a ring
 * outside the face with a gap and a white check inside the face.
 */
@Composable
fun ThemeColorDot(
    face: Color,
    selected: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = contentDescription
    val isSelected = selected
    Box(
        modifier = modifier
            .height(StarveilSpacing.touchTarget)
            .focusRing(StarveilSpacing.focusRingRadiusPill, StarveilColors.accent)
            // P2: the ripple clips to the Ø30 swatch, not the 48dp target.
            .visualRippleClip(
                visualHeight = StarveilSpacing.themeSwatchSize,
                visualWidth = StarveilSpacing.themeSwatchSize,
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics {
                this.contentDescription = description
                this.selected = isSelected
            },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            // Ring Ø30, 2dp stroke; face Ø22; the 2dp between them is the gap.
            Box(
                modifier = Modifier
                    .size(StarveilSpacing.themeSwatchSize)
                    .border(StarveilSpacing.themeSwatchRing, face, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(StarveilSpacing.themeSwatchFaceSelected)
                        .clip(CircleShape)
                        .background(face),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = StarveilIcons.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(StarveilSpacing.themeCheckSize),
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .size(StarveilSpacing.themeSwatchFace)
                    .clip(CircleShape)
                    .background(face),
            )
        }
    }
}

/** The dashed empty slot with a thin-line plus: opens the custom colour sheet. */
@Composable
fun AddThemeColorDot(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = contentDescription
    val stroke = StarveilColors.ink2
    Box(
        modifier = modifier
            .height(StarveilSpacing.touchTarget)
            // P2: focus ring wraps the clip; ripple clips to the swatch face.
            .focusRing(StarveilSpacing.focusRingRadiusPill, StarveilColors.accent)
            .visualRippleClip(
                visualHeight = StarveilSpacing.themeSwatchFace,
                visualWidth = StarveilSpacing.themeSwatchFace,
            )
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(StarveilSpacing.themeSwatchFace)) {
            val strokePx = StarveilSpacing.themeDashStroke.toPx()
            drawCircle(
                color = stroke,
                radius = size.minDimension / 2f - strokePx / 2f,
                style = Stroke(
                    width = strokePx,
                    pathEffect = PathEffect.dashPathEffect(
                        floatArrayOf(
                            StarveilSpacing.themeDashLength.toPx(),
                            StarveilSpacing.themeDashGap.toPx(),
                        ),
                    ),
                ),
            )
        }
        Icon(
            imageVector = StarveilIcons.Add,
            contentDescription = null,
            tint = StarveilColors.ink2,
            modifier = Modifier.size(StarveilSpacing.themeCheckSize),
        )
    }
}

/** The hue spectrum stops for [ThemeHueBar], in turns 0..1. */
private val HUE_STOPS: List<Color> = listOf(0.0, 1.0 / 6.0, 2.0 / 6.0, 3.0 / 6.0, 4.0 / 6.0, 5.0 / 6.0, 1.0)
    .map { hslToRgb(it, MAX_SATURATION, 0.5).toComposeColor() }

private fun ThemeRgb.toComposeColor(): Color = Color(r / 255f, g / 255f, b / 255f, 1f)

/**
 * The hue slider: a full-width spectrum with a draggable thumb.
 *
 * Accessibility: the node announces its name and percentage, exposes a
 * progress range, and accepts TalkBack's set-progress gesture.
 */
@Composable
fun ThemeHueBar(
    hue: Double,
    onHueChange: (Double) -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val h = hue.coerceIn(0.0, 1.0)
    val pct = (h * 100).roundToInt()
    val description = contentDescription
    val change by rememberUpdatedState(onHueChange)
    val ink2 = StarveilColors.ink2
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(StarveilSpacing.themeHueBarHeight)
            .clip(StarveilShapes.field)
            .background(Brush.horizontalGradient(HUE_STOPS))
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val w = size.width.coerceAtLeast(1).toFloat()
                    change((offset.x / w).coerceIn(0f, 1f).toDouble())
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { changeEvent, _ ->
                    changeEvent.consume()
                    val w = size.width.coerceAtLeast(1).toFloat()
                    change((changeEvent.position.x / w).coerceIn(0f, 1f).toDouble())
                }
            }
            .semantics {
                this.contentDescription = description
                stateDescription = "$pct%"
                progressBarRangeInfo = ProgressBarRangeInfo(h.toFloat(), 0f..1f)
                setProgress { target ->
                    change(target.toDouble().coerceIn(0.0, 1.0))
                    true
                }
            },
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val r = StarveilSpacing.themeHueThumb.toPx() / 2f
            val cx = (h.toFloat() * size.width).coerceIn(r, (size.width - r).coerceAtLeast(r))
            val center = Offset(cx, size.height / 2f)
            drawCircle(Color.White, radius = r, center = center)
            drawCircle(
                color = ink2,
                radius = r,
                center = center,
                style = Stroke(width = StarveilSpacing.themeSwatchRing.toPx()),
            )
        }
    }
}

/**
 * The saturation/lightness pad for the current hue: x is saturation
 * (0..50%), y is lightness (100% at the top).
 *
 * Touch and drag compute both axes from the same pointer position and hand
 * them over in one callback, so neither axis can overwrite the other with a
 * stale value. Two semantic child nodes expose saturation and lightness
 * separately as adjustable percentages for TalkBack.
 */
@Composable
fun ThemeSatLightPad(
    hue: Double,
    saturation: Double,
    lightness: Double,
    onSatLightChange: (saturation: Double, lightness: Double) -> Unit,
    saturationDescription: String,
    lightnessDescription: String,
    modifier: Modifier = Modifier,
) {
    val sat = saturation.coerceIn(0.0, MAX_SATURATION)
    val light = lightness.coerceIn(0.0, 1.0)
    val satPct = (sat / MAX_SATURATION * 100).roundToInt()
    val lightPct = (light * 100).roundToInt()
    val satDesc = saturationDescription
    val lightDesc = lightnessDescription
    val change by rememberUpdatedState(onSatLightChange)
    val currentSat by rememberUpdatedState(sat)
    val currentLight by rememberUpdatedState(light)
    val ink2 = StarveilColors.ink2
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(StarveilSpacing.themePadHeight)
            .clip(StarveilShapes.field)
            .pointerInput(hue) {
                detectTapGestures { offset ->
                    val w = size.width.coerceAtLeast(1).toFloat()
                    val hgt = size.height.coerceAtLeast(1).toFloat()
                    change(
                        (offset.x / w).coerceIn(0f, 1f).toDouble() * MAX_SATURATION,
                        (1f - offset.y / hgt).coerceIn(0f, 1f).toDouble(),
                    )
                }
            }
            .pointerInput(hue) {
                detectDragGestures { changeEvent, _ ->
                    changeEvent.consume()
                    val w = size.width.coerceAtLeast(1).toFloat()
                    val hgt = size.height.coerceAtLeast(1).toFloat()
                    change(
                        (changeEvent.position.x / w).coerceIn(0f, 1f).toDouble() * MAX_SATURATION,
                        (1f - changeEvent.position.y / hgt).coerceIn(0f, 1f).toDouble(),
                    )
                }
            },
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val rows = 48
            val rowHeight = size.height / rows
            for (i in 0 until rows) {
                val l = 1.0 - i.toDouble() / (rows - 1)
                val left = hslToRgb(hue, 0.0, l).toComposeColor()
                val right = hslToRgb(hue, MAX_SATURATION, l).toComposeColor()
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(left, right),
                        startX = 0f,
                        endX = size.width,
                    ),
                    topLeft = Offset(0f, i * rowHeight),
                    size = Size(size.width, rowHeight + 1f),
                )
            }
            val r = StarveilSpacing.themePadThumb.toPx() / 2f
            val cx = ((sat / MAX_SATURATION).toFloat() * size.width)
                .coerceIn(r, (size.width - r).coerceAtLeast(r))
            val cy = ((1.0 - light).toFloat() * size.height)
                .coerceIn(r, (size.height - r).coerceAtLeast(r))
            val center = Offset(cx, cy)
            drawCircle(Color.White, radius = r, center = center)
            drawCircle(
                color = ink2,
                radius = r,
                center = center,
                style = Stroke(
                    width = StarveilSpacing.themeSwatchRing.toPx(),
                    cap = StrokeCap.Round,
                ),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .semantics {
                    this.contentDescription = satDesc
                    stateDescription = "$satPct%"
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        sat.toFloat(),
                        0f..MAX_SATURATION.toFloat(),
                    )
                    setProgress { target ->
                        change(
                            target.toDouble().coerceIn(0.0, MAX_SATURATION),
                            currentLight,
                        )
                        true
                    }
                },
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .semantics {
                    this.contentDescription = lightDesc
                    stateDescription = "$lightPct%"
                    progressBarRangeInfo = ProgressBarRangeInfo(light.toFloat(), 0f..1f)
                    setProgress { target ->
                        change(
                            currentSat,
                            target.toDouble().coerceIn(0.0, 1.0),
                        )
                        true
                    }
                },
        )
    }
}
