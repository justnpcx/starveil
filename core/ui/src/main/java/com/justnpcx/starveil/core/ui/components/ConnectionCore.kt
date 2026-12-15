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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.shadow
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
 * ConnectionCore — the ring, and the one control on the home screen.
 *
 * O round: one solid material button, Ø212dp, no static track ring. The face
 * carries a soft material gradient, a lit top edge and a pressed depression.
 * The power glyph is the only mark in the middle:
 * - Disconnected: a light star-blue power stroke; quiet.
 * - Connecting: a rotating arc at the rim while the power glyph pulses.
 * - Connected: the four-stop brand gradient rim with a breathing halo, and the
 *   power glyph in the same gradient.
 * - Warning/Blocked: the status colour on the rim and glyph.
 *
 * The halo lives in a reserved 12dp ring inside the component's constant
 * footprint, so it never spills into the title or gets clipped. The footprint
 * is the same in every state.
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

    // Connecting: the arc travels around the rim.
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

    // Connected: the brand halo breathes; no state change, no size change.
    val breathTransition = rememberInfiniteTransition(label = "core-breath")
    val breath by breathTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1700, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "core-breath-value",
    )
    val glowAmount = if (!live) 0.75f else 0.55f + 0.45f * breath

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
    val faceTop = if (isDark) StarveilColors.raised else Color.White
    val faceBottom = if (isDark) StarveilColors.card else StarveilColors.raised
    val edgeHighlight = if (isDark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.72f)
    val edgeShadow = StarveilColors.shadowTint.copy(alpha = if (isDark) 0.30f else 0.16f)
    val statusColor = when (state) {
        ConnectionState.WARNING -> warnColor
        ConnectionState.BLOCKED -> errColor
        else -> null
    }
    val connected = state == ConnectionState.CONNECTED || state == ConnectionState.WARNING

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (animations && pressed && !busy) 0.97f else 1f,
        animationSpec = if (animations) StarveilMotion.springSnappy else tween(0),
        label = "core-press",
    )
    val iconSize = diameter * ConnectionCoreGeometry.iconRatio
    val reserve = ConnectionCoreGeometry.glowReserveDp.dp
    val footprint = diameter + reserve * 2

    Box(
        modifier = modifier
            .width(footprint)
            .height(footprint - bottomTrim)
            .semantics { this.contentDescription = contentDescription }
            .clickable(
                enabled = enabled && !busy,
                interactionSource = interaction,
                indication = null,
            ) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        // Halo canvas: the reserved ring around the button. It is drawn inside
        // the constant footprint, so it cannot be clipped by the page title.
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (glowing) {
                val radius = diameter.toPx() / 2f
                val outer = radius + reserve.toPx()
                val center = Offset(size.width / 2f, size.height / 2f)
                val colors = when (state) {
                    ConnectionState.WARNING -> listOf(
                        warnColor.copy(alpha = 0.34f * glowAmount),
                        warnColor.copy(alpha = 0.10f * glowAmount),
                        Color.Transparent,
                    )
                    ConnectionState.BLOCKED -> listOf(
                        errColor.copy(alpha = 0.34f * glowAmount),
                        errColor.copy(alpha = 0.10f * glowAmount),
                        Color.Transparent,
                    )
                    else -> StarveilBrand.colors.map { it.copy(alpha = 0.22f * glowAmount) } +
                        Color.Transparent
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = colors,
                        center = center,
                        radius = outer,
                    ),
                    radius = outer,
                    center = center,
                )
            }
        }

        // The one solid button face.
        Box(
            modifier = Modifier
                .size(diameter)
                .offset(y = -bottomTrim / 2)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .shadow(
                    elevation = if (connected) 18.dp else 10.dp,
                    shape = CircleShape,
                    ambientColor = StarveilColors.shadowTint.copy(alpha = if (connected) 0.24f else 0.16f),
                    spotColor = StarveilColors.shadowTint.copy(alpha = if (connected) 0.24f else 0.16f),
                )
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        colors = if (pressed) {
                            listOf(faceBottom, faceTop)
                        } else {
                            listOf(faceTop, faceBottom)
                        },
                    ),
                )
                .border(
                    width = 1.dp,
                    color = when {
                        state == ConnectionState.DISCONNECTED -> StarveilColors.line
                        connected -> StarveilColors.line.copy(alpha = 0.55f)
                        else -> StarveilColors.line
                    },
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            // Rim state, material edge highlight and pressed depression.
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = 1.5.dp.toPx()
                val r = size.minDimension / 2f - strokeWidth / 2f
                // Material edge: lit top-left, shaded bottom-right.
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = listOf(edgeHighlight, Color.Transparent, edgeShadow),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    ),
                    radius = r,
                    style = Stroke(strokeWidth),
                )
                if (pressed) {
                    // Pressed inset: a soft dark wash from the top edge.
                    drawCircle(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.10f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.04f),
                            ),
                        ),
                    )
                }
                val rimRadius = size.minDimension / 2f - 5.dp.toPx()
                when {
                    state == ConnectionState.DISCONNECTED -> Unit // no static track
                    statusColor != null -> {
                        drawCircle(
                            color = statusColor.copy(alpha = 0.85f),
                            radius = rimRadius,
                            style = Stroke(4.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                    state == ConnectionState.CONNECTING || busy -> {
                        drawArc(
                            color = accent,
                            startAngle = rotation - 90f,
                            sweepAngle = 110f,
                            useCenter = false,
                            topLeft = Offset(
                                center.x - rimRadius,
                                center.y - rimRadius,
                            ),
                            size = Size(rimRadius * 2, rimRadius * 2),
                            style = Stroke(4.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                    else -> {
                        // Connected: the brand rim breathes with its halo.
                        val brush = Brush.linearGradient(
                            colors = StarveilBrand.colors.map {
                                it.copy(alpha = 0.65f + 0.35f * glowAmount)
                            },
                            start = Offset.Zero,
                            end = Offset(size.width, size.height),
                        )
                        drawCircle(
                            brush = brush,
                            radius = rimRadius,
                            style = Stroke(4.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CoreStateIcon(
                    state = state,
                    pulsing = pulsing,
                    pulse = pulse,
                    iconSize = iconSize,
                    powerColor = powerColor,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                Crossfade(
                    targetState = label,
                    animationSpec = tween(durationMillis = if (live) 200 else 0),
                    label = "core-label",
                ) { word ->
                    Text(
                        text = word,
                        style = StarveilType.body,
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
 * checkmark), a warning triangle for faults. 40% of the button diameter, 5dp
 * round stroke.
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

/** The power glyph: an open arc at the top plus the vertical stem. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPowerGlyph(
    color: Color?,
    brush: Brush?,
    stroke: Float,
) {
    val r = size.minDimension * 0.34f
    val c = Offset(size.width / 2f, size.height * 0.56f)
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
            start = Offset(size.width / 2f, size.height * 0.10f),
            end = Offset(size.width / 2f, size.height * 0.46f),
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
            start = Offset(size.width / 2f, size.height * 0.10f),
            end = Offset(size.width / 2f, size.height * 0.46f),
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

    /** The halo reserve around the button, in dp. */
    const val glowReserveDp = 12f

    /** The constant footprint including the halo reserve. */
    const val footprintDp = diameterDp + glowReserveDp * 2

    /** The state icon is 40% of the button's diameter. */
    const val iconRatio = 0.4f

    /** The state icon's round stroke, in dp. */
    const val iconStrokeDp = 5f

    /** The icon's size for the button diameter, in dp. */
    fun iconSizeDp(diameterDp: Float = this.diameterDp): Float = diameterDp * iconRatio

    /** The diameter for a given available height — always the same. */
    @Suppress("UNUSED_PARAMETER")
    fun diameterFor(availableHeightDp: Float): Float = diameterDp

    /** The size in a given state — the same number every time. */
    @Suppress("UNUSED_PARAMETER")
    fun sizeFor(state: ConnectionState): Float = diameterDp
}
