package com.justnpcx.starveil.core.ui.util

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.tan

/**
 * G1: the pure judgement behind swipe-to-delete.
 *
 * A row deletes on a horizontal swipe in the reading direction's delete
 * direction: left in LTR, right in RTL. A gesture more than 30° off the
 * horizontal is a scroll, not a delete. A swipe that starts inside the system
 * back edge (24dp, mirrored in RTL) belongs to the system.
 */
object SwipeDelete {
    /** Release at or past this travel (dp) deletes; shorter rebounds. */
    const val thresholdDp = 72f

    /** The system back edge width (dp), mirrored in RTL. */
    const val edgeWidthDp = 24f

    /** A diagonal steeper than this is a scroll. */
    const val maxAngleDeg = 30f

    /** True when the gesture's direction is the delete direction. */
    fun isDeleteDirection(dx: Float, isRtl: Boolean): Boolean =
        if (isRtl) dx > 0f else dx < 0f

    /** True when the gesture is horizontal enough to be a swipe, not a scroll. */
    fun isHorizontalEnough(dx: Float, dy: Float): Boolean {
        if (dx == 0f && dy == 0f) return false
        val angle = Math.toDegrees(atan2(abs(dy), abs(dx)).toDouble())
        return angle <= maxAngleDeg
    }

    /** True when the gesture started inside the system back edge. */
    fun isSystemBackEdge(startXDp: Float, widthDp: Float, isRtl: Boolean): Boolean =
        if (isRtl) {
            startXDp >= widthDp - edgeWidthDp
        } else {
            startXDp <= edgeWidthDp
        }

    /** True when a swipe should delete: direction, angle, and not the back edge. */
    fun shouldSwipeDelete(
        dx: Float,
        dy: Float,
        startXDp: Float,
        widthDp: Float,
        isRtl: Boolean = false,
    ): Boolean = isDeleteDirection(dx, isRtl) &&
        isHorizontalEnough(dx, dy) &&
        !isSystemBackEdge(startXDp, widthDp, isRtl)

    /** True when the released travel crosses the delete threshold. */
    fun crossesThreshold(displacementDp: Float): Boolean =
        abs(displacementDp) >= thresholdDp

    /** The tangent of the allowed angle, exposed for gesture arbitration. */
    fun angleLimitTan(): Float = tan(Math.toRadians(maxAngleDeg.toDouble())).toFloat()
}
