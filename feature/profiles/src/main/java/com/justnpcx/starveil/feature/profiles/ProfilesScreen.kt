package com.justnpcx.starveil.feature.profiles

import com.justnpcx.starveil.core.ui.components.StarveilDialog
import com.justnpcx.starveil.core.ui.components.StarveilSheet

import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.focusable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.justnpcx.starveil.core.ui.components.ChainProxySheet
import com.justnpcx.starveil.core.ui.components.visualRippleClip
import com.justnpcx.starveil.core.ui.components.LocalTopBarActions
import com.justnpcx.starveil.core.ui.components.StarveilAutoMirroredIcon
import com.justnpcx.starveil.core.ui.components.StarveilSnackbarHost
import com.justnpcx.starveil.core.ui.components.StarveilSpinner
import com.justnpcx.starveil.core.ui.components.StarveilAddSheet
import com.justnpcx.starveil.core.ui.components.StarveilTextField
import com.justnpcx.starveil.core.subscription.DocumentFormat
import com.justnpcx.starveil.core.subscription.ImportFailure
import com.justnpcx.starveil.core.subscription.SubscriptionFailure
import com.justnpcx.starveil.core.model.CountryFlags
import com.justnpcx.starveil.core.model.NodeHealth
import com.justnpcx.starveil.core.model.NodeSelectionMode
import com.justnpcx.starveil.core.model.NodeStatus
import com.justnpcx.starveil.core.ui.components.NodeHealthChart
import com.justnpcx.starveil.core.ui.components.CardTone
import com.justnpcx.starveil.core.ui.components.MiddleEllipsisText
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilLatencyPill
import com.justnpcx.starveil.core.ui.components.NodeControlBar
import com.justnpcx.starveil.core.ui.components.StarveilGroupHeading
import com.justnpcx.starveil.core.ui.components.InlineChevron
import com.justnpcx.starveil.core.ui.components.ChevronDirection
import com.justnpcx.starveil.core.ui.components.StarveilNodeRow
import com.justnpcx.starveil.core.ui.components.animateToNearestFullyVisible
import com.justnpcx.starveil.core.ui.components.animateToItem
import com.justnpcx.starveil.core.ui.components.StarveilAutoRow
import com.justnpcx.starveil.core.ui.components.latencyColor
import com.justnpcx.starveil.core.ui.components.StarveilSelectedBadge
import com.justnpcx.starveil.core.ui.components.StarveilSkeletonBlock
import com.justnpcx.starveil.core.ui.components.StarveilTopProgress
import com.justnpcx.starveil.core.ui.components.StarveilInlineError
import com.justnpcx.starveil.core.ui.components.AppearOnFirstShow
import com.justnpcx.starveil.core.ui.components.rememberAppearance
import com.justnpcx.starveil.core.ui.components.rememberSkeletonAlpha
import com.justnpcx.starveil.core.ui.components.ChipSurface
import com.justnpcx.starveil.core.ui.components.StarveilChip
import com.justnpcx.starveil.core.ui.components.StarveilChipRow
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilIconAction
import com.justnpcx.starveil.core.ui.components.SwipeDeleteGhostHost
import com.justnpcx.starveil.core.ui.components.SwipeDeleteRow
import com.justnpcx.starveil.core.ui.components.rememberSwipeDeleteGhost
import com.justnpcx.starveil.core.ui.components.StarveilSearchField
import com.justnpcx.starveil.core.ui.components.StarveilSwitch
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.size
import com.justnpcx.starveil.core.model.GroupMode
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.unit.Dp
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.theme.withWeight
import com.justnpcx.starveil.core.ui.util.focusRing
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.rememberLazyListState
import kotlinx.coroutines.delay
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.material3.SnackbarDuration
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.BarcodeEncoder
import com.justnpcx.starveil.core.model.ProbeStage
import com.justnpcx.starveil.core.model.StageNote
import com.justnpcx.starveil.core.model.StageOutcome
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.displayName
import com.justnpcx.starveil.core.model.latencyGrade
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.ProxyGroup
import com.justnpcx.starveil.core.ui.components.StarveilEmptyState
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.HubTone
import com.justnpcx.starveil.core.ui.util.readClipboardText
import com.justnpcx.starveil.core.ui.util.writeClipboard
import com.justnpcx.starveil.core.ui.components.StarveilDialogActions
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilDialogCloseButton
import com.justnpcx.starveil.core.ui.components.StarveilPillAction
import com.justnpcx.starveil.core.ui.components.StarveilTextButton

/** How long a transient message stays on screen. */
private const val MESSAGE_VISIBLE_MS = 2_500L

