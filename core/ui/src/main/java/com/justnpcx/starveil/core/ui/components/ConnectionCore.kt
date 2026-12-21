package com.justnpcx.starveil.core.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.justnpcx.starveil.core.ui.theme.StarveilBrand
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilMotion
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled
import kotlin.math.log10

/** Connection states. The core's visuals are a pure function of this state. */
enum class ConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,

    /**
     * Up, but not trustworthy — the tunnel is carrying traffic and something
     * about it is wrong (a leak the self-check found), or it is connected and
     * carrying nothing. Distinct from [BLOCKED], which is traffic not leaving
     * at all.
     */
    WARNING,
    BLOCKED,
}

/**
 * ConnectionCore — the single solid button on the home screen.
 *
 * Z12: one Ø220dp material face, static zero track ring, no inner disc. The
 * face is a diagonal material gradient reaching its 1dp border; a press moves
 * the face 1dp down, scales it to 0.97 and fades the shadow in every state
 * (including connected). Connected draws two mirrored rate arcs on one track
 * (down clockwise from the top, up counter-clockwise), each capped at 180°.
 *
 * The power glyph is the only mark in the middle: light star-blue stroke when
 * idle, a transient rotating arc (inside the face, never on the edge) plus a
 * pulsing glyph while connecting, and the four-stop brand gradient with a
 * breathing halo when connected. The glyph's real bounding box is ~29% of the
 * button diameter (the 84dp icon canvas is ~40%) with a 5dp round stroke.
 *
 * The halo lives inside a constant 256×256dp reserved footprint (radius =
 * face radius + 18dp on every side); the drawing never leaves that box, so it
 * does not depend on a parent clip.
 */
