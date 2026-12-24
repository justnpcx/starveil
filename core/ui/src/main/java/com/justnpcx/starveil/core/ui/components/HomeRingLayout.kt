package com.justnpcx.starveil.core.ui.components

import com.justnpcx.starveil.core.ui.theme.StarveilSpacing

/** E2: fixed numbers used by the landscape ring fit. */
object HomeRingDefaults {
    /** Visual name row budget (44dp visual + 2dp of the 48dp hit box overhang). */
    const val nameRowHeightDp = 46f
    /** Gap between ring visual bottom and the name row when squeezed. */
    const val squeezedGapDp = 16f
    /** The ring never shrinks below this diameter. */
    const val minDiameterDp = 96f
    /** Each fit step shrinks the ring by this much. */
    const val stepDp = 8f
    /** The handle touch box + bottom inset reserved at the bottom of the content box. */
    const val reservedBottomDp = 56f
}

/** E2: the vertical placement of the home ring, node name row and handle. */
data class HomeRingLayout(
    val diameterDp: Float,
    val ringTopDp: Float,
    val visualBottomDp: Float,
    val gapDp: Float,
    val nodeRowTopDp: Float,
    val nameRowBottomDp: Float,
    val clampedTop: Boolean,
    val shrunk: Boolean,
)

/**
 * E2: fits the ring and the node-name row into a short (landscape) window.
 *
 * Normal portrait windows keep the 1.0.11 geometry exactly: the ring is
 * centred at 42% of the window, the name row sits 32dp below the ring disk,
 * and nothing is clamped or shrunk. Only when the ring's halo top would go
 * above the content box, or the name row would run into the handle reserve
 * (56dp), the gap drops to 16dp and the diameter steps down 8dp at a time
 * (never below 96dp) until the name row bottom fits.
 */
fun homeRingLayout(
    windowHeightDp: Float,
    contentTopDp: Float,
    contentHeightDp: Float,
    nameRowHeightDp: Float = HomeRingDefaults.nameRowHeightDp,
): HomeRingLayout {
    val centerY = windowHeightDp * StarveilSpacing.homeRingCenterFraction - contentTopDp
    val initial = ConnectionCoreGeometry.diameterFor(windowHeightDp)
    val limit = contentHeightDp - HomeRingDefaults.reservedBottomDp

    fun candidate(diameter: Float, gap: Float): HomeRingLayout {
        val footprint = ConnectionCoreGeometry.footprintHeightFor(diameter)
        val rawTop = centerY - footprint / 2f
        val ringTop = rawTop.coerceAtLeast(0f)
        val visualBottom = ringTop + ConnectionCoreGeometry.glowReserveYDp + diameter
        val nodeRowTop = visualBottom + gap
        return HomeRingLayout(
            diameterDp = diameter,
            ringTopDp = ringTop,
            visualBottomDp = visualBottom,
            gapDp = gap,
            nodeRowTopDp = nodeRowTop,
            nameRowBottomDp = nodeRowTop + nameRowHeightDp,
            clampedTop = rawTop < 0f,
            shrunk = diameter < initial - 0.001f,
        )
    }

    val normal = candidate(initial, StarveilSpacing.homeNodeNameGap.value)
    if (!normal.clampedTop && normal.nameRowBottomDp <= limit) return normal

    var diameter = initial
    while (true) {
        val squeezed = candidate(diameter, HomeRingDefaults.squeezedGapDp)
        if (squeezed.nameRowBottomDp <= limit) return squeezed
        if (diameter <= HomeRingDefaults.minDiameterDp) {
            return candidate(HomeRingDefaults.minDiameterDp, HomeRingDefaults.squeezedGapDp)
        }
        diameter = maxOf(HomeRingDefaults.minDiameterDp, diameter - HomeRingDefaults.stepDp)
    }
}
