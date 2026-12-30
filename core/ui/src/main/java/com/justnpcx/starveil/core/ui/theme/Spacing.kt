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
 * - card inset: 14dp — the card's horizontal text inset; group label to card
 *   8dp, group gap 24dp, card gap 12dp, title slot to content 20dp, control
 *   stack 12dp, page margin 16dp.
 * - bento tile: 72dp fixed, two rows; history row 48dp; button 52dp; chip 40dp.
 *
 * Scale: 2 / 4 / 8 / 12 / 16 / 24 / 32 dp. 2dp and 4dp are internal row gaps
 * (main-to-sub line is 4dp); the page rhythm itself stays on 8/12/16.
 */
object StarveilSpacing {
    /** 0dp — "no inset", named so a caller never writes a bare zero. */
    val none = 0.dp

    /** 1dp — a hairline border or divider. */
    val hairline = 1.dp

    /** A1: the 2dp focus ring drawn around a focused control on D-pad/keyboard. */
    val focusRingStroke = 2.dp

    /** z71 G1: the focus ring sits 2dp outside the focused container's edge. */
    val focusRingOutset = 2.dp

    /** z71 G1: the focus ring's corner radius matches the 20dp card/container corner. */
    val focusRingRadiusCard = 20.dp

    /** E-A2: focus-ring corner radii matched to the component's own shape. */
    val focusRingRadiusSm = 8.dp
    val focusRingRadius = 12.dp
    val focusRingRadiusTile = 14.dp
    val focusRingRadiusLg = 16.dp
    val focusRingRadiusPill = 24.dp

    /** E-A8: the shared spinner's drawn box and stroke. */
    val spinnerSize = 18.dp
    val spinnerStroke = 2.dp

    /** 2dp — the hairline gap inside a compact measurement (unit baseline). */
    val xxs = 2.dp

    /** 60dp — a main list row's height (Z13 §3.2). */
    val rowHeight = 60.dp

    /** 56dp — a secondary page's row height (Z13 §4.2). */
    val secondaryRowHeight = 56.dp
    /** Switch thumb shadow: two soft layers under the white ball. */
    val switchShadowOuterAlpha = 0.20f
    val switchShadowInnerAlpha = 0.08f
    /** A3: the segmented pill's 2dp light-mode shadow alpha. */
    val segmentPillShadowAlpha = 0.12f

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

    /** Z13 §2: the dock's 18×2dp selected underline. */
    val dockIndicatorWidth = 18.dp
    val dockIndicatorHeight = 2.dp
    val dockIndicatorCorner = 1.dp
    /** Z13 §2.3: the 38dp gradient mask above the dock. */
    val dockFadeHeight = 38.dp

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

    /** A card's own inset: text starts 16dp inside it (Z13 §8.7). */
    val cardInset = lg

    /** D1: title slot bottom → first element top, on every titled page: 20dp. */
    val titleToContent = 20.dp

    /**
     * A (z45①): a secondary page's top bar is 52dp; the four tab pages keep
     * the 56dp [topBarHeight]. Split so the secondary rule never shrinks the
     * top-level bar.
     */
    val secondaryTopBarHeight = 52.dp

    /** z71 E1: a secondary page's bare back chevron hit box, 44×44dp. */
    val secondaryBackHitSize = 44.dp

    /**
     * A (z45①): on a secondary page the title slot bottom → first element's
     * container visual edge is 12dp. Top-level pages keep [titleToContent] 20.
     */
    val secondaryTitleToContent = 12.dp

    /** D1: a group label's bottom → its card's top: 8dp. */
    val groupLabelToCard = sm

    /** D2: a profile group name never shrinks below this while the count stays whole: 96dp. */
    val groupNameMinWidth = 96.dp

    /** D1: between adjacent controls in a control stack (search → chips → first group label): 12dp. */
    val controlStack = md

    /**
     * The only two gaps allowed between cards.
     *
     * [cardGap] is between two cards of the same group; [groupGap] is from a
     * group's last card to the next group's first card. A screen that wants a
     * third value is a screen with a grouping problem, not a spacing one.
     */
    val cardGap = 12.dp
    val groupGap = xl