/**
 * Nodes — the real list plus the import entry points. A node arrives by
 * scanning a QR code, pasting from the clipboard, or typing a share link /
 * subscription URL; all three funnel through the same importer.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ProfilesScreen(
    viewModel: ProfilesViewModel = hiltViewModel(),
    /**
     * The staged diagnostic. A separate view model because it owns a probe and
     * a result that outlive one row's press, and because nothing it does may
     * touch the list's state.
     */
    probeViewModel: StagedProbeViewModel = hiltViewModel(),
    /** Opens the editor for a brand-new node of the chosen protocol. */
    onNewNode: (ProfileType) -> Unit = {},
    /** Opens the editor for an existing node. */
    onEditNode: (ProfileType, Long) -> Unit = { _, _ -> },
    /** Measures one node by id, and reports what happened. */
    /**
     * Measures a batch of nodes and reports what happened.
     *
     * The bar's refresh passes every node; a group's bolt passes that group's.
     * One callback rather than two, because the sweep is the same sweep — only
     * the list handed to it differs.
     */
    onTestNodes: (ids: List<Long>, onResult: (String) -> Unit) -> Unit = { _, _ -> },
    /**
     * z71 A3: measures a set of nodes and returns each node's latency in ms
     * (null when that node failed). The Auto tap uses this to pick the lowest.
     */
    onMeasureNodes: (ids: List<Long>, onResult: (Map<Long, Long?>) -> Unit) -> Unit = { _, onResult ->
        onResult(emptyMap())
    },
    /**
     * A link that arrived from outside the app, to import on arrival.
     *
     * Passed in rather than read here: the inbox lives in :app, and this screen
     * must stay usable without one. [onLinkHandled] is called once it has been
     * taken, so the same link cannot be imported again when the screen is
     * recomposed or revisited.
     */
    incomingLink: String? = null,
    onLinkHandled: () -> Unit = {},
    /** Opens the full-screen scanner. */
    onScan: () -> Unit = {},
    /**
     * Codes the scanner collected. A list, not a string: the scanner stays open
     * across several codes on purpose.
     */
    scannedLinks: List<String> = emptyList(),
    onScannedHandled: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val selectionMode by viewModel.selectionMode.collectAsStateWithLifecycle()
    val autoTesting by viewModel.autoTesting.collectAsStateWithLifecycle()
    val autoHintSeen by viewModel.autoHintSeen.collectAsStateWithLifecycle()
    val probeState by probeViewModel.state.collectAsStateWithLifecycle()
    val subscriptionImport by viewModel.lastSubscriptionImport.collectAsStateWithLifecycle()
    val linkImport by viewModel.lastLinkImport.collectAsStateWithLifecycle()
    val lastError by viewModel.lastError.collectAsStateWithLifecycle()
    val highlightedNode by viewModel.highlightedNode.collectAsStateWithLifecycle()
    val restoredEvent by viewModel.restoredEvent.collectAsStateWithLifecycle()
    val view = LocalView.current
    val focusRequesters = remember { mutableStateMapOf<Long, FocusRequester>() }
    val emptyFocus = remember { FocusRequester() }
    var pendingFocus by remember { mutableStateOf<Long?>(null) }
    val listState = rememberLazyListState()
    val appearance = rememberAppearance()
    val swipeGhost = rememberSwipeDeleteGhost()
    var sawSkeleton by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.loading, state.hasProfiles) {
        if (!state.hasProfiles && state.loading) sawSkeleton = true
    }
    var favoriteFollowId by remember { mutableStateOf<Long?>(null) }
    var favoriteFollowToken by remember { mutableIntStateOf(0) }
    val itemHeightPx = with(LocalDensity.current) {
        StarveilSpacing.nodeCardHeight.roundToPx()
    }
    val motionScale = effectiveMotionScale()
    val context = LocalContext.current
    // A share link handed to the app. Keyed on the link so a second one while
    // this screen is open is imported too, and reported through the same
    // message channel as a pasted one — there is no second code path.
    LaunchedEffect(incomingLink) {
        val link = incomingLink ?: return@LaunchedEffect
        viewModel.import(link)
        onLinkHandled()
    }
    // What the scanner collected, imported in one go so a batch reports a
    // batch ("added 3") rather than three separate messages.
    LaunchedEffect(scannedLinks) {
        if (scannedLinks.isEmpty()) return@LaunchedEffect
        viewModel.importMany(scannedLinks.joinToString("\n"))
        onScannedHandled()
    }
    // Group management sits behind the ⋮ that appears beside the tabs once a
    // group is selected; a tap on a chip stays the filter. Three stages, like
    // the node delete: menu, then the rename or the confirmation.
    var groupMenu by remember { mutableStateOf<ProxyGroup?>(null) }
    var groupToRename by remember { mutableStateOf<ProxyGroup?>(null) }
    var groupToDelete by remember { mutableStateOf<ProxyGroup?>(null) }
    var creatingGroup by remember { mutableStateOf(false) }
    // The node whose group is being changed.
    var movingProfile by remember { mutableStateOf<Profile?>(null) }
    var chainingProfile by remember { mutableStateOf<Profile?>(null) }
    // A node's actions live behind its ⋮. A tap on the card stays "select",
    // because that is what the dashboard connects to.
    var rowMenu by remember { mutableStateOf<Profile?>(null) }
    // Whether the timed-out nodes are back in the list. Remembered for the
    // visit, not persisted: the point of folding them is that the next visit is
    // short again.
    var showTimedOut by remember { mutableStateOf(false) }
    // The menu's delete is a tap, not a gesture: confirm it. The swipe keeps
    // its instant delete + undo, because a swipe cannot be a stray tap.
    var nodeToDelete by remember { mutableStateOf<Profile?>(null) }
    // One entry point, one panel. The same button opens the same sheet on the
    // rules and scenes pages; only the sheet's content differs. A menu that
    // fans out is for creating siblings, and importing a node is several
    // channels into one destination.
    var addPanel by remember { mutableStateOf(false) }
    // Set by the empty state's "import a subscription": the panel opens with
    // that row already unfolded.
    var addPanelStartsWithSubscription by remember { mutableStateOf(false) }
    // Read once when the panel opens, never in the background: Android 10+
    // only hands the clipboard to a focused app, and a proxy client has no
    // business polling what the user copied.
    var clipboardText by remember { mutableStateOf<String?>(null) }
    val clipboardPreview = remember(clipboardText) {
        clipboardText?.let { viewModel.preview(it) }?.takeIf { !it.isEmpty }
    }
    // Opening the panel is the one moment the clipboard is read. A payload
    // that is importable and has not been offered before raises the card; the
    // hash is stored so a process restart does not raise it again.
    val scope = rememberCoroutineScope()
    val testingIds = remember { mutableStateMapOf<Long, Boolean>() }
    fun testNode(id: Long) {
        if (testingIds[id] == true) return
        testingIds[id] = true
        onTestNodes(listOf(id)) { testingIds.remove(id) }
    }
    fun openAddPanel(startsWithSubscription: Boolean) {
        val payload = readClipboardText(context)
        scope.launch {
            val preview = payload?.let { viewModel.preview(it) }
            val importable = preview != null && !preview.isEmpty
            val hash = payload?.takeIf { importable }?.let(viewModel::clipboardHash)
            val seen = hash != null && viewModel.clipboardOfferSeen(hash)
            clipboardText = if (importable && !seen) payload else null
            if (hash != null && !seen) viewModel.markClipboardOfferSeen(hash)
            addPanelStartsWithSubscription = startsWithSubscription
            addPanel = true
        }
    }
    // §5.2. Hoisted out of the LazyColumn so a row scrolled away and back does
    // not replay its entrance.
    // Resolved once per group list rather than per row: a subscription can hold
    // hundreds of nodes, and a linear scan per row would be hundreds of scans
    // per recomposition.
    val groupNames = remember(state.groups) { state.groups.associate { it.id to it.name } }
    // Two nodes can share a display name — a subscription that ships
    // "HY2+Rea…" twice is common — and a truncated title then identifies
    // neither. Only the colliding names get a suffix, so the ordinary row is
    // unchanged: the last label of the host plus the port is short enough to
    // sit beside the name and specific enough to tell the two apart.
    // Only groups that actually hold nodes get a chip. Computed in ViewModel
    // from the unfiltered node pool so selecting a chip does not make other chips vanish.
    // Every folder, empty or not: a group the user just made has to be
    // visible, or creating one looks like it did nothing. Region groups are
    // Two nodes can share a display name, and two more can share the first
    // dozen characters of one — which is what the list actually shows, because
    // the title is one line with an ellipsis. Both cases need a suffix, so the
    // test is on the truncated prefix, over the rows that are on screen.
    val disambiguators = remember(state.profiles) { disambiguate(state.profiles) }

    // The filter sheet, and the groups the user has folded. Both are view state:
    // which filter is in force lives in the view model, but whether a card is
    // open is not something to persist across visits.
    var filterSheet by remember { mutableStateOf(false) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var capsuleMenu by remember { mutableStateOf(false) }
    var groupActionMenu by remember { mutableStateOf<ProxyGroup?>(null) }
    val collapsedGroups = remember { mutableStateMapOf<Long, Boolean>() }

    // Timed-out nodes are hidden by default: a subscription with hundreds of
    // dead rows is a list you scroll once and never again. The rows are not
    // deleted — a footer says how many are out of the way and brings them back.
    val timedOut = remember(state.profiles, state.health) {
        state.profiles.filter { state.health[it.id]?.status == NodeStatus.DOWN }
    }
    val shownProfiles = remember(state.profiles, state.health, showTimedOut) {
        if (showTimedOut) state.profiles else
            state.profiles.filterNot { state.health[it.id]?.status == NodeStatus.DOWN }
    }

    // The list, grouped: one card per folder or subscription, in the order the
    // groups are stored, plus a card for nodes that belong to none.
    //
    // Region groups are filters, not containers — their members are other
    // groups' nodes, so a card for one would either be empty or show every node
    // twice. They stay reachable in the filter sheet, which is where a derived
    // grouping belongs.
    val searching = state.query.isNotBlank()
    val narrowing = state.filter !is NodeFilter.All
    val sections = remember(state.groups, shownProfiles, searching, narrowing, state.filter) {
        val byGroup = shownProfiles.groupBy { it.groupId }
        val known = state.groups.mapTo(mutableSetOf()) { it.id }
        val owned = state.groups.mapNotNull { group ->
            if (group.region != null) return@mapNotNull null
            val nodes = byGroup[group.id].orEmpty()
            // An empty folder is a place, not noise: a group the user just made
            // has to be visible, or creating one looks like it did nothing. It
            // is only shown while browsing, though — under a filter, an empty
            // card is one more thing to scroll past.
            val keep = nodes.isNotEmpty() ||
                (!searching && (!narrowing || state.filter == NodeFilter.Group(group.id)))
            if (keep) NodeSection(group, nodes) else null
        }
        val loose = shownProfiles.filter { it.groupId !in known }
        if (loose.isEmpty()) owned else owned + NodeSection(null, loose)
    }

    // The tab is the group; the filter sheet keeps favourites and countries.
    val activeGroup = (state.filter as? NodeFilter.Group)?.id?.let { id ->
        state.groups.firstOrNull { it.id == id }
    }
    val groupCounts = remember(state.allProfiles) {
        state.allProfiles.groupingBy { it.groupId }.eachCount()
    }
    val tabGroups = remember(state.groups) { state.groups.filter { it.region == null } }
    val showHeaders = showGroupHeaders(activeGroup, searching, sections.isNotEmpty())
    val gridEntries = remember(sections, showHeaders, timedOut.size, showTimedOut, activeGroup?.id) {
        buildList {
            sections.forEach { section ->
                // Under All, an empty folder is noise: the user can open its
                // tab to see the empty state. Under that tab, the section is
                // the only thing on screen and must say why it is empty.
                if (section.nodes.isEmpty() && activeGroup == null) return@forEach
                if (showHeaders) add(NodeGridEntry.Header(section))
                if (section.nodes.isEmpty()) {
                    add(NodeGridEntry.Empty(section))
                } else {
                    section.nodes.forEach { add(NodeGridEntry.Card(it)) }
                }
            }
            if (timedOut.isNotEmpty()) add(NodeGridEntry.TimedOut)
        }
    }

    LaunchedEffect(restoredEvent) {
        restoredEvent?.let { pendingFocus = it.id }
    }
    LaunchedEffect(pendingFocus, gridEntries, focusRequesters.size, state.hasProfiles, sections.isEmpty()) {
        val id = pendingFocus ?: return@LaunchedEffect
        if (id == -1L) {
            if (!state.hasProfiles || sections.isEmpty()) {
                emptyFocus.requestFocus()
                pendingFocus = null
            }
        } else {
            val requester = focusRequesters[id] ?: return@LaunchedEffect
            requester.requestFocus()
            pendingFocus = null
        }
    }
    fun deleteNode(profile: Profile) {
        val ids = gridEntries.mapNotNull { (it as? NodeGridEntry.Card)?.profile?.id }
        val index = ids.indexOf(profile.id)
        val next = ids.getOrNull(index + 1) ?: ids.getOrNull(index - 1)
        view.announceForAccessibility(
            context.getString(com.justnpcx.starveil.core.ui.R.string.core_deleted, profile.name),
        )
        pendingFocus = next ?: -1L
        viewModel.deleteWithUndo(profile)
    }

    // The countries the list actually holds, so the sheet never offers a choice
    // that would empty it.
    val countries = remember(state.allProfiles) {
        state.allProfiles.mapNotNull { it.country?.uppercase() }.distinct().sorted()
    }

    // Point at the card the import produced: scroll to it, flash it once, then
    // let the highlight go. The list is grouped now, so the index is the card's
    // and a folded group has to open before its row can be seen.
    LaunchedEffect(highlightedNode) {
        val id = highlightedNode ?: return@LaunchedEffect
        val index = gridEntries.indexOfFirst {
            it is NodeGridEntry.Card && it.profile.id == id
        }
        if (index >= 0) listState.animateToItem(index, itemHeightPx, motionScale)
        delay(HIGHLIGHT_MS)
        viewModel.clearHighlight()
    }

    // A favourite tap re-sorts the list: follow the row to its new place once
    // the placement animation has settled, and scroll only when it is not
    // already fully visible.
    LaunchedEffect(favoriteFollowToken, gridEntries) {
        val id = favoriteFollowId ?: return@LaunchedEffect
        val index = gridEntries.indexOfFirst {
            it is NodeGridEntry.Card && it.profile.id == id
        }
        if (index < 0) return@LaunchedEffect
        listState.animateToNearestFullyVisible(index, itemHeightPx, motionScale)
    }

    val snackbarHostState = remember { SnackbarHostState() }
    // A Snackbar instead of a banner above the list: the banner pushed the
    // whole list down every time a message appeared, which is a layout shift in
    // exchange for information that is transient anyway.
    val transientMessage = state.message
        ?.takeIf {
            it !is ProfilesMessage.NoRegionsFound &&
                it !is ProfilesMessage.ImportFailed &&
                it !is ProfilesMessage.RefreshFailed
        }
        ?.text()
    LaunchedEffect(transientMessage) {
        if (transientMessage != null) {
            snackbarHostState.currentSnackbarData?.dismiss()
            // Short and self-dismissing. A reading like "延迟：210 ms" is not an
            // event to acknowledge, and the host's own timer left it sitting
            // over the add control long after it stopped being news. The
            // dismissal is ours so the timing is the same on every device, and
            // a new message replaces this one rather than queueing behind it.
            launch {
                delay(MESSAGE_VISIBLE_MS)
                snackbarHostState.currentSnackbarData?.dismiss()
            }
            snackbarHostState.showSnackbar(
                message = transientMessage,
                duration = SnackbarDuration.Indefinite,
            )
            viewModel.dismissMessage()
        }
    }

    // The list's own actions live in the bar: refresh and the group menu are
    // about this list, and a row of two icons under the title was a second
    // header with nothing in it but the same two buttons.
    var spin by remember { mutableIntStateOf(0) }
    val spinAngle by animateFloatAsState(
        targetValue = spin * 360f,
        animationSpec = Motion.standard(Motion.medium, motionScale),
        label = "refresh-spin",
    )
    // The bar's content is installed once per top bar, so the ids it sweeps have
    // to be read through a holder rather than captured at that moment.
    val allIds by rememberUpdatedState(state.allProfiles.map { it.id })
    val filterActiveForBar = rememberUpdatedState(
        state.filter is NodeFilter.Favorites || state.filter is NodeFilter.Country,
    )
    val topBar = LocalTopBarActions.current
    DisposableEffect(topBar) {
        topBar?.content = {
            // B (z45②): the magnifier lives in the title row. A filter that is
            // still on after the search collapses keeps its dot here, so the
            // list cannot stay narrowed invisibly.
            Box {
                StarveilIconAction(
                    icon = StarveilIcons.Search,
                    contentDescription = stringResource(R.string.profiles_search_open),
                    modifier = Modifier.testTag("profiles-search-toggle"),
                    onClick = { searchOpen = !searchOpen },
                )
                if (filterActiveForBar.value) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(
                                x = -StarveilSpacing.sm - StarveilSpacing.xxs,
                                y = StarveilSpacing.sm,
                            )
                            .size(StarveilSpacing.statusDot)
                            .background(StarveilColors.accent, CircleShape)
                            .testTag("profiles-search-filter-dot"),
                    )
                }
            }
            // B1: the top bar keeps only search, + and refresh. "New group"
            // lives at the bottom of the add panel's channels page and at the
            // bottom of the group capsule menu; refresh is kept as the only
            // "test all nodes" entry (declared deviation).
            StarveilIconAction(
                icon = StarveilIcons.Add,
                contentDescription = stringResource(R.string.profiles_add_or_import),
                onClick = { openAddPanel(startsWithSubscription = false) },
            )
            StarveilIconAction(
                icon = StarveilIcons.Refresh,
                contentDescription = stringResource(R.string.profiles_test_all),
                modifier = Modifier.graphicsLayer { rotationZ = spinAngle },
                onClick = {
                    // One turn of the glyph while the sweep runs, then a line
                    // that says what happened. The turn is the only progress
                    // the bar can show without a second widget.
                    spin += 1
                    val ids = allIds
                    ids.forEach { testingIds[it] = true }
                    onTestNodes(ids) { message ->
                        ids.forEach { testingIds.remove(it) }
                        viewModel.postMessage(message)
                    }
                },
            )
        }
        onDispose { topBar?.content = null }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        // Transparent: the ambient gradient behind the app is the page.
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        // The shell owns the window insets; a nested Scaffold adding them again
        // would push the list down by a status bar.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // Always occupies its 2dp slot: showing or hiding the refresh
            // line never moves the content below (S1).
            StarveilTopProgress(visible = state.importing)
            lastError?.let { failure ->
                StarveilInlineError(
                    message = failure.text(),
                    onRetry = viewModel::retryFailed,
                    retrying = state.importing,
                    modifier = Modifier.padding(
                        horizontal = StarveilSpacing.pageMargin,
                        vertical = StarveilSpacing.sm,
                    ),
                )
            }
            if (!state.hasProfiles && state.loading) {
                // The first read is not the same as an empty library. Showing
                // "No nodes yet" while the database is still opening made a
                // library with a node look wiped for a frame.
                NodesLoadingState()
            } else if (!state.hasProfiles) {
                // A list with nothing in it says what it is and offers the two
                // ways in, in the middle of the page.
                Box(
                    modifier = Modifier
                        .focusRequester(emptyFocus)
                        .focusable(),
                ) {
                    NodesEmptyState(
                        onAdd = { openAddPanel(startsWithSubscription = false) },
                        onImport = { openAddPanel(startsWithSubscription = true) },
                    )
                }
            } else {
                // B (z45②): one compact header. Collapsed: title slot -> 20dp
                // -> control bar -> list (first group label + 8 -> first card
                // = 96dp). Expanded search: title -> 12 -> search + Cancel ->
                // 8 -> control bar -> list (<= 144dp).
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = StarveilSpacing.pageMargin),
                ) {
                    Spacer(
                        modifier = Modifier.height(
                            (if (searchOpen) {
                                StarveilSpacing.secondaryTitleToContent
                            } else {
                                StarveilSpacing.titleToContent
                            }) - StarveilSpacing.topProgressHeight,
                        ),
                    )
                    if (searchOpen) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SearchFilterBar(
                                query = state.query,
                                onQueryChange = viewModel::setQuery,
                                onClear = viewModel::clearQuery,
                                filterActive = state.filter is NodeFilter.Favorites ||
                                    state.filter is NodeFilter.Country,
                                onOpenFilter = { filterSheet = true },
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                            StarveilTextButton(
                                onClick = {
                                    viewModel.clearQuery()
                                    searchOpen = false
                                },
                                modifier = Modifier.testTag("profiles-search-cancel"),
                            ) {
                                Text(
                                    text = stringResource(R.string.profiles_search_cancel),
                                    style = StarveilType.rowSub,
                                    color = StarveilColors.selInk,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    }
                    val controlGroup = activeGroup
                    val ungroupedActive = state.filter is NodeFilter.Ungrouped
                    val knownGroupIds = state.groups.mapTo(mutableSetOf()) { it.id }
                    val looseCount = state.allProfiles.count { it.groupId !in knownGroupIds }
                    val controlName = when {
                        ungroupedActive -> stringResource(R.string.profiles_group_none)
                        controlGroup != null -> controlGroup.name
                        else -> stringResource(R.string.profiles_tab_all)
                    }
                    val controlCount = when {
                        ungroupedActive -> looseCount
                        controlGroup != null -> groupCounts[controlGroup.id] ?: 0
                        else -> state.allProfiles.size
                    }
                    val controlCountText = stringResource(
                        if (controlCount == 1) {
                            R.string.profiles_group_node_count_one
                        } else {
                            R.string.profiles_group_node_count
                        },
                        controlCount,
                    )
                    val autoScope = when {
                        controlGroup != null -> state.allProfiles.filter { it.groupId == controlGroup.id }
                        ungroupedActive -> state.allProfiles.filter { it.groupId !in knownGroupIds }
                        else -> state.allProfiles
                    }
                    val onModeChange: (NodeSelectionMode) -> Unit = { mode ->
                        if (mode == NodeSelectionMode.MANUAL) {
                            viewModel.setSelectionMode(NodeSelectionMode.MANUAL)
                        } else if (!viewModel.autoTesting.value) {
                            if (!autoHintSeen) {
                                viewModel.postAutoHint()
                                viewModel.markAutoHintSeen()
                            }
                            viewModel.setSelectionMode(NodeSelectionMode.AUTO)
                            viewModel.beginAutoTest()
                            val ids = autoScope.map { it.id }
                            val names = state.allProfiles.associate { it.id to it.name }
                            onMeasureNodes(ids) { results ->
                                val winner = ids
                                    .mapNotNull { id -> results[id]?.let { id to it } }
                                    .minByOrNull { it.second }
                                if (winner != null) {
                                    viewModel.applyAutoChoice(winner.first)
                                    viewModel.postAutoPicked(names[winner.first] ?: "", winner.second)
                                } else {
                                    viewModel.postAutoPickFailed()
                                }
                                viewModel.endAutoTest()
                            }
                        }
                    }
                    NodeControlBar(
                        groupName = controlName,
                        groupCountText = controlCountText,
                        groupA11y = stringResource(
                            R.string.profiles_group_a11y,
                            controlName,
                            controlCountText,
                        ),
                        onGroupClick = { capsuleMenu = true },
                        mode = selectionMode,
                        onModeChange = onModeChange,
                        manualLabel = stringResource(R.string.profiles_control_manual),
                        autoLabel = stringResource(R.string.profiles_control_auto),
                        autoTesting = autoTesting,
                        onAutoLongClick = {
                            viewModel.postAutoHint()
                            viewModel.markAutoHintSeen()
                        },
                        modifier = Modifier.testTag("profiles-controls"),
                    )
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(
                        start = StarveilSpacing.pageMargin,
                        end = StarveilSpacing.pageMargin,
                        top = if (showHeaders) {
                            StarveilSpacing.controlToGroupHeading
                        } else {
                            StarveilSpacing.controlToFirstCard
                        },
                        bottom = StarveilSpacing.lg,
                    ),
                    verticalArrangement = Arrangement.spacedBy(StarveilSpacing.none),
                ) {
                    if (sections.isEmpty()) {
                        item {
                            // Two ways to end up with nothing, and they need
                            // different sentences: a search that matched
                            // nothing, and a filter that did.
                            if (searching) {
                                StarveilEmptyState(
                                    title = stringResource(R.string.profiles_no_search_title),
                                    body = stringResource(R.string.profiles_no_search_body, state.query),
                                    modifier = Modifier
                                        .focusRequester(emptyFocus)
                                        .focusable(),
                                    icon = StarveilIcons.Search,
                                    action = {
                                        StarveilPillAction(
                                            text = stringResource(R.string.profiles_clear_search),
                                            onClick = viewModel::clearQuery,
                                        )
                                    },
                                )
                            } else {
                                StarveilEmptyState(
                                    title = stringResource(R.string.profiles_no_matches_title),
                                    body = stringResource(R.string.profiles_no_matches_body),
                                    modifier = Modifier
                                        .focusRequester(emptyFocus)
                                        .focusable(),
                                    icon = StarveilIcons.Filter,
                                    action = {
                                        StarveilPillAction(
                                            text = stringResource(R.string.profiles_clear_filter),
                                            onClick = viewModel::clearFilter,
                                        )
                                    },
                                )
                            }
                        }
                    }
                    itemsIndexed(
                        items = gridEntries,
                        key = { _, entry ->
                            when (entry) {
                                is NodeGridEntry.Header ->
                                    "h-" + (entry.section.group?.id ?: 0L)
                                is NodeGridEntry.Card -> "n-" + entry.profile.id
                                is NodeGridEntry.Empty ->
                                    "e-" + (entry.section.group?.id ?: 0L)
                                NodeGridEntry.TimedOut -> "timed-out"
                            }
                        },
                    ) { index, entry ->
                        val fadeAlpha = com.justnpcx.starveil.core.ui.components
                            .rememberDisplacementAlpha(
                                key = when (entry) {
                                    is NodeGridEntry.Header -> "h-" + (entry.section.group?.id ?: 0L)
                                    is NodeGridEntry.Card -> "n-" + entry.profile.id
                                    is NodeGridEntry.Empty -> "e-" + (entry.section.group?.id ?: 0L)
                                    NodeGridEntry.TimedOut -> "timed-out"
                                },
                                index = index,
                            )
                        val entryKey = when (entry) {
                            is NodeGridEntry.Header -> "h-" + (entry.section.group?.id ?: 0L)
                            is NodeGridEntry.Card -> "n-" + entry.profile.id
                            is NodeGridEntry.Empty -> "e-" + (entry.section.group?.id ?: 0L)
                            NodeGridEntry.TimedOut -> "timed-out"
                        }
                        val previousEntry = gridEntries.getOrNull(index - 1)
                        // D1: group label → card 8; card → next group label 24;
                        // card → card 8; the first item sits under the fixed
                        // header's 12dp control-stack gap.
                        val topGap = when {
                            previousEntry == null -> StarveilSpacing.none
                            entry is NodeGridEntry.Header -> StarveilSpacing.groupGap
                            previousEntry is NodeGridEntry.Header -> StarveilSpacing.groupLabelToCard
                            else -> StarveilSpacing.nodeCardGap
                        }
                        Box(
                            modifier = Modifier
                                .padding(top = topGap)
                                .graphicsLayer { alpha = fadeAlpha }
                                .animateItem(
                                    placementSpec = Motion.standard(Motion.medium, motionScale),
                                    fadeInSpec = Motion.enter(Motion.short, motionScale),
                                    fadeOutSpec = Motion.exit(Motion.short, motionScale),
                                ),
                        ) {
                            AppearOnFirstShow(
                                key = entryKey,
                                index = index,
                                seen = appearance,
                                play = !sawSkeleton,
                            ) {
                            when (entry) {
                                is NodeGridEntry.Header -> GroupSectionHeader(
                                    section = entry.section,
                                    onMenu = { group -> groupActionMenu = group },
                                )
                                is NodeGridEntry.Card -> {
                                    val profile = entry.profile
                                    val subscriptionNode = isSubscriptionNode(profile, state.groups)
                                    val rowFocus = remember(profile.id) { FocusRequester() }
                                    DisposableEffect(profile.id) {
                                        focusRequesters[profile.id] = rowFocus
                                        onDispose { focusRequesters.remove(profile.id) }
                                    }
                                    SwipeDeleteRow(
                                        onDelete = {
                                            rowMenu = null
                                            deleteNode(profile)
                                        },
                                        enabled = !subscriptionNode,
                                        deleteLabel = stringResource(com.justnpcx.starveil.core.ui.R.string.core_delete),
                                        ghost = swipeGhost,
                                    ) {
                                        NodeCard(
                                            modifier = Modifier
                                                .focusRequester(rowFocus)
                                                .testTag("node-card-${profile.id}"),
                                            a11yDeletable = !subscriptionNode,
                                            profile = profile,
                                            nameSuffix = disambiguators[profile.id],
                                            health = state.health[profile.id],
                                            selected = profile.id == state.selectedId,
                                            highlighted = profile.id == highlightedNode,
                                            testing = testingIds[profile.id] == true,
                                            onSelect = { viewModel.select(profile.id) },
                                            onMenu = { rowMenu = profile },
                                            onEdit = { onEditNode(profile.type, profile.id) },
                                            onShare = { viewModel.shareNode(profile) },
                                            onChain = { chainingProfile = profile },
                                            onMove = { movingProfile = profile },
                                            onDeleteNow = { deleteNode(profile) },
                                            onFavorite = {
                                                viewModel.toggleFavorite(profile)
                                                favoriteFollowId = profile.id
                                                favoriteFollowToken++
                                            },
                                            onRetest = { testNode(profile.id) },
                                        )
                                    }
                                }
                                is NodeGridEntry.Empty -> StarveilEmptyState(
                                    title = stringResource(R.string.profiles_no_matches_title),
                                    body = stringResource(R.string.profiles_group_empty_body),
                                    icon = StarveilIcons.Nodes,
                                )
                                NodeGridEntry.TimedOut -> Text(
                                    text = stringResource(
                                        if (showTimedOut) {
                                            R.string.profiles_timed_out_shown
                                        } else {
                                            R.string.profiles_timed_out_hidden
                                        },
                                        timedOut.size,
                                    ),
                                    style = StarveilType.rowSub,
                                    color = StarveilColors.selInk,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(StarveilSpacing.xs))
                                        .focusRing(StarveilSpacing.focusRingRadiusSm, StarveilColors.accent)
                                        .clickable(
                                            role = Role.Button,
                                            onClick = { showTimedOut = !showTimedOut },
                                        )
                                        .padding(vertical = StarveilSpacing.sm),
                                )
                            }
                            }
                        }
                    }
                }
            }
        }
    }

        // The Snackbar, pinned above the navigation bar.
        //
        // It used to live in this page's own Scaffold slot. That slot is
        // composed — a plain Text put there draws fine — but the Material
        // SnackbarHost inside it never drew a pixel, while the identical host
        // in the shell (same component, same state class) works. Hosting it
        // here instead of in the slot is the difference that makes the message
        // visible, and it keeps one owner: this page's state, this page's host.
        // E-G3: the node list's ghost landing — a full-page overlay inside
        // the root Box, positioned from the row's root coordinates.
        SwipeDeleteGhostHost(
            state = swipeGhost,
            modifier = Modifier.fillMaxSize(),
        )

        StarveilSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = StarveilSpacing.navContentInset),
        )
    }

    StarveilAddSheet(
        visible = addPanel,
        onDismissRequest = {
            addPanel = false
            viewModel.clearSubscriptionImport()
            viewModel.clearLinkImport()
        },
    ) {
        ProfilesAddPanel(
            clipboard = clipboardPreview,
            previewOf = viewModel::preview,
            subscriptionImport = subscriptionImport,
            linkImport = linkImport,
            importing = state.importing,
            startWithSubscription = addPanelStartsWithSubscription,
            onViewSubscription = { groupId ->
                addPanel = false
                viewModel.clearSubscriptionImport()
                viewModel.filterByGroup(groupId)
            },
            onViewNode = {
                addPanel = false
                viewModel.clearLinkImport()
            },
            onScan = {
                addPanel = false
                onScan()
            },
            onClipboard = {
                // The panel stays open: the result line is where the import
                // reports back, and closing here hid it. The card goes, so
                // the same payload is not offered twice.
                clipboardText?.let(viewModel::importMany)
                clipboardText = null
            },
            onManual = {
                addPanel = false
                onNewNode(ProfileType.VLESS)
            },
            onImportLinks = { text -> viewModel.importMany(text) },
            onImportSubscription = { url, name ->
                viewModel.importSubscription(url, name)
            },
            onCreateGroup = {
                addPanel = false
                viewModel.clearSubscriptionImport()
                viewModel.clearLinkImport()
                creatingGroup = true
            },
        )
    }

    if (filterSheet) {
        FilterSheet(
            filter = state.filter,
            countries = countries,
            onFavorites = viewModel::filterFavorites,
            onCountry = viewModel::filterByCountry,
            onClear = viewModel::clearFilter,
            onDismiss = { filterSheet = false },
        )
    }

    state.share?.let { target ->
        ShareDialog(target = target, onDismiss = viewModel::dismissShare)
    }


    chainingProfile?.let { captured ->
        // Read through to the live row: the captured value is a snapshot, so a
        // pick would otherwise leave the sheet showing the old chain — the same
        // trap the group sheet had.
        val exit = state.profiles.firstOrNull { it.nodeKey == captured.nodeKey } ?: captured
        ChainProxySheet(
            exit = exit,
            all = state.allProfiles,
            groupNames = state.groups.associate { it.id to it.name },
            onPick = { candidate ->
                viewModel.setFrontNode(exit, candidate?.nodeKey)
                // A pick is the whole interaction: leaving the sheet open would
                // ask the user to close something they are done with.
                chainingProfile = null
            },
            onDismiss = { chainingProfile = null },
        )
    }

    // B: the capsule menu — every group as a 56dp row (name + unit count +
    // current mark), the trailing ⋮ for per-group management, and "New group"
    // at the bottom. A row tap opens that group's sheet (modes + connect/stop).
    if (capsuleMenu) {
        val knownGroupIds = state.groups.mapTo(mutableSetOf()) { it.id }
        val looseCount = state.allProfiles.count { it.groupId !in knownGroupIds }
        StarveilSheet(
            onDismissRequest = { capsuleMenu = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = StarveilColors.card,
            shape = StarveilShapes.sheet,
        ) {
            Column(
                modifier = Modifier
                    .testTag("sheet-capsule-menu")
                    .navigationBarsPadding()
                    .padding(bottom = StarveilSpacing.lg)
            ) {
                Text(
                    text = stringResource(R.string.profiles_group_menu_title),
                    style = StarveilType.dialogTitle,
                    color = StarveilColors.ink,
                    modifier = Modifier.padding(
                        start = StarveilSpacing.pageMargin,
                        end = StarveilSpacing.pageMargin,
                        top = StarveilSpacing.md,
                        bottom = StarveilSpacing.sm,
                    ),
                )
                // D (z45④): the group rows scroll; "New group" stays pinned
                // at the bottom so a long list never hides the last row.
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                ) {
                    GroupMenuRow(
                        name = stringResource(R.string.profiles_tab_all),
                        count = state.allProfiles.size,
                        current = state.filter is NodeFilter.All,
                        modifier = Modifier.testTag("group-menu-all"),
                        onClick = {
                            capsuleMenu = false
                            viewModel.filterByGroup(null)
                        },
                    )
                    tabGroups.forEach { group ->
                        GroupMenuRow(
                            name = group.name,
                            count = groupCounts[group.id] ?: 0,
                            current = state.filter == NodeFilter.Group(group.id),
                            modifier = Modifier.testTag("group-menu-${group.id}"),
                            onClick = {
                                // Selecting a group switches the list to it (the
                                // capsule's primary job) and opens that group's
                                // sheet for its modes and connection.
                                capsuleMenu = false
                                viewModel.filterByGroup(group.id)
                                groupMenu = group
                            },
                            onActions = {
                                capsuleMenu = false
                                groupActionMenu = group
                            },
                        )
                    }
                    GroupMenuRow(
                        name = stringResource(R.string.profiles_group_none),
                        count = looseCount,
                        current = state.filter is NodeFilter.Ungrouped,
                        modifier = Modifier.testTag("group-menu-ungrouped"),
                        onClick = {
                            capsuleMenu = false
                            viewModel.filterUngrouped()
                        },
                    )
                }
                StarveilSheetRow(
                    text = stringResource(R.string.profiles_group_new),
                    icon = StarveilIcons.Add,
                    modifier = Modifier.testTag("group-menu-new"),
                ) {
                    capsuleMenu = false
                    creatingGroup = true
                }
            }
        }
    }

    // B: per-group actions behind the row's trailing ⋮ — rename, refresh
    // (subscription only) and delete. Works on any group without switching to
    // it first.
    groupActionMenu?.let { menuGroup ->
        val group = state.groups.firstOrNull { it.id == menuGroup.id } ?: menuGroup
        val subscription = !group.subscriptionUrl.isNullOrBlank()
        StarveilSheet(
            onDismissRequest = { groupActionMenu = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = StarveilColors.card,
            shape = StarveilShapes.sheet,
        ) {
            Column(
                modifier = Modifier
                    .testTag("sheet-group-actions")
                    .navigationBarsPadding()
                    .padding(bottom = StarveilSpacing.lg)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(
                        start = StarveilSpacing.pageMargin,
                        end = StarveilSpacing.pageMargin,
                        top = StarveilSpacing.md,
                        bottom = StarveilSpacing.sm,
                    ),
                ) {
                    Text(
                        text = group.name,
                        style = StarveilType.dialogTitle,
                        color = StarveilColors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                    GroupKindBadge(subscription = subscription)
                }
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (subscription) {
                        StarveilSheetRow(
                            text = stringResource(R.string.profiles_group_refresh),
                            icon = StarveilIcons.Refresh,
                            showDivider = false,
                        ) {
                            groupActionMenu = null
                            viewModel.refreshSubscription(group)
                        }
                    }
                    StarveilSheetRow(
                        text = stringResource(R.string.profiles_group_rename),
                        icon = StarveilIcons.Pencil,
                        showDivider = subscription,
                    ) {
                        groupActionMenu = null
                        groupToRename = group
                    }
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                }
                // D (z45④): the delete row stays pinned above the bottom
                // inset+16dp; only the middle (header + rename/refresh) can
                // scroll if it ever outgrows the sheet.
                StarveilSheetRow(
                    text = stringResource(R.string.profiles_group_delete),
                    icon = StarveilIcons.Close,
                    destructive = true,
                    showDivider = false,
                    modifier = Modifier.testTag("group-action-delete"),
                ) {
                    groupActionMenu = null
                    groupToDelete = group
                }
            }
        }
    }

    groupMenu?.let { menuGroup ->
        // Read through to the live row: the captured value is a snapshot, so
        // changing the mode would otherwise leave the chips showing the old one.
        val group = state.groups.firstOrNull { it.id == menuGroup.id } ?: menuGroup
        val inUse = state.selectedGroupId == group.id
        val subscription = !group.subscriptionUrl.isNullOrBlank()
        // A sheet, not a dialog. The dialog put four text buttons in the middle
        // of the screen and explained its own constraints in a sentence under a
        // greyed-out button; a sheet is where this page's other menus live, and
        // it has room for the group's identity and its mode in one glance.
        StarveilSheet(
            onDismissRequest = { groupMenu = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = StarveilColors.card,
            shape = StarveilShapes.sheet,
        ) {
            Column(
                modifier = Modifier
                    .testTag("sheet-group-menu")
                    .navigationBarsPadding()
                    .padding(bottom = StarveilSpacing.lg)
            ) {
                // Identity: the name, what kind of group it is, how many nodes
                // it holds. A domain-shaped name wraps rather than pushing the
                // badge off the sheet.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(
                        start = StarveilSpacing.pageMargin,
                        end = StarveilSpacing.pageMargin,
                        top = StarveilSpacing.sm,
                    ),
                ) {
                    Text(
                        text = group.name,
                        style = StarveilType.rowTitle,
                        color = StarveilColors.ink,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .testTag("group-sheet-name"),
                    )
                    Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                    // No weight here: a weight of zero throws, and the badge
                    // is the one thing in this row that should keep its own
                    // width while the name takes what is left.
                    GroupKindBadge(subscription = subscription)
                }
                Text(
                    text = stringResource(R.string.profiles_group_menu_body, group.profileIds.size),
                    style = StarveilType.tech,
                    color = StarveilColors.ink2,
                    modifier = Modifier.padding(
                        start = StarveilSpacing.pageMargin,
                        end = StarveilSpacing.pageMargin,
                        top = StarveilSpacing.xs,
                    ),
                )

                // Mode: the three choices, applied on tap, with one line that
                // describes the choice that is in force. The description is the
                // whole explanation — there is no second paragraph anywhere in
                // this sheet.
                StarveilChipRow(modifier = Modifier.padding(top = StarveilSpacing.md)) {
                    GroupMode.entries.forEach { mode ->
                        StarveilChip(
                            label = stringResource(mode.labelRes()),
                            selected = group.mode == mode,
                            onClick = { viewModel.setGroupMode(group, mode) },
                            surface = ChipSurface.Dialog,
                        )
                    }
                }
                Text(
                    text = stringResource(group.mode.descriptionRes()),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                    modifier = Modifier.padding(
                        start = StarveilSpacing.pageMargin,
                        end = StarveilSpacing.pageMargin,
                        top = StarveilSpacing.sm,
                        bottom = StarveilSpacing.md,
                    ),
                )

                // Actions. A folder is not something you connect through, so the
                // row is absent rather than disabled: a dead control plus a
                // sentence explaining why is the dialog's answer, and the mode
                // line above already says what a folder is for.
                if (group.mode != GroupMode.MANUAL && group.profileIds.isNotEmpty()) {
                    StarveilSheetRow(
                        text = stringResource(
                            if (inUse) {
                                R.string.profiles_group_connect_stop
                            } else {
                                R.string.profiles_group_connect
                            },
                        ),
                        icon = StarveilIcons.Activity,
                    ) {
                        if (inUse) viewModel.stopUsingGroup() else viewModel.selectGroup(group)
                        groupMenu = null
                    }
                }
                // B: rename, refresh and delete live in the row's trailing ⋮
                // menu; this sheet is the group's identity, mode and connection.
            }
        }
    }

    // The row's actions, as a sheet rather than a dialog: a dialog puts four
    // text buttons in the middle of the screen, and the sheet is where the rest
    // of this page's menus live. Edit is first because it is what a long-press
    // is usually for.
    rowMenu?.let { profile ->
        // Resolved here rather than from a map: one menu is open at a time, so
        // one lookup is cheaper than keeping a directory for every row.
        val frontName = profile.frontNodeKey
            ?.let { key -> state.allProfiles.firstOrNull { it.nodeKey == key }?.name }
        val chainState = if (frontName == null) {
            stringResource(R.string.profiles_row_chain_unset)
        } else {
            stringResource(
                R.string.profiles_row_chain_via,
                frontName.take(FRONT_NAME_MAX) + if (frontName.length > FRONT_NAME_MAX) "…" else "",
            )
        }
        StarveilSheet(
            onDismissRequest = { rowMenu = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            // The menu scrolls. Letting the sheet also consume the same drag
            // made the two fight after a fling: the offset oscillated until a
            // tap stopped it. Scrim, back and the row actions still dismiss.
            sheetGesturesEnabled = false,
            containerColor = StarveilColors.card,
            // Same top corners as the add sheet. Without this the menu sheet
            // took Material's default 28dp radius and the two sheets on one
            // screen disagreed.
            shape = StarveilShapes.sheet,
            dragHandle = null,
        ) {
            Column(
                modifier = Modifier
                    .testTag("sheet-row-menu")
                    .navigationBarsPadding()
                    .padding(bottom = StarveilSpacing.lg)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                ) {
                    NodeDetailHeader(
                        profile = profile,
                        groupLabel = groupNames[profile.groupId]
                            ?: stringResource(R.string.profiles_group_none),
                        health = state.health[profile.id],
                    )
                    NodeMenuSectionTitle(stringResource(R.string.profiles_menu_operations))
                    NodeMenuRow(
                        text = stringResource(R.string.profiles_row_edit),
                        icon = StarveilIcons.Pencil,
                    ) {
                        rowMenu = null
                        onEditNode(profile.type, profile.id)
                    }
                    NodeMenuRow(
                        text = stringResource(R.string.profiles_row_probe),
                        icon = StarveilIcons.Bolt,
                    ) {
                        rowMenu = null
                        probeViewModel.run(profile)
                    }
                    NodeMenuSectionTitle(stringResource(R.string.profiles_menu_manage))
                    NodeMenuRow(
                        text = stringResource(
                            if (profile.favorite) R.string.profiles_favorite_remove else R.string.profiles_favorite_add,
                        ),
                        icon = if (profile.favorite) StarveilIcons.StarFilled else StarveilIcons.StarOutline,
                    ) {
                        rowMenu = null
                        viewModel.toggleFavorite(profile)
                        favoriteFollowId = profile.id
                        favoriteFollowToken++
                    }
                    NodeMenuRow(
                        text = stringResource(R.string.profiles_row_share),
                        icon = StarveilIcons.External,
                    ) {
                        rowMenu = null
                        viewModel.shareNode(profile)
                    }
                    NodeMenuRow(
                        text = stringResource(R.string.profiles_row_chain),
                        icon = StarveilIcons.Link,
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = chainState,
                                    style = StarveilType.rowSub,
                                    color = StarveilColors.ink2,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
                                )
                                Spacer(modifier = Modifier.width(StarveilSpacing.xs))
                                InlineChevron(
                                    size = StarveilSpacing.chevronInline,
                                    direction = ChevronDirection.Right,
                                    tint = StarveilColors.ink2,
                                    textSize = StarveilType.rowSub.fontSize,
                                    modifier = Modifier.alignByBaseline(),
                                )
                            }
                        },
                    ) {
                        rowMenu = null
                        chainingProfile = profile
                    }
                    NodeMenuRow(
                        text = stringResource(R.string.profiles_row_move),
                        icon = StarveilIcons.Swap,
                    ) {
                        rowMenu = null
                        movingProfile = profile
                    }
                    // No second "Manage" heading: the one above already covers
                    // this group, and a repeated heading reads as a new section.
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                }
                // D (z45④): delete stays pinned above inset+16dp; the long
                // middle scrolls when the natural content exceeds the sheet.
                NodeMenuRow(
                    text = stringResource(R.string.profiles_delete_node),
                    icon = StarveilIcons.Close,
                    destructive = true,
                    modifier = Modifier.testTag("row-menu-delete"),
                ) {
                    rowMenu = null
                    nodeToDelete = profile
                }
            }
        }
    }

    StagedProbeDialog(state = probeState, onDismiss = probeViewModel::dismiss)

    nodeToDelete?.let { profile ->
        StarveilDialog(
            containerColor = StarveilColors.card,
            shape = StarveilShapes.dialog,
            onDismissRequest = { nodeToDelete = null },
            title = { Text(stringResource(R.string.profiles_node_delete_title)) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = StarveilSpacing.dialogTextMaxHeight)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
                ) {
                    Text(stringResource(R.string.profiles_node_delete_body, profile.name))
                    val dependents = state.allProfiles.count { it.frontNodeKey == profile.nodeKey }
                    if (dependents > 0) {
                        Text(stringResource(R.string.profiles_delete_front_dependents, dependents))
                    }
                }
            },
            confirmButton = {
                StarveilDialogActions(
                    confirmLabel = stringResource(R.string.profiles_delete_confirm),
                    onConfirm = {
                        deleteNode(profile)
                        nodeToDelete = null
                    },
                    dismissLabel = stringResource(R.string.profiles_group_cancel),
                    onDismiss = { nodeToDelete = null },
                    destructive = true,
                )
            },
        )
    }

    groupToRename?.let { group ->
        GroupNameDialog(
            title = stringResource(R.string.profiles_group_rename_title),
            initial = group.name,
            onDismiss = { groupToRename = null },
            onConfirm = { name ->
                viewModel.renameGroup(group, name)
                groupToRename = null
            },
        )
    }

    groupToDelete?.let { group ->
        // Deleting a container is not the same as deleting its contents, so
        // the folder case asks. The two exceptions say why they do not ask:
        // a subscription's nodes cannot outlive their address, and a region
        // group never owned any nodes to begin with.
        val isSubscription = group.subscriptionUrl != null
        val isRegion = group.region != null
        val count = group.profileIds.size
        // Nothing to keep or take: an empty folder has one sensible action.
        val empty = !isSubscription && !isRegion && count == 0
        StarveilDialog(
            containerColor = StarveilColors.card,
            shape = StarveilShapes.dialog,
            onDismissRequest = { groupToDelete = null },
            title = {
                Text(
                    if (isSubscription) {
                        stringResource(R.string.profiles_group_unsubscribe_title, group.name)
                    } else {
                        stringResource(R.string.profiles_group_delete_title_name, group.name)
                    },
                )
            },
            text = {
                Text(
                    when {
                        isSubscription -> stringResource(R.string.profiles_group_unsubscribe_body)
                        isRegion -> stringResource(R.string.profiles_group_delete_region_body)
                        empty -> stringResource(R.string.profiles_group_delete_empty_body)
                        else -> stringResource(R.string.profiles_group_delete_body_count, count)
                    },
                )
            },
            confirmButton = {
                if (isSubscription || isRegion || empty) {
                    StarveilDialogActions(
                        confirmLabel = stringResource(R.string.profiles_group_delete),
                        onConfirm = {
                            viewModel.deleteGroup(group, deleteProfiles = isSubscription)
                            groupToDelete = null
                        },
                        dismissLabel = stringResource(R.string.profiles_group_cancel),
                        onDismiss = { groupToDelete = null },
                        destructive = true,
                    )
                } else {
                    // Three actions stacked full-width, 52dp each, sm gap:
                    // destructive first (with the impact count), then the
                    // keep-nodes key, then cancel.
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
                    ) {
                        StarveilButton(
                            text = stringResource(R.string.profiles_group_delete_with_nodes, count),
                            onClick = {
                                viewModel.deleteGroup(group, deleteProfiles = true)
                                groupToDelete = null
                            },
                            confirm = true,
                            destructive = true,
                            wide = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = StarveilSpacing.buttonHeight),
                        )
                        StarveilButton(
                            text = stringResource(R.string.profiles_group_delete_keep),
                            onClick = {
                                viewModel.deleteGroup(group, deleteProfiles = false)
                                groupToDelete = null
                            },
                            secondary = true,
                            wide = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = StarveilSpacing.buttonHeight),
                        )
                        StarveilButton(
                            text = stringResource(R.string.profiles_group_cancel),
                            onClick = { groupToDelete = null },
                            secondary = true,
                            wide = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = StarveilSpacing.buttonHeight),
                        )
                    }
                }
            },
        )
    }

    if (creatingGroup) {
        GroupNameDialog(
            title = stringResource(R.string.profiles_group_new_title),
            initial = "",
            onDismiss = { creatingGroup = false },
            onConfirm = { name ->
                viewModel.createGroup(name)
                creatingGroup = false
            },
        )
    }

    movingProfile?.let { profile ->
        StarveilDialog(
            containerColor = StarveilColors.card,
            shape = StarveilShapes.dialog,
            onDismissRequest = { movingProfile = null },
            title = { Text(stringResource(R.string.profiles_group_move_title, profile.name)) },
            text = {
                // D (z45④): a long group list scrolls inside a capped text
                // block; the dialog itself stays on screen at every scale.
                Column(
                    modifier = Modifier
                        .heightIn(max = StarveilSpacing.dialogTextMaxHeight)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
                ) {
                    // "No group" first: taking a node back out is as common as
                    // putting it in, and a node from a share link starts there.
                    StarveilButton(
                        text = stringResource(R.string.profiles_group_none),
                        onClick = {
                            viewModel.moveToGroup(profile, null)
                            movingProfile = null
                        },
                        secondary = true,
                        wide = true,
                        shape = StarveilShapes.menu,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = StarveilSpacing.buttonHeight),
                    )
                    state.groups.forEach { group ->
                        StarveilButton(
                            text = group.name,
                            onClick = {
                                viewModel.moveToGroup(profile, group.id)
                                movingProfile = null
                            },
                            enabled = group.id != profile.groupId,
                            secondary = true,
                            wide = true,
                            shape = StarveilShapes.menu,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = StarveilSpacing.buttonHeight),
                        )
                    }
                }
            },
            confirmButton = {
                StarveilDialogCloseButton(
                    label = stringResource(R.string.profiles_group_cancel),
                    onClick = { movingProfile = null },
                )
            },
        )
    }
}

