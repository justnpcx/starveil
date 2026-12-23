package com.justnpcx.starveil.core.ui.components

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The ring's contract, as something a test can hold on to.
 *
 * What the pulse used to break is the thing worth protecting: the ring must
 * never change size, because everything below it is positioned from its box.
 *
 * [ConnectionCoreGeometry] is the part worth testing: it is the one piece of
 * the drawing other blocks depend on, and it is a pure function.
 */
class ConnectionCoreGeometryTest {

    @Test
    fun `the ring is the same size in every state`() {
        // This is the whole point of dropping the pulse. The rates, the node
        // card and the health card are all measured from this box; a state
        // change that resized it would move every one of them.
        val sizes = ConnectionState.entries.map { ConnectionCoreGeometry.sizeFor(it) }
        assertEquals(
            "the ring's box must not depend on the state",
            1,
            sizes.distinct().size,
        )
    }

    @Test
    fun `the button is 220dp on every screen`() {
        // One size (Z12). The design is measured from this box, so a button
        // that grows with the viewport makes the layout different on every device.
        assertEquals(220f, ConnectionCoreGeometry.diameterDp)
        assertEquals(220f, ConnectionCoreGeometry.diameterFor(availableHeightDp = 900f))
        assertEquals(220f, ConnectionCoreGeometry.diameterFor(availableHeightDp = 700f))
    }

    @Test
    fun `a short landscape window shrinks the ring to 52 percent of its height`() {
        // E-A7: portrait keeps Ø220; only when the window is too short for the
        // halo + node row does the ring shrink to 52% of the window height.
        assertEquals(220f, ConnectionCoreGeometry.diameterFor(availableHeightDp = 430f))
        assertEquals(208f, ConnectionCoreGeometry.diameterFor(availableHeightDp = 400f), 0.01f)
        assertEquals(187.2f, ConnectionCoreGeometry.diameterFor(availableHeightDp = 360f), 0.01f)
        assertEquals(52f, ConnectionCoreGeometry.diameterFor(availableHeightDp = 100f), 0.01f)
        assertEquals(220f, ConnectionCoreGeometry.diameterFor(availableHeightDp = 0f))
        assertEquals(0.52f, ConnectionCoreGeometry.heightFraction, 0.0001f)
    }

    @Test
    fun `the footprint follows the diameter while keeping the glow reserve`() {
        assertEquals(256f, ConnectionCoreGeometry.footprintHeightFor(220f), 0.01f)
        assertEquals(256f, ConnectionCoreGeometry.footprintWidthFor(220f), 0.01f)
        assertEquals(208f + 36f, ConnectionCoreGeometry.footprintHeightFor(208f), 0.01f)
        assertEquals(208f + 36f, ConnectionCoreGeometry.footprintWidthFor(208f), 0.01f)
        assertEquals(4f, ConnectionCoreGeometry.focusRingExtraDp, 0.01f)
    }

    @Test
    fun `the halo has a constant 256 by 256 reserved footprint`() {
        assertEquals(256f, ConnectionCoreGeometry.footprintWidthDp)
        assertEquals(256f, ConnectionCoreGeometry.footprintHeightDp)
        assertEquals(18f, ConnectionCoreGeometry.glowReserveXDp)
        assertEquals(18f, ConnectionCoreGeometry.glowReserveYDp)
        assertEquals(220f + 2f * ConnectionCoreGeometry.glowReserveYDp, ConnectionCoreGeometry.footprintHeightDp)
        assertEquals(220f + 2f * ConnectionCoreGeometry.glowReserveXDp, ConnectionCoreGeometry.footprintWidthDp)
        assertEquals(256f, ConnectionCoreGeometry.haloDiameterDp)
        assertEquals(18f, ConnectionCoreGeometry.haloRadiusExtraDp)
    }

