package com.justnpcx.starveil.core.ui.theme

import androidx.compose.ui.unit.dp

/**
 * Spacing scale and the one ruler every page is measured against.
 *
 * PRD §8.2 requires no bare dp values in the UI, the same way it requires no
 * bare colours: every gap comes from here, so the whole app shares one rhythm
 * and a change lands in one place.
 *
 * Ruler (each value carries its source):
 * - touch target / menu row: 48dp — Material 3 and Apple HIG minimum touch target.
 * - data row / entry row: 56dp — Material 3 single-line list item, and the
 *   ceiling for two-line information compressed into one row.
 * - node card: 64dp — engineering compromise between Material's 56dp single
 *   line and 72dp two-line card; about ten cards fit a phone screen.
 * - gaps: 8 / 12 / 16dp — 8pt grid shared by Material and HIG, with 12dp as
 *   the between-cards step.
 * - card inset: 14dp — the card's horizontal text inset; group title to card
 *   8dp, group gap 16dp, card gap 12dp, page margin 16dp.
 * - bento tile: 72dp fixed, two rows; history row 48dp; button 52dp; chip 36dp.
 *
 * Scale: 2 / 4 / 8 / 12 / 16 / 24 / 32 dp. 2dp and 4dp are internal row gaps
 * (main-to-sub line is 4dp); the page rhythm itself stays on 8/12/16.
 */
object StarveilSpacing {
    /** 0dp — "no inset", named so a caller never writes a bare zero. */
    val none = 0.dp

    /** 1dp — a hairline border or divider. */
    val hairline = 1.dp

    /** 2dp — the hairline gap inside a compact measurement (unit baseline). */
    val xxs = 2.dp

    /** 56dp — the one data-row and entry-row height. */
    val rowHeight = 56.dp

    /** 48dp — the platform's minimum touch target and the height of a menu row. */
    val touchTarget = 48.dp

    /** 96dp — a detail sheet's label column. */
    val detailLabel = 96.dp

    /** 4dp — hairline gaps inside a row (including a data row's main/sub gap). */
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

    /** The page's left and right margin: 16dp. */
    val pageMargin = lg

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

    /** A card's own inset: text starts 14dp inside it. */
    val cardInset = 14.dp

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

    /** A data row's main and sub lines are 4dp apart. */
    val dataMainSubGap = xs

    /** A menu row (sheet actions) is the 48dp touch target. */
    val menuRowHeight = touchTarget

    /** An anchored overflow menu's width: fits the longest action label. */
    val menuWidth = 160.dp

    /** A node row/card is 72dp tall; the gap between cards is 8dp. */
    val nodeCardHeight = 72.dp
    val nodeCardGap = sm

    /** The flag slot at the start of a node row. */
    val nodeFlagSize = 24.dp

    /** The action target (star / overflow) at the end of a node row. */
    val nodeRowActionSize = 40.dp

    /** The latency pill inside a node row: narrower than the home tile's 64dp. */
    val nodePillWidth = 56.dp

    /** A home bento tile is 72dp tall (including border) with two fixed rows. */
    val tileHeight = 72.dp
    val tileVerticalInset = 10.dp
    val tileTopRow = 20.dp
    val tileValueRow = 32.dp

    /** The home page's recent-history row is 48dp. */
    val historyRowHeight = 48.dp

    /** Every button's height: 52dp. */
    val buttonHeight = 52.dp

    /** The empty-state placeholder block: one height on every page. */
    val emptyStateHeight = 160.dp

    /** The exit tile's status-dot column: fixed 8dp, colour only changes. */
    val exitStatusColumn = 8.dp

    /** The exit tile's meta subline: fixed 4-character slot, right aligned. */
    val exitMetaWidth = 48.dp

    /** The exit tile's right meta block: 8dp dot + 48dp text inside 78dp. */
    val exitMetaColumn = 78.dp