/** Name entry, shared by "new group" and "rename". */
@Composable
private fun GroupNameDialog(
    title: String,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember(initial) { mutableStateOf(initial) }
    StarveilDialog(
            containerColor = StarveilColors.card,
            shape = StarveilShapes.dialog,
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            StarveilTextField(
                value = name,
                onValueChange = { name = it },
                label = stringResource(R.string.profiles_group_name_label),
                                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            StarveilDialogActions(
                confirmLabel = stringResource(R.string.profiles_group_save),
                onConfirm = { onConfirm(name) },
                confirmEnabled = name.isNotBlank(),
                dismissLabel = stringResource(R.string.profiles_group_cancel),
                onDismiss = onDismiss,
            )
        },
    )
}

@Composable
private fun ShareDialog(target: ShareTarget, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    var copiedJson by remember { mutableStateOf(false) }

    StarveilDialog(
            containerColor = StarveilColors.card,
            shape = StarveilShapes.dialog,
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.profiles_share_title, target.name)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = StarveilSpacing.dialogTextMaxHeight)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val link = target.link
                if (link == null) {
                    Text(
                        text = stringResource(R.string.profiles_share_unavailable),
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink2,
                    )
                } else {
                    QrCode(content = link, modifier = Modifier.size(QR_SIZE))
                    Text(
                        text = link,
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink2,
                    )
                    StarveilPillAction(
                        text = stringResource(
                            if (copied) R.string.profiles_share_copied else R.string.profiles_share_copy,
                        ),
                        onClick = {
                            writeClipboard(context, link, "Starveil node")
                            copied = true
                        },
                    )
                }
                target.json?.let { json ->
                    StarveilPillAction(
                        text = stringResource(
                            if (copiedJson) R.string.profiles_share_json_copied
                            else R.string.profiles_share_copy_json,
                        ),
                        onClick = {
                            writeClipboard(context, json, "Starveil sing-box config")
                            copiedJson = true
                        },
                    )
                }
                // A link is one node's grammar and a front is a second node,
                // so the front cannot travel with it. Saying that here is the
                // difference between a shared node and a shared node that
                // silently behaves differently.
                if (target.omitsFront) {
                    Text(
                        text = stringResource(R.string.profiles_share_no_front),
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink2,
                    )
                }
            }
        },
        confirmButton = {
            StarveilDialogCloseButton(
                label = stringResource(R.string.profiles_group_cancel),
                onClick = onDismiss,
            )
        },
    )
}