    /** An entry row and a data row are the same height. */
    val entryRowHeight = rowHeight

    /** A data row's main and sub lines are 4dp apart. */
    val dataMainSubGap = xs

    /** A menu row (sheet actions) is the 48dp touch target. */
    val menuRowHeight = touchTarget

    /** An anchored overflow menu's width: fits the longest action label. */
    val menuWidth = 160.dp

    /** D (z45④): tallest a scrollable dialog text block grows before scrolling. */
    val dialogTextMaxHeight = 320.dp

    /** A node row/card is 72dp tall; the gap between cards is 8dp. */
    val nodeCardHeight = 72.dp
    val nodeCardGap = sm

    /**
     * B2: the node row's right cluster is the sum of its slots — star 34 +
     * pill 56 = 90dp (previously a fixed 124dp including the removed ⋮).
     * The old nodeRowTrailingWidth/nodeRowMenuWidth tokens are deleted.
     */
    val nodeRowStarWidth = 34.dp

    /** The flag slot at the start of a node row (kept for leading-control sizing). */
    val nodeFlagSize = 24.dp

    /** The country-code badge at the start of a node row: 32×30, corner 8dp. */
    val nodeBadgeWidth = 32.dp
    val nodeBadgeHeight = 30.dp
    val nodeBadgeCorner = 8.dp

    /** The action slot (star) in the node row right cluster: 34dp. */
    val nodeRowActionSize = 34.dp

    /** The latency pill inside a node row: narrower than the home tile's 64dp. */
    val nodePillWidth = 56.dp

    /** The trailing check slot on a node row in the site-lock dialog: 20dp. */
    val nodeCheckSlotWidth = 20.dp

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

    /** z71 F1: an empty-state card's top edge sits 96dp below the top bar. */
    val emptyStateTopInset = 96.dp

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
    /** z71 D1/D2: every form input's corner radius: 16dp. */
    val inputFieldCorner = 16.dp
    /** z71 D2: every search box is a 44dp capsule. */
    val searchFieldHeight = 44.dp

    /** A chip's visual capsule is 40dp; its touch target stays 48dp. */
    val chipHeight = 40.dp
    /** z71 A1: the nodes control row is a fixed 44dp hit height, never wraps. */
    val controlRowHeight = 44.dp
    /** z71 A1: the left group selector region: 184dp fixed, shrinks on narrow screens. */
    val controlGroupWidth = 184.dp
    /** z71 A1: each mode radio hit cell is 44dp; the pair is 88dp. */
    val controlModeItemWidth = 44.dp
    val controlModeGroupWidth = 88.dp
    /** z71 A1: gap between the group selector and the mode pair: 16dp. */
    val controlModeGap = lg
    /** z71 A1: chevron sits 4dp after the unit count. */
    val controlChevronGap = xs
    /** z71 A1: selected-mode underline: 14x2dp, 1dp corner, 6dp below baseline. */
    val controlUnderlineWidth = 14.dp
    val controlUnderlineHeight = 2.dp
    val controlUnderlineCorner = 1.dp
    val controlUnderlineGap = 6.dp
    /** z71 B1: the one line chevron's containers: 18dp inline, 20dp row-end. */
    val chevronInline = 18.dp
    val chevronRowEnd = 20.dp
    /** z71 A2/F4: gap from the control row to the first group heading: 24dp. */
    val controlToGroupHeading = groupGap
    /** z71 A2: gap from the control row to the first card in single-group state: 16dp. */
    val controlToFirstCard = lg
    /** z71 A2/F4: a group heading's row height: 13sp/18 line box. */
    val sectionHeadingHeight = 18.dp
    /** z71 F4: SSH host list heading ink → card: 16dp (an explicit per-surface exception). */
    val sshHeadingToCard = lg
    /** B (z45②): the 12×12 ink box of the control-bar group capsule's down arrow. */
    val controlArrowSize = 12.dp
    /** C (z45③): baseline pixel ink gap between adjacent DNS view tabs (14sp). */
    val dnsTabInkGap = 16.dp
    /** C (z45③): extra whitespace between the filter pair and the sort triple (ink gap +20). */
    val dnsTabWideExtra = 20.dp
    /** C (z45③): smallest base ink gap when all five tabs must still fit without scrolling. */
    val dnsTabGapMin = 8.dp
    /**
     * B (z45②): horizontal inset inside the control-bar capsules. Six rather
     * than twelve: at 360dp/en the 14sp "Auto fastest" segments plus a
     * four-character group name and its unit count only fit with this inset
     * (see the width ledger in NodeControlBar).
     */
    val controlInset = 6.dp

