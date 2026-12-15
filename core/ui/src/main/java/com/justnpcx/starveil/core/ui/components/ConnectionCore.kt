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
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
 * O final: one Ø212dp material face, static zero track ring, no inner disc.
 * The face is a diagonal material gradient with a bevel highlight and a
 * specular gloss; a press moves the face 1dp down, scales it to 0.97 and
 * darkens the shadow in every state (including connected).
 *
 * The power glyph is the only mark in the middle: light star-blue stroke when
 * idle, a transient rotating arc (inside the face, never on the edge) plus a
 * pulsing glyph while connecting, and the four-stop brand gradient with a
 * breathing halo when connected. The glyph's real bounding box is ~40% of the
 * button diameter with a 5dp round stroke.
 *
 * The halo lives inside a constant 264×260dp reserved footprint (26dp left and
 * right, 24dp top and bottom); the drawing never leaves that box, so it does
 * not depend on a parent clip and cannot be cut by the home title.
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
    /** The button diameter. Fixed at 212dp in every state. */
    diameter: Dp = CORE_SIZE,
    /** How much of the box's bottom the drawing may overflow. */
    bottomTrim: Dp = 0.dp,
    /** A connect or disconnect is in flight. */
    busy: Boolean = false,
    /** False when a tap would do nothing — the core must not look tappable. */
    enabled: Boolean = true,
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
    val breathValue = if (live) breath else 1f
    val glowScale = 0.965f + 0.035f * breathValue
    val glowOpacity = 0.8f + 0.2f * breathValue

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
    val ringEdge = StarveilColors.ringEdgeHighlight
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
            .semantics { this.contentDescription = contentDescription }
            .clickable(
                enabled = enabled && !busy,
                interactionSource = interaction,
                indication = null,
            ) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        // Halo and shadow canvas: everything stays inside the reserved
        // 264×260dp footprint, so no parent clip can cut the glow.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val buttonRadius = diameter.toPx() / 2f
            val maxRadius = minOf(size.width, size.height) / 2f
            // Shadow: darkens on press in every state (connected included).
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
                val glowRadius = ((buttonRadius + 22.dp.toPx()) * glowScale).coerceAtMost(maxRadius)
                val colors = when (state) {
                    ConnectionState.WARNING -> listOf(
                        warnColor.copy(alpha = 0.34f * glowOpacity),
                        warnColor.copy(alpha = 0.12f * glowOpacity),
                        Color.Transparent,
                    )
                    ConnectionState.BLOCKED -> listOf(
                        errColor.copy(alpha = 0.34f * glowOpacity),
                        errColor.copy(alpha = 0.12f * glowOpacity),
                        Color.Transparent,
                    )
                    else -> listOf(
                        StarveilBrand.blue.copy(alpha = 0.24f * glowOpacity),
                        StarveilBrand.violet.copy(alpha = 0.22f * glowOpacity),
                        StarveilBrand.pink.copy(alpha = 0.14f * glowOpacity),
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
                .clip(CircleShape),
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
                // 1dp neutral border plus the outermost 2dp edge highlight
                // band; never a brand-gradient stroke ring.
                drawCircle(
                    color = ringBorder,
                    radius = radius - 0.5.dp.toPx(),
                    style = Stroke(1.dp.toPx()),
                )
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = listOf(ringEdge, Color.Transparent, ringEdge.copy(alpha = ringEdge.alpha * 0.4f)),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    ),
                    radius = radius - 1.dp.toPx(),
                    style = Stroke(2.dp.toPx()),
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
                // track ring in any state.
                if (state == ConnectionState.CONNECTING || busy) {
                    val arcRadius = radius - 18.dp.toPx()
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
                        style = StarveilType.body.copy(
                            fontSize = 16.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 2.24.sp,
                        ),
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
 * checkmark), a warning triangle for faults. The glyph's real box is ~40% of
 * the button diameter with a 5dp round stroke.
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

/** The power glyph: an open arc plus the vertical stem, ~40% of the button. */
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
private val CORE_SIZE = 212.dp

/**
 * The core's geometry, as a function rather than a constant buried in a
 * composable. The size never varies with state.
 */
object ConnectionCoreGeometry {

    /** The button diameter, in dp. */
    const val diameterDp = 212f

    /** The reserved halo footprint: 264×260dp, constant in every state. */
    const val footprintWidthDp = 264f
    const val footprintHeightDp = 260f
    const val glowReserveXDp = 26f
    const val glowReserveYDp = 24f

    /** The icon frame is 84dp and the real glyph box is ~61dp. */
    const val iconFrameDp = 84f
    const val glyphBoxDpTarget = 61f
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