@Composable
private fun QrCode(content: String, modifier: Modifier = Modifier) {
    // Encoding a few hundred bytes into a bitmap is not free, and the link does
    // not change while the sheet is open.
    val image = remember(content) {
        runCatching {
            BarcodeEncoder().encodeBitmap(content, BarcodeFormat.QR_CODE, QR_PX, QR_PX)
        }.getOrNull()
    }
    if (image == null) {
        // Too long for a QR code, or the encoder refused. The link is still on
        // screen to copy, so say what happened rather than showing a blank box.
        Text(
            text = stringResource(R.string.profiles_share_no_qr),
            style = StarveilType.rowSub,
            color = StarveilColors.ink2,
        )
        return
    }
    Image(
        bitmap = image.asImageBitmap(),
        contentDescription = stringResource(R.string.profiles_share_qr_description),
        modifier = modifier,
    )
}

/** Rendered at 512px and scaled down, so the code stays crisp when scanned. */
private const val QR_PX = 512
private val QR_SIZE = StarveilSpacing.profileQrSize


/**
 * A message as the user reads it.
 *
 * The one place this feature's copy lives, so the view model can stay free of
 * it (C1) and the wording sits with the rest of the app's.
 */
@Composable
private fun ProfilesMessage.text(): String = when (this) {
    is ProfilesMessage.AutoPicked ->
        stringResource(R.string.profiles_auto_picked, name, ms)
    ProfilesMessage.AutoPickFailed -> stringResource(R.string.profiles_auto_pick_failed)
    ProfilesMessage.AutoHint -> stringResource(R.string.profiles_auto_hint)
    is ProfilesMessage.AddedNode -> stringResource(R.string.profiles_msg_added, name)
    is ProfilesMessage.ImportedNodes ->
        if (dropped == 0) {
            stringResource(R.string.profiles_msg_imported, count)
        } else {
            stringResource(R.string.profiles_msg_imported_skipped, count, dropped)
        }
    is ProfilesMessage.Existing ->
        if (name.isBlank()) {
            stringResource(R.string.profiles_msg_exists)
        } else {
            stringResource(R.string.profiles_msg_exists_named, name)
        }
    is ProfilesMessage.ImportedPartially ->
        stringResource(R.string.profiles_msg_imported_partial, count, failures.size)
    is ProfilesMessage.ImportFailed -> stringResource(R.string.profiles_msg_import_failed, failure.text())
    is ProfilesMessage.Refreshed ->
        if (dropped == 0) {
            stringResource(R.string.profiles_msg_refreshed, count)
        } else {
            stringResource(R.string.profiles_msg_refreshed_skipped, count, dropped)
        }
    is ProfilesMessage.RefreshFailed -> stringResource(R.string.profiles_msg_refresh_failed, reason.text())
    is ProfilesMessage.GroupedByRegion -> stringResource(R.string.profiles_msg_grouped, regions)
    is ProfilesMessage.GroupCreated -> stringResource(R.string.profiles_msg_group_created, name)
    is ProfilesMessage.FrontInvalidated -> stringResource(R.string.profiles_front_invalidated, exitName)
    ProfilesMessage.NoRegionsFound -> stringResource(R.string.profiles_msg_no_regions)
    is ProfilesMessage.External -> text
}

