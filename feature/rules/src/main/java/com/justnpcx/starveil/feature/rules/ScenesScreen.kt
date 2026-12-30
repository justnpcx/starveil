package com.justnpcx.starveil.feature.rules

import com.justnpcx.starveil.core.ui.components.StarveilDialog
import com.justnpcx.starveil.core.ui.components.StarveilGroupHeading
import com.justnpcx.starveil.core.ui.components.StarveilSheet
import com.justnpcx.starveil.core.ui.components.StarveilTextAction

import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.foundation.focusable
import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.ui.components.StarveilRadio
import com.justnpcx.starveil.core.ui.components.StarveilRadioRow
import com.justnpcx.starveil.core.ui.components.StarveilTextField
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProxyGroup
import com.justnpcx.starveil.core.model.RoutePreset
import com.justnpcx.starveil.core.model.Scene
import com.justnpcx.starveil.core.model.SceneTarget
import com.justnpcx.starveil.core.model.SceneTrigger
import com.justnpcx.starveil.core.model.displayName
import com.justnpcx.starveil.core.ui.components.ChipSurface
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.LocalTopBarActions
import com.justnpcx.starveil.core.ui.components.NodeChoiceList
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilMoreMenu
import com.justnpcx.starveil.core.ui.components.SwipeDeleteGhostHost
import com.justnpcx.starveil.core.ui.components.SwipeDeleteRow
import com.justnpcx.starveil.core.ui.components.rememberSwipeDeleteGhost
import com.justnpcx.starveil.core.ui.components.StarveilIconAction
import com.justnpcx.starveil.core.ui.components.StarveilChip
import com.justnpcx.starveil.core.ui.components.StarveilEmptyState
import com.justnpcx.starveil.core.ui.components.AppearOnFirstShow
import com.justnpcx.starveil.core.ui.components.StarveilInlineError
import com.justnpcx.starveil.core.ui.components.rememberAppearance
import com.justnpcx.starveil.core.ui.components.MiddleEllipsisText
import com.justnpcx.starveil.core.ui.components.SegmentedSubline
import com.justnpcx.starveil.core.ui.components.StarveilSkeletonBlock
import com.justnpcx.starveil.core.ui.components.SublineRole
import com.justnpcx.starveil.core.ui.components.SublineSegment
import com.justnpcx.starveil.core.ui.components.rememberSkeletonAlpha
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.util.focusRing
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.components.StarveilDialogActions
import com.justnpcx.starveil.core.ui.components.StarveilPillAction
import com.justnpcx.starveil.core.ui.components.StarveilDropdownMenuItem