    @Test
    fun `the halo alphas and breathing swing are pinned`() {
        assertEquals(0.28f, ConnectionCoreGeometry.glowAlphaOuter, 0.0001f)
        assertEquals(0.24f, ConnectionCoreGeometry.glowAlphaMiddle, 0.0001f)
        assertEquals(0.16f, ConnectionCoreGeometry.glowAlphaInner, 0.0001f)
        assertTrue(ConnectionCoreGeometry.glowBreathSwing <= 0.08f)
        assertEquals(0.08f, ConnectionCoreGeometry.glowBreathSwing, 0.0001f)
    }

    @Test
    fun `the icon frame is 87dp and the glyph box is 63dp`() {
        assertEquals(79f, ConnectionCoreGeometry.iconFrameDp)
        assertEquals(58f, ConnectionCoreGeometry.glyphBoxDpTarget)
        assertEquals(5f, ConnectionCoreGeometry.iconStrokeDp)
        // Ratios are unchanged from Z6; at Ø220 the frame is 87.2dp and the
        // glyph box 63.3dp.
        assertEquals(87f, ConnectionCoreGeometry.iconSizeDp(), 0.5f)
        assertEquals(63f, ConnectionCoreGeometry.glyphBoxDp(), 0.5f)
        assertEquals(220f - 2f * ConnectionCoreGeometry.arcRadiusInsetDp, 186f)
    }

    @Test
    fun `the rate arc anchors are the logarithmic table`() {
        // 0 / 1 KB / 100 KB / 1 MB / 10 MB / 100 MB → 0 / ~11 / ~72 / ~108 / ~144 / 180°.
        assertEquals(0f, rateArcSweepDegrees(0L), 0.01f)
        assertEquals(11f, rateArcSweepDegrees(1024L), 1f)
        assertEquals(72f, rateArcSweepDegrees(100L * 1024L), 1f)
        assertEquals(108f, rateArcSweepDegrees(1024L * 1024L), 1f)
        assertEquals(144f, rateArcSweepDegrees(10L * 1024L * 1024L), 1f)
        assertEquals(180f, rateArcSweepDegrees(100L * 1024L * 1024L), 0.01f)
    }

    @Test
    fun `the rate arc has a dead zone below one kilobyte per second`() {
        assertEquals(0f, rateArcFraction(0L), 0f)
        assertEquals(0f, rateArcFraction(512L), 0f)
        assertEquals(0f, rateArcSweepDegrees(512L), 0f)
        assertEquals(0f, rateArcFraction(1023L), 0f)
    }

    @Test
    fun `the rate arc directions and tween are fixed`() {
        // Downlink clockwise (+), uplink counter-clockwise (−), 180° each max.
        assertEquals(1f, RATE_ARC_DOWN_DIRECTION)
        assertEquals(-1f, RATE_ARC_UP_DIRECTION)
        assertEquals(180f, RATE_ARC_MAX_SWEEP_DEGREES)
        assertEquals(-90f, RATE_ARC_START_ANGLE)
        // M1: the arc uses the Motion medium token (300ms).
        assertEquals(300, RATE_ARC_TWEEN_MS)
        assertEquals(1024L, RATE_ARC_DEAD_ZONE_BYTES_PER_SEC)
    }

    @Test
    fun `the rate arc saturates rather than overflowing`() {
        assertEquals(180f, rateArcSweepDegrees(Long.MAX_VALUE), 0.01f)
        assertEquals(1f, rateArcFraction(Long.MAX_VALUE), 0f)
    }

}

/** The runtime half: every state has to draw, not just compile. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ConnectionCoreRenderTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `every state draws and the change between them is picked up`() {
        val state = mutableStateOf(ConnectionState.DISCONNECTED)
        rule.setContent {
            ConnectionCore(
                state = state.value,
                onClick = {},
                contentDescription = state.value.name,
                label = state.value.name,
            )
        }

        // Driven through one composition rather than one per state: the switch
        // is the thing that breaks, so it is the thing being exercised.
        for (candidate in ConnectionState.entries) {
            state.value = candidate
            rule.onNodeWithContentDescription(candidate.name).assertExists()
        }
    }
}