/**
 * A failure as the user reads it.
 *
 * The core returns data, not sentences (C1): a line number is useful only if
 * it can be phrased in the reader's language, and a parser message can quote
 * the body — which carries credentials.
 */
@Composable
private fun ImportFailure.text(): String = when (this) {
    ImportFailure.NothingToImport -> stringResource(R.string.profiles_failure_nothing)
    ImportFailure.LinkUnparseable -> stringResource(R.string.profiles_failure_link)
    is ImportFailure.Subscription -> reason.text()
}

@Composable
private fun SubscriptionFailure.text(): String = when (this) {
    SubscriptionFailure.Network -> stringResource(R.string.profiles_failure_network)
    is SubscriptionFailure.Http -> stringResource(R.string.profiles_failure_http, code)
    is SubscriptionFailure.MalformedDocument -> {
        // A local copy: `line` comes from another module and cannot be smart-cast.
        val at = line
        when {
            format == DocumentFormat.YAML && at != null ->
                stringResource(R.string.profiles_failure_yaml_line, at)
            format == DocumentFormat.JSON && at != null ->
                stringResource(R.string.profiles_failure_json_line, at)
            else -> stringResource(R.string.profiles_failure_document)
        }
    }
    SubscriptionFailure.NoUsableNodes -> stringResource(R.string.profiles_failure_no_nodes)
    SubscriptionFailure.SaveFailed -> stringResource(R.string.profiles_failure_save)
}

