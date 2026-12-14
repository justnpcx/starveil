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
import androidx.compose.ui.geometry.Rect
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
 * 204dp, always. N round power state machine:
 * - Disconnected: a light warm-grey track and a light star-blue power stroke,
 *   quiet — no breathing, no checkmark.
 * - Connecting: the arc turns around the track while the power glyph pulses.
 * - Connected: the ring lights with the four-stop brand gradient and a soft
 *   glow, the raised centre disc carries a soft shadow, and the power glyph is
 *   the brand gradient (never a checkmark).
 * - Warning/Blocked: the ring and glyph take the status colour.
 *
 * The icon is 40% of the ring's diameter with a 5dp round stroke.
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
    /** The ring's diameter. Fixed at 204dp in every state. */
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

    // Connecting: the bright arc travels around the track.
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
    val trackColor = StarveilColors.ringTrack
    val powerColor = StarveilColors.ringPower
    val connected = state == ConnectionState.CONNECTED || state == ConnectionState.WARNING

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (animations && pressed && !busy) 0.98f else 1f,
        animationSpec = if (animations) StarveilMotion.springSnappy else tween(0),
        label = "core-press",
    )

    val haloColor = when (state) {
        ConnectionState.DISCONNECTED -> trackColor
        ConnectionState.WARNING -> warnColor
        ConnectionState.BLOCKED -> errColor
        else -> StarveilBrand.blue
    }
    val iconSize = diameter * ConnectionCoreGeometry.iconRatio

    Box(
        modifier = modifier
            .width(diameter)
            .height(diameter - bottomTrim)
            .semantics { this.contentDescription = contentDescription }
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clickable(
                enabled = enabled && !busy,
                interactionSource = interaction,
                indication = null,
            ) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .size(diameter),
        ) {
            val strokeWidth = RING_STROKE.toPx()
            val outer = size.minDimension / 2
            val ringRadius = outer - strokeWidth / 2
            val ringPath = Path().apply {
                addOval(
                    Rect(
                        left = center.x - ringRadius,
                        top = center.y - ringRadius,
                        right = center.x + ringRadius,
                        bottom = center.y + ringRadius,
                    ),
                )
            }
            val statusColor = when (state) {
                ConnectionState.WARNING -> warnColor
                ConnectionState.BLOCKED -> errColor
                else -> null
            }

            when {
                state == ConnectionState.DISCONNECTED -> {
                    // Quiet standby: light warm-grey track only; the power
                    // glyph itself is the light star-blue stroke.
                    drawPath(
                        path = ringPath,
                        color = trackColor,
                        style = Stroke(strokeWidth, cap = StrokeCap.Round),
                    )
                }

                statusColor != null -> {
                    drawPath(
                        path = ringPath,
                        color = statusColor,
                        style = Stroke(strokeWidth, cap = StrokeCap.Round),
                    )
                }

                state == ConnectionState.CONNECTING || busy -> {
                    drawPath(
                        path = ringPath,
                        color = trackColor,
                        style = Stroke(strokeWidth, cap = StrokeCap.Round),
                    )
                    // The turning arc is progress, not decoration.
                    drawArc(
                        color = accent,
                        startAngle = rotation - 90f,
                        sweepAngle = 110f,
                        useCenter = false,
                        topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                        size = Size(ringRadius * 2, ringRadius * 2),
                        style = Stroke(strokeWidth, cap = StrokeCap.Round),
                    )
                }

                else -> {
                    // Connected: a soft glow under the brand-gradient ring.
                    val brush = Brush.linearGradient(
                        colors = StarveilBrand.colors,
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    )
                    drawPath(
                        path = ringPath,
                        brush = Brush.linearGradient(
                            colors = StarveilBrand.colors.map { it.copy(alpha = 0.16f) },
                            start = Offset.Zero,
                            end = Offset(size.width, size.height),
                        ),
                        style = Stroke(strokeWidth * 2.6f, cap = StrokeCap.Round),
                    )
                    drawPath(
                        path = ringPath,
                        brush = Brush.linearGradient(
                            colors = StarveilBrand.colors.map { it.copy(alpha = 0.08f) },
                            start = Offset.Zero,
                            end = Offset(size.width, size.height),
                        ),
                        style = Stroke(strokeWidth * 4.2f, cap = StrokeCap.Round),
                    )
                    drawPath(
                        path = ringPath,
                        brush = brush,
                        style = Stroke(strokeWidth, cap = StrokeCap.Round),
                    )
                }
            }
        }

        // Centre: a raised inner disc with a soft shadow; the power glyph is
        // the state, the word under it is the caption.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.offset(y = bottomTrim / 2),
        ) {
            Box(
                modifier = Modifier
                    .size(140.dp)
                    .shadow(
                        elevation = if (connected) 10.dp else 6.dp,
                        shape = CircleShape,
                        ambientColor = StarveilColors.shadowTint.copy(alpha = 0.18f),
                        spotColor = StarveilColors.shadowTint.copy(alpha = 0.18f),
                    )
                    .clip(CircleShape)
                    .background(StarveilColors.raised)
                    .border(
                        width = 1.dp,
                        color = if (connected) haloColor.copy(alpha = 0.28f) else StarveilColors.line,
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CoreStateIcon(
                        state = state,
                        rotation = rotation,
                        pulsing = pulsing,
                        pulse = pulse,
                        iconSize = iconSize,
                        connected = connected,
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
}

/**
 * The state, as a mark: one power glyph for idle/connecting/connected (never a
 * checkmark), a warning triangle for faults. 40% of the ring diameter, 5dp
 * round stroke.
 */
@Composable
private fun CoreStateIcon(
    state: ConnectionState,
    rotation: Float,
    pulsing: Boolean,
    pulse: Float,
    iconSize: Dp,
    connected: Boolean,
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

/** The ring's diameter. Fixed: the page is measured from this box. */
private val CORE_SIZE = 204.dp

/** 14dp: the ring is the page's anchor, not a hairline. */
private val RING_STROKE = 14.dp

/**
 * The ring's geometry, as a function rather than a constant buried in a
 * composable. The size never varies with state.
 */
object ConnectionCoreGeometry {

    /** The stroke, in dp. */
    const val strokeDp = 14f

    /** The diameter, in dp. */
    const val diameterDp = 204f

    /** The state icon is 40% of the ring's diameter. */
    const val iconRatio = 0.4f

    /** The state icon's round stroke, in dp. */
    const val iconStrokeDp = 5f

    /** The icon's size for the ring diameter, in dp. */
    fun iconSizeDp(diameterDp: Float = this.diameterDp): Float = diameterDp * iconRatio

    /** The diameter for a given available height — always the same. */
    @Suppress("UNUSED_PARAMETER")
    fun diameterFor(availableHeightDp: Float): Float = diameterDp

    /** The size in a given state — the same number every time. */
    @Suppress("UNUSED_PARAMETER")
    fun sizeFor(state: ConnectionState): Float = diameterDp
}