    /** A standalone pill action's visual capsule is 36dp; its touch target stays 48dp. */
    val pillActionHeight = 36.dp

    /** The one radio glyph: a 20dp ring with a 1.5dp stroke and a 10dp dot. */
    val radioSize = 20.dp
    val radioStroke = 1.5.dp
    val radioDot = 10.dp

    /** The five-colour selector's swatch: 30dp disc in a 48dp touch target. */
    val themeSwatchSize = 30.dp
    val themeSwatchRing = 2.dp

    /** Z15 §13 appearance previews: mini home, colour faces, custom slot. */
    val themePreviewHeight = 72.dp
    val themePreviewLargeHeight = 112.dp
    val themeSwatchFace = 24.dp
    val themeSwatchFaceSelected = 22.dp
    val themeSwatchGap = 2.dp
    val themeCheckSize = 12.dp
    val themeDashLength = 4.dp
    val themeDashGap = 3.dp
    val themeDashStroke = 1.dp
    val themePreviewDivider = 1.dp
    val themePreviewSmallWidth = 44.dp
    val themePreviewSmallHeight = 40.dp
    val themeModeRing = 2.dp
    val themeModeRingGap = 2.dp
    val themeCheckBed = 20.dp
    /** Pure-black dual previews: a 16dp check badge and a 16dp label row. */
    val themeModeBadge = 16.dp
    val themeModeLabelHeight = 16.dp

    /** E1: each pure-black option column (box + label) is 84dp wide. */
    val themeOptionColumnWidth = 84.dp
    val themeHueBarHeight = 24.dp
    val themeHueThumb = 20.dp
    val themePadHeight = 120.dp
    val themePadThumb = 16.dp
    val themeSwatchSlot = 40.dp

    /** A reading pill's fixed width, on every page. */
    val pillWidth = 64.dp

    /** A connection's status word column. */
    val statusColumn = 44.dp

    /** E1: the conclusion bar and group row chevron glyph: 18dp. */
    val dnsChevronSize = 18.dp

    /** A DNS outcome column. */
    val outcomeColumn = 88.dp

    /** Service availability: three fixed columns, no nested frame. */
    val serviceNameColumn = 120.dp
    val serviceStatusColumn = detailLabel
    val serviceLatencyColumn = pillWidth

    /** F2: the rule order disc — Ø28 at 1.0, growing with font scale up to Ø36. */
    val ruleOrderDiscSize = 28.dp
    val ruleOrderDiscMaxSize = 36.dp

    /** F2: the infinity disc's dashed rim (1dp, dash 3/2) and glyph ink height (8dp). */
    val ruleOrderDiscStroke = 1.dp
    val ruleOrderDiscDashOn = 3.dp
    val ruleOrderDiscDashOff = 2.dp
    val ruleOrderDiscInfinityInk = 8.dp

    /** A doctor problem row: icon column 24dp, action column 88dp. */
    val diagnosisIconColumn = 24.dp
    val diagnosisActionColumn = 88.dp

    /** The hub's icon bed and the divider inset that starts after it. */
    val iconBed = 40.dp

    /** A group header's reported row height (glyph-to-card stays 8±1dp). */
    val headerRowHeight = 14.dp

    /** E3: line-height vs ink-height trim for the group caption row. */
    val groupHeaderLineTrim = 2.dp

    /** E3: a value in an entry row is capped so the title keeps >= 120dp. */
    val entryRowValueMaxWidth = 118.dp

    /** B2: the entry row title never shrinks below this; a wide value yields. */
    val entryRowTitleMinWidth = 120.dp

    /** A2: per-app target stays beside the package while it fits the 164dp half column. */
    val perAppTargetInlineMaxWidth = 164.dp