/**
 * The node card (§6.3): name, group label, status dot, latency mini-curve and
 * the latency number.
 *
 * A card rather than a dense list row because it has to carry a curve, and a
 * curve beside a name needs the vertical room a row does not have — hence the
 * spec's 72dp minimum.
 */

/**
 * B1: whether the list draws per-group headers (each with its own ⋮).
 *
 * The active-group tab replaces the headers with the caption row, and a
 * search spans groups so it has no group menu; otherwise every non-empty
 * section (including a single one) gets a header.
 */
internal fun showGroupHeaders(
    activeGroup: ProxyGroup?,
    searching: Boolean,
    hasSections: Boolean,
): Boolean = activeGroup == null && !searching && hasSections

/** One item in the node grid: a full-width header, a card, or a full-width note. */
private sealed interface NodeGridEntry {
    data class Header(val section: NodeSection) : NodeGridEntry
    data class Card(val profile: Profile) : NodeGridEntry
    data class Empty(val section: NodeSection) : NodeGridEntry
    data object TimedOut : NodeGridEntry
}

/**
 * D2: a profile group's header. The count is an attribute of the name, so it
 * sits right after it as "· N 个节点" instead of floating at the row's end;
 * the name keeps both ends (middle ellipsis) and the count is never cut. Only
 * a group that has a menu gets the ⋮ — the ungrouped bucket has none, so its
 * right end stays empty with no reserved slot.
 */
@Composable
internal fun ProfileGroupHeader(
    name: String,
    nodeCount: Int,
    mode: GroupMode?,
    onMenu: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val countText = stringResource(
        if (nodeCount == 1) R.string.profiles_group_node_count_one else R.string.profiles_group_node_count,
        nodeCount,
    )
    val a11y = stringResource(R.string.profiles_group_a11y, name, countText)
    // D2: a long name may truncate but never below 96dp; a short name still
    // hugs its count instead of reserving a 96dp slot.
    val density = LocalDensity.current
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val nameKeepsMinWidth = remember(name, density.fontScale) {
        measurer.measure(name, StarveilType.sectionHeading, maxLines = 1, softWrap = false).size.width >=
            with(density) { StarveilSpacing.groupNameMinWidth.toPx() }
    }
    StarveilGroupHeading(
        name = name,
        countText = countText,
        a11y = a11y,
        modeLabel = if (mode != null && mode != GroupMode.MANUAL) {
            stringResource(mode.labelRes()).uppercase()
        } else {
            null
        },
        menuDescription = stringResource(R.string.profiles_group_actions),
        onMenu = onMenu,
        nameMinWidth = if (nameKeepsMinWidth) StarveilSpacing.groupNameMinWidth else null,
        modifier = modifier.testTag("profile-group-header"),
    )
}

/** A group's name, mode and count, over its half of the grid. */
@Composable
private fun GroupSectionHeader(
    section: NodeSection,
    onMenu: (ProxyGroup) -> Unit,
) {
    ProfileGroupHeader(
        name = section.group?.name ?: stringResource(R.string.profiles_group_none),
        nodeCount = section.nodes.size,
        mode = section.group?.mode,
        onMenu = section.group?.let { selected -> { onMenu(selected) } },
    )
}

/**
 * One node, as a block in a two-column grid.
 *
 * The card is one target; the star, the ⋮ and the latency pill are the three
 * smaller targets inside it. The ⋮ is why the page no longer needs a
 * "long-press a node" hint: edit, share, move and delete all live behind a
 * control the reader can see.
 */
/**
 * E-G1: a node owned by a subscription (or a derived region group) is managed
 * by its source, so it cannot be swipe-deleted or deleted via TalkBack.
 */
internal fun isSubscriptionNode(profile: Profile, groups: List<ProxyGroup>): Boolean =
    groups.any { group ->
        group.id == profile.groupId && (group.subscriptionUrl != null || group.region != null)
    }

/**
 * B2: the row's menu actions, mirrored as TalkBack custom actions.
 *
 * Edit, share, chain and move are always available; delete is manual-only
 * (E-G1: subscription nodes keep delete in the menu but not as a custom
 * action). The favourite star and the probe pill are their own targets, so
 * they are not repeated here.
 */
internal fun Modifier.nodeRowActions(
    a11yDeletable: Boolean,
    editLabel: String,
    onEdit: () -> Unit,
    shareLabel: String,
    onShare: () -> Unit,
    chainLabel: String,
    onChain: () -> Unit,
    moveLabel: String,
    onMove: () -> Unit,
    deleteLabel: String,
    onDelete: () -> Unit,
): Modifier = semantics {
    customActions = buildList {
        add(CustomAccessibilityAction(editLabel) { onEdit(); true })
        add(CustomAccessibilityAction(shareLabel) { onShare(); true })
        add(CustomAccessibilityAction(chainLabel) { onChain(); true })
        add(CustomAccessibilityAction(moveLabel) { onMove(); true })
        if (a11yDeletable) add(CustomAccessibilityAction(deleteLabel) { onDelete(); true })
    }
}

@Composable
private fun NodeCard(
    modifier: Modifier = Modifier,
    profile: Profile,
    /** E-G1: subscription nodes keep menu delete but lose the TalkBack action. */
    a11yDeletable: Boolean = true,
    /** ":443", "VLESS" or "#2" when another row would read the same. */
    nameSuffix: String? = null,
    health: NodeHealth?,
    selected: Boolean,
    highlighted: Boolean,
    testing: Boolean,
    onSelect: () -> Unit,
    onMenu: () -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onChain: () -> Unit,
    onMove: () -> Unit,
    onDeleteNow: () -> Unit,
    onFavorite: () -> Unit,
    onRetest: () -> Unit,
) {
    val reading = latencyReading(profile, health)
    val editLabel = stringResource(R.string.profiles_row_edit)
    val shareLabel = stringResource(R.string.profiles_row_share)
    val chainLabel = stringResource(R.string.profiles_row_chain)
    val moveLabel = stringResource(R.string.profiles_row_move)
    val a11yLabel = stringResource(R.string.profiles_delete, profile.name)
    StarveilNodeRow(
        profile = profile,
        nameSuffix = nameSuffix,
        selected = selected,
        highlighted = highlighted,
        onClick = onSelect,
        // B2: long-press or the D-pad Menu key opens the same rowMenu sheet;
        // the old two-item dropdown is gone.
        onLongClick = onMenu,
        modifier = modifier
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Menu) {
                    onMenu()
                    true
                } else {
                    false
                }
            }
            .nodeRowActions(
                a11yDeletable = a11yDeletable,
                editLabel = editLabel,
                onEdit = onEdit,
                shareLabel = shareLabel,
                onShare = onShare,
                chainLabel = chainLabel,
                onChain = onChain,
                moveLabel = moveLabel,
                onMove = onMove,
                deleteLabel = a11yLabel,
                onDelete = onDeleteNow,
            ),
        favorite = profile.favorite,
        onFavorite = onFavorite,
        trailing = {
            LatencyPill(
                reading = reading,
                selected = selected,
                testing = testing,
                onRetest = onRetest,
            )
        },
    )
}

/** The latency as one pill: a tinted bed whose colour is the verdict. */
@Composable
internal fun LatencyPill(
    reading: LatencyReading,
    selected: Boolean,
    testing: Boolean,
    onRetest: () -> Unit,
) {
    val timeout = !testing && reading is LatencyReading.Timeout
    val unknown = !testing && reading is LatencyReading.Untested
    val failure = timeout
    val ink = when {
        testing -> StarveilColors.ink2
        reading is LatencyReading.Value -> {
            // The same grade the picker and the home tile use; a fast reading
            // from an unreliable window is never green.
            latencyColor(latencyGrade(reading.ms, reading.reliable))
        }
        timeout -> StarveilColors.err
        else -> StarveilColors.ink2
    }
    val text = when {
        testing -> stringResource(R.string.profiles_latency_testing)
        reading is LatencyReading.Value -> "${reading.ms} ms"
        reading is LatencyReading.Timeout -> stringResource(R.string.profiles_latency_timeout)
        else -> stringResource(R.string.profiles_latency_untested)
    }
    StarveilLatencyPill(
        label = text,
        tone = ink,
        selected = selected,
        outline = !selected && !timeout,
        tinted = false,
        failure = failure,
        unknown = unknown,
        width = StarveilSpacing.nodePillWidth,
        measuring = testing,
        onClick = if (testing) null else onRetest,
        // E-A5: 48dp tall; the star and overflow 48dp targets own the edges,
        // leaving the pill's effective hit zone at the middle 28×48dp.
        hitHeight = StarveilSpacing.touchTarget,
    )
}

/** A 34dp action with a 48dp touch target, for the tabs row and a header. */
@Composable
internal fun SmallAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: androidx.compose.ui.graphics.Color = StarveilColors.ink2,
    modifier: Modifier = Modifier,
    interactionSource: androidx.compose.foundation.interaction.MutableInteractionSource? = null,
) {
    val fallback = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val interaction = interactionSource ?: fallback
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier = modifier
            .size(StarveilSpacing.touchTarget)
            .clip(CircleShape)
            .background(
                if (pressed) StarveilColors.accentSoft else androidx.compose.ui.graphics.Color.Transparent,
                CircleShape,
            )
            .focusRing(StarveilSpacing.focusRingRadiusPill, StarveilColors.accent)
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(color = StarveilColors.accentSoft),
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        StarveilAutoMirroredIcon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(StarveilSpacing.iconDefaultSize),
        )
    }
}

@Composable
private fun NodeDetailHeader(
    profile: Profile,
    groupLabel: String,
    health: NodeHealth?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = StarveilSpacing.pageMargin, vertical = StarveilSpacing.lg),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProtocolAvatar(label = profile.type.avatarLabel(), tone = profile.type.protocolTone())
            Spacer(modifier = Modifier.width(StarveilSpacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = profile.displayName(),
                    style = StarveilType.rowTitle,
                    color = StarveilColors.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                // The avatar already says the protocol; this line says which
                // group the node belongs to, so the two facts are not printed
                // twice in two centimetres.
                MetaBadge(
                    label = groupLabel,
                    bed = StarveilColors.segBg,
                    ink = StarveilColors.ink2,
                )
            }
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.md))
        Text(
            text = "${profile.server}:${profile.port}",
            style = StarveilType.tech,
            color = StarveilColors.ink2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (health != null) {
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            Text(
                text = detailHealthLine(profile, health),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            NodeHealthChart(
                health = health,
                contentDescription = stringResource(
                    R.string.profiles_detail_chart_desc,
                    profile.displayName(),
                ),
                height = StarveilSpacing.detailHealthChartHeight,
            )
        }
    }
}

/** The status and the last reading, in one line. */
@Composable
private fun detailHealthLine(profile: Profile, health: NodeHealth): String {
    val status = when (health.status) {
        NodeStatus.UP -> stringResource(R.string.profiles_status_up)
        NodeStatus.DOWN -> stringResource(R.string.profiles_status_down)
        NodeStatus.UNTESTED -> stringResource(R.string.profiles_status_untested)
    }
    val reading = when (val value = latencyReading(profile, health)) {
        is LatencyReading.Value -> "${value.ms} ms"
        LatencyReading.Timeout -> stringResource(R.string.profiles_latency_timeout)
        LatencyReading.Untested -> stringResource(R.string.profiles_latency_untested_value)
    }
    return "$status · $reading"
}

/**
 * The protocol as a tile, for the sheet's header.
 *
 * At 1.0 it is a 56dp square; with a larger font the box grows wider (and
 * taller if the line needs it) so "Hysteria2" and "WireGuard" are read whole
 * instead of clipped to "VLE" or abbreviated. The box owns the single
 * contentDescription, so TalkBack says the protocol once.
 */
@Composable
internal fun ProtocolAvatar(
    label: String,
    tone: HubTone,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .heightIn(min = StarveilSpacing.secondaryRowHeight)
            .widthIn(min = StarveilSpacing.secondaryRowHeight)
            .clip(StarveilShapes.card)
            .background(tone.bg)
            .clearAndSetSemantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = StarveilType.rowTitle,
            color = StarveilColors.ink,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(
                horizontal = StarveilSpacing.sm,
                vertical = StarveilSpacing.xs,
            ),
        )
    }
}

/** The full protocol word the header tile shows; disambiguation keeps shortName. */
internal fun ProfileType.avatarLabel(): String = when (this) {
    ProfileType.VLESS -> "VLESS"
    ProfileType.TROJAN -> "Trojan"
    ProfileType.SHADOWSOCKS -> "SS"
    ProfileType.VMESS -> "VMess"
    ProfileType.HYSTERIA2 -> "Hysteria2"
    ProfileType.TUIC -> "TUIC"
    ProfileType.WIREGUARD -> "WireGuard"
    ProfileType.OTHER -> "?"
}

