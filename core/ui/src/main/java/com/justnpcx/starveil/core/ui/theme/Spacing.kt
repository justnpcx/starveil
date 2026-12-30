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

    /** The home page's recent-history row is 48dp. */
    val historyRowHeight = 48.dp

    /** Every button's height: 52dp. */
    val buttonHeight = 52.dp


    /** z71 F1: an empty-state card's top edge sits 96dp below the top bar. */
    val emptyStateTopInset = 96.dp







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
    /** C (z45③): baseline pixel ink gap between adjacent DNS view tabs (14sp). */
    val dnsTabInkGap = 16.dp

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
    val themeCheckSize = 12.dp
    val themeDashLength = 4.dp
    val themeDashGap = 3.dp
    val themeDashStroke = 1.dp
    val themePreviewSmallWidth = 44.dp
    val themePreviewSmallHeight = 40.dp
    val themeModeRing = 2.dp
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

    /** A reading pill's fixed width, on every page. */
    val pillWidth = 64.dp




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
    /** The node flag circle: 32dp; the history flag: 28dp. */
    val homeIcon = 32.dp
    /** J1: the refresh glyph inside that target: row-end tier 20dp. */
    val homeRefreshGlyph = 20.dp
    val homeRingStroke = 4.dp
    /** A reading pill's visual height: 20dp. */
    val homePillHeight = 20.dp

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
    /** Skeleton line heights, shared by every static placeholder. */
    val skeletonLineHeight = 10.dp
    val skeletonTitleHeight = 14.dp

    // ---- SSH pages + more-page icon bed (task book §设计律 line 44/49). ----
    /** The more-page row's icon bed: 30×30, 9dp corners. */
    val hubIconBed = 30.dp
    val hubIconBedCorner = 9.dp
    /** A list/entry row: min-height 60 (z71 G1), padding 12/16. */
    val sshRowMinHeight = 60.dp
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
    /**
     * J1: icon glyph containers collapse to the three tiers — 18dp inline,
     * 20dp row-end, and [iconDefaultSize] 24dp for a standalone button. The
     * F2 30dp row-front bed ([hubIconBed]) and the frozen bottom bar are the
     * only declared exceptions; badge-inner check marks scale with the badge.
     */
    val glyph18 = 18.dp
    val glyph20 = 20.dp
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
    val addPanelGlyphSize = 24.dp
    val addPanelRowGlyph = 18.dp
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

    // ---- z71 K: the last page-level dp debts, moved into named roles. ----
    /** About: the brand mark's 84dp plate and its launcher-mask corner. */
    val aboutBrandSize = 84.dp
    val aboutBrandCorner = 18.9.dp
    /** About: the inline busy spinner beside a checking row. */
    val aboutBusySpinnerSize = 14.dp
    /** Glance widget: the gap between the state row and the action line. */
    val widgetLineGap = 6.dp
    /** Television node picker: the dialog's fixed 560dp measure. */
    val nodePickerWidth = 560.dp
    /** Node picker rows: the auto/manage row's 11dp vertical inset. */
    val pickerRowVerticalPadding = 11.dp
    /** Profiles: the share QR code's 200dp square. */
    val profileQrSize = 200.dp
    /** Profiles: the detail sheet's health chart height. */
    val detailHealthChartHeight = 88.dp
    /** Profiles: the protocol type badge's 5×1dp inset. */
    val typeBadgeHorizontal = 5.dp
    val typeBadgeVertical = 1.dp
    /** Profiles: the node row's 64dp minimum height. */
    val profileNodeRowMinHeight = 64.dp
    /** Profiles: the selected card's 2dp border. */
    val selectedBorderWidth = 2.dp
    /** Profiles: the 8dp status dot. */
    val profileStatusDot = 8.dp
    /** Profiles: the row's 64×20dp sparkline. */
    val sparklineWidth = 64.dp
    /** Profiles: the latency badge's 8dp touch corner and 76dp column. */
    val latencyTouchCorner = 8.dp
    val latencyColumnWidth = 76.dp
    /** Profiles: the probe stage label's 96dp minimum. */
    val stageLabelMinWidth = 96.dp
    /** Profiles/rules: the first-frame skeleton block height. */
    val skeletonBlockHeight = 44.dp
    /** Profiles: the first-frame skeleton geometry. */
    val skeletonSearchCorner = 22.dp
    val skeletonChipShortWidth = 58.dp
    val skeletonChipWidth = 76.dp
    val skeletonChipHeight = 34.dp
    val skeletonChipCorner = 17.dp
    val skeletonCardTitleWidth = 96.dp
    val skeletonCardCorner = 8.dp
    val skeletonCardInsetH = 10.dp
    val skeletonCardInsetV = 9.dp
    val skeletonSubHeight = 11.dp
    val skeletonLineHeightLarge = 16.dp
    val skeletonLineHeightSm = 13.dp
    val skeletonLineHeightXs = 9.dp
    val skeletonGapXs = 5.dp
    val skeletonWidthMedium = 90.dp
    val skeletonWidthWide = 140.dp
    /** Settings previews: the two scrollable dialog caps. */
    val dnsPreviewMaxHeight = 360.dp
    val diagnosticPreviewMaxHeight = 380.dp
}
