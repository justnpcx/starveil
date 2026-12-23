package com.justnpcx.starveil.core.ui.theme

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import com.justnpcx.starveil.core.ui.util.SwipeDelete
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** M1: the Motion ruler is the single source every duration and curve comes from. */
class MotionTest {

    @Test
    fun `durations are the pinned token values`() {
        assertEquals(80, Motion.press)
        assertEquals(100, Motion.accept)
        assertEquals(120, Motion.micro)
        assertEquals(150, Motion.colorSync)
        assertEquals(200, Motion.short)
        assertEquals(300, Motion.medium)
        assertEquals(450, Motion.long)
        assertEquals(1200, Motion.loop)
    }

    @Test
    fun `exit is enter times 0_7 rounded`() {
        assertEquals(56, Motion.exitMs(Motion.press))
        assertEquals(70, Motion.exitMs(Motion.accept))
        assertEquals(84, Motion.exitMs(Motion.micro))
        assertEquals(105, Motion.exitMs(Motion.colorSync))
        assertEquals(140, Motion.exitMs(Motion.short))
        assertEquals(210, Motion.exitMs(Motion.medium))
        assertEquals(315, Motion.exitMs(Motion.long))
    }

    @Test
    fun `stagger is min of index times 25 and 100`() {
        assertEquals(25, Motion.staggerStep)
        assertEquals(100, Motion.staggerCap)
        assertEquals(0, Motion.staggerDelay(0))
        assertEquals(25, Motion.staggerDelay(1))
        assertEquals(50, Motion.staggerDelay(2))
        assertEquals(75, Motion.staggerDelay(3))
        assertEquals(100, Motion.staggerDelay(4))
        assertEquals(100, Motion.staggerDelay(10))
        assertEquals(0, Motion.staggerDelay(-3))
        assertEquals(100, Motion.nameDelay)
    }

    @Test
    fun `springs and alpha tokens are pinned`() {
        val star: SpringSpec<Float> = Motion.springStar
        val ret: SpringSpec<Float> = Motion.springReturn
        assertEquals(0.6f, star.dampingRatio, 0.0001f)
        assertEquals(500f, star.stiffness, 0.0001f)
        assertEquals(0.9f, ret.dampingRatio, 0.0001f)
        assertEquals(450f, ret.stiffness, 0.0001f)
        assertEquals(0.32f, Motion.scrim, 0.0001f)
        assertEquals(0.6f, Motion.fadeDim, 0.0001f)
        assertEquals(0.92f, Motion.scaleTab, 0.0001f)
        assertEquals(0.85f, Motion.scaleStar, 0.0001f)
        assertEquals(0.9f, Motion.scaleUnstar, 0.0001f)
        assertEquals(0.97f, Motion.scaleRing, 0.0001f)
        assertEquals(0.98f, Motion.scaleLongPressRow, 0.0001f)
    }

    @Test
    fun `reduced motion maps the system scale`() {
        assertEquals(0f, Motion.durationScale(0f), 0f)
        assertEquals(0f, Motion.durationScale(-1f), 0f)
        assertEquals(0f, Motion.durationScale(Float.NaN), 0f)
        assertEquals(0.5f, Motion.durationScale(0.5f), 0f)
        assertEquals(1f, Motion.durationScale(1f), 0f)
        assertEquals(1.5f, Motion.durationScale(1.5f), 0f)
        assertEquals(2f, Motion.durationScale(3f), 0f)
    }

    @Test
    fun `duration scales and snaps at zero`() {
        assertEquals(0, Motion.duration(Motion.short, 0f))
        assertEquals(100, Motion.duration(Motion.short, 0.5f))
        assertEquals(200, Motion.duration(Motion.short, 1f))
        assertEquals(400, Motion.duration(Motion.short, 2f))
    }

    @Test
    fun `enter exit and standard specs use the three curves`() {
        val enter: TweenSpec<Float> = Motion.enter(Motion.medium, 1f)
        assertEquals(300, enter.durationMillis)
        assertSame(Motion.enterCurve, enter.easing)
        val exit: TweenSpec<Float> = Motion.exit(Motion.short, 1f)
        assertEquals(140, exit.durationMillis)
        assertSame(Motion.exitCurve, exit.easing)
        val standard: TweenSpec<Float> = Motion.standard(Motion.colorSync, 1f)
        assertEquals(150, standard.durationMillis)
        assertSame(Motion.standardCurve, standard.easing)
        val linear: TweenSpec<Float> = Motion.linear(Motion.loop, 1f)
        assertEquals(1200, linear.durationMillis)
        assertEquals(androidx.compose.animation.core.LinearEasing, linear.easing)
    }

    @Test
    fun `springs snap to zero under reduced motion`() {
        val snapped: androidx.compose.animation.core.AnimationSpec<Float> =
            Motion.springOrSnap(Motion.springStar, 0f)
        assertTrue(snapped is TweenSpec<*>)
        assertEquals(0, (snapped as TweenSpec<*>).durationMillis)
        val kept = Motion.springOrSnap(Motion.springStar, 1f)
        assertSame(Motion.springStar, kept)
    }

    @Test
    fun `swipe delete judgement uses the 72dp threshold and 30 degree cone`() {
        assertEquals(72f, SwipeDelete.thresholdDp, 0f)
        assertEquals(24f, SwipeDelete.edgeWidthDp, 0f)
        assertEquals(30f, SwipeDelete.maxAngleDeg, 0f)
        assertTrue(SwipeDelete.crossesThreshold(72f))
        assertTrue(SwipeDelete.crossesThreshold(-72f))
        assertFalse(SwipeDelete.crossesThreshold(71.9f))
        assertTrue(SwipeDelete.shouldSwipeDelete(dx = -80f, dy = 0f, startXDp = 40f, widthDp = 328f))
        assertFalse(SwipeDelete.shouldSwipeDelete(dx = 80f, dy = 0f, startXDp = 40f, widthDp = 328f))
        assertFalse(SwipeDelete.shouldSwipeDelete(dx = -80f, dy = 60f, startXDp = 40f, widthDp = 328f))
        assertFalse(SwipeDelete.shouldSwipeDelete(dx = -80f, dy = 0f, startXDp = 10f, widthDp = 328f))
        // RTL mirrors the direction and the edge.
        assertTrue(SwipeDelete.shouldSwipeDelete(dx = 80f, dy = 0f, startXDp = 200f, widthDp = 328f, isRtl = true))
        assertFalse(SwipeDelete.shouldSwipeDelete(dx = -80f, dy = 0f, startXDp = 200f, widthDp = 328f, isRtl = true))
        assertFalse(SwipeDelete.shouldSwipeDelete(dx = 80f, dy = 0f, startXDp = 310f, widthDp = 328f, isRtl = true))
        assertEquals(0.577f, SwipeDelete.angleLimitTan(), 0.001f)
        // The default tween helper stays available for callers.
        assertEquals(0, tween<Float>(0).durationMillis)
    }
}