    /** A2: the package column keeps at least 120dp; the target sinks instead. */
    val perAppPackageMinWidth = 120.dp

    /** E3: the log message column never gets narrower than this. */
    val logMessageColumnMin = 96.dp

    /** E3: segments at or below 64dp are "short" and never middle-ellipsized. */
    val sublineShortMaxWidth = 64.dp

    /** Small status dot beside a status label (rule set version row). */
    val statusDot = 6.dp

    // ---- Z7 home: ring core + one sunken data panel (64 / 80 / 52 rows). ----
    /** The shared top bar height for the four tab pages and secondary pages. */
    val topBarHeight = 56.dp
    /** The breathing rhythm's base logical window height: 360×800. */
    val homeBaseLogicalHeight = 800.dp
    /** Title → ring breathing room: 20dp. */
    val homeTitleToRing = 20.dp
    /** The ring zone height (Ø200 face + 20dp glow reserve top and bottom). */
    val homeRingZoneHeight = 240.dp
    /** Ring → data panel breathing room: 28dp. */
    val homeRingToPanel = 28.dp
    /** Data panel → bottom bar: 44dp at 360×800, capped at 64 on tall screens. */
    val homePanelToBottom = 44.dp
    val homePanelToBottomMax = 64.dp
    val homePanelToBottomMin = 16.dp
    /** The one data panel: 328×232, 28dp corners, sunken face, no shadow. */
    val homePanelHeight = 232.dp
    val homePanelPaddingVertical = 18.dp
    /** The panel's three rows: node 64, subscription/source 80, history 52. */
    val homeNodeRowHeight = 64.dp
    val homeSubRowHeight = 80.dp
    val homeHistoryRowHeight = 52.dp
    /** The panel hairline starts on the text line (x=62 → 48 inside the row). */
    val homePanelHairlineInset = 48.dp
    /** The node flag circle: 32dp; the history flag: 28dp. */
    val homeIcon = 32.dp
    /** The current-node row's flag circle. */
    val homeNodeIcon = homeIcon
    /** The subscription row's two dimension rings: 32dp. */
    val homeSubIcon = homeIcon
    /** A history row's flag circle: 28dp. */
    val homeHistoryIcon = 28.dp
    /** The history flag-to-text gap: 8dp (14+28+8=50). */
    val homeHistoryTextGap = sm
    /** The subscription row's header line: 18dp. */
    val homeSubHeader = 18.dp
    /** The subscription row's lower dimension area: 38dp. */
    val homeSubLower = 38.dp
    /** The 6dp gap between the node name and its exit subline. */
    val homeNodeTextGap = 6.dp
    /** The refresh/edit button's 48dp touch target (overflows the 18dp header). */
    val homeRefreshTouch = touchTarget
    /** The refresh glyph inside that target: 16dp. */
    val homeRefreshGlyph = 16.dp
    /** The empty node circle's Nodes glyph: 20dp. */
    val homeNodeEmptyGlyph = 20.dp
    /** The subscription ring: 32dp diameter, 4dp stroke, 16dp icon. */
    val homeRingSize = 32.dp
    val homeRingStroke = 4.dp
    val homeRingIcon = 16.dp
    /** The icon-to-text gap on the home rows (node, subscription, history rings): 16dp. */
    val homeIconTextGap = 16.dp
    /**
     * The subscription header's trailing text slot (update time / local
     * config): 110dp, leaving 8dp to the refresh/edit button slot (right edge
     * stays at x=314, update text left edge at x=178).
     */
    val homeSubTrailingWidth = 110.dp
    /** The node row's fixed latency pill: 50dp (other pages keep 56dp). */
    val homeNodePillWidth = 50.dp
    /** A reading pill's visual height: 20dp. */
    val homePillHeight = 20.dp
    /** The small dot column before the exit line: fixed 8dp. */
    val homeDotSize = 8.dp