/** A small metadata tag: protocol family on a row, group on a sheet. */
@Composable
private fun MetaBadge(
    label: String,
    bed: Color,
    ink: Color,
    modifier: Modifier = Modifier,
) {
    Text(
        text = label,
        style = StarveilType.tech,
        color = ink,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = modifier
            .clip(RoundedCornerShape(StarveilSpacing.xs))
            .background(bed)
            .padding(horizontal = StarveilSpacing.typeBadgeHorizontal, vertical = StarveilSpacing.typeBadgeVertical),
    )
}

/** Protocol avatars sit on the one neutral sunken bed. */
@Composable
private fun ProfileType.protocolTone(): HubTone =
    HubTone(bg = StarveilColors.sunken, ink = StarveilColors.ink2)

@Composable
private fun StatusDot(status: NodeStatus, modifier: Modifier = Modifier) {
    val description = when (status) {
        NodeStatus.UP -> stringResource(R.string.profiles_status_up)
        NodeStatus.DOWN -> stringResource(R.string.profiles_status_down)
        NodeStatus.UNTESTED -> stringResource(R.string.profiles_status_untested)
    }
    // Untested is hollow: a filled grey dot reads as a verdict, and "nobody has
    // measured this" is the absence of one.
    if (status == NodeStatus.UNTESTED) {
        Box(
            modifier = modifier
                .size(STATUS_DOT_SIZE)
                .clip(CircleShape)
                .border(StarveilSpacing.strokeMid, StarveilColors.chipB, CircleShape)
                .semantics { contentDescription = description },
        )
        return
    }
    val motionScale = effectiveMotionScale()
    val face by animateColorAsState(
        targetValue = if (status == NodeStatus.UP) StarveilColors.ok else StarveilColors.err,
        animationSpec = Motion.standard(Motion.colorSync, motionScale),
        label = "status-dot",
    )
    // A 3dp halo around the dot, at the dot's own colour: it makes a healthy
    // node look lit rather than printed, and it costs one more circle.
    Box(
        modifier = modifier
            .size(STATUS_DOT_SIZE + StarveilSpacing.statusDot)
            .clip(CircleShape)
            .background(face.copy(alpha = 0.16f))
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(STATUS_DOT_SIZE)
                .clip(CircleShape)
                .background(face),
        )
    }
}

/** What the card's latency number says, and whether it is a real reading. */
internal sealed interface LatencyReading {
    /** [reliable] is false when the window's availability is poor. */
    data class Value(val ms: Long, val reliable: Boolean = true) : LatencyReading

    /** The last probe did not come back. */
    data object Timeout : LatencyReading

    /** Nothing has been measured, by the sampler or by hand. */
    data object Untested : LatencyReading
}

/**
 * Which number the card shows.
 *
 * The curve's own value wins when there is one, so the number and the line
 * cannot disagree. A failed *latest* probe takes precedence over both: the
 * smoothed value is still meaningful, but the card is reporting "right now",
 * and "right now" is that the node did not answer.
 *
 * `Profile.latencyMs` is the fallback, not the first choice. It is what the
 * manual "test latency" button writes, and it is the only reading a node has
 * until the sampler has collected a few — showing "untested" next to a node the
 * user just measured would be a lie.
 */
internal fun latencyReading(profile: Profile, health: NodeHealth?): LatencyReading {
    // Read once into a local: `NodeHealth` is in another module, so its
    // properties cannot be smart-cast after a null check.
    val ema = health?.emaMs
    return when {
        health?.latest?.reachable == false -> LatencyReading.Timeout
        ema != null -> LatencyReading.Value(
            ema,
            reliable = health.band != com.justnpcx.starveil.core.model.AvailabilityBand.POOR,
        )
        profile.latencyMs >= 0 -> LatencyReading.Value(profile.latencyMs)
        else -> LatencyReading.Untested
    }
}

/** §6.3 card metrics. */
private val NODE_ROW_MIN_HEIGHT = StarveilSpacing.profileNodeRowMinHeight

/** How many placeholders fill the card while the list is being read. */
private const val SKELETON_ROWS = 5

/**
 * One card's worth of the list: a group, or no group at all, and the nodes shown
 * under it.
 *
 * A value rather than grouping inside the LazyColumn's item lambda: the list's
 * shape is then computed once per state change, and the highlight scroll can ask
 * where a node is without a second traversal.
 */
private data class NodeSection(val group: ProxyGroup?, val nodes: List<Profile>)
private val SELECTED_BORDER_WIDTH = StarveilSpacing.selectedBorderWidth
private val STATUS_DOT_SIZE = StarveilSpacing.profileStatusDot
private val SPARKLINE_WIDTH = StarveilSpacing.sparklineWidth
private val SPARKLINE_HEIGHT = StarveilSpacing.healthChartHeight

/** §2.1's "GlowPrimaryDim": the halo a selected card is lit with. */
private const val SELECTED_HALO_ALPHA = 0.16f


/**
 * The one bar that narrows the list: search, and the filter at its end.
 *
 * One field rather than a search box with a second control beside it: both do
 * the same job to the same list, and two rounded rectangles side by side read
 * as two unrelated things. The funnel carries a dot when a filter is on, so the
 * list cannot be narrowed by something invisible.
 */
@Composable
private fun SearchFilterBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    filterActive: Boolean,
    onOpenFilter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    StarveilSearchField(
        value = query,
        onValueChange = { next -> if (next.isEmpty()) onClear() else onQueryChange(next) },
        placeholder = stringResource(R.string.profiles_search_hint),
        modifier = modifier.testTag("profiles-search"),
        trailing = {
            Box {
                IconButton(
                    onClick = onOpenFilter,
                    modifier = Modifier
                        .size(StarveilSpacing.touchTarget)
                        .focusRing(StarveilSpacing.focusRingRadiusPill, StarveilColors.accent)
                        .testTag("profiles-filter-button"),
                ) {
                    Icon(
                        imageVector = StarveilIcons.Filter,
                        contentDescription = stringResource(
                            if (filterActive) {
                                R.string.profiles_filter_active
                            } else {
                                R.string.profiles_filter_open
                            },
                        ),
                        tint = if (filterActive) StarveilColors.accent else StarveilColors.ink2,
                        modifier = Modifier.size(StarveilSpacing.glyph18),
                    )
                }
                if (filterActive) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = -StarveilSpacing.statusDot, y = StarveilSpacing.statusDot)
                            .size(StarveilSpacing.statusDot)
                            .background(StarveilColors.accent, CircleShape)
                            .testTag("profiles-filter-active-dot"),
                    )
                }
            }
        },
    )
}

/**
 * The filter sheet.
 *
 * A sheet rather than a row of chips on the page: the chips mixed favorites,
 * "all", countries and subscription names in one horizontal strip that could
 * not show what it held. Here each kind is a section, and the funnel that opens
 * it is the only thing the page has to carry.
 *
 * A filter is still one value, not a set of switches — favorites, a country and
 * a group are alternatives. Choosing one in any section replaces what the
 * others had, which is why the favorites switch turns itself off when a country
 * is picked.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(
    filter: NodeFilter,
    countries: List<String>,
    onFavorites: (Boolean) -> Unit,
    onCountry: (String?) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    StarveilSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sheet,
    ) {
        Column(
            modifier = Modifier
                .testTag("sheet-filter")
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = StarveilSpacing.lg)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = StarveilSpacing.pageMargin, end = StarveilSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.profiles_filter_title),
                    style = StarveilType.dialogTitle,
                    color = StarveilColors.ink,
                    modifier = Modifier.weight(1f),
                )
                StarveilTextButton(onClick = onClear, enabled = filter !is NodeFilter.All) {
                    Text(
                        text = stringResource(R.string.profiles_filter_clear),
                        style = StarveilType.rowSub,
                        color = if (filter is NodeFilter.All) {
                            StarveilColors.ink2
                        } else {
                            StarveilColors.selInk
                        },
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StarveilSpacing.secondaryRowHeight)
                    .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
                    .toggleable(
                        value = filter is NodeFilter.Favorites,
                        role = Role.Switch,
                        onValueChange = { next -> onFavorites(next) },
                    )
                    .padding(
                        start = StarveilSpacing.pageMargin,
                        end = StarveilSpacing.md,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.profiles_filter_favorites),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink,
                    modifier = Modifier.weight(1f),
                )
                StarveilSwitch(
                    checked = filter is NodeFilter.Favorites,
                    onCheckedChange = null,
                )
            }
            if (countries.isNotEmpty()) {
                FilterSection(stringResource(R.string.profiles_filter_country))
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = StarveilSpacing.pageMargin),
                    horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
                ) {
                    countries.forEach { iso ->
                        val selected = filter == NodeFilter.Country(iso)
                        StarveilChip(
                            // The code, not a translated country name: the name
                            // is the locale's business and the flag already says
                            // which country this is.
                            label = iso,
                            selected = selected,
                            onClick = { onCountry(if (selected) null else iso) },
                            surface = ChipSurface.Dialog,
                        )
                    }
                }
            }
        }
    }
}

/** A section caption inside the filter sheet. */
@Composable
private fun FilterSection(text: String) {
    Text(
        text = text.uppercase(),
        style = StarveilType.tech,
        color = StarveilColors.ink2,
        modifier = Modifier.padding(
            start = StarveilSpacing.pageMargin,
            end = StarveilSpacing.pageMargin,
            top = StarveilSpacing.lg,
            bottom = StarveilSpacing.sm,
        ),
    )
}

/** Tap target padding around the latency badge. */
private val LATENCY_TOUCH_CORNER = StarveilSpacing.latencyTouchCorner

/**
 * The latency column: wide enough for "1023 ms" at the inline size and for
 * "timeout" in the mono face, so neither the unit nor the word is ever clipped.
 */
private val LATENCY_COLUMN_WIDTH = StarveilSpacing.latencyColumnWidth

@Composable
private fun Hint(text: String) {
    Text(
        text = text,
        style = StarveilType.rowSub,
        color = StarveilColors.ink2,
    )
}

private fun GroupMode.labelRes(): Int = when (this) {
    GroupMode.MANUAL -> R.string.profiles_group_mode_folder
    GroupMode.SELECTOR -> R.string.profiles_group_mode_selector
    GroupMode.URL_TEST -> R.string.profiles_group_mode_urltest
}

/** One line describing the mode in force. The sheet's only explanation. */
private fun GroupMode.descriptionRes(): Int = when (this) {
    GroupMode.MANUAL -> R.string.profiles_group_mode_folder_desc
    GroupMode.SELECTOR -> R.string.profiles_group_mode_selector_desc
    GroupMode.URL_TEST -> R.string.profiles_group_mode_urltest_desc
}

/**
 * The group's kind, as a badge.
 *
 * Subscription-backed and local groups behave differently — one refreshes from
 * an address, the other is a folder someone made — and the sheet is the only
 * place that difference is worth naming.
 */
@Composable
internal fun GroupKindBadge(subscription: Boolean, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = if (subscription) StarveilColors.selBg else StarveilColors.accentSoft,
        border = BorderStroke(StarveilSpacing.hairline, if (subscription) StarveilColors.selBg else StarveilColors.accentSoft),
    ) {
        Text(
            text = stringResource(
                if (subscription) {
                    R.string.profiles_group_kind_subscription
                } else {
                    R.string.profiles_group_kind_local
                },
            ),
            style = StarveilType.rowSub,
            color = if (subscription) StarveilColors.selInk else StarveilColors.ink2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(
                horizontal = StarveilSpacing.sm,
                vertical = StarveilSpacing.xs,
            ),
        )
    }
}

private fun ProfileType.editorLabel(): String = when (this) {
    ProfileType.VLESS -> "VLESS"
    ProfileType.VMESS -> "VMess"
    ProfileType.TROJAN -> "Trojan"
    ProfileType.SHADOWSOCKS -> "Shadowsocks"
    ProfileType.HYSTERIA2 -> "Hysteria2"
    ProfileType.TUIC -> "TUIC"
    ProfileType.WIREGUARD -> "WireGuard"
    ProfileType.OTHER -> "Node"
}

/**
 * B: one row in the capsule group menu — 56dp tall, name + unit count +
 * current mark, with an optional trailing ⋮ for the per-group action sheet.
 */
@Composable
private fun GroupMenuRow(
    name: String,
    count: Int,
    current: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onActions: (() -> Unit)? = null,
) {
    val countText = stringResource(
        if (count == 1) R.string.profiles_group_node_count_one else R.string.profiles_group_node_count,
        count,
    )
    val selectedLabel = stringResource(R.string.profiles_group_state_selected)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.secondaryRowHeight)
            .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(
                start = StarveilSpacing.pageMargin,
                end = if (onActions != null) StarveilSpacing.xs else StarveilSpacing.pageMargin,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = name,
                style = StarveilType.rowTitleStrong,
                color = StarveilColors.ink,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text(
                text = " · $countText",
                style = StarveilType.rowTitle.withWeight(androidx.compose.ui.text.font.FontWeight.Normal),
                color = StarveilColors.ink2,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                modifier = Modifier.testTag("group-menu-count"),
            )
            if (current) {
                Spacer(modifier = Modifier.width(StarveilSpacing.xs))
                Icon(
                    imageVector = StarveilIcons.Check,
                    contentDescription = selectedLabel,
                    tint = StarveilColors.selInk,
                    modifier = Modifier
                        .size(StarveilSpacing.glyph18)
                        .testTag("group-menu-current"),
                )
            }
        }
        if (onActions != null) {
            SmallAction(
                icon = StarveilIcons.More,
                contentDescription = stringResource(R.string.profiles_group_actions),
                onClick = onActions,
                modifier = Modifier.testTag("group-menu-actions"),
            )
        }
    }
}