/**
 * Scenes: the network decides which policy is in force.
 *
 * The screen exists to make that legible. A scene is a trigger, a preset and
 * optionally a target; anything more would need a debugger, and the place
 * people debug this is a train with no signal.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScenesScreen(
    /** A name from the Nodes page's "new scene" dialog, or null. */
    draftName: String? = null,
    viewModel: ScenesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lastError by viewModel.lastError.collectAsStateWithLifecycle()
    val restoredEvent by viewModel.restoredEvent.collectAsStateWithLifecycle()
    val view = LocalView.current
    val context = LocalContext.current
    val focusRequesters = remember { mutableStateMapOf<Long, FocusRequester>() }
    val emptyFocus = remember { FocusRequester() }
    var pendingFocus by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(restoredEvent) {
        restoredEvent?.let { pendingFocus = it.id }
    }
    LaunchedEffect(pendingFocus, state.scenes, focusRequesters.size, state.isEmpty) {
        val id = pendingFocus ?: return@LaunchedEffect
        if (id == -1L) {
            if (state.isEmpty) {
                emptyFocus.requestFocus()
                pendingFocus = null
            }
        } else {
            val requester = focusRequesters[id] ?: return@LaunchedEffect
            requester.requestFocus()
            pendingFocus = null
        }
    }
    fun deleteScene(scene: Scene) {
        val ids = state.scenes.map { it.id }
        val index = ids.indexOf(scene.id)
        val next = ids.getOrNull(index + 1) ?: ids.getOrNull(index - 1)
        view.announceForAccessibility(context.getString(com.justnpcx.starveil.core.ui.R.string.core_deleted, scene.name))
        pendingFocus = next ?: -1L
        viewModel.deleteWithUndo(scene)
    }
    val appearance = rememberAppearance()
    val swipeGhost = rememberSwipeDeleteGhost()
    var sawSkeleton by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.loading) {
        if (state.loading) sawSkeleton = true
    }
    var editing by remember { mutableStateOf<Scene?>(null) }
    var showDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Scene?>(null) }
    // Arrived from the Nodes page with a name already typed: open the existing
    // editor on a draft, so the trigger and preset are chosen in one place.
    LaunchedEffect(draftName) {
        val name = draftName?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        editing = Scene(
            id = 0L,
            name = name,
            trigger = SceneTrigger.Wifi(),
            preset = RoutePreset.BYPASS_MAINLAND,
        )
        showDialog = true
    }
    var ssidReadable by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    // Both, because Android 12+ shows one dialog with two choices and a build
    // that asks for only the precise one is flagged by lint; the SSID still
    // needs the precise grant, so that is what the flag follows.
    val requestLocation = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        ssidReadable = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
    }

    // One add door for the block, on the block's caption: a page-level + and
    // a button inside the empty state were two doors to the same room.
    val openNewScene: () -> Unit = {
        editing = null
        showDialog = true
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        // Transparent: the shell paints the page behind every screen.
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(top = StarveilSpacing.secondaryTitleToContent),
        ) {
            if (!ssidReadable) {
                // The rationale, in the place the feature lives: what the
                // permission is for, what happens without it, and no claim that
                // anything leaves the phone.
                StarveilCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = StarveilSpacing.pageMargin)
                        .testTag("scenes-permission-card"),
                ) {
                    Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
                        Text(
                            text = stringResource(R.string.scenes_permission_title),
                            style = StarveilType.rowTitle,
                            color = StarveilColors.ink,
                        )
                        Text(
                            text = stringResource(R.string.scenes_permission_body),
                            style = StarveilType.rowSub,
                            color = StarveilColors.ink2,
                            modifier = Modifier.padding(top = StarveilSpacing.xs),
                        )
                        StarveilPillAction(
                            text = stringResource(R.string.scenes_permission_grant),
                            onClick = {
                                requestLocation.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION,
                                    ),
                                )
                            },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.groupGap))
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = StarveilSpacing.pageMargin)
                    .testTag("scenes-group-header"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StarveilGroupHeading(
                    name = stringResource(R.string.scenes_group),
                    countText = "",
                    a11y = stringResource(R.string.scenes_group),
                    modifier = Modifier.weight(1f),
                )
                StarveilTextAction(
                    text = stringResource(R.string.scenes_add),
                    onClick = openNewScene,
                )
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))

            lastError?.let { failure ->
                StarveilInlineError(
                    message = stringResource(failure.messageRes),
                    onRetry = viewModel::retryFailed,
                    modifier = Modifier.padding(
                        start = StarveilSpacing.pageMargin,
                        end = StarveilSpacing.pageMargin,
                        bottom = StarveilSpacing.sm,
                    ),
                )
            }

            when {
                state.loading -> ScenesLoadingState()
                state.isEmpty -> {
                    // A definition is not an example. The card shows the shape
                    // of a scene with a real preset; S1 pins the one action:
                    // create the first scene.
                    SceneEmptyState(
                        modifier = Modifier
                            .focusRequester(emptyFocus)
                            .focusable(),
                        onCreate = openNewScene,
                    )
                }
                else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    // No disc on this page: the list only has to clear the bar.
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = StarveilSpacing.pageMargin,
                        top = StarveilSpacing.none,
                        end = StarveilSpacing.pageMargin,
                        bottom = StarveilSpacing.navContentInset,
                    ),
                    verticalArrangement = Arrangement.spacedBy(StarveilSpacing.cardGap),
                ) {
                    itemsIndexed(state.scenes, key = { _, it -> it.id }) { index, scene ->
                        AppearOnFirstShow(
                            key = "s-" + scene.id,
                            index = index,
                            seen = appearance,
                            play = !sawSkeleton,
                        ) {
                            val rowFocus = remember(scene.id) { FocusRequester() }
                            DisposableEffect(scene.id) {
                                focusRequesters[scene.id] = rowFocus
                                onDispose { focusRequesters.remove(scene.id) }
                            }
                            SwipeDeleteRow(
                                onDelete = { deleteScene(scene) },
                                deleteLabel = stringResource(com.justnpcx.starveil.core.ui.R.string.core_delete),
                                ghost = swipeGhost,
                            ) {
                                SceneCard(
                                    modifier = Modifier.focusRequester(rowFocus),
                                    scene = scene,
                                    profiles = state.profiles,
                                    groups = state.groups,
                                    onClick = {
                                        editing = scene
                                        showDialog = true
                                    },
                                    active = scene.id == state.activeSceneId,
                                    appliedAtMs = if (scene.id == state.activeSceneId) {
                                        state.activeAppliedAtMs
                                    } else {
                                        0L
                                    },
                                    onDelete = { pendingDelete = scene },
                                    onDeleteNow = { deleteScene(scene) },
                                )
                            }
                        }
                    }
                }
                }
            }
        }
    }
    // E-G3: the scene list's ghost landing — a full-page overlay inside the
    // page root Box, over the LazyColumn.
    SwipeDeleteGhostHost(
        state = swipeGhost,
        modifier = Modifier.fillMaxSize(),
    )
    }

    pendingDelete?.let { scene ->
        StarveilDialog(
            containerColor = StarveilColors.card,
            shape = StarveilShapes.dialog,
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.scenes_delete_title)) },
            text = {
                // D (z45④): a long scene name scrolls inside a capped block.
                Column(
                    modifier = Modifier
                        .heightIn(max = StarveilSpacing.dialogTextMaxHeight)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(stringResource(R.string.scenes_delete_body, scene.name))
                }
            },
            confirmButton = {
                StarveilDialogActions(
                    confirmLabel = stringResource(R.string.scenes_delete),
                    onConfirm = {
                        deleteScene(scene)
                        pendingDelete = null
                    },
                    dismissLabel = stringResource(R.string.scenes_cancel),
                    onDismiss = { pendingDelete = null },
                    destructive = true,
                )
            },
        )
    }

    if (showDialog) {
        SceneSheet(
            initial = editing,
            profiles = state.profiles,
            groups = state.groups,
            ssidReadable = ssidReadable,
            knownSsids = remember(state.scenes, ssidReadable, context) {
                buildList {
                    if (ssidReadable) currentSsid(context)?.let { add(it) }
                    state.scenes.forEach { scene ->
                        (scene.trigger as? SceneTrigger.Wifi)?.ssids?.forEach { add(it) }
                    }
                }.distinct()
            },
            onDismiss = { showDialog = false },
            onSave = { scene ->
                viewModel.save(scene)
                showDialog = false
            },
        )
    }
}