    // ---- Z12.1 home: single ring + node name row + handle + info sheet. ----
    /** The ring centre sits at 42% of the window height (360×800 → y=336). */
    const val homeRingCenterFraction = 0.42f
    /** Air from the ring disk's bottom edge to the node name row: 32dp. */
    val homeNodeNameGap = 32.dp
    /** The two-line node name row's fixed height; skeleton and data share it. */
    val homeNodeNameRowHeight = 44.dp
    /** Gap between the name line and the latency line. */
    val homeNodeLatencyGap = 4.dp
    /** Z13 §6.1: name + 88dp decoration budget, clamped to 160..328dp. */
    val homeNodeNameDecorOverhead = 88.dp
    val homeNodeNameMinWidth = 160.dp
    /** The node name row's maximum width: 328dp. */
    val homeNodeNameMaxWidth = 328.dp
    /** Fading decorative line: 1dp tall, minimum 10dp wide. */
    val homeNodeLineHeight = 1.dp
    val homeNodeLineMinWidth = 10.dp
    /** The rotated diamond dot: 4×4dp. */
    val homeNodeDiamondSize = 4.dp
    /** Gap between line, diamond and the text run (diamond sits 12dp from the name). */
    val homeNodeDecorGap = 6.dp
    val homeNodeDiamondTextGap = 12.dp
    /** Loading skeleton on the node name row: 120×14dp, centred. */
    val homeNodeSkeletonWidth = 120.dp
    val homeNodeSkeletonHeight = 14.dp
    /** The handle above the dock: 36×4dp, 48dp touch target. */
    val homeHandleWidth = 36.dp
    val homeHandleHeight = 4.dp
    val homeHandleTouchHeight = touchTarget
    val homeHandleBottomInset = 8.dp
    /** Info sheet: top corner 28 (StarveilShapes.sheet), 24dp group breath. */
    val sheetGroupGap = xl
    val sheetBottomInset = xl
    val sheetSublineGap = xs
    /** Subscription progress line: 2dp, neutral ink fill on the line track. */
    val sheetProgressHeight = 2.dp
    /** Info sheet refresh button: 48dp touch, 16dp glyph. */
    val sheetRefreshTouch = touchTarget
    val sheetRefreshGlyph = homeRefreshGlyph
    /** Info sheet drag handle: 36×4dp. */
    val sheetHandleWidth = 36.dp
    val sheetHandleHeight = 4.dp
    /** Info sheet country-code column width for history rows. */
    val sheetCountryWidth = 28.dp
    /** Info sheet skeleton corner radius. */
    val sheetSkeletonCorner = xs
    /** Info sheet maximum height as a fraction of the window. */
    const val sheetMaxHeightFraction = 0.72f
    /** Info sheet translucent backdrop: raised at 92% opacity over the page. */
    const val sheetBackgroundAlpha = 0.92f
    /** Info sheet scrim dim behind the half sheet. */
    const val sheetScrimAlpha = 0.32f
    /** Downward drag distance on the info sheet that dismisses it. */
    val sheetDismissDrag = 64.dp
    /** Upward swipe distance on Home that opens the info sheet. */
    val homeSwipeUpThreshold = touchTarget

    // ---- S1 states: empty icon, inline error, cached top progress. ----
    /** The thin top progress line: always occupies this height, never jumps. */
    val topProgressHeight = 2.dp
    /** The empty-state thin neutral icon. */
    val stateIconSize = 24.dp
    /** z71 D1/D2: every warning glyph container: 20dp (24 viewport, 1.5 stroke). */
    val warningIconSize = 20.dp
    /** Log columns, shared by rows and their skeleton. */
    val logTimeColumn = 64.dp
    val logLevelColumn = 14.dp
    /** A skeleton card's placeholder height, for list cards. */
    val skeletonCardHeight = 72.dp
    /** Skeleton line heights, shared by every static placeholder. */
    val skeletonLineHeight = 10.dp
    val skeletonTitleHeight = 14.dp

