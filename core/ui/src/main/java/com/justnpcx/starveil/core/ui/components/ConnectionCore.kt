package com.justnpcx.starveil.core.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale
import kotlin.math.PI
import kotlin.math.cos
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
 * The power glyph is the only mark in the middle: ink2 stroke when idle, a
 * transient rotating theme-colour arc (inside the face, never on the edge)
 * plus a pulsing glyph while connecting, and the theme accent with a
 * single-colour breathing halo when connected. The glyph's real bounding box is ~29% of the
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
    bottomTrim: Dp = StarveilSpacing.none,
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

    val motionScale = effectiveMotionScale()
    val animations = motionScale > 0f
    val live = resumed && animations
    val spinning = live && animations && (state == ConnectionState.CONNECTING || busy)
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
                animation = Motion.linear(Motion.loop, motionScale),
                repeatMode = RepeatMode.Restart,
            ),
        )
    }

    // Connecting: the power glyph pulses on the same 1200ms period as the arc:
    // alpha 0.6↔1.0, a sine (M2-5). Reduced motion never starts the loop.
    val pulsePhase: Float = if (animations) {
        val pulseTransition = rememberInfiniteTransition(label = "core-pulse")
        val phase by pulseTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = Motion.linear(Motion.loop, motionScale),
                repeatMode = RepeatMode.Restart,
            ),
            label = "core-pulse-value",
        )
        phase
    } else {
        0f
    }
    val pulse = if (animations) (0.5f - 0.5f * cos(2.0 * PI * pulsePhase)).toFloat() else 1f

    // Connected: the halo settles once on long+enter and then stays still;
    // WARNING/BLOCKED settle the same way in their own semantic colour.
    // Disconnect fades it on exit(long) = 315ms.
    val glowSettle = remember { Animatable(if (glowing) 1f else 0f) }
    LaunchedEffect(glowing, motionScale) {
        if (!animations) {
            glowSettle.snapTo(if (glowing) 1f else 0f)
            return@LaunchedEffect
        }
        if (glowing) {
            glowSettle.animateTo(1f, Motion.enter(Motion.long, motionScale))
        } else {
            glowSettle.animateTo(0f, Motion.exit(Motion.long, motionScale))
        }
    }
    val glowOpacity = glowSettle.value
    // Connecting: the halo fades in while the arc rotates.
    val connectFade by animateFloatAsState(
        targetValue = if (state == ConnectionState.CONNECTING || busy) 1f else 0f,
        animationSpec = Motion.standard(if (live) Motion.medium else 0, motionScale),
        label = "core-connect-glow",
    )
    // Rate arcs: tween on the medium token; reduced motion jumps without a tween.
    val downSweep by animateFloatAsState(
        targetValue = if (state == ConnectionState.CONNECTED) {
            rateArcSweepDegrees(downlinkBytesPerSec)
        } else {
            0f
        },
        animationSpec = Motion.standard(if (live) RATE_ARC_TWEEN_MS else 0, motionScale),
        label = "core-rate-down",
    )
    val upSweep by animateFloatAsState(
        targetValue = if (state == ConnectionState.CONNECTED) {
            rateArcSweepDegrees(uplinkBytesPerSec)
        } else {
            0f
        },
        animationSpec = Motion.standard(if (live) RATE_ARC_TWEEN_MS else 0, motionScale),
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
    // Z13 §9.3: idle/loading power is neutral ink2; connecting/connected use
    // the theme accent.
    val powerColor = StarveilColors.ink2
    val isDark = StarveilColors.isDark
    val faceTop = StarveilColors.ringFaceTop
    val faceMid = StarveilColors.ringFaceMid
    val faceBottom = StarveilColors.ringFaceBottom
    val ringBorder = StarveilColors.ringBorder
    val faceTint = StarveilColors.ringFaceTint
    val faceGlow = StarveilColors.ringFaceGlow
    val glossColor = Color.White.copy(alpha = if (isDark) 0.10f else 0.26f)
    val connected = state == ConnectionState.CONNECTED || state == ConnectionState.WARNING

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    LaunchedEffect(pressed) {
        if (pressed && enabled && !busy && animations) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        }
    }
    val pressScale by animateFloatAsState(
        targetValue = if (animations && pressed && !busy) Motion.scaleRing else 1f,
        animationSpec = Motion.enter(Motion.accept, motionScale),
        label = "core-press",
    )
    // Disconnect returns the word and glyph to ink2 on short+standard.
    val wordColor by animateColorAsState(
        targetValue = when (state) {
            ConnectionState.BLOCKED -> errColor
            ConnectionState.DISCONNECTED -> StarveilColors.ink2
            else -> StarveilColors.ink
        },
        animationSpec = Motion.standard(if (live) Motion.short else 0, motionScale),
        label = "core-word-color",
    )
    val glyphColor by animateColorAsState(
        targetValue = when (state) {
            ConnectionState.DISCONNECTED -> powerColor
            ConnectionState.WARNING -> warnColor
            ConnectionState.BLOCKED -> errColor
            else -> accent
        },
        animationSpec = Motion.standard(if (live) Motion.short else 0, motionScale),
        label = "core-glyph-color",
    )
    val iconCanvasSize = diameter * ConnectionCoreGeometry.iconCanvasRatio
    // E-A7: the reserved footprint follows the ring diameter (220 → 256,
    // i.e. the face plus the 18dp halo reserve on each side).
    val footprintWidth = ConnectionCoreGeometry.footprintWidthFor(diameter.value).dp
    val footprintHeight = ConnectionCoreGeometry.footprintHeightFor(diameter.value).dp
    val shadowTint = StarveilColors.shadowTint

    Box(
        modifier = modifier
            .width(footprintWidth)
            .height(footprintHeight - bottomTrim)
            .semantics {
                this.contentDescription = contentDescription
            }
            .combinedClickable(
                // E-A2: busy stays focusable (D-pad can still land on the ring)
                // while the tap does nothing; disabled is not focusable.
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onLongClick = if (busy) null else onLongClick,
                onClick = { if (!busy) onClick() },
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
            val shadowRadius = (buttonRadius + StarveilSpacing.coreShadowSpread.toPx()).coerceAtMost(maxRadius)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        shadowTint.copy(alpha = shadowAlpha),
                        shadowTint.copy(alpha = shadowAlpha * 0.45f),
                        Color.Transparent,
                    ),
                    center = Offset(center.x, center.y + StarveilSpacing.hairline.toPx()),
                    radius = shadowRadius,
                ),
                radius = shadowRadius,
                center = Offset(center.x, center.y + StarveilSpacing.hairline.toPx()),
            )
            if (glowing) {
                // Z12 halo: radius = face radius + 18dp (Ø256 box), soft
                // radial falloff, pinned alphas .28 / .24 / .16. The radius is
                // fixed; only the alpha breathes, by at most 8%.
                val glowRadius = (buttonRadius + ConnectionCoreGeometry.haloRadiusExtraDp.dp.toPx())
                    .coerceAtMost(maxRadius)
                val colors = when (state) {
                    ConnectionState.WARNING -> listOf(
                        warnColor.copy(alpha = 0.28f * glowOpacity),
                        warnColor.copy(alpha = 0.10f * glowOpacity),
                        Color.Transparent,
                    )
                    ConnectionState.BLOCKED -> listOf(
                        errColor.copy(alpha = 0.20f * glowOpacity),
                        errColor.copy(alpha = 0.08f * glowOpacity),
                        Color.Transparent,
                    )
                    // Z13 amendment 6: the halo is a single-colour gradient
                    // of the selected theme accent (alpha layers only).
                    else -> listOf(
                        accent.copy(
                            alpha = ConnectionCoreGeometry.glowAlphaOuter * glowOpacity,
                        ),
                        accent.copy(
                            alpha = ConnectionCoreGeometry.glowAlphaMiddle * glowOpacity,
                        ),
                        accent.copy(
                            alpha = ConnectionCoreGeometry.glowAlphaInner * glowOpacity,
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
            // Connecting: theme halo fades in while the arc rotates.
            if (state == ConnectionState.CONNECTING || busy) {
                if (connectFade > 0f) {
                    val glowRadius = (buttonRadius + ConnectionCoreGeometry.haloRadiusExtraDp.dp.toPx())
                        .coerceAtMost(maxRadius)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accent.copy(
                                    alpha = ConnectionCoreGeometry.glowAlphaOuter * connectFade,
                                ),
                                accent.copy(
                                    alpha = ConnectionCoreGeometry.glowAlphaMiddle * connectFade,
                                ),
                                accent.copy(
                                    alpha = ConnectionCoreGeometry.glowAlphaInner * connectFade,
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
            // E-A2: D-pad focus is an accent ring hugging the face's outer
            // edge (face radius + 4dp, 2dp stroke), not a rectangle around
            // the 256dp footprint.
            if (focused && enabled) {
                drawCircle(
                    color = accent,
                    radius = buttonRadius + ConnectionCoreGeometry.focusRingExtraDp.dp.toPx(),
                    style = Stroke(
                        width = StarveilSpacing.focusRingStroke.toPx(),
                    ),
                )
            }
        }

        // The one solid button face.
        Box(
            modifier = Modifier
                .size(diameter)
                .offset(y = (if (pressed) StarveilSpacing.hairline else StarveilSpacing.none) - bottomTrim / 2)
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
                        colors = listOf(faceTint, Color.Transparent),
                        center = center,
                        radius = radius * 0.78f,
                    ),
                    radius = radius,
                )
                // Layer 3: bottom pink glow.
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(faceGlow, Color.Transparent),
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
                    radius = radius - StarveilSpacing.hairline.toPx() / 2f,
                    style = Stroke(StarveilSpacing.hairline.toPx()),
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
                        style = Stroke(StarveilSpacing.homeRingStroke.toPx(), cap = StrokeCap.Round),
                    )
                }
                // Connected: two mirrored rate arcs on the same track, each
                // capped at 180°; down starts at the top clockwise, up at the
                // top counter-clockwise. Dead zone under 1 KB/s draws nothing.
                if (state == ConnectionState.CONNECTED) {
                    val arcTopLeft = Offset(center.x - arcRadius, center.y - arcRadius)
                    val arcSize = Size(arcRadius * 2f, arcRadius * 2f)
                    val arcStyle = Stroke(StarveilSpacing.homeRingStroke.toPx(), cap = StrokeCap.Round)
                    // Z13 §8.3: functional emphasis is one colour — the
                    // selected theme accent. The brand gradient stays on the
                    // halo and brand marks only.
                    val downColor = accent
                    val upColor = accent.copy(alpha = 0.55f)
                    if (downSweep > 0.01f) {
                        drawArc(
                            color = downColor,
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
                            color = upColor,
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
                    glyphColor = glyphColor,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.coreFooterGap))
                Crossfade(
                    targetState = label,
                    animationSpec = Motion.standard(if (live) Motion.micro else 0, motionScale),
                    label = "core-label",
                ) { word ->
                    Text(
                        text = word,
                        style = StarveilType.ringStateWord,
                        color = wordColor,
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
    glyphColor: Color,
) {
    val accent = StarveilColors.accent
    val err = StarveilColors.err
    val warn = StarveilColors.warn
    val pulseScale = if (pulsing) 0.94f + 0.06f * pulse else 1f
    // M2-5: power pulse alpha 0.6↔1.0 on the arc's 1200ms period.
    val pulseAlpha = if (pulsing) 0.6f + 0.4f * pulse else 1f
    Canvas(
        modifier = Modifier
            .size(iconSize)
            .graphicsLayer {
                scaleX = pulseScale
                scaleY = pulseScale
                alpha = pulseAlpha
            },
    ) {
        val stroke = StarveilSpacing.coreGlowStroke.toPx()
        when (state) {
            ConnectionState.CONNECTED -> drawPowerGlyph(
                color = glyphColor,
                brush = null,
                stroke = stroke,
            )

            ConnectionState.CONNECTING -> drawPowerGlyph(
                color = glyphColor,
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
private val CORE_SIZE = StarveilSpacing.coreSize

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
 * Rate arc tween duration. M1: no bare duration outside the Motion ruler, so
 * the arc uses the medium token (300ms) with the standard curve.
 */
const val RATE_ARC_TWEEN_MS = Motion.medium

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

    /** Pinned halo alpha layers of the one theme accent, soft falloff, no hard ring. */
    const val glowAlphaOuter = 0.28f
    const val glowAlphaMiddle = 0.24f
    const val glowAlphaInner = 0.16f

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

    /** E-A7: the ring shrinks to 52% of a short (landscape) window, never above 220. */
    const val heightFraction = 0.52f

    /** E-A2: focus ring sits 4dp outside the face edge. */
    const val focusRingExtraDp = 4f

    /** The diameter for a given available height: min(220, height × 0.52). */
    fun diameterFor(availableHeightDp: Float): Float =
        if (availableHeightDp <= 0f) {
            diameterDp
        } else {
            minOf(diameterDp, availableHeightDp * heightFraction)
        }

    /** The reserved halo box for a ring diameter: face + 18dp each side. */
    fun footprintWidthFor(diameterDp: Float): Float = diameterDp + 2f * glowReserveXDp
    fun footprintHeightFor(diameterDp: Float): Float = diameterDp + 2f * glowReserveYDp

    /** The size in a given state — the same number every time. */
    @Suppress("UNUSED_PARAMETER")
    fun sizeFor(state: ConnectionState): Float = diameterDp
}
