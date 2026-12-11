package com.justnpcx.starveil.core.ui.theme

import androidx.compose.ui.unit.dp

/**
 * Spacing scale.
 *
 * PRD §8.2 requires no bare dp values in the UI, the same way it requires no
 * bare colours: every gap comes from here, so the whole app shares one rhythm
 * and a change lands in one place.
 *
 * Scale: 4 / 8 / 12 / 16 / 24 / 32 dp (a 4dp grid, which is what the existing
 * screens already used informally).
 */
object StarveilSpacing {
    /** 4dp — hairline gaps inside a row. */
    val xs = 4.dp

    /** 8dp — between related items. */
    val sm = 8.dp

    /** 12dp — between sub-groups. */
    val md = 12.dp

    /** 16dp — inside a block. */
    val lg = 16.dp

    /**
     * 24dp — the page margin, and the gap between sections.
     *
     * Two roles, one value on purpose: the text column starts 24dp in, and a
     * section starts 24dp below the one above it, so the page's vertical and
     * horizontal rhythm are the same number. A different value for each is how
     * a layout starts looking "nearly aligned".
     */
    val xl = 24.dp

    /** 32dp — between a section and the one after it, when it needs air. */
    val xxl = 32.dp

    /** The page's left and right margin. Named so screens stop writing 24.dp. */
    val pageMargin = xl

    /** The navigation bar's own height, above the system gesture inset. */
    val navBarHeight = 80.dp

    /** The air a page keeps between its last row and the bar. */
    val navContentInset = 12.dp
}