    // ---- SSH pages + more-page icon bed (task book §设计律 line 44/49). ----
    /** The more-page row's icon bed: 30×30, 9dp corners. */
    val hubIconBed = 30.dp
    val hubIconBedCorner = 9.dp
    /** A list/entry row: min-height 60 (z71 G1), padding 12/16. */
    val sshRowMinHeight = 60.dp
    /** A group header row's minimum height: 32dp. */
    val sshGroupHeaderMinHeight = 32.dp
    /** Form field minimum height: 40dp; password EditText inner height: 32dp. */
    val sshFieldMinHeight = 40.dp
    val sshPasswordInputMinHeight = 32.dp
    /** Route segmented control: container 52dp / 14dp corners, segment 44dp / 11dp corners, 2dp shadow. */
    val sshSegmentContainerHeight = 52.dp
    val sshSegmentContainerCorner = 14.dp
    val sshSegmentMinHeight = 44.dp
    val sshSegmentThumbCorner = 11.dp
    val sshSegmentShadow = 2.dp
    /** Row glyphs (chevron, search icon): 18dp. */
    val sshGlyphSize = 18.dp
    /**
     * z71 G1: SSH cards take the shared 20dp card corner; dialogs take the
     * shared 20dp dialog corner; sheets take the shared top-28dp sheet shape;
     * buttons are capsules (height / 2) at 52dp for primary and secondary.
     */
    val sshCardCorner = 20.dp
    val sshDialogCorner = 20.dp
    /** Scrollable dialog column maximum height: 420dp. */
    val sshDialogMaxHeight = 420.dp
    /** B: connection step indicator dot and terminal output padding. */
    val sshStepDot = 10.dp
    val sshTerminalPadding = 12.dp
    /** B: fingerprint/help scroll blocks inside dialogs: 360dp. */
    val sshDialogScrollMaxHeight = 360.dp
    /** D: source tag capsule padding (11sp/700, 50% corners): 9dp horizontal, 3dp vertical. */
    val sshTagHorizontal = 9.dp
    val sshTagVertical = 3.dp

    // ---- z71 G3: component-internal geometry (no bare dp in components). ----
    /** The default 24dp icon viewport. */
    val iconDefaultSize = 24.dp
    /** Small glyph containers shared by component chrome. */
    val glyph16 = 16.dp
    val glyph18 = 18.dp
    val glyph20 = 20.dp
    val glyph22 = 22.dp
    val glyph28 = 28.dp
    val glyph36 = 36.dp
    val glyph38 = 38.dp
    /** A 1.5dp stroke: icon outlines, chart traces and switch shadows. */
    val strokeMid = 1.5.dp
    /** The switch's 52×32 track and Ø26 thumb. */
    val switchWidth = 52.dp
    val switchHeight = 32.dp
    val switchThumbRadius = 13.dp
    val switchThumbOnX = 36.dp
    val switchThumbOffX = 16.dp
    val switchShadowOffset = 1.dp
    val switchShadowSpread = 2.5.dp
    /** The latency pill's visual bounds and insets. */
    val latencyPillMinHeight = 20.dp
    val latencyPillMaxHeight = 24.dp
    val latencyPillInsetCompact = 4.dp
    val latencyPillInset = 9.dp
    val latencySpinnerSize = 9.dp
    /** The skeleton row's blocks and gaps. */
    val skeletonCorner = 6.dp
    val skeletonGap = 6.dp
    val skeletonTrailingWidth = 34.dp
    /** A health chart's default height and stroke. */
    val healthChartHeight = 20.dp
    /** A pill action's 14dp horizontal inset. */
    val pillActionInset = 14.dp
    /** The auto-row's leading icon and trailing badge. */
    val autoRowIconSize = 36.dp
    val autoRowBadgeSize = 20.dp
    /** The add-panel's tile and glyph geometry. */
    val addPanelTileMinHeight = 96.dp
    val addPanelGlyphSize = 28.dp
    val addPanelRowGlyph = 22.dp
    val addPanelIconBed = 38.dp
    /** The star action's 30dp touch glyph. */
    val starSize = 30.dp
    /** The home ring core's 220dp canvas and its glow/arc geometry. */
    val coreSize = 220.dp
    val coreShadowSpread = 22.dp
    val coreFooterGap = 10.dp
    val coreGlowStroke = 5.dp
    /** A node-choice row's 36dp leading slot. */
    val nodeChoiceLeading = 36.dp
    /** The selected check badge's container: 20dp (z71 G1). */
    val checkBadgeSize = 20.dp
}
