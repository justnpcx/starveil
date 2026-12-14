package com.justnpcx.starveil.core.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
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
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled
import com.justnpcx.starveil.core.ui.theme.StarveilType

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
 * 204dp, always. The ring is the page's anchor: the rates, the connection card
 * and the health card are measured from it, so a state change may move exactly
 * one thing — the colour. The ring is a plain circle and it does not move:
 * nothing on the edge, behind it or on its rim is animated. The only motion
 * left is the arc that turns while connecting, which is progress rather than
 * decoration, and the 3% give under a press.
 *
 * Inside the ring, top to bottom: a plate with the star, the state word, and
 * one line that says what a tap will do.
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
    /** One line under the state: what the next tap does. */
    hint: String? = null,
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

    // The theme already observes the system's animation scales and provides
    // the result; reading the local is what keeps this component from opening
    // a second content observer of its own.
    val animations = LocalAnimationsEnabled.current
    val live = resumed && animations
    val spinning = live && (state == ConnectionState.CONNECTING || busy)
    val alive = live && (state == ConnectionState.CONNECTED || state == ConnectionState.CONNECTING || busy)

    // Connecting: the bright arc that travels around the ring.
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
    val idleRing = StarveilColors.standby
    val connected = state == ConnectionState.CONNECTED || state == ConnectionState.WARNING

    // A 4s breath on the standby ring: the control is resting, not dead.
    val breathe = rememberInfiniteTransition(label = "core-breathe")
    val idleAlpha by breathe.animateFloat(
        initialValue = 0.14f,
        targetValue = 0.24f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "core-idle-alpha",
    )

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (animations && pressed && !busy) 0.98f else 1f,
        animationSpec = if (animations) StarveilMotion.springSnappy else tween(0),
        label = "core-press",
    )

    val haloColor = when (state) {
        ConnectionState.DISCONNECTED -> idleRing
        ConnectionState.WARNING -> warnColor
        ConnectionState.BLOCKED -> errColor
        else -> accent
    }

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
            val statusColor = when (state) {
                ConnectionState.WARNING -> warnColor
                ConnectionState.BLOCKED -> errColor
                else -> null
            }

            // D5: a circle, and only a circle. The path is an oval because the
            // three branches below share one shape; nothing on the edge moves.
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

            when {
                state == ConnectionState.DISCONNECTED -> {
                    // Warm, not grey: a grey ring reads as switched off. The
                    // gradient is the standby colour at 25% and the halo
                    // breathes with it.
                    val alpha = if (live) idleAlpha else 0.22f
                    drawPath(
                        path = ringPath,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                idleRing.copy(alpha = alpha),
                                idleRing.copy(alpha = alpha * 0.45f),
                            ),
                            start = Offset.Zero,
                            end = Offset(size.width, size.height),
                        ),
                        style = Stroke(strokeWidth, cap = StrokeCap.Round),
                    )
                    drawPath(
                        path = ringPath,
                        color = idleRing.copy(alpha = alpha * 0.10f),
                        style = Stroke(strokeWidth * 2.4f, cap = StrokeCap.Round),
                    )
                }

                statusColor != null ->
                    drawPath(ringPath, color = statusColor, style = Stroke(strokeWidth, cap = StrokeCap.Round))

                else -> {
                    drawPath(
                        path = ringPath,
                        brush = Brush.linearGradient(
                            colors = StarveilBrand.colors,
                            start = Offset.Zero,
                            end = Offset(size.width, size.height),
                        ),
                        style = Stroke(strokeWidth, cap = StrokeCap.Round),
                    )

                    if (spinning) {
                        drawArc(
                            brush = Brush.sweepGradient(
                                colors = listOf(Color.Transparent, Color.White, Color.Transparent),
                                center = center,
                            ),
                            startAngle = rotation - 90f,
                            sweepAngle = 100f,
                            useCenter = false,
                            topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                            size = Size(ringRadius * 2, ringRadius * 2),
                            style = Stroke(strokeWidth, cap = StrokeCap.Round),
                        )
                    }
                }
            }

        }

        // The centre is a disc, not a plate: a raised surface with a warm
        // shadow that gives the ring a body. The icon is the state; the word
        // under it is the caption.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.offset(y = bottomTrim / 2),
        ) {
            Box(
                modifier = Modifier
                    .size(140.dp)
                    .shadow(
                        elevation = 8.dp,
                        shape = CircleShape,
                        ambientColor = StarveilColors.shadowTint.copy(alpha = 0.16f),
                        spotColor = StarveilColors.shadowTint.copy(alpha = 0.16f),
                    )
                    .clip(CircleShape)
                    .background(StarveilColors.raised)
                    .border(
                        width = 1.dp,
                        color = if (connected) haloColor.copy(alpha = 0.22f) else StarveilColors.line,
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CoreStateIcon(
                        state = state,
                        rotation = rotation,
                        spinning = spinning,
                        connected = connected,
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    Crossfade(
                        targetState = label,
                        animationSpec = tween(durationMillis = if (live) 200 else 0),
                        label = "core-label",
                    ) { word ->
                        Text(
                            text = word,
                            // Small under the icon: a 20sp word did not fit a
                            // 140dp disc ("Disconne…"), and a truncated state
                            // is worse than a quiet one.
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
            if (hint != null) {
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                Crossfade(
                    targetState = hint,
                    animationSpec = tween(durationMillis = if (live) 200 else 0),
                    label = "core-hint",
                ) { line ->
                    Text(
                        text = line,
                        style = StarveilType.label,
                        color = StarveilColors.ink2,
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
 * The state, as a mark: check, turning arc, power, warning.
 *
 * Four states, four drawings — a single star in four colours made the reader
 * look at the word to know what happened. Drawn rather than icon-font glyphs
 * so the connected check can carry the brand gradient and the connecting arc
 * can turn with the ring.
 */
@Composable
private fun CoreStateIcon(
    state: ConnectionState,
    rotation: Float,
    spinning: Boolean,
    connected: Boolean,
) {
    val accent = StarveilColors.accent
    val err = StarveilColors.err
    val warn = StarveilColors.warn
    Canvas(modifier = Modifier.size(40.dp)) {
        val stroke = 3.5.dp.toPx()
        when (state) {
            ConnectionState.CONNECTED -> {
                val check = Path().apply {
                    moveTo(size.width * 0.22f, size.height * 0.52f)
                    lineTo(size.width * 0.42f, size.height * 0.72f)
                    lineTo(size.width * 0.80f, size.height * 0.28f)
                }
                drawPath(
                    path = check,
                    brush = Brush.linearGradient(
                        colors = StarveilBrand.colors,
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    ),
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }

            ConnectionState.CONNECTING -> {
                drawArc(
                    color = accent,
                    startAngle = rotation - 90f,
                    sweepAngle = 270f,
                    useCenter = false,
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = Size(size.width - stroke, size.height - stroke),
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
                // The dot is the pulse: it sits at the arc's open end.
                val angle = Math.toRadians((rotation - 90.0 + 270.0))
                val radius = (size.minDimension - stroke) / 2f
                drawCircle(
                    color = accent,
                    radius = stroke * 0.9f,
                    center = Offset(
                        center.x + radius * kotlin.math.cos(angle).toFloat(),
                        center.y + radius * kotlin.math.sin(angle).toFloat(),
                    ),
                )
            }

            ConnectionState.DISCONNECTED -> {
                // A power glyph in the star blue, never grey.
                drawArc(
                    color = accent,
                    startAngle = -60f,
                    sweepAngle = 300f,
                    useCenter = false,
                    topLeft = Offset(size.width * 0.18f, size.height * 0.22f),
                    size = Size(size.width * 0.64f, size.height * 0.64f),
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
                drawLine(
                    color = accent,
                    start = Offset(center.x, size.height * 0.14f),
                    end = Offset(center.x, size.height * 0.46f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }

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

    /** The diameter for a given available height — always the same. */
    @Suppress("UNUSED_PARAMETER")
    fun diameterFor(availableHeightDp: Float): Float = diameterDp

    /** The size in a given state — the same number every time. */
    @Suppress("UNUSED_PARAMETER")
    fun sizeFor(state: ConnectionState): Float = diameterDp
}