@Composable
private fun ScenesLoadingState() {
    val alpha = rememberSkeletonAlpha()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = StarveilSpacing.pageMargin),
        verticalArrangement = Arrangement.spacedBy(StarveilSpacing.cardGap),
    ) {
        repeat(3) { index ->
            StarveilCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(StarveilSpacing.cardInset),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        StarveilSkeletonBlock(
                            alpha = alpha,
                            modifier = Modifier
                                .fillMaxWidth(if (index % 2 == 0) 0.44f else 0.32f)
                                .height(StarveilSpacing.skeletonTitleHeight),
                        )
                        Spacer(modifier = Modifier.height(StarveilSpacing.dataMainSubGap))
                        StarveilSkeletonBlock(
                            alpha = alpha,
                            modifier = Modifier
                                .fillMaxWidth(0.78f)
                                .height(StarveilSpacing.skeletonLineHeight),
                        )
                    }
                    StarveilSkeletonBlock(
                        alpha = alpha,
                        modifier = Modifier
                            .size(StarveilSpacing.touchTarget)
                            .padding(StarveilSpacing.md),
                    )
                }
            }
        }
    }
}

@Composable
private fun SceneCard(
    modifier: Modifier = Modifier,
    scene: Scene,
    profiles: List<Profile>,
    groups: List<ProxyGroup>,
    active: Boolean = false,
    /** When the active scene last rebuilt the tunnel; 0 when it did not. */
    appliedAtMs: Long = 0L,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onDeleteNow: () -> Unit,
) {
    var longMenu by remember { mutableStateOf(false) }
    val deleteLabel = stringResource(R.string.scenes_delete)
    Box(modifier = modifier.fillMaxWidth()) {
        StarveilCard(
            onClick = onClick,
            onLongClick = { longMenu = true },
            modifier = Modifier.semantics {
                customActions = listOf(
                    CustomAccessibilityAction(deleteLabel) {
                        onDeleteNow()
                        true
                    },
                )
            },
        ) {
            Row(
                modifier = Modifier.padding(StarveilSpacing.cardInset),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    MiddleEllipsisText(
                        text = scene.name,
                        style = StarveilType.rowTitle,
                        color = StarveilColors.ink,
                        modifier = Modifier.fillMaxWidth().testTag("scene-name-${scene.id}"),
                        textTestTag = "scene-name-text-${scene.id}",
                    )
                    if (active) {
                        val time = if (appliedAtMs > 0L) {
                            android.text.format.DateFormat.getTimeFormat(LocalContext.current)
                                .format(java.util.Date(appliedAtMs))
                        } else {
                            null
                        }
                        Text(
                            text = if (time != null) {
                                stringResource(R.string.scenes_active_at, time).uppercase()
                            } else {
                                stringResource(R.string.scenes_active).uppercase()
                            },
                            style = StarveilType.tech,
                            color = StarveilColors.ok,
                            modifier = Modifier.padding(top = StarveilSpacing.xxs),
                        )
                    }
                    SegmentedSubline(
                        segments = sceneSummarySegments(scene, profiles, groups),
                        separator = " → ",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = StarveilSpacing.xs),
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .focusRing(StarveilSpacing.focusRingRadiusPill, StarveilColors.accent)
                        .testTag("scene-delete-${scene.id}"),
                ) {
                    Icon(
                        imageVector = StarveilIcons.Delete,
                        contentDescription = deleteLabel,
                        tint = StarveilColors.err,
                        modifier = Modifier
                            .size(StarveilSpacing.glyph20)
                            .testTag("scene-delete-icon-${scene.id}"),
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .width(StarveilSpacing.touchTarget),
        ) {
            StarveilMoreMenu(expanded = longMenu, onDismissRequest = { longMenu = false }) {
                StarveilDropdownMenuItem(
                    text = { Text(stringResource(R.string.rules_edit)) },
                    onClick = {
                        longMenu = false
                        onClick()
                    },
                )
                StarveilDropdownMenuItem(
                    text = {
                        Text(
                            text = deleteLabel,
                            color = StarveilColors.err,
                        )
                    },
                    onClick = {
                        longMenu = false
                        onDelete()
                    },
                )
            }
        }
    }
}

@Composable
private fun sceneSummarySegments(
    scene: Scene,
    profiles: List<Profile>,
    groups: List<ProxyGroup>,
): List<SublineSegment> {
    val trigger = when (val t = scene.trigger) {
        SceneTrigger.Mobile -> stringResource(R.string.scenes_trigger_mobile)
        is SceneTrigger.Wifi -> when {
            t.ssids.isEmpty() -> stringResource(R.string.scenes_any_wifi)
            else -> t.ssids.joinToString(" / ")
        }
    }
    val preset = stringResource(scene.preset.labelRes())
    val target = when (val t = scene.target) {
        null -> null
        is SceneTarget.Node -> profiles.firstOrNull { it.id == t.profileId }?.displayName()
        is SceneTarget.Group -> groups.firstOrNull { it.id == t.groupId }?.name
    }
    return buildList {
        add(SublineSegment(trigger, StarveilType.rowSub, StarveilColors.ink2, role = SublineRole.SHORT))
        add(SublineSegment(preset, StarveilType.rowSub, StarveilColors.ink2, role = SublineRole.PRIMARY))
        if (target != null) {
            add(SublineSegment(target, StarveilType.rowSub, StarveilColors.ink2, role = SublineRole.TARGET))
        }
    }
}

private fun RoutePreset.labelRes(): Int = when (this) {
    RoutePreset.BYPASS_MAINLAND -> R.string.rules_preset_title
    RoutePreset.GLOBAL_PROXY -> R.string.rules_preset_proxy_title
    RoutePreset.GLOBAL_DIRECT -> R.string.rules_preset_direct_title
}

/**
 * The empty state: one example, one button.
 *
 * "A scene applies a route preset when the network matches" is a definition,
 * and a definition is not a starting point. The example uses the preset the
 * app actually ships as its default, so what it describes is what the first
 * scene will do.
 */
@Composable
private fun ColumnScope.SceneEmptyState(
    modifier: Modifier = Modifier,
    onCreate: () -> Unit,
) {
    // Content height, not the rest of the page: a card that fills the screen
    // leaves its lower half empty and reads as a loading placeholder.
    StarveilEmptyState(
        title = stringResource(R.string.scenes_empty_title),
        body = stringResource(R.string.scenes_empty_body) + "\n" +
            stringResource(R.string.scenes_empty_example),
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = StarveilSpacing.pageMargin,
                end = StarveilSpacing.pageMargin,
            ),
        icon = StarveilIcons.Scenes,
        action = {
            StarveilButton(
                text = stringResource(R.string.scenes_empty_action),
                onClick = onCreate,
                confirm = true,
            )
        },
    )
}

/**
 * Creating or editing a scene, as a sheet.
 *
 * A five-group form in a centred dialog put the keyboard on top of the save
 * button. A sheet that takes most of the screen, scrolls its fields and keeps
 * the buttons in a footer above the keyboard is the same form with room to
 * fill it in.
 *
 * "Keep the current node" is spelled out: "keep" alone did not say what was
 * being kept. Wi-Fi names can be picked from the networks this device already
 * knows about when the SSID is readable — the current network, and the ones
 * other scenes use — and the text field stays for anything else, which is also
 * the whole input when the permission is missing.
 */
@OptIn(
    ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)
@Composable
internal fun SceneSheet(
    initial: Scene?,
    profiles: List<Profile>,
    groups: List<ProxyGroup>,
    ssidReadable: Boolean,
    knownSsids: List<String>,
    onDismiss: () -> Unit,
    onSave: (Scene) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var mobile by remember {
        mutableStateOf(initial?.trigger is SceneTrigger.Mobile)
    }
    var ssids by remember {
        mutableStateOf(
            (initial?.trigger as? SceneTrigger.Wifi)?.ssids?.joinToString(", ").orEmpty(),
        )
    }
    var preset by remember { mutableStateOf(initial?.preset ?: RoutePreset.BYPASS_MAINLAND) }
    var target by remember { mutableStateOf(initial?.target) }

    fun chosenSsids(): List<String> = ssids.split(',', '，').map { it.trim() }.filter { it.isNotEmpty() }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    StarveilSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sheet,
        dragHandle = {
            // A sheet that fills 94% of the screen needs a grip: the title
            // alone does not say it can be pulled down.
            Box(
                modifier = Modifier
                    .padding(top = StarveilSpacing.sm, bottom = StarveilSpacing.xs)
                    .size(width = StarveilSpacing.homeHandleWidth, height = StarveilSpacing.homeHandleHeight)
                    .clip(RoundedCornerShape(StarveilSpacing.xxs))
                    .background(StarveilColors.ink2.copy(alpha = 0.35f)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .testTag("sheet-scene")
                .fillMaxWidth()
                .fillMaxHeight(0.94f)
                .imePadding()
                .navigationBarsPadding()
        ) {
            Text(
                text = stringResource(if (initial == null) R.string.scenes_new else R.string.scenes_edit),
                style = StarveilType.dialogTitle,
                color = StarveilColors.ink,
                modifier = Modifier.padding(
                    start = StarveilSpacing.pageMargin,
                    end = StarveilSpacing.pageMargin,
                    top = StarveilSpacing.xl,
                    bottom = StarveilSpacing.md,
                ),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = StarveilSpacing.pageMargin),
                verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
            ) {
                Text(
                    text = stringResource(R.string.scenes_group_trigger).uppercase(),
                    style = StarveilType.tech,
                    color = StarveilColors.ink2,
                )
                StarveilTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = stringResource(R.string.scenes_name),
                    placeholder = stringResource(R.string.scenes_name_example),
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
                ) {
                    StarveilChip(
                        label = stringResource(R.string.scenes_trigger_wifi),
                        selected = !mobile,
                        onClick = { mobile = false },
                        surface = ChipSurface.Dialog,
                        modifier = Modifier.weight(1f),
                        fillWidth = true,
                    )
                    StarveilChip(
                        label = stringResource(R.string.scenes_trigger_mobile),
                        selected = mobile,
                        onClick = { mobile = true },
                        surface = ChipSurface.Dialog,
                        modifier = Modifier.weight(1f),
                        fillWidth = true,
                    )
                }
                if (!ssidReadable) {
                    Text(
                        text = stringResource(R.string.scenes_ssid_unavailable),
                        style = StarveilType.rowSub,
                        color = StarveilColors.err,
                    )
                }
                if (!mobile) {
                    StarveilTextField(
                        value = ssids,
                        onValueChange = { ssids = it },
                        label = null,
                        placeholder = stringResource(R.string.scenes_ssids_placeholder),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (ssidReadable && knownSsids.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.scenes_ssids_known),
                            style = StarveilType.tech,
                            color = StarveilColors.ink2,
                        )
                        androidx.compose.foundation.layout.FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
                        ) {
                            knownSsids.forEach { ssid ->
                                val selected = chosenSsids().any { it.equals(ssid, ignoreCase = true) }
                                StarveilChip(
                                    label = ssid,
                                    selected = selected,
                                    surface = ChipSurface.Dialog,
                                    onClick = {
                                        val current = chosenSsids()
                                        ssids = if (selected) {
                                            current.filterNot { it.equals(ssid, ignoreCase = true) }
                                                .joinToString(", ")
                                        } else {
                                            (current + ssid).joinToString(", ")
                                        }
                                    },
                                )
                            }
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.scenes_group_action).uppercase(),
                    style = StarveilType.tech,
                    color = StarveilColors.ink2,
                )
                Column(modifier = Modifier.fillMaxWidth()) {
                    listOf(
                        RoutePreset.BYPASS_MAINLAND,
                        RoutePreset.GLOBAL_PROXY,
                        RoutePreset.GLOBAL_DIRECT,
                    ).forEach { option ->
                        RadioRow(
                            label = stringResource(option.labelRes()),
                            selected = preset == option,
                            onClick = { preset = option },
                        )
                    }
                }

            }
            Text(
                text = stringResource(R.string.scenes_group_target).uppercase(),
                style = StarveilType.tech,
                color = StarveilColors.ink2,
                modifier = Modifier.padding(
                    start = StarveilSpacing.pageMargin,
                    end = StarveilSpacing.pageMargin,
                    top = StarveilSpacing.sm,
                ),
            )
            NodeChoiceList(
                profiles = profiles,
                isSelected = { target == SceneTarget.Node(it.id) },
                onSelect = { target = SceneTarget.Node(it.id) },
                searchLabel = stringResource(R.string.scenes_target_search),
                emptyText = stringResource(R.string.scenes_target_empty),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = StarveilSpacing.pageMargin),
                header = {
                    Column {
                        RadioRow(
                            label = stringResource(R.string.scenes_target_keep),
                            selected = target == null,
                            onClick = { target = null },
                        )
                        groups.forEach { group ->
                            RadioRow(
                                label = group.name,
                                selected = target == SceneTarget.Group(group.id),
                                onClick = { target = SceneTarget.Group(group.id) },
                            )
                        }
                    }
                },
                leading = { profile ->
                    StarveilRadio(selected = target == SceneTarget.Node(profile.id))
                },
            )
            // Outside the scroll area and above the keyboard: the one control
            // the form exists for is never the thing that has to be scrolled to.
            StarveilDialogActions(
                modifier = Modifier.padding(
                    start = StarveilSpacing.pageMargin,
                    end = StarveilSpacing.pageMargin,
                    top = StarveilSpacing.md,
                    bottom = StarveilSpacing.lg,
                ),
                confirmLabel = stringResource(R.string.scenes_save),
                onConfirm = {
                    onSave(
                        Scene(
                            id = initial?.id ?: System.currentTimeMillis(),
                            name = name.trim(),
                            trigger = if (mobile) {
                                SceneTrigger.Mobile
                            } else {
                                SceneTrigger.Wifi(chosenSsids())
                            },
                            preset = preset,
                            target = target,
                        ),
                    )
                },
                confirmEnabled = name.isNotBlank(),
                dismissLabel = stringResource(R.string.scenes_cancel),
                onDismiss = onDismiss,
            )
        }
    }
}

/**
 * The network the phone is on now, or null.
 *
 * Deprecated and still the only way to read an SSID without a system app:
 * Android 13's transport info carries it only when the caller holds location,
 * which is the same condition this checks. A failure returns null, which the
 * sheet reads as "no suggestions" rather than as an error.
 */
@SuppressLint("MissingPermission")
private fun currentSsid(context: android.content.Context): String? {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) !=
        PackageManager.PERMISSION_GRANTED
    ) {
        return null
    }
    return runCatching {
        val manager = context.applicationContext.getSystemService(android.net.wifi.WifiManager::class.java)
            ?: return null
        @Suppress("DEPRECATION")
        val raw = manager.connectionInfo?.ssid ?: return null
        raw.removeSurrounding("\"").takeIf { it.isNotBlank() && it != android.net.wifi.WifiManager.UNKNOWN_SSID }
    }.getOrNull()
}

@Composable
private fun RadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
    StarveilRadioRow(
        label = label,
        selected = selected,
        onSelect = onClick,
        inset = StarveilSpacing.none,
    )
}
