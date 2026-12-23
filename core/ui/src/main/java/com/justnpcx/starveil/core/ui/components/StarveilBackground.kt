package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.justnpcx.starveil.core.ui.theme.StarveilColors

/**
 * The page behind every page.
 *
 * A flat cool-grey base with one very faint theme-colour bloom on the home
 * page: centred at 50% width / 38% height (behind the ring centre), radius 70%
 * of the screen width, fading radially to transparent. Its alpha is 5% in the
 * light table and 7% in the dark. The colour follows the current theme, so
 * switching to moss or clay never leaves a pink or blue cast behind.
 *
 * Painted once, behind the Scaffold; every page is transparent over it.
 *
 * **Baked, not re-shaded.** The gradients are rendered into a bitmap once per
 * size and blitted afterwards — the result is identical, the cost is one
 * texture copy instead of full-screen shader passes over two million pixels.
 */
@Composable
fun StarveilBackground(
    modifier: Modifier = Modifier,
    /**
     * Whether the page carries the bloom.
     *
     * Only the home page and the welcome screen are: it is where the connection
     * card sits on something. On every other page the bloom landed under inputs
     * and behind cards and read as a stain, so those pages are a flat
     * [StarveilColors.bg].
     */
    showWash: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val bg = StarveilColors.bg
    val wash = StarveilColors.wash
    Box(
        modifier = modifier
            // Opaque base colour from the very first layout frame: the page is
            // never transparent over the black window while its content composes.
            .background(bg)
            .fillMaxSize()
            .drawWithCache {
                // Z13 §1.3: bake the wash state once per size, independent of
                // which page is showing. Switching tabs only chooses between
                // the flat page colour and the already-baked wash bitmap; no
                // whole-screen bitmap is rebuilt on the switch frame.
                val baked = bakeBackground(size = size, bg = bg, wash = wash)
                onDrawBehind {
                    drawRect(bg)
                    if (showWash) drawImage(baked)
                }
            },
        content = content,
    )
}

/** Renders the whole page background into one bitmap. */
private fun bakeBackground(
    size: Size,
    bg: Color,
    wash: Color,
): ImageBitmap {
    val width = size.width.toInt().coerceAtLeast(1)
    val height = size.height.toInt().coerceAtLeast(1)
    val bitmap = ImageBitmap(width, height)
    CanvasDrawScope().draw(
        density = Density(1f),
        layoutDirection = LayoutDirection.Ltr,
        canvas = Canvas(bitmap),
        size = Size(width.toFloat(), height.toFloat()),
    ) {
        drawRect(bg)
        // One bloom: centre 50% width / 38% height, radius 70% of the screen
        // width, radial fade to transparent. The palette carries the 5%/7% alpha.
        val center = Offset(size.width * 0.50f, size.height * 0.38f)
        val radius = size.width * 0.70f
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(0f to wash, 1f to Color.Transparent),
                center = center,
                radius = radius,
            ),
            radius = radius,
            center = center,
        )
    }
    return bitmap
}
