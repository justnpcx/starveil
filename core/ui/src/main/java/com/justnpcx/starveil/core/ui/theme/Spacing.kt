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
    /** 0dp — "no inset", named so a caller never writes a bare zero. */
    val none = 0.dp

    /** 2dp — the hairline gap between two lines of one row. */
    val xxs = 2.dp

    /** 56dp — the one data-row and entry-row height. */
    val rowHeight = 56.dp

    /** 48dp — the platform's minimum touch target. */
    val touchTarget = 48.dp

    /** 96dp — a detail sheet's label column. */
    val detailLabel = 96.dp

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

    /** The floating dock's height, above the system gesture inset. */
    val dockHeight = 66.dp

    /** The air a page keeps between its last row and the bar. */
    val navContentInset = 12.dp

    /**
     * The widest a column of prose may get.
     *
     * On a phone this never binds (360dp is narrower); on a 1080p TV the page
     * is ~960dp wide, and a policy paragraph set across all of it is a line
     * nobody can track back to its start. Long-form pages cap their text
     * column at this measure and centre it.
     */
    val readingWidth = 640.dp

    /** A card's own inset: text starts 16dp inside it. */
    val cardInset = lg

    /** From a group's caption to its first card. */
    val groupTitleToCard = sm

    /**
     * The only two gaps allowed between cards.
     *
     * [cardGap] is between two cards of the same group; [groupGap] is from a
     * group's last card to the next group's first card. A screen that wants a
     * third value is a screen with a grouping problem, not a spacing one.
     */
    val cardGap = 12.dp
    val groupGap = 16.dp

    /** An entry row and a data row are the same height. */
    val entryRowHeight = rowHeight

    /** The bento tile's fixed height on the home page (118dp prototype, tightened to content). */
    val tileHeight = 110.dp

    /** A reading pill's fixed width, on every page. */
    val pillWidth = 64.dp

    /** A compact row action's width; its height stays the 48dp touch target. */
    val compactActionWidth = 36.dp

    /** A connection's status word column. */
    val statusColumn = 44.dp

    /** A DNS outcome column. */
    val outcomeColumn = 88.dp
}