    /** The gap between the exit status dot and its word. */
    val exitMetaGap = 6.dp

    /** The gap between a node flag and its name in a home tile. */
    val flagGap = 5.dp

    /** A node card's protocol chip: fixed width so the address column aligns. */
    val protocolChipWidth = 44.dp

    /** The compact diagnostics input is 52dp tall (Material field tightened). */
    val inputFieldHeight = 52.dp

    /** A chip's visual capsule is 36dp; its touch target stays 48dp. */
    val chipHeight = 36.dp

    /** A reading pill's fixed width, on every page. */
    val pillWidth = 64.dp

    /** A connection's status word column. */
    val statusColumn = 44.dp

    /** A DNS outcome column. */
    val outcomeColumn = 88.dp

    /** Service availability: three fixed columns, no nested frame. */
    val serviceNameColumn = 120.dp
    val serviceStatusColumn = detailLabel
    val serviceLatencyColumn = pillWidth

    /** The order column on a rule row: wide enough for three digits. */
    val ruleOrderColumn = 34.dp

    /** A doctor problem row: icon column 24dp, action column 88dp. */
    val diagnosisIconColumn = 24.dp
    val diagnosisActionColumn = 88.dp

    /** The hub's icon bed and the divider inset that starts after it. */
    val iconBed = 40.dp

    /** A group header's reported row height (glyph-to-card stays 8±1dp). */
    val headerRowHeight = 14.dp

    // ---- Q-round home: three equal 80dp rows, 8dp apart (256dp total). ----
    /** One of the home page's three bento rows: 80dp tall in every state. */
    val homeRowHeight = 80.dp
    /** The gap between the three home rows: 8dp (ring/traffic untouched). */
    val homeRowGap = sm
    /**
     * The one icon circle on the home rows: 36dp for the node flag, the
     * history flag and the two subscription rings alike (R6).
     */
    val homeIcon = 36.dp
    /** The current-node card's icon circle. */
    val homeNodeIcon = homeIcon
    /** The subscription card's two dimension rings. */
    val homeSubIcon = homeIcon
    /** A history card's icon circle. */
    val homeHistoryIcon = homeIcon
    /** The subscription card's header line: 18dp. */
    val homeSubHeader = 18.dp
    /** The subscription card's lower dimension area: 38dp. */
    val homeSubLower = 38.dp
    /** The 6dp gap between the node name and its exit subline. */
    val homeNodeTextGap = 6.dp
    /** The refresh button's 40dp touch target (overflows the 18dp header row). */
    val homeRefreshTouch = 40.dp
    /** The refresh glyph inside that target: 16dp. */
    val homeRefreshGlyph = 16.dp
    /** The empty node circle's Nodes glyph: 20dp. */
    val homeNodeEmptyGlyph = 20.dp
    /** The subscription ring: 36dp diameter, 4.5dp stroke, 18dp icon. */
    val homeRingSize = 36.dp
    val homeRingStroke = 4.5.dp
    val homeRingIcon = 18.dp
    /**
     * The gap on both sides of the traffic row: ring → traffic 20dp and
     * traffic → node card 20dp. Constant in every connection state.
     */
    val homeTrafficGap = 20.dp
    /** The gap between the two traffic rate groups: 48dp. */
    val homeTrafficGroupGap = 48.dp
    /** The icon-to-text gap on the home rows (node, history, subscription rings): 12dp. */
    val homeIconTextGap = 12.dp
    /**
     * The subscription header's trailing text slot (update time / local
     * config): 110dp, leaving 8dp to the refresh/edit button slot (right edge
     * stays at x=314, update text left edge at x=178).
     */
    val homeSubTrailingWidth = 110.dp
    /** A history card's fixed latency pill: 52dp (the node card keeps 56dp). */
    val historyPillWidth = 52.dp
    /** The small dot column before the exit line: fixed 8dp. */
    val homeDotSize = 8.dp
}
