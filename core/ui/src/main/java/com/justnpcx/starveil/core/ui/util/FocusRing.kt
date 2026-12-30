package com.justnpcx.starveil.core.ui.util

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.Dp
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing

/**
 * A1 / Fire TV / z71 G1: a 2dp accent ring drawn 2dp outside the bounds while
 * D-pad or keyboard focus is held. The ring's corner matches the container's
 * corner and never shifts layout.
 */
fun Modifier.focusRing(focused: Boolean, radius: Dp, color: Color): Modifier =
    if (!focused) {
        this
    } else {
        drawBehind {
            drawFocusRing(radius, color)
        }
    }

/**
 * E-A2: the same visible focus ring, driven by the focus system directly.
 *
 * Unlike the interaction-source overload this works on any focusable chain
 * (clickable, toggleable, selectable, plain focusable) without the call site
 * having to remember and collect an interaction source.
 *
 * IMPORTANT: place this BEFORE the focusable modifier in the chain, e.g.
 * `Modifier.focusRing(...).clickable(...)`. Compose's FocusTargetNode only
 * notifies ancestor FocusEventModifierNodes; placed after clickable the ring
 * never hears focus and silently draws nothing.
 */
fun Modifier.focusRing(radius: Dp, color: Color): Modifier =
    this then FocusRingElement(radius, color)

private data class FocusRingElement(
    val radius: Dp,
    val color: Color,
) : ModifierNodeElement<FocusRingNode>() {
    override fun create(): FocusRingNode = FocusRingNode(radius, color)
    override fun update(node: FocusRingNode) {
        node.radius = radius
        node.color = color
    }
}

private class FocusRingNode(
    var radius: Dp,
    var color: Color,
) : Modifier.Node(), FocusEventModifierNode, DrawModifierNode {
    private var focused = false

    override fun onFocusEvent(focusState: FocusState) {
        val next = focusState.isFocused
        if (next != focused) {
            focused = next
            invalidateDraw()
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (focused) drawFocusRing(radius, color)
    }
}

private fun DrawScope.drawFocusRing(radius: Dp, color: Color) {
    val stroke = StarveilSpacing.focusRingStroke.toPx()
    val outset = StarveilSpacing.focusRingOutset.toPx()
    val half = stroke / 2f
    // Stroke is centred on the outline: place the outline half a stroke in
    // from the container edge so the ring occupies [-outset, 0].
    drawRoundRect(
        color = color,
        topLeft = Offset(-outset + half, -outset + half),
        size = Size(size.width + 2f * outset - stroke, size.height + 2f * outset - stroke),
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(stroke),
    )
}
