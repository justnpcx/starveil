package com.justnpcx.starveil.core.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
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
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilBrand
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilMotion
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.rememberAnimationsEnabled
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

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
 * one thing — the colour. The ring itself is drawn as a very shallow eight-lobe
 * curve, so it breathes without changing the box it occupies.
 *
 * Inside the ring, top to bottom: a plate with the star, the state word, and
 * one line that says what a tap will do. Behind the ring sit two translucent
 * halo layers that turn slowly while the tunnel is up; the rim carries a small
 * verdict badge. Both are decoration and both stop under reduced motion.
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

    val animationsEnabled = rememberAnimationsEnabled()
    val live = resumed && animationsEnabled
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

    // The halo's slow orbit. Only while the tunnel is doing something: a
    // sleeping standby ring should be still, and an animation nobody watches
    // is a battery bill. `infiniteRepeatable` rather than a while-loop so the
    // test framework's infinite-animation policy can cancel it.
    val animations = LocalAnimationsEnabled.current
    val orbit = remember { Animatable(0f) }
    LaunchedEffect(alive, animations) {
        if (!alive || !animations) {
            orbit.snapTo(0f)
            return@LaunchedEffect
        }
        orbit.animateTo(
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = StarveilMotion.HALO_PERIOD_MS,
                    easing = LinearEasing,
                ),
                repeatMode = RepeatMode.Restart,
            ),
        )
    }

    // A very small scale breath, so the connected core reads as lit rather
    // than printed. It is a draw transform, never a layout size.
    val breath = remember { Animatable(0f) }
    LaunchedEffect(live && state == ConnectionState.CONNECTED, animations) {
        if (!live || state != ConnectionState.CONNECTED || !animations) {
            breath.snapTo(0f)
            return@LaunchedEffect
        }
        breath.animateTo(
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = StarveilMotion.BREATH_PERIOD_MS,
                    easing = FastOutSlowInEasing,
                ),
                repeatMode = RepeatMode.Reverse,
            ),
        )
    }

    // The one-shot bloom on a successful connect.
    val burst = remember { Animatable(1f) }
    var lastState by remember { mutableStateOf(state) }
    LaunchedEffect(state) {
        val from = lastState
        lastState = state
        if (state != ConnectionState.CONNECTED || from == ConnectionState.CONNECTED) return@LaunchedEffect
        if (!live || !animations) return@LaunchedEffect
        burst.snapTo(0f)
        burst.animateTo(1f, tween(durationMillis = StarveilMotion.BURST_MS, easing = FastOutSlowInEasing))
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

    // D5: the ring is a circle. The eight-lobe curve it used to carry was
    // decoration on a readout; the state is told by colour and brightness,
    // and a static edge is what makes the number the thing that moves.
    val amplitude by animateFloatAsState(
        targetValue = if (!animations) 0f else when (state) {
            ConnectionState.DISCONNECTED -> 0f
            ConnectionState.CONNECTING -> 0f
            ConnectionState.CONNECTED -> 0f
            ConnectionState.WARNING -> 0f
            ConnectionState.BLOCKED -> 0f
        },
        animationSpec = if (animations) StarveilMotion.springSoft else tween(0),
        label = "core-lobes",
    )

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (animations && pressed && !busy) StarveilMotion.PRESSED_SCALE else 1f,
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
                enabled = !busy,
                interactionSource = interaction,
                indication = null,
            ) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .size(diameter)
                .graphicsLayer {
                    val b = if (live && state == ConnectionState.CONNECTED) breath.value else 0f
                    val s = 1f + 0.008f * b
                    scaleX = s
                    scaleY = s
                },
        ) {
            val strokeWidth = RING_STROKE.toPx()
            val outer = size.minDimension / 2
            val ringRadius = outer - strokeWidth / 2
            val statusColor = when (state) {
                ConnectionState.WARNING -> warnColor
                ConnectionState.BLOCKED -> errColor
                else -> null
            }

            // Aura: a soft wash inside the ring, so the shape reads as a lit
            // object rather than a line. Faint enough not to tint the plate.
            if (connected || state == ConnectionState.CONNECTING) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            haloColor.copy(alpha = if (connected) 0.10f else 0.05f),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = ringRadius,
                    ),
                    radius = ringRadius,
                    center = center,
                )
            }

            // Two halo layers behind the ring, turning against each other.
            // The fill fades out before its own edge: a flat shape would draw
            // a second ring inside the first.
            if (live) {
                val turn = orbit.value * (PI.toFloat() / 180f)
                haloLayer(
                    center = center,
                    radius = ringRadius,
                    amplitude = amplitude * 1.8f,
                    phase = turn,
                    color = haloColor.copy(alpha = if (connected) 0.10f else 0.055f),
                )
                haloLayer(
                    center = center,
                    radius = ringRadius * 0.93f,
                    amplitude = amplitude * 1.4f,
                    phase = -turn * 0.62f,
                    color = haloColor.copy(alpha = if (connected) 0.08f else 0.04f),
                )
            }

            val ringPath = lobedPath(
                center = center,
                radius = ringRadius,
                amplitude = amplitude,
                phase = orbit.value * (PI.toFloat() / 180f),
            )

            when {
                state == ConnectionState.DISCONNECTED ->
                    drawPath(ringPath, color = idleRing, style = Stroke(strokeWidth, cap = StrokeCap.Round))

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

            // The connect bloom: two rings and a ring of sparks, all inside
            // the box so nothing clips against the page.
            if (burst.value < 1f) {
                drawBurst(
                    progress = burst.value,
                    center = center,
                    ringRadius = ringRadius,
                    color = accent,
                )
            }
        }

        // The star sits on a plate: a small, lit disc that separates the mark
        // from the ring's fill and gives the centre a physical anchor.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.offset(y = bottomTrim / 2),
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .shadow(
                        elevation = 8.dp,
                        shape = CircleShape,
                        ambientColor = StarveilColors.shadowTint.copy(alpha = 0.10f),
                        spotColor = StarveilColors.shadowTint.copy(alpha = 0.10f),
                    )
                    .clip(CircleShape)
                    .background(StarveilColors.card)
                    .border(
                        width = 1.dp,
                        color = if (connected) haloColor.copy(alpha = 0.22f) else StarveilColors.line,
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                StarveilStar(
                    filled = connected,
                    hollow = if (state == ConnectionState.DISCONNECTED) idleRing else StarveilColors.ringOff,
                    size = 30.dp,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Crossfade(
                targetState = label,
                animationSpec = tween(durationMillis = if (live) 200 else 0),
                label = "core-label",
            ) { word ->
                Text(
                    text = word,
                    style = StarveilType.ringWord,
                    color = if (state == ConnectionState.BLOCKED) StarveilColors.err else StarveilColors.ink,
                    textAlign = TextAlign.Center,
                    // One word, one line. A longer translation must not turn
                    // the state into two lines inside a fixed 204dp ring.
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (hint != null) {
                Spacer(modifier = Modifier.height(4.dp))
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

        // The verdict badge rides the ring's lower-right shoulder, the one
        // place on the circle that no text inside it can reach.
        val badge = when (state) {
            ConnectionState.CONNECTED -> CoreBadge(StarveilColors.ok, StarveilIcons.Check)
            ConnectionState.WARNING -> CoreBadge(StarveilColors.warn, null)
            ConnectionState.BLOCKED -> CoreBadge(StarveilColors.err, null)
            else -> null
        }
        AnimatedVisibility(
            visible = badge != null,
            enter = scaleIn(animationSpec = StarveilMotion.springSnappy) + fadeIn(tween(160)),
            exit = fadeOut(tween(120)),
            // 0.343 is where the 45-degree rim sits on the 204dp box; the
            // offset follows the diameter so a caller that changes it keeps
            // the badge on the ring.
            modifier = Modifier.offset(x = diameter * 0.343f, y = diameter * 0.343f),
        ) {
            if (badge != null) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(badge.face)
                        .border(2.dp, StarveilColors.bg, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (badge.icon != null) {
                        Icon(
                            imageVector = badge.icon,
                            contentDescription = null,
                            tint = StarveilColors.bg,
                            modifier = Modifier.size(13.dp),
                        )
                    } else {
                        Text(
                            text = "!",
                            style = StarveilType.label.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
                            color = StarveilColors.bg,
                        )
                    }
                }
            }
        }
    }
}

private data class CoreBadge(
    val face: Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector?,
)

/** The ring's diameter. Fixed: the page is measured from this box. */
private val CORE_SIZE = 204.dp

/** 5dp, as the task book draws it. */
private val RING_STROKE = 5.dp

/**
 * A closed curve whose radius is modulated by [amplitude] over eight lobes.
 *
 * 180 samples is enough that the 204dp edge reads as a smooth curve at any
 * density, and cheap enough to rebuild on the frames the halo actually turns.
 */
private fun lobedPath(
    center: Offset,
    radius: Float,
    amplitude: Float,
    phase: Float,
    lobes: Int = 8,
): Path {
    val path = Path()
    val steps = 180
    for (i in 0..steps) {
        val theta = 2f * PI.toFloat() * i / steps
        val r = radius * (1f + amplitude * cos(lobes * theta + phase))
        val x = center.x + r * cos(theta)
        val y = center.y + r * sin(theta)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

private fun DrawScope.haloLayer(
    center: Offset,
    radius: Float,
    amplitude: Float,
    phase: Float,
    color: Color,
) {
    drawPath(
        path = lobedPath(center = center, radius = radius, amplitude = amplitude, phase = phase),
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0f to color,
                0.62f to color,
                1f to Color.Transparent,
            ),
            center = center,
            radius = radius,
        ),
    )
}

/** Two expanding rings and a ring of sparks, all fading as they travel. */
private fun DrawScope.drawBurst(
    progress: Float,
    center: Offset,
    ringRadius: Float,
    color: Color,
) {
    val fade = (1f - progress).coerceIn(0f, 1f)
    val eased = 1f - (1f - progress) * (1f - progress)
    drawCircle(
        color = color.copy(alpha = 0.22f * fade),
        radius = ringRadius * (0.72f + 0.24f * eased),
        center = center,
        style = Stroke(width = 2.dp.toPx()),
    )
    drawCircle(
        color = color.copy(alpha = 0.10f * fade),
        radius = ringRadius * (0.62f + 0.30f * eased),
        center = center,
        style = Stroke(width = 6.dp.toPx()),
    )
    val sparks = 10
    for (i in 0 until sparks) {
        val angle = 2f * PI.toFloat() * i / sparks + 0.3f
        val distance = ringRadius * (0.68f + 0.26f * eased)
        val dot = 2.2.dp.toPx() * fade
        drawCircle(
            color = color.copy(alpha = 0.55f * fade),
            radius = dot,
            center = Offset(
                center.x + distance * cos(angle),
                center.y + distance * sin(angle),
            ),
        )
    }
}

/**
 * The ring's geometry, as a function rather than a constant buried in a
 * composable. The size never varies with state.
 */
object ConnectionCoreGeometry {

    /** The stroke, in dp. */
    const val strokeDp = 5f

    /** The diameter, in dp. */
    const val diameterDp = 204f

    /** The diameter for a given available height — always the same. */
    @Suppress("UNUSED_PARAMETER")
    fun diameterFor(availableHeightDp: Float): Float = diameterDp

    /** The size in a given state — the same number every time. */
    @Suppress("UNUSED_PARAMETER")
    fun sizeFor(state: ConnectionState): Float = diameterDp
}