@Composable
fun ConnectionCore(
    state: ConnectionState,
    onClick: () -> Unit,
    /** Required: this is the screen's primary control. */
    contentDescription: String,
    /** The state, drawn inside the ring. */
    label: String,
    modifier: Modifier = Modifier,
    /** The button diameter. Fixed at 220dp in every state. */
    diameter: Dp = CORE_SIZE,
    /** How much of the box's bottom the drawing may overflow. */
    bottomTrim: Dp = 0.dp,
    /** A connect or disconnect is in flight. */
    busy: Boolean = false,
    /** False when a tap would do nothing — the core must not look tappable. */
    enabled: Boolean = true,
    /** Current downlink rate in bytes per second, for the clockwise rate arc. */
    downlinkBytesPerSec: Long = 0L,
    /** Current uplink rate in bytes per second, for the counter-clockwise arc. */
    uplinkBytesPerSec: Long = 0L,
    /** Long press opens the node picker; null keeps the core a plain button. */
    onLongClick: (() -> Unit)? = null,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> resumed = true
                Lifecycle.Event.ON_PAUSE -> resumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val animations = LocalAnimationsEnabled.current
    val live = resumed && animations
    val spinning = live && (state == ConnectionState.CONNECTING || busy)
    val pulsing = live && (state == ConnectionState.CONNECTING || busy)
    val glowing = state == ConnectionState.CONNECTED ||
        state == ConnectionState.WARNING ||
        state == ConnectionState.BLOCKED

    // Connecting: the transient arc travels inside the face.
    val spin = remember { Animatable(0f) }
    LaunchedEffect(spinning) {
        if (!spinning) {
            spin.snapTo(0f)
            return@LaunchedEffect
        }
        spin.animateTo(
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = StarveilMotion.SPIN_PERIOD_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
        )
    }

    // Connecting: the power glyph pulses gently with the arc.
    val pulseTransition = rememberInfiniteTransition(label = "core-pulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "core-pulse-value",
    )

    // Connected: the brand halo breathes over 3.6s (scale .965–1, opacity
    // .8–1); no state change, no size change.
    val breathTransition = rememberInfiniteTransition(label = "core-breath")
    val breath by breathTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "core-breath-value",
    )
    // Reduced motion freezes the halo at the middle of its breath.
    val breathValue = if (live) breath else 0.5f
    // Z12 breathing amplitude is capped at 0.08 of the final alpha (base
    // alpha times this swing stays within the cap; see GLOW_BREATH_SWING).
    val glowOpacity = 1f - GLOW_BREATH_SWING + GLOW_BREATH_SWING * breathValue
    // Connecting: the halo fades in while the arc rotates.
    val connectFade by animateFloatAsState(
        targetValue = if (state == ConnectionState.CONNECTING || busy) 1f else 0f,
        animationSpec = tween(durationMillis = if (live) 420 else 0, easing = LinearEasing),
        label = "core-connect-glow",
    )
    // Rate arcs: tween is pinned to the stats polling interval (1000ms), which
    // is longer than the 600ms floor; reduced motion jumps without a tween.
    val downSweep by animateFloatAsState(
        targetValue = if (state == ConnectionState.CONNECTED) {
            rateArcSweepDegrees(downlinkBytesPerSec)
        } else {
            0f
        },
        animationSpec = tween(
            durationMillis = if (live) RATE_ARC_TWEEN_MS else 0,
            easing = LinearEasing,
        ),
        label = "core-rate-down",
    )
    val upSweep by animateFloatAsState(
        targetValue = if (state == ConnectionState.CONNECTED) {
            rateArcSweepDegrees(uplinkBytesPerSec)
        } else {
            0f
        },
        animationSpec = tween(
            durationMillis = if (live) RATE_ARC_TWEEN_MS else 0,
            easing = LinearEasing,
        ),
        label = "core-rate-up",
    )

    val haptics = LocalHapticFeedback.current
    var previous by remember { mutableStateOf(state) }
    LaunchedEffect(state) {
        val from = previous
        previous = state
        if (from == state) return@LaunchedEffect
        when (state) {
            ConnectionState.CONNECTED -> haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            ConnectionState.DISCONNECTED -> haptics.performHapticFeedback(HapticFeedbackType.ToggleOff)
            ConnectionState.BLOCKED -> haptics.performHapticFeedback(HapticFeedbackType.Reject)
            ConnectionState.WARNING -> haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            ConnectionState.CONNECTING -> Unit
        }
    }

    val rotation = if (spinning) spin.value else 0f

    val accent = StarveilColors.accent
    val warnColor = StarveilColors.warn
    val errColor = StarveilColors.err
    val powerColor = StarveilColors.ringPower
    val isDark = StarveilColors.isDark
    val faceTop = StarveilColors.ringFaceTop
    val faceMid = StarveilColors.ringFaceMid
    val faceBottom = StarveilColors.ringFaceBottom
    val ringBorder = StarveilColors.ringBorder
    val brandTint = StarveilColors.ringBrandTint
    val pinkGlow = StarveilColors.ringPinkGlow
    val glossColor = Color.White.copy(alpha = if (isDark) 0.10f else 0.26f)
    val connected = state == ConnectionState.CONNECTED || state == ConnectionState.WARNING

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (animations && pressed && !busy) 0.97f else 1f,
        animationSpec = if (animations) StarveilMotion.springSnappy else tween(0),
        label = "core-press",
    )
    val iconCanvasSize = diameter * ConnectionCoreGeometry.iconCanvasRatio
    val footprintWidth = ConnectionCoreGeometry.footprintWidthDp.dp
    val footprintHeight = ConnectionCoreGeometry.footprintHeightDp.dp
    val shadowTint = StarveilColors.shadowTint

    Box(
        modifier = modifier
            .width(footprintWidth)
            .height(footprintHeight - bottomTrim)
            .semantics {
                this.contentDescription = contentDescription
                liveRegion = LiveRegionMode.Polite
            }
            .combinedClickable(
                enabled = enabled && !busy,
                interactionSource = interaction,
                indication = null,
                onLongClick = onLongClick,
                onClick = { onClick() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        // Halo and shadow canvas: everything stays inside the reserved
        // 256×256dp footprint, so no parent clip can cut the glow.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val buttonRadius = diameter.toPx() / 2f
            val maxRadius = minOf(size.width, size.height) / 2f
            // Shadow: fades on press in every state (connected included).
            val baseShadow = if (connected) 0.26f else 0.18f
            val shadowAlpha = baseShadow * (if (pressed) 0.55f else 1f)
            val shadowRadius = (buttonRadius + 22.dp.toPx()).coerceAtMost(maxRadius)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        shadowTint.copy(alpha = shadowAlpha),
                        shadowTint.copy(alpha = shadowAlpha * 0.45f),
                        Color.Transparent,
                    ),
                    center = Offset(center.x, center.y + 1.dp.toPx()),
                    radius = shadowRadius,
                ),
                radius = shadowRadius,
                center = Offset(center.x, center.y + 1.dp.toPx()),
            )
            if (glowing) {
                // Z12 halo: radius = face radius + 18dp (Ø256 box), soft
                // radial falloff, pinned alphas .28 / .24 / .16. The radius is
                // fixed; only the alpha breathes, by at most 8%.
                val glowRadius = (buttonRadius + ConnectionCoreGeometry.haloRadiusExtraDp.dp.toPx())
                    .coerceAtMost(maxRadius)
                val colors = when (state) {
                    ConnectionState.WARNING -> listOf(
                        warnColor.copy(alpha = 0.28f),
                        warnColor.copy(alpha = 0.10f),
                        Color.Transparent,
                    )
                    ConnectionState.BLOCKED -> listOf(
                        errColor.copy(alpha = 0.20f),
                        errColor.copy(alpha = 0.08f),
                        Color.Transparent,
                    )
                    else -> listOf(
                        StarveilBrand.blue.copy(
                            alpha = ConnectionCoreGeometry.glowAlphaBlue * glowOpacity,
                        ),
                        StarveilBrand.violet.copy(
                            alpha = ConnectionCoreGeometry.glowAlphaViolet * glowOpacity,
                        ),
                        StarveilBrand.pink.copy(
                            alpha = ConnectionCoreGeometry.glowAlphaPink * glowOpacity,
                        ),
                        Color.Transparent,
                    )
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = colors,
                        center = center,
                        radius = glowRadius,
                    ),
                    radius = glowRadius,
                    center = center,
                )
            }
            // Connecting: brand halo fades in while the arc rotates.
            if (state == ConnectionState.CONNECTING || busy) {
                if (connectFade > 0f) {
                    val glowRadius = (buttonRadius + ConnectionCoreGeometry.haloRadiusExtraDp.dp.toPx())
                        .coerceAtMost(maxRadius)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                StarveilBrand.blue.copy(
                                    alpha = ConnectionCoreGeometry.glowAlphaBlue * connectFade * glowOpacity,
                                ),
                                StarveilBrand.violet.copy(
                                    alpha = ConnectionCoreGeometry.glowAlphaViolet * connectFade * glowOpacity,
                                ),
                                StarveilBrand.pink.copy(
                                    alpha = ConnectionCoreGeometry.glowAlphaPink * connectFade * glowOpacity,
                                ),
                                Color.Transparent,
                            ),
                            center = center,
                            radius = glowRadius,
                        ),
                        radius = glowRadius,
                        center = center,
                    )
                }
            }
        }

        // The one solid button face.
        Box(
            modifier = Modifier
                .size(diameter)
                .offset(y = (if (pressed) 1.dp else 0.dp) - bottomTrim / 2)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .clip(CircleShape)
                .testTag("core-face"),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2f
                // Layer 1: 160° material gradient.
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = listOf(faceTop, faceMid, faceBottom),
                        start = Offset(size.width * 0.80f, 0f),
                        end = Offset(size.width * 0.20f, size.height),
                    ),
                    radius = radius,
                )
                // Layer 2: centre brand tint.
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(brandTint, Color.Transparent),
                        center = center,
                        radius = radius * 0.78f,
                    ),
                    radius = radius,
                )
                // Layer 3: bottom pink glow.
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(pinkGlow, Color.Transparent),
                        center = Offset(size.width / 2f, size.height * 0.86f),
                        radius = radius * 0.72f,
                    ),
                    radius = radius,
                )
                // Layer 4: top-left specular gloss.
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glossColor, Color.Transparent),
                        center = Offset(size.width * 0.30f, size.height * 0.26f),
                        radius = size.minDimension * 0.56f,
                    ),
                    radius = radius,
                )
                // One 1dp neutral border at the rim; never a brand-gradient
                // stroke ring and never a second inner highlight band.
                drawCircle(
                    color = ringBorder,
                    radius = radius - 0.5.dp.toPx(),
                    style = Stroke(1.dp.toPx()),
                )
                if (pressed) {
                    // Pressed inset: soft dark wash from the top edge.
                    drawCircle(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.14f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.05f),
                            ),
                        ),
                    )
                }
                // Connecting: one transient arc, inset from the rim; no static
                // track ring in any state. It shares the rate arcs' track.
                val arcRadius = radius - ConnectionCoreGeometry.arcRadiusInsetDp.dp.toPx()
                if (state == ConnectionState.CONNECTING || busy) {
                    drawArc(
                        color = accent,
                        startAngle = rotation - 90f,
                        sweepAngle = 110f,
                        useCenter = false,
                        topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
                        size = Size(arcRadius * 2f, arcRadius * 2f),
                        style = Stroke(4.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
                // Connected: two mirrored rate arcs on the same track, each
                // capped at 180°; down starts at the top clockwise, up at the
                // top counter-clockwise. Dead zone under 1 KB/s draws nothing.
                if (state == ConnectionState.CONNECTED) {
                    val arcTopLeft = Offset(center.x - arcRadius, center.y - arcRadius)
                    val arcSize = Size(arcRadius * 2f, arcRadius * 2f)
                    val arcStyle = Stroke(4.dp.toPx(), cap = StrokeCap.Round)
                    val brandBrush = Brush.linearGradient(
                        colors = StarveilBrand.colors,
                        start = Offset(center.x - arcRadius, center.y - arcRadius),
                        end = Offset(center.x + arcRadius, center.y + arcRadius),
                    )
                    val upBrush = Brush.linearGradient(
                        colors = StarveilBrand.colors.map { it.copy(alpha = 0.55f) },
                        start = Offset(center.x - arcRadius, center.y - arcRadius),
                        end = Offset(center.x + arcRadius, center.y + arcRadius),
                    )
                    if (downSweep > 0.01f) {
                        drawArc(
                            brush = brandBrush,
                            startAngle = RATE_ARC_START_ANGLE,
                            sweepAngle = downSweep * RATE_ARC_DOWN_DIRECTION,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = arcStyle,
                        )
                    }
                    if (upSweep > 0.01f) {
                        drawArc(
                            brush = upBrush,
                            startAngle = RATE_ARC_START_ANGLE,
                            sweepAngle = upSweep * RATE_ARC_UP_DIRECTION,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = arcStyle,
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CoreStateIcon(
                    state = state,
                    pulsing = pulsing,
                    pulse = pulse,
                    iconSize = iconCanvasSize,
                    powerColor = powerColor,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Crossfade(
                    targetState = label,
                    animationSpec = tween(durationMillis = if (live) 200 else 0),
                    label = "core-label",
                ) { word ->
                    Text(
                        text = word,
                        style = StarveilType.ringStateWord,
                        color = when (state) {
                            ConnectionState.BLOCKED -> StarveilColors.err
                            ConnectionState.DISCONNECTED -> StarveilColors.ink2
                            else -> StarveilColors.ink
                        },
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * The state, as a mark: one power glyph for idle/connecting/connected (never a
 * checkmark), a warning triangle for faults. The glyph's real box is ~29% of
 * the button diameter (the 84dp icon canvas is ~40%) with a 5dp round stroke.
 */
@Composable
private fun CoreStateIcon(
    state: ConnectionState,
    pulsing: Boolean,
    pulse: Float,
    iconSize: Dp,
    powerColor: Color,
) {
    val accent = StarveilColors.accent
    val err = StarveilColors.err
    val warn = StarveilColors.warn
    val pulseScale = if (pulsing) 0.94f + 0.06f * pulse else 1f
    val pulseAlpha = if (pulsing) 0.72f + 0.28f * pulse else 1f
    Canvas(
        modifier = Modifier
            .size(iconSize)
            .graphicsLayer {
                scaleX = pulseScale
                scaleY = pulseScale
                alpha = pulseAlpha
            },
    ) {
        val stroke = 5.dp.toPx()
        when (state) {
            ConnectionState.CONNECTED -> drawPowerGlyph(
                color = null,
                brush = Brush.linearGradient(
                    colors = StarveilBrand.colors,
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                ),
                stroke = stroke,
            )

            ConnectionState.CONNECTING -> drawPowerGlyph(
                color = accent,
                brush = null,
                stroke = stroke,
            )

            ConnectionState.DISCONNECTED -> drawPowerGlyph(
                color = powerColor,
                brush = null,
                stroke = stroke,
            )

            ConnectionState.WARNING,
            ConnectionState.BLOCKED,
            -> {
                val tone = if (state == ConnectionState.BLOCKED) err else warn
                val triangle = Path().apply {
                    moveTo(size.width * 0.50f, size.height * 0.10f)
                    lineTo(size.width * 0.92f, size.height * 0.86f)
                    lineTo(size.width * 0.08f, size.height * 0.86f)
                    close()
                }
                drawPath(triangle, color = tone, style = Stroke(stroke, cap = StrokeCap.Round))
                drawLine(
                    color = tone,
                    start = Offset(center.x, size.height * 0.36f),
                    end = Offset(center.x, size.height * 0.60f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = tone,
                    radius = stroke * 0.7f,
                    center = Offset(center.x, size.height * 0.72f),
                )
            }
        }
    }
}

/** The power glyph: an open arc plus the vertical stem, ~29% of the button. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPowerGlyph(
    color: Color?,
    brush: Brush?,
    stroke: Float,
) {
    val r = size.minDimension * 0.32f
    val c = Offset(size.width / 2f, size.height * 0.53f)
    val topLeft = Offset(c.x - r, c.y - r)
    val arcSize = Size(r * 2f, r * 2f)
    if (brush != null) {
        drawArc(
            brush = brush,
            startAngle = -60f,
            sweepAngle = 300f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
        drawLine(
            brush = brush,
            start = Offset(size.width / 2f, size.height * 0.16f),
            end = Offset(size.width / 2f, size.height * 0.44f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    } else {
        val solid = color ?: return
        drawArc(
            color = solid,
            startAngle = -60f,
            sweepAngle = 300f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
        drawLine(
            color = solid,
            start = Offset(size.width / 2f, size.height * 0.16f),
            end = Offset(size.width / 2f, size.height * 0.44f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

/** The button's diameter. Fixed: the page is measured from this box. */
private val CORE_SIZE = 220.dp

/** Z12 halo breathing: the final alpha swing is capped at 0.08. */
private const val GLOW_BREATH_SWING = 0.08f

/** Rate arc dead zone: under 1 KB/s the direction draws no arc. */
const val RATE_ARC_DEAD_ZONE_BYTES_PER_SEC = 1024L

/** Rate arc maximum sweep per direction: one half circle. */
const val RATE_ARC_MAX_SWEEP_DEGREES = 180f

/** 0° is at the top of the ring (Compose's -90°). */
const val RATE_ARC_START_ANGLE = -90f

/** Down sweeps clockwise from the top; up sweeps counter-clockwise. */
const val RATE_ARC_DOWN_DIRECTION = 1f
const val RATE_ARC_UP_DIRECTION = -1f

/**
 * Rate arc tween duration. The task's floor is 600ms, but it must not be
 * shorter than the stats polling interval; the dashboard polls every 1000ms
 * (DashboardViewModel.startStatsLoop), so the tween is pinned to 1000ms.
 */
const val RATE_ARC_TWEEN_MS = 1000

/**
 * The rate arc fraction for one direction, a pure function.
 *
 * fraction = clamp(log10(1 + bytesPerSec/1024) / log10(1 + 100*1024*1024/1024), 0, 1)
 * Under 1 KB/s is a dead zone: no arc at all (no micro-jitter at idle).
 */
fun rateArcFraction(bytesPerSec: Long): Float {
    if (bytesPerSec < RATE_ARC_DEAD_ZONE_BYTES_PER_SEC) return 0f
    val kbPerSec = bytesPerSec.toDouble() / 1024.0
    val denominator = log10(1.0 + 100.0 * 1024.0 * 1024.0 / 1024.0)
    val fraction = log10(1.0 + kbPerSec) / denominator
    return fraction.coerceIn(0.0, 1.0).toFloat()
}

/** The sweep in degrees for one direction: 180° × fraction. */
fun rateArcSweepDegrees(bytesPerSec: Long): Float =
    RATE_ARC_MAX_SWEEP_DEGREES * rateArcFraction(bytesPerSec)

/**
 * The core's geometry, as a function rather than a constant buried in a
 * composable. The size never varies with state.
 */
object ConnectionCoreGeometry {

    /** The button diameter, in dp (Z12: Ø220). */
    const val diameterDp = 220f

    /** Z12 halo: radius = face radius + 18dp, so the halo box is Ø256. */
    const val haloRadiusExtraDp = 18f
    const val haloDiameterDp = 256f
    const val footprintWidthDp = 256f
    const val footprintHeightDp = 256f
    const val glowReserveXDp = 18f
    const val glowReserveYDp = 18f

    /** Pinned brand halo alphas, soft falloff, no hard ring. */
    const val glowAlphaBlue = 0.28f
    const val glowAlphaViolet = 0.24f
    const val glowAlphaPink = 0.16f

    /** Halo breathing swing cap (≤ .08). */
    const val glowBreathSwing = 0.08f

    /** The connecting/rate arc radius inset from the rim: 17dp on the 220dp face. */
    const val arcRadiusInsetDp = 17f

    /** The icon frame is ~79dp and the real glyph box is ~58dp. */
    const val iconFrameDp = 79f
    const val glyphBoxDpTarget = 58f
    const val iconCanvasRatio = 0.3962264f
    const val glyphRatio = 0.28773585f

    /** The state icon's round stroke, in dp. */
    const val iconStrokeDp = 5f

    /** The icon frame size for the button diameter, in dp. */
    fun iconSizeDp(diameterDp: Float = this.diameterDp): Float = diameterDp * iconCanvasRatio

    /** The real glyph bounding-box size for the button diameter, in dp. */
    fun glyphBoxDp(diameterDp: Float = this.diameterDp): Float = diameterDp * glyphRatio

    /** The diameter for a given available height — always the same. */
    @Suppress("UNUSED_PARAMETER")
    fun diameterFor(availableHeightDp: Float): Float = diameterDp

    /** The size in a given state — the same number every time. */
    @Suppress("UNUSED_PARAMETER")
    fun sizeFor(state: ConnectionState): Float = diameterDp
}