/**
 * One line in a sheet: a title, a tap, and a hairline above it.
 *
 * 56dp tall with the label at headline weight — a menu item is a sentence you
 * read, not a paragraph you parse, and the previous text buttons were neither.
 */
@Composable
internal fun StarveilSheetRow(
    text: String,
    destructive: Boolean = false,
    modifier: Modifier = Modifier,
    /**
     * A glyph that says what the row does before the label does.
     *
     * Tinted by meaning, not by decoration: destructive rows carry the error
     * colour, the rest the accent, so a row can be recognised by shape and
     * colour at the edge of the sheet.
     */
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    showDivider: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val tint = if (destructive) StarveilColors.err else StarveilColors.selInk
    Column {
        if (showDivider) {
            StarveilDivider(startInset = StarveilSpacing.pageMargin, endInset = StarveilSpacing.pageMargin)
        }
        Row(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.menuRowHeight)
                .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = StarveilSpacing.pageMargin),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                StarveilAutoMirroredIcon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(StarveilSpacing.glyph20),
                )
                Spacer(modifier = Modifier.width(StarveilSpacing.md))
            }
            Text(
                text = text,
                style = StarveilType.rowTitle,
                color = if (destructive) StarveilColors.err else StarveilColors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (trailing != null) {
                Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                trailing()
            }
        }
    }
}

@Composable
private fun NodeMenuRow(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    destructive: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    StarveilSheetRow(
        text = text,
        icon = icon,
        destructive = destructive,
        showDivider = false,
        trailing = trailing,
        modifier = modifier,
        onClick = onClick,
    )
}

@Composable
private fun NodeMenuSectionTitle(text: String) {
    Text(
        text = text.uppercase(),
        style = StarveilType.tech,
        color = StarveilColors.ink2,
        modifier = Modifier.padding(
            start = StarveilSpacing.pageMargin,
            end = StarveilSpacing.pageMargin,
            top = StarveilSpacing.md,
            bottom = StarveilSpacing.xs,
        ),
    )
}

@Composable
private fun NodeMenuGroupSeparator() {
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .height(StarveilSpacing.sm)
            .background(StarveilColors.bg),
    )
}

/** One line in the add sheet. */
@Composable
private fun AddSheetRow(title: String, onClick: () -> Unit) {
    StarveilSheetRow(text = title, onClick = onClick)
}

/**
 * The staged test's result.
 *
 * Four rows always, because the point is to show which layer answered and
 * which did not. A row that cannot apply to this protocol says why instead of
 * disappearing — a missing row would read as "passed".
 */
@Composable
private fun StagedProbeDialog(state: StagedProbeUiState, onDismiss: () -> Unit) {
    if (state is StagedProbeUiState.Idle) return
    StarveilDialog(
            containerColor = StarveilColors.card,
            shape = StarveilShapes.dialog,
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    R.string.profiles_probe_title,
                    when (state) {
                        is StagedProbeUiState.Running -> state.profileName
                        is StagedProbeUiState.Done -> state.profileName
                        is StagedProbeUiState.Failed -> state.profileName
                        StagedProbeUiState.Idle -> ""
                    },
                ),
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = StarveilSpacing.dialogTextMaxHeight)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
            ) {
                when (state) {
                    StagedProbeUiState.Idle -> Unit

                    is StagedProbeUiState.Running -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.md),
                    ) {
                        StarveilSpinner(modifier = Modifier.size(StarveilSpacing.spinnerSize), strokeWidth = StarveilSpacing.spinnerStroke)
                        Text(stringResource(R.string.profiles_probe_running))
                    }

                    is StagedProbeUiState.Failed -> Text(
                        text = stringResource(R.string.profiles_probe_failed, state.message),
                        style = StarveilType.rowSub,
                        color = StarveilColors.err,
                    )

                    is StagedProbeUiState.Done -> {
                        val report = state.report
                        report.stages.forEach { stage -> StageRow(stage.stage, stage.outcome, stage.ms, stage.note) }
                        Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                        Text(
                            text = report.failedAt?.let { failed ->
                                stringResource(
                                    R.string.profiles_probe_stuck,
                                    stageLabel(failed.stage),
                                    outcomeLabel(failed.outcome),
                                )
                            } ?: stringResource(R.string.profiles_probe_reached),
                            style = StarveilType.rowSub,
                            color = if (report.failedAt == null) StarveilColors.ok else StarveilColors.err,
                        )
                        Text(
                            text = stringResource(R.string.profiles_probe_scope),
                            style = StarveilType.tech,
                            color = StarveilColors.ink2,
                        )
                    }
                }
            }
        },
        confirmButton = {
            StarveilDialogCloseButton(
                label = stringResource(R.string.profiles_dialog_ok),
                onClick = onDismiss,
            )
        },
    )
}

@Composable
private fun StageRow(stage: ProbeStage, outcome: StageOutcome, ms: Long, note: StageNote) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stageLabel(stage),
            style = StarveilType.rowSub,
            color = StarveilColors.ink,
            modifier = Modifier.widthIn(min = StarveilSpacing.stageLabelMinWidth),
        )
        Text(
            text = when (outcome) {
                StageOutcome.OK -> stringResource(R.string.profiles_probe_ok, ms)
                StageOutcome.TIMEOUT -> stringResource(R.string.profiles_probe_timeout)
                StageOutcome.FAILED -> stringResource(R.string.profiles_probe_failed_stage)
                StageOutcome.SKIPPED -> noteLabel(note)
            },
            style = StarveilType.rowSub,
            color = when (outcome) {
                StageOutcome.OK -> StarveilColors.ok
                StageOutcome.TIMEOUT, StageOutcome.FAILED -> StarveilColors.err
                StageOutcome.SKIPPED -> StarveilColors.ink2
            },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun stageLabel(stage: ProbeStage): String = stringResource(
    when (stage) {
        ProbeStage.DNS -> R.string.profiles_probe_stage_dns
        ProbeStage.TCP -> R.string.profiles_probe_stage_tcp
        ProbeStage.TLS -> R.string.profiles_probe_stage_tls
        ProbeStage.HTTP -> R.string.profiles_probe_stage_http
    },
)

@Composable
private fun outcomeLabel(outcome: StageOutcome): String = stringResource(
    when (outcome) {
        StageOutcome.OK -> R.string.profiles_probe_outcome_ok
        StageOutcome.TIMEOUT -> R.string.profiles_probe_timeout
        StageOutcome.FAILED -> R.string.profiles_probe_failed_stage
        StageOutcome.SKIPPED -> R.string.profiles_probe_skipped
    },
)

@Composable
private fun noteLabel(note: StageNote): String = stringResource(
    when (note) {
        StageNote.NONE -> R.string.profiles_probe_skipped
        StageNote.LITERAL_HOST -> R.string.profiles_probe_note_literal
        StageNote.UDP_PROTOCOL -> R.string.profiles_probe_note_udp
        StageNote.REALITY_HANDSHAKE -> R.string.profiles_probe_note_reality
        StageNote.NO_TLS -> R.string.profiles_probe_note_no_tls
        StageNote.NO_HTTP -> R.string.profiles_probe_note_no_http
    },
)



/** How long a freshly imported row stays highlighted. */
private const val HIGHLIGHT_MS = 1200L

/** How long the refresh glyph takes to come round once. */

/**
 * A suffix for every node whose title would read the same as another's.
 *
 * The order is the one a reader would use: the port first, because two nodes on
 * one host differ by it; then the protocol; then, when both of those are equal
 * too, an ordinal. Only the colliding rows get a suffix.
 */
internal fun disambiguate(profiles: List<Profile>): Map<Long, String> {
    val out = mutableMapOf<Long, String>()
    profiles
        .groupBy { it.displayName().take(NAME_PREFIX_CHARS) }
        .filterValues { it.size > 1 }
        .values
        .forEach { group ->
            if (group.map { it.port }.distinct().size == group.size) {
                group.forEach { out[it.id] = ":" + it.port }
                return@forEach
            }
            if (group.map { it.type }.distinct().size == group.size) {
                group.forEach { out[it.id] = it.type.shortName() }
                return@forEach
            }
            group.forEachIndexed { index, profile -> out[profile.id] = "#" + (index + 1) }
        }
    return out
}

/** Roughly what a node title shows before the ellipsis, at the list's type size. */
private const val NAME_PREFIX_CHARS = 12

/** How much of a host survives before the middle of it is elided. */
private const val HOST_CHARS = 20

/** "a-very-long-subdomain.example.com" -> "a-very-long-s…le.com". */
/** Long enough to recognise a node, short enough to leave room for "via". */
private const val FRONT_NAME_MAX = 14

internal fun middleEllipsis(text: String, max: Int = HOST_CHARS): String =
    com.justnpcx.starveil.core.ui.components.middleEllipsis(text, max)

/** The protocol as it appears in a suffix: "HY2", "SS", "WG". */
internal fun ProfileType.shortName(): String = when (this) {
    ProfileType.VLESS -> "VLESS"
    ProfileType.VMESS -> "VMess"
    ProfileType.TROJAN -> "Trojan"
    ProfileType.SHADOWSOCKS -> "SS"
    ProfileType.HYSTERIA2 -> "HY2"
    ProfileType.TUIC -> "TUIC"
    ProfileType.WIREGUARD -> "WG"
    ProfileType.OTHER -> "?"
}


/**
 * The list's first read, in the shape the list will take.
 *
 * Tabs, then the Auto block, then one column of node cards — the same three
 * things the page draws once the read lands, at the same heights. A skeleton
 * of rows inside one card was a different page: the first frame jumped when
 * the real cards replaced it.
 */
@Composable
private fun NodesLoadingState() {
    val alpha = rememberSkeletonAlpha()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = StarveilSpacing.pageMargin),
    ) {
        Spacer(modifier = Modifier.height(StarveilSpacing.md))
        // The search box is the page's first row; leaving it out made the
        // first frame jump down by its height when the read landed.
        StarveilSkeletonBlock(
            alpha = alpha,
            modifier = Modifier
                .fillMaxWidth()
                .height(StarveilSpacing.skeletonBlockHeight),
            corner = StarveilSpacing.skeletonSearchCorner,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        Row(horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.xs + StarveilSpacing.xxs)) {
            repeat(3) { index ->
                StarveilSkeletonBlock(
                    alpha = alpha,
                    modifier = Modifier
                        .width(if (index == 0) StarveilSpacing.skeletonChipShortWidth else StarveilSpacing.skeletonChipWidth)
                        .height(StarveilSpacing.skeletonChipHeight),
                    corner = StarveilSpacing.skeletonChipCorner,
                )
            }
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        // The Auto block's real height, so the tabs and the first card do not
        // move when the list arrives.
        StarveilCard(
            modifier = Modifier
                .fillMaxWidth()
                .height(StarveilSpacing.secondaryRowHeight),
            block = true,
        ) {
            Column(modifier = Modifier.padding(StarveilSpacing.md)) {
                StarveilSkeletonBlock(
                    alpha = alpha,
                    modifier = Modifier.fillMaxWidth(0.42f).height(StarveilSpacing.skeletonTitleHeight),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                StarveilSkeletonBlock(
                    alpha = alpha,
                    modifier = Modifier.fillMaxWidth(0.66f).height(StarveilSpacing.skeletonSubHeight),
                )
            }
        }
        repeat(SKELETON_ROWS) {
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            StarveilCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(StarveilSpacing.nodeCardHeight),
                block = true,
            ) {
                Column(modifier = Modifier.padding(horizontal = StarveilSpacing.skeletonCardInsetH, vertical = StarveilSpacing.skeletonCardInsetV)) {
                    StarveilSkeletonBlock(
                        alpha = alpha,
                        modifier = Modifier.width(StarveilSpacing.skeletonCardTitleWidth).height(StarveilSpacing.skeletonLineHeightLarge),
                        corner = StarveilSpacing.skeletonCardCorner,
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    StarveilSkeletonBlock(
                        alpha = alpha,
                        modifier = Modifier.fillMaxWidth(0.55f).height(StarveilSpacing.skeletonLineHeightSm),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.skeletonGapXs))
                    StarveilSkeletonBlock(
                        alpha = alpha,
                        modifier = Modifier.fillMaxWidth(0.38f).height(StarveilSpacing.skeletonLineHeightXs),
                    )
                }
            }
        }
    }
}

/** A favourite tap awaiting its row's new position in the sorted list. */
