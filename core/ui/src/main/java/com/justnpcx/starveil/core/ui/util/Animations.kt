package com.justnpcx.starveil.core.ui.util

import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import com.justnpcx.starveil.core.ui.theme.Motion

/**
 * Whether the app may animate, for every component that would.
 *
 * One value, provided once by the theme, so a component does not each open its
 * own content observer. The default is "yes": a preview or a test that has no
 * theme still draws its final state.
 */
val LocalAnimationsEnabled = staticCompositionLocalOf { true }

/**
 * The system motion scale (A1), provided once by the theme.
 *
 * 0 = reduced motion (every token duration is zero), 0..1 = scaled down,
 * 1..2 = scaled up and capped at 2. Components pass this to [Motion]'s helpers.
 */
val LocalMotionScale = staticCompositionLocalOf { 1f }

/**
 * The motion scale a component should use: the system scale, unless the
 * composition explicitly turned animations off (tests and previews provide
 * [LocalAnimationsEnabled] = false and expect the final frame).
 */
@Composable
fun effectiveMotionScale(): Float =
    if (LocalAnimationsEnabled.current) LocalMotionScale.current else 0f

/**
 * The platform's motion scale.
 *
 * Read from the system's animation scales, which is what the accessibility
 * "remove animations" switch and the developer option both write: either one
 * at zero means the user asked for no motion, and the accessibility switch
 * zeroes all three. It is observed rather than read once — the setting can
 * change while the app is alive, and a value cached at first composition would
 * keep animating after the user turned it off.
 */
@Composable
fun rememberMotionScale(): Float {
    val resolver = LocalContext.current.contentResolver
    return produceState(initialValue = motionScale(resolver), resolver) {
        val uris = listOf(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            Settings.Global.getUriFor(Settings.Global.TRANSITION_ANIMATION_SCALE),
            Settings.Global.getUriFor(Settings.Global.WINDOW_ANIMATION_SCALE),
        )
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                value = motionScale(resolver)
            }
        }
        uris.forEach { resolver.registerContentObserver(it, false, observer) }
        awaitDispose { resolver.unregisterContentObserver(observer) }
    }.value
}

/** Whether the platform asks for motion (any of the three scales at zero = off). */
@Composable
fun rememberAnimationsEnabled(): Boolean = rememberMotionScale() > 0f

private fun motionScale(resolver: ContentResolver): Float {
    val animator = Settings.Global.getFloat(
        resolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    )
    val transition = Settings.Global.getFloat(
        resolver,
        Settings.Global.TRANSITION_ANIMATION_SCALE,
        1f,
    )
    val window = Settings.Global.getFloat(
        resolver,
        Settings.Global.WINDOW_ANIMATION_SCALE,
        1f,
    )
    // Any of the three at zero means the user asked the system for no motion;
    // the window scale covers the app-switch and dialog animations, and a
    // phone set to "remove animations" zeroes all three.
    if (animator == 0f || transition == 0f || window == 0f) return 0f
    return Motion.durationScale(animator)
}
